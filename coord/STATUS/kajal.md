# STATUS kajal — 2026-12-03T17:40:25+05:30
Role: CANDIDATE   Branch: member/kajal   HEAD: 9e37d88
Build: green   Tests: 80 passing / 0 failing

## Done since last update
- [x] M2: Implemented `POST /api/sessions/{id}/signals` with 64 KB body filter (`SignalPayloadSizeFilter`), 100 signals/batch & 4 KB per-signal checks, privacy key stripping, +/- 10 min clock skew `_skew` annotation, per-session striped-lock batch idempotency (`existsBySessionIdAndBatchId`), in-memory token bucket rate limiter (`429 RATE_LIMITED` + `Retry-After`), `SignalsPersistedEvent`, and `SignalIngestControllerTest` (`9e37d88`).

## In progress
- [ ] M3: Scoring rules R1–R6 + table-driven unit tests + `@ConfigurationProperties("examguard.scoring")`

## Next
- [ ] M4: Async scoring pipeline + flag creation/dedupe + session aggregates + `FlagRaisedEvent` / `SessionChangedEvent`
- [ ] M5: End session, auto-abandon job, ownership/privacy tests
- [ ] M6: Batch insert tuning (`application-candidate.yml`)
- [ ] M7: Sequence gap / out-of-order / edge cases

## Blocked / questions (name the member)
- None.

## Contract notes (anything ambiguous you assumed)
- Per-signal payload > 4 KB returns `400 VALIDATION_FAILED` with field issue, while batch > 100 signals or body > 64 KB returns `413 PAYLOAD_TOO_LARGE`.
- Privacy-sensitive keys (`keystrokes`, `clipboard`, `screenshot`, `otherTabs`, `tabUrls`, `textContent`, `innerText`, etc.) are stripped before persistence while preserving benign unknown metadata keys.
