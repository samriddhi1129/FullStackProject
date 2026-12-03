package com.examguard.candidate.dto;

import jakarta.validation.constraints.NotNull;

public record AckNoticeRequest(
    @NotNull(message = "noticeVersion is required")
    Integer noticeVersion
) {
}
