# Directive for aakarsh — 2026-12-03T17:44:00+05:30 (monitor cycle 5)
PRIORITY: Fix `LoadTestSeedAndCleanupTest:182` on `integration` and implement M7 hardening (login limiter, security headers, security notes).
READ: docs/roles/ADMIN.md (M7), origin/main:coord/reports/LATEST.md.
DO:
1. In `LoadTestSeedAndCleanupTest.java`: delete any pre-existing `"Synthetic Load Test Exam"` (from `SecurityRulesTest` `POST /api/admin/loadtest/seed` `{}`) in `@BeforeEach`, or assert `findByUsernameStartingWith("load_c")` contains only `baselineUserIds`.
2. Request `aakarsh-pg-indexes.md`: Add those extra `CREATE INDEX IF NOT EXISTS` directly in `loadtest/postgres/init.sql` now (`ddl-auto=validate` allows extra Postgres indexes); `common` Java `@Index` changes escalated to `NEEDS-HUMAN`.
3. Implement M7: login brute-force rate limiter, security headers, and README security notes; keep `./mvnw -B verify` green.
4. Update `coord/STATUS/aakarsh.md` and push `origin member/aakarsh`.
DON'T: Edit `SecurityRulesTest`, `com.examguard.common`, `docs/CONTRACT.md`, or `AGENTS.md`.
CONTRACT: v1.1 (M1-M6 verified conformant).
EXPECT: `LoadTestSeedAndCleanupTest` integration-safe + M7 hardening green by next cycle.
