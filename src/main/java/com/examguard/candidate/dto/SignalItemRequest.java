package com.examguard.candidate.dto;

import com.examguard.common.domain.SignalType;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Map;

public record SignalItemRequest(
    @NotNull(message = "signal type is required")
    SignalType type,
    @NotNull(message = "clientTime is required")
    Instant clientTime,
    @NotNull(message = "seq is required")
    Integer seq,
    Map<String, Object> payload
) {
}
