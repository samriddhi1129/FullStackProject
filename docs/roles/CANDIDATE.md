# ROLE SPEC — CANDIDATE (member: kajal, branch `member/kajal`)

Owns: `com.examguard.candidate` (sessions, signal ingest, **server-side scoring**). Read `AGENTS.md` and `docs/CONTRACT.md` first.

## Responsibility
Let an assigned candidate start a session, acknowledge the monitoring notice, receive the demo exam paper, send **batched** first-party signals, and have those signals **scored and flagged server-side**. Publish domain events so the Proctor role can broadcast.

## API contract (role CANDIDATE unless noted)

| Method + path | Request | Success | Errors |
|---|---|---|---|
| `POST /api/exams/{examId}/sessions` | none | `201 { sessionId, status: "CREATED", noticeVersion, noticeText, requiresAck: true }`. If the candidate already has a non-ended session for this exam, return it with `200`. | `403 NOT_ASSIGNED`, `409 EXAM_NOT_ACTIVE` |
| `POST /api/sessions/{id}/ack-notice` | `{ noticeVersion }` | `200 SessionSummaryDto`, session -> ACTIVE, sets `noticeAckedAt`, `startedAt` | `409 CONFLICT` if version mismatch, `403` if not owner |
| `GET /api/sessions/{id}/paper` | | `200 { examTitle, durationMinutes, endsAt, questions: [{id, text, options: []}] }` (5 static demo questions; no answers) | `403 NOTICE_NOT_ACKNOWLEDGED` |
| `POST /api/sessions/{id}/signals` | `{ batchId (uuid), clientSentAt, signals: [{type, clientTime, seq, payload}] }` (CONTRACT §4) | `202 { accepted: n, duplicate: bool, nextExpectedSeq }` | `400`, `403 NOTICE_NOT_ACKNOWLEDGED`, `403` not owner, `409 SESSION_CLOSED`, `413`, `429 RATE_LIMITED` |
| `POST /api/sessions/{id}/end` | none | `200 SessionSummaryDto` (status ENDED, `endedAt`) | `403`, `409 SESSION_CLOSED` is idempotent -> 200 |
| `GET /api/sessions/{id}` | | `200 SessionSummaryDto` (own session only; candidates never see flags or scores of their own session — return `riskScore: null, flagCount: null, maxSeverity: null` for CANDIDATE role) | `403`, `404` |

Behavioral requirements:
- **Idempotent batches**: same `(sessionId, batchId)` twice -> `202 {duplicate:true}`; no double storage (check `existsBySessionIdAndBatchId` first and serialize per session (striped lock) so concurrent retries cannot double-insert).
- **Fast ack**: the POST returns after persisting signals (single batched `saveAll`), then scoring runs **asynchronously** on `scoringExecutor` after publishing `SignalsPersistedEvent`.
- **Rate limit**: max 10 batches / 10 s per session (in-memory token bucket; Redis optional later). Excess -> 429 with `Retry-After`.
- **Validation**: types from `SignalType`; `clientTime` within +/- 10 min of server time (else accept but clamp `serverTime` ordering and add `payload._skew=true`); payload size per signal <= 4 KB; unknown payload keys kept.
- **Server re-check of allowlist**: `attrs["data-exam-ui"]` present => benign candidate; client `allowlisted` is ignored on its own.
- After scoring: update `Signal.score/ruleId/flagId`, create/extend `Flag` per CONTRACT §5 dedupe, update `ExamSession.riskScore/signalCount/flagCount/lastSignalAt`, publish `FlagRaisedEvent(flagId, examId, created)` and `SessionChangedEvent` (the Proctor role throttles).
- Session auto-abandon: scheduled job marks ACTIVE sessions with no signal for 5 min as ABANDONED (property-configurable).

## Scoring module (`com.examguard.candidate.scoring`)
- `ScoringRule` interface: `Optional<RuleHit> evaluate(Signal s, SessionContext ctx)`; one class per rule R1..R6 from CONTRACT §5; `ScoringService` combines hits (take highest base + additive "B" rules).
- Pure-function unit tests for **each rule** with table-driven cases (include benign: allowlisted toast, 3% tiny tooltip; and borderline: coverage 29.9 vs 30, zIndex 999 vs 1000).
- Flag text generator: observation phrasing only (CONTRACT §5 last line).
- Make weights/thresholds configurable via `@ConfigurationProperties("examguard.scoring")` with defaults = CONTRACT.

## Milestones
- [ ] M1 Start session + ack + paper + guards + tests
- [ ] M2 Signal ingest: validation, idempotent batches, persistence (bulk), 202 response, rate limit
- [ ] M3 Scoring rules R1–R6 + unit tests + config properties
- [ ] M4 Async pipeline: events -> scoring -> flags -> session aggregates -> publish events; integration test with `@SpringBootTest` that posts a synthetic overlay batch and asserts a HIGH flag exists and `FlagRaisedEvent` was published
- [ ] M5 End session, abandon job, ownership/privacy tests (candidate cannot read another candidate's session; candidate sees no scores)
- [ ] M6 Performance: batch insert tuning (`hibernate.jdbc.batch_size`, `order_inserts` in your own `application-candidate.yml` snippet merged via `spring.config.import`), ingest p95 < 300 ms at 500 sessions on H2 locally; coordinate with ADMIN's load test by reading `origin/member/aakarsh:loadtest/results/*`
- [ ] M7 Edge cases: out-of-order `seq`, gaps (record `payload._seqGap`), huge batches, malformed JSON

## Agent prompt (paste into the member's agent)
```
You are the CANDIDATE-role agent for the Browser Overlay Detection Dashboard. You work on branch member/kajal.
At the start of every cycle: git fetch origin, then read origin/main:AGENTS.md and origin/main:coord/DIRECTIVES/kajal.md
(directives override your own plan). Read docs/CONTRACT.md and docs/roles/CANDIDATE.md in full.
You may edit only com.examguard.candidate, src/test/**/candidate/**, and src/main/resources/application-candidate.yml.
Replace the 501 stubs with working code matching docs/roles/CANDIDATE.md exactly (paths, codes, JSON, error codes).
Your core deliverable is the server-side scoring pipeline: signals in -> persisted fast -> scored async -> flags created/deduped ->
FlagRaisedEvent and SessionChangedEvent published (CONTRACT §8). The Proctor role consumes those events; never call its classes.
Test first for scoring rules (table-driven). Keep ./mvnw -B verify green before every push.
Do not edit common or the contract; file coord/requests/kajal-<topic>.md instead and work around it.
Privacy: you may only persist what CONTRACT §4 allows; reject or strip anything else. Flag wording must be observational, never accusatory.
After each meaningful step: commit, push origin member/kajal, update coord/STATUS/kajal.md (AGENTS.md §6 template). Continue to the next milestone item without waiting.
Never force-push. Never edit AGENTS.md.
```
