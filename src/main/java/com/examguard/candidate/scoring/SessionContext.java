package com.examguard.candidate.scoring;

import java.util.Collections;
import java.util.Map;

public record SessionContext(
    long recentVisibilityHiddenCount,
    Map<String, Object> payload
) {

    public SessionContext(long recentVisibilityHiddenCount, Map<String, Object> payload) {
        this.recentVisibilityHiddenCount = recentVisibilityHiddenCount;
        this.payload = payload == null ? Collections.emptyMap() : payload;
    }

    public static SessionContext empty() {
        return new SessionContext(0L, Collections.emptyMap());
    }
}
