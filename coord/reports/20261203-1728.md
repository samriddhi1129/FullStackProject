# Monitor report 2026-12-03T17:28:00+05:30 — cycle 2

## Branch table
| member | role | HEAD | last commit | build | tests | milestone progress | violations |
|---|---|---|---|---|---|---|---|
| aakarsh | ADMIN + loadtest | `92362cf` | `2026-12-03 17:23:38 +0530` | green | 82 passing / 0 failing | M1-M3 done (3/7) | none |
| kajal | CANDIDATE + scoring | `c08f6a1` | `2026-12-03 17:01:40 +0530` | green | 73 passing / 0 failing (skeleton only) | M1 not started (0/7) | none |
| kushagra | PROCTOR + WebSocket | `c7c238a` | `2026-12-03 17:24:01 +0530` | green | 81 passing / 0 failing | M1-M2 done, M3 in progress (2/7) | none |
| samriddhi | FRONTEND | `a774b98` | `2026-12-03 17:23:06 +0530` | green | 14 passing / 0 failing (`npm test` + `npm run build`) | M1-M3 done, M4 in progress (3/8) | none |

## Integration: merged cleanly? conflicts? main updated? tag
- Refreshed `integration` from `main` (`eaee212`) and merged `origin/member/kajal` (`c08f6a1`), `origin/member/kushagra` (`c7c238a`), `origin/member/aakarsh` (`92362cf`), and `origin/member/samriddhi` (`a774b98`) in order with `git merge --no-ff`.
- **Merge conflicts:** none.
- **Integration build & tests:**
  - Frontend (`cd frontend && npm ci && npm test && npm run build`): **GREEN** (14/14 tests, Vite build ok).
  - Backend (`./mvnw -B verify`): **RED** — 90 tests run, 89 passed, **1 failed**:
    - `com.examguard.proctor.ProctorM1QueryTest.assignedProctorSeesExamSummariesAndAdminSeesAll` (`ProctorM1QueryTest.java:174`): expected `GET /api/proctor/exams` for `proctor1` to have size `<1>`, got `<5>`.
    - **Root cause:** `aakarsh`'s `@SpringBootTest` classes (`ExamControllerTest`, `AdminUserAndAssignmentTest`, `AdminOverviewAndAuditTest`) share the Spring TestContext H2 database without `@AfterEach` cleanup, leaving 4 persisted `proctor1` exam assignments before `ProctorM1QueryTest` runs; `ProctorM1QueryTest:174` also asserts global `hasSize(1)` rather than matching `examAssigned.getId()`.
- **`main` updated / tag:** No (`integration` backend suite failed 1 test, and `member/kajal` is still at `501` stubs).

## Smoke test results (step -> pass/fail)
- Live run skipped this cycle (`N/A` — `integration` test failure + `member/kajal` candidate endpoints still `501` stubs).

## Contract conformance findings (by severity)
- **MEDIUM (integration test isolation — `aakarsh` & `kushagra`):** Shared H2 test state between `admin` and `proctor` `@SpringBootTest` suites broke `ProctorM1QueryTest:174` on `integration`. Both sides directed to fix.
- **INFO (`aakarsh` M1–M3):** Exam CRUD, status transitions (`DRAFT->ACTIVE` guard, `ACTIVE->ENDED` closing open sessions + emitting `SessionChangedEvent`), user CRUD, single/bulk assignments, exam overview (`FlagStatus` + `Severity` maps), and `AuditLog` + `FlagReviewedEvent` listener all conform to `docs/roles/ADMIN.md` and `CONTRACT.md`.
- **INFO (`kushagra` M1–M2):** Proctor exam/session/flag queries (`AccessGuard.assertAssigned`), flag detail (evidence + 10-before/10-after context + reviews), `PATCH /api/flags/{flagId}/review` (`PESSIMISTIC_WRITE` lock, state-machine + note rules, `FlagReviewedEvent`), and notes all conform to `docs/roles/PROCTOR.md`.
- **INFO (`samriddhi` M2–M3):** Candidate pages, verbatim notice gating, `ExamCollector` (`#exam-root` only, `textLen` only, 50ms debounce, `batchId` retry preservation, `sendBeacon` on unload), and 5-trigger `DemoPanel` conform to `docs/roles/FRONTEND.md` and `CONTRACT.md` §4.

## Risks / drift
- **`kajal` idle for 2 cycles:** `member/kajal` remains at `skeleton-v1.1` (`c08f6a1`, `17:01:40`). Candidate session/ingest/scoring endpoints are now the critical path blocking `coord/smoke.sh` and CONTRACT §10. Issued a smaller, focused M1-only directive.

## Directives issued (one line each)
- `aakarsh`: Add `@AfterEach` test cleanup in admin `@SpringBootTest` classes to fix `ProctorM1QueryTest` integration leak, then implement M4 loadtest seed/cleanup.
- `kajal`: Unblock M1 immediately with just session start, `ack-notice`, and `paper` + `CandidateM1Test`.
- `kushagra`: Fix `ProctorM1QueryTest.java:174` `hasSize(1)` assertion for shared-context resilience and implement M3 `/api/sessions/{sessionId}/timeline`.
- `samriddhi`: Implement M4 Proctor live dashboard (`/proctor/exams`, `/proctor/exams/:id`) on mocks and fake STOMP bus with Vitest tests.

## AGENTS.md / CONTRACT changes
- None (`CONTRACT.md` v1.1; `AGENTS.md` unchanged; `coord/requests/` empty).

## NEEDS-HUMAN items
- None.
