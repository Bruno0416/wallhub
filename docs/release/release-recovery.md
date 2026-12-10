# Release recovery

What to do when a release or promotion does not complete. Procedure summary:
[`.agents/workflows/release.md`](../../.agents/workflows/release.md). Principles: the release workflow is
**idempotent**, reads repository state instead of trusting events, and **fails closed**; published
tags and assets are never moved, overwritten or deleted by automation.

## First response

1. Read the failed job's step summary and annotations: the `PublishError` kind names the case.
2. Re-run the failed workflow run (or `gh workflow run release.yml --ref main [-f sha=<40-hex main SHA>]`).
   Safe at any time; it resumes where the state left off.
3. If it fails the same way, find the scenario below. Do not delete tags, releases or assets by hand
   without the owner.

## Scenarios (covered by `scripts/tests/test_publish_release.py` unless noted)

| Situation | State left behind | Automation behaviour | Your action |
|---|---|---|---|
| Docs/CI-only change on `main` | none | `status`: version already published -> green "no release" | none |
| Version already published, identical assets | published release | no-op success | none |
| Rerun after success | published release | no-op success | none |
| Network failure during upload | draft with 0..n assets, maybe an incomplete asset | retry with back-off; incomplete asset removed and re-uploaded | re-run if retries ran out |
| Failure after tag creation, before the draft | tag at SHA, no release | reuse tag, create draft | re-run |
| Failure after APK upload, before manifest/sums | draft with the APK only | `status` reports `adopt=false`; the rebuilt set is built and uploaded; the draft's APK differs from the rebuilt one (builds are not bit-reproducible) -> **fail closed** (`asset-mismatch`, message says the owner decides) | owner: delete the DRAFT in the UI, re-run (see below) |
| Failure while publishing / after all assets uploaded | **complete** draft (APK, manifest, SHA256SUMS) | `status` finds it adoptable (`adopt=true`): package and smoke are **skipped**, the draft is downloaded, manifest commit == target SHA, SHA256SUMS and manifest checksums, `apksigner`/`aapt2`/`zipalign` (pinned cert) are re-verified, and **those exact bytes** are published | re-run |
| Draft without the APK (only the release object, or a `starter` asset) | draft | nothing to adopt; rebuilt set uploaded in full (an interrupted asset is deleted and re-uploaded) | re-run |
| Complete draft for **another** commit, or inconsistent/foreign assets | draft | `adopt=false`; rebuild; the differing asset fails closed (`asset-mismatch`) | owner decides (see below) |
| Two runs at once (manual + automatic) | possibly two drafts | lowest draft id wins, duplicate removed; assets already present are verified, not re-uploaded; the second run ends as no-op | none |
| Stale run finishing after a newer release | newer release published | `lower-version` failure, nothing created | none; close the run |
| Asset exists with a **different checksum** than the rebuilt one | draft or release | **fail closed** (`asset-mismatch`), nothing overwritten or deleted | see below |
| Tag exists on **another SHA** | tag | **fail closed** (`tag-other-sha`), never moved | see below |
| Corrupted download during verification | draft | `asset-mismatch`, not published | re-run; if persistent, see below |
| Changelog section missing/empty/duplicate | none | `changelog` failure before any mutation | fix on a work branch, promote, re-run |
| versionCode not increasing | none | `version-code` failure | new prepare PR with a correct bump |
| Release tag points to unexpected commit after rerun on a later main SHA | tag | not a failure: `status` reports "already published" and does nothing | none |
| `promote` BLOCKED (App missing) | none | job red with BLOCKED annotation; gate green | [github-setup.md](github-setup.md) |
| Promotion PR merged but `Release` did not start | `main` updated | none | `gh workflow run release.yml --ref main` |
| Promotion PR rejected for workflow-file permission | PR open | auto-merge fails | grant App `Workflows` permission, re-run `promote` |
| Two open `candidate -> main` PRs | PRs | `promote` fails loudly | close the older one |
| `promote` reuses a PR that is already mergeable ("clean status") or already has auto-merge | PR | non-fatal: "already enabled" is a success; a clean PR with a green gate is merged directly (merge commit, pinned to the verified head) after the promotion policy is re-verified | none |
| `main` receives a commit that is not a promotion of a candidate head still on `candidate` | `main` | `Release` `decide` fails (`verify_main.py`: tree equality, ancestor of `origin/candidate`, only the bootstrap root `ef2b744d80b5` may be parentless) | owner investigates; never bypass |

