package com.examguard.common.dto;

import com.examguard.common.domain.SignalType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record SignalDto(
    UUID id,
    UUID sessionId,
    SignalType type,
    Instant clientTime,
    Instant serverTime,
    Map<String, Object> payload,
    int score,
    String ruleId,
    UUID flagId
) {
}
