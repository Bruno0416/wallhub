# Troubleshooting

Known toolchain pitfalls and their fixes, collected before the first build so they are avoided
rather than rediscovered. Each entry says whether it is **observed** (seen in the owner's Prism
project CI or in local checks on 2026-12-10) or **anticipated** (follows from documentation, not yet
seen in WallHub). Update this file whenever a real failure is solved.

## Rust and Android build

| Symptom / risk | Cause | Fix | Status |
|---|---|---|---|
| Wrong NDK picked, link errors or missing `libc++` | Runner/dev machine has several NDKs; Cargo/cc prefer `ANDROID_NDK_HOME` over Gradle's `ndkVersion` | Pin NDK `28.2.13676358` (Flutter 3.50.2 default) in Gradle and **export `ANDROID_NDK_HOME`** to that path in CI and docs; verify `source.properties` `Pkg.Revision` after install | observed (Prism run 48462036775) |
| `sdkmanager` step fails although install succeeded | `yes \| sdkmanager` under `set -o pipefail`: `yes` dies of SIGPIPE | Use `sdkmanager ... < <(yes)` and check the exit status explicitly | observed (Prism) |
| `error: toolchain/target not installed` | Targets not added for the pinned toolchain | `rust-toolchain.toml` lists `aarch64-linux-android`, `x86_64-linux-android`; do not rely on global `rustup target add` | anticipated |
| Cargokit builds the wrong profile or ignores features | Gradle build type vs Cargo profile mapping | Check `app/rust_builder` glue and `cargokit_options.yaml`; verify with `cargo metadata`/build log which profile ran | anticipated |
| `cc` cannot find the NDK clang for `rusqlite` bundled | Env vars `CC_*`/`AR_*` not set outside Cargokit | Always build through Cargokit/Gradle, or set `CC_aarch64_linux_android` to the NDK clang for manual `cargo build --target` | anticipated (research) |
| TLS build errors (`aws-lc-sys` needs cmake/NASM) or `ring` asm failures | reqwest 0.13 default TLS provider is `aws-lc-rs` | Decide in the v0.1.0 spike: keep `aws-lc-rs` and install the required build tools (cmake from the Android SDK), or fall back to `ring` via `rustls-no-provider` + a preconfigured client (ring is stale: last release 2025-03-11); record the result in ADR-0008 | anticipated |
| App crashes on first HTTPS request on Android with JNI/`rustls-platform-verifier` errors | reqwest's default `rustls` feature pulls `rustls-platform-verifier`, which needs a Kotlin component and JNI init on Android (crate docs) | WallHub avoids it: bundled `webpki-roots` with a preconfigured rustls client ([networking](../architecture/networking.md)) | anticipated, avoided by design |
| Panics kill the app instead of surfacing as exceptions | `panic = "abort"` in release profile | Keep `panic = "unwind"` ([rust-core](../architecture/rust-core.md)) | anticipated (research) |
| `Cargo.lock` changes in CI | Missing `--locked` or local unpinned update | CI uses `--locked`; commit lockfile with dependency PRs | anticipated |

## 16 KB page size

| Symptom / risk | Fix |
|---|---|
| Play/Android 15+ warns about unaligned libraries; app fails on 16 KB devices | NDK r28+ aligns by default; verify with `llvm-readelf -l libwallhub_bridge.so \| grep LOAD` (Align `0x4000`) and `zipalign -c -P 16 4 app.apk` (both run by `scripts/release/verify_apk.py`); optionally test on a 16 KB emulator image; a third-party `.so` that is not aligned must be rebuilt or removed ([android-integration](../architecture/android-integration.md)) |
| Alignment check passes on `.so` but APK fails `zipalign` | AGP/zipalign too old or uncompressed `.so` not aligned in the APK: use the Flutter 3.50.2 template AGP (9.3.1) and check `android.packaging` settings |

## Flutter Rust Bridge

