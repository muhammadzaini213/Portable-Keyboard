#!/usr/bin/env bash
# Types with the keyboard on the one connected emulator and saves screenshots.
#
# Usage: ./run.sh KEYBOARD.apk TEST.apk OUTPUT_DIR
#
# Emulators only: it changes the current keyboard.
set -euo pipefail
adb="${ADB:-$ANDROID_HOME/platform-tools/adb} -e"
IME=id.portablekeyboard.app/.KeyboardService
TEST=id.portablekeyboard.test
out="$3"
mkdir -p "$out"

$adb install -r "$1"
$adb install -r "$2"
# Emulators have a hardware keyboard; show ours anyway.
$adb shell settings put secure show_ime_with_hard_keyboard 1

# The setup screen before and after, without touching anything.
setup() {
    $adb shell am start -W -n id.portablekeyboard.app/.SetupActivity > /dev/null
    sleep 2
    $adb exec-out screencap -p > "$out/setup-$1.png"
    # Not /sdcard: an emulator does not always have one.
    $adb shell uiautomator dump /data/local/tmp/setup.xml
    $adb shell cat /data/local/tmp/setup.xml > "$out/setup-$1.xml"
    grep -q 'Portable Keyboard' "$out/setup-$1.xml" || { echo "FAIL  setup screen '$1' could not be read"; exit 1; }
    done_steps="$({ grep -o 'Done"' "$out/setup-$1.xml" || true; } | wc -l)"
    [[ "$done_steps" == "$2" ]] || { echo "FAIL  setup screen '$1': $done_steps steps done, expected $2"; exit 1; }
    echo "ok    setup screen: $1"
    $adb shell input keyevent 3 # home
}
setup off 0
$adb shell ime enable "$IME"
setup enabled 1
$adb shell ime set "$IME"
setup ready 2
$adb logcat -c || true
$adb shell am instrument -w "$TEST/.TypingTest" | tr -d '\r' | tee "$3/result.txt"
$adb logcat -d > "$3/logcat.txt" || true
for name in $($adb shell run-as "$TEST" ls files | tr -d '\r' | grep '\.png$'); do
    $adb exec-out run-as "$TEST" cat "files/$name" > "$3/$name"
done
grep -q "result=PASSED" "$3/result.txt"
