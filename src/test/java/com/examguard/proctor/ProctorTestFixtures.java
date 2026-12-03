package com.examguard.proctor;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.Review;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import com.examguard.common.event.FlagRaisedEvent;
import com.examguard.common.event.SessionChangedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.ReviewRepository;
import com.examguard.common.repo.SignalRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Test fixture helper for creating Exam, ExamAssignment, ExamSession, Signal, Flag, and Review rows
 * and publishing Candidate-side domain events directly in tests.
 */
@Component
public class ProctorTestFixtures {

    private final AppUserRepository userRepository;
    private final ExamRepository examRepository;
    private final ExamAssignmentRepository assignmentRepository;
    private final ExamSessionRepository sessionRepository;
    private final SignalRepository signalRepository;
    private final FlagRepository flagRepository;
    private final ReviewRepository reviewRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ProctorTestFixtures(
        AppUserRepository userRepository,
        ExamRepository examRepository,
        ExamAssignmentRepository assignmentRepository,
        ExamSessionRepository sessionRepository,
        SignalRepository signalRepository,
        FlagRepository flagRepository,
        ReviewRepository reviewRepository,
        ApplicationEventPublisher eventPublisher
    ) {
        this.userRepository = userRepository;
        this.examRepository = examRepository;
        this.assignmentRepository = assignmentRepository;
        this.sessionRepository = sessionRepository;
        this.signalRepository = signalRepository;
        this.flagRepository = flagRepository;
        this.reviewRepository = reviewRepository;
        this.eventPublisher = eventPublisher;
    }

    public AppUser requireUser(String username) {
        return userRepository.findByUsername(username)
            .orElseThrow(() -> new IllegalStateException("Seeded user not found: " + username));
    }

    public Exam createExam(String title, ExamStatus status, UUID createdBy) {
        Exam exam = new Exam();
        exam.setTitle(title);
        exam.setDescription("Proctor test exam");
        exam.setStatus(status);
        exam.setDurationMinutes(60);
        exam.setNoticeVersion(1);
        exam.setNoticeText("First-party page-integrity signals are recorded as advisory review cues.");
        exam.setCreatedBy(createdBy);
        exam.setCreatedAt(Instant.now());
        return examRepository.save(exam);
    }

    public ExamAssignment assign(UUID examId, UUID userId, AssignmentRole role) {
        return assignmentRepository.save(new ExamAssignment(examId, userId, role, Instant.now()));
    }

    public ExamSession createSession(
        UUID examId,
        UUID candidateId,
        SessionStatus status,
        Instant noticeAckedAt,
        Instant startedAt,
        Instant endedAt,
        Instant lastSignalAt,
        int riskScore,
        int signalCount,
        int flagCount
    ) {
        ExamSession session = new ExamSession();
        session.setExamId(examId);
        session.setCandidateId(candidateId);
        session.setStatus(status);
        session.setNoticeAckedAt(noticeAckedAt);
        session.setStartedAt(startedAt);
        session.setEndedAt(endedAt);
        session.setLastSignalAt(lastSignalAt);
        session.setRiskScore(riskScore);
        session.setSignalCount(signalCount);
        session.setFlagCount(flagCount);
        return sessionRepository.save(session);
    }

    public Flag createFlag(
        UUID sessionId,
        UUID examId,
        String ruleId,
        Severity severity,
        int score,
        FlagStatus status,
        String title,
        String summary,
        Instant firstSignalAt,
        Instant lastSignalAt,
        int signalCount
    ) {
        Flag flag = new Flag();
        flag.setSessionId(sessionId);
        flag.setExamId(examId);
        flag.setRuleId(ruleId);
        flag.setSeverity(severity);
        flag.setScore(score);
        flag.setStatus(status);
        flag.setTitle(title);
        flag.setSummary(summary);
        flag.setFirstSignalAt(firstSignalAt);
        flag.setLastSignalAt(lastSignalAt);
        flag.setSignalCount(signalCount);
        flag.setCreatedAt(firstSignalAt);
        flag.setUpdatedAt(lastSignalAt);
        return flagRepository.save(flag);
    }