| Symptom / risk | Cause | Fix | Status |
|---|---|---|---|
| Runtime error "content hash mismatch" / API mismatch at startup | Dart package, Rust crate and codegen differ in version or generated code is stale | The triplet is pinned to 2.13.0 and CI compares versions; regenerate with `flutter_rust_bridge_codegen generate` and commit ([flutter-rust-bridge](../architecture/flutter-rust-bridge.md#1-version-lock)) | anticipated |
| Codegen fails with libclang / ffigen errors | Missing LLVM/libclang on the machine/runner | Install libclang as in FRB's ffigen troubleshooting page; set `LIBCLANG_PATH`/`CPATH` if needed | anticipated (research) |
| CI diff after `generate` although nothing changed | Different codegen version, `dart format` differences or OS-dependent ordering | Use the pinned codegen, run Dart formatting as codegen does, regenerate on the CI image and commit the result | anticipated |
| Hot restart leaves stale Rust state | Core initialised once per process | `init_core` is idempotent for equal config; do a full restart when the Rust code changed | anticipated |
| Async call never returns after Dart disposal | Missing cancellation hooks | Always cancel jobs on provider dispose ([concurrency](../architecture/concurrency.md)) | anticipated |

## Flutter and dependencies

| Symptom / risk | Fix |
|---|---|
| `morph_expressive` needs `material_ui`; imports of `package:flutter/material.dart` vs `material_ui` clash | Early spike (M0/M2) building a screen with Morph, `go_router`, `flutter_localizations` and `flutter_secure_storage` together; record import conventions in the design-system rules ([dependency-strategy](../architecture/dependency-strategy.md)) |
| Shaders missing in release builds | Verify Morph shader bundling on a release APK (Impeller) in the spike |
| `flutter pub get` changes `pubspec.lock` in CI | Use `--enforce-lockfile`; update locks only in dependency PRs |
| `flutter_secure_storage` fails on Android | Check its minimum SDK and Keystore requirements when adding it; test on emulator API 29 and 35 |

## Emulator smoke lessons

From the five failed Prism CI runs (documented in the project research notes, 2026-12-10); apply them
from the first WallHub smoke test:

1. **Disk**: the emulator needs about 9 GiB free; GitHub runners start near the limit. Remove unused
   toolchains (.NET, Swift, GHC, Boost, Chromium, Julia, Azure CLI, CodeQL, toolcache, unused
   Android NDKs, Docker images) before creating the AVD and log free space. `disk-size: 2G` did
   **not** fix "Not enough space to create userdata partition"; the action then misreported it as a
   boot timeout, so read the emulator log for the real cause.
2. **Hardware profile**: an AVD without a profile is 320x640 and hides content below the fold.
   Use `profile: pixel_6` (validated against `avdmanager list device -c`) and scroll-to-element
   loops.
3. **Input**: `adb shell input text` drops characters on a freshly booted emulator. Wait for
   `sys.boot_completed` and a settle period, type in short chunks, verify the field contents via
   `uiautomator dump`, retry up to 3 times. Prefer driving the app through `integration_test` and
   semantics identifiers over raw `adb` input; keep `adb` only for install/launch/logcat/screenshots.
4. **Selectors**: do not depend on literal localised strings; force the locale or use identifiers.
5. **Validate fixes before claiming them**: never mark a CI fix done without a green run; add a local
   reproducer script that runs the workflow steps in a clean copy.
6. **Release path**: exercise publish with a dry run/prerelease before relying on it; smoke runs on
   the exact artifact that will be released, not only on candidate builds.
7. **Evidence**: upload screenshots, UI dump and logcat crash buffer on failure; assert the crash
   buffer is empty on success.
8. **Workflows on the default branch**: CI definitions must exist on `main` as well as `candidate`.

## When something new fails

Follow [`.agents/rules/general.md`](../../.agents/rules/general.md) §Error recovery: read the full
error, find the root cause, fix, re-run, record it here (symptom, cause, fix, how it was verified).

## Related

[testing-strategy](testing-strategy.md) · [android-integration](../architecture/android-integration.md) · [dependency-strategy](../architecture/dependency-strategy.md)
