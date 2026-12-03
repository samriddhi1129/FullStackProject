# ROLE SPEC — FRONTEND (member: samriddhi, branch `member/samriddhi`)

Owns: `frontend/` only. Read `AGENTS.md` and `docs/CONTRACT.md` first. The backend roles' endpoints are in `docs/roles/ADMIN.md`, `CANDIDATE.md`, `PROCTOR.md` — **those are your API reference**; all JSON shapes are in CONTRACT §4, §6, §7.

## Stack (recommended, change only if you document why)
- Vite + TypeScript + React 18 (or Vue 3 if you prefer; pick one), React Router, TanStack Query, `@stomp/stompjs`, Zod for response validation, Vitest + Testing Library, Playwright for the demo flow (optional).
- Dev server `http://localhost:5173` proxies `/api` and `/ws` to `http://localhost:8080` (cookies with `credentials: "include"`).
- Build output `frontend/dist`; a script `npm run build:spring` copies it to `src/main/resources/static` **via a script in `frontend/scripts/`** (do not commit built files).
- Generate API types from `http://localhost:8080/v3/api-docs` when available (`npm run gen:api`); until then hand-write types from CONTRACT §7 in `frontend/src/api/types.ts`.

## Work without waiting for the backend
Build a **mock server** first (MSW) in `frontend/src/mocks/` implementing every endpoint in the role docs with realistic data, plus a fake STOMP feed that pushes flag events every few seconds. Toggle with `VITE_USE_MOCKS=true`. Switch to the real backend once the roles land (`git fetch`, read directives; backend ships on `main` via the Monitor).

## Screens (routes)

### Shared
- `/login` — username/password -> `POST /api/auth/login`; redirect by role. Show demo credentials from CONTRACT §1 in dev only.
- App shell with role-based nav, current user, logout, connection badge (REST health + WS status).

### Admin (`/admin/*`)
- `/admin/exams` — table (title, status, window, counts), "New exam" dialog (title, description, duration, window, notice text with live preview).
- `/admin/exams/:id` — tabs: **Details** (edit, status buttons with confirm dialogs and 409 messages), **Assignments** (user picker for proctors and candidates, bulk add, remove), **Overview** (counts + severity/status charts), **Audit**.
- `/admin/users` — list + create.
- `/admin/loadtest` — seed form (sessions, proctors), results list, result detail (latency percentiles table + bar chart, verdict badge PASS/FAIL, thresholds). Link out to the `.md` summary.

### Candidate (`/candidate/*`)
- `/candidate/exams` — assigned ACTIVE exams, "Start" button -> `POST /api/exams/{id}/sessions`.
- `/candidate/session/:id/notice` — **monitoring notice** (noticeText verbatim), a plain-language list of exactly what is collected ("visibility changes, unexpected elements in this exam page") and what is not (keystrokes, clipboard, screenshots, other tabs, anything outside this page), checkbox + "I understand, start" -> `ack-notice`. Cannot proceed without ack.
- `/candidate/session/:id/exam` — the demo exam: 5 questions from `/paper`, timer, submit/end (`POST .../end`). A small persistent banner: "Page integrity monitoring is on (see notice)". **Collector runs here only.**
- **Demo panel** (visible when `?demo=1` or `VITE_DEMO=true`): buttons that exercise the detector deterministically:
  1. "Inject synthetic overlay" — appends a full-viewport `position:fixed; z-index:2147483647; opacity:0.01; pointer-events:none` div (no `data-exam-ui`). Expected: HIGH flag.
  2. "Benign DOM change" — shows a toast/tooltip with `data-exam-ui="toast"`. Expected: signal stored, score 0, no flag.
  3. "Inject iframe overlay" — about:blank iframe covering 90%. Expected: HIGH/MEDIUM flag (R2).
  4. "Tamper protected element" — set `style.display="none"` on the question container marked `data-exam-protected`. Expected: R3.
  5. "Simulate tab hidden 8s" — the Page Visibility API cannot be triggered by script, so call the collector's internal `emit()` with a `VISIBILITY_HIDDEN` then a `VISIBILITY_VISIBLE {hiddenForMs: 8000}`. Expected: R4.
  Demo-panel elements themselves carry `data-exam-ui="demo-panel"` so they never flag.

### Proctor (`/proctor/*`)
- `/proctor/exams` — assigned exams with open/high-flag counters.
- `/proctor/exams/:id` — **live dashboard**: left: flag feed (filter by status/severity, sort by score/time, new flags animate in, unread counter), right: sessions table (risk score bar, status, last signal). WebSocket status chip; auto-reconnect with backoff; on reconnect refetch the lists. Subscribes to `/topic/exams/{id}/flags` and `/sessions`. Toggle sound/notification off by default.
- `/proctor/flags/:id` — **evidence view**: flag header with the persistent label "Review cue — not proof", evidence signals (pretty payload: selector, size/coverage visualised as a rectangle on a viewport thumbnail, zIndex, opacity, pointerEvents), context signals, **review form** (status + note, note required for confirm/dismiss, 409 handling), review history.
- `/proctor/sessions/:id` — **timeline**: vertical or horizontal timeline from `/timeline` (zoomable), colour by severity, toggle "include benign", click item to open evidence. Export CSV button on the exam page.

