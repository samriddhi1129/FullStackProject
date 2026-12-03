package com.examguard.common.error;

import java.time.Instant;
import java.util.List;

public record ApiError(
    int status,
    ErrorCode code,
    String message,
    List<FieldIssue> details,
    Instant timestamp
) {

    public record FieldIssue(String field, String issue) {
    }

    public static ApiError of(int status, ErrorCode code, String message) {
        return new ApiError(status, code, message, List.of(), Instant.now());
    }

    public static ApiError of(int status, ErrorCode code, String message, List<FieldIssue> details) {
        return new ApiError(status, code, message, details == null ? List.of() : List.copyOf(details), Instant.now());
    }
}
