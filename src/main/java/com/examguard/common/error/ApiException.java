package com.examguard.common.error;

import java.util.List;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final HttpStatus status;
    private final List<ApiError.FieldIssue> details;

    public ApiException(ErrorCode code, HttpStatus status, String message) {
        this(code, status, message, List.of());
    }

    public ApiException(ErrorCode code, HttpStatus status, String message, List<ApiError.FieldIssue> details) {
        super(message);
        this.code = code;
        this.status = status;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public ErrorCode getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public List<ApiError.FieldIssue> getDetails() {
        return details;
    }

    public static ApiException notImplemented(String endpoint) {
        return new ApiException(ErrorCode.NOT_IMPLEMENTED, HttpStatus.NOT_IMPLEMENTED,
            "Endpoint not yet implemented: " + endpoint);
    }
}
