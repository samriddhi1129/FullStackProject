# ROLE SPEC — ADMIN (member: aakarsh, branch `member/aakarsh`)

Owns: `com.examguard.admin`, `loadtest/`. Read `AGENTS.md` and `docs/CONTRACT.md` first.

## Responsibility
Configure exams, users and assignments; run and report synthetic load tests (500 sessions); keep the platform hardened.

## API contract (all require role ADMIN unless noted)

### Auth (handled by skeleton, do not reimplement)
`POST /api/auth/login`, `POST /api/auth/logout`, `GET /api/auth/me`.

### Exams
| Method + path | Request | Success | Errors |
|---|---|---|---|
| `POST /api/exams` | `{title (1-120), description?, startsAt?, endsAt?, durationMinutes (5-480), noticeText (min 20)}` | `201 ExamDto` (status DRAFT, noticeVersion 1) | 400 |
| `GET /api/exams` (ADMIN, PROCTOR, CANDIDATE; filtered to assigned exams for non-admin) | `?status=&page=&size=` | `200 paged ExamDto` | 401 |
| `GET /api/exams/{id}` (assigned users or admin) | | `200 ExamDto` | 404, 403 |
| `PUT /api/exams/{id}` | same as create | `200 ExamDto`. If `noticeText` changed -> `noticeVersion++`. Rejected if ENDED. | 404, 409 |
| `PUT /api/exams/{id}/status` | `{status: ACTIVE|ENDED}` | `200 ExamDto`. DRAFT->ACTIVE needs >=1 proctor and >=1 candidate assigned (else `409 CONFLICT`). ACTIVE->ENDED ends open sessions (set ABANDONED/ENDED) and emits `SessionChangedEvent` per session. | 404, 409 |
| `DELETE /api/exams/{id}` | | `204`, only DRAFT with no sessions | 404, 409 |

### Users (for assignments and load test)
| Method + path | Request | Success |
|---|---|---|
| `POST /api/admin/users` | `{username, password (>=8), displayName, role}` | `201 {id, username, displayName, role}`; `409` on duplicate |
| `GET /api/admin/users` | `?role=&q=&page=&size=` | `200 paged` of the same shape |

### Assignments
| Method + path | Request | Success |
|---|---|---|
| `POST /api/exams/{id}/assignments` | `{userId, assignmentRole}`; role must match user's role | `201 AssignmentDto`; `409` if exists; no changes if exam ENDED |
| `POST /api/exams/{id}/assignments/bulk` | `{userIds: [], assignmentRole}` | `200 {created: n, skipped: n}` |
| `GET /api/exams/{id}/assignments` | `?assignmentRole=` | `200 AssignmentDto[]` |
| `DELETE /api/exams/{id}/assignments/{assignmentId}` | | `204`; `409` if candidate already has a session |

### Admin overview + audit
| Method + path | Success |
|---|---|
| `GET /api/admin/exams/{id}/overview` | `200 { exam: ExamDto, proctorCount, candidateCount, sessionCount, activeSessionCount, flagCounts: {OPEN,IN_REVIEW,CONFIRMED,DISMISSED}, severityCounts: {LOW,MEDIUM,HIGH} }` |
| `GET /api/admin/audit` | `?page&size` `200 paged { at, actor, action, targetType, targetId, detail }`. Write audit rows for exam create/update/status, assignment add/remove, user create, review events (consume `FlagReviewedEvent`). Table `audit_log` is **owned by admin package** (own entity + repo inside `admin`). |

### Load test
| Method + path | Request | Success |
|---|---|---|
| `POST /api/admin/loadtest/seed` | `{sessions: 500, proctors: 3, examTitle?}` | `201 { examId, candidateUsernamePrefix: "load_c", password: "load-pass-1", proctorUsernames: [] }` Creates users `load_c0001..`, an ACTIVE exam, assignments. Idempotent per examTitle. |
| `DELETE /api/admin/loadtest/{examId}` | | `204` cleans up seeded users/sessions/signals/flags |
| `GET /api/admin/loadtest/results` | | `200 [ { id, startedAt, config, summary } ]` reading JSON files from `loadtest/results/` |
| `GET /api/admin/loadtest/results/{id}` | | `200 full report JSON` |

