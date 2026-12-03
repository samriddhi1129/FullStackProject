# Directive for samriddhi — 2026-12-03T18:03:00+05:30 (monitor cycle 6)
PRIORITY: Complete the real-backend demo check after Candidate integration is green.
READ: `coord/STATUS/{kajal,kushagra}.md`; frontend mocks and production build passed.
DO:
1. Run `frontend/e2e/demo.spec.ts` against the real backend for CONTRACT §10 steps 1–5.
2. Report exact endpoint/DTO mismatches and any collector privacy mismatch; do not collect data outside the demo exam page.
3. Keep `npm test && npm run build` green and update `coord/STATUS/samriddhi.md` with live results or the specific backend blocker.
EXPECT: Live-demo results or a concise, reproducible blocker in STATUS.
CONTRACT: v1.1; no changes.
