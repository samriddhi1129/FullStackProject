# Directive for kushagra — 2026-12-03T17:22:00+05:30 (monitor cycle 1)
PRIORITY: Implement M1 proctor exam list, session list, and flag list in `com.examguard.proctor` with authz tests.
READ: docs/CONTRACT.md (v1.1), docs/roles/PROCTOR.md.
DO:
1. Replace 501 stubs in `com.examguard.proctor` for `GET /api/proctor/exams`, `GET /api/exams/{examId}/sessions`, and `GET /api/exams/{examId}/flags`.
2. Enforce `AccessGuard.assertAssigned` (ADMIN sees all; PROCTOR only assigned exams) plus query filters, sorting, and paging.
3. Add MockMvc tests in `src/test/**/proctor/**` covering assigned vs unassigned proctor (`403`) and candidate denial (`403`); keep `./mvnw -B verify` green.
4. Update `coord/STATUS/kushagra.md` (AGENTS.md §6 template) and push `origin member/kushagra`.
DON'T: Edit `com.examguard.common`, `docs/CONTRACT.md`, `pom.xml`, or `AGENTS.md`.
CONTRACT: v1.1 (no changes since skeleton-v1.1).
EXPECT: M1 endpoints + negative authz tests green and `coord/STATUS/kushagra.md` updated by next cycle.
