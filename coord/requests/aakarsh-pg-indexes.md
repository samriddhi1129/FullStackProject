# Contract/Common Change Request: Postgres Load-Test Indexes

- **From:** aakarsh (`member/aakarsh`, ADMIN + loadtest)
- **Date:** 2026-12-03

## What
Add secondary indexes on shared JPA entities in `com.examguard.common.domain` to accelerate 500-session concurrent queries and cleanup on PostgreSQL.

## Why
Under 500 concurrent sessions (`~250 batches/sec`), the following queries currently scan or partially scan tables on PostgreSQL:
1. `ExamRepository.findByTitle` / `findByStatus`: `exam(title)` and `exam(status, created_at)`
2. `ExamAssignmentRepository.countByExamIdAndAssignmentRole`: `exam_assignment(exam_id, assignment_role)`
3. `ExamSessionRepository.findByStatusAndLastSignalAtBefore`: `exam_session(status, last_signal_at)`
4. `SignalRepository.countBySessionIdAndTypeAndServerTimeAfter` (`R4B_VIS_REPEAT`): `signal(session_id, type, server_time)`
5. `FlagRepository.findBySessionIdAndRuleIdAndLastSignalAtAfter`: `flag(session_id, rule_id, last_signal_at)`

## Proposed exact change
In `com.examguard.common.domain`:
- `Exam.java`: add `@Index(name = "idx_exam_title", columnList = "title")` and `@Index(name = "idx_exam_status_created", columnList = "status, created_at")`
- `ExamAssignment.java`: add `@Index(name = "idx_assignment_exam_role", columnList = "exam_id, assignment_role")`
- `ExamSession.java`: add `@Index(name = "idx_session_status_last_signal", columnList = "status, last_signal_at")`
- `Signal.java`: add `@Index(name = "idx_signal_session_type_time", columnList = "session_id, type, server_time")`
- `Flag.java`: expand `idx_flag_session_rule` to `(session_id, rule_id, last_signal_at)`

## Who is affected
- `common` (Monitor/Architect): entity `@Index` annotations only; no API/DTO/behavioral changes.
- `loadtest/postgres/init.sql` (ADMIN): will mirror any accepted indexes for `pg` (`ddl-auto: validate`).
