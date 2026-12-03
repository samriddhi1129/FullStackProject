# Browser Overlay Detection Dashboard — agent kit

Run order:
1. Put these files in the repo root, commit to `main`.
2. Run coord/ARCHITECT_PROMPT.md in one agent (creates skeleton, tags skeleton-v1, pushes the 4 member branches).
3. Start 4 role agents (prompt at the bottom of each docs/roles/*.md), one per branch, each in its own clone/worktree.
4. Start the monitor agent (coord/MONITOR.md) on a loop, in its own clone.
5. Kill switch: commit an empty coord/STOP file to main.

Default mapping: aakarsh=ADMIN+loadtest, kajal=CANDIDATE+scoring, kushagra=PROCTOR+WebSocket, samriddhi=FRONTEND (edit AGENTS.md table to change).
