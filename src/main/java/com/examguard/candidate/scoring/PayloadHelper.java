package com.examguard.candidate.scoring;

import java.util.Map;
import java.util.Set;

public final class PayloadHelper {

    private static final Set<String> OVERLAY_POSITIONS = Set.of("fixed", "absolute", "sticky");

    private PayloadHelper() {
    }

    /**
     * Server-side allowlist verification: ignores client `allowlisted` hint and checks `attrs["data-exam-ui"]`.
     */
    public static boolean isServerAllowlisted(Map<String, Object> payload) {
        if (payload == null) {
            return false;
        }
        Object attrsObj = payload.get("attrs");
        if (attrsObj instanceof Map<?, ?> attrs) {
            Object uiMarker = attrs.get("data-exam-ui");
            return uiMarker != null && !uiMarker.toString().isBlank();
        }
        return false;
    }

    public static boolean isOverlayPosition(Map<String, Object> payload) {
        String position = getString(payload, "position");
        return position != null && OVERLAY_POSITIONS.contains(position.toLowerCase());
    }

    public static String getString(Map<String, Object> payload, String key) {
        if (payload == null) {
            return null;
        }
        Object val = payload.get(key);
        return val == null ? null : val.toString();
    }

    public static Double getDouble(Map<String, Object> payload, String key) {
        if (payload == null) {
            return null;
        }
        Object val = payload.get(key);
        if (val instanceof Number n) {
            return n.doubleValue();
        }
        if (val instanceof String s && !s.isBlank()) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static Long getLong(Map<String, Object> payload, String key) {
        if (payload == null) {
            return null;
        }
        Object val = payload.get(key);
        if (val instanceof Number n) {
            return n.longValue();
        }
        if (val instanceof String s && !s.isBlank()) {
            try {
                return Long.parseLong(s);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static boolean getBoolean(Map<String, Object> payload, String key) {
        if (payload == null) {
            return false;
        }
        Object val = payload.get(key);
        if (val instanceof Boolean b) {
            return b;
        }
        if (val instanceof String s) {
            return Boolean.parseBoolean(s);
        }
        return false;
    }
}
