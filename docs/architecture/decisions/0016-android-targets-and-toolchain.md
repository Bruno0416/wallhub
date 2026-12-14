# 0016. Android targets and toolchain

- **Status:** Accepted; amended by [ADR-0026](0026-native-android-frontend.md) (the toolchain is no longer pinned by the Flutter SDK: `compileSdk` 37, `targetSdk` 36, NDK 28.2.13676358 and AGP are pinned in `android/`; `minSdk` 29 and the ABIs are unchanged).
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [android-integration](../android-integration.md), [dependency strategy](../dependency-strategy.md), ADR-0002, NFR-COMPLIANCE-004

## Context

The toolchain is determined by the pinned Flutter 3.50.2 (Dart 3.14.2) read from the local SDK
source on 2026-12-10: template Gradle 9.5.0, AGP 9.3.1, Kotlin Gradle plugin 2.4.20, minSdk 24
(template), compileSdk/targetSdk 36, NDK 28.2.13676358, JDK 17 minimum. Android requirements
(official docs, accessed 2026-12-10): apps targeting Android 15+ must support 16 KB page sizes on
Google Play and, from 2027-02-01, updates that do not cannot be released
(<https://developer.android.com/guide/practices/page-sizes>); new apps and updates must target API
36 from 2026-08-31 (<https://developer.android.com/google/play/requirements/target-sdk>). NDK r28+
builds 16 KB-aligned by default. WallHub is private, so Play rules are followed as a quality bar,
not an obligation. Rust 1.95.0 is installed with `aarch64-linux-android` and `x86_64-linux-android`
targets.

## Decision

| Item | Value |
|---|---|
| Flutter / Dart | 3.50.2 stable / 3.14.2, exact in CI |
| Rust | 1.95.0 via `rust-toolchain.toml`, edition 2024, targets `aarch64-linux-android`, `x86_64-linux-android` |
| JDK | 21 Temurin in CI (Flutter minimum 17) |
| AGP / Gradle / Kotlin | As in the Flutter 3.50.2 template (9.3.1 / 9.5.0 / 2.4.20), verified at app creation |
| NDK | 28.2.13676358, exported as `ANDROID_NDK_HOME` in CI |
| `compileSdk` / `targetSdk` | 36 / 36 |
| `minSdk` | **29** (template default is 24) |
| ABIs (v0.1.0) | `arm64-v8a` and `x86_64`; `armeabi-v7a` excluded initially |
| Page size | 16 KB alignment required and verified statically in CI (`zipalign -c -P 16 4` and `PT_LOAD` alignment >= `0x4000` of every `lib/*/*.so`, the fact `llvm-readelf -l` shows); a 16 KB emulator image is a possible future addition, not a CI gate. Smoke runs on an x86_64 emulator |
| FRB backend | cargokit |
| Panic strategy | `unwind` |

`minSdk` 29 rationale: scoped storage and MediaStore work without any storage permission on every
supported Android version, so there is no legacy `WRITE_EXTERNAL_STORAGE` path (API 26-28) to build,
test or document ([downloads](../downloads.md)); Android 10+ covers the vast majority of active
devices in 2026; adaptive icons and `java.time` are native. The cost is excluding Android 8.x and 9
devices (API 26-28). Decided by the owner/orchestrator on 2026-12-10.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| `minSdk` 24 (template) | Gains almost no users, keeps more legacy paths (legacy storage, adaptive icon fallback, desugaring) |
| `minSdk` 26 | Keeps Android 8-9 but forces the legacy `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) or SAF-only download path for a small share of devices |
| Include `armeabi-v7a` | Extra Rust target, larger APK and build time, 32-bit fading, 16 KB rule does not apply; revisit with real device data |
| Include `x86` (32-bit) | No longer built by the Flutter Gradle plugin |
| FRB native-assets backend | Newer, cargokit stays the default; revisit after 2.13 stabilises |
| `cargo-ndk` driven builds | Not needed with cargokit; extra tool |
| Older NDK (r27 or lower) | Needs manual `-z max-page-size=16384` linker flags for 16 KB support |

## Consequences

- Positive: toolchain follows Flutter's own pins (fewest surprises), 16 KB compliant by default,
  small APK (two ABIs).
- Negative / costs: Android 8 and 9 devices (API 26-28) unsupported; 32-bit ARM devices unsupported until revisited;
  AGP/Gradle versions must be re-verified when the app is created because they come from the
  template, not from this decision.
- Follow-ups: CI alignment check; record the final template versions at app creation; reassess
  `armeabi-v7a` and `minSdk` after the first releases.
