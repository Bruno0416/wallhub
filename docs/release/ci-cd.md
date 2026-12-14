# CI/CD

Authoritative description of WallHub's workflows, gates, tokens and scripts. Rules for editing them:
[`.agents/rules/ci-cd.md`](../../.agents/rules/ci-cd.md). Per-mode check matrix:
[`quality-gates.md`](../engineering/quality-gates.md). Branch model: [branching.md](branching.md).

Local-first: every check that can run locally is proven by `scripts/ci/preflight.sh` before the remote
run; see [local-validation.md](local-validation.md) (procedure, REMOTE ONLY list) and
[ci-cost-audit.md](ci-cost-audit.md). Per version the heavy remote runs are the **Candidate run** (PR
into `candidate`, ready for review; drafts do not run CI) and the **Main run** (`release.yml`).

Principles: logic lives in tested scripts under `scripts/`, workflows only wire them; every action is
pinned by SHA; the project mode comes from `project.toml` and never from the presence of files
([ADR-0013](../architecture/decisions/0013-project-mode-bootstrap.md)); every failure is fail-closed
and every result is PASS / FAIL / BLOCKED / NOT APPLICABLE, never a silent skip.

## Workflow inventory

| File | Trigger | Purpose | Secrets / environment |
|---|---|---|---|
| `ci.yml` | PR into `candidate` (`opened`, `synchronize`, `reopened`, `ready_for_review`); push `candidate` | PR = **Candidate run (heavy)**: mode/scope, infra, Kotlin, Rust, Android package (unsigned, lint inside), smoke, **`Candidate gate`**. Push = light run (mode, gate, `promote`) when the PR result is reused, full battery otherwise | `promote`: env `automation`; signed package (push safety net only): env `release-signing` (no `secrets: inherit`) |
| `promotion.yml` | PR into `main` (`opened`, `synchronize`, `reopened`, `ready_for_review`) | **`Promotion gate`**: policy + mode; infra only if the merge result tree differs from the candidate head tree | none (read-only token) |
| `release.yml` | push `main`; `workflow_dispatch` (SHA) | **Main run (heavy)**: verify SHA, decide, package, smoke, publish | env `release-signing` (package); `contents: write` only in `publish` |
| `release-prepare.yml` | `workflow_dispatch` (version) | bump version + changelog, open PR into `candidate` | env `automation` |
| `android-checks.yml` | `workflow_call` | `kotlin` / `rust` scopes | none |
| `android-package.yml` | `workflow_call` | build + Android lint + verify (+ sign, manifest) | `package-signed`: env `release-signing` |
| `android-smoke.yml` | `workflow_call` | emulator smoke on a local fixture server | none |
| composite `setup-toolchain` | `uses:` | Python always; Java/Rust/Android on request | none |
| composite `build-apk` | `uses:` | sign, build, verify, manifest, upload | signing secrets passed as inputs by the signed job, mapped into the env of only the steps that need them |

No workflow uses `secrets: inherit` and no secret sits in workflow- or job-level `env:`; a called job that
declares an `environment:` reads that environment's secrets itself, and each secret is mapped into the
env (or `with:`) of the single step that needs it (the App private key only in
`actions/create-github-app-token`; keystore base64 only in the check/materialize steps; the Gradle
signing step gets password, alias and key password plus the materialized path). Reusable workflows and
composite actions never read `github.sha`: `android-package.yml` takes `ref` and passes it to `build-apk`
as `commit`, which is what `release-manifest.json` records (a `workflow_dispatch` of an older main SHA
therefore records that SHA, and the action refuses to run if the checked-out HEAD differs).

Every workflow has top-level `permissions: {}`, per-job minimal permissions, `timeout-minutes` on every
job, and `persist-credentials: false` on every checkout. No `pull_request_target`. Untrusted values
(`github.event.*`, head ref, titles, inputs) never appear inside `run:`; they are passed through
`env:`. `scripts/validation/check_workflows.py` enforces all of this, plus SHA pinning with a
`# vX.Y.Z` comment, exact gate job names, and `if: always()` on gates.

