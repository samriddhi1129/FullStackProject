# Frontend (Browser Overlay Detection Dashboard)

See [docs/roles/FRONTEND.md](../docs/roles/FRONTEND.md) for the full role specification, milestones, UI routes, collector module rules, and agent prompt.

## Building for Spring Boot static serving

From `frontend/`:
```bash
npm run build:spring
```
This copies `frontend/dist/` into `../src/main/resources/static/` (ignored by git) so Spring Boot serves the SPA at `http://localhost:8080/`

# localhost:5173
