package com.examguard.candidate.service;

import com.examguard.candidate.dto.AckNoticeRequest;
import com.examguard.candidate.dto.ExamPaperResponse;
import com.examguard.candidate.dto.StartSessionResponse;
import com.examguard.candidate.dto.StartSessionResult;
import com.examguard.common.config.DemoQuestions;
import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.dto.DtoMapper;
import com.examguard.common.dto.SessionSummaryDto;
import com.examguard.common.error.ConflictException;
import com.examguard.common.error.ErrorCode;
import com.examguard.common.error.ForbiddenException;
import com.examguard.common.error.NotFoundException;
import com.examguard.common.event.SessionChangedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.security.AccessGuard;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CandidateSessionServiceImpl implements CandidateSessionService {

    private static final List<SessionStatus> NON_ENDED_STATUSES = List.of(
        SessionStatus.CREATED,
        SessionStatus.ACTIVE
    );

    private final ExamRepository examRepository;
    private final ExamSessionRepository sessionRepository;
    private final AppUserRepository userRepository;
    private final AccessGuard accessGuard;
    private final ApplicationEventPublisher eventPublisher;
    private final SessionLockStripes lockStripes;
    private final TransactionTemplate transactionTemplate;

    public CandidateSessionServiceImpl(
        ExamRepository examRepository,
        ExamSessionRepository sessionRepository,
        AppUserRepository userRepository,
        AccessGuard accessGuard,
        ApplicationEventPublisher eventPublisher,
        SessionLockStripes lockStripes,
        TransactionTemplate transactionTemplate
    ) {
        this.examRepository = examRepository;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
        this.eventPublisher = eventPublisher;
        this.lockStripes = lockStripes;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public StartSessionResult startOrResumeSession(UUID examId, UUID candidateId) {
        return lockStripes.withExamCandidateLock(examId, candidateId, () ->
            transactionTemplate.execute(status -> doStartOrResumeSession(examId, candidateId))
        );
    }

    private StartSessionResult doStartOrResumeSession(UUID examId, UUID candidateId) {
        Exam exam = examRepository.findById(examId)
            .orElseThrow(() -> new NotFoundException("Exam not found: " + examId));

        accessGuard.assertAssigned(candidateId, examId, AssignmentRole.CANDIDATE);

        if (exam.getStatus() != ExamStatus.ACTIVE) {
            throw new ConflictException(ErrorCode.EXAM_NOT_ACTIVE, "Exam is not active");
        }

        Optional<ExamSession> existing = sessionRepository.findByExamIdAndCandidateIdAndStatusIn(
            examId, candidateId, NON_ENDED_STATUSES);

        if (existing.isPresent()) {
            ExamSession session = existing.get();
            boolean requiresAck = session.getStatus() == SessionStatus.CREATED;
            return new StartSessionResult(
                new StartSessionResponse(
                    session.getId(),
                    session.getStatus(),
                    exam.getNoticeVersion(),
                    exam.getNoticeText(),
                    requiresAck
                ),
                false
            );
        }

        ExamSession session = new ExamSession();
        session.setExamId(examId);
        session.setCandidateId(candidateId);
        session.setStatus(SessionStatus.CREATED);
        session.setRiskScore(0);
        session.setSignalCount(0);
        session.setFlagCount(0);
        ExamSession saved = sessionRepository.save(session);

        return new StartSessionResult(
            new StartSessionResponse(
                saved.getId(),
                saved.getStatus(),
                exam.getNoticeVersion(),
                exam.getNoticeText(),
                true
            ),
            true
        );
    }

    @Override
    public SessionSummaryDto ackNotice(UUID sessionId, UUID candidateId, AckNoticeRequest request) {
        return lockStripes.withSessionLock(sessionId, () ->
            transactionTemplate.execute(status -> doAckNotice(sessionId, candidateId, request))
        );
    }

    private SessionSummaryDto doAckNotice(UUID sessionId, UUID candidateId, AckNoticeRequest request) {
        ExamSession session = requireOwnedSession(sessionId, candidateId);

        if (session.getStatus() == SessionStatus.ENDED || session.getStatus() == SessionStatus.ABANDONED) {
            throw new ConflictException(ErrorCode.SESSION_CLOSED, "Session is already closed");
        }

        UUID examId = session.getExamId();
        Exam exam = examRepository.findById(examId)
            .orElseThrow(() -> new NotFoundException("Exam not found: " + examId));

        if (request.noticeVersion() != exam.getNoticeVersion()) {
            throw new ConflictException(
                "Notice version mismatch: expected " + exam.getNoticeVersion() + " but got " + request.noticeVersion()
            );
        }

        if (exam.getStatus() != ExamStatus.ACTIVE) {
            throw new ConflictException(ErrorCode.EXAM_NOT_ACTIVE, "Exam is not active");
        }

        if (session.getStatus() == SessionStatus.CREATED) {
            Instant now = Instant.now();
            session.setStatus(SessionStatus.ACTIVE);
            session.setNoticeAckedAt(now);
            session.setStartedAt(now);
            session = sessionRepository.save(session);
            eventPublisher.publishEvent(new SessionChangedEvent(session.getId(), session.getExamId()));
        }

        AppUser candidate = userRepository.findById(candidateId)
            .orElseThrow(() -> new NotFoundException("Candidate user not found: " + candidateId));

        return DtoMapper.toSessionSummaryDto(session, candidate, null, true);
    }

    @Override
    public ExamPaperResponse getPaper(UUID sessionId, UUID candidateId) {
        ExamSession session = requireOwnedSession(sessionId, candidateId);

        if (session.getStatus() == SessionStatus.CREATED || session.getNoticeAckedAt() == null) {
            throw new ForbiddenException(
                ErrorCode.NOTICE_NOT_ACKNOWLEDGED,
                "Monitoring notice must be acknowledged before accessing the exam paper"
            );
        }

        if (session.getStatus() == SessionStatus.ENDED || session.getStatus() == SessionStatus.ABANDONED) {
            throw new ConflictException(ErrorCode.SESSION_CLOSED, "Session is already closed");
        }

        UUID examId = session.getExamId();
        Exam exam = examRepository.findById(examId)
            .orElseThrow(() -> new NotFoundException("Exam not found: " + examId));

        Instant endsAt = exam.getEndsAt() != null
            ? exam.getEndsAt()
            : session.getStartedAt().plus(Duration.ofMinutes(exam.getDurationMinutes()));

        return new ExamPaperResponse(
            exam.getTitle(),
            exam.getDurationMinutes(),
            endsAt,
            DemoQuestions.SAMPLE_QUESTIONS
        );
    }

    private ExamSession requireOwnedSession(UUID sessionId, UUID candidateId) {
        ExamSession session = sessionRepository.findById(sessionId)
            .orElseThrow(() -> new NotFoundException("Session not found: " + sessionId));
        if (!session.getCandidateId().equals(candidateId)) {
            throw new ForbiddenException("Session belongs to another candidate");
        }
        return session;
    }
}
