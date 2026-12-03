# Directive for kajal — 2026-12-03T23:42:00+05:30 (monitor cycle 6)
PRIORITY: Fix the failing async overlay scoring pipeline check before integration.
READ: `src/test/java/com/examguard/candidate/AsyncScoringPipelineTest.java:203`; failure reproduces in the integrated trial.
DO:
1. Ensure the synthetic overlay creates a HIGH flag and publishes `FlagRaisedEvent` after async scoring.
2. Make the test await the pipeline deterministically if the behavior is correct but asynchronous.
3. Run `./mvnw -B verify` and update `coord/STATUS/kajal.md` with the result.
EXPECT: Test passes on repeated runs and full verification is green.
CONTRACT: v1.1; no changes.
