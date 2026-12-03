package com.examguard.admin.dto;

import com.examguard.common.domain.ExamStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateExamStatusRequest(
    @NotNull(message = "status is required")
    ExamStatus status
) {
}
