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

## Changes to CI

Any change to workflows or release scripts must: pass `scripts/ci/run_infra_checks.sh` locally,
add/adjust tests in `scripts/tests/`, and update `docs/release/ci-cd.md` when behaviour changes.
