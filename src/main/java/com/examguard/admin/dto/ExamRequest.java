package com.examguard.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record ExamRequest(
    @NotBlank(message = "title must not be blank")
    @Size(max = 120, message = "title must be at most 120 characters")
    String title,

    @Size(max = 4000, message = "description must be at most 4000 characters")
    String description,

    Instant startsAt,

    Instant endsAt,

    @NotNull(message = "durationMinutes is required")
    @Min(value = 5, message = "durationMinutes must be at least 5")
    @Max(value = 480, message = "durationMinutes must be at most 480")
    Integer durationMinutes,

    @NotBlank(message = "noticeText must not be blank")
    @Size(min = 20, max = 4000, message = "noticeText must be between 20 and 4000 characters")
    String noticeText
) {
}
