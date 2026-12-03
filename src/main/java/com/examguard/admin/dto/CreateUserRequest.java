package com.examguard.admin.dto;

import com.examguard.common.domain.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
    @NotBlank(message = "username must not be blank")
    @Size(max = 100, message = "username must be at most 100 characters")
    String username,

    @NotBlank(message = "password must not be blank")
    @Size(min = 8, max = 120, message = "password must be between 8 and 120 characters")
    String password,

    @NotBlank(message = "displayName must not be blank")
    @Size(max = 120, message = "displayName must be at most 120 characters")
    String displayName,

    @NotNull(message = "role is required")
    Role role
) {
}
