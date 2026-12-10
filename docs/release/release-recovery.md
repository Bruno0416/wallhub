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
| Failure after APK upload, before manifest/sums | draft with the APK | upload only missing assets, verify all | re-run |
| Failure while publishing | verified draft | re-verify, publish | re-run |
| Draft with partial assets from an earlier run | draft | upload the rest | re-run |
| Two runs at once (manual + automatic) | possibly two drafts | lowest draft id wins, duplicate removed; assets already present are verified, not re-uploaded; the second run ends as no-op | none |
| Stale run finishing after a newer release | newer release published | `lower-version` failure, nothing created | none; close the run |
| Asset exists with a **different checksum** | draft or release | **fail closed** (`asset-mismatch`), nothing overwritten | see below |
| Tag exists on **another SHA** | tag | **fail closed** (`tag-other-sha`), never moved | see below |
| Corrupted download during verification | draft | `asset-mismatch`, not published | re-run; if persistent, see below |
| Changelog section missing/empty/duplicate | none | `changelog` failure before any mutation | fix on a work branch, promote, re-run |
| versionCode not increasing | none | `version-code` failure | new prepare PR with a correct bump |
| Release tag points to unexpected commit after rerun on a later main SHA | tag | not a failure: `status` reports "already published" and does nothing | none |
| `promote` BLOCKED (App missing) | none | job red with BLOCKED annotation; gate green | [github-setup.md](github-setup.md) |
| Promotion PR merged but `Release` did not start | `main` updated | none | `gh workflow run release.yml --ref main` |
| Promotion PR rejected for workflow-file permission | PR open | auto-merge fails | grant App `Workflows` permission, re-run `promote` |
| Two open `candidate -> main` PRs | PRs | `promote` fails loudly | close the older one |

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
