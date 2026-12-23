#!/usr/bin/env bash
# Checks of the layouts and the Shift logic on this computer, without a phone.
# Needs a built app (../../build.sh) and plugins (../../../plugins/build-plugin.sh).
set -euo pipefail
cd "$(dirname "$0")/../.."
[[ -d build/classes ]] || { echo "error: run ./build.sh first" >&2; exit 1; }
rm -rf build/jvm && mkdir -p build/jvm
ANDROID_JAR="${ANDROID_HOME:-$HOME/SDKs/android}/platforms/android-34/android.jar"
kotlinc -jvm-target 11 -no-reflect -classpath "build/classes:$ANDROID_JAR" -include-runtime \
    -d build/jvm/checks.jar tests/jvm/Checks.kt \
    ../plugins/emoji/src/id/portablekeyboard/app/plugin/emoji/Emoji.kt \
    ../plugins/clipboard/src/id/portablekeyboard/app/plugin/clipboard/History.kt \
    ../plugins/swipe/src/id/portablekeyboard/app/plugin/swipe/Swipe.kt
# android.jar holds only stubs; the checks use nothing but its constants.
java -cp "build/jvm/checks.jar:build/classes" ChecksKt
