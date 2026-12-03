package com.examguard.candidate.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SignalBatchRequest(
    @NotNull(message = "batchId is required")
    UUID batchId,
    Instant clientSentAt,
    @NotNull(message = "signals list is required")
    List<@Valid @NotNull SignalItemRequest> signals
) {
}
