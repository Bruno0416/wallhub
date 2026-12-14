# 0012. Unattended automation authenticates as a dedicated GitHub App

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [ADR-0010](0010-branching-and-promotion.md), [`github-setup.md`](../../release/github-setup.md), [`secrets.md`](../../release/secrets.md)

## Context

Promotion needs to open a PR, enable auto-merge and have the resulting `pull_request` and `push`
events start workflows. Verified (docs.github.com, accessed 2026-12-10):

- Events created with `GITHUB_TOKEN` do not start new workflow runs, except `workflow_dispatch`,
  `repository_dispatch` and `pull_request` runs that wait for manual approval. The documented
  alternatives are a GitHub App installation token or a personal access token
  ([Triggering a workflow](https://docs.github.com/en/actions/using-workflows/triggering-a-workflow),
  [Use GITHUB_TOKEN](https://docs.github.com/en/actions/security-for-github-actions/security-guides/automatic-token-authentication)).
- A PAT is tied to the owner, broad and long-lived. An App installation token is short-lived
  (one hour), repository-scoped and bot-attributed (`actions/create-github-app-token`).
- Rulesets docs list GitHub Apps as eligible bypass actors, but the REST API has historically
  limited bypass lists to organisation-owned repositories; this repository is personal. The design
  therefore **does not rely on any bypass** (verify empirically if ever needed). Source:
  [Creating rulesets](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/creating-rulesets-for-a-repository).

## Decision

- Create a private GitHub App **`wallhub-automation`**, installed only on this repository.
  Repository permissions: Contents RW, Pull requests RW, Checks R, Workflows RW, Metadata R.
  `Workflows RW` is needed because a promotion whose diff touches `.github/workflows/**` is
  rejected for an App without it; it is only reachable by jobs of environment `automation`
  (branches `candidate`/`main`). No Administration permission, no webhook.
- Credentials live only in the environment `automation`: `WALLHUB_APP_CLIENT_ID` (variable or
  secret) and `WALLHUB_APP_PRIVATE_KEY` (secret). Jobs request a down-scoped token per use
  (`permission-*` inputs). The private key is referenced only in the `with:` of the
  `create-github-app-token` step (never in job env); the preflight sees a boolean presence test only.
- Only two jobs use the App: `promote` (push to candidate) and *Release prepare*.
- Publishing a release uses the repository `GITHUB_TOKEN` with `contents: write` in the publish
  job only: nothing downstream needs triggering.
- Until the App is configured, `promote` fails with `BLOCKED: automation app not configured`. The
  `Candidate gate` itself stays green (it does not depend on promotion); the failure is visible and
  honest, never silent.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| `GITHUB_TOKEN` | PR checks would need manual approval; merge/`push` would not trigger the release workflow. |
| Fine-grained PAT | Tied to the owner account, expires, broader blast radius. |
| Deploy key | Cannot open PRs or enable auto-merge. |
| Manual promotion | Violates the "one manual decision" goal. |

## Consequences

- Positive: least-privilege, short-lived, attributable credentials; workflows run for automation PRs.
- Negative / costs: the owner must create the App once (cannot be done through the API).
- Follow-ups: verify on first promotion (a) auto-merge by the App triggers `release.yml`,
  (b) a promotion touching workflow files merges (needs `Workflows` permission).
