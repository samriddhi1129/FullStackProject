package com.examguard.candidate.dto;

import com.examguard.common.domain.SessionStatus;
import java.util.UUID;

public record StartSessionResponse(
    UUID sessionId,
    SessionStatus status,
    int noticeVersion,
    String noticeText,
    boolean requiresAck
) {
}
