# Branching and promotion

How code moves from a work branch to a published release. Decisions:
[ADR-0010](../architecture/decisions/0010-branching-and-promotion.md),
[ADR-0012](../architecture/decisions/0012-automation-auth-github-app.md). Agent-facing summary:
[`.agents/rules/git.md`](../../.agents/rules/git.md).

## Branches

| Branch | Purpose | Writers | Merge method into it | Required check |
|---|---|---|---|---|
| `main` | Stable. Every commit is a promotion of a green `candidate` head (plus the root bootstrap commit). | Promotion automation only | **merge commit** | `Promotion gate` |
| `candidate` | Permanent integration branch. | PR merges only | **squash** | `Candidate gate` |
| `feat/…`, `fix/…`, `docs/…`, `ci/…`, … | Short-lived work | Author | n/a | PR shows `Candidate gate` |
| `release/prepare-vX.Y.Z` | Version bump + changelog PR into `candidate` | *Release prepare* workflow | squash | `Candidate gate` |

Nobody pushes directly to `main` or `candidate`; neither can be deleted or force-pushed
([rulesets](github-setup.md#3-rulesets-api)). Tags `v*` cannot be updated or deleted.

## Flow

```mermaid
flowchart LR
  W[work branch] -- PR, squash --> C[candidate]
  C -- push --> CI["ci.yml: mode, infra, checks,<br/>package + smoke (app mode)"]
  CI --> G{Candidate gate}
  G -- green --> P["promote job (App token):<br/>create/reuse ONE PR candidate to main,<br/>enable auto-merge (merge commit)"]
  P --> PG{Promotion gate<br/>on exact head SHA}
  PG -- green --> M[main]
  M -- push --> R["release.yml: verify SHA,<br/>decide, package, smoke, publish"]
  R -- version newer + changelog --> REL[(GitHub Release vX.Y.Z)]
  R -- otherwise --> NOREL[green 'no release']
```

## What each stage verifies

1. **PR into `candidate`**: `ci.yml` runs on the merge ref. No secrets. In app mode an unsigned
   verification APK is built. Required: `Candidate gate`.
2. **Push to `candidate`**: same checks, plus the signed package (environment `release-signing`)
   and the emulator smoke in app mode. If the gate is green, `promote` opens (or reuses) the single
   promotion PR and enables auto-merge. `promote` re-checks that the candidate tip is still the SHA
   it was triggered for; a stale run exits without acting. If candidate is not ahead of `main` it
   exits (no loop).
3. **Promotion PR**: `promotion.yml` runs `Promotion gate`: same repository, base `main`, head
   `candidate`, head SHA equals the current candidate tip, a `success` `Candidate gate` check-run on
   that SHA (skipped, neutral, missing or running do not pass; a running gate is awaited), candidate
   ahead of `main`, plus the mode and infrastructure re-checks on the merge result.
4. **Push to `main`**: `release.yml` verifies the commit is a two-parent merge whose tree equals
   the promoted candidate head and whose `Candidate gate` was green, then decides whether a release
   is due ([release-process.md](release-process.md)).

## Why no back-sync

After a promotion `main` has one commit (the merge) that `candidate` lacks, and that commit has the
same tree as a candidate commit. Merging `main` back would need a direct push to `candidate` by the
App, which rulesets on a personal-account repository cannot allow without a bypass. The next
promotion merge simply has the previous `main` tip as first parent. `scripts/release/verify_main.py`
relies on this invariant: *if `main` contains anything not in `candidate`, tree equality fails and
the release stops*.

## Single PR rule

At most one open PR `candidate -> main` exists. `promotion.py ensure` reuses it (updating its text)
and fails loudly if it finds two. Pushes to `candidate` update the same PR; each push re-runs
`Promotion gate` for the new head SHA, which waits for that SHA's `Candidate gate`.

## Hotfixes

There is no separate hotfix path: fix on a work branch, merge to `candidate`, let promotion run.
For a bad published release, ship a new patch version; never touch the tag
([release-recovery.md](release-recovery.md)).

## Related

[ci-cd.md](ci-cd.md) · [github-setup.md](github-setup.md) · [versioning.md](versioning.md)
