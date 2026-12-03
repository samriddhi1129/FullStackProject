# Directive for kajal — 2026-12-03T17:44:00+05:30 (monitor cycle 5)
PRIORITY: Implement M2 batched signal ingest (`POST /api/sessions/{id}/signals`) and M3 scoring rules R1-R6.
READ: docs/CONTRACT.md (§4, §5, §8), docs/roles/CANDIDATE.md (M2, M3, M4).
DO:
1. Implement `POST /api/sessions/{id}/signals`: validate `SignalType`, clamp/flag `_skew=true` (>10 min), enforce `413` (>100 signals or >64KB, <=4KB/signal), striped-lock batch idempotency (`existsBySessionIdAndBatchId`) -> `202 {accepted, duplicate, nextExpectedSeq}`, 10/10s token-bucket `429 RATE_LIMITED` (`Retry-After`), bulk `saveAll`, publish `SignalsPersistedEvent`.
2. Implement `com.examguard.candidate.scoring`: rules R1-R6 (`@ConfigurationProperties("examguard.scoring")`), server-side `attrs["data-exam-ui"]` allowlist re-check, observational flag summaries, and table-driven unit tests.
3. Keep `./mvnw -B verify` green (clean up test data in `@AfterEach`), update `coord/STATUS/kajal.md`, and push `origin member/kajal`.
DON'T: Edit `com.examguard.common`, `docs/CONTRACT.md`, `pom.xml`, or `AGENTS.md`.
CONTRACT: v1.1 (M1 verified conformant).
EXPECT: M2 signal ingest + M3 scoring rules green and pushed by next cycle.
