# Monitor report 2026-12-03T17:22:00+05:30 — cycle 1

## Branch table
| member | role | HEAD | last commit | build | tests | milestone progress | violations |
|---|---|---|---|---|---|---|---|
| aakarsh | ADMIN + loadtest | `8403c88` | `2026-12-03 17:00:50 +0530` | green | 73 passing / 0 failing (skeleton only) | M1 not started (0/7) | none |
| kajal | CANDIDATE + scoring | `c08f6a1` | `2026-12-03 17:01:40 +0530` | green | 73 passing / 0 failing (skeleton only) | M1 not started (0/7) | none |
| kushagra | PROCTOR + WebSocket | `a3a0582` | `2026-12-03 17:02:37 +0530` | green | 73 passing / 0 failing (skeleton only) | M1 not started (0/7) | none |
| samriddhi | FRONTEND | `bd08665` | `2026-12-03 17:15:41 +0530` | green | 8 passing / 0 failing (`npm test` + `npm run build`) | M1 done, M2 in progress (1/8) | none |

## Integration: merged cleanly? conflicts? main updated? tag
- Refreshed `integration` from `main` (`7e80db3`) and merged `origin/member/kajal` (`c08f6a1`), `origin/member/kushagra` (`a3a0582`), `origin/member/aakarsh` (`8403c88`), and `origin/member/samriddhi` (`bd08665`) in order with `git merge --no-ff`.
- **Conflicts:** none.
- **Integration build & tests:** `./mvnw -B verify` green (73/73: `ContextLoadsTest` 1, `ContractShapeTest` 1, `SecurityRulesTest` 71); `cd frontend && npm ci && npm test && npm run build` green (8/8 Vitest tests + Vite production bundle).
- **`main` updated / tag:** No (`main` remains at `7e80db3` for product code; backend role endpoints are still `501 NOT_IMPLEMENTED` stubs so CONTRACT §10 is not yet demonstrable).

## Smoke test results (step -> pass/fail)
- Created `coord/smoke.sh` (passed `bash -n coord/smoke.sh`).
- Live run skipped this cycle (`N/A` — backend role controllers are still `skeleton-v1.1` 501 stubs).

## Contract conformance findings (by severity)
- **INFO (`samriddhi`):** `frontend/src/api/types.ts`, `schemas.ts`, `client.ts`, `wsClient.ts`, `LoginPage.tsx`, `AppShell.tsx`, `mocks/handlers.ts`, and `mocks/fakeStomp.ts` match CONTRACT §1, §2, §6, §7 and `docs/roles/FRONTEND.md` (auth cookie `credentials: 'include'`, Zod schemas, `/ws` STOMP topics, dev-only demo credentials, `/actuator/health` permitted in `SecurityConfig.java`).
- **INFO (`aakarsh`, `kajal`, `kushagra`):** All three branches are synced to `skeleton-v1.1` (identical tree `1726fee`); no role implementation commits yet.
- **Privacy / ethics check:** Clean across all branches (no prohibited client data collection or accusatory flag text introduced).

## Risks / drift
- Backend role branches (`member/aakarsh`, `member/kajal`, `member/kushagra`) have no M1 commits yet (~20 min since `skeleton-v1.1` sync). Expect M1 progress by next cycle.
- Note for local/CI environment: `JAVA_HOME` in default shell pointed to an inaccessible JDK 25 path; `/usr/lib/jvm/openjdk21` was used for `./mvnw -B verify`.

## Directives issued (one line each)
- `aakarsh`: Implement M1 Exam CRUD + status transitions (`POST/GET/PUT/DELETE /api/exams`, `PUT /api/exams/{id}/status`) with MockMvc tests and update `coord/STATUS/aakarsh.md`.
- `kajal`: Implement M1 session start, notice ack, and demo paper (`POST /api/exams/{examId}/sessions`, `ack-notice`, `paper`) with MockMvc tests and update `coord/STATUS/kajal.md`.
- `kushagra`: Implement M1 proctor exam/session/flag list endpoints with `AccessGuard.assertAssigned` and negative authz tests, and update `coord/STATUS/kushagra.md`.
- `samriddhi`: Implement M2 candidate flow on mocks (`/candidate/exams`, `/candidate/session/:id/notice`, `/candidate/session/:id/exam`) with Vitest tests and update `coord/STATUS/samriddhi.md`.

## AGENTS.md / CONTRACT changes
- None (`CONTRACT.md` remains `v1.1`; `AGENTS.md` unchanged; `coord/requests/` empty across all branches).

## NEEDS-HUMAN items
- None.