## Load-test tool (`loadtest/`, standalone Maven module or single Java 21 class using `HttpClient` + virtual threads)
Scenario: for N=500 candidates -> login -> start session -> ack notice -> send a batch every 2 s for 120 s. Mix: ~92% benign batches (visibility toggles, allowlisted elements), ~6% with a synthetic overlay payload, ~2% with a tamper/iframe. A subscriber STOMP client (1–3 proctors) records WS delivery lag (flag `createdAt` -> receive time).
Report JSON (`loadtest/results/<yyyyMMdd-HHmmss>.json`):
```json
{ "id":"", "startedAt":"", "config":{"sessions":500,"batchIntervalMs":2000,"durationSec":120,"signalsPerBatchAvg":8},
  "summary":{"requests":0,"errors":0,"errorRatePct":0,"ingestLatencyMs":{"p50":0,"p95":0,"p99":0,"max":0},
             "signalsIngested":0,"flagsRaised":0,"wsLagMs":{"p50":0,"p95":0,"p99":0},"throughputReqPerSec":0,
             "app":{"jvm":"","db":"h2|postgres"}},
  "verdict":"PASS|FAIL", "thresholds":{"p95Ms":300,"errorRatePct":1,"wsLagP95Ms":2000} }
```
Also write a human-readable `loadtest/results/<id>.md` summary. Provide `loadtest/run.sh`.

## Milestones (do in order; tick in your STATUS)
- [ ] M1 Exam CRUD + status transitions + validation + tests (MockMvc, role matrix)
- [ ] M2 Users + assignments (single + bulk) + guards + tests
- [ ] M3 Overview + audit log (+ consume `FlagReviewedEvent`)
- [ ] M4 Loadtest seed/cleanup endpoints
- [ ] M5 Loadtest runner (login, sessions, batches) + report JSON/MD + results endpoints. Run first at 50 sessions, then 500.
- [ ] M6 Postgres profile + docker-compose for the load test run; tune pool sizes and indexes **in your own package config only**; propose `common` changes via requests.
- [ ] M7 Hardening: rate limiting filter on `/api/sessions/*/signals` is NOT yours (candidate); you own login brute-force limiter + security headers + README security notes (CSRF disabled for demo, how to enable).

## Agent prompt (paste into the member's agent)
```
You are the ADMIN-role agent for the Browser Overlay Detection Dashboard. You work on branch member/aakarsh.
First read AGENTS.md, docs/CONTRACT.md and docs/roles/ADMIN.md in full, and run `git fetch origin` then read
origin/main:AGENTS.md and origin/main:coord/DIRECTIVES/aakarsh.md at the start of every cycle (directives override your plan).
You may edit only com.examguard.admin, src/test/**/admin/**, and loadtest/**. Replace the 501 stubs in the admin controllers
with working implementations that match docs/roles/ADMIN.md exactly (paths, status codes, JSON shapes, error codes from CONTRACT §1).
Work milestone by milestone (M1..M7). Write tests as you go; keep `./mvnw -B verify` green before each push.
Use common.repo repositories and the AccessGuard from skeleton; do not edit common. If you need a change in common or the contract,
write coord/requests/aakarsh-<topic>.md and use a workaround. Do not call other roles' services; use the contract and domain events.
After each meaningful step commit, push to origin member/aakarsh, and update coord/STATUS/aakarsh.md using the template in AGENTS.md §6.
Then continue to the next item without waiting for a human. Never force-push. Never edit AGENTS.md.
For the load test: measure honestly, report real numbers, and if thresholds fail, record the bottleneck analysis in the report rather than adjusting thresholds.
```
