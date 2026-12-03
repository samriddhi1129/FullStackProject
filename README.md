# Browser Overlay Detection Dashboard

First-party page-integrity monitoring and advisory review dashboard built with Spring Boot 3.3 (Java 21), STOMP/WebSocket, JPA, and a browser `MutationObserver` collector.

> **Ethics & Privacy Notice:** Only first-party page-integrity signals (visibility changes, window blur/focus, fullscreen exits, and unexpected DOM elements inside the demo exam container) are collected. No keystrokes, clipboard data, screenshots, or other-tab data are ever collected. All flags are **advisory review cues**, never proof of misconduct.

## Running the Backend in springboot

Default profile is `dev` (in-memory H2 database, CORS enabled for `http://localhost:5173`, seeded demo users and one `DRAFT` demo exam):

```bash
./mvnw spring-boot:run
```

Run tests & package verification:

```bash
./mvnw -B verify
```

### Profiles

- `dev` (default): H2 in-memory DB (`/h2-console` enabled), CORS allowed for `http://localhost:5173`, `DevDataSeeder` seeds demo accounts and a demo exam.
- `pg`: PostgreSQL (`ddl-auto: validate`). Configure via `EXAMGUARD_DB_URL`, `EXAMGUARD_DB_USER`, `EXAMGUARD_DB_PASSWORD`:
  ```bash
  ./mvnw spring-boot:run -Dspring-boot.run.profiles=pg
  ```
- Role-specific YAML overrides (`application-admin.yml`, `application-candidate.yml`, `application-proctor.yml`) are imported optionally via `spring.config.import` in `src/main/resources/application.yml`.

## Seeded Dev Accounts

| Username | Password | Role |
|---|---|---|
| `admin` | `admin123` | `ADMIN` |
| `proctor1`, `proctor2` | `proctor123` | `PROCTOR` |
| `candidate1`..`candidate5` | `cand123` | `CANDIDATE` |

## API Docs & Endpoints

- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Health: `http://localhost:8080/actuator/health`
- WebSocket / STOMP: `/ws` (native) and `/ws-sockjs` (SockJS)

## Frontend Integration

- During development, the frontend runs on `http://localhost:5173` with Vite proxying `/api` and `/ws` to `http://localhost:8080` (dev CORS allows credentials from `http://localhost:5173`).
- For single-JAR serving, run `npm run build:spring` in `frontend/` to copy `frontend/dist/` into `src/main/resources/static/` (git-ignored). Spring Boot serves `classpath:/static/` automatically.

## Security Note

- Session-cookie authentication (`JSESSIONID`, `HttpOnly`, `SameSite=Lax`) via `POST /api/auth/login`, `POST /api/auth/logout`, and `GET /api/auth/me`.
- CSRF protection is disabled for `/api/**`, `/ws/**`, and `/ws-sockjs/**` to simplify the demo and load-test clients (see `SecurityConfig`). Enable `CookieCsrfTokenRepository` before any production deployment.

## Specs & Coordination

- Binding API & domain contract: [docs/CONTRACT.md](docs/CONTRACT.md)
- Architecture & plug points: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- Team rules: [AGENTS.md](AGENTS.md)
- Role specs: [docs/roles/ADMIN.md](docs/roles/ADMIN.md), [docs/roles/CANDIDATE.md](docs/roles/CANDIDATE.md), [docs/roles/PROCTOR.md](docs/roles/PROCTOR.md), [docs/roles/FRONTEND.md](docs/roles/FRONTEND.md)

# team members:
1. Samriddhi Bansal
2. Kajal Saraswat
3. Aakarsh Kashyap
4. Kushagra kansal
