package com.examguard.common.dto;

import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.Severity;
import java.time.Instant;
import java.util.UUID;

public record FlagDto(
    UUID id,
    UUID sessionId,
    UUID examId,
    UserRefDto candidate,
    String ruleId,
    Severity severity,
    int score,
    FlagStatus status,
    String title,
    String summary,
    boolean advisory,
    Instant firstSignalAt,
    Instant lastSignalAt,
    int signalCount,
    Instant createdAt,
    Instant updatedAt
) {
}
