package com.examguard.common.dto;

import com.examguard.common.domain.AssignmentRole;
import java.time.Instant;
import java.util.UUID;

public record AssignmentDto(
    UUID id,
    UUID examId,
    UserRefDto user,
    AssignmentRole assignmentRole,
    Instant createdAt
) {
}
