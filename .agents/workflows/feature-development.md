# Feature development and bug fixing

## Feature

1. **Ready?** Check [`../checklists/definition-of-ready.md`](../checklists/definition-of-ready.md):
   requirement id, target version, acceptance criteria, affected docs known.
2. **Branch** from fresh `origin/candidate`: `feat/<summary>`.
3. **Design note** — for anything crossing Rust/Dart or touching storage/providers, write the
   contract first (bridge signatures, DTOs, state transitions) in the relevant architecture doc.
   Structural changes → [`architecture-change.md`](architecture-change.md).
4. **Implement Rust first** (core + tests), then the bridge (contract tests), then Flutter
   (state + widgets + tests). Keep each step building.
5. **Verify locally**: format, lint, tests for every touched layer; run the app on an emulator or
   device for UI changes and capture screenshots.
6. **Docs**: update requirement status/traceability, architecture docs, user-visible strings.
7. **PR** to `candidate` with the template; title in Conventional Commits; evidence attached.
8. **CI**: `Candidate gate` must be green. Fix failures at their cause.
9. **Done** only per [`../checklists/definition-of-done.md`](../checklists/definition-of-done.md).

## Bug fix

1. Reproduce. Record exact steps, environment, logs (redacted).
2. Write a failing regression test at the lowest layer that exhibits the bug.
3. Find the root cause (not the symptom). If several causes are plausible, prove which one.
4. Fix minimally; the regression test now passes; run the full suite for the layer.
5. Branch `fix/<summary>`, PR with: cause, fix, test, evidence. Commit `fix(scope): …`.
6. If the bug reveals a rule gap, propose a rule update in `.agents/` in a separate commit.
