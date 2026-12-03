package com.examguard.common.dto;

import com.examguard.common.domain.ExamStatus;
import java.time.Instant;
import java.util.UUID;

public record ExamDto(
    UUID id,
    String title,
    String description,
    ExamStatus status,
    Instant startsAt,
    Instant endsAt,
    int durationMinutes,
    int noticeVersion,
    String noticeText,
    Instant createdAt
) {
}
