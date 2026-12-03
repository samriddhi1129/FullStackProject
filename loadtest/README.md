# Load Test (`loadtest/`)

Owned by the ADMIN role (`member/aakarsh`). See [docs/roles/ADMIN.md](../docs/roles/ADMIN.md) for the load-test specification.

## Quick Start (H2 / Dev Profile)

1. Start the ExamGuard server (`dev` profile, H2):
   ```bash
   ./mvnw spring-boot:run
   ```
2. Run a 50-session smoke test (15 s):
   ```bash
   ./loadtest/run.sh --sessions=50 --proctors=2 --duration-sec=15
   ```
3. Run the full 500-session / 120 s load test:
   ```bash
   ./loadtest/run.sh --sessions=500 --proctors=3 --duration-sec=120 --batch-interval-ms=2000 --db=h2
   ```

## Running with PostgreSQL (`pg` Profile)

1. Start PostgreSQL with schema initialization (`loadtest/postgres/init.sql`):
   ```bash
   docker compose -f loadtest/docker-compose.yml up -d
   ```
2. Start the ExamGuard server with the `pg` profile (uses Hikari pool tuning from `application-admin.yml` and seeds the initial `admin` user via `PostgresAdminSeedRunner`):
   ```bash
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=pg
   ```
3. Run the load test targeting Postgres:
   ```bash
   ./loadtest/run.sh --sessions=500 --proctors=3 --duration-sec=120 --batch-interval-ms=2000 --db=postgres
   ```
4. Tear down Postgres when finished:
   ```bash
   docker compose -f loadtest/docker-compose.yml down -v
   ```

## Options

- `--base-url=http://localhost:8080`
- `--admin-user=admin`
- `--admin-pass=admin123`
- `--sessions=500`
- `--proctors=3`
- `--duration-sec=120`
- `--batch-interval-ms=2000`
- `--signals-per-batch=8`
- `--db=h2|postgres`
- `--results-dir=loadtest/results`
- `--cleanup=true|false`

Reports are written to `loadtest/results/<yyyyMMdd-HHmmss>.json` and `<id>.md` and served via `GET /api/admin/loadtest/results`.

## Security & Hardening Notes (ADMIN Role)

- **Login Brute-Force Limiter (`LoginRateLimitFilter`):** Limits repeated `401` failures on `POST /api/auth/login` (`5` failures / `60s` per `(IP, username)` and `30` failures / `60s` per `IP`), returning `429 RATE_LIMITED` with `Retry-After`. Successful logins are never throttled and clear the per-user failure counter, so concurrent load-test logins proceed unhindered. Tunable via `examguard.security.login-limiter.*` in `application-admin.yml`.
- **Security Headers (`SecurityHeadersFilter`):** Adds `Content-Security-Policy`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy: camera=(), microphone=(), geolocation=(), clipboard-read=(), clipboard-write=()`, and `X-Content-Type-Options: nosniff` (skipping strict CSP on `/h2-console` and `/swagger-ui` in dev).
- **CSRF Trade-off (Demo vs. Production):** In `common.security.SecurityConfig`, CSRF is disabled for `/api/**`, `/ws/**`, and `/ws-sockjs/**` to simplify demo SPA and standalone load-test clients (`JSESSIONID` uses `SameSite=Lax`, `HttpOnly`). Before production deployment, enable `CookieCsrfTokenRepository.withHttpOnlyFalse()` in `SecurityConfig` and have clients forward the `X-XSRF-TOKEN` header on state-changing requests.

