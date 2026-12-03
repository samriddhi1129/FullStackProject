package com.examguard.candidate.service;

import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.event.SessionChangedEvent;
import com.examguard.common.repo.ExamSessionRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class SessionAbandonJob {

    private final ExamSessionRepository sessionRepository;
    private final SessionLockStripes lockStripes;
    private final SessionRateLimiter rateLimiter;
    private final SessionSequenceTracker sequenceTracker;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final long abandonTimeoutSeconds;

    public SessionAbandonJob(
        ExamSessionRepository sessionRepository,
        SessionLockStripes lockStripes,
        SessionRateLimiter rateLimiter,
        SessionSequenceTracker sequenceTracker,
        TransactionTemplate transactionTemplate,
        ApplicationEventPublisher eventPublisher,
        @Value("${examguard.candidate.abandon-timeout-seconds:300}") long abandonTimeoutSeconds
    ) {
        this.sessionRepository = sessionRepository;
        this.lockStripes = lockStripes;
        this.rateLimiter = rateLimiter;
        this.sequenceTracker = sequenceTracker;
        this.transactionTemplate = transactionTemplate;
        this.eventPublisher = eventPublisher;
        this.abandonTimeoutSeconds = abandonTimeoutSeconds;
    }

    @Scheduled(fixedDelayString = "${examguard.candidate.abandon-check-interval-ms:60000}")
    public void abandonStaleSessions() {
        Instant cutoff = Instant.now().minusSeconds(abandonTimeoutSeconds);
        abandonSessionsBefore(cutoff);
    }

    public int abandonSessionsBefore(Instant cutoff) {
        List<ExamSession> stale = sessionRepository.findByStatusAndLastSignalAtBefore(SessionStatus.ACTIVE, cutoff);
        int abandonedCount = 0;
        for (ExamSession candidate : stale) {
            UUID sessionId = candidate.getId();
            SessionChangedEvent event = lockStripes.withSessionLock(sessionId, () ->
                transactionTemplate.execute(txStatus -> {
                    ExamSession session = sessionRepository.findById(sessionId).orElse(null);
                    if (session == null
                        || session.getStatus() != SessionStatus.ACTIVE
                        || session.getLastSignalAt() == null
                        || !session.getLastSignalAt().isBefore(cutoff)) {
                        return null;
                    }
                    session.setStatus(SessionStatus.ABANDONED);
                    session.setEndedAt(Instant.now());
                    sessionRepository.save(session);
                    rateLimiter.evict(sessionId);
                    sequenceTracker.evict(sessionId);
                    return new SessionChangedEvent(session.getId(), session.getExamId());
                })
            );
            if (event != null) {
                eventPublisher.publishEvent(event);
                abandonedCount++;
            }
        }
        return abandonedCount;
    }
}
