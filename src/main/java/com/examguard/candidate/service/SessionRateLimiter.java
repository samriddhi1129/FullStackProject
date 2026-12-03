package com.examguard.candidate.service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * In-memory per-session token bucket rate limiter: max 10 batches per 10 seconds.
 */
@Component
public class SessionRateLimiter {

    private static final double CAPACITY = 10.0;
    private static final double REFILL_PER_NANOS = 10.0 / 10_000_000_000.0;

    private static final class Bucket {
        double tokens = CAPACITY;
        long lastRefillNanos = System.nanoTime();
    }

    private final ConcurrentHashMap<UUID, Bucket> buckets = new ConcurrentHashMap<>();

    public void checkAndConsume(UUID sessionId) {
        Bucket bucket = buckets.computeIfAbsent(sessionId, id -> new Bucket());
        long now = System.nanoTime();
        synchronized (bucket) {
            long elapsed = Math.max(0L, now - bucket.lastRefillNanos);
            if (elapsed > 0) {
                bucket.tokens = Math.min(CAPACITY, bucket.tokens + elapsed * REFILL_PER_NANOS);
                bucket.lastRefillNanos = now;
            }
            if (bucket.tokens < 1.0) {
                double deficit = 1.0 - bucket.tokens;
                long waitSeconds = (long) Math.ceil(deficit / (REFILL_PER_NANOS * 1_000_000_000.0));
                throw new RateLimitedException(
                    Math.max(1L, waitSeconds),
                    "Signal ingest rate limit exceeded (max 10 batches per 10s)"
                );
            }
            bucket.tokens -= 1.0;
        }
    }

    public void evict(UUID sessionId) {
        buckets.remove(sessionId);
    }
}
