#!/usr/bin/env bash
# Build the release APK and place it at <out>/<slug>-<version>.apk (app mode only); slug = [project] name.
# Signing contract (implemented by app/android/app/build.gradle.kts in v0.1.0): when
# ANDROID_KEYSTORE_PATH, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD are set
# the release build type signs with them; otherwise the build is signed with the debug key and is
# NOT distributable (verify_apk.py --allow-debug-cert is then required).
# Usage: build_apk.sh <out-dir> [abis]   (abis: comma list, default arm64-v8a,x86_64 per ADR-0016;
# 32-bit ABIs are intentionally unsupported)
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
out="$(mkdir -p "${1:?usage: build_apk.sh <out-dir> [abis]}" && cd "$1" && pwd)"
abis="${2:-arm64-v8a,x86_64}"

version="$(python3 "$root/scripts/release/version.py" read --pubspec "$root/app/pubspec.yaml" | sed -n 's/^version=//p')"
[ -n "$version" ] || { echo "::error::cannot read version from app/pubspec.yaml"; exit 1; }

platforms=()
IFS=',' read -r -a abi_list <<< "$abis"
for abi in "${abi_list[@]}"; do
  case "$abi" in
    arm64-v8a) platforms+=(android-arm64) ;;
    x86_64) platforms+=(android-x64) ;;
    *) echo "::error::unsupported ABI $abi"; exit 1 ;;
  esac
done
target_platform="$(IFS=','; echo "${platforms[*]}")"

cd "$root/app"
flutter pub get --enforce-lockfile
flutter build apk --release --target-platform "$target_platform"
apk="$out/$(python3 "$root/scripts/release/manifest.py" artifact-name "$version")"
cp build/app/outputs/flutter-apk/app-release.apk "$apk"
echo "built $apk"
