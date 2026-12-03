package com.examguard.common.event;

import java.util.UUID;

public record FlagRaisedEvent(
    UUID flagId,
    UUID examId,
    boolean created
) {
}
