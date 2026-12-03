package com.examguard.admin.dto;

import com.examguard.common.dto.ExamDto;
import java.util.Map;

public record ExamOverviewDto(
    ExamDto exam,
    long proctorCount,
    long candidateCount,
    long sessionCount,
    long activeSessionCount,
    Map<String, Long> flagCounts,
    Map<String, Long> severityCounts
) {
}
