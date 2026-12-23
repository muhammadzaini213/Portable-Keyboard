#!/usr/bin/env bash
# Types with the keyboard on the one connected emulator and saves screenshots.
#
# Usage: ./run.sh KEYBOARD.apk TEST_DIR OUTPUT_DIR   (TEST_DIR: see build.sh)
#
# Emulators only: it changes the current keyboard.
set -euo pipefail
adb="${ADB:-$ANDROID_HOME/platform-tools/adb} -e"
IME=id.portablekeyboard.app/.KeyboardService
TEST=id.portablekeyboard.test
out="$3"
mkdir -p "$out"

$adb install -r "$1"
$adb install -r "$2/test.apk"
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

# Settings: rows can be tapped, and the language changes both screens at once.
$adb shell am start -W -n id.portablekeyboard.app/.SettingsActivity > /dev/null
sleep 2 # the opening animation
screen="$out/screen.xml"
dump() { $adb shell uiautomator dump /data/local/tmp/s.xml > /dev/null; $adb shell cat /data/local/tmp/s.xml > "$screen"; }
see() { # waits until this text is on the screen
    for _ in 1 2 3 4 5; do
        dump
        if grep -q "$1" "$screen"; then return; fi
        sleep 1
    done
    $adb exec-out screencap -p > "$out/failed-screen.png"
    echo "FAIL  '$1' is not on the screen"
    exit 1
}
tap() { # taps the middle of the first thing with this text, further down if need be
    local b
    for _ in 1 2 3; do
        dump
        if grep -q "text=\"$1\"" "$screen"; then break; fi
        $adb shell input swipe 540 1400 540 700 400
        sleep 1
    done
    see "text=\"$1\""
    b="$(grep -oE "text=\"$1\"[^>]*bounds=\"[^\"]*\"" "$screen" | head -1 | grep -oE '[0-9]+' | tail -4 | tr '\n' ' ')"
    read -r x1 y1 x2 y2 <<< "$b"
    $adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
    sleep 1
}
$adb exec-out screencap -p > "$out/settings.png"
tap "App language"
tap "Bahasa Indonesia"
see "Getar saat tombol ditekan"
$adb exec-out screencap -p > "$out/settings-in.png"
$adb shell input keyevent 4 # back to the setup screen, which was opened in English
see "1. Aktifkan"
$adb exec-out screencap -p > "$out/setup-in.png"
echo "ok    settings and language"

$adb logcat -c || true
run_suite() { $adb shell am instrument -w -e suite "$1" "$TEST/.TypingTest" | tr -d '\r' | tee "$out/result-$1$2.txt"; }
run_suite typing ""

# Plugins: one with another key, one that crashes, and the real one. All have the same package name.
EMOJI=id.portablekeyboard.app.plugin.emoji
plugins_screen() { # what the Plugins screen says; the app speaks Indonesian since the check above
    $adb shell am start -W -n id.portablekeyboard.app/.SettingsActivity > /dev/null
    sleep 1
    tap "Plugin"
    see "$1"
    $adb exec-out screencap -p > "$out/plugins-$2.png"
    echo "ok    plugins screen: $2"
    $adb shell input keyevent 4
    $adb shell input keyevent 4
    sleep 1
}
plugins_screen "Belum terpasang" missing
$adb install "$2/foreign.apk"
run_suite no-emoji -foreign
plugins_screen "kunci tanda tangannya berbeda" foreign
$adb uninstall "$EMOJI"
$adb install "$2/crash.apk"
run_suite crash ""
plugins_screen "Dimatikan karena mengalami crash" crashed
$adb uninstall "$EMOJI"
$adb install "$2/emoji.apk"
run_suite emoji ""
plugins_screen "Aktif, versi" on
$adb install "$2/spanish.apk"
run_suite language ""
# Both gone while Spanish is in use: back to the built-in language.
$adb uninstall "$EMOJI"
$adb uninstall id.portablekeyboard.app.plugin.lang.es
run_suite no-emoji -removed
$adb install "$2/clipboard.apk"
run_suite clipboard ""

$adb logcat -d > "$3/logcat.txt" || true
for name in $($adb shell run-as "$TEST" ls files | tr -d '\r' | grep '\.png$'); do
    $adb exec-out run-as "$TEST" cat "files/$name" > "$3/$name"
done

# The learned words: exactly those the test insisted on, nothing from the private field.
if [[ "$($adb shell getprop ro.debuggable | tr -d '\r')" == 1 ]] && $adb root > /dev/null; then
    $adb wait-for-device
    learned="$($adb shell cat /data/data/id.portablekeyboard.app/no_backup/learned.txt | tr -d '\r' | tr '\n' ' ')"
    [[ "$learned" == "pagj tidk tidqk " || "$learned" == "pagj tidk tidqk" ]] || { echo "FAIL  learned words: '$learned'"; exit 1; }
    echo "ok    learned words on disk"
    clips="$($adb shell cat /data/data/id.portablekeyboard.app/no_backup/plugins/clipboard/history.txt | tr -d '\r')"
    [[ "$clips" == *satu* && "$clips" != *dua* && "$clips" != *sandi123* && "$clips" != *privat* && "$clips" != *hapus* ]] \
        || { echo "FAIL  clipboard history on disk: '$clips'"; exit 1; }
    echo "ok    clipboard history on disk"
    # The clear button. The app speaks Indonesian since the language check above.
    $adb shell am start -W -n id.portablekeyboard.app/.SettingsActivity > /dev/null
    sleep 1
    tap "Hapus kata yang dipelajari"
    tap "H[Aa][Pp][Uu][Ss]" # some Androids show buttons in capitals
    left="$($adb shell ls /data/data/id.portablekeyboard.app/no_backup | tr -d '\r')"
    [[ "$left" != *learned* ]] || { echo "FAIL  clear learned words: '$left' is still there"; exit 1; }
    echo "ok    clear learned words"
else
    echo "skip  learned words on disk: this emulator has no root"
fi
for result in "$out"/result-*.txt; do
    grep -q "result=PASSED" "$result" || { echo "FAIL  $(basename "$result")"; failed=1; }
done
[[ -z "${failed:-}" ]]
