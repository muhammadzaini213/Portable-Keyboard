#!/usr/bin/env bash
# Builds the test app: ../../build/device/test.apk. Needs a built keyboard (../../build.sh).
set -euo pipefail
cd "$(dirname "$0")/../.."
ANDROID_HOME="${ANDROID_HOME:-$HOME/SDKs/android}"
BT="$ANDROID_HOME/build-tools/34.0.0"
JAR="$ANDROID_HOME/platforms/android-34/android.jar"
OUT=build/device
rm -rf "$OUT" && mkdir -p "$OUT/dex"

# The keyboard's own files: the test finds the keys with Layouts.kt and times the search.
kotlinc -jvm-target 11 -no-reflect -include-runtime -classpath "$JAR" -d "$OUT/test.jar" \
    tests/device/src/*.kt src/id/portablekeyboard/app/{Layouts,Dictionary,Suggester,Learned}.kt
"$BT/aapt2" link -I "$JAR" --manifest tests/device/AndroidManifest.xml -o "$OUT/unsigned.apk"
"$BT/d8" --min-api 21 --lib "$JAR" --output "$OUT/dex" "$OUT/test.jar" 2>&1 | grep -E '^Error' || true
(cd "$OUT/dex" && zip -q ../unsigned.apk classes*.dex)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks "${KEYSTORE:-$HOME/.android/debug.keystore}" --ks-pass "pass:${KEYSTORE_PASSWORD:-android}" \
    --out "$OUT/test.apk" "$OUT/aligned.apk"
echo "done: $OUT/test.apk"
