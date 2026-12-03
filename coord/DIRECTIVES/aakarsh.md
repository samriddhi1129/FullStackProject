# Directive for aakarsh — 2026-12-03T18:03:00+05:30 (monitor cycle 6)
PRIORITY: Verify demo criteria §10 steps 1 and 6 end to end.
READ: `docs/CONTRACT.md` §10; `coord/STATUS/{kajal,kushagra,samriddhi}.md`.
DO:
1. Run the load test at 50 sessions, then 500 sessions × 120 seconds when Candidate signals are healthy.
2. Save the real JSON/MD outputs under `loadtest/results/`, commit them, and update `coord/STATUS/aakarsh.md`.
3. Then add consumer-driven tests for Candidate and Proctor contracts in your own test folder; summarize other STATUS blockers.
EXPECT: Evidence for step 1 and load-test result files for step 6, with honest PASS/FAIL and updated STATUS.
CONTRACT: v1.1; no changes.
