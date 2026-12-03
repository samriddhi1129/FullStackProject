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
