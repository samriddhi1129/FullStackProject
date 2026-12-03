package com.examguard.proctor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddFlagNoteRequest(
    @NotBlank @Size(min = 1, max = 2000) String note
) {
}
