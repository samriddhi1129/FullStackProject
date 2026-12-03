package com.examguard.common.event;

import java.util.List;
import java.util.UUID;

public record SignalsPersistedEvent(
    UUID sessionId,
    UUID examId,
    List<UUID> signalIds
) {
}
