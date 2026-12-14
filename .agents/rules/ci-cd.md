# CI/CD and release rules

Reference: [`docs/release/ci-cd.md`](../../docs/release/ci-cd.md),
[`docs/release/release-process.md`](../../docs/release/release-process.md),
[`docs/release/versioning.md`](../../docs/release/versioning.md),
[`docs/release/android-signing.md`](../../docs/release/android-signing.md).

## Workflow authoring

- Every workflow declares top-level `permissions: {}` (or `contents: read`) and grants more per
  job only where needed.
- Third-party actions pinned by full 40-char commit SHA with a `# vX.Y.Z` comment.
  `scripts/validation/check_workflows.py` enforces this.
- Every job has `timeout-minutes`. Workflows that mutate state use `concurrency` groups.
- Untrusted inputs (branch names, PR titles/bodies, commit messages, issue text) are never
  interpolated as `${{ }}` inside `run:`. Pass them through `env:` and quote them.
- No `pull_request_target` that checks out or runs PR code. No secrets in PR workflows.
- Logic lives in versioned scripts under `scripts/` (testable locally), not in long inline YAML.
- `actionlint` and ShellCheck must pass.

## Gates

- Required checks are aggregator jobs named exactly **`Candidate gate`** and **`Promotion gate`**.
  They run with `if: always()` and evaluate every dependency's `result` explicitly:
  only `success` passes; `skipped` passes only for jobs the mode resolver declared
  `not_applicable`; `failure`/`cancelled` always fail.
- No path filters on workflows that produce required checks.
- Project mode (`bootstrap` or `app`) comes only from `project.toml`; never inferred from missing
  files. Missing required components in `app` mode fail CI; `app → bootstrap` is rejected.

## Promotion and release

- Promotion `candidate → main` is automatic via a single, reused PR, merged with a merge commit
  only after `Promotion gate` passes on the exact head SHA. Automation uses the GitHub App token,
  never a personal PAT.
- A release happens only when the version in the version source of truth is newer than the latest
  published release **and** a matching `CHANGELOG.md` section exists. Docs/CI-only changes never
  create a release.
- Releases are built from the exact `main` SHA, signed only in jobs bound to the
  `release-signing` environment, verified, drafted, re-downloaded and re-verified before publishing.
- Never move or delete published tags; never overwrite a published asset; never publish an
  incomplete release.
- Signing material is reconstructed in `$RUNNER_TEMP` and removed in an `always()` step.

## Local-first development and release policy

GitHub Actions is the final confirmation of work that is already validated locally, never the place
to find out whether it works. Per version there are two heavy remote runs: the **Candidate run**
(the PR into `candidate`) and the **Main run** (the release from `main`). Procedure, commands,
statuses and report paths: [`docs/release/local-validation.md`](../../docs/release/local-validation.md).

### During development

- Work on local branches. After each relevant change run the targeted tests, fix failures locally and
  keep every test working (never skip or weaken one).
- Use the static analysis tools (`cargo clippy`, Gradle `lint`, format checks) and reuse caches
  (`CARGO_TARGET_DIR=rust/target`, Gradle and pub caches); do not clean builds without a reason.
- Run `scripts/ci/preflight.sh` (quick mode) daily.
- Reserve GitHub Actions for finished candidates and releases. A push whose only purpose is to see
  whether something builds or passes on CI is prohibited whenever a local check for it exists.
- Open the PR into `candidate` as a **draft** while work continues (a draft runs no checks, only a gate that fails so it cannot merge). Mark it
  ready for review only after a full preflight is READY on the exact head SHA.

### Before pushing a candidate

All eleven steps, in order; the owner receives the summary before the push:

1. Check the repository state (`git status`, branch, `git log`, `git fetch origin`).
2. Confirm all intended changes are integrated and committed.
3. Bring the base up to date: `candidate` merged or rebased into the branch, and keep the PR up to
   date with `origin/candidate` when marking it ready; otherwise the post-merge push cannot reuse the
   validated PR result and re-runs the whole battery.
4. Propose the version (SemVer, [versioning](../../docs/release/versioning.md)).
5. Update `CHANGELOG.md`.
6. Run `scripts/ci/preflight.sh full`; the result must be READY.
7. Fix every failure at its cause and rerun.
8. Validate the artifacts (APK verification, manifest, checksums) as reported by the preflight.
9. Run the product smoke on an emulator (never a physical device).
10. Record the exact validated SHA from `build/preflight/<sha>/report.txt`.
11. Send the owner a summary (SHA, version, report, REMOTE ONLY list) before the push.

Any change after step 6, including a rebase or an amended commit, requires revalidation. Only checks
that need GitHub itself may stay unproven locally, and they are named explicitly as REMOTE ONLY:
rulesets and required status checks, production signing with repository secrets, the GitHub App
promotion, tag and release publication.

### After the push

- Monitor the run for that exact SHA and wait for every relevant job to finish.
- Check the overall conclusion (`Candidate gate`) and inspect the artifacts.
- A failure is investigated to its root cause, reproduced locally, and fixed and validated locally
  before any new push (see below).

## CI failure recovery

1. Find the first real error (not the last red line).
2. Classify it: code, environment, external dependency, workflow, or GitHub infrastructure.
3. Download the logs (`gh run view <id> --log-failed`).
4. Reproduce it locally.
5. Fix the cause.
6. Add a regression test when reasonable.
7. Run the local checks.
8. Revalidate the full candidate (`scripts/ci/preflight.sh full`).
9. Push only a founded fix.

For an infrastructure flake on an already validated SHA, prefer `gh run rerun <id> --failed` on the
same SHA. Billing, availability and permission failures are infrastructure blockers: report them to
the owner, do not work around them. No speculative push-and-retry loops.

## Changes to CI

Any change to workflows or release scripts must: pass `scripts/ci/run_infra_checks.sh` locally,
add/adjust tests in `scripts/tests/`, and update `docs/release/ci-cd.md` when behaviour changes.
The preflight must keep covering every check a workflow runs that can run locally; a check may only
leave the preflight by being listed as REMOTE ONLY with a reason.
