# CLAUDE.md

Claude Code loads this file automatically. The canonical instructions are in `AGENTS.md` and
`.agents/`; this file imports them instead of duplicating them.

@AGENTS.md
@.agents/README.md

## Claude Code specifics

- Load the topic rules listed in the routing table of `.agents/README.md` for your task before
  editing. They are not auto-imported, to keep the context small.
- Subagent responsibilities and limits: `.agents/roles/roles.md` and `.agents/rules/general.md`.
- Do not add rules here. Change `.agents/` and keep this file as a pointer.
