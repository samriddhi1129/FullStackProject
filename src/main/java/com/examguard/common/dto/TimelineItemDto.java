package com.examguard.common.dto;

import com.examguard.common.domain.Severity;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record TimelineItemDto(
    Instant at,
    TimelineItemKind kind,
    UUID ref,
    String label,
    Severity severity,
    Map<String, Object> payload
) {
}
