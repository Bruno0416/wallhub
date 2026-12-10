# Release preparation and recovery

Full process: [`docs/release/release-process.md`](../../docs/release/release-process.md).
Recovery: [`docs/release/release-recovery.md`](../../docs/release/release-recovery.md).

## Preparation (the only manual decision)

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

- Re-running the release workflow on the same `main` SHA is safe (idempotent): it reuses a
  compatible draft, uploads missing assets, verifies checksums, then publishes.
- Never delete or move a published tag/release. A bad published release is fixed by a new patch
  version.
- If a tag exists on a different SHA, or an asset exists with a different checksum, the workflow
  fails closed; follow `release-recovery.md` and involve the owner.
