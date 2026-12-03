-- PostgreSQL schema for ExamGuard (matches com.examguard.common.domain + admin.domain.AuditLog)
-- Compatible with spring.jpa.hibernate.ddl-auto=validate on profile `pg`.

CREATE TABLE IF NOT EXISTS app_user (
    id UUID PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    role VARCHAR(20) NOT NULL
);

CREATE TABLE IF NOT EXISTS exam (
    id UUID PRIMARY KEY,
    title VARCHAR(120) NOT NULL,
    description VARCHAR(4000),
    status VARCHAR(20) NOT NULL,
    starts_at TIMESTAMP WITH TIME ZONE,
    ends_at TIMESTAMP WITH TIME ZONE,
    duration_minutes INTEGER NOT NULL,
    notice_version INTEGER NOT NULL,
    notice_text VARCHAR(4000) NOT NULL,
    created_by UUID NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS exam_assignment (
    id UUID PRIMARY KEY,
    exam_id UUID NOT NULL,
    user_id UUID NOT NULL,
    assignment_role VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_assignment_exam_user UNIQUE (exam_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_assignment_user_role
    ON exam_assignment (user_id, assignment_role);

CREATE TABLE IF NOT EXISTS exam_session (
    id UUID PRIMARY KEY,
    exam_id UUID NOT NULL,
    candidate_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL,
    notice_acked_at TIMESTAMP WITH TIME ZONE,
    started_at TIMESTAMP WITH TIME ZONE,
    ended_at TIMESTAMP WITH TIME ZONE,
    last_signal_at TIMESTAMP WITH TIME ZONE,
    risk_score INTEGER NOT NULL,
    signal_count INTEGER NOT NULL,
    flag_count INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_session_exam_status
    ON exam_session (exam_id, status);

CREATE INDEX IF NOT EXISTS idx_session_candidate_exam
    ON exam_session (candidate_id, exam_id);

CREATE TABLE IF NOT EXISTS signal (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL,
    batch_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    client_time TIMESTAMP WITH TIME ZONE NOT NULL,
    server_time TIMESTAMP WITH TIME ZONE NOT NULL,
    payload VARCHAR(8192) NOT NULL,
    score INTEGER NOT NULL,
    rule_id VARCHAR(64),
    flag_id UUID
);

CREATE INDEX IF NOT EXISTS idx_signal_session_server_time
    ON signal (session_id, server_time);

CREATE INDEX IF NOT EXISTS idx_signal_batch_session
    ON signal (session_id, batch_id);

CREATE INDEX IF NOT EXISTS idx_signal_flag_id
    ON signal (flag_id);

CREATE TABLE IF NOT EXISTS flag (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL,
    exam_id UUID NOT NULL,
    rule_id VARCHAR(64) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    score INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL,
    title VARCHAR(200) NOT NULL,
    summary VARCHAR(2000) NOT NULL,
    first_signal_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_signal_at TIMESTAMP WITH TIME ZONE NOT NULL,
    signal_count INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_flag_exam_status_severity
    ON flag (exam_id, status, severity);

CREATE INDEX IF NOT EXISTS idx_flag_session_rule
    ON flag (session_id, rule_id);

CREATE TABLE IF NOT EXISTS review (
    id UUID PRIMARY KEY,
    flag_id UUID NOT NULL,
    reviewer_id UUID NOT NULL,
    status_set VARCHAR(20) NOT NULL,
    note VARCHAR(2000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_review_flag_id
    ON review (flag_id);

CREATE TABLE IF NOT EXISTS audit_log (
    id UUID PRIMARY KEY,
    at TIMESTAMP WITH TIME ZONE NOT NULL,
    actor VARCHAR(120) NOT NULL,
    action VARCHAR(64) NOT NULL,
    target_type VARCHAR(64) NOT NULL,
    target_id VARCHAR(64) NOT NULL,
    detail VARCHAR(1000)
);

CREATE INDEX IF NOT EXISTS idx_audit_log_at
    ON audit_log (at);

CREATE INDEX IF NOT EXISTS idx_audit_log_action_at
    ON audit_log (action, at);

CREATE INDEX IF NOT EXISTS idx_audit_log_actor
    ON audit_log (actor);
