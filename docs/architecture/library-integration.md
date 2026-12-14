# Library integration (Fluent Icons, Motion)

How the app consumes its two extracted Kotlin libraries. Decision and rationale:
[ADR-0028](decisions/0028-extracted-kotlin-libraries.md).

| Library | Repository (private) | Submodule | Coordinates (substituted) | Package |
|---|---|---|---|---|
| Fluent Icons | [Bruno0416/fluent-icons-compose](https://github.com/Bruno0416/fluent-icons-compose) | `external/fluent-icons-compose` | `io.github.bruno0416:fluent-icons` | `io.github.bruno0416.fluent.icons` |
| Motion | [Bruno0416/expressive-motion-compose](https://github.com/Bruno0416/expressive-motion-compose) | `external/expressive-motion-compose` | `io.github.bruno0416:motion` | `io.github.bruno0416.motion` |

## How it builds

- `android/settings.gradle.kts` calls `includeBuild("../external/<repo>")` for each submodule.
- `android/gradle/libs.versions.toml` declares the two coordinates; `:app` depends on them like
  any library. Gradle replaces them with the included projects (`:fluent-icons`, `:motion`), so
  the app compiles the exact sources of the pinned commits. No Maven repository is involved.
- Both libraries use the same AGP, Kotlin and Compose versions as the app. Bump them together.

## Clone and update

```sh
git clone --recurse-submodules https://github.com/Bruno0416/wallhub.git
# or, in an existing clone:
git submodule update --init --recursive
```

Updating a library to a reviewed commit (prefer a commit the library tagged as a release):

```sh
git -C external/fluent-icons-compose fetch origin
git -C external/fluent-icons-compose checkout <sha>
git add external/fluent-icons-compose
scripts/ci/preflight.sh full   # must be READY before committing
git commit -m "build(deps): update fluent-icons-compose to <version> (<sha>)"
```

Never point a submodule at a branch in a commit: the recorded SHA is the version in use. The
local preflight fails if a submodule is missing or not at its recorded commit.

## Where library work happens

Changes to icons (including adding a glyph with the generator) or to motion APIs are made and
tested in the library repository first, then pulled in by updating the submodule. The app never
patches the submodule sources in place.

## Future CI

Both libraries have been public since 2026-12-14 (Apache-2.0), so when Actions return,
`actions/checkout` with `submodules: recursive` fetches them without any credential. While the
repositories were private this needed a read-only token or deploy key; none was ever configured.
