package com.examguard.candidate.dto;

import com.examguard.common.config.DemoQuestions;
import java.time.Instant;
import java.util.List;

public record ExamPaperResponse(
    String examTitle,
    int durationMinutes,
    Instant endsAt,
    List<DemoQuestions.DemoQuestion> questions
) {
}
