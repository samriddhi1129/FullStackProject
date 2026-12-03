package com.examguard.proctor.dto;

import com.examguard.common.domain.FlagStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewFlagRequest(
    @NotNull FlagStatus status,
    @Size(max = 2000) String note
) {
}
