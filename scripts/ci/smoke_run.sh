#!/usr/bin/env bash
# Emulator smoke test: install the APK, launch it, require a live process and a crash-free logcat.
# Runs INSIDE the emulator-runner script step. Uses only a local fixture server (never a real provider).
# Usage: smoke_run.sh <apk> <application-id> <report-dir>
# Optional env: ANDROID_SERIAL (adb target), SMOKE_SETTLE_SECONDS (default 20), SMOKE_LAUNCH_WAIT_SECONDS (default 25);
# scripts/ci/preflight.sh sets them for a local, already-booted emulator.
# Failure kinds are explicit: boot-timeout | install-failed | launch-failed | process-died | crash-in-logcat.
set -euo pipefail

apk="${1:?apk}"; app_id="${2:?application id}"; report="${3:?report dir}"
mkdir -p "$report"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

fail() { echo "SMOKE FAILURE ($1): $2" | tee "$report/failure.txt"; adb logcat -d > "$report/logcat.txt" 2>&1 || true; adb exec-out screencap -p > "$report/screen.png" 2>/dev/null || true; exit 1; }

# 1. boot + settle (first-boot flakiness: wait for completion, then settle)
adb wait-for-device
for _ in $(seq 1 120); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 2
done
[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] || fail boot-timeout "emulator did not finish booting"
sleep "${SMOKE_SETTLE_SECONDS:-20}"
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb logcat -c

# 2. fixture server on the host, reachable from the emulator as http://10.0.2.2:8765
python3 "$root/scripts/ci/smoke_fixture_server.py" --port 8765 --dir "$root/scripts/ci/fixtures/smoke" &
server_pid=$!
trap 'kill "$server_pid" 2>/dev/null || true' EXIT

# 3. install + launch
adb install -r "$apk" > "$report/install.txt" 2>&1 || fail install-failed "$(tail -n 3 "$report/install.txt")"
adb shell monkey -p "$app_id" -c android.intent.category.LAUNCHER 1 > "$report/launch.txt" 2>&1 \
  || fail launch-failed "monkey could not start $app_id"
sleep "${SMOKE_LAUNCH_WAIT_SECONDS:-25}"

# 4. liveness + crash scan
adb shell pidof "$app_id" > /dev/null 2>&1 || fail process-died "no process for $app_id after launch"
adb logcat -d > "$report/logcat.txt"
if grep -E "FATAL EXCEPTION|ANR in ${app_id}|Process: ${app_id}.*(crash|died)" "$report/logcat.txt" > "$report/crash.txt"; then
  fail crash-in-logcat "$(head -n 3 "$report/crash.txt")"
fi
adb exec-out screencap -p > "$report/screen.png" || true
echo "SMOKE OK: $app_id launched and stayed alive"
