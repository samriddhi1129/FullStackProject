package com.examguard.common.dto;

import java.util.UUID;

public record UserRefDto(
    UUID id,
    String username,
    String displayName
) {
}
