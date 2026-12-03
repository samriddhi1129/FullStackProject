# ARCHITECT AGENT PROMPT (run once, on `main`, before anyone else starts)

Paste everything below the line into the agent. Run it from the repo root that already contains
`AGENTS.md`, `docs/CONTRACT.md`, `docs/roles/*`, `coord/*`.

---

You are the **Architect agent** for a 4-person Spring Boot project, "Browser Overlay Detection Dashboard".
Three teammates will each implement one role (ADMIN, CANDIDATE, PROCTOR) in parallel, with their own AI agents, and a fourth builds the frontend.
Your job is a **one-time skeleton** so that each role can be developed on a separate branch and later merged with **zero or near-zero conflicts**.

## Read first
1. `AGENTS.md` (team rules)
2. `docs/CONTRACT.md` (binding: entities, DTOs, enums, events, scoring, WebSocket, error format)
3. `docs/roles/ADMIN.md`, `CANDIDATE.md`, `PROCTOR.md` (the endpoints each role will own; you create the stubs for them)

## Deliverables (commit on `main`, small logical commits, then tag `skeleton-v1`)

1. **Maven project** at repo root: Java 21, Spring Boot 3.3+, dependencies: web, websocket, security, data-jpa, validation, actuator, H2 (dev/test), PostgreSQL driver (profile `pg`), Lombok optional (prefer records for DTOs), springdoc-openapi (so the frontend can read `/v3/api-docs`), spring-boot-starter-test, spring-security-test. Redis is OPTIONAL: do not add it now.
2. **Package layout** exactly as CONTRACT §9. Create `package-info.java` in `admin`, `candidate`, `proctor` stating the owner and "do not edit outside your package".
3. **`common.domain`**: all entities from CONTRACT §3 with the required indexes. `common.repo`: Spring Data repositories with the query methods the roles will obviously need (by exam, by session, by status/severity, paged). Use UUID ids.
4. **`common.dto`**: Java records for every DTO in CONTRACT §7, plus request/response records named in the role docs (put them in the *role's* package instead if they are role-specific). Add simple static mappers.
5. **`common.event`**: the four events from CONTRACT §8 as records.
6. **`common.error`**: `ApiError` record, error-code enum, `@RestControllerAdvice` producing the exact body in CONTRACT §1. Custom exceptions: `NotFoundException`, `ConflictException`, `ForbiddenException`, `ApiException(code,status,msg)`.
7. **`common.security`**: Spring Security with session-cookie login at `/api/auth/login|logout|me`, `AppUser` backed by JPA, BCrypt, method security enabled, role rules:
   - `/api/admin/**`, `POST|PUT|DELETE /api/exams/**` -> ADMIN
   - `/api/proctor/**`, flag/review endpoints -> PROCTOR or ADMIN
   - candidate session endpoints -> CANDIDATE
   - `/ws/**` handshake requires authentication
   Provide a `CurrentUser` helper (static or argument resolver) and an `AccessGuard` bean with `assertAssigned(userId, examId, assignmentRole)` so roles don't re-implement authorization.
   Seed users per CONTRACT §1 via a `DevDataSeeder` (profile `dev`, default). Also seed one demo exam (DRAFT) with a notice text and 5 sample questions.
8. **`common.config`**: STOMP/WebSocket config (`/ws`, `/ws-sockjs`, broker `/topic`, app prefix `/app`) and a **`ChannelInterceptor` stub** `TopicAuthInterceptor` that delegates to an `AccessGuard` call (PROCTOR role member will finish it). Async executor bean named `scoringExecutor` and `broadcastExecutor`. Jackson config (ISO dates, no timestamps, ignore unknown).
9. **Stub controllers** in `admin`, `candidate`, `proctor`: one controller class per role doc section, every endpoint from the role docs present with correct mapping, security annotation, and body returning `501 NOT_IMPLEMENTED` via `ApiException`. Each role later replaces the bodies. Service classes: empty interfaces + `@Service` impl stubs named in the role docs so tests can be written against them.
10. **Tests**: one `ContextLoadsTest`, one `SecurityRulesTest` (matrix of role vs endpoint -> expected 401/403/501 using MockMvc), one `ContractShapeTest` that serialises each DTO and asserts the JSON field names match CONTRACT §7. These tests must pass on `main` and stay green forever.
11. **Frontend placeholder**: empty `frontend/README.md` pointing to `docs/roles/FRONTEND.md`. Configure Spring to serve `frontend/dist` copy from `src/main/resources/static` (document the copy step). Enable CORS for `http://localhost:5173` in the dev profile with credentials.
12. **Loadtest placeholder**: `loadtest/README.md` only.
13. **`README.md`** (how to run: `./mvnw spring-boot:run`, login users, swagger URL, profiles) and **`docs/ARCHITECTURE.md`** (diagram in text, package map, event flow: candidate -> persists -> scoring -> FlagRaisedEvent -> proctor broadcast; where each role plugs in; how to add a feature without touching `common`).
14. **CI**: `.github/workflows/ci.yml` running `./mvnw -B verify` on push to any branch and PRs.
15. **`.gitignore`, `.editorconfig`, `.gitattributes`** (LF endings).
16. Create branches `member/aakarsh`, `member/kajal`, `member/kushagra`, `member/samriddhi` from the tagged commit and push all branches + tag.

## Rules for you
- Do not implement business logic (scoring, review, exam CRUD). Stubs only. The goal is **structure and plug points**.
- Do not deviate from CONTRACT names. If something in the contract is ambiguous or wrong, write `coord/requests/architect-<topic>.md` and choose the most conservative reading; do not silently change it.
- Prefer boring, explicit code. No custom annotations, no reflection tricks, no code generation beyond what Spring Boot gives.
- `./mvnw verify` must be green before you tag.
- Keep `common` small. Anything role-specific belongs in that role's package.
- When finished, write `coord/STATUS/architect.md` with: what exists, how to run, known gaps, and a short "first tasks" list per member (copy from the role docs' milestone lists, do not invent new ones).

## Definition of done
A fresh clone on `member/kajal` can run the app, log in as `candidate1`, call `POST /api/exams/{id}/sessions` and get a `501` JSON error in the contract shape, while `SecurityRulesTest` proves proctors and candidates are separated. All four branches exist on origin and are identical to `skeleton-v1`.
