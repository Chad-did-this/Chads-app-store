#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
image='system-images;android-35;default;x86_64'
sdkmanager "emulator" "platform-tools" "$image"
echo no | avdmanager create avd --force -n live-reader -k "$image" -d pixel_5
adb start-server
"$ANDROID_HOME/emulator/emulator" -avd live-reader -no-window -no-snapshot \
    -no-boot-anim -no-audio -no-metrics -gpu swiftshader_indirect -memory 2048 \
    -camera-back none -camera-front none > "$RUNNER_TEMP/boot.log" 2>&1 &
pid=$!
trap 'adb -e emu kill >/dev/null 2>&1 || true' EXIT
for i in $(seq 1 120); do
    if ! kill -0 "$pid" 2>/dev/null; then tail -60 "$RUNNER_TEMP/boot.log"; exit 1; fi
    if [[ "$(adb -e shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || :)" == 1 ]]; then break; fi
    sleep 2
done
adb -e install -r build/live-txt-debug.apk
python3 tests/android_smoke.py
