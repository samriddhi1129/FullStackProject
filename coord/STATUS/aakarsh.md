# STATUS aakarsh — 2026-12-03T17:30:20+05:30
Role: ADMIN   Branch: member/aakarsh   HEAD: 0254943
Build: green   Tests: 87 passing / 0 failing
## Done since last update
- [x] M1 Exam CRUD + status transitions + validation + tests
- [x] M2 Users + assignments (single + bulk) + guards + tests
- [x] M3 Overview + audit log (+ consume `FlagReviewedEvent`)
- [x] M4 Loadtest seed/cleanup endpoints
- [x] M5 Loadtest runner (`loadtest/LoadTestRunner.java`, `loadtest/run.sh`), JSON/MD reports, `GET /api/admin/loadtest/results` & `/{id}`, plus contract-fake integration test + 50-session & 500-session real-server baseline runs (`loadtest/results/20261203-115917.json`, `20261203-115941.json`).
## In progress
- [ ] M6 Postgres profile + docker-compose + tuning
## Next
- [ ] M7 Hardening (login brute-force limiter, security headers, security notes)
## Blocked / questions (name the member)
- BLOCKED-ON: kajal — Full 500-session / 120s signal-ingest & scoring load-test PASS run awaits Candidate endpoints (`POST /api/exams/{id}/sessions`, `POST /api/sessions/{id}/signals`) on integration. On `member/aakarsh`, all 504 logins + 3 STOMP subscriptions + seed/cleanup succeed, while `startSession` returns `501 NOT_IMPLEMENTED` (honestly recorded in `loadtest/results/20261203-115941.*`).
## Contract notes (anything ambiguous you assumed)
- `LoadTestRunner.java` uses pure JDK 21 (`HttpClient`, `WebSocket`, virtual threads) with zero external dependencies, runnable directly via `./loadtest/run.sh`.
- `examguard.loadtest.results-dir` defaults to `loadtest/results` in `src/main/resources/application-admin.yml`.
