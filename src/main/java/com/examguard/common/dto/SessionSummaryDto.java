package com.examguard.common.dto;

import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import java.time.Instant;
import java.util.UUID;

public record SessionSummaryDto(
    UUID id,
    UUID examId,
    UserRefDto candidate,
    SessionStatus status,
    Instant startedAt,
    Instant endedAt,
    Instant lastSignalAt,
    Integer riskScore,
    int signalCount,
    Integer flagCount,
    Severity maxSeverity
) {
}
