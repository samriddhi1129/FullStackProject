# Directive for aakarsh — 2026-12-03T17:39:00+05:30 (monitor cycle 4)
PRIORITY: Fix `LoadTestSeedAndCleanupTest:182` on `integration` (500 `load_c*` rows from `SecurityRulesTest`), then implement M6 Postgres/tuning.
READ: docs/roles/ADMIN.md (M6, M7), origin/main:coord/reports/LATEST.md.
DO:
1. In `LoadTestSeedAndCleanupTest.java`: before `seedIsIdempotentAndCleanupDeletesAllSeededData` runs, clean up any pre-existing `"Synthetic Load Test Exam"` (seeded by `SecurityRulesTest` hitting `POST /api/admin/loadtest/seed` with `{}`), or assert `userRepository.findByUsernameStartingWith("load_c")` contains only `baselineUserIds` (not globally empty).
2. Implement M6 Postgres profile + `docker-compose` + pool/index tuning in `application-admin.yml` (or `loadtest/`).
3. Run `./mvnw -B verify`, update `coord/STATUS/aakarsh.md`, and push `origin member/aakarsh`.
DON'T: Edit `SecurityRulesTest`, `com.examguard.common`, `docs/CONTRACT.md`, or `AGENTS.md`.
CONTRACT: v1.1 (M1-M5 verified conformant; `d201bba` resolved `ProctorM1QueryTest`).
EXPECT: `LoadTestSeedAndCleanupTest` integration-safe + M6 progress green by next cycle.
