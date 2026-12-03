# STATUS samriddhi — 2026-12-03T17:20:05+05:30
Role: FRONTEND   Branch: member/samriddhi   HEAD: c017197
Build: green   Tests: 10 passing / 0 failing
## Done since last update
- Completed Milestone M2 (Candidate flow end-to-end on mocks):
  - `CandidateExamsPage` (`/candidate/exams`): lists active assigned exams and starts/resumes sessions via `POST /api/exams/{id}/sessions`.
  - `CandidateNoticePage` (`/candidate/session/:id/notice`): displays verbatim `noticeText`, explicit "What IS collected" / "What is NOT collected" lists, required consent checkbox, `409 CONFLICT` notice-version refresh handling, and `POST /api/sessions/{id}/ack-notice`.
  - `CandidateExamPage` (`/candidate/session/:id/exam`): fetches `/paper`, enforces `403 NOTICE_NOT_ACKNOWLEDGED` redirect to `/notice`, displays persistent monitoring banner + notice modal, countdown timer, 5 demo questions inside `[data-exam-protected="true"]` container, and `POST /api/sessions/{id}/end`.
  - Added integration tests in `candidateFlow.test.tsx`.
## In progress
- Starting Milestone M3 (Collector module + unit tests + 5-trigger demo panel wired to `POST signals`).
## Next
- M3 `frontend/src/collector/` pure TS module + jsdom unit tests + DemoPanel in `CandidateExamPage`.
- M4 Proctor live dashboard + WebSocket feed.
## Blocked / questions (name the member)
- None (running against MSW mocks via `VITE_USE_MOCKS=true`).
## Contract notes (anything ambiguous you assumed)
- On direct load/refresh of `/candidate/session/:id/notice` without router state, the page fetches `GET /api/sessions/{id}` followed by `GET /api/exams/{examId}` to display the latest `noticeText` and `noticeVersion`.
