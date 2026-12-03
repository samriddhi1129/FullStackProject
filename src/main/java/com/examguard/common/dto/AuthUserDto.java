package com.examguard.common.dto;

import com.examguard.common.domain.Role;
import java.util.UUID;

public record AuthUserDto(
    UUID id,
    String username,
    String displayName,
    Role role
) {
}
