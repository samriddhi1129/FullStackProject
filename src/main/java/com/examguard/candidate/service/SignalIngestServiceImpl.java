package com.examguard.candidate.service;

import com.examguard.candidate.dto.SignalBatchRequest;
import com.examguard.candidate.dto.SignalBatchResponse;
import com.examguard.candidate.dto.SignalItemRequest;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Signal;
import com.examguard.common.error.ApiError;
import com.examguard.common.error.ApiException;
import com.examguard.common.error.ConflictException;
import com.examguard.common.error.ErrorCode;
import com.examguard.common.error.ForbiddenException;
import com.examguard.common.error.NotFoundException;
import com.examguard.common.event.SignalsPersistedEvent;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.SignalRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SignalIngestServiceImpl implements SignalIngestService {

    public static final int MAX_SIGNALS_PER_BATCH = 100;
    public static final int MAX_SIGNAL_PAYLOAD_BYTES = 4 * 1024;
    private static final long MAX_CLOCK_SKEW_SECONDS = 600L;

    /**
     * Privacy hard-stop keys that must never be persisted even if sent by a client.
     */
    private static final Set<String> FORBIDDEN_PAYLOAD_KEYS = Set.of(
        "keystrokes", "keys", "clipboard", "clipboardText",
        "screenshot", "screenshots", "imageData", "dataUrl",
        "otherTabs", "tabUrls", "textContent", "innerText"
    );

    private final ExamSessionRepository sessionRepository;
    private final SignalRepository signalRepository;
    private final SessionLockStripes lockStripes;
    private final SessionRateLimiter rateLimiter;
    private final SessionSequenceTracker sequenceTracker;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;

    public SignalIngestServiceImpl(
        ExamSessionRepository sessionRepository,
        SignalRepository signalRepository,
        SessionLockStripes lockStripes,
        SessionRateLimiter rateLimiter,
        SessionSequenceTracker sequenceTracker,
        ObjectMapper objectMapper,
        TransactionTemplate transactionTemplate,
        ApplicationEventPublisher eventPublisher
    ) {
        this.sessionRepository = sessionRepository;
        this.signalRepository = signalRepository;
        this.lockStripes = lockStripes;
        this.rateLimiter = rateLimiter;
        this.sequenceTracker = sequenceTracker;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public SignalBatchResponse ingestBatch(UUID sessionId, UUID candidateId, SignalBatchRequest request) {
        ExamSession session = sessionRepository.findById(sessionId)
            .orElseThrow(() -> new NotFoundException("Session not found: " + sessionId));

        if (!session.getCandidateId().equals(candidateId)) {
            throw new ForbiddenException("Session belongs to another candidate");
        }

        if (session.getStatus() == SessionStatus.CREATED || session.getNoticeAckedAt() == null) {
            throw new ForbiddenException(
                ErrorCode.NOTICE_NOT_ACKNOWLEDGED,
                "Monitoring notice must be acknowledged before sending signals"
            );
        }

        if (session.getStatus() == SessionStatus.ENDED || session.getStatus() == SessionStatus.ABANDONED) {
            throw new ConflictException(ErrorCode.SESSION_CLOSED, "Session is already closed");
        }

        if (request.signals().size() > MAX_SIGNALS_PER_BATCH) {
            throw new ApiException(
                ErrorCode.PAYLOAD_TOO_LARGE,
                HttpStatus.PAYLOAD_TOO_LARGE,
                "Batch exceeds maximum of " + MAX_SIGNALS_PER_BATCH + " signals"
            );
        }

        rateLimiter.checkAndConsume(sessionId);

        Instant now = Instant.now();
        List<PreparedSignal> prepared = prepareSignals(sessionId, request.signals(), now);

        PersistResult result = lockStripes.withSessionLock(sessionId, () ->
            transactionTemplate.execute(txStatus -> doPersistBatch(sessionId, session.getExamId(), request.batchId(), prepared))
        );

        if (!result.duplicate() && !result.signalIds().isEmpty()) {
            eventPublisher.publishEvent(new SignalsPersistedEvent(sessionId, session.getExamId(), result.signalIds()));
        }

        return new SignalBatchResponse(result.accepted(), result.duplicate(), result.nextExpectedSeq());
    }

    private List<PreparedSignal> prepareSignals(UUID sessionId, List<SignalItemRequest> items, Instant now) {
        List<PreparedSignal> prepared = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            SignalItemRequest item = items.get(i);
            Map<String, Object> sanitized = sanitizePayload(item.payload());

            long skewSeconds = Math.abs(Duration.between(item.clientTime(), now).toSeconds());
            if (skewSeconds > MAX_CLOCK_SKEW_SECONDS) {
                sanitized.put("_skew", true);
            }

            // Preserve intra-batch serverTime ordering cleanly
            Instant serverTime = now.plusNanos(i * 1_000L);
            prepared.add(new PreparedSignal(item.type(), item.clientTime(), serverTime, item.seq(), sanitized, i));
        }
        return prepared;
    }

    private PersistResult doPersistBatch(
        UUID sessionId,
        UUID examId,
        UUID batchId,
        List<PreparedSignal> prepared
    ) {
        if (signalRepository.existsBySessionIdAndBatchId(sessionId, batchId)) {
            return new PersistResult(0, true, sequenceTracker.currentNextExpectedSeq(sessionId), List.of());
        }

        if (prepared.isEmpty()) {
            return new PersistResult(0, false, sequenceTracker.currentNextExpectedSeq(sessionId), List.of());
        }

        List<Signal> entities = new ArrayList<>(prepared.size());
        for (PreparedSignal item : prepared) {
            Map<String, Object> payload = new LinkedHashMap<>(item.payload());
            SessionSequenceTracker.SeqCheck seqCheck = sequenceTracker.recordAndCheck(sessionId, item.seq());
            if (seqCheck.gap()) {
                payload.put("_seqGap", true);
            }
            if (seqCheck.outOfOrder()) {
                payload.put("_outOfOrder", true);
            }

            String payloadJson = serializeAndValidateSize(payload, item.index());

            Signal signal = new Signal();
            signal.setSessionId(sessionId);
            signal.setBatchId(batchId);
            signal.setType(item.type());
            signal.setClientTime(item.clientTime());
            signal.setServerTime(item.serverTime());
            signal.setPayload(payloadJson);
            signal.setScore(0);
            entities.add(signal);
        }

        List<Signal> saved = signalRepository.saveAll(entities);
        List<UUID> signalIds = saved.stream().map(Signal::getId).toList();
        return new PersistResult(saved.size(), false, sequenceTracker.currentNextExpectedSeq(sessionId), signalIds);
    }

    private static Map<String, Object> sanitizePayload(Map<String, Object> raw) {
        Map<String, Object> copy = new LinkedHashMap<>();
        if (raw == null) {
            return copy;
        }
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            if (entry.getKey() != null && !FORBIDDEN_PAYLOAD_KEYS.contains(entry.getKey())) {
                copy.put(entry.getKey(), entry.getValue());
            }
        }
        return copy;
    }

    private String serializeAndValidateSize(Map<String, Object> payload, int index) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            if (json.getBytes(StandardCharsets.UTF_8).length > MAX_SIGNAL_PAYLOAD_BYTES) {
                throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    HttpStatus.BAD_REQUEST,
                    "Signal payload exceeds 4 KB limit",
                    List.of(new ApiError.FieldIssue("signals[" + index + "].payload", "exceeds 4 KB limit"))
                );
            }
            return json;
        } catch (JsonProcessingException ex) {
            throw new ApiException(
                ErrorCode.VALIDATION_FAILED,
                HttpStatus.BAD_REQUEST,
                "Invalid signal payload",
                List.of(new ApiError.FieldIssue("signals[" + index + "].payload", "cannot serialize to JSON"))
            );
        }
    }

    private record PreparedSignal(
        com.examguard.common.domain.SignalType type,
        Instant clientTime,
        Instant serverTime,
        int seq,
        Map<String, Object> payload,
        int index
    ) {
    }

    private record PersistResult(
        int accepted,
        boolean duplicate,
        int nextExpectedSeq,
        List<UUID> signalIds
    ) {
    }
}
