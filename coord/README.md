# coord/

- ARCHITECT_PROMPT.md  one-time skeleton agent (run on main first)
- MONITOR.md           looping monitor agent prompt
- DIRECTIVES/<member>.md  personal instructions from monitor (on main; agents read via `git show origin/main:...`)
- STATUS/<member>.md   written by each member agent ON THEIR OWN BRANCH (the files here are placeholders)
- requests/            contract-change requests, written on member branches
- reports/             monitor reports (on main), LATEST.md = newest
- STOP                 create this file on main to halt all agents (human kill switch)
