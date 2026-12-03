# Load Test (`loadtest/`)

Owned by the ADMIN role (`member/aakarsh`). See [docs/roles/ADMIN.md](../docs/roles/ADMIN.md) for the load-test specification.

## Quick Start

1. Start the ExamGuard server (`dev` H2 or `pg` PostgreSQL profile):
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
