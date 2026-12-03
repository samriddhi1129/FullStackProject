package com.examguard.common.dto;

import com.examguard.common.domain.FlagStatus;
import java.time.Instant;
import java.util.UUID;

public record ReviewDto(
    UUID id,
    UUID flagId,
    UserRefDto reviewer,
    FlagStatus statusSet,
    String note,
    Instant createdAt
) {
}
