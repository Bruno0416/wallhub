#!/usr/bin/env bash
# Build the native Android release APK with Gradle (android/, :app:assembleRelease) and the Rust JNI library.
#
#   build_apk.sh <out-dir> [abis]
#       Verification / production build, placed at <out-dir>/<slug>-<version>.apk ([project] name = slug).
#       Signing contract (android/app/build.gradle.kts): when ANDROID_KEYSTORE_PATH, ANDROID_KEYSTORE_PASSWORD,
#       ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD are all set the build is signed with the production key;
#       otherwise it is signed with the debug key and is NOT distributable (verify_apk.py --allow-debug-cert).
#       abis: must be the shipped set arm64-v8a,x86_64 (ADR-0016; the Gradle build fixes it, 32-bit is unsupported).
#
#   build_apk.sh --unsigned [out-dir]
#       Production release (applicationId without suffix, minified, not debuggable) with no signature
#       (`-Punsigned=true`), placed at <out-dir>/app-<version>-unsigned.apk. Default out-dir is
#       build/deliverables/v<version>/release. Not installable until a signing step signs it; never signed
#       with the debug key, never with a production key from the environment.
#
#   build_apk.sh --review [out-dir]
#       Owner validation build (`-Preview=true`: applicationId suffix .review and debug-key signature, never
#       signed with a production key even if the variables are set; otherwise a production release: clean
#       versionName, no test tools). Default out-dir is build/deliverables/v<version>/validation and receives:
#       app-<version>.apk, SHA256SUMS, build-manifest.json. The APK is verified (scripts/release/verify_apk.py)
#       before the manifest is written.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
shipped_abis="arm64-v8a,x86_64"
mode="release"
if [ "${1:-}" = "--review" ]; then mode="review"; shift; fi
if [ "${1:-}" = "--unsigned" ]; then mode="unsigned"; shift; fi

version="$(python3 "$root/scripts/release/version.py" read --project "$root/project.toml" | sed -n 's/^version=//p')"
code="$(python3 "$root/scripts/release/version.py" read --project "$root/project.toml" | sed -n 's/^version_code=//p')"
app_id="$(python3 "$root/scripts/ci/project_info.py" android.application_id)"
[ -n "$version" ] && [ -n "$code" ] || { echo "::error::cannot read version from project.toml [android]"; exit 1; }

if [ "$mode" = "review" ]; then
  out_arg="${1:-$root/build/deliverables/v$version/validation}"
  abis="$shipped_abis"
elif [ "$mode" = "unsigned" ]; then
  out_arg="${1:-$root/build/deliverables/v$version/release}"
  abis="$shipped_abis"
else
  out_arg="${1:?usage: build_apk.sh <out-dir> [abis] | build_apk.sh --review [out-dir]}"
  abis="${2:-$shipped_abis}"
fi
mkdir -p "$out_arg"
out="$(cd "$out_arg" && pwd)"
[ "$abis" = "$shipped_abis" ] || { echo "::error::ABIs are fixed to $shipped_abis by android/app/build.gradle.kts (requested: $abis)"; exit 1; }

gradle_args=(--warning-mode=all)
[ "${CI:-}" = "true" ] && gradle_args+=(--no-daemon)
if [ "$mode" = "review" ]; then
  # A production key in the environment must never sign a review build (the Gradle build also ignores it).
  unset ANDROID_KEYSTORE_PATH ANDROID_KEYSTORE_PASSWORD ANDROID_KEY_ALIAS ANDROID_KEY_PASSWORD ANDROID_KEYSTORE_BASE64
  gradle_args+=(-Preview=true)
fi
if [ "$mode" = "unsigned" ]; then
  unset ANDROID_KEYSTORE_PATH ANDROID_KEYSTORE_PASSWORD ANDROID_KEY_ALIAS ANDROID_KEY_PASSWORD ANDROID_KEYSTORE_BASE64
  gradle_args+=(-Punsigned=true)
fi

(cd "$root/android" && ./gradlew "${gradle_args[@]}" :app:assembleRelease)
built="$root/android/app/build/outputs/apk/release/app-release.apk"
if [ "$mode" = "unsigned" ]; then
  built="$root/android/app/build/outputs/apk/release/app-release-unsigned.apk"
  [ -f "$built" ] || { echo "::error::Gradle did not produce $built"; exit 1; }
  apk="$out/app-$version-unsigned.apk"
  cp "$built" "$apk"
  echo "built $apk (unsigned production build: sign before installing or distributing)"
  exit 0
fi
[ -f "$built" ] || { echo "::error::Gradle did not produce $built"; exit 1; }

if [ "$mode" = "release" ]; then
  apk="$out/$(python3 "$root/scripts/release/manifest.py" artifact-name "$version")"
  cp "$built" "$apk"
  echo "built $apk"
  exit 0
fi

# --- review deliverables ---------------------------------------------------------------------------------
apk_name="app-$version.apk"
apk="$out/$apk_name"
rm -f "$out/SHA256SUMS" "$out/build-manifest.json" "$out/verify-facts.json"
cp "$built" "$apk"

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$sdk" ] && [ -f "$root/android/local.properties" ]; then
  sdk="$(sed -n 's/^sdk\.dir=//p' "$root/android/local.properties")"
fi
build_tools=""
if [ -n "$sdk" ] && [ -d "$sdk/build-tools" ]; then
  build_tools="$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
fi
min_sdk="$(sed -n 's/^ *minSdk *= *\([0-9]*\).*/\1/p' "$root/android/app/build.gradle.kts" | head -n 1)"
target_sdk="$(sed -n 's/^ *targetSdk *= *\([0-9]*\).*/\1/p' "$root/android/app/build.gradle.kts" | head -n 1)"
verify_args=("$apk" --package "$app_id.review" --version-name "$version" --version-code "$code"
             --abis "$abis" --allow-debug-cert --json-out "$out/verify-facts.json")
[ -z "$min_sdk" ] || verify_args+=(--min-sdk "$min_sdk")
[ -z "$target_sdk" ] || verify_args+=(--target-sdk "$target_sdk")
[ -z "$build_tools" ] || verify_args+=(--build-tools "$build_tools")
python3 "$root/scripts/release/verify_apk.py" "${verify_args[@]}" >/dev/null

gradle_v="$(sed -n 's/^distributionUrl=.*gradle-\(.*\)-bin\.zip/\1/p' "$root/android/gradle/wrapper/gradle-wrapper.properties")"
ndk_v="$(sed -n 's/.*pinnedNdkVersion *= *"\([^"]*\)".*/\1/p' "$root/android/app/build.gradle.kts" | head -n 1)"
java_v="$(java -version 2>&1 | sed -n '1s/.*"\(.*\)".*/\1/p')"
rust_v="$(cd "$root/rust" && rustc --version | cut -d' ' -f2)"
tree_state="clean"
[ -z "$(git -C "$root" status --porcelain --untracked-files=no)" ] || tree_state="dirty"
python3 "$root/scripts/release/review_manifest.py" write --dir "$out" --apk "$apk_name" \
  --facts "$out/verify-facts.json" --version "$version" --version-code "$code" \
  --application-id "$app_id.review" --commit "$(git -C "$root" rev-parse HEAD)" --tree-state "$tree_state" \
  --toolchain "gradle=$gradle_v" --toolchain "jdk=$java_v" --toolchain "rust=$rust_v" --toolchain "ndk=$ndk_v" \
  --toolchain "build-tools=$(basename "${build_tools:-unknown}")"
rm -f "$out/verify-facts.json"
echo "built $apk (debug-key validation build, NOT distributable)"
