# Monitor report 2026-12-03T18:03:00+05:30 — recovery + cycle 6

## Recovery state
- Previous report: cycle 5 at `e5b56df` / `coord/reports/LATEST.md` (2026-12-03 17:44 +05:30); no `coord/STOP` on `origin/main`.
- Old monitor artifacts: local `integration` at `6347eda`, old trial `tmp-integ-20261203-1746` at `35faa3d`; no `wip/*` branches. No stale `coord/MONITOR.lock` existed on `origin/main`. The abandoned local temp branch was left intact.
- `origin/main` is `c6080e1` (PR merge containing Candidate tip `7b01d2e`); it moved after cycle 5. Role heads: aakarsh `b435cae`, kajal `7b01d2e`, kushagra `cffe655`, samriddhi `205e8e0`.
- Initial ancestry check: aakarsh MISSING; kajal ok; kushagra MISSING; samriddhi MISSING. Candidate is already in main through the real PR merge. No branches were reset, deleted, or force-pushed.
- Current trial branch `tmp-integ-20261203-1800` was created from `origin/main`; no-ff merges were made in requested order. Kajal was already up to date; Kushagra, Aakarsh, and Samriddhi merged without conflicts. Trial HEAD: `cb781f7`.

## Branch table
| member | role | HEAD | last commit | build | tests | milestone progress | violations |
|---|---|---|---|---|---|---|---|
| aakarsh | ADMIN + loadtest | `b435cae` | 2026-12-03 17:41 +0530 | green | 93/93 | M1–M7 done | wrong author name variant only; canonical email |
| kajal | CANDIDATE + scoring | `7b01d2e` | 2026-12-03 17:48 +0530 | red | 107 passed / 1 failed | M1–M7 done | none |
| kushagra | PROCTOR + WebSocket | `cffe655` | 2026-12-03 17:40 +0530 | green | 88/88 | M1–M5 done; M6–M7 next | 10 commits used noncanonical email; see identities section |
| samriddhi | FRONTEND | `205e8e0` | 2026-12-03 17:41 +0530 | green | 22/22; build green | M1–M8 done | none |

## Integration
- Backend health: Admin `./mvnw -B -q verify` **green**; Candidate **red**, one failure; Proctor **green**. Initial sandbox attempts failed because Mockito/Byte Buddy self-attach was denied; elevated reruns provided the results above.
- Integration backend: **142 passed / 1 failed**. `com.examguard.candidate.AsyncScoringPipelineTest.syntheticOverlayAndBenignSignal_runAsyncPipeline_dedupeAndPublishEvents`, line 203, found no event matching the assertion. The same failure reproduces on Candidate branch and the merged trial.
- Frontend integration: `npm ci && npm test && npm run build` **green**, 22/22 tests and Vite build.
- `main` not updated with the role merges; no tag. No smoke run because backend verification is red. Steps 1 and 6 of CONTRACT §10 remain assigned to Aakarsh after the scoring pipeline is healthy.

## Contract conformance findings
- **HIGH:** Candidate async scoring integration test fails as above; blocks live overlay-to-Proctor smoke flow.
- **HIGH:** Ancestry still missing for Aakarsh, Kushagra, Samriddhi; merge tips only after the integrated build/smoke gate is green.
- **INFO:** Admin suite and Proctor endpoints/tests pass; Frontend mock suite and production build pass. No new privacy or contract ambiguity found in this pass.
- Existing `coord/requests/aakarsh-pg-indexes.md` remains a human decision about common JPA index annotations versus Postgres init SQL; no frozen common files were changed.

## Identity and history
- Canonical mappings are recorded in `.mailmap` and `coord/IDENTITIES.md`. `git log --all` showed these author variants: Aakarsh Kashyap (canonical email), Kajal (canonical email), Kushagra Kansal (`kansalkush2014@gmail.com`, wrong), Samriddhi Bansal (canonical email).
- Wrong-email commits by Kushagra: `f0a470b`, `5427d66`, `7dfb7e8`, `c7c238a`, `1a6b424`, `a51bbd9`, `1ae494c`, `2840020`, `a2a9147`, `cffe655` — all authored with `<kansalkush2014@gmail.com>`. Past commits are unchanged; his directive gives the canonical local config for future commits.
- Pre-report `git shortlog -sne --all` output (before mailmap file was committed): `46 Aakarsh Kashyap <souls.syntax@gmail.com>`; `18 Samriddhi Bansal <bansalsamriddhi335@gmail.com>`; `10 Kushagra Kansal <kansalkush2014@gmail.com>`; `7 Kajal <kajalsaraswat338@gmail.com>`; plus one each for lowercase Aakarsh, Kushagra (canonical email), and Samriddhi names. This proves no member had zero commits.

## Directives issued
- `aakarsh`: Verify §10 step 1 and step 6; run 50 then 500-session test, commit real results/update STATUS, then add Candidate/Proctor consumer tests and review blockers.
- `kajal`: Fix async overlay flag/event pipeline and deterministic test; full verify green and STATUS update.
- `kushagra`: Finish M6 fixtures and M7 broadcast/throttle/index checks; correct future commit email; full verify and STATUS update.
- `samriddhi`: Run real-backend §10 steps 1–5 after Candidate fix, report seams/privacy findings, keep frontend green and update STATUS.

## NEEDS-HUMAN items
- `NEEDS-HUMAN`: Decide whether to add the requested common JPA `@Index` annotations from `coord/requests/aakarsh-pg-indexes.md`; role ownership prevents the Monitor from editing common entities.
