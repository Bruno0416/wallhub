# Versioning and changelog

Decision: [ADR-0011](../architecture/decisions/0011-version-source-of-truth.md) (its pubspec source is superseded by
the native Android migration: the version now lives in `project.toml`). Implementation:
`scripts/release/version.py`, `changelog.py`, `prepare_release.py`.

## Single source of truth

`project.toml`, table `[android]`: `version_name = "X.Y.Z[-pre]"` and `version_code = "BUILD"` (read by
`android/app/build.gradle.kts`, `version.py`, `prepare_release.py`, `publish_release.py`):

| Part | Meaning | Rule |
|---|---|---|
| `version_name` | `versionName`, SemVer 2.0.0 | Release must be **greater** than the latest published release (pre-release precedence per SemVer: `1.0.0-rc.1 < 1.0.0`) |
| `-pre` | Optional pre-release (`-rc.N`, `-beta.N`, `-alpha.N`) | Published as GitHub *pre-release*, not marked latest |
| `version_code` | Android `versionCode` | Positive integer, **strictly greater** than the latest release's `versionCode`; `prepare_release.py` adds exactly 1 |

In bootstrap mode there is no `[android]` version, hence no release.

Tag: `v` + version (`v0.2.0`, `v0.2.0-rc.1`). Asset names: `wallhub-<version>.apk`,
`release-manifest.json`, `SHA256SUMS`. `applicationId`: `io.github.bruno0416.wallhub`
(placeholder in `project.toml`, owner confirmation OQ-001 in
[open questions](../project/open-questions.md); irreversible after the first release).

## SemVer policy (pre-1.0)

| Change | Bump |
|---|---|
| Breaking user-visible change, data/schema break needing migration notes | minor while `0.x`, major from `1.0.0` |
| New user-visible feature | minor |
| Fix, performance, security without behaviour change | patch |

Roadmap versions ([`docs/roadmap/`](../roadmap/overview.md)) are the planned minors.

## When does a push to `main` release?

Only when **all** hold (`publish_release.py status`): mode `app`; `project.toml` version not already
published; version >= latest published (lower is a hard failure); `CHANGELOG.md` has a valid,
non-empty `## [X.Y.Z] - YYYY-MM-DD` section with only known categories; `versionCode` greater than
the latest release's manifest. Docs-only or CI-only changes leave the version untouched, so they
never release.

## Changelog

`CHANGELOG.md` follows [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/). Release
preparation generates the new section from Conventional Commits since the previous tag
(`changelog.py`), merging any hand-written entries already under `Unreleased`.

| Commit | Category |
|---|---|
| `feat` | Added |
| `design` | Changed |
| `fix` | Fixed |
| `perf` | Performance |
| scope `security` (`fix(security): …`) | Security |
| `revert` | Removed |
| `docs`, `ci`, `chore`, `test`, `refactor`, `style`, `build` | excluded (internal) |
| any type with `!` or `BREAKING CHANGE:` footer | included regardless of type, prefixed **BREAKING:** |
| trailer `Changelog: Added\|Changed\|Fixed\|Performance\|Security\|Removed\|skip` | explicit override |

Rules enforced by `changelog.py validate`: section exists for the version, has a date and at least
one entry, no duplicate version sections, only known `###` categories, versions in descending
SemVer order, (optional) compare links present. Squash-merge PR titles are the commits the generator
reads, which is why PR titles must be Conventional Commits
([`.agents/rules/git.md`](../../.agents/rules/git.md)).

**CHANGELOG == release notes.** `changelog.py extract` returns the section body (without the
`## [X.Y.Z]` heading and without the link block); that exact text is the GitHub Release body, and
`publish_release.py` re-synchronises a draft's body from it. Do not edit released sections.

The version and changelog section are proposed and written before the candidate is pushed (steps 4
and 5 of [local-validation.md](local-validation.md#candidate-acceptance-criteria)).

## Related

[release-process.md](release-process.md) · [local-validation.md](local-validation.md) · [ci-cd.md](ci-cd.md)
