# ROLE SPEC — PROCTOR (member: kushagra, branch `member/kushagra`)

Owns: `com.examguard.proctor` (flag queries, evidence, timeline, review workflow, WebSocket broadcast + subscribe auth). Read `AGENTS.md` and `docs/CONTRACT.md` first.

## Responsibility
Give authorised proctors (and admins) a live, reviewable view of flags and sessions for exams they are assigned to. Everything is a **review cue**; the proctor decides.

## API contract (PROCTOR or ADMIN; PROCTOR only for exams they are assigned to — use `AccessGuard.assertAssigned`)

| Method + path | Query / body | Success | Errors |
|---|---|---|---|
| `GET /api/proctor/exams` | | `200 [ { exam: ExamDto, sessionCount, activeSessionCount, openFlagCount, highOpenFlagCount } ]` for assigned (admin: all) | 401 |
| `GET /api/exams/{examId}/sessions` | `?status=&minRisk=&q=&sort=risk,desc|startedAt,desc&page=&size=` | `200 paged SessionSummaryDto` | 403, 404 |
| `GET /api/exams/{examId}/flags` | `?status=&severity=&sessionId=&sort=createdAt,desc|score,desc&page=&size=` | `200 paged FlagDto` | 403, 404 |
| `GET /api/flags/{flagId}` | | `200 { flag: FlagDto, evidence: SignalDto[] (signals linked to flag, ordered by serverTime), context: SignalDto[] (up to 10 signals before first / 10 after last, any rule), reviews: ReviewDto[] }` | 403, 404 |
| `PATCH /api/flags/{flagId}/review` | `{ status: IN_REVIEW|CONFIRMED|DISMISSED, note: string (required for CONFIRMED/DISMISSED, 1-2000 chars) }` | `200 { flag: FlagDto, review: ReviewDto }`. Creates a `Review` row, updates `Flag.status/updatedAt`, publishes `FlagReviewedEvent`, then broadcasts. Allowed transitions: OPEN->IN_REVIEW|CONFIRMED|DISMISSED, IN_REVIEW->CONFIRMED|DISMISSED, CONFIRMED<->DISMISSED allowed only with a new note. | `400 VALIDATION_FAILED` missing note, `403`, `404`, `409 CONFLICT` invalid transition |
| `POST /api/flags/{flagId}/notes` | `{ note }` | `201 ReviewDto` with `statusSet = current status` (note without status change) | 403, 404 |
| `GET /api/flags/{flagId}/reviews` | | `200 ReviewDto[]` | 403, 404 |
| `GET /api/sessions/{sessionId}/timeline` | `?from=&to=&includeBenign=false` | `200 TimelineItemDto[]` merged and ordered: session started, notice acked, signals (score>0 by default; all if `includeBenign=true`), flag created/updated, reviews, session ended | 403, 404 |
| `GET /api/proctor/sessions/{sessionId}` (the plain `/api/sessions/{id}` belongs to CANDIDATE) | | `200 SessionSummaryDto` with scores | 403, 404 |
| `GET /api/exams/{examId}/export/flags.csv` | | `200 text/csv` of flags + latest review (columns: flagId, candidate, severity, score, ruleId, status, firstSignalAt, lastSignalAt, reviewNote) | 403 |

Concurrency: `PATCH review` uses optimistic locking (`@Version` on `Flag` is **not** in the skeleton: use a `SELECT ... FOR UPDATE` repo method inside your package via `@Query` with `@Lock(PESSIMISTIC_WRITE)` on a custom repository interface you define, or request `@Version` via coord/requests). Two proctors reviewing the same flag: second gets `409` if the transition is no longer valid.

## WebSocket / STOMP (CONTRACT §6)
- Finish `TopicAuthInterceptor`: on `SUBSCRIBE` to `/topic/exams/{id}/**`, allow ADMIN or PROCTOR assigned to exam id; otherwise throw -> client receives ERROR frame. Deny CANDIDATE always. Also reject `SEND` from clients to `/topic/**`.
- `@EventListener` for `FlagRaisedEvent` -> load FlagDto -> `SimpMessagingTemplate.convertAndSend("/topic/exams/{id}/flags", envelope)` with `FLAG_CREATED` or `FLAG_UPDATED`.
- `FlagReviewedEvent` -> `FLAG_REVIEWED`.
- `SessionChangedEvent` -> throttle (max 1/sec/session, coalesce latest) -> `SESSION_UPDATED` on `/topic/exams/{id}/sessions`.
- Run broadcasting on `broadcastExecutor`; never block the ingest thread.
- Event envelope exactly as CONTRACT §6.
- Expose `GET /api/proctor/ws-info` -> `200 { endpoint: "/ws", sockjsEndpoint: "/ws-sockjs", topics: ["/topic/exams/{id}/flags", "/topic/exams/{id}/sessions"] }` for the frontend.

## Milestones
- [ ] M1 Exam list for proctor + session list + flag list (queries, filters, paging, authz) + tests for assigned vs unassigned proctor
- [ ] M2 Flag detail (evidence + context + reviews) + review PATCH with transitions + notes + tests
- [ ] M3 Timeline endpoint + tests (ordering, benign filter)
- [ ] M4 WebSocket: subscribe authorization + event listeners + envelope; test using `WebSocketStompClient` (flag event reaches an assigned proctor in < 2 s, unassigned proctor and candidate are refused)
- [ ] M5 Session broadcast throttling, CSV export, `ws-info`
- [ ] M6 Fake-data helper in `src/test` that publishes `FlagRaisedEvent` directly, so you can test without waiting for the Candidate role
- [ ] M7 Performance: flags list query indexes (verify with EXPLAIN on Postgres profile), broadcast under 500 sessions, memory of throttle map

## Agent prompt (paste into the member's agent)
```
You are the PROCTOR-role agent for the Browser Overlay Detection Dashboard. You work on branch member/kushagra.
At the start of every cycle: git fetch origin, then read origin/main:AGENTS.md and origin/main:coord/DIRECTIVES/kushagra.md
(directives override your plan). Read docs/CONTRACT.md and docs/roles/PROCTOR.md in full.
You may edit only com.examguard.proctor and src/test/**/proctor/**. Replace the 501 stubs with working code matching
docs/roles/PROCTOR.md exactly (paths, JSON, status codes, error codes).
You do not depend on the Candidate role's code: it publishes FlagRaisedEvent / SessionChangedEvent (CONTRACT §8) which you consume.
Until it exists, create test fixtures that insert Flag/Signal/Session rows via common.repo and publish those events yourself (test sources only).
Authorization is a headline feature: every endpoint and every STOMP subscription must be checked against ExamAssignment. Write negative tests first.
Never edit common or the contract; file coord/requests/kushagra-<topic>.md instead and work around it.
Wording: flags are advisory review cues; keep API summaries observational.
Keep ./mvnw -B verify green before every push. After each meaningful step commit, push origin member/kushagra, and update
coord/STATUS/kushagra.md (AGENTS.md §6 template). Continue to the next milestone item without waiting for a human.
Never force-push. Never edit AGENTS.md.
```