## `ci.yml` jobs

Per version the heavy runs are the Candidate run (PR) and the Main run (release); the push to
`candidate` and the promotion PR are light bookkeeping runs. Audit, measurements, safety argument and
first-run checklist: [ci-cost-audit.md](ci-cost-audit.md). Local proof before any of them:
[local-validation.md](local-validation.md).

```mermaid
flowchart TD
  mode["mode: resolve_mode.py + provenance.py<br/>(scope on PR, reuse on push)"] --> infra[infra-checks]
  mode --> fl[kotlin-checks]
  mode --> ru[rust-checks]
  mode --> pk["android-package (lint inside)"]
  pk --> sm["android-smoke (PR and safety-net push)"]
  mode & infra & fl & ru & pk & sm --> gate{{"Candidate gate (if: always)"}}
  gate -- "push candidate + success" --> promote
```

- **Draft PR**: only the gate runs and it fails with a "draft pull request" row, so a draft cannot
  merge; no other job starts. Mark the PR ready after a READY full preflight
  ([local-validation.md](local-validation.md)).
- **PR run** validates the PR head commit (the tree a squash of an up-to-date PR reproduces). Stale
  runs of the same PR are cancelled.
- **mode** outputs `mode`, `valid`, `kotlin`, `rust`, `android` (`applicable|not_applicable`),
  `release_capable`, `scope` (`full|docs`) and `reuse`, and fails on any invariant violation. It compares
  `project.toml` against `main`, the PR base and (on push) the previous branch tip
  (`github.event.before`): `app -> bootstrap` regression fails, and so does any change to `[paths]` while
  the base is in `app` mode. A base ref or base `project.toml` that cannot be read **fails** (fail
  closed); `--allow-missing-base` exists only for the very first introduction of `project.toml` and CI
  never passes it. `scripts/ci/provenance.py` supplies `scope` (`pr-scope`) and `reuse` (`candidate-push`).
- **Docs-only scope**: if the candidate tip has a green gate and the PR differs from it only in
  `docs/`, `.agents/`, issue/PR templates or root `*.md`, only infra checks run and the code jobs are
  reported NOT APPLICABLE.
- **infra-checks** runs `scripts/ci/run_infra_checks.sh`: actionlint, ShellCheck, workflow policy,
  docs/agents/roadmap/design/secret validators and the full unit-test suite (see
  [quality-gates.md](../engineering/quality-gates.md)). Runs in every mode unless the push reuses a
  validated PR head.
- **kotlin-checks / rust-checks** call `android-checks.yml`; they run only when the resolver says
  `applicable` (app mode). In bootstrap they are skipped and reported NOT APPLICABLE.
- **android-package** (app mode): unsigned/verification APK, no environment, no secrets; Android lint
  runs inside this job (there is no separate `android-lint` job). The signed package
  (`package-signed`, environment `release-signing`) runs only on the push safety-net path.
- **android-smoke**: PR run and the safety-net push, app mode: x86_64 emulator, API 35 Pixel 6 profile,
  45-minute cap (the APK ships `arm64-v8a` and `x86_64`,
  [ADR-0016](../architecture/decisions/0016-android-targets-and-toolchain.md); `armeabi-v7a` is not
  built, so Rust targets are `aarch64-linux-android` and `x86_64-linux-android`). Report artifacts are
  named `smoke-report-<sha>-<run_attempt>` so re-runs do not collide. 16 KB page compatibility is
  **not** tested on an emulator in CI: it is verified statically in `verify_apk.py` (`zipalign -c -P 16 4`
  plus every `PT_LOAD` segment of every `lib/*/*.so` aligned to >= `0x4000`, the fact
  `llvm-readelf -l` shows). A 16 KB emulator image is a possible future addition, not a current gate.
