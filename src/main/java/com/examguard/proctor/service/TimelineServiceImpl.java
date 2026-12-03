package com.examguard.proctor.service;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.Review;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.domain.Signal;
import com.examguard.common.dto.DtoMapper;
import com.examguard.common.dto.TimelineItemDto;
import com.examguard.common.dto.TimelineItemKind;
import com.examguard.common.error.ApiException;
import com.examguard.common.error.ErrorCode;
import com.examguard.common.error.NotFoundException;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.ReviewRepository;
import com.examguard.common.repo.SignalRepository;
import com.examguard.common.security.AccessGuard;
import com.examguard.common.security.CurrentUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TimelineServiceImpl implements TimelineService {

    private static final Map<TimelineItemKind, Integer> KIND_ORDER = Map.of(
        TimelineItemKind.NOTICE_ACKED, 0,
        TimelineItemKind.SESSION_STARTED, 1,
        TimelineItemKind.SIGNAL, 2,
        TimelineItemKind.FLAG_CREATED, 3,
        TimelineItemKind.FLAG_UPDATED, 4,
        TimelineItemKind.REVIEW, 5,
        TimelineItemKind.SESSION_ENDED, 6
    );

    private final ExamSessionRepository sessionRepository;
    private final SignalRepository signalRepository;
    private final FlagRepository flagRepository;
    private final ReviewRepository reviewRepository;
    private final AppUserRepository userRepository;
    private final AccessGuard accessGuard;
    private final ObjectMapper objectMapper;

    public TimelineServiceImpl(
        ExamSessionRepository sessionRepository,
        SignalRepository signalRepository,
        FlagRepository flagRepository,
        ReviewRepository reviewRepository,
        AppUserRepository userRepository,
        AccessGuard accessGuard,
        ObjectMapper objectMapper
    ) {
        this.sessionRepository = sessionRepository;
        this.signalRepository = signalRepository;
        this.flagRepository = flagRepository;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
        this.objectMapper = objectMapper;
    }

    @Override
    public List<TimelineItemDto> getSessionTimeline(UUID sessionId, Instant from, Instant to, boolean includeBenign) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApiException(
                ErrorCode.VALIDATION_FAILED,
                HttpStatus.BAD_REQUEST,
                "'from' timestamp must not be after 'to' timestamp"
            );
        }

        ExamSession session = sessionRepository.findById(sessionId)
            .orElseThrow(() -> new NotFoundException("Session not found: " + sessionId));
        accessGuard.assertAssigned(CurrentUser.id(), session.getExamId(), AssignmentRole.PROCTOR);

        List<TimelineItemDto> items = new ArrayList<>();

        if (inRange(session.getNoticeAckedAt(), from, to)) {
            items.add(new TimelineItemDto(
                session.getNoticeAckedAt(),
                TimelineItemKind.NOTICE_ACKED,
                session.getId(),
                "Monitoring notice acknowledged",
                Severity.NONE,
                Map.of("sessionId", session.getId())
            ));
        }

        if (inRange(session.getStartedAt(), from, to)) {
            items.add(new TimelineItemDto(
                session.getStartedAt(),
                TimelineItemKind.SESSION_STARTED,
                session.getId(),
                "Exam session started",
                Severity.NONE,
                Map.of("sessionId", session.getId(), "status", session.getStatus().name())
            ));
        }

        if (inRange(session.getEndedAt(), from, to)) {
            String endLabel = session.getStatus() == SessionStatus.ABANDONED
                ? "Exam session abandoned"
                : "Exam session ended";
            items.add(new TimelineItemDto(
                session.getEndedAt(),
                TimelineItemKind.SESSION_ENDED,
                session.getId(),
                endLabel,
                Severity.NONE,
                Map.of("sessionId", session.getId(), "status", session.getStatus().name())
            ));
        }

        List<Signal> signals = (from != null && to != null)
            ? signalRepository.findBySessionIdAndServerTimeBetweenOrderByServerTimeAsc(sessionId, from, to)
            : signalRepository.findBySessionIdOrderByServerTimeAsc(sessionId);

        for (Signal signal : signals) {
            if (!includeBenign && signal.getScore() <= 0) {
                continue;
            }
            if (!inRange(signal.getServerTime(), from, to)) {
                continue;
            }
            Map<String, Object> payload = new LinkedHashMap<>(DtoMapper.parsePayload(signal.getPayload(), objectMapper));
            payload.put("signalType", signal.getType().name());
            payload.put("score", signal.getScore());
            if (signal.getRuleId() != null) {
                payload.put("ruleId", signal.getRuleId());
            }
            if (signal.getFlagId() != null) {
                payload.put("flagId", signal.getFlagId());
            }
            String label = signal.getRuleId() != null
                ? "Observed signal " + signal.getType() + " (" + signal.getRuleId() + ")"
                : "Observed signal " + signal.getType();
            items.add(new TimelineItemDto(
                signal.getServerTime(),
                TimelineItemKind.SIGNAL,
                signal.getId(),
                label,
                severityFromScore(signal.getScore()),
                payload
            ));
        }

        List<Flag> flags = flagRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);
        Map<UUID, Flag> flagsById = flags.stream().collect(Collectors.toMap(Flag::getId, Function.identity()));

        for (Flag flag : flags) {
            if (inRange(flag.getCreatedAt(), from, to)) {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("ruleId", flag.getRuleId());
                payload.put("score", flag.getScore());
                payload.put("status", flag.getStatus().name());
                payload.put("summary", flag.getSummary());
                payload.put("signalCount", flag.getSignalCount());
                payload.put("advisory", true);
                items.add(new TimelineItemDto(
                    flag.getCreatedAt(),
                    TimelineItemKind.FLAG_CREATED,
                    flag.getId(),
                    flag.getTitle(),
                    flag.getSeverity(),
                    payload
                ));
            }
            if (flag.getUpdatedAt().isAfter(flag.getCreatedAt()) && inRange(flag.getUpdatedAt(), from, to)) {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("ruleId", flag.getRuleId());
                payload.put("score", flag.getScore());
                payload.put("status", flag.getStatus().name());
                payload.put("signalCount", flag.getSignalCount());
                payload.put("advisory", true);
                items.add(new TimelineItemDto(
                    flag.getUpdatedAt(),
                    TimelineItemKind.FLAG_UPDATED,
                    flag.getId(),
                    flag.getTitle() + " updated",
                    flag.getSeverity(),
                    payload
                ));
            }
        }

        if (!flags.isEmpty()) {
            List<UUID> flagIds = flags.stream().map(Flag::getId).toList();
            List<Review> reviews = reviewRepository.findByFlagIdInOrderByCreatedAtAsc(flagIds);
            Set<UUID> reviewerIds = reviews.stream().map(Review::getReviewerId).collect(Collectors.toSet());
            Map<UUID, AppUser> reviewersById = reviewerIds.isEmpty()
                ? Map.of()
                : userRepository.findAllByIdIn(reviewerIds).stream()
                    .collect(Collectors.toMap(AppUser::getId, Function.identity()));

            for (Review review : reviews) {
                if (!inRange(review.getCreatedAt(), from, to)) {
                    continue;
                }
                Flag parentFlag = flagsById.get(review.getFlagId());
                AppUser reviewer = reviewersById.get(review.getReviewerId());
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("flagId", review.getFlagId());
                payload.put("statusSet", review.getStatusSet().name());
                if (review.getNote() != null) {
                    payload.put("note", review.getNote());
                }
                if (reviewer != null) {
                    payload.put("reviewerUsername", reviewer.getUsername());
                    payload.put("reviewerDisplayName", reviewer.getDisplayName());
                }
                items.add(new TimelineItemDto(
                    review.getCreatedAt(),
                    TimelineItemKind.REVIEW,
                    review.getId(),
                    "Review recorded: " + review.getStatusSet(),
                    parentFlag != null ? parentFlag.getSeverity() : Severity.NONE,
                    payload
                ));
            }
        }

        items.sort(
            Comparator.comparing(TimelineItemDto::at)
                .thenComparingInt(item -> KIND_ORDER.getOrDefault(item.kind(), 99))
                .thenComparing(TimelineItemDto::ref)
        );

        return items;
    }

    private static boolean inRange(Instant at, Instant from, Instant to) {
        if (at == null) {
            return false;
        }
        if (from != null && at.isBefore(from)) {
            return false;
        }
        return to == null || !at.isAfter(to);
    }

    private static Severity severityFromScore(int score) {
        if (score <= 0) {
            return Severity.NONE;
        }
        if (score < 25) {
            return Severity.LOW;
        }
        if (score < 50) {
            return Severity.MEDIUM;
        }
        return Severity.HIGH;
    }
}
