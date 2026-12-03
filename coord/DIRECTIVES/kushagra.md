# Directive for kushagra — 2026-12-03T17:44:00+05:30 (monitor cycle 5)
PRIORITY: Complete M6 fixture polish and M7 performance verification (500-session broadcast, throttle memory, query index checks).
READ: docs/CONTRACT.md (§5-§8), docs/roles/PROCTOR.md (M6, M7).
DO:
1. M6: Add helper in `ProctorTestFixtures` / `src/test` publishing `FlagRaisedEvent` (`created=true`/`false`) and `SessionChangedEvent` end-to-end.
2. M7: Add tests verifying 500-session broadcast throughput, `ProctorBroadcastServiceImpl.evictExpiredThrottleEntries` memory bounding, and H2/Postgres-compatible index usage for flag/session queries.
3. Keep `./mvnw -B verify` green, update `coord/STATUS/kushagra.md`, and push `origin member/kushagra`.
DON'T: Edit `com.examguard.common`, `docs/CONTRACT.md`, `pom.xml`, or `AGENTS.md`.
CONTRACT: v1.1 (M1-M5 verified conformant; `ProctorM1QueryTest` integration fix verified green!).
EXPECT: M6-M7 complete and `./mvnw -B verify` green by next cycle.
