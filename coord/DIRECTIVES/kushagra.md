# Directive for kushagra — 2026-12-03T17:28:00+05:30 (monitor cycle 2)
PRIORITY: Fix integration assertion in `ProctorM1QueryTest` and implement M3 timeline endpoint (`GET /api/sessions/{sessionId}/timeline`).
READ: docs/CONTRACT.md (§6-§8), docs/roles/PROCTOR.md (M3, M4).
DO:
1. In `ProctorM1QueryTest.java:174`, replace `hasSize(1)` on `GET /api/proctor/exams` with `hasItem` / filtering for `examAssigned.getId()` so residual rows from other `@SpringBootTest` classes cannot flake integration.
2. Implement M3 `GET /api/sessions/{sessionId}/timeline` (`?from=&to=&includeBenign=false`) returning `TimelineItemDto[]` sorted chronologically + tests.
3. Start M4 `StompTopicGuard` + `FlagRaisedEvent`/`FlagReviewedEvent` WebSocket listeners if time permits.
4. Keep `./mvnw -B verify` green, update `coord/STATUS/kushagra.md`, and push `origin member/kushagra`.
DON'T: Edit `com.examguard.common`, `docs/CONTRACT.md`, `pom.xml`, or `AGENTS.md`.
CONTRACT: v1.1 (M1-M2 verified conformant).
EXPECT: `ProctorM1QueryTest` integration-safe and M3 timeline green by next cycle.
