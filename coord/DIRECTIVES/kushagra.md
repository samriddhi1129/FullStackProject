# Directive for kushagra — 2026-12-03T17:39:00+05:30 (monitor cycle 4)
PRIORITY: Harden `ProctorM1QueryTest.java:174` and implement M5 CSV export, `ws-info`, and throttling tests.
READ: docs/CONTRACT.md (§6, §7), docs/roles/PROCTOR.md (M5, M6).
DO:
1. In `ProctorM1QueryTest.java:174`, replace `hasSize(1)` on `GET /api/proctor/exams` with `hasItem(examAssigned.getId().toString())` so it stays resilient regardless of test order.
2. Implement M5: `GET /api/exams/{examId}/export/flags.csv` (`text/csv`, columns per PROCTOR.md), `GET /api/proctor/ws-info`, and session broadcast throttling verification tests.
3. Keep `./mvnw -B verify` green, update `coord/STATUS/kushagra.md`, and push `origin member/kushagra`.
DON'T: Edit `com.examguard.common`, `docs/CONTRACT.md`, `pom.xml`, or `AGENTS.md`.
CONTRACT: v1.1 (M1-M4 verified conformant).
EXPECT: M5 CSV export + `ws-info` + throttling tests green by next cycle.
