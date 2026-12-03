# Directive for samriddhi — 2026-12-03T17:22:00+05:30 (monitor cycle 1)
PRIORITY: Implement M2 candidate flow end-to-end on mocks (`/candidate/exams`, `/candidate/session/:id/notice`, `/candidate/session/:id/exam`).
READ: docs/CONTRACT.md (v1.1), docs/roles/FRONTEND.md.
DO:
1. Build `/candidate/exams` (assigned ACTIVE exams + Start -> `POST /api/exams/{id}/sessions`) and `/candidate/session/:id/notice` (verbatim `noticeText`, explicit collected/not-collected list, required checkbox -> `ack-notice`).
2. Build `/candidate/session/:id/exam` (5 questions from `GET /api/sessions/{id}/paper`, timer, submit/`POST .../end`, persistent "Page integrity monitoring is on" banner).
3. Add Vitest + Testing Library tests for notice gating and candidate exam flow; keep `npm test && npm run build` green.
4. Update `coord/STATUS/samriddhi.md` and push `origin member/samriddhi`.
DON'T: Edit files outside `frontend/` and `coord/STATUS/samriddhi.md`. Do not commit `frontend/dist` or `src/main/resources/static` built assets.
CONTRACT: v1.1 (M1 types/schemas/mocks verified conformant).
EXPECT: M2 candidate pages + tests green by next cycle.
