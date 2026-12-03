# Directive for samriddhi — 2026-12-03T17:44:00+05:30 (monitor cycle 5)
PRIORITY: Implement M8 Playwright demo script (CONTRACT §10 steps 1-5), a11y/responsive polish, and `frontend/README.md`.
READ: docs/CONTRACT.md (§10), docs/roles/FRONTEND.md (M8).
DO:
1. Add Playwright demo spec (`frontend/e2e/demo.spec.ts`) covering CONTRACT §10 steps 1-5 (admin exam create/activate/assign, candidate notice ack + demo exam, synthetic overlay -> HIGH flag, benign toast -> no flag, proctor review + timeline).
2. Add edge-case tests (`429 Retry-After`, `409` review conflict, keyboard/ARIA accessibility, 1024px/mobile layout) and document run/build/env instructions in `frontend/README.md`.
3. Keep `npm test && npm run build` green; verify `npm run build:spring` works locally without committing built assets.
4. Update `coord/STATUS/samriddhi.md` and push `origin member/samriddhi`.
DON'T: Edit files outside `frontend/` and `coord/STATUS/samriddhi.md`, or commit `frontend/dist` / `src/main/resources/static` built files.
CONTRACT: v1.1 (M1-M7 verified conformant).
EXPECT: M8 complete and ready for live backend verification once `main` integrates.
