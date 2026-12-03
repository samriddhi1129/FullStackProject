package com.examguard.candidate.dto;

public record StartSessionResult(
    StartSessionResponse response,
    boolean created
) {
}