    public Signal createSignal(
        UUID sessionId,
        UUID batchId,
        SignalType type,
        Instant clientTime,
        Instant serverTime,
        String payload,
        int score,
        String ruleId,
        UUID flagId
    ) {
        Signal signal = new Signal();
        signal.setSessionId(sessionId);
        signal.setBatchId(batchId);
        signal.setType(type);
        signal.setClientTime(clientTime);
        signal.setServerTime(serverTime);
        signal.setPayload(payload);
        signal.setScore(score);
        signal.setRuleId(ruleId);
        signal.setFlagId(flagId);
        return signalRepository.save(signal);
    }

    public Review createReview(UUID flagId, UUID reviewerId, FlagStatus statusSet, String note, Instant createdAt) {
        Review review = new Review();
        review.setFlagId(flagId);
        review.setReviewerId(reviewerId);
        review.setStatusSet(statusSet);
        review.setNote(note);
        review.setCreatedAt(createdAt);
        return reviewRepository.save(review);
    }

    public void publishFlagRaised(UUID flagId, UUID examId, boolean created) {
        eventPublisher.publishEvent(new FlagRaisedEvent(flagId, examId, created));
    }

    public void publishSessionChanged(UUID sessionId, UUID examId) {
        eventPublisher.publishEvent(new SessionChangedEvent(sessionId, examId));
    }

    /**
     * Simulates Candidate-role scoring raising a new flag with linked signal evidence
     * and updating session aggregates, then publishes FlagRaisedEvent(created=true) and SessionChangedEvent.
     */
    public Flag raiseSyntheticFlag(
        UUID sessionId,
        UUID examId,
        String ruleId,
        Severity severity,
        int score,
        String title,
        String summary,
        Instant at
    ) {
        Flag flag = createFlag(
            sessionId, examId, ruleId, severity, score,
            FlagStatus.OPEN, title, summary, at, at, 1
        );
        createSignal(
            sessionId, UUID.randomUUID(), SignalType.DOM_ELEMENT_ADDED,
            at, at, "{\"synthetic\":true,\"ruleId\":\"" + ruleId + "\"}",
            score, ruleId, flag.getId()
        );
        ExamSession session = sessionRepository.findById(sessionId).orElseThrow();
        session.setFlagCount(session.getFlagCount() + 1);
        session.setSignalCount(session.getSignalCount() + 1);
        session.setRiskScore(Math.min(100, session.getRiskScore() + score));
        session.setLastSignalAt(at);
        sessionRepository.save(session);

        publishFlagRaised(flag.getId(), examId, true);
        publishSessionChanged(sessionId, examId);
        return flag;
    }

    /**
     * Simulates Candidate-role deduplication extending an existing flag and publishes FlagRaisedEvent(created=false).
     */
    public Flag extendFlag(UUID flagId, int newScore, Severity newSeverity, Instant at) {
        Flag flag = flagRepository.findById(flagId).orElseThrow();
        flag.setSignalCount(flag.getSignalCount() + 1);
        flag.setLastSignalAt(at);
        flag.setUpdatedAt(at);
        if (newScore > flag.getScore()) {
            flag.setScore(newScore);
            flag.setSeverity(newSeverity);
        }
        Flag saved = flagRepository.save(flag);

        createSignal(
            saved.getSessionId(), UUID.randomUUID(), SignalType.DOM_ELEMENT_ADDED,
            at, at, "{\"synthetic\":true,\"extended\":true}",
            newScore, saved.getRuleId(), saved.getId()
        );

        publishFlagRaised(saved.getId(), saved.getExamId(), false);
        return saved;
    }

    @Transactional
    public void cleanupExams(List<UUID> examIds) {
        for (UUID examId : examIds) {
            List<Flag> flags = flagRepository.findByExamId(examId);
            if (!flags.isEmpty()) {
                List<UUID> flagIds = new ArrayList<>();
                for (Flag flag : flags) {
                    flagIds.add(flag.getId());
                }
                reviewRepository.deleteByFlagIdIn(flagIds);
            }
            List<ExamSession> sessions = sessionRepository.findByExamId(examId);
            if (!sessions.isEmpty()) {
                List<UUID> sessionIds = new ArrayList<>();
                for (ExamSession session : sessions) {
                    sessionIds.add(session.getId());
                }
                signalRepository.deleteBySessionIdIn(sessionIds);
            }
            flagRepository.deleteByExamId(examId);
            sessionRepository.deleteByExamId(examId);
            assignmentRepository.deleteByExamId(examId);
            examRepository.deleteById(examId);
        }
    }
}
