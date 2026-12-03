# Directive for kushagra — 2026-12-03T18:03:00+05:30 (monitor cycle 6)
PRIORITY: Finish Proctor milestones M6 and M7.
READ: `coord/STATUS/kushagra.md`; Proctor verification passed 88/88.
DO:
1. Polish `ProctorTestFixtures` event helpers and test both created/updated flag broadcasts.
2. Verify 500-session broadcast behavior, throttle-map cleanup, and query indexes/EXPLAIN; record limits honestly.
3. Run `./mvnw -B verify` and update `coord/STATUS/kushagra.md`.
4. For future commits, set `git config user.name "kushagra" && git config user.email "kansalpkush2014@gmail.com"` (past commits are preserved).
EXPECT: M6/M7 evidence and green full verification in STATUS.
CONTRACT: v1.1; no changes.
