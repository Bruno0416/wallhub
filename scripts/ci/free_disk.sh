#!/usr/bin/env bash
# Free disk space on GitHub-hosted Ubuntu runners before starting an Android emulator.
# (Prism lesson: "Not enough space to create userdata partition"; `disk-size` did not help.)
# Never touches the Android SDK/ NDK in use.
set -uo pipefail

df -h / | tail -n 1
for d in /usr/share/dotnet /usr/local/lib/android/sdk/ndk-bundle /opt/ghc /usr/local/share/boost \
         /usr/local/.ghcup /usr/share/swift /opt/hostedtoolcache/CodeQL /usr/local/share/powershell \
         /usr/local/julia* /opt/microsoft /opt/az; do
  # shellcheck disable=SC2086
  sudo rm -rf $d 2>/dev/null || true
done
sudo docker image prune --all --force >/dev/null 2>&1 || true
avail_kb="$(df --output=avail / | tail -n 1 | tr -d ' ')"
echo "free space after cleanup: $((avail_kb / 1024 / 1024)) GiB"
if [ "$((avail_kb / 1024 / 1024))" -lt 9 ]; then
  echo "::warning::less than 9 GiB free; the emulator may fail to create userdata"
fi
