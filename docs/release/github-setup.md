# GitHub setup (external configuration)

Everything outside the repository files that the CI/CD design needs. Items marked **API** can be
applied by the orchestrator with `gh api`; items marked **Owner** need the owner's browser session or
secret material. Never paste secrets into a chat; use the `gh secret set --env` forms below.
Repository: `Bruno0416/wallhub` (private, personal account). Verified against docs.github.com on
2026-12-10; plan-dependent items are marked.

Order matters: 1 -> 8. Steps 1-3 and 6 are safe to do before any workflow runs.

## 1. Repository settings (API)

```bash
REPO=Bruno0416/wallhub
gh api --method PATCH "repos/$REPO" \
  -F allow_auto_merge=true -F allow_merge_commit=true -F allow_squash_merge=true -F allow_rebase_merge=false \
  -F delete_branch_on_merge=true -f merge_commit_title=MERGE_MESSAGE -f merge_commit_message=PR_TITLE \
  -f squash_merge_commit_title=PR_TITLE -f squash_merge_commit_message=BLANK
```

- `allow_auto_merge` is mandatory: auto-merge only works when the repository setting is on
  ([docs](https://docs.github.com/en/pull-requests/collaborating-with-pull-requests/incorporating-changes-from-a-pull-request/automatically-merging-a-pull-request)).
- Squash title = PR title (Conventional Commit) so the changelog generator reads clean subjects.
  `delete_branch_on_merge` never deletes `candidate` because it is the PR **head** of the promotion
  PR only and the ruleset forbids deletion.

## 2. Actions permissions (API)

```bash
# Default GITHUB_TOKEN read-only; Actions cannot approve PRs (the App does the automation)
gh api --method PUT "repos/$REPO/actions/permissions/workflow" -f default_workflow_permissions=read -F can_approve_pull_request_reviews=false
```

Optional hardening (verify the field is accepted on your account): require full-SHA pinning
`gh api --method PUT "repos/$REPO/actions/permissions" -F enabled=true -f allowed_actions=all -F sha_pinning_required=true`.

## 3. Rulesets (API)

Rulesets on this private personal repository work (ruleset `protect-main` id 29217605 already exists
with deletion + non-fast-forward on `main`). The JSON lives in `scripts/ci/rulesets/`:

| File | Name | Rules |
|---|---|---|
| `main.json` | `protect-main` | no deletion, no force-push, PR required (merge method **merge** only, 0 approvals), required status check `Promotion gate` (source: GitHub Actions app id 15368) |
| `candidate.json` | `protect-candidate` | no deletion, no force-push, PR required (merge method **squash** only), required status check `Candidate gate` |
| `tags.json` | `protect-release-tags` | `refs/tags/v*`: no deletion, no update, no force-push (creation stays open so the release job can create the tag) |

```bash
bash scripts/ci/apply_rulesets.sh            # dry run: prints POST/PUT per ruleset (matches by name)
bash scripts/ci/apply_rulesets.sh --apply    # executes (updates protect-main in place)
```

Notes:

- **No bypass actors** are configured on purpose. The rulesets documentation lists GitHub Apps among
  eligible bypass actors in its UI section, while the REST API has historically restricted bypass lists
  to organisation-owned repositories; the design needs no bypass: promotion merges through
  auto-merge after the checks pass, releases only create tags and releases.
- The owner (admin) is **not** exempt either; to change a ruleset the owner edits/disables it
  deliberately.
- 0 required approvals: a single owner cannot approve their own PR, and unattended promotion must
  not block (see [`.agents/rules/git.md`](../../.agents/rules/git.md)).
- `strict_required_status_checks_policy: false`: requiring "up to date with base" would force a
  back-sync of `main` into `candidate` ([branching.md](branching.md#why-no-back-sync)).
- **Apply the `candidate` and `main` check rules only after the first run of the workflows has
  reported `Candidate gate` / `Promotion gate` once** (a required check that never reports blocks
  every PR). Bootstrap order: merge the CI PR with the ruleset still lacking required checks, watch
  one `Candidate gate` run succeed, then apply.
- Plan: rulesets, auto-merge and environments with branch policies on private repositories need
  GitHub Pro or higher. `gh api user` returns `plan: null` here, so confirm with
  `gh api repos/$REPO/rulesets` (200) and the environment call in step 5.
- A skipped required check counts as passing for GitHub, which is why the **gate jobs** (`if:
  always()`, explicit evaluation) are the only required checks; leaf jobs are never required
  ([docs](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches)).

## 4. Create the GitHub App `wallhub-automation` (Owner, browser)

Settings -> Developer settings -> GitHub Apps -> New GitHub App.

| Field | Value |
|---|---|
| Name | `wallhub-automation` |
| Homepage URL | `https://github.com/Bruno0416/wallhub` |
| Webhook | **Inactive** |
| Repository permissions | Contents: Read and write; Pull requests: Read and write; Checks: Read-only; Workflows: Read and write; Metadata: Read-only (mandatory) |
| Account permissions | none |
| Where can this App be installed | Only on this account |

Then: *Generate a private key* (downloads a `.pem`), copy the **Client ID** from the App page, and
**Install App** -> *Only select repositories* -> `wallhub`. Why `Workflows`: a promotion whose diff
touches `.github/workflows/**` is rejected for an App token without it ([ADR-0012](../architecture/decisions/0012-automation-auth-github-app.md)); the token is minted only in jobs of
environment `automation`.

## 5. Environments (API for creation, Owner for secrets)

```bash
# automation: App credentials; only candidate/main refs can use it
gh api --method PUT "repos/$REPO/environments/automation" \
  --input - <<< '{"deployment_branch_policy":{"protected_branches":false,"custom_branch_policies":true}}'
for b in candidate main; do
  gh api --method POST "repos/$REPO/environments/automation/deployment-branch-policies" -f name="$b" -f type=branch
done
# release-signing: keystore secrets; same restriction
gh api --method PUT "repos/$REPO/environments/release-signing" \
  --input - <<< '{"deployment_branch_policy":{"protected_branches":false,"custom_branch_policies":true}}'
for b in candidate main; do
  gh api --method POST "repos/$REPO/environments/release-signing/deployment-branch-policies" -f name="$b" -f type=branch
done
```

(Environment branch policies on private repositories require a paid plan; a 403/404 here means the
plan does not allow it and the secrets model must be re-planned before storing any key.)

Owner, from a local terminal; `gh` prompts for values so nothing enters shell history:

```bash
gh variable set WALLHUB_APP_CLIENT_ID --env automation --repo "$REPO" --body "<Client ID from the App page>"
gh secret   set WALLHUB_APP_PRIVATE_KEY --env automation --repo "$REPO" < ~/path/to/wallhub-automation.private-key.pem
shred -u ~/path/to/wallhub-automation.private-key.pem   # after confirming a backup in your password manager
```

Signing secrets and the pin: see [android-signing.md](android-signing.md#install-the-secrets-environment-release-signing)
(`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`
in environment `release-signing`; `ANDROID_SIGNING_CERT_SHA256` as a repository variable).

The `release-signing` secrets are only needed from v0.1.0; until then bootstrap mode never reaches a
job that references them.

## 6. Default branch and `candidate` (API)

`main` must be the default branch (workflow_dispatch workflows such as `release.yml` and
`release-prepare.yml` must exist on it). Create `candidate` from `main` once:
`gh api --method POST repos/$REPO/git/refs -f ref=refs/heads/candidate -f sha=$(gh api repos/$REPO/git/ref/heads/main -q .object.sha)`.

## 7. Audit the settings (read-only, manual)

```bash
.tools/venv/bin/python scripts/ci/check_github_settings.py [--repo Bruno0416/wallhub]
```

Uses the authenticated `gh` with GET requests only (any other method is refused in code) and prints one
PASS/FAIL line per fact; exit 0 = all PASS, 1 = a FAIL, 2 = could not query. It is **not** run in PR CI
(it needs a token with repository administration read access, which PR workflows must never have). Run it
after any settings change and before the first release. It asserts:

- repository: `allow_auto_merge`, merge commits and squash merges allowed, rebase merges off;
- Actions: default `GITHUB_TOKEN` permissions `read`, Actions cannot approve PRs;
- environments `automation` and `release-signing` exist, use custom branch policies and are restricted to
  **exactly** `candidate` and `main` (no extra branch, no wildcard, no protected-branches shortcut);
- rulesets `protect-main`, `protect-candidate`, `protect-release-tags` exist, are `active`, have no bypass
  actors and carry the same rule types, merge methods and required checks (with source app) as
  `scripts/ci/rulesets/*.json`.

CODEOWNERS-required review is deliberately **not** enabled (single developer; it would block unattended
promotion). The resulting "a PR can edit its own gate workflow" risk and its compensating controls are
recorded in [ci-cd.md](ci-cd.md#accepted-risk-a-pr-can-edit-its-own-gate-workflow).

## 8. First-run verification checklist

- [ ] A PR into `candidate` shows a check named exactly `Candidate gate` (green in bootstrap mode, with
      NOT APPLICABLE rows for Flutter/Rust/Android in the job summary).
- [ ] Push to `candidate` runs `promote`: with the App configured it creates **one** PR `candidate ->
      main` and enables auto-merge; without it, it fails with `BLOCKED: automation app not configured`.
- [ ] That PR shows `Promotion gate` (and `Promotion policy` waiting/green) and merges by itself with a
      merge commit.
- [ ] The push to `main` starts `Release`, which ends green with "project mode is 'bootstrap'".
- [ ] `release-prepare.yml` refuses in bootstrap mode.
- [ ] If the promotion touched workflow files and auto-merge failed with a workflows-permission
      error, confirm the App has `Workflows: Read and write` and re-run `promote`.
- [ ] If the merge did not start `Release`, run `gh workflow run release.yml --ref main` once and
      record the finding in [ADR-0010](../architecture/decisions/0010-branching-and-promotion.md).

## Related

[secrets.md](secrets.md) · [ci-cd.md](ci-cd.md) · [branching.md](branching.md)
