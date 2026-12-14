# Troubleshooting

Known toolchain pitfalls and their fixes, collected before the first build so they are avoided
rather than rediscovered. Each entry says whether it is **observed** (seen in the owner's Prism
project CI or in local checks on 2026-12-10) or **anticipated** (follows from documentation, not yet
seen in WallHub). Update this file whenever a real failure is solved.

## Rust and Android build

| Symptom / risk | Cause | Fix | Status |
|---|---|---|---|
| Wrong NDK picked, link errors or missing `libc++` | Runner/dev machine has several NDKs; Cargo/cc prefer `ANDROID_NDK_HOME` over Gradle's `ndkVersion` | Pin NDK `28.2.13676358` (`pinnedNdkVersion` in `android/app/build.gradle.kts`) in Gradle and **export `ANDROID_NDK_HOME`** to that path in CI and docs; verify `source.properties` `Pkg.Revision` after install | observed (Prism run 48462036775) |
| `sdkmanager` step fails although install succeeded | `yes \| sdkmanager` under `set -o pipefail`: `yes` dies of SIGPIPE | Use `sdkmanager ... < <(yes)` and check the exit status explicitly | observed (Prism) |
| `error: toolchain/target not installed` | Targets not added for the pinned toolchain | `rust-toolchain.toml` lists `aarch64-linux-android`, `x86_64-linux-android`; do not rely on global `rustup target add` | anticipated |
| Gradle builds the wrong Rust profile or ignores features | Gradle build type vs Cargo profile mapping | Check the `buildRustDebug` / `buildRustRelease` tasks in `android/app/build.gradle.kts`; verify in the build log which profile ran | anticipated |
| `cc` cannot find the NDK clang for `rusqlite` bundled | Env vars `CC_*`/`AR_*` not set outside the Gradle task | Always build through Gradle (`buildRustDebug`), or set `CC_aarch64_linux_android` to the NDK clang for manual `cargo build --target` | anticipated (research) |
| TLS build errors (`aws-lc-sys` needs cmake/NASM) or `ring` asm failures | reqwest 0.13 default TLS provider is `aws-lc-rs` | Decide in the v0.1.0 spike: keep `aws-lc-rs` and install the required build tools (cmake from the Android SDK), or fall back to `ring` via `rustls-no-provider` + a preconfigured client (ring is stale: last release 2025-03-11); record the result in ADR-0008 | anticipated |
| App crashes on first HTTPS request on Android with JNI/`rustls-platform-verifier` errors | reqwest's default `rustls` feature pulls `rustls-platform-verifier`, which needs a Kotlin component and JNI init on Android (crate docs) | WallHub avoids it: bundled `webpki-roots` with a preconfigured rustls client ([networking](../architecture/networking.md)) | anticipated, avoided by design |
| Panics kill the app instead of surfacing as exceptions | `panic = "abort"` in release profile | Keep `panic = "unwind"` ([rust-core](../architecture/rust-core.md)) | anticipated (research) |
| `Cargo.lock` changes in CI | Missing `--locked` or local unpinned update | CI uses `--locked`; commit lockfile with dependency PRs | anticipated |

## 16 KB page size

| Symptom / risk | Fix |
|---|---|
| Play/Android 15+ warns about unaligned libraries; app fails on 16 KB devices | NDK r28+ aligns by default; verify with `llvm-readelf -l libengine_jni.so \| grep LOAD` (Align `0x4000`) and `zipalign -c -P 16 4 app.apk` (both run by `scripts/release/verify_apk.py`); optionally test on a 16 KB emulator image; a third-party `.so` that is not aligned must be rebuilt or removed ([android-integration](../architecture/android-integration.md)) |
| Alignment check passes on `.so` but APK fails `zipalign` | AGP/zipalign too old or uncompressed `.so` not aligned in the APK: use the pinned AGP (see `libs.versions.toml`) and check `android.packaging` settings (`useLegacyPackaging = false`) |

## JNI bridge and Android dependencies

| Symptom / risk | Cause | Fix | Status |
|---|---|---|---|
| `UnsatisfiedLinkError` for `libengine_jni.so` | Rust library not built or not packaged for the device ABI (`-PskipNative=true` skips Rust) | Build without `skipNative`; check the APK for `lib/<abi>/libengine_jni.so` ([build-and-test](build-and-test.md)) | anticipated |
| `ContractFixturesTest` fails after a Rust change | A bridged Rust type changed and `core/model` was not updated (or fixtures are stale) | `cd rust && UPDATE_FIXTURES=1 cargo test -p engine_jni --test fixtures`, mirror the change in `core/model`, commit both ([rust-integration](../architecture/rust-integration.md#evolving-the-contract)) | by design |
| Every call returns `Unexpected` | `nativeCall` before `nativeInit`, or a panic in the engine | Open the engine first (`AppContainer.engineApi()` does it); check the Rust log | observed (design) |
| `nativeCall` on the main thread freezes the UI | The call blocks until the engine answers | Only call from `Dispatchers.IO` (`NativeEngineClient` does) | by design |
| Async call keeps running after the screen is gone | Missing coroutine cancellation | Launch in `viewModelScope`; cancellation calls `nativeCancel` ([concurrency](../architecture/concurrency.md)) | anticipated |
| Experimental Material 3 API compile error after an upgrade | Expressive APIs change between releases | Opt-ins live in `app/theme` and a few components; adapt them and re-run the theme tests | anticipated |
| Keystore secret unreadable after restore or lock reset | Key invalidated | Expected: the store clears the entry and the UI shows "no key set" ([android-platform](../architecture/android-platform.md#secretstore)) | by design |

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
