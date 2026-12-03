package com.examguard.candidate.service;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Fixed-size striped lock pool for serializing per-session and per-candidate-exam operations
 * without unbounded memory growth.
 */
@Component
public class SessionLockStripes {

    private static final int STRIPE_COUNT = 1024;
    private final ReentrantLock[] locks = new ReentrantLock[STRIPE_COUNT];

    public SessionLockStripes() {
        for (int i = 0; i < STRIPE_COUNT; i++) {
            locks[i] = new ReentrantLock();
        }
    }

    public <T> T withSessionLock(UUID sessionId, Supplier<T> action) {
        return withKeyLock(sessionId, action);
    }

    public <T> T withExamCandidateLock(UUID examId, UUID candidateId, Supplier<T> action) {
        return withKeyLock(Objects.hash(examId, candidateId), action);
    }

    private <T> T withKeyLock(Object key, Supplier<T> action) {
        int index = (Objects.hashCode(key) & Integer.MAX_VALUE) % STRIPE_COUNT;
        ReentrantLock lock = locks[index];
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }
}
