# Dependency registry

Approved and planned dependencies of WallHub with version, licence and purpose, as required by
[`.agents/rules/general.md`](../../.agents/rules/general.md) §Dependencies and licences. Selection
policy, pinning, rejected alternatives and special cases: [dependency strategy](../architecture/dependency-strategy.md).

Status: **planned for v0.1.0** (no manifest exists yet). Versions are the latest stable at research
time (crates.io API and pub.dev API, **2026-12-10**); the lockfile is the real pin once `cargo add` /
`flutter pub add` run, and this table is updated in the same PR. "At adoption" means the version
was not fixed by the research and is resolved then (never invented here).

## Toolchain

| Tool | Version | Licence | Notes |
|---|---|---|---|
| Rust | 1.95.0 (`rust-toolchain.toml`), edition 2024 | MIT/Apache-2.0 | targets `aarch64-linux-android`, `x86_64-linux-android` |
| Flutter / Dart | 3.50.2 stable / 3.14.2 | BSD-3-Clause | exact in CI |
| JDK | 21 Temurin (CI); Flutter minimum 17 | GPL-2.0 with Classpath exception (build tool only) | not shipped |
| Android NDK | 28.2.13676358 | NDK licence | not shipped; compiler toolchain |
| AGP / Gradle / Kotlin | 9.3.1 / 9.5.0 / 2.4.20 from the Flutter 3.50.2 template (verify at app creation) | Apache-2.0 | build tools |
| `flutter_rust_bridge_codegen` | 2.13.0 (equals the runtime crates) | MIT | `cargo install --locked --version 2.13.0` |
| `cargo-deny` | 0.22.3 | MIT OR Apache-2.0 | licences/advisories/bans, CI |
| `cargo-audit` | at adoption | MIT OR Apache-2.0 | advisories |

## Rust crates (`wallhub_core`, `wallhub_bridge`)

| Crate | Version | Licence | Purpose | Notes / features |
|---|---|---|---|---|
| `flutter_rust_bridge` | 2.13.0 | MIT | Bridge runtime (bridge crate only) | exact; with `_macros` |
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
| `sha2` | 0.11.3 | MIT OR Apache-2.0 | SHA-256 for cache keys and download hashes | 0.11 API differs from 0.10 |
| `url` | 2.5.9 | MIT OR Apache-2.0 | URL parsing/validation | |
| Vendored Huegen slice | `huegen@6911b80` | MIT, (c) 2026 Bruno0416 | Colour maths, quantiser, scoring, theme mode | in-tree under `colors/vendored/`; listed in `THIRD_PARTY.md` ([color-engine](../architecture/color-engine.md)) |

Dev-dependencies (Rust): `axum` 0.8.9 (MIT; in-process and example fixture server), `proptest` 1.12.0
(MIT OR Apache-2.0; state-machine properties), `tempfile` (at adoption), `criterion` or plain timing
tests for benches (at adoption). Not used: `sqlx`, `refinery`, `chrono`, `moka`, `governor`, `palette`,
`rayon`, `kmeans_colors`, `uuid`, `time`, `anyhow` in library code, `async-trait`.

## Dart/Flutter packages (`app/pubspec.yaml`)

| Package | Version | Licence | Purpose | Notes |
|---|---|---|---|---|
| `flutter_rust_bridge` | 2.13.0 | MIT | Generated bridge runtime | exact, equals the Rust crate |
| `morph_expressive` | ^1.0.0 | MIT | Design system (owner's package, pub.dev) | requires `material_ui`; keep LICENSE/NOTICE ([ADR-0015](../architecture/decisions/0015-morph-expressive-distribution.md)) |
| `material_ui` | 1.13.0 (Morph requires ^1.6.0) | BSD-3-Clause | Material components used by Morph | spike early |
| `flutter_riverpod` | 3.5.0 | MIT | State management, hand-written providers | no `riverpod_generator`; no hand-written `build_runner`/`freezed` code (FRB-generated code may need them, verify in M2 spike, see [flutter-rust-bridge.md](../architecture/flutter-rust-bridge.md)) |
| `go_router` | 18.2.0 | BSD-3-Clause | Navigation | |
| `flutter_secure_storage` | 11.2.0 | BSD-3-Clause | Keystore-backed credential storage | |
| `intl` | 0.20.3 | BSD-3-Clause | Localisation formatting (gen-l10n) | with SDK `flutter_localizations` |
| `url_launcher` | 6.3.3 | BSD-3-Clause | Open links in browser/Custom Tab | |
| `path_provider` | 2.1.6 | BSD-3-Clause | Data/cache directories passed to Rust | |
| `flutter`, `flutter_test`, `flutter_localizations`, `integration_test` | SDK | BSD-3-Clause | Framework and tests | |

Lint package: chosen by the Flutter rules (`flutter_lints` 6.0.0 or `very_good_analysis` 11.1.0 were
the candidates found); recorded here when decided. Not used: `cached_network_image`, `photo_view`,
`sqflite`/`drift`/`sqlite3`, `dio`/`http` for providers, `bloc`, `signals`, and `freezed` in hand-written code (see above).

## Review log

| Date | Change | By |
|---|---|---|
| 2026-12-10 | Initial planned set from research (no code yet) | architecture session |

## Related

[dependency strategy](../architecture/dependency-strategy.md) · [security](../architecture/security.md) · [`.agents/rules/security.md`](../../.agents/rules/security.md) §Supply chain
