# STATUS kajal — 2026-12-03T17:48:10+05:30
Role: CANDIDATE   Branch: member/kajal   HEAD: 9c59a0b
Build: green   Tests: 108 passing / 0 failing

## Done since last update
- [x] M1: `POST /api/exams/{examId}/sessions`, `POST /api/sessions/{id}/ack-notice`, `GET /api/sessions/{id}/paper` with assignment, exam-active, ownership, notice-version, and notice-acked guards (`CandidateSessionControllerTest`).
- [x] M2: `POST /api/sessions/{id}/signals` with 64 KB body size filter, 100 signals/batch & 4 KB/signal limits, privacy key stripping, +/- 10 min `_skew` clamping, striped-lock batch idempotency (`existsBySessionIdAndBatchId`), token-bucket rate limit (`429 RATE_LIMITED` + `Retry-After`), and `SignalsPersistedEvent` (`SignalIngestControllerTest`).
- [x] M3: Scoring rules R1–R6 (`R1OverlayRule`, `R1bTransparentRule`, `R2IframeRule`, `R3TamperRule`, `R4VisibilityLongRule`, `R4bVisibilityRepeatRule`, `R5BlurLongRule`, `R6FullscreenRule`), server-side `attrs["data-exam-ui"]` allowlist check, `@ConfigurationProperties("examguard.scoring")`, and 23 table-driven unit tests (`ScoringRulesUnitTest`).
- [x] M4: `AsyncScoringListener` on `scoringExecutor` -> evaluates signals, creates/dedupes flags per `(session, ruleId, selector-or-null)` within 30s, updates session aggregates (`riskScore`, `signalCount`, `flagCount`, `lastSignalAt`), and publishes `FlagRaisedEvent` + `SessionChangedEvent` (`AsyncScoringPipelineTest`).
- [x] M5: `POST /api/sessions/{id}/end` (idempotent 200), `GET /api/sessions/{id}` (score/flag/severity redaction + ownership guard), and scheduled `SessionAbandonJob` (`CandidateLifecycleAndEdgeCasesTest`).
- [x] M6: Added `src/main/resources/application-candidate.yml` (`hibernate.jdbc.batch_size=50`, `order_inserts=true`, `order_updates=true`) and skipped redundant `Signal`/`Flag` updates for all-benign batches; reviewed `origin/member/aakarsh:loadtest/results/20261203-115941.md` (earlier run failed on `startSession:501` prior to candidate implementation).
- [x] M7: Out-of-order `seq` (`_outOfOrder`), sequence gaps (`_seqGap`), 100-signal boundary, and malformed JSON (`400 VALIDATION_FAILED`) tests (`CandidateLifecycleAndEdgeCasesTest`).

## In progress
- None (milestones M1–M7 complete).

## Next
- Ready for integration merge and re-running ADMIN's 500-session load test (`loadtest/`).

## Blocked / questions (name the member)
- None.

## Contract notes (anything ambiguous you assumed)
- `GET /api/sessions/{id}/paper` falls back to `session.startedAt + durationMinutes` when `Exam.endsAt` is null.
- `SessionAbandonJob` relies on `ExamSessionRepository.findByStatusAndLastSignalAtBefore` (so ACTIVE sessions with at least one signal and 5 min of inactivity are marked `ABANDONED`).
- Per-signal payload > 4 KB returns `400 VALIDATION_FAILED`, while batch > 100 signals or body > 64 KB returns `413 PAYLOAD_TOO_LARGE`.
