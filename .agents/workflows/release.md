# Release preparation and recovery

Full process: [`docs/release/release-process.md`](../../docs/release/release-process.md).
Recovery: [`docs/release/release-recovery.md`](../../docs/release/release-recovery.md).

## Preparation (the only manual decision)

0. Validate locally first: `scripts/ci/preflight.sh full` must be READY on the exact SHA to push,
   and the owner gets the summary before the push
   ([local-validation.md](../../docs/release/local-validation.md)). The heavy remote runs are the
   Candidate run (PR into `candidate`) and the Main run (release); no experimental pushes.

1. Confirm the target version scope is complete per `docs/roadmap/vX.Y.Z.md` exit criteria.
2. Run the **Release prepare** workflow (`workflow_dispatch`, input `version`) or locally
   `scripts/release/prepare_release.py --version X.Y.Z`. It:
   - validates SemVer and that X.Y.Z > latest released version;
   - sets the version in the single source of truth (and increments `versionCode`);
   - moves `CHANGELOG.md` `Unreleased` entries generated from Conventional Commits into
     `## [X.Y.Z] - YYYY-MM-DD`;
   - opens PR `release/prepare-vX.Y.Z → candidate`.
3. Review the generated notes in the PR (edit wording if needed; keep categories). Merge.
4. Everything after this is automatic: candidate CI → promotion PR → `main` → release workflow
   (build, sign, verify, tag, draft, upload, re-verify, publish).

## Recovery

CI failures follow the nine-step procedure in
[`rules/ci-cd.md`](../rules/ci-cd.md#ci-failure-recovery); release-specific recovery:

- Re-running the release workflow on the same `main` SHA is safe (idempotent): it reuses a
  compatible draft, uploads missing assets, verifies checksums, then publishes.
- Never delete or move a published tag/release. A bad published release is fixed by a new patch
  version.
- If a tag exists on a different SHA, or an asset exists with a different checksum, the workflow
  fails closed; follow `release-recovery.md` and involve the owner.
