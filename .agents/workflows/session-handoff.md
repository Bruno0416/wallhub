# Session handoff

Before ending a session:

1. `git status` clean or every remaining change explained. No stray temp files in the repo.
2. All work pushed to a branch; open PRs listed with their check status.
3. Update:
   - `docs/project/status.md` — real state per phase with PASS/FAIL/BLOCKED/NOT APPLICABLE.
   - `docs/project/decisions.md` — new ADRs/decisions.
   - `docs/project/open-questions.md` — unresolved items with owner and impact.
   - `docs/project/next-session.md` — reference commit, branch, reading list, ordered next steps,
     blockers, acceptance criteria.
4. Report to the owner in Spanish: what was done (with evidence links), what failed, what is
   blocked and why, what the owner must do.
5. Never claim completion of anything not verified.
