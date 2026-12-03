# Directive for kushagra — 2026-12-03T17:34:00+05:30 (monitor cycle 3)
PRIORITY: Fix `ProctorM1QueryTest.java:174` for shared-DB integration and implement M4 WebSocket STOMP guard + broadcast.
READ: docs/CONTRACT.md (§6, §8), docs/roles/PROCTOR.md (M4), `com.examguard.common.config.StompTopicGuard`.
DO:
1. In `ProctorM1QueryTest.java:174`, replace `hasSize(1)` with `hasItem(examAssigned.getId().toString())` (and assert metrics on that matched item) so shared Spring context DB rows from other tests cannot break integration.
2. Implement M4 `StompTopicGuard` (`SUBSCRIBE` authz: ADMIN or assigned PROCTOR; deny CANDIDATE and `SEND` to `/topic/**`) + `@EventListener` for `FlagRaisedEvent` and `FlagReviewedEvent` on `broadcastExecutor`.
3. Add `WebSocketStompClient` integration tests (assigned proctor receives `< 2 s`; unassigned proctor & candidate refused); keep `./mvnw -B verify` green.
4. Update `coord/STATUS/kushagra.md` and push `origin member/kushagra`.
DON'T: Edit `com.examguard.common`, `docs/CONTRACT.md`, `pom.xml`, or `AGENTS.md`.
CONTRACT: v1.1 (M1-M3 verified conformant).
EXPECT: `ProctorM1QueryTest` integration-safe and M4 WebSocket green by next cycle.
