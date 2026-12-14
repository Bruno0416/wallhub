# Build and test (native Android)

How to build, test and validate the native Android app locally. Local validation comes first
([local-first policy](../../.agents/rules/ci-cd.md#local-first-development-and-release-policy)): nothing is pushed
before `scripts/ci/preflight.sh full` is READY on the exact SHA. Versions pinned for CI are in
[development-environment.md](development-environment.md); the migration contracts are in
[session-04-native-migration.md](../project/session-04-native-migration.md).

## Toolchains

| Tool | Version | Where it is pinned |
|---|---|---|
| JDK | 21 (Temurin) | `.github/actions/setup-toolchain/action.yml` (`java-version`), `JAVA_HOME` locally |
| Gradle | 9.6.1 via the wrapper | `android/gradle/wrapper/gradle-wrapper.properties` (never use a system Gradle) |
| Android SDK | platform 37 (`compileSdk 37`, `targetSdk 36`, `minSdk 29`), build-tools 37.0.0 | `android/app/build.gradle.kts`, `setup-toolchain` |
| NDK | 28.2.13676358 | `pinnedNdkVersion` in `android/app/build.gradle.kts`, `setup-toolchain` |
| Rust | 1.95.0 with targets `aarch64-linux-android`, `x86_64-linux-android` | `rust/rust-toolchain.toml` |
| Python | 3.11+ (stdlib only for the CI scripts) | `scripts/requirements-ci.txt` for PyYAML |

One-time setup:

```bash
git clone --recurse-submodules https://github.com/Bruno0416/wallhub.git   # or, in an existing clone:
git submodule update --init --recursive                                    # Fluent Icons + motion libraries
rustup toolchain install 1.95.0 -t aarch64-linux-android -t x86_64-linux-android
sdkmanager "platforms;android-37.0" "build-tools;37.0.0" "ndk;28.2.13676358"
echo "sdk.dir=$HOME/Android/Sdk" > android/local.properties      # ignored by Git; or export ANDROID_HOME
```

The Rust JNI library (`rust/crates/engine_jni`, `libengine_jni.so`) is compiled by the Gradle task `BuildRustTask`
in `android/app/build.gradle.kts` with the pinned NDK linker (no `cargo-ndk`). It is wired to
`merge{Debug,Release}JniLibFolders`, so any APK build compiles it; `-PskipNative=true` skips it for Kotlin-only work.

The Fluent Icons and motion libraries are private repositories pinned as git submodules under
`external/` and added to the build with `includeBuild` (cloning them needs your own GitHub
access). Without initialised submodules the Gradle build fails. Updating or changing a library:
[library integration](../architecture/library-integration.md).

## Daily commands

All Gradle commands run from `android/` with the wrapper.

| Goal | Command |
|---|---|
| Kotlin unit tests only (fast, no Rust) | `./gradlew -PskipNative=true :app:testDebugUnitTest` |
| Library tests (included builds) | `./gradlew -PskipNative=true :fluent-icons-compose:fluent-icons:testDebugUnitTest :expressive-motion-compose:motion:testDebugUnitTest` |
| Debug APK (builds Rust for both ABIs) | `./gradlew :app:assembleDebug` (application id `...wallhub.dev`) |
| Debug APK without Rust | `./gradlew -PskipNative=true :app:assembleDebug` |
| Lint, release variant | `./gradlew -PskipNative=true :app:lintRelease` (the libraries are linted in their own repositories) |
| Instrumented tests (emulator or device) | `./gradlew :app:connectedDebugAndroidTest` |
| Rust checks | `cd rust && cargo fmt --all -- --check && cargo clippy --locked --workspace --all-targets -- -D warnings && cargo test --locked --workspace` |
| Regenerate the JNI contract fixtures after a deliberate Rust model change | `UPDATE_FIXTURES=1 cargo test -p engine_jni --test fixtures` (then mirror the change in Kotlin `core/model`) |
| Fluent icon generator drift (pinned submodule) | `python3 -I external/fluent-icons-compose/scripts/generate.py --check` (downloads the pinned upstream SVGs into the library's ignored `scripts/build/`; add `--offline` once that cache exists) |
| Motion playground and benchmarks | Built in the motion repository (`external/expressive-motion-compose`, `playground/`, `benchmarks/`), not from this Gradle root |

The same checks are packaged as `scripts/ci/run_checks.sh`:

| Scope | Runs |
|---|---|
| `kotlin` | submodule pins, `:app:testDebugUnitTest`, `:fluent-icons-compose:fluent-icons:testDebugUnitTest`, `:expressive-motion-compose:motion:testDebugUnitTest` (all with `-PskipNative=true`) |
| `rust` | `cargo fmt --check`, `clippy -D warnings`, `cargo test --locked --workspace` (includes the golden fixtures drift test) |
| `libraries` | submodule pins (initialised, at the recorded commit, no local edits), then the icon generator `--check` from the submodule (replaces the former `codegen` scope) |
| `android-lint` | `:app:lintRelease` only |

The golden fixtures (`rust/crates/engine_jni/tests/fixtures/`) are written by a Rust test and decoded by a Kotlin unit
test: a Rust field change that is not mirrored in Kotlin fails the Kotlin test, a stale fixture fails the Rust test.

## Validation APK (owner installs it on a device)

```bash
bash scripts/ci/build_apk.sh --review            # -> build/deliverables/v<version>/validation/
```

Runs `./gradlew -Preview=true :app:assembleRelease`: application id `io.github.bruno0416.wallhub.review`, the clean
version name of `project.toml` (`0.7.0`, no suffix since v0.7.0), debug-key signature (the same certificate as every
earlier review build, so it installs over them with `adb install -r`), production keys in the environment ignored, no
test tools (`DEVIANTART_ACCOUNT_TESTING` is always false in release builds). It then verifies the APK with
`scripts/release/verify_apk.py` and writes:

| File | Content |
|---|---|
| `app-<version>.apk` | the validation build |
| `SHA256SUMS` | checksum of the APK |
| `build-manifest.json` | version, versionCode, applicationId, signing type (`debug-key review (not distributable)`), ABIs, signer cert SHA-256, commit, `workingTree` clean/dirty, build time, toolchain versions, APK size and SHA-256 |

`build/` is ignored by Git. A validation APK is never attached to a release.

## Unsigned production APK

```bash
bash scripts/ci/build_apk.sh --unsigned          # -> build/deliverables/v<version>/release/app-<version>-unsigned.apk
```

Runs `./gradlew -Punsigned=true :app:assembleRelease`: the production variant (application id
`io.github.bruno0416.wallhub`, minified and resource-shrunk, not debuggable) with **no** signature. It is the input of a
future signing step with the production key; it cannot be installed as is. To check that it starts, sign a scratch copy
with the debug key (`apksigner sign --ks ~/.android/debug.keystore …`) and install that copy on an emulator only; the
production application id never goes on the owner's phone from a debug-signed copy. `-Preview=true` and
`-Punsigned=true` exclude each other.

## Verification and production build

`bash scripts/ci/build_apk.sh <out-dir>` builds `:app:assembleRelease` and copies it to `<out-dir>/<slug>-<version>.apk`.
With `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` set it is signed
with the production key (CI only, see [release signing](../release/android-signing.md)); otherwise it is debug-signed.

`python3 scripts/release/verify_apk.py <apk> --package <id> --version-name <v> --version-code <n> --abis arm64-v8a,x86_64`
checks, with the SDK build-tools: `apksigner verify` (one signer, scheme v2/v3, debug certificate rejected unless
`--allow-debug-cert`), `aapt2 dump badging` (applicationId, versionName, versionCode), the exact ABI set,
`lib/<abi>/libengine_jni.so` for every ABI, `zipalign -c -P 16 4` and the ELF `PT_LOAD` alignment of every `.so` (at
least `0x4000`, i.e. 16 KB pages; parsed in Python, the same value `llvm-readelf -l` prints).

## Preflight

```bash
scripts/ci/preflight.sh            # daily: change-relevant checks (git, env, rust, Gradle unit tests, validators, infra)
scripts/ci/preflight.sh full       # before pushing a candidate: + library pins, lint, build, verify, manifest, smoke, release metadata
scripts/ci/preflight.sh --list
```

Environment step: JDK major, Gradle wrapper present, Android SDK, pinned NDK, build-tools, Rust version and Android
targets, actionlint/shellcheck, emulator (full mode). Details: [local-validation.md](../release/local-validation.md).

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| `NDK not found at ... (missing .../toolchains/llvm/prebuilt/linux-x86_64/bin)` | The pinned NDK is not installed: `sdkmanager "ndk;28.2.13676358"`. `ANDROID_NDK_HOME` overrides the default `$sdk/ndk/<pinned>`; it must point at the pinned version. |
| `Set sdk.dir in android/local.properties or ANDROID_HOME.` | Create `android/local.properties` (ignored by Git) or export `ANDROID_HOME`. |
| `can't find crate for core` / `target may not be installed` | `rustup target add aarch64-linux-android x86_64-linux-android` for the toolchain in `rust/rust-toolchain.toml`. |
| `Timeout waiting to lock build / Gradle ... is waiting` | Another Gradle build (another terminal, agent or IDE sync) holds the lock on the same project. Wait; do not delete `.gradle/` while it runs. `./gradlew --stop` stops only your daemons. Stale `*.lock` files in `android/.gradle` are safe to delete only when no Gradle process runs (`pgrep -fa gradle`). |
| Build is slow or out of memory | `org.gradle.jvmargs=-Xmx4096m` in `android/gradle.properties`; close other daemons (`./gradlew --stop`). Use `-PskipNative=true` for Kotlin-only iterations. |
| Instrumented tests fail on an API 37 emulator with an Espresso/`InputManager` error | API 37 needs Espresso 3.7 or newer; keep `androidx-test-espresso-core` at 3.7+ in `android/gradle/libs.versions.toml`. |
| `zipalign -c -P 16` or the verifier reports an unaligned library | The `.so` was linked without 16 KB pages. `BuildRustTask` passes `-Wl,-z,max-page-size=16384`; do not set `packaging.jniLibs.useLegacyPackaging = true` (compressed libraries cannot be page-aligned). Check with `llvm-readelf -lW lib/arm64-v8a/libengine_jni.so | grep LOAD` (Align must be `0x4000` or more). |
| Testing 16 KB behaviour on a device | Use the API 37 `google_apis_playstore_ps16k` system image (16 KB page size emulator). |
| `UnsatisfiedLinkError: libengine_jni.so` in an instrumented test | The APK was built with `-PskipNative=true`; rebuild without it. |
| `verify_apk.py` BLOCKED: tool not found | Set `ANDROID_HOME` so `build-tools/<version>/{apksigner,aapt2,zipalign}` are found, or pass `--build-tools`. |
| Preflight says `/tmp` or `build/` is low on disk | `scripts/maintenance/clean-build-artifacts.sh` (dry run, then `--apply`); see [disk maintenance](disk-maintenance.md). Leave `CARGO_TARGET_DIR` unset. |
