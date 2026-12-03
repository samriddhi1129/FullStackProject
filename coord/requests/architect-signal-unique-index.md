# Contract Change Request — `signal(batch_id, session_id)` unique index

- **From:** architect
- **What:** `docs/CONTRACT.md` §3 line 54 specifies `signal(batch_id, session_id) unique`.
- **Why:** In `docs/roles/CANDIDATE.md`, `POST /api/sessions/{id}/signals` receives a batch of up to 100 signals sharing one `batchId` for a `sessionId` and persists them via `saveAll`. A unique constraint on `signal(batch_id, session_id)` prevents storing more than 1 signal per batch.
- **Proposed exact change:**
  1. Change `signal(batch_id, session_id) unique` in `docs/CONTRACT.md` §3 to a non-unique index `signal(batch_id, session_id)` (currently implemented as non-unique `idx_signal_batch_session` in `Signal.java`).
  2. Optionally add a `signal_batch` table (or `seq` column on `signal` with unique `(batch_id, session_id, seq)`) if database-level enforcement against concurrent duplicate batch submissions is desired.
- **Who is affected:** `common.domain.Signal`, CANDIDATE (`member/kajal`).
