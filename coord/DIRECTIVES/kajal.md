# Directive for kajal — 2026-12-03T17:22:00+05:30 (monitor cycle 1)
PRIORITY: Implement M1 session start, notice acknowledgement, and demo paper in `com.examguard.candidate`.
READ: docs/CONTRACT.md (v1.1), docs/roles/CANDIDATE.md.
DO:
1. Replace 501 stubs in `com.examguard.candidate` for `POST /api/exams/{examId}/sessions`, `POST /api/sessions/{id}/ack-notice`, and `GET /api/sessions/{id}/paper`.
2. Return `200` with existing non-ended session on duplicate start, `403 NOT_ASSIGNED`/`409 EXAM_NOT_ACTIVE`/`409 CONFLICT` on noticeVersion mismatch, and `403 NOTICE_NOT_ACKNOWLEDGED` before ack.
3. Add MockMvc tests in `src/test/**/candidate/**`; run `./mvnw -B verify` until green.
4. Update `coord/STATUS/kajal.md` (AGENTS.md §6 template) and push `origin member/kajal`.
DON'T: Edit `com.examguard.common`, `docs/CONTRACT.md`, `pom.xml`, or `AGENTS.md`.
CONTRACT: v1.1 (`signal(session_id, batch_id)` is non-unique; enforce idempotency in M2 via `existsBySessionIdAndBatchId` + per-session lock).
EXPECT: M1 endpoints + tests green and `coord/STATUS/kajal.md` updated by next cycle.
