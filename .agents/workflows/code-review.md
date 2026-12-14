# Code review

Reviewer reads the PR description, the diff and the linked requirements, then checks, in order:

1. **Correctness** — does it meet the acceptance criteria? Edge cases: cancellation, stale
   generations, empty/last page, offline, 401/429, low storage, rotation, process death.
2. **Invariants** — `AGENTS.md` §4: single active provider, logic in Rust, no Kotlin SQL/HTTP to
   providers, no duplicated contracts, no secrets, no UI-thread heavy work.
3. **Architecture** — boundaries and dependency direction (`rules/architecture.md`); no premature
   abstraction; files cohesive.
4. **Tests** — required tests per `rules/testing.md` exist and assert behaviour, not
   implementation details; no skipped/weakened tests.
5. **Security** — redaction, permissions, input validation; escalate to security reviewer when
   in scope.
6. **UX/visual** — states covered, accessibility, l10n, screenshots provided.
7. **Docs** — updated in the same PR; status/traceability consistent.
8. **CI** — `Candidate gate` green on the latest head SHA.

Findings format: `path:line — severity (blocker|major|minor|nit) — problem — suggested fix`.
Blockers must be resolved before merge. Reviews by agents are read-only; the author applies fixes.
