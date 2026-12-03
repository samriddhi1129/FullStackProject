# Monitor report 2026-12-03T17:44:00+05:30 — cycle 5

## Branch table
| member | role | HEAD | last commit | build | tests | milestone progress | violations |
|---|---|---|---|---|---|---|---|
| aakarsh | ADMIN + loadtest | `4f8bec8` | `2026-12-03 17:37:15 +0530` | green | 90 passing / 0 failing | M1-M6 done (6/7) | none |
| kajal | CANDIDATE + scoring | `cbc43a6` | `2026-12-03 17:33:59 +0530` | green | 76 passing / 0 failing | M1 done, M2 in progress (1/7) | none |
| kushagra | PROCTOR + WebSocket | `cffe655` | `2026-12-03 17:40:52 +0530` | green | 88 passing / 0 failing | M1-M5 done, M6 in progress (5/7) | none |
| samriddhi | FRONTEND | `3dd012e` | `2026-12-03 17:38:25 +0530` | green | 20 passing / 0 failing (`npm test` + `npm run build`) | M1-M7 done, M8 in progress (7/8) | none |

## Integration: merged cleanly? conflicts? main updated? tag
- Created trial branch `tmp-integ-20261203-1742` from `origin/main` (`6088d2c`) and merged `origin/member/kajal` (`cbc43a6`), `origin/member/kushagra` (`cffe655`), `origin/member/aakarsh` (`4f8bec8`), and `origin/member/samriddhi` (`3dd012e`) in order using `git merge --no-ff`.
- **Merge conflicts:** none.
- **Integration build & tests:**
  - Frontend (`cd frontend && npm ci && npm test && npm run build`): **GREEN** (20/20 tests, Vite build ok).
  - Backend (`./mvnw -B verify`): **107 passed / 1 failed** (out of 108):
    - `ProctorM1QueryTest` **passed (4/4)** and `ProctorM5ExportAndThrottleTest` **passed (3/3)**.
    - **1 failure remaining:** `com.examguard.admin.LoadTestSeedAndCleanupTest.seedIsIdempotentAndCleanupDeletesAllSeededData` (`LoadTestSeedAndCleanupTest.java:182`) — same shared-DB collision with `SecurityRulesTest` (`4f8bec8` was pushed before Cycle 4 directive at `17:40:50`).
- **`main` updated / tag:** No (`tmp-integ-20261203-1742` dropped after 1 test failure; candidate M2–M4 signal ingest & scoring endpoints still `501` stubs).
- **Ancestry check (`origin/main`):** Pending first green integration merge into `main` (`aakarsh`/`kajal`/`kushagra`/`samriddhi` tips are not yet merged into `main`).

## Smoke test results (step -> pass/fail)
- Live run skipped this cycle (`N/A` — 1 integration test failure and `POST /api/sessions/{id}/signals` still `501` stub).

## Contract conformance findings (by severity)
- **MEDIUM (`aakarsh` test isolation):** `LoadTestSeedAndCleanupTest.java:182` still checks global `findByUsernameStartingWith("load_c").isEmpty()`, which fails when `SecurityRulesTest` executes `POST /api/admin/loadtest/seed` `{}` earlier in the same Spring TestContext.
- **INFO (`aakarsh` M6):** `loadtest/docker-compose.yml`, `loadtest/postgres/init.sql`, `application-admin.yml`, and `PostgresProfileAndTuningTest` (H2 `MODE=PostgreSQL` validation) conform to `ADMIN.md` M6.
- **INFO (`kushagra` M5):** `GET /api/proctor/ws-info`, `GET /api/exams/{examId}/export/flags.csv` (RFC 4180 escaping, columns matching `PROCTOR.md`), and `ProctorM5ExportAndThrottleTest` conform to `docs/roles/PROCTOR.md`.
- **INFO (`samriddhi` M7):** `AdminLoadTestPage` (`/admin/loadtest`) matches `aakarsh`'s `loadtest/results/*.json` schema and `docs/roles/FRONTEND.md`.

## Risks / drift
- Candidate M2–M4 (`POST /api/sessions/{id}/signals`, scoring rules R1–R6, async `FlagRaisedEvent` pipeline) remains the sole critical blocker for `coord/smoke.sh` and full 500-session load test PASS.

## Directives issued (one line each)
- `aakarsh`: Fix `LoadTestSeedAndCleanupTest:182` against `SecurityRulesTest` rows, mirror requested PG indexes in `loadtest/postgres/init.sql`, and implement M7 hardening.
- `kajal`: Implement M2 batched signal ingest (`POST /api/sessions/{id}/signals`) and M3 scoring rules R1–R6 + unit tests.
- `kushagra`: Complete M6 fixture polish and M7 performance/throttle-eviction/index checks.
- `samriddhi`: Implement M8 Playwright demo spec (`CONTRACT §10` 1–5), a11y/responsive pass, and `frontend/README.md`.

## AGENTS.md / CONTRACT changes
- Contract/Common request received: `origin/member/aakarsh:coord/requests/aakarsh-pg-indexes.md` (proposing secondary `@Index` annotations on `Exam`, `ExamAssignment`, `ExamSession`, `Signal`, `Flag` in `com.examguard.common.domain`).
- Decision: Directed `aakarsh` to add those `CREATE INDEX IF NOT EXISTS` statements directly in `loadtest/postgres/init.sql` (allowed under `ADMIN`, compatible with `ddl-auto=validate`); escalated Java `@Index` additions in frozen `com.examguard.common.domain` to `NEEDS-HUMAN` (Monitor cannot edit `src/**`).

## NEEDS-HUMAN items
- `NEEDS-HUMAN`: Review `origin/member/aakarsh:coord/requests/aakarsh-pg-indexes.md` if you want matching JPA `@Index` annotations added to frozen `com.examguard.common.domain` (`Exam`, `ExamAssignment`, `ExamSession`, `Signal`, `Flag`) for H2/DDL parity; Postgres runtime can already apply them via `loadtest/postgres/init.sql`.
