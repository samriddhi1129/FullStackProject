package com.examguard.common.dto;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.Review;
import com.examguard.common.domain.Severity;
import com.examguard.common.domain.Signal;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collections;
import java.util.Map;
import org.springframework.data.domain.Page;

public final class DtoMapper {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private DtoMapper() {
    }

    public static AuthUserDto toAuthUser(AppUser user) {
        return new AuthUserDto(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole());
    }

    public static UserRefDto toUserRef(AppUser user) {
        if (user == null) {
            return null;
        }
        return new UserRefDto(user.getId(), user.getUsername(), user.getDisplayName());
    }

    public static ExamDto toExamDto(Exam exam) {
        return new ExamDto(
            exam.getId(),
            exam.getTitle(),
            exam.getDescription(),
            exam.getStatus(),
            exam.getStartsAt(),
            exam.getEndsAt(),
            exam.getDurationMinutes(),
            exam.getNoticeVersion(),
            exam.getNoticeText(),
            exam.getCreatedAt()
        );
    }

    public static AssignmentDto toAssignmentDto(ExamAssignment assignment, AppUser user) {
        return new AssignmentDto(
            assignment.getId(),
            assignment.getExamId(),
            toUserRef(user),
            assignment.getAssignmentRole(),
            assignment.getCreatedAt()
        );
    }

    public static SessionSummaryDto toSessionSummaryDto(
        ExamSession session,
        AppUser candidate,
        Severity maxSeverity,
        boolean redactScores
    ) {
        return new SessionSummaryDto(
            session.getId(),
            session.getExamId(),
            toUserRef(candidate),
            session.getStatus(),
            session.getStartedAt(),
            session.getEndedAt(),
            session.getLastSignalAt(),
            redactScores ? null : session.getRiskScore(),
            session.getSignalCount(),
            redactScores ? null : session.getFlagCount(),
            redactScores ? null : maxSeverity
        );
    }

    public static SignalDto toSignalDto(Signal signal, ObjectMapper objectMapper) {
        Map<String, Object> parsedPayload = parsePayload(signal.getPayload(), objectMapper);
        return new SignalDto(
            signal.getId(),
            signal.getSessionId(),
            signal.getType(),
            signal.getClientTime(),
            signal.getServerTime(),
            parsedPayload,
            signal.getScore(),
            signal.getRuleId(),
            signal.getFlagId()
        );
    }

    public static FlagDto toFlagDto(Flag flag, AppUser candidate) {
        return new FlagDto(
            flag.getId(),
            flag.getSessionId(),
            flag.getExamId(),
            toUserRef(candidate),
            flag.getRuleId(),
            flag.getSeverity(),
            flag.getScore(),
            flag.getStatus(),
            flag.getTitle(),
            flag.getSummary(),
            true,
            flag.getFirstSignalAt(),
            flag.getLastSignalAt(),
            flag.getSignalCount(),
            flag.getCreatedAt(),
            flag.getUpdatedAt()
        );
    }

    public static ReviewDto toReviewDto(Review review, AppUser reviewer) {
        return new ReviewDto(
            review.getId(),
            review.getFlagId(),
            toUserRef(reviewer),
            review.getStatusSet(),
            review.getNote(),
            review.getCreatedAt()
        );
    }

    public static <T> PagedResponse<T> toPagedResponse(Page<T> page) {
        return new PagedResponse<>(
            page.getContent(),
            page.getNumber(),
            page.getSize(),
            page.getTotalElements()
        );
    }

    public static Map<String, Object> parsePayload(String json, ObjectMapper objectMapper) {
        if (json == null || json.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (Exception ex) {
            return Map.of("_raw", json);
        }
    }
}
