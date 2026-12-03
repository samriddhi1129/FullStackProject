package com.examguard.common.event;

import java.util.UUID;

public record SessionChangedEvent(
    UUID sessionId,
    UUID examId
) {
}
