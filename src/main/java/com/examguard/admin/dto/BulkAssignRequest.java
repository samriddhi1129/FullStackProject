package com.examguard.admin.dto;

import com.examguard.common.domain.AssignmentRole;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record BulkAssignRequest(
    @NotNull(message = "userIds is required")
    List<UUID> userIds,

    @NotNull(message = "assignmentRole is required")
    AssignmentRole assignmentRole
) {
}
