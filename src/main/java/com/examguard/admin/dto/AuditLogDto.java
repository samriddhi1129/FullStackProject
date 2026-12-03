package com.examguard.admin.dto;

import java.time.Instant;

public record AuditLogDto(
    Instant at,
    String actor,
    String action,
    String targetType,
    String targetId,
    String detail
) {
}
