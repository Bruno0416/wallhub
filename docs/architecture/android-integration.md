# Android integration

Everything platform-specific that is not Flutter UI: storage, credentials, links, permissions,
native libraries and build targets. Decisions: [ADR-0016](decisions/0016-android-targets-and-toolchain.md),
[ADR-0009](decisions/0009-credential-storage.md). Planned for v0.1.0.

## 1. Targets and toolchain (summary)

| Item | Value | Source of truth |
|---|---|---|
| `minSdk` | 29 | ADR-0016 |
| `compileSdk` / `targetSdk` | 36 / 36 | ADR-0016; Google Play requires API 36+ for new apps and updates from 2026-08-31 (<https://developer.android.com/google/play/requirements/target-sdk>, accessed 2026-12-10); WallHub is private but follows it |
| ABIs (v0.1.0) | `arm64-v8a`, `x86_64` | ADR-0016 |
| NDK | 28.2.13676358 | Flutter 3.50.2 pin; also exported in CI |
| Page size | 16 KB aligned native libraries | below |

## 2. Native libraries and 16 KB pages

- The only own native library is `libwallhub_bridge.so` (Rust, includes `wallhub_core` and bundled
  SQLite). No other `.so` is allowed without checking its alignment.
- NDK r28+ links 16 KB-aligned by default; AGP at or above 8.5.1 aligns uncompressed `.so` in the
  APK on 16 KB boundaries (Android Developers, "Support 16 KB page sizes",
  <https://developer.android.com/guide/practices/page-sizes>, accessed 2026-12-10; apps targeting
  Android 15 (API 35)+ must support 16 KB pages on 64-bit devices on Google Play, and from
  2027-02-01 updates that do not cannot be released).
- CI verification on the release candidate (static, in `scripts/release/verify_apk.py`): every `PT_LOAD`
  segment of each `lib/*/*.so` is aligned to at least `0x4000`, and `zipalign -c -P 16 4 app.apk` passes.
  A smoke run on a 16 KB emulator image is future work, not a current gate
  ([ADR-0016](decisions/0016-android-targets-and-toolchain.md), [testing strategy](../engineering/testing-strategy.md)).
- ABIs: arm64-v8a (devices) and x86_64 (emulator/CI). armeabi-v7a is excluded initially to cut size
  and build time; revisit with install data. Build with `--target-platform android-arm64,android-x64`
  and matching Rust targets `aarch64-linux-android`, `x86_64-linux-android`.

## 3. Storage

Details in [downloads](downloads.md). Summary: MediaStore `Pictures/WallHub` on API 29+, optional SAF
tree, `IS_PENDING` while writing, no storage permission on API 29+. The Kotlin
`StorageAdapter` lives in `app/android/app/src/main/kotlin/<package>/storage/` and exposes
`commit`, `freeBytes`, `exists`, `pickTree`, `isMetered`, `isBatterySaver` over one `MethodChannel`; Dart wraps it in
`shared/platform/storage_adapter.dart` and hands it to Rust as the `StorageCommitter` callback.
SAF tree URIs are persisted with `takePersistableUriPermission`; the URI is non-secret and stored in
`app_preferences`.

## 4. Credentials

`flutter_secure_storage` (11.x) stores provider API keys using Android Keystore-backed encryption.
Keys are read at startup and on edit, forwarded to Rust in memory and never written elsewhere
([security](security.md)). The package's Android requirements (minimum SDK) are checked when the
dependency is added; minSdk 29 is above the plugin's usual floor but this is verified in the spike.

## 5. Links

`url_launcher` opens provider pages, source URLs and attribution links in the system browser or a
Custom Tab; the app does not embed a WebView. Only `http`/`https` schemes are allowed and the host is
shown before opening ([security](security.md)). Android 11+ package-visibility `<queries>` for
`https` VIEW intents are declared in the manifest.

## 6. Permissions and components

| Item | Decision |
|---|---|
| `INTERNET` | required |
| `ACCESS_NETWORK_STATE` | accepted (normal permission): needed only for the Wi-Fi-only download toggle (FR-DOWNLOAD-014) and the metered-network prefetch rule (NFR-ENERGY-004) |
| `WRITE_EXTERNAL_STORAGE` | never declared (`minSdk` 29, scoped storage) |
| `READ_MEDIA_*`, `MANAGE_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`, location, contacts, camera | not requested |
| Services, WorkManager, broadcast receivers, boot completed | none ([AGENTS.md](../../AGENTS.md) forbids persistent services) |
| Exported components | launcher activity only; no deep links in v0.1.0 |
| Cleartext | disabled in the main manifest; a debug-only `network_security_config` allows `127.0.0.1`/`10.0.2.2` for the fixture server |
| Backup | `allowBackup="false"` plus extraction rules ([security](security.md)) |
| Wallpaper APIs | not used (no WallpaperManager, no live wallpapers); users set wallpapers from the gallery |

## 7. Process lifecycle

The process may be killed in the background at any time. Consequences: downloads in progress become
`failed(interrupted)`; feed sessions vanish and are rebuilt from the query cache; SQLite uses WAL
with `synchronous=NORMAL`, safe against process death ([integrity](../data/integrity.md)). The app
does nothing in the background.

## 8. Build integration

FRB cargokit builds the Rust crate from Gradle for the enabled ABIs using the NDK from the Gradle
project and the `rust-toolchain.toml` toolchain. Known pitfalls are collected in
[troubleshooting](../engineering/troubleshooting.md).

## Related

[repository-layout](repository-layout.md) · [downloads](downloads.md) · [security](security.md)
