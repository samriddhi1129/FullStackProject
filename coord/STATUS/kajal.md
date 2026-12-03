# STATUS kajal — 2026-12-03T17:33:30+05:30
Role: CANDIDATE   Branch: member/kajal   HEAD: 2bf1e2a
Build: green   Tests: 76 passing / 0 failing

## Done since last update
- [x] M1: Implemented `POST /api/exams/{examId}/sessions`, `POST /api/sessions/{id}/ack-notice`, and `GET /api/sessions/{id}/paper` with assignment, exam-active, ownership, notice-version, and notice-acked guards (`2bf1e2a`).
- Added striped lock (`SessionLockStripes`) for concurrent session start/ack serialization and `CandidateSessionControllerTest` (3 integration tests covering happy path, idempotent resume, guards, and `SessionChangedEvent`).

## In progress
- [ ] M2: Batched signal ingest (`POST /api/sessions/{id}/signals`), validation, striped-lock batch idempotency, rate limiting, and `SignalsPersistedEvent`.

## Next
- [ ] M3: Scoring rules R1–R6 + table-driven unit tests + `@ConfigurationProperties("examguard.scoring")`
- [ ] M4: Async scoring pipeline + flag creation/dedupe + session aggregates + `FlagRaisedEvent` / `SessionChangedEvent`
- [ ] M5: End session, auto-abandon job, ownership/privacy tests
- [ ] M6: Batch insert tuning (`application-candidate.yml`)
- [ ] M7: Sequence gap / out-of-order / edge cases

## Blocked / questions (name the member)
- None.

## Contract notes (anything ambiguous you assumed)
- For `GET /api/sessions/{id}/paper`, when `Exam.endsAt` is null (as in `DevDataSeeder`), `endsAt` falls back to `session.startedAt + durationMinutes`.
- `POST /api/sessions/{id}/ack-notice` publishes `SessionChangedEvent` when transitioning `CREATED -> ACTIVE`.
