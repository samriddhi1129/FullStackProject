# Directive for kushagra — initial (monitor cycle 0)
PRIORITY: Start milestone M1 proctor exam list, session list, flag list with authz.
READ: AGENTS.md, docs/CONTRACT.md, PROCTOR + WebSocket (docs/roles/PROCTOR.md).
DO:
1. Branch from tag skeleton-v1 (member/kushagra already exists). Work only in your owned paths.
2. Implement milestone M1 test-first; keep the build green before each push.
3. Create coord/STATUS/kushagra.md on your branch using the AGENTS.md section 6 template and push.
DON'T: edit common/, docs/CONTRACT.md, or AGENTS.md. File coord/requests/ instead.
CONTRACT: v1
EXPECT: STATUS file within your first cycle; M1 green and pushed by next monitor report.
