package com.examguard.proctor.service;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.Severity;
import com.examguard.common.dto.DtoMapper;
import com.examguard.common.dto.FlagDto;
import com.examguard.common.dto.SessionSummaryDto;
import com.examguard.common.dto.WsEventEnvelope;
import com.examguard.common.dto.WsEventType;
import com.examguard.common.event.FlagRaisedEvent;
import com.examguard.common.event.FlagReviewedEvent;
import com.examguard.common.event.SessionChangedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.proctor.repo.ProctorFlagRepository;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class ProctorBroadcastServiceImpl implements ProctorBroadcastService {

    private static final Logger log = LoggerFactory.getLogger(ProctorBroadcastServiceImpl.class);

    private final FlagRepository flagRepository;
    private final ProctorFlagRepository proctorFlagRepository;
    private final ExamSessionRepository sessionRepository;
    private final AppUserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final long sessionThrottleMs;
    private final long throttleEntryTtlMs;

    private final ConcurrentHashMap<UUID, ThrottleEntry> sessionThrottles = new ConcurrentHashMap<>();
    private final ScheduledExecutorService throttleScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "session-throttle-flush");
        t.setDaemon(true);
        return t;
    });

    public ProctorBroadcastServiceImpl(
        FlagRepository flagRepository,
        ProctorFlagRepository proctorFlagRepository,
        ExamSessionRepository sessionRepository,
        AppUserRepository userRepository,
        SimpMessagingTemplate messagingTemplate,
        @Value("${examguard.proctor.broadcast.session-throttle-ms:1000}") long sessionThrottleMs,
        @Value("${examguard.proctor.broadcast.throttle-entry-ttl-ms:60000}") long throttleEntryTtlMs
    ) {
        this.flagRepository = flagRepository;
        this.proctorFlagRepository = proctorFlagRepository;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
        this.sessionThrottleMs = Math.max(0L, sessionThrottleMs);
        this.throttleEntryTtlMs = Math.max(50L, throttleEntryTtlMs);
    }

    @PreDestroy
    public void shutdown() {
        throttleScheduler.shutdownNow();
    }

    @Override
    @Async("broadcastExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onFlagRaised(FlagRaisedEvent event) {
        WsEventType eventType = event.created() ? WsEventType.FLAG_CREATED : WsEventType.FLAG_UPDATED;
        sendFlagEvent(event.flagId(), event.examId(), eventType);
    }

    @Override
    @Async("broadcastExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onFlagReviewed(FlagReviewedEvent event) {
        sendFlagEvent(event.flagId(), event.examId(), WsEventType.FLAG_REVIEWED);
    }

    @Override
    @Async("broadcastExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSessionChanged(SessionChangedEvent event) {
        if (sessionThrottleMs == 0L) {
            sendSessionEvent(event.sessionId(), event.examId());
            return;
        }

        long now = System.currentTimeMillis();
        AtomicBoolean sendNow = new AtomicBoolean(false);
        AtomicBoolean scheduleFlush = new AtomicBoolean(false);
        AtomicLong delayMs = new AtomicLong(0L);

        sessionThrottles.compute(event.sessionId(), (sessionId, existing) -> {
            ThrottleEntry entry = existing != null ? existing : new ThrottleEntry(event.examId());
            entry.examId = event.examId();
            long elapsed = now - entry.lastSentMs;
            if (!entry.pending && (entry.lastSentMs == 0L || elapsed >= sessionThrottleMs)) {
                entry.lastSentMs = now;
                sendNow.set(true);
            } else if (!entry.pending) {
                entry.pending = true;
                scheduleFlush.set(true);
                delayMs.set(Math.max(1L, sessionThrottleMs - elapsed));
            }
            return entry;
        });

        if (sendNow.get()) {
            sendSessionEvent(event.sessionId(), event.examId());
        } else if (scheduleFlush.get()) {
            throttleScheduler.schedule(() -> flushSession(event.sessionId()), delayMs.get(), TimeUnit.MILLISECONDS);
        }
    }

    @Override
    public int throttleMapSize() {
        return sessionThrottles.size();
    }

    @Override
    @Scheduled(fixedDelay = 30_000)
    public int evictExpiredThrottleEntries() {
        long now = System.currentTimeMillis();
        int removed = 0;
        for (UUID sessionId : sessionThrottles.keySet()) {
            AtomicBoolean wasRemoved = new AtomicBoolean(false);
            sessionThrottles.computeIfPresent(sessionId, (id, entry) -> {
                if (!entry.pending && (now - entry.lastSentMs) >= throttleEntryTtlMs) {
                    wasRemoved.set(true);
                    return null;
                }
                return entry;
            });
            if (wasRemoved.get()) {
                removed++;
            }
        }
        return removed;
    }

    private void flushSession(UUID sessionId) {
        AtomicReference<UUID> examIdRef = new AtomicReference<>();
        long now = System.currentTimeMillis();

        sessionThrottles.computeIfPresent(sessionId, (id, entry) -> {
            if (!entry.pending) {
                return entry;
            }
            entry.pending = false;
            entry.lastSentMs = now;
            examIdRef.set(entry.examId);
            return entry;
        });

        UUID examId = examIdRef.get();
        if (examId != null) {
            sendSessionEvent(sessionId, examId);
        }
    }

    private void sendFlagEvent(UUID flagId, UUID examId, WsEventType eventType) {
        Flag flag = flagRepository.findById(flagId).orElse(null);
        if (flag == null) {
            log.warn("Skipping {} broadcast: flag {} not found", eventType, flagId);
            return;
        }
        ExamSession session = sessionRepository.findById(flag.getSessionId()).orElse(null);
        AppUser candidate = session == null
            ? null
            : userRepository.findById(session.getCandidateId()).orElse(null);

        FlagDto flagDto = DtoMapper.toFlagDto(flag, candidate);
        WsEventEnvelope envelope = new WsEventEnvelope(eventType, examId, Instant.now(), flagDto, null);
        messagingTemplate.convertAndSend("/topic/exams/" + examId + "/flags", envelope);
    }

    private void sendSessionEvent(UUID sessionId, UUID examId) {
        ExamSession session = sessionRepository.findById(sessionId).orElse(null);
        if (session == null) {
            log.warn("Skipping SESSION_UPDATED broadcast: session {} not found", sessionId);
            return;
        }
        AppUser candidate = userRepository.findById(session.getCandidateId()).orElse(null);
        Severity maxSeverity = Severity.NONE;
        for (Object[] row : proctorFlagRepository.findDistinctSessionSeverities(List.of(sessionId))) {
            Severity severity = (Severity) row[1];
            if (severity != null && severity.ordinal() > maxSeverity.ordinal()) {
                maxSeverity = severity;
            }
        }

        SessionSummaryDto summaryDto = DtoMapper.toSessionSummaryDto(session, candidate, maxSeverity, false);
        WsEventEnvelope envelope = new WsEventEnvelope(
            WsEventType.SESSION_UPDATED, examId, Instant.now(), null, summaryDto
        );
        messagingTemplate.convertAndSend("/topic/exams/" + examId + "/sessions", envelope);
    }

    private static final class ThrottleEntry {
        UUID examId;
        long lastSentMs;
        boolean pending;

        ThrottleEntry(UUID examId) {
            this.examId = examId;
        }
    }
}
