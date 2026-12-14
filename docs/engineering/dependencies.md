# Dependency registry

Approved and planned dependencies of WallHub with version, licence and purpose, as required by
[`.agents/rules/general.md`](../../.agents/rules/general.md) §Dependencies and licences. Selection
policy, pinning, rejected alternatives and special cases: [dependency strategy](../architecture/dependency-strategy.md).

Status: v0.1.0 native Android app. Rust versions are the latest stable at research time (crates.io
API, **2026-12-10**); `Cargo.lock` is the real pin. Android versions are the pins of
`android/gradle/libs.versions.toml` (read on 2026-12-11) and are updated in the same PR as the
catalog. "At adoption" means the version was not fixed by the research and is resolved then (never
invented here). The Flutter/Dart dependencies of the replaced frontend are listed at the end as
history.

## Toolchain

| Tool | Version | Licence | Notes |
|---|---|---|---|
| Rust | 1.95.0 (`rust-toolchain.toml`), edition 2024 | MIT/Apache-2.0 | targets `aarch64-linux-android`, `x86_64-linux-android` |
| JDK | 21 Temurin | GPL-2.0 with Classpath exception (build tool only) | not shipped |
| Android NDK | 28.2.13676358 | NDK licence | not shipped; compiler toolchain |
| AGP / Gradle / Kotlin | 9.4.1 / 9.6.1 / 2.4.21 (`libs.versions.toml`, `gradle-wrapper.properties`) | Apache-2.0 | build tools |
| Android SDK | `compileSdk` 37, `targetSdk` 36, `minSdk` 29 | Android SDK licence | build; not shipped |
| `cargo-deny` | 0.22.3 | MIT OR Apache-2.0 | licences/advisories/bans, CI |
| `cargo-audit` | at adoption | MIT OR Apache-2.0 | advisories |

## Rust crates (`engine`, `engine_jni`)

| Crate | Version | Licence | Purpose | Notes / features |
|---|---|---|---|---|
| `jni` | =0.22.4 | MIT OR Apache-2.0 | JNI bindings (`engine_jni` only) | exact; unsafe confined to `jni_shim.rs` ([ADR-0024](../architecture/decisions/0024-kotlin-rust-jni-bridge.md)) |
| `rusqlite` | 0.44.0 | MIT | SQLite access | feature `bundled`; MSRV 1.89; take the current patch at adoption |
| `rusqlite_migration` | 2.9.0 | Apache-2.0 | Schema migrations via `user_version` | MSRV 1.89 |
| `reqwest` | 0.13.5 | MIT OR Apache-2.0 | HTTP client | `default-features=false`; `rustls`-family, `http2`, `gzip`, `stream`, `json`; exact feature set fixed in the spike |
| `rustls` (+ crypto provider `aws-lc-rs` 1.19.0) | 0.23.48 | Apache-2.0 OR ISC OR MIT (`aws-lc-rs`: ISC AND (Apache-2.0 OR ISC)) | TLS | [networking](../architecture/networking.md) |
| `webpki-roots` | 1.0.12 | CDLA-Permissive-2.0 | Bundled Mozilla root certificates | data licence, permissive; accepted by the owner (licence policy updated); add to the `deny.toml` allow-list |
| `tokio` | 1.54.1 | MIT | Async runtime | features `rt-multi-thread`, `time`, `sync`, `fs`, `macros`; no `full` |
| `tokio-util` | 0.7.20 | MIT | `CancellationToken` | |
| `futures-util` | 0.3.34 | MIT OR Apache-2.0 | Stream combinators for downloads | |
| `serde`, `serde_json` | 1.0.230, 1.0.157 | MIT OR Apache-2.0 | (De)serialisation of provider JSON and stored JSON | `derive` |
| `thiserror` | 2.0.21 | MIT OR Apache-2.0 | Error enums | |
| `tracing` | 0.1.44 | MIT | Structured logging | |
| `tracing-subscriber` | 0.3.23 | MIT | Ring-buffer/redaction layers | |
| `image` | 0.25.10 | MIT OR Apache-2.0 | Decode thumbnails for colour analysis | `default-features=false`, `jpeg`, `png`, `webp`; MSRV 1.88 |
| `getrandom` | 0.4.4 | MIT OR Apache-2.0 | OS CSPRNG for the OAuth PKCE verifier and `state` ([ADR-0027](../architecture/decisions/0027-oauth-account-tokens.md)) | already in the lock file through `tempfile`; direct dependency since v0.6.0 |
| `sha2` | 0.11.3 | MIT OR Apache-2.0 | SHA-256 for cache keys and download hashes | 0.11 API differs from 0.10 |
| `md-5` | 0.11.0 | MIT OR Apache-2.0 | MD5 of downloaded files (duplicate hint vs provider `md5_checksum`; not security) | RustCrypto, same `digest` as sha2 |
| `url` | 2.5.9 | MIT OR Apache-2.0 | URL parsing/validation | |

Dev-dependencies (Rust): `axum` 0.8.9 (MIT; in-process and example fixture server), `proptest` 1.12.0
(MIT OR Apache-2.0; state-machine properties), `tempfile` (at adoption), `criterion` or plain timing
tests for benches (at adoption). Not used: `sqlx`, `refinery`, `chrono`, `moka`, `governor`, `palette`,
`rayon`, `kmeans_colors`, `uuid`, `time`, `anyhow` in library code, `async-trait`.

