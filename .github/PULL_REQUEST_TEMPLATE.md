## Summary

<!-- What changes and why. Title must follow Conventional Commits (it becomes the squash commit). -->

## Requirements / issues

<!-- e.g. FR-SEARCH-004, NFR-PERFORMANCE-002, #12 — or "none (infrastructure)" -->

## Verification

<!-- Commands run and their real results; screenshots for UI (light, dark, large text);
     mark anything not run as BLOCKED / NOT APPLICABLE with the reason. -->

| Check | Result | Evidence |
|---|---|---|
|  |  |  |

## Checklist

- [ ] Base branch is `candidate`
- [ ] No invariant in `AGENTS.md` §4 violated (single provider, logic in Rust, no secrets…)
- [ ] Tests added/updated; none skipped or weakened
- [ ] Docs / ADRs / requirement status updated
- [ ] Strings localized (en, es) and accessibility checked (UI changes)
- [ ] No secrets, build outputs or unrelated changes
- [ ] Security review requested if credentials, permissions, signing or workflows changed

## Risks and follow-ups

<!-- Known limitations, migrations, open questions. -->
