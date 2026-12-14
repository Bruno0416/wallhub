# Local validation and candidate acceptance

Canonical description of `scripts/ci/preflight.sh` and of the criteria a candidate must meet before
it is pushed. Policy (the rules): [`.agents/rules/ci-cd.md`](../../.agents/rules/ci-cd.md#local-first-development-and-release-policy).
What the remote runs do: [ci-cd.md](ci-cd.md); their cost: [ci-cost-audit.md](ci-cost-audit.md).

## Why

Per version there are two heavy remote runs: the **Candidate run** (PR into `candidate`) and the
**Main run** (release from `main`). Everything that can be reproduced on the developer machine is
proven there first, so the remote run confirms instead of discovering.

## Commands

```bash
scripts/ci/preflight.sh                          # quick mode (default): daily development
scripts/ci/preflight.sh full                     # full mode: mandatory before pushing a candidate
scripts/ci/preflight.sh --list                   # list the stages
scripts/ci/preflight.sh full --only <stage-or-step>[,...]   # selected stages; result PARTIAL, never a candidate proof
scripts/ci/preflight.sh --areas rust,kotlin      # quick: override change detection (rust,kotlin,bridge,infra,docs,design,all)
scripts/ci/preflight.sh full --emulator emulator-5554   # choose the smoke emulator (physical devices are refused)
scripts/ci/preflight.sh full --allow-dirty       # validate work in progress; stays NOT A CANDIDATE
scripts/ci/preflight.sh --sequential             # no parallel lanes
scripts/ci/preflight.sh --help
```

| Mode | When | Scope | Success result |
|---|---|---|---|
| `quick` (default) | daily, after relevant changes | fast, change-relevant checks | `OK` |
| `full` | before pushing/updating a candidate PR | every remote check that is reproducible locally, including build, artifact validation and emulator smoke | `READY` |

The preflight reuses the existing entry points (`scripts/ci/run_checks.sh <kotlin|rust|libraries|android-lint>`,
`scripts/ci/run_infra_checks.sh`, `scripts/ci/build_apk.sh`, `scripts/release/verify_apk.py`,
`scripts/ci/smoke_run.sh`); it does not duplicate their logic. `CARGO_TARGET_DIR` stays
`rust/target` inside the repository.

## Statuses and exit codes

| Status | Meaning |
|---|---|
| PASS | The stage ran and succeeded. |
| FAIL | The stage ran and failed. |
| BLOCKED | The stage could not run (missing tool, no emulator); the report gives the exact fix command. Counts as failing for required stages. |
| SKIPPED | Deliberately not run in this mode; always with a reason. |
| REMOTE ONLY | Needs GitHub infrastructure and cannot be proven locally (list below). |

| Exit code | Meaning |
|---|---|
| 0 | Every required local stage PASS: result `READY` (full) or `OK` (quick). |
| 1 | Any required stage FAIL or BLOCKED: result `NOT READY`. |
| 2 | Usage error. |

A working tree with uncommitted changes, or a `HEAD` that does not contain `origin/candidate`, makes
the full report say `NOT A CANDIDATE: ...`; the result cannot be `READY`.

## Reports

Terminal table plus, under the git-ignored `build/`:

- `build/preflight/<short-sha>/report.txt` and `report.json`: commit SHA, mode, per-stage status,
  reason, duration and total duration.

The SHA in the path is the validated SHA recorded in step 10 below.

## REMOTE ONLY

Checks that only GitHub can prove. They are listed in every report and are verified by the remote
run, never assumed:

- rulesets and required status checks (`Candidate gate`, `Promotion gate`);
- production signing with repository secrets (environment `release-signing`);
- GitHub App promotion (`candidate` to `main`);
- tag creation and release publication.

## Candidate acceptance criteria

A candidate (PR into `candidate`) is accepted for push only when all of these hold:

1. Repository state checked: `git status`, branch, `git log`, `git fetch origin`.
2. All intended changes are integrated and committed.
3. Base is up to date: `candidate` merged or rebased, and the PR is still up to date with
   `origin/candidate` at the moment it is marked ready. Otherwise the squash commit differs from the
   validated head, the post-merge push cannot reuse the PR result and re-runs the whole battery
   (signed package and smoke included).
4. Proposed version recorded ([versioning.md](versioning.md)).
5. `CHANGELOG.md` updated.
6. `scripts/ci/preflight.sh full` exits 0 with result `READY` on a clean tree.
7. Every failure was fixed at its cause and the full preflight rerun.
8. Artifacts validated (APK verification, manifest and checksums, as reported by the preflight).
9. Product smoke passed on an emulator (`emulator-*`, local fixture server; never a physical device).
10. The exact validated SHA is recorded from `build/preflight/<sha>/report.txt`; the pushed head
    equals it. Any later change (rebase, amend, new commit) requires a new full preflight.
11. The owner receives a summary (SHA, version, report, REMOTE ONLY list) before the push.

While work continues, the PR is a **draft** (a draft runs no checks, only a gate that fails so it cannot merge); it is marked ready only after
step 6 on its head SHA.

## Remote flow after the push

Per version two runs are heavy: the **Candidate run** (PR into `candidate`, ready for review; a draft
runs only a gate that fails) and the **Main run** (`release.yml`). The push of the squash commit to
`candidate` and the promotion PR are light runs that reuse the PR result by tree identity. Details,
triggers and the first-run checklist: [ci-cd.md](ci-cd.md#ciyml-jobs), [ci-cost-audit.md](ci-cost-audit.md).

## After the push

Monitor the run for that exact SHA (`gh run list --commit <sha>`, `gh run watch <run-id>`) until every relevant job ends, check the overall conclusion
(`Candidate gate`) and inspect the artifacts. Failures follow the recovery procedure below.

## CI failure recovery

1. Find the first real error.
2. Classify: code, environment, external dependency, workflow, or GitHub infrastructure.
3. Download the logs: `gh run view <run-id> --log-failed`.
4. Reproduce locally.
5. Fix the cause.
6. Add a regression test when reasonable.
7. Run the local checks.
8. Revalidate the full candidate (`scripts/ci/preflight.sh full`).
9. Push only a founded fix.

For an infrastructure flake on an already validated SHA, prefer `gh run rerun <run-id> --failed` on
the same SHA. Billing, availability and permission failures are infrastructure blockers to report to
the owner. No speculative push-and-retry loops. Release-specific recovery:
[release-recovery.md](release-recovery.md).

## Related

[ci-cd.md](ci-cd.md) · [branching.md](branching.md) · [release-process.md](release-process.md) ·
[`docs/engineering/quality-gates.md`](../engineering/quality-gates.md)
