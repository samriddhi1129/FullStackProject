# CONTRACT.md — Single Source of Truth
CONTRACT version: v1.1

Everything here is binding for all four members. Do NOT change it on your own branch.
To request a change: add `coord/requests/<member>-<short-topic>.md` (see AGENTS.md §7).

Product: **Browser Overlay Detection Dashboard**. Inside a controlled demo exam, the candidate page collects only
**first-party page-integrity signals** (visibility changes, unexpected DOM elements). The server scores them and
raises **flags** for **human review**. Flags are *review cues*, never proof or an automatic penalty.

---

## 1. Conventions

- Java 21, Spring Boot 3.3+, Maven, base package `com.examguard`.
- All REST under `/api`, JSON, `camelCase`. Times are ISO-8601 UTC strings (`Instant`).
- All ids are UUID strings.
- Auth: Spring Security, **session cookie** (`JSESSIONID`). CSRF disabled for `/api/**` and `/ws/**` (demo only; note in README).
  - `POST /api/auth/login` body `{ "username": "", "password": "" }` -> `200 { "id", "username", "displayName", "role" }`
  - `POST /api/auth/logout` -> `204`
  - `GET /api/auth/me` -> `200` same shape, or `401`
- Roles: `ADMIN`, `PROCTOR`, `CANDIDATE`. Role is a single value on `AppUser`.
- Pagination (list endpoints that say "paged"): `?page=0&size=20` -> `{ "items": [], "page": 0, "size": 20, "total": 0 }`
- Error body (every non-2xx):
  ```json
  { "status": 400, "code": "VALIDATION_FAILED", "message": "human readable", "details": [{"field":"x","issue":"y"}], "timestamp": "..." }
  ```
  Codes: `VALIDATION_FAILED, UNAUTHENTICATED, FORBIDDEN, NOT_FOUND, CONFLICT, EXAM_NOT_ACTIVE, NOT_ASSIGNED, NOTICE_NOT_ACKNOWLEDGED, SESSION_CLOSED, PAYLOAD_TOO_LARGE, RATE_LIMITED`.
- Seed users (created by the skeleton, dev profile): `admin/admin123`, `proctor1/proctor123`, `proctor2/proctor123`, `candidate1..candidate5/cand123`.

## 2. Enums

| Enum | Values |
|---|---|
| `Role` | ADMIN, PROCTOR, CANDIDATE |
| `ExamStatus` | DRAFT, ACTIVE, ENDED |
| `SessionStatus` | CREATED, ACTIVE, ENDED, ABANDONED |
| `SignalType` | VISIBILITY_HIDDEN, VISIBILITY_VISIBLE, WINDOW_BLUR, WINDOW_FOCUS, DOM_ELEMENT_ADDED, DOM_ELEMENT_REMOVED, DOM_ATTR_CHANGED, IFRAME_ADDED, FULLSCREEN_EXIT |
| `Severity` | NONE, LOW, MEDIUM, HIGH |
| `FlagStatus` | OPEN, IN_REVIEW, CONFIRMED, DISMISSED |
| `AssignmentRole` | PROCTOR, CANDIDATE |

## 3. Data model (JPA entities live in `com.examguard.common.domain`, owned by the skeleton)

| Entity | Fields |
|---|---|
| `AppUser` | id, username (unique), passwordHash, displayName, role |
| `Exam` | id, title, description, status, startsAt, endsAt, durationMinutes, noticeVersion (int), noticeText, createdBy, createdAt |
| `ExamAssignment` | id, examId, userId, assignmentRole, createdAt. Unique(examId,userId) |
| `ExamSession` (table `exam_session`) | id, examId, candidateId, status, noticeAckedAt (nullable), startedAt, endedAt, lastSignalAt, riskScore (int 0-100), signalCount, flagCount |
| `Signal` | id, sessionId, batchId, type, clientTime, serverTime, payload (JSON text), score (int), ruleId (nullable), flagId (nullable) |
| `Flag` | id, sessionId, examId, ruleId, severity, score, status, title, summary, firstSignalAt, lastSignalAt, signalCount, createdAt, updatedAt |
| `Review` | id, flagId, reviewerId, statusSet (FlagStatus), note, createdAt |

