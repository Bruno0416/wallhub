# Git rules

Reference: [`docs/release/branching.md`](../../docs/release/branching.md).

## Branches

| Branch | Purpose | Who writes |
|---|---|---|
| `main` | Stable. Only receives promotion merges from `candidate` (plus the one-time bootstrap commit). | Promotion automation only |
| `candidate` | Permanent integration branch. Receives PRs from work branches. | PR merges only |
| `feat/…`, `fix/…`, `refactor/…`, `design/…`, `docs/…`, `ci/…`, `chore/…`, `test/…`, `perf/…` | Short-lived work | Author |
| `release/prepare-vX.Y.Z` | Release preparation PR into `candidate` (version bump + changelog) | Release-prepare automation or orchestrator |

- Branch from the latest `origin/candidate`. Rebase or merge `candidate` into your branch to update;
  never rebase shared branches.
- Never push directly to `main` or `candidate`; never force-push them; never delete them.
- Never create, move or delete release tags by hand. Tags are created by the release workflow.

## Commits

- Conventional Commits: `type(scope): summary` in imperative mood, ≤ 72 chars.
  Types: `feat`, `fix`, `perf`, `refactor`, `docs`, `test`, `build`, `ci`, `chore`, `style`,
  `design`, `revert`. Breaking: `type!:` or `BREAKING CHANGE:` footer.
- Scopes (optional): `core`, `bridge`, `app`, `providers`, `wallhaven`, `storage`, `downloads`,
  `colors`, `ui`, `l10n`, `ci`, `release`, `docs`, `brand`, `agents`.
- Small, coherent commits; each commit builds and passes tests where practical.
- Never commit secrets, generated build outputs, local config (`local.properties`, `.env`), or
  large binaries outside `design/` (and even there, prefer SVG + needed PNG exports).

## Pull requests

- Every change reaches `candidate` through a PR using `.github/PULL_REQUEST_TEMPLATE.md`.
- PR title follows Conventional Commits (it becomes the merge commit subject used by the changelog).
- Open the PR as a draft; mark it ready only after a READY full preflight
  ([`rules/ci-cd.md`](ci-cd.md#local-first-development-and-release-policy)). Never push only to test CI.
- Required: green `Candidate gate` check on the PR head, template checklist completed, linked
  requirement/issue ids when applicable.
- Merge method into `candidate`: **squash** for work branches (one Conventional Commit per PR)
  — keeps changelog generation clean. Promotion `candidate → main`: **merge commit** (preserves
  history, keeps branches aligned).
- Review: follow `workflows/code-review.md`. In this single-developer repository, review is done by
  the owner or by an independent reviewer agent; required human approval is not enforced in
  branch rules because it would block unattended promotion.
