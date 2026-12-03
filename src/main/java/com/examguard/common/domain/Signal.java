package com.examguard.common.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "signal",
    indexes = {
        @Index(name = "idx_signal_session_server_time", columnList = "session_id, server_time"),
        @Index(name = "idx_signal_batch_session", columnList = "batch_id, session_id"),
        @Index(name = "idx_signal_flag_id", columnList = "flag_id")
    }
)
public class Signal {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "batch_id", nullable = false)
    private UUID batchId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SignalType type;

    @Column(name = "client_time", nullable = false)
    private Instant clientTime;

    @Column(name = "server_time", nullable = false)
    private Instant serverTime;

    @Column(nullable = false, length = 8192)
    private String payload;

    @Column(nullable = false)
    private int score;

    @Column(name = "rule_id", length = 64)
    private String ruleId;

    @Column(name = "flag_id")
    private UUID flagId;

    public Signal() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public void setSessionId(UUID sessionId) {
        this.sessionId = sessionId;
    }

    public UUID getBatchId() {
        return batchId;
    }

    public void setBatchId(UUID batchId) {
        this.batchId = batchId;
    }

    public SignalType getType() {
        return type;
    }

    public void setType(SignalType type) {
        this.type = type;
    }

    public Instant getClientTime() {
        return clientTime;
    }

    public void setClientTime(Instant clientTime) {
        this.clientTime = clientTime;
    }

    public Instant getServerTime() {
        return serverTime;
    }

    public void setServerTime(Instant serverTime) {
        this.serverTime = serverTime;
    }

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
    }

    public int getScore() {
        return score;
    }

    public void setScore(int score) {
        this.score = score;
    }

    public String getRuleId() {
        return ruleId;
    }

    public void setRuleId(String ruleId) {
        this.ruleId = ruleId;
    }

    public UUID getFlagId() {
        return flagId;
    }

    public void setFlagId(UUID flagId) {
        this.flagId = flagId;
    }
}