## Android libraries (`android/gradle/libs.versions.toml`)

| Library | Version | Licence | Purpose | Notes |
|---|---|---|---|---|
| `androidx.compose.material3:material3` | 1.5.0 | Apache-2.0 | Material 3 Expressive components and theme | experimental opt-ins contained in `app/theme` |
| Compose `ui`, `foundation`, `animation`, `ui-graphics`, `ui-tooling-preview` | 1.12.1 | Apache-2.0 | Compose runtime UI | tooling and test-manifest are debug-only |
| `androidx.navigation3:navigation3-runtime` / `-ui` | 1.2.2 | Apache-2.0 | Navigation 3 (`NavDisplay`) | |
| `androidx.lifecycle` (runtime-compose, viewmodel-compose, viewmodel-savedstate, process, viewmodel-navigation3) | 2.11.0 | Apache-2.0 | ViewModel, saved state, lifecycle | |
| `androidx.browser` | 1.9.0 | Apache-2.0 | Custom Tabs for OAuth authorization ([ADR-0027](../architecture/decisions/0027-oauth-account-tokens.md)) | used only while a provider's account gate is open |
| `androidx.activity:activity-compose` | 1.13.0 | Apache-2.0 | Activity host, edge-to-edge, back | |
| `androidx.core:core-ktx`, `core-splashscreen` | 1.17.0, 1.2.0 | Apache-2.0 | Core extensions, splash | |
| `io.coil-kt.coil3:coil-compose` | 3.6.3 | Apache-2.0 | Image rendering with the engine-backed fetcher | Coil's own network and disk cache off ([ADR-0026](../architecture/decisions/0026-native-android-frontend.md)) |
| `dev.chrisbanes.haze:haze`, `dev.chrisbanes.haze:haze-blur` | 2.2.0 | Apache-2.0 | Backdrop blur (frosted glass) of controls that float over images: tile favourite button and provider badge, detail top buttons | Real blur on API 31+; API 29-30 fall back to the translucent scrim tint |
| `me.saket.telephoto:zoomable-image-coil3` | 0.19.0 | Apache-2.0 | Zoom, pan and double-tap of the detail viewer with region (sub-sampled) decoding of the cached full-resolution original, so 8K images never decode at full size | Pulls `zoomable-image`, `zoomable`, `sub-sampling-image` and a small annotations artifact (no libraries beyond Coil and Compose already present); about 0.76 MB of AARs before R8. Selected as the latest stable on Maven Central (2026-12-11), compatible with Coil 3 |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.9.0 | Apache-2.0 | Bridge envelopes and `core/model` | |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | 1.10.2 | Apache-2.0 | Coroutines | `kotlinx-coroutines-test` for tests |
| `io.github.bruno0416:fluent-icons` (Fluent System Icons) | 0.1.0, pinned git submodule `external/fluent-icons-compose` (included build) | own code private, licence not yet chosen; icon data MIT, (c) Microsoft (pinned upstream SVGs) | Icon `ImageVector`s | owner's private repository, ADR-0028; MIT licence text in `android/licenses/` ([fluent-icons](../libraries/fluent-icons.md)) |
| Google Sans Flex (font file) | variable | SIL OFL 1.1 | Display, headline, title typography | `android/licenses/GoogleSansFlex-OFL.txt` |
| `io.github.bruno0416:motion` | 0.1.0, pinned git submodule `external/expressive-motion-compose` (included build) | private, licence not yet chosen | Motion helpers | owner's private repository, ADR-0028 ([motion](../libraries/motion.md)) |

The two `io.github.bruno0416` libraries are not fetched from a Maven repository: the submodule
commit recorded in this repository is the version in use, and Gradle substitutes the coordinates
with the included projects. Updating one is an explicit, reviewed submodule bump
([library integration](../architecture/library-integration.md)).

Test libraries: JUnit 4.13.2, AndroidX Test runner 1.7.0 and ext-junit 1.3.0, Espresso 3.7.0,
`compose-ui-test-junit4` (Compose 1.12.1), all Apache-2.0/EPL as published. Not used: Hilt/Koin/Dagger,
Room or any Kotlin SQLite library, Retrofit/OkHttp for providers, a photo-viewer library.

## Replaced Flutter/Dart packages (history, `app/pubspec.yaml`)

Used by the Flutter frontend that the native app replaced ([ADR-0026](../architecture/decisions/0026-native-android-frontend.md)):
`flutter_rust_bridge` 2.13.0 (with `flutter_rust_bridge_codegen`), `morph_expressive` ^1.0.0 and
`material_ui` 1.13.0, `flutter_riverpod` 3.5.0, `go_router` 18.2.0, `flutter_secure_storage` 11.2.0,
`intl` 0.20.3, `url_launcher` 6.3.3, `path_provider` 2.1.6 and the Flutter 3.50.2 / Dart 3.14.2 SDK.
None of them is a dependency of the native app.

## Review log

| Date | Change | By |
|---|---|---|
| 2026-12-10 | Initial planned set from research (no code yet) | architecture session |
| 2026-12-11 | Android section from the version catalog; Flutter/Dart packages moved to history; `jni` replaces the FRB crates (session 04) | documentation engineer |

## Related

[dependency strategy](../architecture/dependency-strategy.md) · [security](../architecture/security.md) · [`.agents/rules/security.md`](../../.agents/rules/security.md) §Supply chain
