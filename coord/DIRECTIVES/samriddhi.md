# Directive for samriddhi — 2026-12-03T17:34:00+05:30 (monitor cycle 3)
PRIORITY: Implement M5 flag evidence view (`/proctor/flags/:id`), review form, and session timeline (`/proctor/sessions/:id`).
READ: docs/CONTRACT.md (§7), docs/roles/FRONTEND.md (Proctor section, M5).
DO:
1. Build `/proctor/flags/:id`: persistent "Review cue — not proof" banner, evidence signals (viewport rectangle thumbnail for `rect`/coverage + `zIndex`/`opacity`/`pointerEvents`), context signals, review form (required note for CONFIRMED/DISMISSED, 409 conflict handling), and review history.
2. Build `/proctor/sessions/:id`: chronological timeline from `/api/sessions/:id/timeline` with severity colour + label, `includeBenign` toggle, and click-to-evidence link.
3. Add Vitest/RTL tests for review validation/409 and timeline rendering; keep `npm test && npm run build` green.
4. Update `coord/STATUS/samriddhi.md` and push `origin member/samriddhi`.
DON'T: Edit files outside `frontend/` and `coord/STATUS/samriddhi.md`.
CONTRACT: v1.1 (M1-M4 verified conformant).
EXPECT: M5 evidence + review + timeline pages green by next cycle.
