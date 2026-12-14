# CI cost audit and local-first flow

> Historical audit: measured while the frontend was Flutter. Job names and steps changed with the
> native Android app (`flutter-checks` became `kotlin-checks`; see
> [ADR-0026](../architecture/decisions/0026-native-android-frontend.md)). The cost reasoning still applies.

Audit of every workflow, composite action and reusable workflow, the changes made to cut remote runs
and job minutes, and what still needs GitHub. Authoritative workflow description:
[ci-cd.md](ci-cd.md). Local validation: [local-validation.md](local-validation.md).

Status of numbers: **measured** = read from `gh run view` of this repository (2026-12-10, runner
`ubuntu-latest`); **estimate** = derived, never measured, marked as such. The new flow has **not run on
GitHub yet** (no Actions run was triggered while writing it); section [First-run checklist](#first-run-checklist)
lists what the first PR must confirm.

## Policy

Local first: a change is validated on the developer machine
(`scripts/ci/preflight.sh full`) before it is pushed. GitHub then runs the full battery **once**, on the
pull request into `candidate`, and again only at release. A normal version costs two heavy runs
(Candidate PR run, Release run) plus two light bookkeeping runs that the current rulesets force
([why](#what-prevents-a-strict-two-run-flow)).

## Audit findings (before)

| # | Finding | Evidence |
|---|---|---|
| 1 | The full battery ran twice for the same content: on the PR, then again on the push of the squash commit to `candidate` (plus signed package and emulator smoke). | `ci.yml` triggers `pull_request` and `push`; run 48667387359 (PR) = 32.4 job-min, push adds signed package + smoke. |
| 2 | Every push to an open PR started the full battery; cancellation (`cancel-in-progress`) does not refund minutes already burnt. | Branch `feat/app-foundation`: 6 PR runs in 33 min, 4 cancelled after 27.3 + 14.4 + 8.6 + 9.4 = **59.7 job-min** wasted before the final 32.4. |
| 3 | Draft PRs ran everything. | no `draft` condition. |
| 4 | `android-lint` and `android-package` each set up Flutter + JDK + Rust + Android SDK/NDK and configured Gradle separately. | run 48667387359: lint 5.6 min (98 s setup + 230 s lint), package 14.7 min. |
| 5 | The signed candidate APK built on push is never consumed (release rebuilds from the exact `main` SHA). | `release.yml` `package`; `android-package` artifact only read by smoke. |
| 6 | Package waited for flutter, rust and lint (serial wall time 23 min, bills the same). | `needs: [mode, flutter-checks, rust-checks, android-lint]`. |
| 7 | Promotion PR re-ran all infrastructure checks on a merge result that is tree-identical to a candidate head that already passed them. | `promotion.yml` `infra-checks` unconditional; `verify_main.py` already asserts tree identity after merge. |
| 8 | Docs-only PRs paid the full app battery. | no scope decision; paths filters are unsafe with required checks. |
| 9 | No Gradle or Cargo cache; Flutter SDK/pub cache existed only in a PR scope (`refs/pull/12/merge`), so no later PR could restore it. | `gh api repos/:owner/:repo/actions/caches`. |
| 10 | `release.yml`, `release-prepare.yml`, `android-smoke.yml`: no duplicate work. Release already builds the APK once and smoke shares the artifact; tag/release creation uses `GITHUB_TOKEN`, which starts no runs, and no workflow listens to tags. | read of the workflows. |

## Check matrix

"Automatable" = can run unattended on the developer machine. "GitHub-only" = needs repository state,
secrets or GitHub infrastructure; reported REMOTE ONLY by the preflight.

| Check | Current CI command | Local equivalent | Requirements | Automatable | GitHub-only |
|---|---|---|---|---|---|
| Project mode and invariants | `python3 scripts/ci/resolve_mode.py --base-ref origin/main [...]` (`mode` job) | same | git history of `origin/main`, `origin/candidate` | yes | no |
| Infrastructure (actionlint, ShellCheck, workflow policy, validators, unit tests) | `bash scripts/ci/run_infra_checks.sh` | same | `scripts/ci/install_tools.sh`, PyYAML | yes | no |
| Flutter (format, gen-l10n drift, analyze, tests) | `bash scripts/ci/run_checks.sh flutter` | same | Flutter 3.50.2 | yes | no |
| Rust (fmt, clippy, test, FRB drift) | `bash scripts/ci/run_checks.sh rust` | same | Rust 1.95.0, FRB codegen (cached by version) | yes | no |
| Android lint | `bash scripts/ci/run_checks.sh android-lint` (now a step of the package job) | same | JDK 21, Android SDK + NDK 28.2 | yes | no |
| Gradle wrapper validation | `gradle/actions/wrapper-validation` (now in `build-apk`) | none (checksum service) | network | no | yes (action) |
| Verification APK build + verify | `scripts/ci/build_apk.sh` then `verify_apk.py --allow-debug-cert` | same (debug-signed, not distributable) | toolchains above, `build-tools` | yes | no |
| Emulator smoke | `scripts/ci/smoke_run.sh` in `android-emulator-runner` (API 35, x86_64) | same on a local `emulator-*` | KVM, emulator image, local fixture server | yes (emulator only, never a physical device) | the runner run itself |
| Candidate gate aggregation | `scripts/ci/evaluate_gate.py` | preflight report (same statuses) | n/a | partly | yes: the required status context |
| Tree provenance (push reuse, docs scope) | `scripts/ci/provenance.py` | `git rev-parse <sha>^{tree}`, `git diff --name-only` | GitHub API for PR + check-run state | no (reads GitHub state) | yes |
| Signed production package | `build-apk` with `sign: true` in `release-signing` | none (debug-signed build only) | repository secrets, environment | no | yes |
| Promotion PR + auto-merge | `scripts/release/promotion.py ensure` (App token) | none | GitHub App | no | yes |
| Promotion policy | `scripts/release/promotion.py verify` | none | PR + check-run API | no | yes |
| Main provenance | `scripts/release/verify_main.py --check-gate` | git part runs locally | git history; gate part needs API | partly | gate lookup |
| Release decision, draft, verify, publish | `publish_release.py status` / `publish` | `status` read-only with `gh` | `contents: write` for publish | read-only part | publish, tag, release |
| Ruleset and settings audit | `scripts/ci/check_github_settings.py` (manual) | same, admin `gh` token | admin token | yes (read-only) | the settings themselves |

## Before and after

| | Before | After |
|---|---|---|
| `ci.yml` triggers | `pull_request` (opened, synchronize, reopened) and `push` to `candidate` | same, plus `ready_for_review`; drafts run only the gate, which fails them |
| What the PR run validates | GitHub's synthetic merge commit | the PR **head commit** (the tree a squash reproduces when the PR is up to date) |
| Full battery per version | PR run, **then again** on the squash push | PR run only. The push is mode + provenance + gate + promote when the pushed tree equals the merged PR head tree with a green gate; otherwise the full battery runs (fail closed) |
| Signed candidate package | every push | only the push safety-net path (never when the tree was reused) |
| Smoke | push only (candidate) + release | PR run (unsigned verification APK) + release; same count per version, moved earlier |
| Android lint | own job, own toolchain setup | step of the package job (same Gradle state) |
| Package ordering | after flutter, rust, lint | in parallel; the gate still needs all of them |
| Docs-only PR | full battery | infrastructure checks only, when the candidate tip has a green gate and every changed path is documentation |
| Promotion PR (`promotion.yml`) | mode, infra, policy, gate | mode (+ tree provenance), policy, gate; infra only if the merge result differs from the candidate head tree |
| Release (`release.yml`) | decide, package, smoke, publish | unchanged (second heavy run); Gradle cache written here |
| Remote runs per version | 4 (PR xN, push, promotion PR, release) | 4, of which **2 heavy** (PR, release) and 2 light (push, promotion) |
| Caches | Flutter SDK/pub (PR scope only), FRB codegen | + Cargo registry, + Gradle user home (written on `main`, read elsewhere) |

### Minute estimates (per version, app mode, one PR push)

Inputs: measured run 48667387359 (mode 0.1, infra 0.5, lint 5.6, flutter 3.3, rust 8.0, package 14.7,
gate 0.2). Smoke has never run in app mode: **10 min is an estimate** (cap is 45). Signed package taken
as the unsigned figure. Promotion PR measured at under 1 min wall in bootstrap mode (run 48620879663).

| Run | Before (job-min) | After (job-min) | Note |
|---|---:|---:|---|
| PR into candidate | 32.4 (measured) | ~39 (estimate) | gains smoke (+10), loses lint setup (about -3) |
| Push to candidate | ~44 (estimate: 32.4 + signed package + smoke, minus nothing) | ~1.5 (estimate) | provenance reuse |
| Promotion PR | ~1.1 | ~0.6 | no infra checks |
| Release on `main` | ~27 (estimate: package 14.7 + smoke 10 + decide/publish) | ~27 | unchanged |
| **Total** | **~105** | **~68** | about -35 %; estimate |

Per extra PR push the old flow paid 32.4 more (measured: 59.7 wasted on one branch). Local-first aims
at one PR push per change, so the realistic saving is larger than the table when the old habit was
several pushes. Billing rounds each job up to a full minute, which adds roughly 3 to 6 minutes per
full run in both columns and 2 to 3 on the light runs. Docs-only version: before about 78, after about 3
(PR infra 0.5 + mode/gate, push 1.5, promotion 0.6).

## Duplicated checks removed

1. Candidate battery on the squash push (reused by tree identity, `scripts/ci/provenance.py candidate-push`).
2. Signed candidate package and smoke on every push (safety net only).
3. Infrastructure checks on the promotion merge result (tree identity with a green candidate head).
4. A second toolchain setup and Gradle configuration for lint (merged into package).
5. App battery for documentation-only PRs (`provenance.py pr-scope`).
6. Cost of superseded or draft PR pushes (drafts skip, stale runs cancelled, local preflight first).

## Design and why it is safe

The invariant: **a tree reaches `candidate` only after the full battery passed on exactly that tree, or on a tree
that differs from a green candidate tip by documentation only. A tree reaches `main` only as a
tree-identical merge of a candidate head with a green `Candidate gate`.**

- **PR run validates the head commit.** A squash merge of an up-to-date PR produces the head tree, so
  tree equality is checkable. If the base moved, the trees differ and the push re-runs everything.
- **Push reuse (`provenance.py candidate-push`).** `reuse=true` only if: the pushed SHA is the
  `merge_commit_sha` of a merged PR into `candidate` from the same repository; the PR head tree
  (API) equals `git rev-parse <sha>^{tree}`; the head carries a `Candidate gate` check-run from the
  `github-actions` app with conclusion `success` (`promotion.gate_state`). Any API error, missing
  PR, other app or non-success returns `reuse=false`. Association lag right after a merge is retried
  (4 attempts, 5 s).
- **Gate evidence.** `evaluate_gate.py` accepts a skipped heavy job only for a declared reason with
  well-formed evidence: not applicable (bootstrap), `reuse` on a push (40-hex source), `docs` on a PR
  (40-hex validated base), `tree` on the promotion profile. `infra-checks` can be skipped only by
  `reuse` or `tree`, never by `docs`. Failure and cancelled never pass. A draft never passes.
- **Docs scope.** Allowed paths: `docs/`, `.agents/`, `.github/ISSUE_TEMPLATE/`,
  `.github/PULL_REQUEST_TEMPLATE.md`, root-level `*.md`. Everything else (`app/`, `rust/`, `scripts/`,
  `.github/workflows`, `design/`, `project.toml`) takes the full path. The PR must also be exactly the candidate
  tip plus documentation (`git diff tip..head`), so a PR that is behind falls back to full, and the tip must have
  a green gate, so a red tip cannot be laundered by a docs PR.
- **Promotion.** `policy` still requires the `Candidate gate` on the exact head. Infrastructure is skipped
  only when the merge result tree equals the head tree, which is the same fact `verify_main.py` asserts after
  the merge.
- **Release** re-verifies tree identity and the gate on `main`, then builds and signs once.

Read-only `GITHUB_TOKEN` is enough for every new call (`contents`, `checks`, `pull-requests` read). No new
secret, no new environment, no third-party action: the added `gradle/actions/setup-gradle` uses the repository
SHA already pinned for `wrapper-validation`.

Caches: PR and candidate runs can only restore caches written by their own ref or `main`, so the
Gradle cache is written by the release run on `main` (`setup-gradle` writes on the default branch only) and
read by PRs; the Cargo registry cache follows the same key prefix. A `rust/target` cache was **not** added:
no run on `main` or `candidate` would populate it, it would consume the 10 GB quota, and the cargokit output
directory is not under `rust/target`.

## What prevents a strict two-run flow

Two ruleset requirements (`scripts/ci/rulesets/`), not changed:

1. **`protect-candidate`**: `pull_request` with `allowed_merge_methods: ["squash"]` plus required
   status `Candidate gate`. GitHub creates a **new commit** on merge (squash, merge and rebase all rewrite
   SHAs), and a check-run belongs to one SHA. `promotion.py` and `verify_main.py` require a green `Candidate gate`
   on the new candidate tip, and the `promote` job needs a `push` event on `candidate` (the `automation`
   environment only accepts the branches `candidate` and `main`). So a push run on the squash commit
   cannot be removed; it can only be made cheap, which it now is (about 1.5 min).
2. **`protect-main`**: `pull_request` (merge only) plus required status `Promotion gate`. Every promotion needs a
   `pull_request` run on the promotion PR (light, about 0.6 min).

Changes that would remove them (proposals, **not applied**; they change an accepted invariant and need an ADR
and a GitHub-side change):

- Candidate: add the automation GitHub App as a ruleset **bypass actor** and let it fast-forward `candidate` to the
  green PR head SHA (`PATCH /git/refs/heads/candidate`, no new SHA, so the existing gate check-run applies and
  no push-run bookkeeping is needed for the gate). Cost: the documented "no bypass actors" control goes away.
- Main: let the App create the promotion merge commit without a PR after `verify_main`-style policy runs in
  `release.yml` `decide`, then drop the `Promotion gate` requirement. Same cost, plus the release
  workflow becomes the only validator.
- Cheaper alternative that keeps both rulesets: teach `promotion.py` and `verify_main.py` to accept
  tree provenance instead of a check-run on the squash SHA (they are outside this audit's scope). That removes the
  gate dependency of the push run but not the need for the push event (`promote`).

## Remaining GitHub-only operations

Ruleset enforcement and the two required contexts; `Candidate gate` / `Promotion gate` runs; signed production
build (`release-signing`); GitHub App promotion PR and auto-merge; tag, draft release, publication; the emulator
smoke on the GitHub runner; settings audit (`check_github_settings.py`, manual).

## First-run checklist

Unverified until the first real PR; revert path for each is a small YAML change.

1. Draft PR: `Candidate gate` is red with the "draft pull request" row; no other job runs.
2. Ready PR (up to date with candidate, app change): mode, infra, flutter, rust, package (with lint step), smoke,
   gate all green; `mode` prints `scope=full`.
3. Docs-only PR: `scope=docs`, only infra runs, gate green with the code jobs `NOT APPLICABLE`.
4. After the squash: the push run shows `reuse=true`, infra/flutter/rust/package/smoke skipped, gate green, `promote` runs.
5. Promotion PR: `tree_identical=true`, infra skipped, `Promotion gate` green.
6. `lintRelease` after `flutter build apk --release` in one job behaves as the old separate job (unverified).
7. `gradle/actions/setup-gradle` and the Cargo cache hit on the PR after the first release run on `main` populated them.
8. Smoke duration in app mode (estimate 10 min; cap 45).

## Further savings not implemented

- `release-prepare` PRs (version bump + changelog) run the full battery for a two-file change. A `release-bump` scope
  (only `app/pubspec.yaml` version line and `CHANGELOG.md` differ from a green tip) would skip it; the release run
  already verifies version and APK metadata. Needs a decision, so left out.
- Merge flutter and rust checks into one job (saves about 1 min of rounding, costs wall time).
