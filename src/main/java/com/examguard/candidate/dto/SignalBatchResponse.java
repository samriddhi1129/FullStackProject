package com.examguard.candidate.dto;

public record SignalBatchResponse(
    int accepted,
    boolean duplicate,
    int nextExpectedSeq
) {
}