Indexes required: `signal(session_id, server_time)`, `signal(session_id, batch_id)` (non-unique), `flag(exam_id, status, severity)`.
Batch idempotency is enforced by the Candidate role: check `existsBySessionIdAndBatchId` before insert, serialized per session (e.g. striped lock), so concurrent retries cannot double-insert.

## 4. Signal payload schema (client -> server)

Common fields on each signal in a batch:
```json
{ "type": "DOM_ELEMENT_ADDED", "clientTime": "2026-01-01T10:00:00.123Z", "seq": 42, "payload": { } }
```
`seq` is a per-session monotonically increasing integer from the client (used for ordering / gap detection).

Payload by type (all fields optional unless noted; server must tolerate unknown keys):

| Type | Payload |
|---|---|
| `VISIBILITY_HIDDEN` / `VISIBILITY_VISIBLE` | `{ "visibilityState": "hidden" }` (VISIBLE may include `"hiddenForMs": 8200`) |
| `WINDOW_BLUR` / `WINDOW_FOCUS` | `{ "blurredForMs": 12000 }` on FOCUS |
| `DOM_ELEMENT_ADDED` | `{ "tag": "div", "selector": "body > div#x", "id": "", "classes": ["a"], "position": "fixed", "zIndex": 2147483647, "opacity": 1.0, "pointerEvents": "auto", "coveragePct": 78.5, "rect": {"x":0,"y":0,"w":1280,"h":720}, "textLen": 120, "attrs": {"data-exam-ui": "toast"}, "allowlisted": false }` |
| `DOM_ELEMENT_REMOVED` | `{ "selector": "", "tag": "" }` |
| `DOM_ATTR_CHANGED` | `{ "selector": "", "attribute": "style", "oldValue": "", "newValue": "", "protectedTarget": true }` |
| `IFRAME_ADDED` | `{ "src": "about:blank", "selector": "", "crossOrigin": true, "coveragePct": 90 }` |
| `FULLSCREEN_EXIT` | `{}` |

**Privacy rules (hard):** never collect keystrokes, clipboard, screenshots, other-tab info, URLs of other tabs, or anything outside the demo exam page DOM.
Text content is NOT sent, only `textLen`. `allowlisted` is a client hint; the server re-checks via `attrs["data-exam-ui"]` and never trusts it alone for downgrading.
Max 100 signals/batch, max 64 KB body. Over that -> `413 PAYLOAD_TOO_LARGE`.

## 5. Scoring rules (server-side, implemented by CANDIDATE role in `com.examguard.candidate.scoring`)

The client never sends a score. Each signal gets a `score` and optional `ruleId`.

| ruleId | Condition | Points |
|---|---|---|
| `R1_OVERLAY` | `DOM_ELEMENT_ADDED`, not allowlisted, position in (fixed, absolute, sticky), zIndex >= 1000, coveragePct >= 30 | 60 |
| `R1B_TRANSPARENT` | same as R1 and (pointerEvents == "none" OR opacity < 0.2) | +15 |
| `R2_IFRAME` | `IFRAME_ADDED` and crossOrigin or coveragePct >= 30 | 50 |
| `R3_TAMPER` | `DOM_ATTR_CHANGED` with protectedTarget == true | 40 |
| `R4_VIS_LONG` | `VISIBILITY_VISIBLE` with hiddenForMs > 5000 | 20 |
| `R4B_VIS_REPEAT` | 3+ `VISIBILITY_HIDDEN` for the same session in 5 minutes | +20 |
| `R5_BLUR_LONG` | `WINDOW_FOCUS` with blurredForMs > 10000 | 10 |
| `R6_FULLSCREEN` | `FULLSCREEN_EXIT` | 15 |
| `BENIGN` | allowlisted (server-verified) added elements, small elements (coveragePct < 5), removals | 0, no flag |

Severity from flag score: `0 -> NONE` (no flag), `1-24 -> LOW`, `25-49 -> MEDIUM`, `>=50 -> HIGH`.
Flag creation: one flag per (session, ruleId, selector-or-null) within a 30 s window (dedupe by extending `lastSignalAt`, `signalCount`, and escalating `score` if higher).
`ExamSession.riskScore = min(100, sum of distinct flag scores)`.
All flag `summary` text must be phrased as an observation, e.g. "Full-viewport fixed element appeared above exam content", never "cheating detected".

