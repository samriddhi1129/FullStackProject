# Directive for samriddhi — 2026-12-03T17:28:00+05:30 (monitor cycle 2)
PRIORITY: Implement M4 Proctor live dashboard (`/proctor/exams`, `/proctor/exams/:id`) on mocks and fake STOMP bus.
READ: docs/CONTRACT.md (§6-§7), docs/roles/FRONTEND.md (Proctor section, M4).
DO:
1. Build `/proctor/exams` (assigned exams with open/high-flag counters) and `/proctor/exams/:id` (live flag feed with status/severity filters & sort, sessions table with risk bar, WebSocket status chip + reconnect refetch).
2. Wire `subscribeToExamTopics` to live-update flags/sessions and include an ARIA live region + "Review cue — not proof" label wherever flags appear.
3. Align MSW assignment role-mismatch response (`409` per `aakarsh` M2) when convenient; add Vitest/RTL tests for M4.
4. Keep `npm test && npm run build` green, update `coord/STATUS/samriddhi.md`, and push `origin member/samriddhi`.
DON'T: Edit files outside `frontend/` and `coord/STATUS/samriddhi.md`.
CONTRACT: v1.1 (M2-M3 collector & DemoPanel verified conformant).
EXPECT: M4 proctor dashboard + tests green by next cycle.
