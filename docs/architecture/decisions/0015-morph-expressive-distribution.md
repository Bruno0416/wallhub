# 0015. Consume Morph Expressive from pub.dev as a normal dependency

- **Status:** Superseded by [ADR-0026](0026-native-android-frontend.md) (Material 3 Expressive in Jetpack Compose replaces Morph Expressive). Kept as history.
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [design-system.md](../../design/design-system.md), [android-app.md](../android-app.md), [.agents/rules/design-system.md](../../../.agents/rules/design-system.md)

## Context

Facts verified on 2026-12-10 from the local repository `morph_expressive` (read-only) and pub.dev:

- `morph_expressive` 1.0.0 is **published on pub.dev** (2026-11-19), license MIT, 160/160 pub points, tag `v1.0.0`.
  SDK constraints Dart ^3.13 / Flutter >=3.47 are compatible with Flutter 3.50.2 / Dart 3.14.2.
- The upstream default branch `main` is **stale** (its pubspec still says 0.7.0). Tag `v1.0.0` sits on a branch that is
  ahead of `main`. Tracking `main` would silently give an older package.
- It depends on `material_ui` (^1.6.0), not on `package:flutter/material.dart`; consumers use
  `package:material_ui/material_ui.dart` for host widgets (Scaffold, MaterialApp...). Latest `material_ui` is 1.13.0 (BSD-3).
- Licence: MIT with a `NOTICE` crediting the upstream forks (Paa Developments' fork lineage, other MIT authors, and
  BSD-3 Flutter-derived carousel portions). Attributions must be preserved in distribution.
- There is no colour picker, wallpaper grid or image widget in the package; its README does not require any router or
  state-management package.
- The package is maintained by the same owner, as a single-maintainer project.

## Decision

1. Depend on `morph_expressive: ^1.0.0` from pub.dev. No git dependency, no path dependency, no vendored copy.
   Never track upstream `main`.
2. Add `material_ui` as a **direct** dependency (caret range compatible with Morph's `^1.6.0`); import
   `package:morph_expressive/morph_expressive.dart` (the only public entry) and `package:material_ui/material_ui.dart`.
   Feature code does not import `package:flutter/material.dart`.
3. **Never fork or patch** the package inside this repository ([design-system rules](../../../.agents/rules/design-system.md)).
   Missing components are built in `app/lib/shared/ui/` on Morph tokens and listed as upstream gaps in
   [design-system.md](../../design/design-system.md#gaps-and-upstream-candidates).
4. Licences: the app's open-source licence page (Flutter `showLicensePage`/`LicenseRegistry`) must include the
   `morph_expressive` licence and `NOTICE` text; `docs/engineering/dependencies.md` records version, MIT and purpose.
5. Upgrades: minor/patch via normal dependency updates with visual review ([visual-review checklist](../../../.agents/checklists/visual-review.md));
   a major version needs a note in this ADR's follow-ups.
6. Upstream changes are requested through the owner's Morph repository, never by editing it from this one
   ([general rules](../../../.agents/rules/general.md)).

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Git dependency `ref: v1.0.0` | Package is on pub.dev; git adds fetch fragility and no benefit. Remains the fallback if pub.dev is unavailable |
| Git dependency on `main` | Stale (0.7.0) |
| Path dependency | Couples the repo to a local checkout; unusable in CI |
| Vendor/fork in repo | Forbidden by rule; divergent maintenance and licence handling |
| Plain Material 3 widgets | Loses the owner's design system, a stated product goal |

## Consequences

- Positive: reproducible via `pubspec.lock`; CI needs no extra credentials.
- Negative / costs: dependency on `material_ui` import conventions; shader bundling for consumers is inferred from
  Flutter behaviour and must be verified on a release Android build; bus factor of one maintainer.
- Follow-ups: v0.1.0 spike (build with `go_router`, `flutter_localizations`, `intl`, `material_ui` together; release APK with
  Impeller); report the stale upstream `main` and README text ("Until then, use Git or path dependency") to the owner.
