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
    private final SessionRateLimiter rateLimiter;
    private final SessionSequenceTracker sequenceTracker;
    private final TransactionTemplate transactionTemplate;

    public CandidateSessionServiceImpl(
        ExamRepository examRepository,
        ExamSessionRepository sessionRepository,
        AppUserRepository userRepository,
        AccessGuard accessGuard,
        ApplicationEventPublisher eventPublisher,
        SessionLockStripes lockStripes,
        SessionRateLimiter rateLimiter,
        SessionSequenceTracker sequenceTracker,
        TransactionTemplate transactionTemplate
    ) {
        this.examRepository = examRepository;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
        this.eventPublisher = eventPublisher;
        this.lockStripes = lockStripes;
        this.rateLimiter = rateLimiter;
        this.sequenceTracker = sequenceTracker;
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
        SessionUpdateOutcome outcome = lockStripes.withSessionLock(sessionId, () ->
            transactionTemplate.execute(status -> doAckNotice(sessionId, candidateId, request))
        );
        if (outcome.changedEvent() != null) {
            eventPublisher.publishEvent(outcome.changedEvent());
        }
        return outcome.dto();
    }

    private SessionUpdateOutcome doAckNotice(UUID sessionId, UUID candidateId, AckNoticeRequest request) {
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

        SessionChangedEvent changedEvent = null;
        if (session.getStatus() == SessionStatus.CREATED) {
            Instant now = Instant.now();
            session.setStatus(SessionStatus.ACTIVE);
            session.setNoticeAckedAt(now);
            session.setStartedAt(now);
            session = sessionRepository.save(session);
            changedEvent = new SessionChangedEvent(session.getId(), session.getExamId());
        }

        AppUser candidate = loadUser(candidateId);
        return new SessionUpdateOutcome(DtoMapper.toSessionSummaryDto(session, candidate, null, true), changedEvent);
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

        Exam exam = examRepository.findById(session.getExamId())
            .orElseThrow(() -> new NotFoundException("Exam not found: " + session.getExamId()));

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

    @Override
    public SessionSummaryDto endSession(UUID sessionId, UUID candidateId) {
        SessionUpdateOutcome outcome = lockStripes.withSessionLock(sessionId, () ->
            transactionTemplate.execute(status -> doEndSession(sessionId, candidateId))
        );
        if (outcome.changedEvent() != null) {
            eventPublisher.publishEvent(outcome.changedEvent());
        }
        return outcome.dto();
    }

    private SessionUpdateOutcome doEndSession(UUID sessionId, UUID candidateId) {
        ExamSession session = requireOwnedSession(sessionId, candidateId);
        SessionChangedEvent changedEvent = null;

        if (session.getStatus() != SessionStatus.ENDED && session.getStatus() != SessionStatus.ABANDONED) {
            session.setStatus(SessionStatus.ENDED);
            session.setEndedAt(Instant.now());
            session = sessionRepository.save(session);
            rateLimiter.evict(sessionId);
            sequenceTracker.evict(sessionId);
            changedEvent = new SessionChangedEvent(session.getId(), session.getExamId());
        }

        AppUser candidate = loadUser(candidateId);
        return new SessionUpdateOutcome(DtoMapper.toSessionSummaryDto(session, candidate, null, true), changedEvent);
    }

    @Override
    public SessionSummaryDto getSession(UUID sessionId, UUID candidateId) {
        ExamSession session = requireOwnedSession(sessionId, candidateId);
        AppUser candidate = loadUser(candidateId);
        return DtoMapper.toSessionSummaryDto(session, candidate, null, true);
    }

    private ExamSession requireOwnedSession(UUID sessionId, UUID candidateId) {
        ExamSession session = sessionRepository.findById(sessionId)
            .orElseThrow(() -> new NotFoundException("Session not found: " + sessionId));
        if (!session.getCandidateId().equals(candidateId)) {
            throw new ForbiddenException("Session belongs to another candidate");
        }
        return session;
    }

    private AppUser loadUser(UUID userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new NotFoundException("Candidate user not found: " + userId));
    }

    private record SessionUpdateOutcome(SessionSummaryDto dto, SessionChangedEvent changedEvent) {
    }
}
