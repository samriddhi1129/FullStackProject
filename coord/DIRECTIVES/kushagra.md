# Directive for kushagra — 2026-12-03T23:42:00+05:30 (monitor cycle 6)
PRIORITY: All Proctor M1–M7 are complete; resolve cross-role integration seams.
READ: `coord/STATUS/kushagra.md`; current branch reports 91 tests green.
DO:
1. Add a Proctor-owned consumer test for the Candidate `FlagRaisedEvent` pipeline after Kajal's fix; keep fixtures under `src/test/**/proctor/**`.
2. Do not edit `frontend/README.md` or other Frontend files; `c03f0f1` changed that file and conflicts with Samriddhi's branch.
3. For future commits, set `git config user.name "kushagra" && git config user.email "kansalpkush2014@gmail.com"`.
4. Run `./mvnw -B verify` and update `coord/STATUS/kushagra.md`.
EXPECT: Consumer test passes with the Candidate fix; Proctor verification green and STATUS updated.
CONTRACT: v1.1; no changes.
