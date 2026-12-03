# STATUS architect — 2026-12-03

Role: ARCHITECT   Branch: `main`   Tags: `skeleton-v1`, `skeleton-v1.1` (`ce2d23c`)

## Contract v1.1 Sync
- **Contract version:** `v1.1` applied in commit `ce2d23cca222a6845d454675e42edd7c58126ece` (tagged `skeleton-v1.1`; `skeleton-v1` remains unchanged at `d627b472b1183bde87f0bd9c66146fa8466d7c7c`).
- **Change:** `signal(session_id, batch_id)` is a non-unique index (`idx_signal_batch_session` on `Signal`); batch idempotency is enforced in the Candidate role via `SignalRepository.existsBySessionIdAndBatchId` + per-session serialization (striped lock).
- **Open requests:** None (`coord/requests/architect-signal-unique-index.md` accepted and removed).
- **Branch sync results:**
  - `member/aakarsh`: merged `origin/main` -> `8403c885d7490d74d1d995347f5c087e0697c027`, `./mvnw -B -o verify` green (73/73), pushed.
  - `member/kajal`: merged `origin/main` -> `c08f6a1b24d4b7bb410525258b4d6810de7cd09e`, `./mvnw -B -o verify` green (73/73), pushed.
  - `member/kushagra`: merged `origin/main` -> `a3a058258f89af742eec6e3bf2a1d81ef54125d6`, `./mvnw -B -o verify` green (73/73), pushed.
  - `member/samriddhi`: merged `origin/main` -> `76a5d6062d30c4838cb3e9759884965f3022f30c`, `./mvnw -B -o verify` green (73/73), pushed.

## What exists
- **Maven project** (`pom.xml`, `./mvnw`): Java 21, Spring Boot 3.3.6 (`web`, `websocket`, `security`, `data-jpa`, `validation`, `actuator`, `h2`, `postgresql`, `springdoc-openapi-starter-webmvc-ui`, `spring-boot-starter-test`, `spring-security-test`).
- **Common layer (`com.examguard.common`)**:
  - `domain`: all 7 enums (`Role`, `ExamStatus`, `SessionStatus`, `SignalType`, `Severity`, `FlagStatus`, `AssignmentRole`) and all 7 JPA entities (`AppUser`, `Exam`, `ExamAssignment`, `ExamSession`, `Signal`, `Flag`, `Review`) with UUID ids and required indexes.
  - `repo`: Spring Data repositories for all 7 entities with exam/session/status/severity/paged query methods.
  - `dto`: Java records for all shared DTOs (`ExamDto`, `AssignmentDto`, `SessionSummaryDto`, `SignalDto`, `FlagDto`, `ReviewDto`, `TimelineItemDto`, `AuthUserDto`, `UserRefDto`, `PagedResponse`, `WsEventEnvelope`) + static `DtoMapper`.
  - `event`: `SignalsPersistedEvent`, `FlagRaisedEvent`, `SessionChangedEvent`, `FlagReviewedEvent`.
  - `error`: `ErrorCode`, `ApiError`, `ApiException`, `NotFoundException`, `ConflictException`, `ForbiddenException`, `GlobalExceptionHandler`.
  - `security`: session-cookie auth (`POST /api/auth/login`, `POST /api/auth/logout`, `GET /api/auth/me`), `AppUserDetails`, `AppUserDetailsService`, `CurrentUser`, `AccessGuard`, `SecurityConfig` (method security, role URL rules, JSON 401/403, dev CORS for `http://localhost:5173`), `DevDataSeeder` (`admin`, `proctor1`, `proctor2`, `candidate1..candidate5`, plus 1 `DRAFT` demo exam).
  - `config`: `WebSocketConfig` (`/ws`, `/ws-sockjs`, `/topic`, `/app`), `TopicAuthInterceptor` + `StompTopicGuard` plug point, `AsyncConfig` (`scoringExecutor`, `broadcastExecutor`), `DemoQuestions` (5 static demo questions), `OpenApiConfig`.
- **Role stubs**: `package-info.java`, stub controllers returning `501 NOT_IMPLEMENTED` via `ApiException`, and service/scoring interfaces + `@Service` impl stubs in `com.examguard.admin`, `com.examguard.candidate`, and `com.examguard.proctor`.
- **Placeholders & infra**: `frontend/README.md`, `loadtest/README.md`, `src/main/resources/static/.gitkeep`, `README.md`, `docs/ARCHITECTURE.md`, `.github/workflows/ci.yml`, `.gitignore`, `.editorconfig`, `.gitattributes`.
- **Skeleton tests**: `ContextLoadsTest`, `SecurityRulesTest`, `ContractShapeTest`.

## How to run
- Run locally (`dev` profile, H2): `./mvnw spring-boot:run`
- Verify build & tests: `./mvnw -B verify`
- Postgres profile: `./mvnw spring-boot:run -Dspring-boot.run.profiles=pg`
- OpenAPI / Swagger: `http://localhost:8080/v3/api-docs` and `http://localhost:8080/swagger-ui.html`

## Known gaps / contract notes
1. **Contract v1.1 resolved `signal(batch_id, session_id)`**: `idx_signal_batch_session` is non-unique on `(session_id, batch_id)` in `Signal.java`, and `SignalRepository.existsBySessionIdAndBatchId` is present. Batch idempotency is enforced in the Candidate application layer.
2. **5 sample questions**: `Exam` entity in `docs/CONTRACT.md` §3 has no questions field/table, and `docs/roles/CANDIDATE.md` specifies 5 static demo questions for `GET /api/sessions/{id}/paper`. Those 5 sample questions live in `com.examguard.common.config.DemoQuestions`.
3. **STOMP authorization customization**: PROCTOR can implement `com.examguard.common.config.StompTopicGuard` inside `com.examguard.proctor` without editing `common`; `TopicAuthInterceptor` delegates to it automatically.
4. **Role config overrides**: `application.yml` optionally imports `application-admin.yml`, `application-candidate.yml`, and `application-proctor.yml`.

## First tasks per member (from `docs/roles/*.md`)

### aakarsh (`member/aakarsh` — ADMIN + loadtest)
- M1 Exam CRUD + status transitions + validation + tests (MockMvc, role matrix)
- M2 Users + assignments (single + bulk) + guards + tests
- M3 Overview + audit log (+ consume `FlagReviewedEvent`)

### kajal (`member/kajal` — CANDIDATE + scoring)
- M1 Start session + ack + paper + guards + tests
- M2 Signal ingest: validation, idempotent batches, persistence (bulk), 202 response, rate limit
- M3 Scoring rules R1–R6 + unit tests + config properties

### kushagra (`member/kushagra` — PROCTOR + WebSocket)
- M1 Exam list for proctor + session list + flag list (queries, filters, paging, authz) + tests for assigned vs unassigned proctor
- M2 Flag detail (evidence + context + reviews) + review PATCH with transitions + notes + tests
- M3 Timeline endpoint + tests (ordering, benign filter)

### samriddhi (`member/samriddhi` — FRONTEND)
- M1 Scaffold, proxy, API client, auth/login, role routing, mock server (MSW), base layout
- M2 Candidate flow end-to-end on mocks: exam list -> notice -> exam page
- M3 Collector module + unit tests + demo panel (5 triggers) wired to `POST signals` (mock then real)
