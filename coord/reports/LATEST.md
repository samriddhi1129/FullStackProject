# Monitor report 2026-12-03T17:39:00+05:30 — cycle 4

## Branch table
| member | role | HEAD | last commit | build | tests | milestone progress | violations |
|---|---|---|---|---|---|---|---|
| aakarsh | ADMIN + loadtest | `d201bba` | `2026-12-03 17:33:06 +0530` | green | 87 passing / 0 failing | M1-M5 done (5/7) | none |
| kajal | CANDIDATE + scoring | `cbc43a6` | `2026-12-03 17:33:59 +0530` | green | 76 passing / 0 failing | M1 done, M2 in progress (1/7) | none |
| kushagra | PROCTOR + WebSocket | `2840020` | `2026-12-03 17:34:51 +0530` | green | 85 passing / 0 failing | M1-M4 done, M5 in progress (4/7) | none |
| samriddhi | FRONTEND | `75ed011` | `2026-12-03 17:34:59 +0530` | green | 19 passing / 0 failing (`npm test` + `npm run build`) | M1-M6 done, M7 in progress (6/8) | none |

## Integration: merged cleanly? conflicts? main updated? tag
- Created trial branch `tmp-integ-20261203-1737` from `origin/main` (`bbb4558`) and merged `origin/member/kajal` (`cbc43a6`), `origin/member/kushagra` (`2840020`), `origin/member/aakarsh` (`d201bba`), and `origin/member/samriddhi` (`75ed011`) in order using `git merge --no-ff`.
- **Merge conflicts:** none.
- **Integration build & tests:**
  - Frontend (`cd frontend && npm ci && npm test && npm run build`): **GREEN** (19/19 tests, Vite build ok).
  - Backend (`./mvnw -B verify`): **101 passed / 1 failed** (out of 102):
    - `ProctorM1QueryTest` **now passes (4/4)** thanks to `aakarsh`'s `d201bba` `@AfterEach` cleanup.
    - **1 failure remaining:** `com.examguard.admin.LoadTestSeedAndCleanupTest.seedIsIdempotentAndCleanupDeletesAllSeededData` (`LoadTestSeedAndCleanupTest.java:182`): `userRepository.findByUsernameStartingWith("load_c")` returned 500 `AppUser` rows seeded earlier in the same JVM by `SecurityRulesTest` (`POST /api/admin/loadtest/seed` `{}`). (`d201bba` was pushed before Cycle 3 directives landed.)
- **`main` updated / tag:** No (`tmp-integ-20261203-1737` dropped after 1 test failure; candidate M2-M4 signal ingest/scoring endpoints still `501` stubs).
- **Ancestry check (`origin/main`):** Pending first green integration merge into `main` (`aakarsh`/`kajal`/`kushagra`/`samriddhi` tips are not yet merged into `main`).

## Smoke test results (step -> pass/fail)
- Live run skipped this cycle (`N/A` — 1 integration test failure and `POST /api/sessions/{id}/signals` still `501` stub).

## Contract conformance findings (by severity)
- **MEDIUM (`aakarsh` test isolation):** `LoadTestSeedAndCleanupTest.java:182` asserts `findByUsernameStartingWith("load_c").isEmpty()`, which fails when `SecurityRulesTest` executes `POST /api/admin/loadtest/seed` earlier in the same Spring TestContext.
- **INFO (`aakarsh` M5):** `loadtest/LoadTestRunner.java`, `loadtest/run.sh`, `GET /api/admin/loadtest/results` & `/{id}`, and baseline report JSON (`loadtest/results/20261203-115941.json`) match `docs/roles/ADMIN.md` schema and honestly report `FAIL` while candidate endpoints return `501`.
- **INFO (`kajal` M1):** `CandidateSessionController` + `CandidateSessionServiceImpl` (`startSession` 201/200, `ack-notice` 409 version mismatch, `paper` 403 `NOTICE_NOT_ACKNOWLEDGED`, `riskScore/flagCount/maxSeverity` null for candidate) match `docs/roles/CANDIDATE.md`.
- **INFO (`kushagra` M4):** `ProctorStompTopicGuard` and `ProctorBroadcastServiceImpl` (`AFTER_COMMIT`, `@Async("broadcastExecutor")`, 1/sec/session throttle + coalescing + TTL eviction) match `CONTRACT.md` §6 and `docs/roles/PROCTOR.md`.
- **INFO (`samriddhi` M5–M6):** `FlagEvidencePage` ("Review cue — not proof", viewport rect footprint, required note + 409 handling), `SessionTimelinePage` (`includeBenign` toggle), and `Admin*Page` (409 activation/assignment error handling) match `docs/roles/FRONTEND.md`.

## Risks / drift
- **`kajal` unblocked:** M1 landed cleanly (`76/76` tests). Candidate M2–M4 (`POST /signals` + scoring rules + async `FlagRaisedEvent`) is now the primary path to full `coord/smoke.sh` and 500-session load test PASS.

## Directives issued (one line each)
- `aakarsh`: Clean up pre-existing `"Synthetic Load Test Exam"` (from `SecurityRulesTest`) in `LoadTestSeedAndCleanupTest` `@BeforeEach`, then implement M6 Postgres/tuning.
- `kajal`: Implement M2 batched signal ingest (`POST /api/sessions/{id}/signals`) and M3 scoring rules R1–R6 + unit tests.
- `kushagra`: Harden `ProctorM1QueryTest.java:174` and implement M5 CSV export, `ws-info`, and throttling tests.
- `samriddhi`: Implement M7 Admin load-test page (`/admin/loadtest`) on mocks with latency charts and `.md` summary viewer.

## AGENTS.md / CONTRACT changes
- None (`CONTRACT.md` v1.1; `AGENTS.md` unchanged; `coord/requests/` empty).

## NEEDS-HUMAN items
- None.