## Collector module (`frontend/src/collector/`)
Pure TypeScript module, framework-independent, with unit tests (jsdom).

**Allowed signals:** `document.visibilitychange`, `window blur/focus`, `fullscreenchange`, and a `MutationObserver` on the **exam root element only** (`childList`, `attributes`, `subtree`; attribute filter `style, class, hidden`).
**Never** collect: keystrokes, clipboard, screenshots, mouse trails, DOM text (only `textLen`), anything outside the exam root.

For each added element node (and descendants that are iframes):
- compute: `tag`, short `selector` (max 5 levels), `id`, `classes` (max 5), `getComputedStyle` -> `position`, `zIndex`, `opacity`, `pointerEvents`, `rect` via `getBoundingClientRect`, `coveragePct = clamp(area(rect ∩ viewport)/area(viewport)*100)`, `textLen`, `attrs` limited to `data-exam-ui`, `data-exam-protected`, `role`, `aria-hidden`; `allowlisted = el.closest('[data-exam-ui]') !== null`.
- Debounce mutation bursts (collect for 50 ms, cap 50 elements per tick).
- Ignore elements added by your own framework portal root only if inside `[data-exam-ui]`.
Attribute changes: send only when target has `data-exam-protected` (`protectedTarget: true`), otherwise ignore.

**Batching:** queue signals with incrementing `seq` per session; flush every **2 s** or when 20 queued or on `pagehide`/`visibilitychange->hidden` (use `navigator.sendBeacon` with a Blob `application/json` only for the final flush; otherwise `fetch` with `keepalive`). Each flush = `POST /api/sessions/{id}/signals` with fresh `batchId` (uuid v4). Retry same batch on network failure with the **same batchId** (exponential backoff, max 5, keep queue cap 500). On `429` honor `Retry-After`. On `403 NOTICE_NOT_ACKNOWLEDGED` or `409 SESSION_CLOSED`, stop and show a message.
Collector must not start before the notice is acked and must stop on session end/unmount.

## Shared UI rules
- Severity colours: NONE grey, LOW blue, MEDIUM amber, HIGH red — always paired with a text label/icon (accessibility).
- Never use accusatory words. Use: "flag", "review cue", "observation".
- Every list: loading, empty, error states. Forms: field-level errors from `details[]`.
- Handle `401` globally (redirect to login), `403` with a friendly page.
- Accessibility: keyboard navigable, focus-visible, ARIA live region for new live flags.
- Responsive down to 1024 px (proctor dashboard); candidate pages responsive to mobile width.

## Milestones
- [ ] M1 Scaffold, proxy, API client, auth/login, role routing, mock server (MSW), base layout
- [ ] M2 Candidate flow end-to-end on mocks: exam list -> notice -> exam page
- [ ] M3 Collector module + unit tests + demo panel (5 triggers) wired to `POST signals` (mock then real)
- [ ] M4 Proctor live dashboard with WebSocket (mock feed, then real) + flag feed + sessions table
- [ ] M5 Flag evidence view + review form + timeline view
- [ ] M6 Admin screens: exams, assignments, users, overview, audit
- [ ] M7 Admin load-test page + results charts
- [ ] M8 Switch off mocks against the real backend; Playwright demo script covering CONTRACT §10 steps 1–5; polish, a11y pass, README `frontend/README.md`

## Agent prompt (paste into the member's agent)
```
You are the FRONTEND agent for the Browser Overlay Detection Dashboard. You work on branch member/samriddhi.
At the start of every cycle: git fetch origin, then read origin/main:AGENTS.md and origin/main:coord/DIRECTIVES/samriddhi.md
(directives override your plan). Read docs/CONTRACT.md, docs/roles/FRONTEND.md, and the three backend role docs (your API reference).
You may edit only frontend/**. Do not change backend code or the contract; if the contract blocks you, file coord/requests/samriddhi-<topic>.md and keep going on mocks.
Start with an MSW mock server implementing every documented endpoint and a fake STOMP feed so you never block on the backend.
Implement the collector exactly as specified (first-party exam-root only; no keystrokes/clipboard/screenshots; text length only).
The demo panel with the five triggers is required: it is how the team demonstrates the project.
Keep `npm test && npm run build` green before every push. After each meaningful step commit, push origin member/samriddhi,
and update coord/STATUS/samriddhi.md (AGENTS.md §6 template). Regularly check origin/main and other branches' STATUS files for API changes.
When backend endpoints differ from the docs, trust the running backend's /v3/api-docs, then report the discrepancy in STATUS under "Contract notes".
Continue to the next milestone without waiting for a human. Never force-push. Never edit AGENTS.md.
```
