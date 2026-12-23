#!/usr/bin/env bash
# Types with the keyboard on the one connected emulator and saves screenshots.
#
# Usage: ./run.sh KEYBOARD.apk TEST_DIR OUTPUT_DIR PART   (TEST_DIR: see build.sh)
#
# PART is "typing" (typing and plugins), "comfort" (TalkBack, sizes, themes) or "speed" (time,
# memory and the Swipe plugin). They need nothing from each other, so CI runs them side by side.
#
# Emulators only: it changes the current keyboard.
set -euo pipefail
adb="${ADB:-$ANDROID_HOME/platform-tools/adb} -e"
IME=id.portablekeyboard.app/.KeyboardService
TEST=id.portablekeyboard.test
out="$3"
part="$4"
[[ "$part" == typing || "$part" == comfort || "$part" == speed || "$part" == guide-* ]] || { echo "error: no part $part" >&2; exit 1; }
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
    for _ in 1 2 3 4 5; do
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
run_suite() {
    timeout 240 $adb shell am instrument -w -r -e suite "$1" "$TEST/.TypingTest" | tr -d '\r' | tee "$out/result-$1$2.txt" || {
        echo "FAIL  $1 did not end" | tee -a "$out/result-$1$2.txt"
        $adb exec-out screencap -p > "$out/hang-$1.png"
        $adb logcat -d -t 400 > "$out/hang-$1.txt"
        $adb shell am force-stop "$TEST"
    }
}
collect() { # the log and the pictures
    $adb logcat -d > "$out/logcat.txt" || true
    for name in $($adb shell run-as "$TEST" ls files | tr -d '\r' | grep '\.png$'); do
        $adb exec-out run-as "$TEST" cat "files/$name" > "$out/$name"
    done
}
judge() { # fails when any suite did
    local failed=""
    for result in "$out"/result-*.txt; do
        grep -q "result=PASSED" "$result" || { echo "FAIL  $(basename "$result")"; failed=1; }
    done
    [[ -z "$failed" ]]
}

if [[ "$part" == comfort ]]; then
run_suite access ""
run_suite hand ""

# Themes. The app speaks Indonesian since the check above.
theme() { # NAME, its row in Settings, the colour behind the keys
    if [[ -n "$2" ]]; then
        $adb shell am start -W -n id.portablekeyboard.app/.SettingsActivity > /dev/null
        sleep 1
        tap "Tema"
        tap "$2"
        [[ "$1" != light ]] || $adb exec-out screencap -p > "$out/settings-theme.png"
        $adb shell input keyevent 3
    fi
    $adb shell am instrument -w -e suite theme -e name "$1" -e color "$3" "$TEST/.TypingTest" | tr -d '\r' | tee "$out/result-theme-$1.txt"
}
theme light "Terang" E4E6E9
theme dark "Gelap" 1F1F1F
theme system "Sama dengan HP" E4E6E9
if [[ "$($adb shell getprop ro.build.version.sdk | tr -d '\r')" -ge 29 ]]; then
    $adb shell cmd uimode night yes > /dev/null
    sleep 2
    theme night "" 1F1F1F
    $adb shell cmd uimode night no > /dev/null
fi
theme gold "Emas gelap" 1B1B1B

# Other screens: a small phone held sideways, and a tablet both ways.
screen() { # SUITE SIZE DENSITY
    $adb shell wm size "$2"
    $adb shell wm density "$3"
    sleep 5
    run_suite "$1" ""
}
screen small 800x480 240
screen tablet 1600x2560 320
screen tablet-landscape 2560x1600 320
$adb shell wm size reset
$adb shell wm density reset
collect
judge
exit
fi

if [[ "$part" == guide-* ]]; then # the pictures of the user guide, see docs/user-guide/source
lang="${part#guide-}"
guide() { $adb shell am instrument -w -e suite "$1" -e lang "$lang" -e name "${2:-none}" "$TEST/.TypingTest" | tr -d '\r' | tee "$out/result-$1${2:-}.txt"; }
picture() { sleep 1; $adb exec-out screencap -p > "$out/guide-$1.png"; }
open() { $adb shell am start -W --activity-clear-task -n "id.portablekeyboard.app/.$1" > /dev/null; sleep 2; }
if [[ "$lang" == en ]]; then
    open SettingsActivity
    tap "Bahasa aplikasi"
    tap "English"
    $adb shell input keyevent 3
    theme_row="Theme" light="Light" dark="Dark" plugins="Plugins"
