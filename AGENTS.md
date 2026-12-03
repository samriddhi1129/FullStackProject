# AGENTS.md — Autonomous Development Rules

> This file is **owned by the Monitor agent** (and the human lead). Role agents must not edit it.
> Re-read it from `origin/main` at the start of every work cycle: `git fetch origin && git show origin/main:AGENTS.md`.

## 1. Mission
Build the **Browser Overlay Detection Dashboard** (Spring Boot + STOMP + JPA + a browser MutationObserver collector).
Spec: `docs/CONTRACT.md` (binding). Role specs: `docs/roles/*.md`. Demo checklist: CONTRACT §10.

## 2. Team and branches

| Member | Branch | Role | Owns |
|---|---|---|---|
| aakarsh | `member/aakarsh` | **ADMIN** + platform (load test, security hardening) | `com.examguard.admin`, `loadtest/` |
| kajal | `member/kajal` | **CANDIDATE** (sessions, signal ingest, scoring) | `com.examguard.candidate` |
| kushagra | `member/kushagra` | **PROCTOR** (flags, review, timeline, WebSocket) | `com.examguard.proctor` |
| samriddhi | `member/samriddhi` | **FRONTEND** (all UI + collector script) | `frontend/` |

(Mapping is a default; the human lead may change it. Update this table first if so.)

Monitor agent: works on branch `monitor` and pushes **only** to `main` under `coord/` and to `AGENTS.md`, plus integration merges (see `coord/MONITOR.md`).

## 3. Hard rules
1. Work **only on your own branch**, inside **your own package/folder**. Never edit another member's package.
2. `com.examguard.common`, `docs/CONTRACT.md`, `pom.xml` dependency set, and CI config are **frozen**. Need a change? Write `coord/requests/<member>-<topic>.md` (§7) and keep going with a workaround or mock.
3. Never force-push. Never rewrite pushed history. Never delete branches.
4. Never commit secrets, real personal data, or large binaries (>1 MB). Load-test result JSON is fine.
5. `./mvnw -B verify` (backend) / `npm test && npm run build` (frontend) must be **green before every push**. If red and you cannot fix in ~3 attempts, push to `wip/<member>/<topic>` instead and write it in your STATUS file.
6. Do not weaken or delete another person's tests. Skeleton tests (`ContextLoadsTest`, `SecurityRulesTest`, `ContractShapeTest`) are always-green.
7. Privacy and ethics: first-party demo page only. No keystrokes, clipboard, screenshots, other tabs, or off-page data. Flags are **advisory review cues** — wording must never claim cheating as fact.
8. Prefer small commits, conventional messages: `feat(candidate): ...`, `fix(proctor): ...`, `test(admin): ...`, `docs(frontend): ...`.

## 4. The work cycle (repeat until told to stop)
Every cycle (aim for 15–40 minutes of work):
1. `git fetch origin`. Read, in order:
   - `origin/main:AGENTS.md` (this file)
   - `origin/main:coord/DIRECTIVES/<your-member>.md` (your personal instructions from the Monitor — these **override** your own plans)
   - Any branch the directive tells you to read, e.g. `git show origin/member/kajal:docs/...` or `git diff origin/main...origin/member/kajal`.
2. Merge main into your branch only when the directive or CI says so: `git merge origin/main` (resolve in favor of main for frozen files).
3. Pick the next unchecked item in your role's **milestone list** (`docs/roles/<ROLE>.md`). Do it test-first where practical.
4. Run the build/tests. Fix. Commit. `git push origin member/<you>`.
5. Update `coord/STATUS/<member>.md` **on your branch** (template §6) and push.
6. Go to 1. If your milestone list is done: harden (edge cases, tests, docs, performance), then help by writing consumer-driven tests against *other* roles' contract (in your own test folder, without touching their code).

If you are blocked on another role: **do not wait**. Build against the contract using a fake/mocked collaborator, mark `BLOCKED-ON: <member>` in STATUS, move to the next item.

## 5. Integration protocol
- Roles talk through **contract-defined REST/WebSocket and the domain events in CONTRACT §8**, never by importing each other's classes.
- Repository access to shared entities is allowed (via `common.repo`). Writing to an entity another role owns is limited to the table in CONTRACT §8.
- Monitor runs integration on branch `integration` (octopus trial-merge of all four). If a conflict appears, the Monitor writes a directive naming who must adjust and how. Merge to `main` only happens via the Monitor when integration is green.

## 6. STATUS file template (`coord/STATUS/<member>.md`, on your branch)
```
# STATUS <member> — <ISO time>
Role: <ROLE>   Branch: member/<member>   HEAD: <short sha>
Build: green|red   Tests: <n passing / n failing>
## Done since last update
- ...
## In progress
- ...
## Next
- ...
## Blocked / questions (name the member)
- ...
## Contract notes (anything ambiguous you assumed)
- ...
```

## 7. Contract change requests
File `coord/requests/<member>-<topic>.md` on your branch with: *what*, *why*, *proposed exact change*, *who is affected*. The Monitor decides, edits `docs/CONTRACT.md` on `main`, and announces via directives. Until then, follow the current contract.

## 8. Stop conditions
Stop and write a final STATUS if: (a) the directive says `STOP`, (b) CONTRACT §10 is fully demonstrable and your milestone list is complete, or (c) you hit something that needs a human decision (security concern, ambiguity that blocks two roles). Write the question in STATUS under "Blocked / questions" with the tag `NEEDS-HUMAN`.

## 9. Current focus (Monitor edits this section)
- Phase 1: skeleton merged on all branches (`skeleton-v1`). Everyone implements milestone M1 of their role.
- (none yet)
