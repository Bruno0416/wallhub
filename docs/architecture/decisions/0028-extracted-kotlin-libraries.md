# 0028. Extracted Kotlin libraries: pinned submodules and a Gradle composite build

- **Status:** Accepted
- **Date:** 2026-12-12
- **Deciders:** owner / orchestrator
- **Amends:** [ADR-0007](0007-repository-and-workspace-layout.md) (the libraries leave
  `android/libraries/`), [ADR-0026](0026-native-android-frontend.md) (module list)
- **Related:** [library integration](../library-integration.md),
  [dependency strategy](../dependency-strategy.md),
  AGENTS.md §4 "External project independence"

## Context

The app carried two app-independent libraries as Gradle modules: `:libraries:fluent-icons`
(Microsoft Fluent System Icons as Compose `ImageVector`s, with a generator) and `:libraries:motion`
(expressive motion: heroes, shared bounds, predictive back, presets, shimmer), plus the
`:samples:motion-playground` app. The owner wants both reusable in other Kotlin projects, each in
its own private repository with its own documentation, tests, versioning and CI.

There is no Maven publication yet (the owner has not decided the distribution or the licence), and
GitHub Actions minutes are restricted, so the repositories exist with Actions disabled.

AGENTS.md forbids a dependency, submodule or copied code from another project of the owner without
an explicit ADR. This is that ADR; it covers only these two repositories.

## Decision

1. **Canonical sources** move to `Bruno0416/fluent-icons-compose` and
   `Bruno0416/expressive-motion-compose` (private). The app keeps no copy: the old modules, the
   playground and the icon generator are deleted from this repository.
2. **Consumption:** each repository is a **git submodule pinned to an exact commit** under
   `external/`, and `android/settings.gradle.kts` adds it with **`includeBuild`**. Gradle
   substitutes the coordinates `io.github.bruno0416:fluent-icons` and `io.github.bruno0416:motion`
   (declared in the version catalog) with the included projects. Package names
   (`io.github.bruno0416.fluent.icons`, `io.github.bruno0416.motion`) are unchanged, so no import
   changed and the app's behaviour and look are identical.
3. **Pinning:** the submodule commit recorded in this repository is the version in use. Updating a
   library is an explicit change: bump the submodule to a reviewed commit (ideally a tagged
   release of the library), run the local preflight, commit. Branches are never followed.
4. **Versions** are independent SemVer per library (both start at 0.1.0) and never derived from
   the app version.
5. **Later:** when the libraries are published to a Maven repository, the submodule and
   `includeBuild` are replaced by the published coordinates (same group and artifact names), and
   this ADR is superseded.

## Consequences

- A clone needs `git clone --recurse-submodules` (or `git submodule update --init`); the local
  preflight checks that both submodules are initialised at the recorded commits.
- The repositories are private: cloning them needs the developer's own GitHub access. A future CI
  run of this repository needs read access to both (a fine-grained token or deploy keys limited to
  read on those two repositories, passed to `actions/checkout` with `submodules: true`);
  `GITHUB_TOKEN` of this repository cannot read other private repositories. Not configured while
  Actions stay off.
- The libraries must keep the same AGP, Kotlin and Compose versions as the app while they are
  included builds (one plugin classpath per build).
- No code of these libraries may depend on the app; they depend on nothing of the owner's.
