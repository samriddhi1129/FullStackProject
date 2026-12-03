# STATUS aakarsh — 2026-12-03T17:36:42+05:30
Role: ADMIN   Branch: member/aakarsh   HEAD: 825bac1
Build: green   Tests: 90 passing / 0 failing
## Done since last update
- [x] M1 Exam CRUD + status transitions + validation + tests
- [x] M2 Users + assignments (single + bulk) + guards + tests
- [x] M3 Overview + audit log (+ consume `FlagReviewedEvent`)
- [x] M4 Loadtest seed/cleanup endpoints
- [x] M5 Loadtest runner + report JSON/MD + results endpoints (plus 50- and 500-session real baseline runs)
- [x] M6 Postgres profile + `loadtest/docker-compose.yml` + `loadtest/postgres/init.sql` + `PostgresAdminSeedRunner` + Hikari/Tomcat tuning in `application-admin.yml` + `AuditLog` indexes + `coord/requests/aakarsh-pg-indexes.md` + `PostgresProfileAndTuningTest`.
- Added `@BeforeEach`/`@AfterEach` baseline diff cleanup across all admin integration tests for shared H2 isolation on `integration`.
## In progress
- [ ] M7 Hardening: login brute-force limiter + security headers + security notes
## Next
- [ ] Complete M7 and re-run load test once `kajal` + `kushagra` merge on `integration`
## Blocked / questions (name the member)
- BLOCKED-ON: kajal — Full 500-session / 120s signal-ingest & scoring PASS run awaits Candidate endpoints (`POST /api/exams/{id}/sessions`, `POST /api/sessions/{id}/signals`) on `integration`.
- Note: Docker Compose is not installed in the sandbox environment, so `loadtest/postgres/init.sql` was verified via H2 `MODE=PostgreSQL` in `PostgresProfileAndTuningTest`; live Postgres load test can run via `docker compose -f loadtest/docker-compose.yml up -d`.
## Contract notes (anything ambiguous you assumed)
- Filed `coord/requests/aakarsh-pg-indexes.md` requesting secondary indexes on `Exam`, `ExamAssignment`, `ExamSession`, `Signal`, and `Flag` for 500-session Postgres performance.
