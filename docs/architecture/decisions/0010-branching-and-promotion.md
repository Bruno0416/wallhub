# 0010. Branching: `main` + `candidate`, automatic promotion by a single reused PR

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [ADR-0012](0012-automation-auth-github-app.md), [ADR-0011](0011-version-source-of-truth.md), [`branching.md`](../../release/branching.md), [`ci-cd.md`](../../release/ci-cd.md), [`.agents/rules/git.md`](../../../.agents/rules/git.md)

## Context

WallHub is a single-developer repository operated largely by coding agents. It needs (a) a stable
branch that only ever contains validated states, (b) an integration branch where work lands often,
and (c) unattended promotion so the owner's only manual release decision is "prepare version X".

Verified platform facts (docs.github.com, accessed 2026-12-10):

- Events caused by the repository `GITHUB_TOKEN` do not create new workflow runs (exceptions:
  `workflow_dispatch`, `repository_dispatch`, and `pull_request` runs that start in an
  approval-required state). A GitHub App installation token does trigger workflows. Source:
  [Triggering a workflow](https://docs.github.com/en/actions/using-workflows/triggering-a-workflow).
- Auto-merge merges a PR after all required reviews and status checks pass, needs the repository
  setting enabled, and is offered only for PRs that cannot be merged immediately. Source:
  [Automatically merging a pull request](https://docs.github.com/en/pull-requests/collaborating-with-pull-requests/incorporating-changes-from-a-pull-request/automatically-merging-a-pull-request).
- Rulesets work on this private repository (owner plan allows them; ruleset `protect-main`
  exists). Merge queue is not available for personal-account repositories.

## Decision

1. `main` is stable and only receives promotion merges from `candidate` (plus the one-time
   bootstrap commit). `candidate` is the permanent integration branch; work branches reach it by
   squash-merged PRs.
2. Promotion is one reused PR `candidate -> main`, created by the automation GitHub App after the
   `Candidate gate` is green on the exact candidate tip, merged with a **merge commit** by
   auto-merge once `Promotion gate` is green on the exact head SHA.
3. There is **no back-sync** of `main` into `candidate`. `main` differs from `candidate` only by
   promotion merge commits, so a promotion merge commit is tree-identical to the promoted
   candidate head. The release workflow verifies this (`scripts/release/verify_main.py`).
4. Required checks are exactly `Candidate gate` (candidate) and `Promotion gate` (main), both
   aggregator jobs defined directly in `ci.yml` / `promotion.yml` (never in reusable workflows).
5. Release tags `v*` are never moved or deleted (ruleset); `main` and `candidate` cannot be deleted
   or force-pushed.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Trunk-based on `main` only | No place to stage unreleased work and run the signed package/smoke before it becomes "stable". |
| Gitflow with release branches | Ceremony without benefit for one developer; more branches to keep consistent. |
| Merge queue | Not available for personal-account repositories. |
| Back-merge `main` into `candidate` after every promotion | Needs a direct push by automation to `candidate`; personal-repo rulesets cannot give an App a bypass for direct pushes (see ADR-0012). Tree equality makes it unnecessary. |
| `workflow_run` chaining for promotion | Runs on the default branch context, 3-level limit, harder to bind to an exact SHA. |

## Consequences

- Positive: every state on `main` was green as `candidate`; recovery and audit are simple
  (`git diff candidate-head main`).
- Negative / costs: `main`'s history contains merge commits; the App needs write access.
- Follow-ups: verify empirically on the first promotion that the auto-merge push triggers
  `release.yml` (App-attributed); if not, `workflow_dispatch` on `release.yml` is the documented
  fallback ([release-recovery.md](../../release/release-recovery.md)).
