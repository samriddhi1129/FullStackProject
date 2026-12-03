# Directive for kajal — 2026-12-03T17:28:00+05:30 (monitor cycle 2)
PRIORITY: Unblock M1 immediately — implement session start, notice ack, and demo paper in `com.examguard.candidate`.
READ: docs/CONTRACT.md (v1.1), docs/roles/CANDIDATE.md (lines 10-18), `com.examguard.common.config.DemoQuestions`.
DO:
1. Start small: replace only the 3 M1 endpoints in `com.examguard.candidate`: `POST /api/exams/{examId}/sessions`, `POST /api/sessions/{id}/ack-notice`, `GET /api/sessions/{id}/paper`.
2. Return `201` (or `200` if non-ended session exists), `403 NOT_ASSIGNED`, `409 EXAM_NOT_ACTIVE`, `409 CONFLICT` on noticeVersion mismatch, `403 NOTICE_NOT_ACKNOWLEDGED` before ack.
3. Add a focused `CandidateM1Test` in `src/test/**/candidate/**`; run `./mvnw -B verify` until green.
4. Update `coord/STATUS/kajal.md` (AGENTS.md §6 template) and push `origin member/kajal`.
DON'T: Wait for M2/M3 before pushing M1; do not edit `com.examguard.common`, `docs/CONTRACT.md`, or `AGENTS.md`.
CONTRACT: v1.1. Note: other 3 roles already shipped M1-M3; candidate endpoints are now the critical path for integration smoke tests.
EXPECT: M1 green and `coord/STATUS/kajal.md` updated in your very next push.
