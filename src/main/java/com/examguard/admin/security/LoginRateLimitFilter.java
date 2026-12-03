package com.examguard.admin.security;

import com.examguard.common.error.ApiError;
import com.examguard.common.error.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Protects {@code POST /api/auth/login} against credential brute-force attacks by
 * rate-limiting repeated failed login attempts per (IP, username) and per IP.
 * Successful logins are never throttled so high-concurrency load tests can authenticate freely.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private static final String LOGIN_PATH = "/api/auth/login";
    private static final int MAX_CACHED_BODY_BYTES = 4096;
    private static final int MAX_TRACKED_KEYS = 10_000;

    private final LoginRateLimitProperties properties;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Deque<Long>> userFailures = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Deque<Long>> ipFailures = new ConcurrentHashMap<>();

    public LoginRateLimitFilter(LoginRateLimitProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        String ctx = request.getContextPath();
        if (ctx != null && !ctx.isEmpty() && path.startsWith(ctx)) {
            path = path.substring(ctx.length());
        }
        return !properties.isEnabled()
            || !HttpMethod.POST.matches(request.getMethod())
            || !LOGIN_PATH.equals(path);
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_CACHED_BODY_BYTES);
        CachedBodyRequest wrapped = new CachedBodyRequest(request, body);

        String clientIp = resolveClientIp(request);
        String username = extractUsername(body);
        String userKey = username == null ? null : clientIp + ":" + username.toLowerCase(Locale.ROOT);

        long nowMs = System.currentTimeMillis();
        long retryAfterSec = checkBlocked(clientIp, userKey, nowMs);
        if (retryAfterSec > 0) {
            writeRateLimited(response, retryAfterSec);
            return;
        }

        filterChain.doFilter(wrapped, response);

        int status = response.getStatus();
        if (status == HttpStatus.OK.value()) {
            if (userKey != null) {
                userFailures.remove(userKey);
            }
        } else if (status == HttpStatus.UNAUTHORIZED.value()) {
            long recordedAt = System.currentTimeMillis();
            if (userKey != null) {
                recordFailure(userFailures, userKey, recordedAt);
            }
            recordFailure(ipFailures, clientIp, recordedAt);
        }
    }

    public void reset() {
        userFailures.clear();
        ipFailures.clear();
    }

    private long checkBlocked(String clientIp, String userKey, long nowMs) {
        long windowMs = Math.max(1, properties.getWindowSeconds()) * 1000L;
        long ipRetry = retryAfterSeconds(ipFailures, clientIp, properties.getMaxFailuresPerIp(), nowMs, windowMs);
        if (ipRetry > 0) {
            return ipRetry;
        }
        if (userKey != null) {
            return retryAfterSeconds(userFailures, userKey, properties.getMaxFailuresPerUser(), nowMs, windowMs);
        }
        return 0;
    }

    private static long retryAfterSeconds(
        ConcurrentHashMap<String, Deque<Long>> store,
        String key,
        int maxFailures,
        long nowMs,
        long windowMs
    ) {
        Deque<Long> timestamps = store.get(key);
        if (timestamps == null) {
            return 0;
        }
        synchronized (timestamps) {
            prune(timestamps, nowMs - windowMs);
            if (timestamps.size() < maxFailures) {
                return 0;
            }
            Long oldest = timestamps.peekFirst();
            if (oldest == null) {
                return 0;
            }
            long remainingMs = Math.max(1000L, (oldest + windowMs) - nowMs);
            return (remainingMs + 999L) / 1000L;
        }
    }

    private void recordFailure(ConcurrentHashMap<String, Deque<Long>> store, String key, long nowMs) {
        if (store.size() >= MAX_TRACKED_KEYS) {
            store.clear();
        }
        long windowMs = Math.max(1, properties.getWindowSeconds()) * 1000L;
        Deque<Long> deque = store.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (deque) {
            prune(deque, nowMs - windowMs);
            deque.addLast(nowMs);
        }
    }

    private static void prune(Deque<Long> deque, long cutoffMs) {
        while (!deque.isEmpty() && deque.peekFirst() < cutoffMs) {
            deque.removeFirst();
        }
    }

    private String extractUsername(byte[] body) {
        if (body == null || body.length == 0) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            JsonNode uname = node.get("username");
            if (uname != null && uname.isTextual() && !uname.asText().isBlank()) {
                return uname.asText().trim();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }

    private void writeRateLimited(HttpServletResponse response, long retryAfterSec) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(retryAfterSec));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(
            response.getWriter(),
            ApiError.of(
                HttpStatus.TOO_MANY_REQUESTS.value(),
                ErrorCode.RATE_LIMITED,
                "Too many failed login attempts. Retry after " + retryAfterSec + "s"
            )
        );
    }

    private static final class CachedBodyRequest extends HttpServletRequestWrapper {

        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream bais = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return bais.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                }

                @Override
                public int read() {
                    return bais.read();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
