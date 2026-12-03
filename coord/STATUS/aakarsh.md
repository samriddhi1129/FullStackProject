# STATUS aakarsh — 2026-12-03T17:19:40+05:30
Role: ADMIN   Branch: member/aakarsh   HEAD: a261878
Build: green   Tests: 80 passing / 0 failing
## Done since last update
- [x] M1 Exam CRUD + status transitions + validation + tests
- [x] M2 Users + assignments (single + bulk) + guards + tests (`AdminUserController`, `AssignmentController`, `AdminUserAndAssignmentTest`)
## In progress
- [ ] M3 Overview + audit log (+ consume `FlagReviewedEvent`)
## Next
- [ ] M4 Loadtest seed/cleanup endpoints
- [ ] M5 Loadtest runner + report JSON/MD + results endpoints
- [ ] M6 Postgres profile + docker-compose + tuning
- [ ] M7 Hardening (login brute-force limiter, security headers, security notes)
## Blocked / questions (name the member)
- None
## Contract notes (anything ambiguous you assumed)
- On `POST /api/exams/{id}/assignments`, role mismatch between `AppUser.role` and `assignmentRole` returns `409 CONFLICT`; on `/bulk`, mismatched/missing/already-assigned userIds are counted under `skipped`.
- `DELETE /api/exams/{id}/assignments/{assignmentId}` rejects with `404` if assignment does not belong to `{id}`, and `409` if exam is `ENDED` or candidate already has a session.
