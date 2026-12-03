# Directive for samriddhi — 2026-12-03T17:39:00+05:30 (monitor cycle 4)
PRIORITY: Implement M7 Admin load-test page (`/admin/loadtest`) on mocks with results charts and `.md` viewer.
READ: docs/roles/ADMIN.md (Load test report JSON), docs/roles/FRONTEND.md (M7, M8).
DO:
1. Build `/admin/loadtest`: seed form (`POST /api/admin/loadtest/seed`) + cleanup (`DELETE /api/admin/loadtest/{examId}`), results list (`GET /api/admin/loadtest/results`), and result detail (`GET /api/admin/loadtest/results/{id}`) with latency percentiles table + bar chart, verdict badge (`PASS`/`FAIL`), thresholds, and `.md` summary link/preview.
2. Add Vitest/RTL tests for `/admin/loadtest` and keep `npm test && npm run build` green.
3. Update `coord/STATUS/samriddhi.md` and push `origin member/samriddhi`.
DON'T: Edit files outside `frontend/` and `coord/STATUS/samriddhi.md`.
CONTRACT: v1.1 (M1-M6 verified conformant).
EXPECT: M7 load-test UI + tests green by next cycle; ready for M8 real-backend integration.
