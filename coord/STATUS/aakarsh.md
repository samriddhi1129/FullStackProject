# STATUS aakarsh — 2026-12-03T17:17:00+05:30
Role: ADMIN   Branch: member/aakarsh   HEAD: d77a462
Build: green   Tests: 78 passing / 0 failing
## Done since last update
- [x] M1 Exam CRUD + status transitions + validation + tests (`ExamController`, `ExamServiceImpl`, `ExamControllerTest`)
## In progress
- [ ] M2 Users + assignments (single + bulk) + guards + tests
## Next
- [ ] M3 Overview + audit log (+ consume `FlagReviewedEvent`)
- [ ] M4 Loadtest seed/cleanup endpoints
- [ ] M5 Loadtest runner + report JSON/MD + results endpoints
- [ ] M6 Postgres profile + docker-compose + tuning
- [ ] M7 Hardening (login brute-force limiter, security headers, security notes)
## Blocked / questions (name the member)
- None
## Contract notes (anything ambiguous you assumed)
- On `PUT /api/exams/{id}/status` ACTIVE -> ENDED, open `ACTIVE` sessions are marked `ENDED` and open `CREATED` sessions are marked `ABANDONED` (with `endedAt` populated), emitting `SessionChangedEvent` for each closed session.
- `GET /api/exams/{id}` checks exam existence (404) before `AccessGuard.assertCanViewExam` (403) so non-existent IDs return 404 consistently.