## 6. WebSocket / STOMP (owned by PROCTOR role, skeleton provides config)

- Endpoint: `/ws` (native WebSocket; SockJS fallback at `/ws-sockjs`). Auth via the HTTP session cookie.
- App prefix `/app` (unused for now), broker prefix `/topic`.
- Topics:
  - `/topic/exams/{examId}/flags` — flag events
  - `/topic/exams/{examId}/sessions` — session summary events (status/riskScore changes, throttled to max 1/sec per session)
- Subscribe authorization: `ADMIN`, or `PROCTOR` with an `ExamAssignment` for that exam. Anyone else -> subscription rejected. `CANDIDATE` can never subscribe.

Event envelope:
```json
{ "type": "FLAG_CREATED | FLAG_UPDATED | FLAG_REVIEWED | SESSION_UPDATED", "examId": "uuid", "at": "ISO", "flag": { /* FlagDto */ }, "session": { /* SessionSummaryDto, for SESSION_UPDATED */ } }
```

## 7. Shared DTOs

```json
// ExamDto
{ "id","title","description","status","startsAt","endsAt","durationMinutes","noticeVersion","noticeText","createdAt" }

// AssignmentDto
{ "id","examId","user": {"id","username","displayName"},"assignmentRole","createdAt" }

// SessionSummaryDto
{ "id","examId","candidate":{"id","username","displayName"},"status","startedAt","endedAt","lastSignalAt","riskScore","signalCount","flagCount","maxSeverity" }

// SignalDto
{ "id","sessionId","type","clientTime","serverTime","payload":{},"score","ruleId","flagId" }

// FlagDto
{ "id","sessionId","examId","candidate":{"id","username","displayName"},"ruleId","severity","score","status","title","summary","advisory":true,"firstSignalAt","lastSignalAt","signalCount","createdAt","updatedAt" }

// ReviewDto
{ "id","flagId","reviewer":{"id","username","displayName"},"statusSet","note","createdAt" }

// TimelineItemDto  (merged chronological view for one session)
{ "at","kind":"SIGNAL|FLAG_CREATED|FLAG_UPDATED|REVIEW|SESSION_STARTED|SESSION_ENDED|NOTICE_ACKED","ref":"uuid","label","severity","payload":{} }
```
`advisory` is always `true`; the UI must show "Review cue — not proof" wherever flags appear.

## 8. Internal domain events (Spring `ApplicationEventPublisher`, in `com.examguard.common.event`)

Roles are decoupled through these events and the repository layer, not by calling each other's services.

| Event | Published by | Consumed by |
|---|---|---|
| `SignalsPersistedEvent(sessionId, examId, List<UUID> signalIds)` | CANDIDATE | CANDIDATE scoring (async) |
| `FlagRaisedEvent(flagId, examId, boolean created)` | CANDIDATE | PROCTOR (broadcast) |
| `SessionChangedEvent(sessionId, examId)` | CANDIDATE | PROCTOR (broadcast) |
| `FlagReviewedEvent(flagId, examId, reviewId)` | PROCTOR | PROCTOR (broadcast), ADMIN (audit, optional) |

## 9. Package ownership

```
com.examguard
  common/      SKELETON ONLY (domain, repo, dto, event, security, error, config). Changes via request.
  admin/       ADMIN member
  candidate/   CANDIDATE member
  proctor/     PROCTOR member
frontend/      FRONTEND member
loadtest/      ADMIN member
```

## 10. Done criteria for the demo (all must be demonstrable)

1. Admin creates an exam, activates it, assigns proctors + candidates.
2. Candidate acknowledges the monitoring notice, then takes the demo exam.
3. "Inject synthetic overlay" button -> HIGH flag appears on proctor dashboard live (< 2 s).
4. "Benign DOM change" button (allowlisted toast) -> signal stored, score 0, no flag.
5. Proctor opens flag -> evidence + session timeline -> sets status with a review note.
6. Load test: 500 concurrent sessions, batches every 2 s for 2 minutes. Results report (p50/p95/p99 ingest latency, error rate, flags raised, WS delivery lag) saved to `loadtest/results/` and viewable by admin.
