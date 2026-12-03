# Frontend — Browser Overlay Detection Dashboard

Vite + React 18 + TypeScript single-page application for ExamGuard. See [docs/roles/FRONTEND.md](../docs/roles/FRONTEND.md) and [docs/CONTRACT.md](../docs/CONTRACT.md) for full specifications.

## Prerequisites

- Node.js 20+ and npm 10+

Install dependencies:

```bash
cd frontend
npm install
```

## Running in Mock Mode (MSW + Fake STOMP)

You can run and demo the entire application without a running Spring Boot backend:

```bash
# PowerShell
$env:VITE_USE_MOCKS="true"; $env:VITE_DEMO="true"; npm run dev

# bash / macOS / Linux
VITE_USE_MOCKS=true VITE_DEMO=true npm run dev
```

Open `http://localhost:5173`. Demo credentials are available via quick-fill buttons on `/login` in dev mode (`admin/admin123`, `proctor1/proctor123`, `candidate1/cand123`).

## Running Against the Spring Boot Backend

Start the Spring Boot server on `http://localhost:8080`, then start Vite (which proxies `/api`, `/actuator`, `/ws`, and `/ws-sockjs` to `:8080`):

```bash
# PowerShell
$env:VITE_USE_MOCKS="false"; $env:VITE_DEMO="true"; npm run dev

# bash
VITE_USE_MOCKS=false VITE_DEMO=true npm run dev
```

To regenerate OpenAPI TypeScript definitions from the running backend:

```bash
npm run gen:api
```

## Building for Spring Boot Static Serving

```bash
npm run build:spring
```

This runs `tsc -b && vite build` into `frontend/dist/` and copies the built assets to `../src/main/resources/static/` (gitignored) so Spring Boot serves the SPA directly at `http://localhost:8080/`.

## Testing

Unit & integration tests (Vitest + Testing Library + MSW):

```bash
npm test
npm run build
```

Playwright end-to-end demo script (covers CONTRACT §10 steps 1–5):

```bash
# Against running Spring Boot + Vite
npm run test:e2e
```

## Architecture & Privacy Highlights

- **Routes by role**:
  - Shared: `/login`
  - Admin: `/admin/exams`, `/admin/exams/:id`, `/admin/users`, `/admin/loadtest`
  - Proctor: `/proctor/exams`, `/proctor/exams/:id`, `/proctor/flags/:id`, `/proctor/sessions/:id`
  - Candidate: `/candidate/exams`, `/candidate/session/:id/notice`, `/candidate/session/:id/exam`
- **Collector (`src/collector/ExamCollector.ts`)**:
  - Starts **only** after the candidate acknowledges the monitoring notice and stops immediately on exam submission or unmount.
  - Observes only `visibilitychange`, `window blur/focus`, `fullscreenchange`, and `MutationObserver` on `#exam-root` (`style`, `class`, `hidden`).
  - Never collects keystrokes, clipboard data, screenshots, mouse trails, or element text content (only `textLen`).
  - Batches with monotonic `seq`, uuid `batchId` preserved across exponential backoff retries, `429 Retry-After` support, and `navigator.sendBeacon` final flush on `pagehide`.
- **Demo Panel (`src/components/DemoPanel.tsx`)**:
  - Visible when `?demo=1` or `VITE_DEMO=true`; provides all 5 deterministic demonstration triggers (`Inject synthetic overlay`, `Benign DOM change`, `Inject iframe overlay`, `Tamper protected element`, `Simulate tab hidden 8s`).
- **Advisory Wording**:
  - Automated flags are always labeled `"Review cue — not proof"` and never use accusatory phrasing.
