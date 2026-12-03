package com.examguard.admin.dto;

import com.examguard.common.domain.AssignmentRole;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record AssignUserRequest(
    @NotNull(message = "userId is required")
    UUID userId,

    @NotNull(message = "assignmentRole is required")
    AssignmentRole assignmentRole
) {
}
