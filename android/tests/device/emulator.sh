#!/usr/bin/env bash
# CI only: installs and starts an emulator without a window, and waits until it is ready.
#
# Usage: ./emulator.sh API_LEVEL
set -euo pipefail
api="$1"
image="system-images;android-$api;default;x86_64"
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
adb="$ANDROID_HOME/platform-tools/adb"

echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm

"$tools/sdkmanager" --install emulator platform-tools "$image" > /dev/null < <(yes 2>/dev/null)
echo no | "$tools/avdmanager" create avd -n test -k "$image" -d pixel --force
nohup "$ANDROID_HOME/emulator/emulator" -avd test -no-window -no-audio -no-boot-anim -no-snapshot \
    -no-metrics -gpu swiftshader_indirect -memory 2048 > emulator.log 2>&1 &

for _ in $(seq 120); do
    if [[ "$("$adb" -e shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then
        "$adb" -e shell input keyevent 82 # leave the lock screen
        exit 0
    fi
    sleep 2
done
echo "error: the emulator did not start" >&2
tail -50 emulator.log >&2
exit 1
