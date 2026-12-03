package com.examguard.proctor.dto;

import com.examguard.common.dto.ExamDto;

public record ProctorExamSummaryDto(
    ExamDto exam,
    long sessionCount,
    long activeSessionCount,
    long openFlagCount,
    long highOpenFlagCount
) {
}
