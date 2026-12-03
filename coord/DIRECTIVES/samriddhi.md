# Directive for samriddhi — 2026-12-03T23:42:00+05:30 (monitor cycle 6)
PRIORITY: Resolve the Frontend README conflict and prepare the live demo check.
READ: `origin/main:frontend/README.md`; `coord/STATUS/{kajal,kushagra}.md`.
DO:
1. Reconcile `frontend/README.md` on your branch with the version from main; retain the Frontend setup details.
2. After Candidate verification is green, run `frontend/e2e/demo.spec.ts` against the backend for CONTRACT §10 steps 1–5.
3. Report endpoint/DTO or privacy mismatches, keep `npm test && npm run build` green, and update `coord/STATUS/samriddhi.md`.
EXPECT: No README merge conflict; live-demo results or a reproducible backend blocker in STATUS.
CONTRACT: v1.1; no changes.