else
    theme_row="Tema" light="Terang" dark="Gelap" plugins="Plugin"
fi
$adb shell ime disable "$IME"
open SetupActivity
picture setup-off
$adb shell ime enable "$IME"
$adb shell ime set "$IME"
open SetupActivity
picture setup-ready
open SettingsActivity
picture settings-1
$adb shell input swipe 540 1500 540 500 600
picture settings-2
$adb shell input swipe 540 1500 540 300 600
picture settings-3
guide guide
for look in "light:$light" "dark:$dark"; do
    open SettingsActivity
    tap "$theme_row"
    [[ "$look" != light:* ]] || picture theme-dialog
    tap "${look#*:}"
    $adb shell input keyevent 3
    guide guide-look "${look%%:*}"
done
open SettingsActivity
tap "$theme_row"
tap "$([[ "$lang" == en ]] && echo "Dark gold" || echo "Emas gelap")"
tap "$plugins"
picture plugins-missing
for plugin in emoji clipboard spanish; do $adb install "$2/$plugin.apk"; done
guide guide-plugins
open SettingsActivity
tap "$plugins"
picture plugins-on
collect
judge
exit
fi

if [[ "$part" == speed ]]; then
$adb shell dumpsys gfxinfo id.portablekeyboard.app reset > /dev/null || true
run_suite latency ""
$adb shell dumpsys gfxinfo id.portablekeyboard.app > "$out/gfxinfo.txt" || true
memory() { # IME, package: the memory of a keyboard a while after it opened, in KB
    local used
    $adb shell am start -W -n "$TEST/.FieldActivity" --ei type 1 > /dev/null
    sleep 8
    $adb shell dumpsys meminfo "$1" > "$out/meminfo-$1.txt"
    used="$(grep -E '^ *TOTAL' "$out/meminfo-$1.txt" | head -1 | grep -oE '[0-9]+' | head -1)"
    echo "measure memory of $1: $used KB" | tee -a "$out/measured.txt"
    $adb shell input keyevent 3
}
memory id.portablekeyboard.app
# The keyboard that comes with Android, for comparison.
other="$($adb shell ime list -a -s | tr -d '\r' | grep -i latin | head -1 || true)"
if [[ -n "$other" ]]; then
    $adb shell ime enable "$other"
    $adb shell ime set "$other"
    sleep 2
    memory "${other%%/*}"
    $adb shell ime set "$IME"
fi
$adb shell cat /proc/meminfo | head -1 | tee -a "$out/measured.txt"
$adb shell cat /proc/cpuinfo | grep -c ^processor | sed 's/^/processors: /' | tee -a "$out/measured.txt"
$adb install "$2/swipe.apk"
run_suite swipe ""
collect
judge
exit
fi

run_suite typing ""
# Lock the phone. The emulator of Android 5.0 never wakes up again once its screen is off.
if [[ "$($adb shell getprop ro.build.version.sdk | tr -d '\r')" -ge 28 ]]; then
    $adb shell locksettings set-disabled false # the image has no lock screen until then
    $adb shell input keyevent 223
    sleep 7
    $adb shell input keyevent 224
    sleep 2
    run_suite locked ""
else
    echo "skip  the lock screen: this emulator does not wake up again"
fi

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

collect

# The learned words: exactly those the test insisted on, nothing from the private field.
if [[ "$($adb shell getprop ro.debuggable | tr -d '\r')" == 1 ]] && $adb root > /dev/null; then
    $adb wait-for-device
    learned="$($adb shell cat /data/data/id.portablekeyboard.app/no_backup/learned.txt | tr -d '\r' | tr '\n' ' ')"
    [[ "$learned" == "pagj tidk tidqk " || "$learned" == "pagj tidk tidqk" ]] || { echo "FAIL  learned words: '$learned'"; exit 1; }
    echo "ok    learned words on disk"
    folder=/data/data/id.portablekeyboard.app/no_backup/plugins/clipboard
    files="$($adb shell "ls $folder $folder/hour 2>/dev/null; true" | tr -d '\r' | tr '\n' ' ')"
    [[ "$files" == *pinned.txt* && "$files" != *history.txt* && "$files" != *.new* ]] || { echo "FAIL  clipboard files: '$files'"; exit 1; }
    clips="$($adb shell "cat $folder/pinned.txt $folder/hour/* 2>/dev/null; true" | tr -d '\r')"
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
judge