## What each recovery action does

`release.yml` decides from repository state (`publish_release.py status --sha <main SHA>`), never from
which step failed last:

| `status` finds | Output | Jobs | Publishes |
|---|---|---|---|
| version already published | `release=false` | none after `decide` | nothing (green "no release") |
| no draft, or a draft lacking the APK | `release=true adopt=false` | `package` -> `smoke` -> `publish` | the freshly built and smoked set |
| draft with a complete, consistent asset set for this SHA | `release=true adopt=true` | `package` and `smoke` **skipped**; `publish` installs build-tools, downloads the draft, re-verifies it | the draft's own bytes (no rebuild) |
| partial draft whose APK differs from the rebuilt one | `adopt=false`, then `publish` fails | rebuild, then `asset-mismatch` | nothing; owner decides |

Why adopt instead of rebuilding: two builds of the same commit produce different APK bytes. A draft
that was already complete had passed signing, verification and emulator smoke in the earlier run, so
publishing the same bytes is both safe and the only way to finish without orphaning that evidence.
Adoption is refused (fail closed) when the manifest `commit` is not the target SHA, `SHA256SUMS` or the
manifest checksums do not match the bytes, a foreign asset is present, the tag points at another SHA, an
asset is an incomplete `starter`, or the APK fails `apksigner` / `aapt2` / `zipalign` / ELF alignment
verification against the pinned `ANDROID_SIGNING_CERT_SHA256`.

## Tag burn

The tag `vX.Y.Z` is created by `publish` (after package and smoke) and tags are immutable (ruleset
`protect-release-tags`: no update, no delete). If a release can never be completed for that tag (the
draft's bytes are bad and the commit cannot be rebuilt identically, or the tag landed on the wrong SHA),
the **version number is burned**: bump to the next patch ([versioning.md](versioning.md)) and say in the
new notes which tag was abandoned. A burned tag with an unpublished draft is harmless to users; the
owner may delete the draft but not the tag.

## `asset-mismatch` / `tag-other-sha`

These mean the release candidate differs from what GitHub already holds: a rebuild produced different
bytes (APKs are not bit-reproducible across builds), or the tag was created for another commit. The
automation will not choose. Options, owner decision:

1. **Draft (unpublished) release**: delete the draft and its mismatching assets in the GitHub UI (a
   draft was never visible to users), keep the tag if it points at the right SHA, re-run.
2. **Published release with a bad asset**: do not edit it. Publish a new patch version
   ([versioning.md](versioning.md)) and say in its notes which release is superseded.
3. **Tag on another SHA** (created by hand or by a dispatch for the wrong SHA): the tag is protected;
   the owner decides whether a patch version supersedes it. Never force-move a tag.

## Rehearsal

The `publish` and `promote` paths use the real GitHub client, which unit tests replace with fakes.
Rehearse once in app mode before relying on them: prepare `X.Y.Z-rc.1`, let the pipeline run, verify the
checklist, then check that a re-run of `release.yml` is a no-op and that a `workflow_dispatch` for the same
SHA is a no-op.

## Signing problems

| Message | Meaning | Fix |
|---|---|---|
| `missing signing secrets: …` | named secret absent in environment `release-signing` | set it ([android-signing.md](android-signing.md)) |
| `ANDROID_KEY_ALIAS not found` | alias differs from the keystore | correct the secret |
| `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_PASSWORD` wrong | store/key password | correct the secret (PKCS12: both equal) |
| `does not match ANDROID_SIGNING_CERT_SHA256` | different key than pinned | restore the right keystore; never change the pin to "make it pass" |
| `APK is signed with the Android DEBUG certificate` | Gradle signing config not wired | fix the app build, not the verifier |

## Related

[release-process.md](release-process.md) · [ci-cd.md](ci-cd.md)
