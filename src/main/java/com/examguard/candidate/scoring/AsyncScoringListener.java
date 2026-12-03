package com.examguard.candidate.scoring;

import com.examguard.candidate.service.SessionLockStripes;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import com.examguard.common.dto.DtoMapper;
import com.examguard.common.event.FlagRaisedEvent;
import com.examguard.common.event.SessionChangedEvent;
import com.examguard.common.event.SignalsPersistedEvent;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.SignalRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class AsyncScoringListener {

    private static final Logger log = LoggerFactory.getLogger(AsyncScoringListener.class);

    private final ExamSessionRepository sessionRepository;
    private final SignalRepository signalRepository;
    private final FlagRepository flagRepository;
    private final ScoringService scoringService;
    private final ScoringProperties props;
    private final SessionLockStripes lockStripes;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;

    public AsyncScoringListener(
        ExamSessionRepository sessionRepository,
        SignalRepository signalRepository,
        FlagRepository flagRepository,
        ScoringService scoringService,
        ScoringProperties props,
        SessionLockStripes lockStripes,
        ObjectMapper objectMapper,
        TransactionTemplate transactionTemplate,
        ApplicationEventPublisher eventPublisher
    ) {
        this.sessionRepository = sessionRepository;
        this.signalRepository = signalRepository;
        this.flagRepository = flagRepository;
        this.scoringService = scoringService;
        this.props = props;
        this.lockStripes = lockStripes;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
        this.eventPublisher = eventPublisher;
    }

    @Async("scoringExecutor")
    @EventListener
    public void onSignalsPersisted(SignalsPersistedEvent event) {
        try {
            ScoreBatchOutcome outcome = lockStripes.withSessionLock(event.sessionId(), () ->
                transactionTemplate.execute(status -> scoreAndUpdateSession(event))
            );
            if (outcome == null) {
                return;
            }
            for (FlagRaisedEvent flagEvent : outcome.flagEvents()) {
                eventPublisher.publishEvent(flagEvent);
            }
            if (outcome.sessionChanged() != null) {
                eventPublisher.publishEvent(outcome.sessionChanged());
            }
        } catch (Exception ex) {
            log.error("Failed async scoring for session {}", event.sessionId(), ex);
        }
    }

    private ScoreBatchOutcome scoreAndUpdateSession(SignalsPersistedEvent event) {
        ExamSession session = sessionRepository.findById(event.sessionId()).orElse(null);
        if (session == null || event.signalIds().isEmpty()) {
            return null;
        }

        List<Signal> signals = signalRepository.findByIdIn(event.signalIds()).stream()
            .sorted(Comparator.comparing(Signal::getServerTime))
            .toList();
        if (signals.isEmpty()) {
            return null;
        }

        Map<DedupeKey, Flag> batchFlagCache = new HashMap<>();
        Map<UUID, FlagRaisedEvent> raisedEvents = new LinkedHashMap<>();
        List<Signal> dirtySignals = new ArrayList<>();
        long cachedRecentVisHidden = -1L;
        Instant latestSignalAt = session.getLastSignalAt();

        for (Signal signal : signals) {
            Map<String, Object> payload = DtoMapper.parsePayload(signal.getPayload(), objectMapper);
            long visHiddenCount = 0L;
            if (signal.getType() == SignalType.VISIBILITY_HIDDEN) {
                if (cachedRecentVisHidden < 0) {
                    Instant windowStart = signal.getServerTime().minusSeconds(props.getR4bWindowSeconds());
                    cachedRecentVisHidden = signalRepository.countBySessionIdAndTypeAndServerTimeAfter(
                        session.getId(), SignalType.VISIBILITY_HIDDEN, windowStart
                    );
                }
                visHiddenCount = cachedRecentVisHidden;
            }

            ScoringResult result = scoringService.evaluateSignal(signal, new SessionContext(visHiddenCount, payload));
            if (result.score() > 0 && result.ruleId() != null) {
                signal.setScore(result.score());
                signal.setRuleId(result.ruleId());
                FlagOutcome flagOutcome = upsertFlag(session, signal, result, batchFlagCache);
                signal.setFlagId(flagOutcome.flag().getId());
                dirtySignals.add(signal);
                raisedEvents.merge(
                    flagOutcome.flag().getId(),
                    new FlagRaisedEvent(flagOutcome.flag().getId(), session.getExamId(), flagOutcome.created()),
                    (existing, incoming) -> existing.created() ? existing : incoming
                );
            }

            if (latestSignalAt == null || signal.getServerTime().isAfter(latestSignalAt)) {
                latestSignalAt = signal.getServerTime();
            }
        }

        if (!dirtySignals.isEmpty()) {
            signalRepository.saveAll(dirtySignals);
        }

        if (!raisedEvents.isEmpty()) {
            List<Flag> allSessionFlags = flagRepository.findBySessionIdOrderByCreatedAtAsc(session.getId());
            int totalRisk = Math.min(100, allSessionFlags.stream().mapToInt(Flag::getScore).sum());
            session.setFlagCount(allSessionFlags.size());
            session.setRiskScore(totalRisk);
        }
        session.setSignalCount(session.getSignalCount() + signals.size());
        session.setLastSignalAt(latestSignalAt);
        sessionRepository.save(session);

        return new ScoreBatchOutcome(
            new ArrayList<>(raisedEvents.values()),
            new SessionChangedEvent(session.getId(), session.getExamId())
        );
    }

    private FlagOutcome upsertFlag(
        ExamSession session,
        Signal signal,
        ScoringResult result,
        Map<DedupeKey, Flag> batchFlagCache
    ) {
        DedupeKey key = new DedupeKey(result.ruleId(), result.selector());
        Instant windowStart = signal.getServerTime().minusSeconds(props.getFlagDedupeWindowSeconds());

        Flag existing = batchFlagCache.get(key);
        if (existing != null && !existing.getLastSignalAt().isBefore(windowStart)) {
            extendFlag(existing, signal, result);
            Flag saved = flagRepository.save(existing);
            batchFlagCache.put(key, saved);
            return new FlagOutcome(saved, false);
        }

        List<Flag> candidates = flagRepository.findBySessionIdAndRuleIdAndLastSignalAtAfter(
            session.getId(), result.ruleId(), windowStart
        );
        for (Flag candidate : candidates) {
            if (matchesSelector(candidate.getId(), result.selector())) {
                extendFlag(candidate, signal, result);
                Flag saved = flagRepository.save(candidate);
                batchFlagCache.put(key, saved);
                return new FlagOutcome(saved, false);
            }
        }

        Instant now = Instant.now();
        Flag created = new Flag();
        created.setSessionId(session.getId());
        created.setExamId(session.getExamId());
        created.setRuleId(result.ruleId());
        created.setSeverity(result.severity());
        created.setScore(result.score());
        created.setStatus(FlagStatus.OPEN);
        created.setTitle(result.title());
        created.setSummary(result.summary());
        created.setFirstSignalAt(signal.getServerTime());
        created.setLastSignalAt(signal.getServerTime());
        created.setSignalCount(1);
        created.setCreatedAt(now);
        created.setUpdatedAt(now);

        Flag saved = flagRepository.save(created);
        batchFlagCache.put(key, saved);
        return new FlagOutcome(saved, true);
    }

    private void extendFlag(Flag flag, Signal signal, ScoringResult result) {
        if (signal.getServerTime().isAfter(flag.getLastSignalAt())) {
            flag.setLastSignalAt(signal.getServerTime());
        }
        flag.setSignalCount(flag.getSignalCount() + 1);
        if (result.score() > flag.getScore()) {
            flag.setScore(result.score());
            flag.setSeverity(scoringService.severityForScore(result.score()));
            flag.setTitle(result.title());
            flag.setSummary(result.summary());
        }
        flag.setUpdatedAt(Instant.now());
    }

    private boolean matchesSelector(UUID flagId, String targetSelector) {
        List<Signal> linked = signalRepository.findByFlagIdOrderByServerTimeAsc(flagId);
        if (linked.isEmpty()) {
            return targetSelector == null;
        }
        Map<String, Object> firstPayload = DtoMapper.parsePayload(linked.get(0).getPayload(), objectMapper);
        String existingSelector = PayloadHelper.getString(firstPayload, "selector");
        String normalizedExisting = (existingSelector == null || existingSelector.isBlank()) ? null : existingSelector;
        return Objects.equals(normalizedExisting, targetSelector);
    }

    private record DedupeKey(String ruleId, String selector) {
    }

    private record FlagOutcome(Flag flag, boolean created) {
    }

    private record ScoreBatchOutcome(List<FlagRaisedEvent> flagEvents, SessionChangedEvent sessionChanged) {
    }
}
