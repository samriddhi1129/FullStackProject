package com.examguard.candidate.scoring;

import com.examguard.common.domain.Severity;

public record ScoringResult(
    int score,
    String ruleId,
    Severity severity,
    String title,
    String summary,
    String selector
) {

    public static ScoringResult benign() {
        return new ScoringResult(0, null, Severity.NONE, null, null, null);
    }
}
