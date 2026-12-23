#!/usr/bin/env bash
# Builds what run.sh installs, in ../../build/device/. Needs a built keyboard (../../build.sh) and
# every plugin (../../../plugins/build-plugin.sh).
#   test.apk     types on the keyboard
#   crash.apk    stands in for the Emoji plugin and crashes
#   foreign.apk  the Emoji plugin, signed with another key
set -euo pipefail
cd "$(dirname "$0")/../.."
ANDROID_HOME="${ANDROID_HOME:-$HOME/SDKs/android}"
BT="$ANDROID_HOME/build-tools/34.0.0"
JAR="$ANDROID_HOME/platforms/android-34/android.jar"
OUT=build/device
rm -rf "$OUT" && mkdir -p "$OUT/dex"

# The keyboard's own files: the test finds the keys with Layouts.kt and times the search.
kotlinc -jvm-target 11 -no-reflect -include-runtime -classpath "$JAR" -d "$OUT/test.jar" \
    tests/device/src/*.kt src/id/portablekeyboard/app/{Layouts,Dictionary,Suggester,Learned,Size}.kt
"$BT/aapt2" link -I "$JAR" --manifest tests/device/AndroidManifest.xml -o "$OUT/unsigned.apk"
"$BT/d8" --min-api 21 --lib "$JAR" --output "$OUT/dex" "$OUT/test.jar" 2>&1 | grep -E '^Error' || true
(cd "$OUT/dex" && zip -q ../unsigned.apk classes*.dex)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks "${KEYSTORE:-$HOME/.android/debug.keystore}" --ks-pass "pass:${KEYSTORE_PASSWORD:-android}" \
    --out "$OUT/test.apk" "$OUT/aligned.apk"

../plugins/build-plugin.sh tests/device/crash
cp tests/device/crash/build/PortableKeyboard-Crash.apk "$OUT/crash.apk"
keytool -genkeypair -keystore "$OUT/other.keystore" -storepass android -keypass android -alias other \
    -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Somebody else" 2> /dev/null
"$BT/apksigner" sign --ks "$OUT/other.keystore" --ks-pass pass:android \
    --out "$OUT/foreign.apk" ../plugins/emoji/build/PortableKeyboard-Emoji.apk
for plugin in emoji clipboard spanish swipe; do
    cp "../plugins/$plugin/build/PortableKeyboard-${plugin^}.apk" "$OUT/$plugin.apk"
done
echo "done: $OUT"
