# Directive for aakarsh — 2026-12-03T17:22:00+05:30 (monitor cycle 1)
PRIORITY: Implement M1 Exam CRUD and status transitions in `com.examguard.admin` with MockMvc tests.
READ: docs/CONTRACT.md (v1.1), docs/roles/ADMIN.md.
DO:
1. Replace 501 stubs in `com.examguard.admin` for `POST/GET/PUT/DELETE /api/exams` and `PUT /api/exams/{id}/status`.
2. Enforce `DRAFT->ACTIVE` requires >=1 proctor and >=1 candidate (`409 CONFLICT`), and `ACTIVE->ENDED` closes open sessions and publishes `SessionChangedEvent`.
3. Add MockMvc validation and role-matrix tests in `src/test/**/admin/**`; run `./mvnw -B verify` until green.
4. Update `coord/STATUS/aakarsh.md` (AGENTS.md §6 template) and push `origin member/aakarsh`.
DON'T: Edit `com.examguard.common`, `docs/CONTRACT.md`, `pom.xml`, or `AGENTS.md`.
CONTRACT: v1.1 (no changes since skeleton-v1.1).
EXPECT: M1 endpoints + tests green and `coord/STATUS/aakarsh.md` updated by next cycle.
