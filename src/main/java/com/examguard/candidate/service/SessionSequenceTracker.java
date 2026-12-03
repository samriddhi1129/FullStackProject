package com.examguard.candidate.service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Tracks per-session signal sequence numbers to report nextExpectedSeq and detect gaps/out-of-order signals.
 * Callers must hold the session striped lock when invoking mutating methods.
 */
@Component
public class SessionSequenceTracker {

    public record SeqCheck(boolean gap, boolean outOfOrder, int expectedSeq) {
    }

    private static final class SeqState {
        boolean initialized;
        int nextExpectedSeq = 1;
    }

    private final ConcurrentHashMap<UUID, SeqState> states = new ConcurrentHashMap<>();

    public SeqCheck recordAndCheck(UUID sessionId, int seq) {
        SeqState state = states.computeIfAbsent(sessionId, id -> new SeqState());
        if (!state.initialized) {
            state.initialized = true;
            state.nextExpectedSeq = seq + 1;
            return new SeqCheck(false, false, seq);
        }
        int expected = state.nextExpectedSeq;
        boolean gap = seq > expected;
        boolean outOfOrder = seq < expected;
        if (seq >= expected) {
            state.nextExpectedSeq = seq + 1;
        }
        return new SeqCheck(gap, outOfOrder, expected);
    }

    public int currentNextExpectedSeq(UUID sessionId) {
        SeqState state = states.get(sessionId);
        return state == null ? 1 : state.nextExpectedSeq;
    }

    public void evict(UUID sessionId) {
        states.remove(sessionId);
    }
}
