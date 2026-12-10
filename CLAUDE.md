# CLAUDE.md

Claude Code loads this file automatically. The canonical instructions are in `AGENTS.md` and
`.agents/`; this file imports them instead of duplicating them.

@AGENTS.md
@.agents/README.md

## Claude Code specifics

- Load the topic rules listed in the routing table of `.agents/README.md` for your task before
  editing. They are not auto-imported, to keep the context small.
- Subagents: give each one an explicit write scope (paths) and the rules files it must read.
  Subagents never push, merge, tag, create releases or change remote GitHub settings; the
  orchestrating session does (see `.agents/roles/roles.md`).
- Do not add rules here. Change `.agents/` and keep this file as a pointer.
