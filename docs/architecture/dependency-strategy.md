# Dependency strategy

Policy for choosing, pinning and updating dependencies. The registry of approved dependencies with
versions, licences and purpose is [`docs/engineering/dependencies.md`](../engineering/dependencies.md);
the general rule is in [`.agents/rules/general.md`](../../.agents/rules/general.md) §Dependencies and
licences.

## 1. Selection policy

A dependency is accepted only if all of these hold:

1. **Need**: the standard library, the Android SDK/Jetpack or an existing dependency cannot reasonably do it.
2. **Maintenance**: a release or commit in the last 12 months (checked on the registry at adoption), or a documented reason.
3. **Licence**: MIT, Apache-2.0, BSD-2/3, ISC, Zlib, MPL-2.0 (file level), CDLA-Permissive-2.0 (data) are fine;
   GPL/AGPL/LGPL-static need an ADR. Licence of transitive dependencies is checked with
   `cargo deny` (Rust) and a licence review of Gradle dependencies (Kotlin).
4. **Android fit**: pure Rust or cross-compiles with the NDK without system libraries; no OpenSSL;
   no JNI-dependent crates unless an ADR accepts it.
5. **Size and surface**: features reduced to what is used (`default-features = false`); APK impact
   noted for anything above ~200 KB.
6. **Security**: no known unpatched advisory (`cargo audit`); build scripts reviewed if unusual.

Process: add to `dependencies.md` in the same PR (name, version, licence, purpose, features, owner
module), commit lockfiles, run licence/audit checks. Removing the last user of a dependency removes
it from both the manifest and the registry.

## 2. Pinning and updates

- `Cargo.lock` is committed and Cargo runs with `--locked`; Android dependencies are pinned to exact
  versions in the version catalog `android/gradle/libs.versions.toml`.
- Toolchain pins: Rust `1.95.0` in `rust-toolchain.toml`, NDK `28.2.13676358`, JDK 21, AGP and
  Kotlin in the version catalog ([ADR-0016](decisions/0016-android-targets-and-toolchain.md)).
- Version constraints: exact for crates with brittle APIs (`rusqlite` + `rusqlite_migration`,
  `reqwest`) and the `jni` crate; caret ranges elsewhere in manifests, with the lockfile as the
  actual pin.
- Updates are deliberate: a monthly review (`cargo outdated`, `dart pub outdated`) and security
  updates immediately. One PR per update family; update PRs run the full gate.
- `rusqlite` 0.44.0 was released on 2026-12-10, the day of research; a patch release is likely soon,
  so the first `cargo add` takes the then-current patch.

## 3. Bridge dependency

The only bridge dependency is the `jni` crate in `engine_jni` ([ADR-0024](decisions/0024-kotlin-rust-jni-bridge.md));
there is no code generator and no version triplet to keep in step. A contract change updates Rust,
the golden fixtures and the Kotlin mirrors together ([bridge](rust-integration.md#evolving-the-contract)).

## 4. Special cases

| Topic | Decision |
|---|---|
| UI toolkit | Jetpack Compose with `androidx.compose.material3` 1.5.0 (Material 3 Expressive); no third-party component library ([ADR-0026](decisions/0026-native-android-frontend.md)). The former Flutter design system (Morph Expressive) is history ([ADR-0015](decisions/0015-morph-expressive-distribution.md)) |
| TLS roots | `webpki-roots` (data licensed CDLA-Permissive-2.0, accepted in the licence policy) instead of `rustls-platform-verifier` to avoid JNI ([networking](networking.md)) |
| Huegen | not used: independent project ([ADR-0021](decisions/0021-independent-colour-engine.md)) |
| Rate limiter | in-house instead of `governor` ([networking](networking.md#rate-limiting)) |
| Cache | SQLite + disk LRU, no `moka` ([cache](cache.md)) |
| Image loading in Android | Coil 3 (`coil-compose`) with a custom fetcher that asks the engine for the cached file; Coil's own network and disk cache stay off so Rust remains the only network stack ([ADR-0018](decisions/0018-image-loading-and-thumbnail-cache.md), [ADR-0026](decisions/0026-native-android-frontend.md)). Zoom and region decoding of originals use Telephoto (`zoomable-image-coil3`, Apache-2.0) in `features/details` (`WallpaperViewer`) |
| State and navigation | Lifecycle `ViewModel` + `StateFlow`, Navigation 3, manual composition root; no Hilt/Koin/Dagger ([ADR-0026](decisions/0026-native-android-frontend.md)) |
| Rejected | `sqlx` (async, heavier, compile-time DB not needed), `refinery` (heavier than `rusqlite_migration`), `chrono` (use integer epoch millis), `moka`, `kmeans_colors` (unused by Huegen), `palette`, `rayon`, `anyhow` in library code, Room/SQLDelight and any other Kotlin SQLite access (Kotlin must not touch SQLite), `uuid`, `time` |

## 5. Licence and notices

The About screen lists the third-party components shipped in the app with their licence and the
licence text bundled in the assets (`LicenceNotice`; texts in `android/licenses/`), and a generated
`THIRD_PARTY.md` lists the Rust crates linked into the shipped library (generated from `cargo metadata` by `scripts/release/third_party.py write`; `check` fails when it is stale)
plus vendored code. Both are checked before release.

## Related

[`docs/engineering/dependencies.md`](../engineering/dependencies.md) · [security](security.md) · [rust-integration](rust-integration.md)