- **gate** (`Candidate gate`) uses `scripts/ci/evaluate_gate.py`: only `success` passes; `skipped`
  passes only with declared, well-formed evidence (not applicable, `reuse`, `docs`); `failure`,
  `cancelled`, a missing dependency, an invalid mode or a draft always fail. The gate job lives
  directly in `ci.yml` because a job called from a reusable workflow is reported as `caller / callee`,
  which would break the exact required-check name.
- **Push to `candidate` (light run)**: `provenance.py candidate-push` reuses the PR result when the
  pushed SHA is the merge commit of a same-repository PR into `candidate`, the PR head tree equals the
  pushed tree and the head has a green `Candidate gate` from `github-actions`. Then only mode, gate and
  `promote` run. Any doubt (including a PR that was not up to date with `origin/candidate` when merged,
  so the trees differ) runs the full battery, signed package and smoke. A squash push therefore needs
  a PR that was up to date when marked ready.
- **promote** (push to `candidate`, gate green): see below.

### Promotion without the App configured

`promote` runs a preflight. If `WALLHUB_APP_CLIENT_ID` / `WALLHUB_APP_PRIVATE_KEY` are missing from
environment `automation`, it fails with the annotation `BLOCKED: automation app not configured` and a
step summary. `Candidate gate` stays green, because promotion is deliberately **not** a dependency of
the gate (otherwise PRs could never merge into candidate while the App is missing). The red `promote`
job is the visible signal; nothing is faked. Fix: [github-setup.md](github-setup.md).

## Tokens

| Use | Token | Why |
|---|---|---|
| Checks, validators, `Promotion gate` policy, release decision | `GITHUB_TOKEN`, read-only (`contents`, `checks`, `pull-requests` read) | no secrets in PR workflows |
| Create/reuse promotion PR, enable auto-merge, release-prepare PR | App installation token (`actions/create-github-app-token`, down-scoped) | events caused by `GITHUB_TOKEN` do not start new workflow runs (except `workflow_dispatch`, `repository_dispatch`, approval-gated `pull_request`), so `GITHUB_TOKEN` cannot drive promotion; PAT rejected |
| Tag, draft, upload, publish release | `GITHUB_TOKEN` with `contents: write`, only in the `publish` job | nothing downstream needs to be triggered |

