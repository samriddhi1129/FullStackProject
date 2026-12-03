# Directive for aakarsh — 2026-12-03T17:28:00+05:30 (monitor cycle 2)
PRIORITY: Clean up test data in admin tests (integration fix) and implement M4 loadtest seed/cleanup endpoints.
READ: docs/roles/ADMIN.md (M4 Load test), origin/member/kushagra:src/test/java/com/examguard/proctor/ProctorM1QueryTest.java (line 174).
DO:
1. Add `@AfterEach` cleanup (delete created exams, assignments, sessions, users, audit_log rows) in `ExamControllerTest`, `AdminUserAndAssignmentTest`, and `AdminOverviewAndAuditTest` so shared H2 DB is clean for other modules on `integration`.
2. Implement M4 `POST /api/admin/loadtest/seed` and `DELETE /api/admin/loadtest/{examId}` with MockMvc tests.
3. Run `./mvnw -B verify`, update `coord/STATUS/aakarsh.md`, and push `origin member/aakarsh`.
DON'T: Edit `com.examguard.common`, `docs/CONTRACT.md`, `pom.xml`, or `AGENTS.md`.
CONTRACT: v1.1 (M1-M3 verified conformant).
EXPECT: Clean test teardown + M4 seed/cleanup endpoints green by next cycle.
