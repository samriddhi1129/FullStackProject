# Monitor report 2026-12-03T17:34:00+05:30 — cycle 3

## Branch table
| member | role | HEAD | last commit | build | tests | milestone progress | violations |
|---|---|---|---|---|---|---|---|
| aakarsh | ADMIN + loadtest | `a9e4298` | `2026-12-03 17:26:33 +0530` | green | 84 passing / 0 failing | M1-M4 done (4/7) | none |
| kajal | CANDIDATE + scoring | `c08f6a1` | `2026-12-03 17:01:40 +0530` | green | 73 passing / 0 failing (skeleton only) | M1 not started (0/7) | none |
| kushagra | PROCTOR + WebSocket | `a51bbd9` | `2026-12-03 17:26:53 +0530` | green | 83 passing / 0 failing | M1-M3 done, M4 in progress (3/7) | none |
| samriddhi | FRONTEND | `8f5a0fc` | `2026-12-03 17:27:50 +0530` | green | 15 passing / 0 failing (`npm test` + `npm run build`) | M1-M4 done, M5 in progress (4/8) | none |

## Integration: merged cleanly? conflicts? main updated? tag
- Refreshed `integration` from `main` (`d358f04`) and merged `origin/member/kajal` (`c08f6a1`), `origin/member/kushagra` (`a51bbd9`), `origin/member/aakarsh` (`a9e4298`), and `origin/member/samriddhi` (`8f5a0fc`) in order with `git merge --no-ff`.
- **Merge conflicts:** none.
- **Integration build & tests:**
  - Frontend (`cd frontend && npm ci && npm test && npm run build`): **GREEN** (15/15 tests, Vite build ok).
  - Backend (`./mvnw -B verify`): **RED** — 94 tests run, 92 passed, **2 failed**:
    1. `com.examguard.proctor.ProctorM1QueryTest.assignedProctorSeesExamSummariesAndAdminSeesAll` (`ProctorM1QueryTest.java:174`): expected size `<1>`, got `<5>` due to uncleaned `proctor1` assignments left by `admin` `@SpringBootTest` suites in the shared H2 DB (commits `a9e4298` / `a51bbd9` were pushed before Cycle 2 directives landed).
    2. `com.examguard.admin.LoadTestSeedAndCleanupTest.seedIsIdempotentAndCleanupDeletesAllSeededData` (`LoadTestSeedAndCleanupTest.java:182`): `userRepository.findByUsernameStartingWith("load_c")` returned 500 `AppUser` rows instead of empty.
       - **Root cause:** `SecurityRulesTest` (skeleton test, line 165) runs `POST /api/admin/loadtest/seed` with `{}` as ADMIN before `LoadTestSeedAndCleanupTest` on `integration`, and `LoadTestServiceImpl` defaults `{}` to 500 `load_c*` candidates under `"Synthetic Load Test Exam"`, which remain in H2 when `LoadTestSeedAndCleanupTest` deletes only its `"Load Test M4 Run"` exam.
- **`main` updated / tag:** No (`integration` backend suite failed 2 tests, and `member/kajal` is still at `501` stubs).

## Smoke test results (step -> pass/fail)
- Live run skipped this cycle (`N/A` — `integration` has 2 test failures and `member/kajal` candidate endpoints remain `501` stubs).

## Contract conformance findings (by severity)
- **MEDIUM (integration test isolation — `aakarsh` & `kushagra`):** Shared Spring TestContext H2 DB state across `@SpringBootTest` suites caused `ProctorM1QueryTest:174` and `LoadTestSeedAndCleanupTest:182` to fail on `integration` even though each branch passes standalone.
- **INFO (`aakarsh` M4):** `POST /api/admin/loadtest/seed` (`201`, idempotent per `examTitle`, `load_c`/`load_p`/`load-pass-1`) and `DELETE /api/admin/loadtest/{examId}` (`204`, cascading cleanup) match `docs/roles/ADMIN.md`.
- **INFO (`kushagra` M3):** `GET /api/sessions/{sessionId}/timeline` (`?from=&to=&includeBenign=false`, `TimelineItemDto[]` chronological order) matches `docs/roles/PROCTOR.md` and `CONTRACT.md` §7.
- **INFO (`samriddhi` M4):** `ProctorExamsPage` and `ProctorExamDashboardPage` (`/topic/exams/{id}/flags` and `/sessions`, ARIA live region, sound off by default, "Review cue — not proof" label, reconnect refetch) match `docs/roles/FRONTEND.md`.

## Risks / drift
- **`kajal` idle for 3 cycles:** `member/kajal` has no commits since `17:01:40` (`c08f6a1`). Escalated priority in `kajal.md` directive with a minimal M1-only scope.

## Directives issued (one line each)
- `aakarsh`: Add `@AfterEach` cleanup in admin tests and pre-clean prior loadtest exams in `LoadTestSeedAndCleanupTest`, then implement M5 loadtest runner & results endpoints.
- `kajal`: URGENT (idle 3 cycles) — implement M1 session start, `ack-notice`, and `paper` + `CandidateM1Test` and push immediately.
- `kushagra`: Replace `hasSize(1)` in `ProctorM1QueryTest.java:174` and implement M4 WebSocket `StompTopicGuard` + broadcast listeners & tests.
- `samriddhi`: Implement M5 flag evidence view (`/proctor/flags/:id`), review form, and session timeline (`/proctor/sessions/:id`) with Vitest tests.

## AGENTS.md / CONTRACT changes
- None (`CONTRACT.md` v1.1; `AGENTS.md` unchanged; `coord/requests/` empty).

## NEEDS-HUMAN items
- None.
