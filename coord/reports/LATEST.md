# Monitor report 2026-12-03T23:42:00+05:30 — recovery + cycle 6

## Recovery and branch state
- Previous report read in full: cycle 5 (`coord/reports/20261203-1744.md` / `LATEST.md`). No `coord/STOP` exists on main.
- Old local artifacts: `integration` at `6347eda`, `tmp-integ-20261203-1746` at `35faa3d`; no `wip/*`. No stale `coord/MONITOR.lock` on main. All old branches were left intact.
- At recovery, `origin/main` was `c6080e1`; while this cycle ran, Proctor PRs #2 and #3 advanced it to `fb4e323`. The new main tip already contains Candidate and Proctor. Aakarsh and Samriddhi remain outside main.
- Current role tips: Aakarsh `b435cae`, Kajal `7b01d2e`, Kushagra `fb0e0a2`, Samriddhi `205e8e0`.
- Current ancestry: aakarsh MISSING; kajal ok; kushagra ok; samriddhi MISSING. Candidate and Proctor tips are already ancestors of main through PR merges.
- Trial `tmp-integ-20261203-1800` from the earlier main had clean no-ff merges of the then-current member tips. Refreshing it with new `origin/main` conflicted in `frontend/README.md`; the merge was aborted as required. No role merge was pushed by this Monitor.

## Branch table
| member | role | HEAD | last commit | build | tests | milestone progress | violations |
|---|---|---|---|---|---|---|---|
| aakarsh | ADMIN + loadtest | `b435cae` | 2026-12-03 17:41 +0530 | green | 93/93 | M1–M7 done | no out-of-scope edits observed |
| kajal | CANDIDATE + scoring | `7b01d2e` | 2026-12-03 17:48 +0530 | red | 107 passed / 1 failed | M1–M7 done | none |
| kushagra | PROCTOR + WebSocket | `fb0e0a2` | 2026-12-03 19:41 +0530 | green | 91/91 | M1–M7 done | `c03f0f1` edited Frontend-owned `frontend/README.md`; wrong author email on 14 commits |
| samriddhi | FRONTEND | `205e8e0` | 2026-12-03 17:41 +0530 | green | 22/22; build green | M1–M8 done | none |

## Health and integration
- Admin `./mvnw -B -q verify`: **green**, 93/93.
- Candidate `./mvnw -B -q verify`: **red**, 107 passed / 1 failed. Failure: `AsyncScoringPipelineTest.syntheticOverlayAndBenignSignal_runAsyncPipeline_dedupeAndPublishEvents` at line 203; no matching event was present.
- Proctor latest branch `./mvnw -B -q verify`: **green**, 91/91, including M6/M7 tests.
- Frontend `npm ci && npm test && npm run build`: **green**, 22/22 tests and Vite build.
- Earlier full trial backend: 142 passed / 1 failed (the same Candidate async-scoring failure). Frontend integration tests/build passed. The refreshed trial was blocked by the README conflict before a new full run.
- No smoke test: the async Candidate pipeline failure blocks the overlay-to-Proctor flow. No Aakarsh or Samriddhi tips were added to main by this Monitor; no tag was created.

## Contract conformance and ownership
- **HIGH:** Candidate async overlay pipeline test fails; live §10 steps 2–5 cannot pass until fixed.
- **HIGH:** Aakarsh and Samriddhi remain missing from main; the refreshed trial exposed a conflict between Samriddhi's `frontend/README.md` and Proctor commit `c03f0f1`'s edit to the same Frontend-owned file.
- **HIGH:** `c03f0f1` is an ownership violation under AGENTS §3.1. The trial merge was aborted. Directive asks Kushagra to stay in `com.examguard.proctor`/his test folder and Samriddhi to reconcile her owned README.
- **INFO:** Latest Proctor M1–M7 reports green and its current tip is already in main. Frontend mocks, collector tests, and production build pass. No new privacy issue or contract ambiguity found.
- Existing `coord/requests/aakarsh-pg-indexes.md` still needs a human decision on common JPA index annotations versus Postgres init SQL.

## Identity and history
- `.mailmap` and `coord/IDENTITIES.md` record all observed name/email variants. Canonical identity for Kushagra is `kushagra <kansalpkush2014@gmail.com>`.
- Fourteen Proctor commits use the noncanonical `<kansalkush2014@gmail.com>`: `f0a470b`, `5427d66`, `7dfb7e8`, `c7c238a`, `1a6b424`, `a51bbd9`, `1ae494c`, `2840020`, `a2a9147`, `cffe655`, `985a94e`, `c03f0f1`, `45337d9`, `fb0e0a2`. Past history was not rewritten. Kushagra's directive gives the canonical local config for future commits.
- `git shortlog -sne --all` with `.mailmap` currently reports nonzero counts for all four members: Aakarsh 47, Samriddhi 20, Kushagra 16, Kajal 7; Monitor Agent 2. The explicit `--use-mailmap` shortlog option is unsupported by this Git build; shortlog applies `.mailmap` by default.

## Directives issued
- `aakarsh`: Verify CONTRACT §10 steps 1 and 6; run 50 then 500 sessions × 120 seconds once Candidate is healthy; commit real JSON/MD results, update STATUS, then add Candidate/Proctor consumer tests and review blockers.
- `kajal`: Fix the async overlay flag/event pipeline, make its test deterministic, get full verification green, and update STATUS.
- `kushagra`: M1–M7 are complete; add a Proctor-owned Candidate event consumer test after Kajal's fix, stay within Proctor ownership, correct future email, and refresh STATUS.
- `samriddhi`: Reconcile `frontend/README.md` with current main on her branch; after Candidate is green, run the real-backend §10 steps 1–5 demo and update STATUS.

## NEEDS-HUMAN items
- `NEEDS-HUMAN`: Decide whether to add the requested common JPA `@Index` annotations from `coord/requests/aakarsh-pg-indexes.md`; Monitor cannot edit frozen common entities.

## Required history check output
Recorded immediately after pushing this report commit.
