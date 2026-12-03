package com.examguard.common.dto;

import java.time.Instant;
import java.util.UUID;

public record WsEventEnvelope(
    WsEventType type,
    UUID examId,
    Instant at,
    FlagDto flag,
    SessionSummaryDto session
) {
}