Sources (docs.github.com, accessed 2026-12-10):
[Triggering a workflow](https://docs.github.com/en/actions/using-workflows/triggering-a-workflow),
[Use GITHUB_TOKEN](https://docs.github.com/en/actions/security-for-github-actions/security-guides/automatic-token-authentication),
[Automatically merging a pull request](https://docs.github.com/en/pull-requests/collaborating-with-pull-requests/incorporating-changes-from-a-pull-request/automatically-merging-a-pull-request),
[Creating rulesets](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/creating-rulesets-for-a-repository).

## Promotion (`scripts/release/promotion.py`)

`ensure` (job `promote`): refuse if the candidate tip moved since the triggering SHA; refuse if
candidate is not ahead of `main`; refuse if `Candidate gate` is not `success` on the tip; otherwise
create the single PR or reuse it, then enable auto-merge (GraphQL `enablePullRequestAutoMerge`,
`mergeMethod: MERGE`, `expectedHeadOid` = the verified SHA, so enabling fails if the PR head already
moved). On reuse, "auto-merge already enabled" is a success, and "pull request is in clean status" (GitHub
refuses to arm auto-merge because nothing is left to wait for) is handled by re-running the promotion
policy and, if it holds, merging directly with `mergePullRequest` (`MERGE`, pinned to the same
`expectedHeadOid`). The `Candidate gate` check-run is only trusted when created by the `github-actions`
app, so another app cannot satisfy the gate by posting a same-named check. If candidate moves after auto-merge was enabled, the PR head moves with it and the merge
still waits for `Promotion gate` to pass on the new head SHA, which only passes after that SHA's own
`Candidate gate` is green.

`verify` (job `policy` of `promotion.yml`): six rules, see [branching.md](branching.md). It waits (up to
45 minutes, polling) while the head SHA's `Candidate gate` has not finished and fails immediately on
any other violation. `Promotion gate` aggregates `policy`, project mode and infra checks; infra is
skipped (with `tree` evidence) only when the merge result tree equals the candidate head tree, which
`verify_main.py` asserts again after the merge. The policy still requires a green `Candidate gate` on
the exact head.

### Accepted risk: a PR can edit its own gate workflow

`pull_request` workflows run from the PR's merge commit, so a PR into `candidate` can change `ci.yml`
(`Candidate gate`) and a PR into `main` can change `promotion.yml` or `promotion.py` (`Promotion gate`)
and make its own gate pass. A required review by CODEOWNERS would close this, but it is **not adopted**:
the project has a single developer who cannot approve their own PR, and a required review would block
unattended promotion ([`.agents/rules/git.md`](../../.agents/rules/git.md)). The risk is accepted for both
gates, with these compensating controls:

- same-repository PRs only; forks are not used and fork PR workflows must stay disabled;
- environments `automation` and `release-signing` accept only the branches `candidate` and `main`
  (custom branch policies), so a feature branch or PR ref can never read the App key or the keystore;
  `scripts/ci/check_github_settings.py` asserts it;
- PR workflows have no secrets and a read-only token; signing and promotion happen only after the
  change is already on `candidate`;
- `verify_main.py` at release time re-checks on the real `main` history, independent of any gate
  workflow: two parents, tree equal to the promoted candidate head, that head an ancestor of
  `origin/candidate`, `Candidate gate` success reported by the `github-actions` app, and only the
  bootstrap root `ef2b744d80b5d2e1c2062fe27631ef38074697fc` allowed to be parentless;
- the owner is the sole writer of the repository, and rulesets have no bypass actors.

### Required checks are not strict

Both rulesets set `strict_required_status_checks_policy: false`, so a PR may merge when its gate was
green on an older base than the current tip of the target branch. Strict mode would force `main` to be
back-synced into `candidate` ([branching.md](branching.md#why-no-back-sync)). Mitigations: the promotion
PR's head is `candidate` itself and `promotion.py` requires the head SHA to equal the current candidate
tip with a green `Candidate gate`; a squash push whose tree differs from the validated PR head (a PR
that was behind `candidate`) is not reused and runs the full battery before anything is promoted.

## Release (`release.yml`)

1. `decide`: validates the target SHA (`workflow_dispatch` input must be a 40-hex commit on `main`),
   runs `verify_main.py` (two-parent merge, tree equal to promoted candidate head, that head an
   ancestor of `origin/candidate`, green `github-actions` gate on it; the parentless commit is accepted
   only if it is the pinned bootstrap root SHA), `resolve_mode.py` and
   `publish_release.py status --sha <target>`, which also reports `adopt` (a complete, consistent draft
   for this SHA exists).
2. `package` (only if a release is due and `adopt` is false): signed APK for the exact SHA (the manifest
   records that SHA), `require-pin` on.
3. `smoke` on the release APK (skipped with `package` when adopting).
4. `publish`: with `adopt=true` it downloads the draft, re-verifies it (manifest, checksums,
   `apksigner`/`aapt2`/`zipalign`/ELF alignment, pinned cert) and publishes **those** bytes; otherwise it
   uploads the built set, re-downloads and verifies, then publishes. See [release-process.md](release-process.md)
   and [release-recovery.md](release-recovery.md). Concurrency group `release-main`, no cancellation.

The exact triggers, which jobs run on which event and what remains remote-only are defined by the
`on:` blocks of the workflows and summarised in [ci-cost-audit.md](ci-cost-audit.md); the table above
is the inventory. Release does not re-run unit/lint checks on `main`: tree equality with a candidate head whose gate was
green proves it is the same code. A release tag or draft created by `GITHUB_TOKEN` starts no workflow
and no workflow listens to tags.

## Concurrency and cancellation

| Workflow | Group | Cancel in progress |
|---|---|---|
| `ci.yml` | `ci-<PR number or ref>` | PRs only: a newer push or `ready_for_review` of the same PR cancels the stale run (never candidate pushes) |
| `ci.yml` job `promote` | `promote` | no |
| `promotion.yml` | `promotion-<PR number>` | yes (superseded head SHA) |
| `release.yml` | `release-main` | no (idempotent reruns instead) |
| `release-prepare.yml` | `release-prepare` | no |

GitHub keeps at most one running and one pending run per group, so a pending run can be replaced
by a newer one; release is therefore driven by repository state, not by events
([release-recovery.md](release-recovery.md)).

## Script map

| Script | Role | Tests |
|---|---|---|
| `scripts/ci/resolve_mode.py` | mode + invariants + regression + `[paths]` guard (fail closed on unreadable base) | `test_resolve_mode.py` |
| `scripts/ci/check_github_settings.py` | read-only audit of repo/Actions/environment/ruleset settings (run manually) | `test_github_settings.py` |
| `scripts/ci/evaluate_gate.py` | gate aggregation (`--profile promotion`), skip evidence, drafts fail | `test_evaluate_gate.py` |
| `scripts/ci/provenance.py` | tree provenance: `candidate-push` (reuse), `pr-scope` (docs-only), `promotion-tree` | `test_provenance.py` |
| `scripts/ci/preflight.sh` (+ `preflight.py`) | local-first preflight, quick/full ([local-validation.md](local-validation.md)) | `test_preflight.py` |
| `scripts/ci/run_infra_checks.sh` | local/CI infrastructure check table | exercised in CI |
| `scripts/ci/install_tools.sh` | pinned actionlint + ShellCheck (SHA-256 verified) | n/a (checksums) |
| `scripts/ci/run_checks.sh`, `build_apk.sh`, `smoke_run.sh`, `free_disk.sh` | app-mode steps | not runnable in bootstrap (BLOCKED until v0.1.0) |
| `scripts/validation/check_*.py` | docs, agents, workflows, secrets, roadmap, design assets | `test_validators.py` |
| `scripts/release/version.py`, `changelog.py`, `prepare_release.py` | versioning | `test_version_changelog.py` |
| `scripts/release/manifest.py`, `verify_apk.py`, `signing.py` | artifacts and signing | `test_manifest_signing.py`, `test_verify_apk.py` |
| `scripts/release/publish_release.py`, `promotion.py`, `verify_main.py` | GitHub state machines (fake client in tests) | `test_publish_release.py`, `test_promotion.py`, `test_verify_main.py`, `test_gh_client.py` |
| workflow wiring (commit input, secrets scope, ABIs, adopt conditions) | static facts about the real YAML | `test_workflow_wiring.py`, `test_validators.py` |

## What is not (yet) proven

- The `publish` and `promote` paths use the real `gh` client, which the unit tests replace with a
  fake and a scripted runner. They have **not** run live. Before the first real release run a
  rehearsal on a throwaway pre-release version ([release-recovery.md](release-recovery.md#rehearsal)).
- Emulator smoke, Kotlin/Rust/Android checks and signed packaging need the app (v0.1.0); they are
  scaffolded and reachable only in app mode.
- The Gradle user home is cached by `gradle/actions/setup-gradle` (written only on `main`); the Kotlin scope of
  `android-checks.yml` and the package job share the same Gradle/NDK setup. These workflows were adapted to the
  native toolchain locally and have **not** run on GitHub yet (local-first policy: validated by actionlint and the
  workflow tests only).
- That auto-merge performed on behalf of the App triggers `push` workflows on `main` is expected
  (App-attributed) but unverified; fallback is `workflow_dispatch` of `release.yml`.

## Related

[branching.md](branching.md) · [release-process.md](release-process.md) · [secrets.md](secrets.md) ·
[`docs/engineering/development-environment.md`](../engineering/development-environment.md)
