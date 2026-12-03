package com.examguard.candidate.controller;

import com.examguard.candidate.service.RateLimitedException;
import com.examguard.common.error.ApiError;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = SignalIngestController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CandidateExceptionHandler {

    @ExceptionHandler(RateLimitedException.class)
    public ResponseEntity<ApiError> handleRateLimited(RateLimitedException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
            .header("Retry-After", String.valueOf(ex.getRetryAfterSeconds()))
            .body(ApiError.of(HttpStatus.TOO_MANY_REQUESTS.value(), ex.getCode(), ex.getMessage(), ex.getDetails()));
    }
}
