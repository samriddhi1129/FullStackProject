# Architecture Overview

## High-Level System Diagram

```
+----------------------------+          REST + JSESSIONID           +----------------------------------+
|  Frontend (React + Vite)   | -----------------------------------> |  Spring Boot API (/api/**)       |
|  frontend/                 |                                      |                                  |
|  - Admin / Candidate /     | <------ STOMP/WS (/ws, /topic) ----- |  WebSocket Broker (/topic)       |
|    Proctor UI              |                                      |  TopicAuthInterceptor            |
|  - MutationObserver        |                                      +----------------------------------+
|    collector               |                                        |         |            |
+----------------------------+                                        v         v            v
                                                                 [admin]   [candidate]   [proctor]
                                                                    |           |            |
                                                                    +-----+-----+------------+
                                                                          |
                                                                          v
                                                          +-------------------------------+
                                                          | com.examguard.common          |
                                                          | domain, repo, dto, event,     |
                                                          | security, error, config       |
                                                          +-------------------------------+
                                                                          |
                                                                          v
                                                                  H2 (dev) / PostgreSQL (pg)
```

## Package Map & Ownership

| Path | Owner | Responsibility |
|---|---|---|
| `com.examguard.common` | Skeleton (frozen) | Shared entities, Spring Data repos, DTOs, domain events, `GlobalExceptionHandler`, `SecurityConfig`, `AccessGuard`, `WebSocketConfig`, `AsyncConfig` |
| `com.examguard.admin` | `aakarsh` (`member/aakarsh`) | Exam CRUD & lifecycle, user management, assignments, overview, `audit_log`, load-test seed/cleanup/results |
| `com.examguard.candidate` | `kajal` (`member/kajal`) | Session start/ack/paper/end, batched signal ingest, rate limiting, server-side scoring rules (`R1`–`R6`), flag deduplication, auto-abandon job |
| `com.examguard.proctor` | `kushagra` (`member/kushagra`) | Assigned exam summary, session/flag queries, evidence & timeline, flag review workflow, CSV export, live STOMP broadcasting & throttling |
| `frontend/` | `samriddhi` (`member/samriddhi`) | React SPA, MSW mocks, `MutationObserver` collector, demo panel |
| `loadtest/` | `aakarsh` (`member/aakarsh`) | 500-session concurrent synthetic load-test runner & JSON/MD reports |

## Event Flow (Candidate -> Scoring -> Proctor Broadcast)

1. **Ingest (`candidate`)**: `SignalIngestController` receives `POST /api/sessions/{id}/signals`, checks session ownership/notice/rate-limit, validates payloads, persists `Signal` rows in batch, publishes `SignalsPersistedEvent(sessionId, examId, signalIds)`, and returns `202 Accepted` immediately.
2. **Async Scoring (`candidate`)**: `@Async("scoringExecutor")` listener on `SignalsPersistedEvent` evaluates `ScoringRule`s (`R1`–`R6`), updates `Signal.score/ruleId/flagId`, creates or extends deduplicated `Flag` rows, updates `ExamSession` aggregates (`riskScore`, `signalCount`, `flagCount`, `lastSignalAt`), and publishes `FlagRaisedEvent` and `SessionChangedEvent`.
3. **Live Broadcast (`proctor`)**: `@Async("broadcastExecutor")` listeners on `FlagRaisedEvent`, `FlagReviewedEvent`, and `SessionChangedEvent` wrap DTOs in `WsEventEnvelope` and send via `SimpMessagingTemplate` to `/topic/exams/{examId}/flags` and `/topic/exams/{examId}/sessions` (with 1/sec/session throttling).
4. **Optional Audit (`admin`)**: Listener on `FlagReviewedEvent` records entries in `admin`-owned `audit_log`.

## Plug Points (Adding Features Without Touching `common`)

- **Role Controllers & Services**: All stubs exist in `admin`, `candidate`, and `proctor`. Replace `501 NOT_IMPLEMENTED` bodies and add role-specific DTOs inside `<role>.dto`, `<role>.service`, etc.
- **Cross-Role Decoupling**: Never import another role's classes. Read/write shared entities via `common.repo` (per `docs/CONTRACT.md` §8 write ownership) and communicate via `ApplicationEventPublisher` + `common.event` records.
- **Authorization**: Reuse `CurrentUser` (`common.security.CurrentUser`) and `AccessGuard.assertAssigned(userId, examId, AssignmentRole)` instead of reimplementing checks.
- **STOMP Topic Authorization (`proctor`)**: Implement `com.examguard.common.config.StompTopicGuard` as a Spring `@Component` inside `com.examguard.proctor`. `TopicAuthInterceptor` automatically delegates all STOMP frames to it when present.
- **Role-Specific Config**: Add `src/main/resources/application-<role>.yml` (e.g., `application-candidate.yml` for Hibernate batch tuning); `application.yml` already imports it optionally.
- **Admin Audit & Custom Locking**: Define role-owned JPA entities/repositories (e.g. `audit_log` in `admin`, or pessimistic locking `@Query` sub-interfaces in `proctor`) inside your own package.
