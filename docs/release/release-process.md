# Release process

End-to-end release flow. Agent procedure: [`.agents/workflows/release.md`](../../.agents/workflows/release.md);
checklist: [`.agents/checklists/release.md`](../../.agents/checklists/release.md). Versioning rules:
[versioning.md](versioning.md). Failure handling: [release-recovery.md](release-recovery.md).

Releases exist only in `app` mode. In `bootstrap` mode every step below that creates or publishes
anything is refused or skipped with an explicit message.

## 1. Prepare (the only manual decision)

Run **Release prepare** (`gh workflow run release-prepare.yml --ref main -f version=X.Y.Z`) or locally
`python3 scripts/release/prepare_release.py --version X.Y.Z`. It:

1. refuses unless `project.toml` mode is `app`;
2. checks `X.Y.Z` > latest `vX.Y.Z` tag and > the `project.toml` `[android] version_name`;
3. sets `version_name = "X.Y.Z"` and `version_code = BUILD+1` in `project.toml` `[android]`;
4. generates the changelog section from Conventional Commits since the previous tag and merges it with
   hand-written `Unreleased` entries; refuses if there is nothing user-facing;
5. opens PR `release/prepare-vX.Y.Z` into `candidate` (App token, so CI runs).

Review the section (it becomes the release notes verbatim), merge. Everything below is automatic.

## 2. Candidate and promotion

Before the preparation PR (and every later push) is marked ready, `scripts/ci/preflight.sh full` must
report READY on its exact head SHA ([local-validation.md](local-validation.md)); the GitHub-only
checks (signing with secrets, promotion, publication) are the REMOTE ONLY list there.

Candidate run on the PR (checks, unsigned package, smoke, `Candidate gate`); on the squash push a
light run reuses that result by tree identity (otherwise the full battery with the **signed**
package, environment `release-signing`), then promotion PR and auto-merge
([branching.md](branching.md), [ci-cd.md](ci-cd.md#ciyml-jobs)). The signed release APK is built once,
in the Main run.

## 3. Release workflow on `main`

| Step | Job | Fails closed when |
|---|---|---|
| Verify exact SHA | `decide` / `verify_main.py` | not a 2-parent merge; tree differs from promoted candidate head; that head is not an ancestor of `origin/candidate`; no green `Candidate gate` (from the `github-actions` app) on it; parentless commit other than the pinned bootstrap root |
| Decide | `publish_release.py status` | version lower than latest; changelog missing/invalid; versionCode not increasing; manifest of latest release unreadable. Also reports whether a complete draft for this SHA can be adopted (then `package`/`smoke` are skipped and the draft's bytes are published, see [release-recovery.md](release-recovery.md#what-each-recovery-action-does)) |
| Package (signed) | `package` | missing secrets, wrong alias/password, pin unset or different, debug cert, ABI/alignment/version mismatch |
| Smoke | `smoke` | emulator boot timeout, install/launch failure, process died, crash in logcat |
| Publish | `publish` | any condition in the table below |

`publish` ([`publish_release.py`](../../scripts/release/publish_release.py)) works in this order and
never overwrites or deletes published data:

1. Validate local assets: `SHA256SUMS` and `release-manifest.json` match files; manifest `commit` ==
   the main SHA, `version` == the `project.toml` version, canonical name `wallhub-<version>.apk`.
2. Validate `CHANGELOG.md` section; its body is the release notes.
3. Tag: absent -> create at the SHA; present at the SHA -> reuse; present elsewhere -> **fail**.
4. Release: none -> draft; draft -> reuse (body synchronised); published -> verify every asset by
   re-download, identical -> **no-op success**, anything else -> **fail**.
5. Upload only missing assets (APK first, `SHA256SUMS` last); incomplete leftovers are removed and
   re-uploaded; a complete asset with a different checksum **fails**.
6. Re-download every asset and compare SHA-256 with the local files.
7. Publish (`draft=false`, pre-release flag from the version, `latest` only for stable) and verify the
   tag still points to the SHA.

## 4. Verify (owner, after publication)

Follow [`.agents/checklists/release.md`](../../.agents/checklists/release.md): release is not a draft,
three assets, tag equals the manifest commit, notes equal the changelog, APK installs on a clean
device and `apksigner verify --print-certs` shows the pinned fingerprint.

## What a release contains

| Asset | Content |
|---|---|
| `wallhub-X.Y.Z.apk` | signed release APK, `arm64-v8a` + `x86_64` ([ADR-0016](../architecture/decisions/0016-android-targets-and-toolchain.md)), 16 KB compatible (verified statically) |
| `release-manifest.json` | product, version, versionCode, tag, commit, applicationId, buildType, ABIs, per-artifact size and SHA-256, signing certificate SHA-256, toolchain versions, CI run URL |
| `SHA256SUMS` | `sha256sum -c` compatible list for the APK and the manifest |

No secret, keystore detail or key alias is ever written to an artifact or a log.

## Rehearsal

Before the first real release, rehearse the whole path on a throwaway pre-release version
(`X.Y.Z-rc.1`) in app mode and delete nothing afterwards (pre-release tags are protected too, so use a
version you are willing to leave behind). See [release-recovery.md](release-recovery.md#rehearsal).

## Related

[ci-cd.md](ci-cd.md) · [android-signing.md](android-signing.md)
