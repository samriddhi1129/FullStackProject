# Directive for kajal — 2026-12-03T17:34:00+05:30 (monitor cycle 3)
PRIORITY: URGENT — idle 3 cycles; implement and push M1 session start, ack-notice, and paper immediately.
READ: docs/CONTRACT.md (v1.1), docs/roles/CANDIDATE.md (lines 10-18), `com.examguard.common.config.DemoQuestions`.
DO:
1. Implement only M1 in `com.examguard.candidate`: `POST /api/exams/{examId}/sessions`, `POST /api/sessions/{id}/ack-notice`, and `GET /api/sessions/{id}/paper`.
2. Return `201` (or `200` on existing non-ended session), `403 NOT_ASSIGNED`, `409 EXAM_NOT_ACTIVE`, `409 CONFLICT` on noticeVersion mismatch, and `403 NOTICE_NOT_ACKNOWLEDGED` before ack.
3. Add `CandidateM1Test` in `src/test/**/candidate/**` (clean up created rows in `@AfterEach` for shared-DB integration safety).
4. Run `./mvnw -B verify`, update `coord/STATUS/kajal.md`, and push `origin member/kajal` before moving to M2.
DON'T: Wait to bundle M2/M3; do not edit `com.examguard.common`, `docs/CONTRACT.md`, or `AGENTS.md`.
CONTRACT: v1.1. Candidate endpoints are the sole blocker for end-to-end `coord/smoke.sh`.
EXPECT: M1 green and pushed in your very next cycle.
