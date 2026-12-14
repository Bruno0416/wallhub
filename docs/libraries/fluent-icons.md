# Fluent Icons library (extracted)

Jetpack Compose `ImageVector`s of [Microsoft Fluent UI System Icons](https://github.com/microsoft/fluentui-system-icons)
(MIT), with the generator that emits them. Since v0.6.0 it is no longer part of this repository
([ADR-0028](../architecture/decisions/0028-extracted-kotlin-libraries.md)).

| | |
|---|---|
| Repository (private) | [Bruno0416/fluent-icons-compose](https://github.com/Bruno0416/fluent-icons-compose) |
| Submodule | `external/fluent-icons-compose` (Gradle project `:fluent-icons`, directory `library/`) |
| Coordinates | `io.github.bruno0416:fluent-icons:0.1.0` (substituted by the included build) |
| Package | `io.github.bruno0416.fluent.icons` |
| Generator | `external/fluent-icons-compose/scripts/generate.py` (manifest `scripts/icons.txt` there) |

The full documentation (usage, pinned upstream, generation, RTL mirroring, tests, release) lives in
the library repository: its `README.md` and `docs/`.

App code does not use Fluent names directly; it uses the semantic `AppIcons`
(`android/app/.../app/theme/AppIcons.kt`). Adding an icon means changing the library repository
(manifest + generator), then updating the submodule in this repository.

How the app builds, pins and updates the library: [library integration](../architecture/library-integration.md).
