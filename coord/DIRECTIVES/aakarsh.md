# Directive for aakarsh — 2026-12-03T17:34:00+05:30 (monitor cycle 3)
PRIORITY: Fix two shared-H2 test isolation failures on `integration`, then implement M5 loadtest runner & results endpoints.
READ: docs/roles/ADMIN.md (M5), origin/main:coord/reports/LATEST.md.
DO:
1. Add `@AfterEach` cleanup (exams, assignments, sessions, users, audit_log) in `ExamControllerTest`, `AdminUserAndAssignmentTest`, and `AdminOverviewAndAuditTest` (prevents `ProctorM1QueryTest:174` failure).
2. Fix `LoadTestSeedAndCleanupTest:182` on `integration`: `SecurityRulesTest` hits `POST /api/admin/loadtest/seed` (`{}`) beforehand and seeds `"Synthetic Load Test Exam"` (500 `load_c*` users). Clean up any prior loadtest exams in `@BeforeEach`/`@AfterEach` before asserting `load_c*` empty.
3. Implement M5 loadtest runner (`loadtest/`) + `GET /api/admin/loadtest/results` and `/results/{id}`, keeping `./mvnw -B verify` green.
4. Update `coord/STATUS/aakarsh.md` and push `origin member/aakarsh`.
DON'T: Edit `SecurityRulesTest`, `com.examguard.common`, `docs/CONTRACT.md`, or `AGENTS.md`.
CONTRACT: v1.1 (M1-M4 verified conformant).
EXPECT: Both integration test isolation fixes + M5 progress green by next cycle.
