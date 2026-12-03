package com.examguard.candidate.scoring;

public record RuleHit(
    String ruleId,
    int points,
    boolean additive,
    String title,
    String summary
) {
}
