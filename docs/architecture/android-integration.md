# Android integration

Everything platform-specific around the Kotlin UI: build targets, native libraries, storage,
credentials, links, permissions and lifecycle. Decisions:
[ADR-0016](decisions/0016-android-targets-and-toolchain.md),
[ADR-0009](decisions/0009-credential-storage.md),
[ADR-0026](decisions/0026-native-android-frontend.md). Adapter behaviour in detail:
[android-platform](android-platform.md).

## 1. Targets and toolchain (summary)

| Item | Value | Source of truth |
|---|---|---|
| `minSdk` | 29 | `android/app/build.gradle.kts`, ADR-0016 |
| `compileSdk` / `targetSdk` | 37 / 36 | `android/app/build.gradle.kts`; Google Play requires API 36+ for new apps and updates from 2026-08-31 (<https://developer.android.com/google/play/requirements/target-sdk>, accessed 2026-12-10); WallHub is private but follows it |
| ABIs | `arm64-v8a`, `x86_64` | `rustAbis` in `android/app/build.gradle.kts` |
| NDK | 28.2.13676358 | `pinnedNdkVersion` in `android/app/build.gradle.kts` |
| Page size | 16 KB aligned native libraries | below |
| Versions of AGP, Kotlin, Compose, Material 3, Navigation 3, Coil | pinned | `android/gradle/libs.versions.toml` |

## 2. Native libraries and 16 KB pages

- The only own native library is `libengine_jni.so` (Rust: `engine_jni` plus `engine` and bundled
  SQLite). `:app` builds it for each ABI with the pinned NDK through its `buildRustDebug` /
  `buildRustRelease` tasks (`-PskipNative=true` skips Rust for UI-only iteration and unit tests).
  No other `.so` is allowed without checking its alignment.
- The Rust link step passes `-Wl,-z,max-page-size=16384`; NDK r28+ aligns to 16 KB by default and
  AGP aligns uncompressed `.so` files in the APK (Android Developers, "Support 16 KB page sizes",
  <https://developer.android.com/guide/practices/page-sizes>, accessed 2026-12-10; apps targeting
  Android 15 (API 35)+ must support 16 KB pages on 64-bit devices on Google Play, and from
  2027-02-01 updates that do not cannot be released).
- Release verification (static, `scripts/release/verify_apk.py`): the APK alignment and ELF segment
  checks described in [release docs](../release/release-process.md). A smoke run on a 16 KB
  emulator image is future work ([testing strategy](../engineering/testing-strategy.md)).
- ABIs: `arm64-v8a` (devices) and `x86_64` (emulator). `armeabi-v7a` is excluded initially to cut
  size and build time; revisit with install data.

## 3. Storage

Details in [downloads](downloads.md) and [android-platform](android-platform.md). Summary:
finished downloads are published by `AndroidMediaStorePublisher` into MediaStore `Images` with
`RELATIVE_PATH = Pictures/<product folder>` (folder name from `BuildConfig.PRODUCT_NAME`),
`IS_PENDING = 1` while writing, no storage permission on API 29+. Engine data lives in
`context.filesDir` (SQLite library) and `context.cacheDir` (image cache, temporary download files).
A user-chosen Storage Access Framework folder is not implemented in the native app.

## 4. Credentials

`KeystoreSecretStore` keeps provider API keys encrypted with an AES-256-GCM key in Android Keystore
(records in private SharedPreferences, provider id bound as AAD). Keys are read when the engine
starts and on edit, forwarded to Rust in memory (`set_credential`) and never written elsewhere
([security](security.md)). A best-effort import of the secrets stored by the former Flutter app
runs on first read ([android-platform](android-platform.md#flutter-secret-migration-outcome-implemented-best-effort)).

## 5. Links

`ExternalLinks.open(url)` opens provider pages and attribution links in the system browser through
an `ACTION_VIEW` intent; the app does not embed a WebView. Only absolute `http`/`https` URLs with a
host are accepted ([security](security.md)).

## 6. Permissions and components

| Item | Decision |
|---|---|
| `INTERNET` | required |
| `ACCESS_NETWORK_STATE` | accepted (normal permission): connectivity state for offline messaging ([ConnectivityMonitor](android-platform.md#connectivitymonitor)) |
| `WRITE_EXTERNAL_STORAGE` | never declared (`minSdk` 29, scoped storage) |
| `READ_MEDIA_*`, `MANAGE_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`, location, contacts, camera | not requested |
| Services, WorkManager, broadcast receivers, boot completed | none ([AGENTS.md](../../AGENTS.md) forbids persistent services) |
| Exported components | launcher activity only; no deep links in v0.1.0 |
| Cleartext | not allowed (target SDK 36 default) |
| Backup | `allowBackup="false"` plus `data_extraction_rules` that exclude every domain ([security](security.md)) |
| Back navigation | `enableOnBackInvokedCallback="true"` (predictive back) |
| Wallpaper APIs | not used (no WallpaperManager, no live wallpapers); users set wallpapers from the gallery |

## 7. Process lifecycle

The process may be killed in the background at any time. Consequences: downloads in progress become
`failed(interrupted)`, and verified files waiting for a gallery commit are published at the next
start (`DownloadCommitter` recovery); feed sessions vanish and are rebuilt from the query cache;
SQLite uses WAL with `synchronous=NORMAL`, safe against process death
([integrity](../data/integrity.md)). The app does nothing in the background.

## 8. Build integration

Gradle builds the Rust library for the enabled ABIs with the NDK from the Gradle project and the
`rust-toolchain.toml` toolchain. Commands and pitfalls:
[build-and-test](../engineering/build-and-test.md),
[troubleshooting](../engineering/troubleshooting.md).

## Related

[repository-layout](repository-layout.md) · [downloads](downloads.md) · [security](security.md) ·
[android-app](android-app.md)
