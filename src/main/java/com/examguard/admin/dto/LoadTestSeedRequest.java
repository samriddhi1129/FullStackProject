package com.examguard.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record LoadTestSeedRequest(
    @Min(value = 1, message = "sessions must be at least 1")
    @Max(value = 2000, message = "sessions must be at most 2000")
    Integer sessions,

    @Min(value = 1, message = "proctors must be at least 1")
    @Max(value = 50, message = "proctors must be at most 50")
    Integer proctors,

    @Size(max = 120, message = "examTitle must be at most 120 characters")
    String examTitle
) {
    public int resolvedSessions() {
        return sessions == null ? 500 : sessions;
    }

    public int resolvedProctors() {
        return proctors == null ? 3 : proctors;
    }

    public String resolvedExamTitle() {
        return (examTitle == null || examTitle.isBlank())
            ? "Synthetic Load Test Exam"
            : examTitle.trim();
    }
}
