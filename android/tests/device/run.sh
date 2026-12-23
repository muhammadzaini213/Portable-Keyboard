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
mkdir -p "$3"

$adb install -r "$1"
$adb install -r "$2"
# Emulators have a hardware keyboard; show ours anyway.
$adb shell settings put secure show_ime_with_hard_keyboard 1
$adb shell ime enable "$IME"
$adb shell ime set "$IME"
$adb logcat -c || true
$adb shell am instrument -w "$TEST/.TypingTest" | tr -d '\r' | tee "$3/result.txt"
$adb logcat -d > "$3/logcat.txt" || true
for name in $($adb shell run-as "$TEST" ls files | tr -d '\r' | grep '\.png$'); do
    $adb exec-out run-as "$TEST" cat "files/$name" > "$3/$name"
done
grep -q "result=PASSED" "$3/result.txt"
