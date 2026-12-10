# Dependency strategy

Policy for choosing, pinning and updating dependencies. The registry of approved dependencies with
versions, licences and purpose is [`docs/engineering/dependencies.md`](../engineering/dependencies.md);
the general rule is in [`.agents/rules/general.md`](../../.agents/rules/general.md) §Dependencies and
licences.

## 1. Selection policy

A dependency is accepted only if all of these hold:

1. **Need**: the standard library, Flutter SDK or an existing dependency cannot reasonably do it.
2. **Maintenance**: a release or commit in the last 12 months (checked on the registry at adoption), or a documented reason.
3. **Licence**: MIT, Apache-2.0, BSD-2/3, ISC, Zlib, MPL-2.0 (file level), CDLA-Permissive-2.0 (data) are fine;
   GPL/AGPL/LGPL-static need an ADR. Licence of transitive dependencies is checked with
   `cargo deny` (Rust) and `dart pub deps`/licence review (Dart).
4. **Android fit**: pure Rust or cross-compiles with the NDK without system libraries; no OpenSSL;
   no JNI-dependent crates unless an ADR accepts it.
5. **Size and surface**: features reduced to what is used (`default-features = false`); APK impact
   noted for anything above ~200 KB.
6. **Security**: no known unpatched advisory (`cargo audit`); build scripts reviewed if unusual.

Process: add to `dependencies.md` in the same PR (name, version, licence, purpose, features, owner
module), commit lockfiles, run licence/audit checks. Removing the last user of a dependency removes
it from both the manifest and the registry.

## 2. Pinning and updates

- `Cargo.lock` and `pubspec.lock` are committed; CI builds with `--locked` / `flutter pub get --enforce-lockfile`.
- Toolchain pins: Rust `1.95.0` in `rust-toolchain.toml`, Flutter `3.50.2`/Dart `3.14.2` in CI,
  NDK `28.2.13676358`, JDK 21 ([ADR-0016](decisions/0016-android-targets-and-toolchain.md)).
- Version constraints: exact for the **FRB triplet** and for crates with brittle APIs
  (`rusqlite` + `rusqlite_migration`, `reqwest`); caret ranges elsewhere in manifests, with the lockfile
  as the actual pin.
- Updates are deliberate: a monthly review (`cargo outdated`, `dart pub outdated`) and security
  updates immediately. One PR per update family; update PRs run the full gate.
- `rusqlite` 0.44.0 was released on 2026-12-10, the day of research; a patch release is likely soon,
  so the first `cargo add` takes the then-current patch.

## 3. FRB version lock rule

`flutter_rust_bridge` (Dart), `flutter_rust_bridge` (Rust crate), `flutter_rust_bridge_macros` and
`flutter_rust_bridge_codegen` must all be the **same exact version** (2.13.0 at start). Any change
bumps all of them in one PR, regenerates the committed bindings and passes the bridge tests;
CI fails if the versions differ ([bridge](flutter-rust-bridge.md#1-version-lock)). Beta lines (2.14.x) are not adopted.

## 4. Special cases

| Topic | Decision |
|---|---|
| `morph_expressive` + `material_ui` | `morph_expressive ^1.0.0` from pub.dev (MIT). It requires `material_ui` (^1.6.0) as a direct dependency and its examples import `material_ui` rather than `package:flutter/material.dart`; early spike must confirm coexistence with `flutter_localizations`, `go_router` and `flutter_secure_storage`. Details: [ADR-0015](decisions/0015-morph-expressive-distribution.md) and design-system rules |
| TLS roots | `webpki-roots` (data licensed CDLA-Permissive-2.0, accepted in the licence policy) instead of `rustls-platform-verifier` to avoid JNI ([networking](networking.md)) |
| Huegen | vendored, not a git dependency ([ADR-0014](decisions/0014-color-engine-huegen-vendoring.md)) |
| Rate limiter | in-house instead of `governor` ([networking](networking.md#rate-limiting)) |
| Cache | SQLite + disk LRU, no `moka` ([cache](cache.md)) |
| Image loading in Flutter | `Image.file` + `ResizeImage`; no `cached_network_image` (Dart-side HTTP and sqflite cache would bypass Rust, rate limits and the cache); no `photo_view` (unmaintained since 2024-04), `InteractiveViewer` for zoom ([ADR-0018](decisions/0018-image-loading-and-thumbnail-cache.md)) |
| State management | Riverpod 3 with hand-written `Notifier`/`AsyncNotifier`; no `riverpod_generator` and no hand-written `build_runner`/`freezed` code (ADR-0005); FRB-generated code may add `freezed_annotation`/`freezed`/`build_runner`, to be confirmed in the M2 spike |
| Rejected | `sqlx` (async, heavier, compile-time DB not needed), `refinery` (heavier than `rusqlite_migration`), `chrono` (use integer epoch millis), `moka`, `kmeans_colors` (unused by Huegen), `palette`, `rayon`, `anyhow` in library code, `drift`/`sqflite`/`sqlite3` (Dart must not touch SQLite), `uuid`, `time` |

## 5. Licence and notices

The app shows third-party licences from the Flutter `LicenseRegistry` (Dart) and a generated
`THIRD_PARTY.md` listing Rust crates (from `cargo about` or `cargo deny`, tool chosen when adopted)
plus vendored code. Both are checked before release.

## Related

[`docs/engineering/dependencies.md`](../engineering/dependencies.md) · [security](security.md) · [flutter-rust-bridge](flutter-rust-bridge.md)
