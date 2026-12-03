package com.examguard.common.event;

import java.util.UUID;

public record FlagReviewedEvent(
    UUID flagId,
    UUID examId,
    UUID reviewId
) {
}
