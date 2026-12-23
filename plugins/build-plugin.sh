#!/usr/bin/env bash
# Builds a plugin APK without Gradle, like android/build.sh. Build the keyboard first.
#
# Usage: plugins/build-plugin.sh PLUGIN_DIR     e.g. plugins/build-plugin.sh plugins/emoji
#
# A plugin folder holds AndroidManifest.xml, res/, VERSION (its own MAJOR.MINOR.PATCH+BUILD_COUNT)
# and maybe assets/. With code: src/ and rules.pro. With a word list: words-<language>.txt. The result is build/PortableKeyboard-<Name>.apk.
# It must be signed with the keyboard's key, or the keyboard refuses it.
set -euo pipefail

plugin="$(cd "${1:?usage: build-plugin.sh PLUGIN_DIR}" && pwd)"
android="$(cd "$(dirname "$0")/../android" && pwd)"
cd "$plugin"
die() { echo "error: $*" >&2; exit 1; }

name="$(basename "$plugin")"
version="$(tr -d '[:space:]' < VERSION)"
[[ "$version" =~ ^([0-9]+\.[0-9]+\.[0-9]+)\+([0-9]+)$ ]] || die "VERSION must look like 1.2.3+45, got '$version'"
version_name="${BASH_REMATCH[1]}"
version_code="${BASH_REMATCH[2]}"

ANDROID_HOME="${ANDROID_HOME:-$HOME/SDKs/android}"
BT="$ANDROID_HOME/build-tools/34.0.0"
JAR="$ANDROID_HOME/platforms/android-34/android.jar"
KEYSTORE="${KEYSTORE:-$HOME/.android/debug.keystore}"
export KEYSTORE_PASSWORD="${KEYSTORE_PASSWORD:-android}"
[[ -d "$android/build/classes/id/portablekeyboard/plugin" && -f "$KEYSTORE" ]] || die "run android/build.sh first"

if [[ -z "${KOTLIN_HOME:-}" ]]; then
    if command -v mise > /dev/null && mise where kotlin > /dev/null 2>&1; then KOTLIN_HOME="$(mise where kotlin)"
    else KOTLIN_HOME="$(cd "$(dirname "$(readlink -f "$(command -v kotlinc)")")/.." && pwd)"; fi
fi
stdlib="$KOTLIN_HOME/lib/kotlin-stdlib.jar"
[[ -f "$stdlib" ]] || stdlib="$KOTLIN_HOME/kotlinc/lib/kotlin-stdlib.jar"

rm -rf build && mkdir -p build/{gen,classes,dex}
# Only the shared contract: a plugin cannot use anything else of the keyboard.
jar cf build/api.jar -C "$android/build/classes" id/portablekeyboard/plugin

cp -r res build/res
for d in build/res/values-in*; do [[ -d "$d" ]] && cp -r "$d" "${d/values-in/values-id}"; done
"$BT/aapt2" compile --dir build/res -o build/res.zip
assets=()
[[ -d assets ]] && cp -r assets build/assets
for list in words-*.txt; do
    [[ -f "$list" ]] && python3 "$android/../scripts/dictionary.py" "$list" build/assets/words.dict
done
[[ -d build/assets ]] && assets=(-A build/assets)
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml "${assets[@]}" --min-sdk-version 21 --target-sdk-version 34 \
    --version-code "$version_code" --version-name "$version_name" --java build/gen -o build/unsigned.apk build/res.zip

if [[ -d src ]]; then
    find build/gen -name '*.java' > build/java.txt
    javac --release 11 -nowarn -classpath "$JAR" -d build/classes @build/java.txt
    find src -name '*.kt' > build/kt.txt
    kotlinc -jvm-target 11 -no-reflect -classpath "$JAR:build/api.jar:build/classes" -d build/classes @build/kt.txt
    jar cf build/classes.jar -C build/classes .
    java -cp "$BT/lib/d8.jar" com.android.tools.r8.R8 --release --min-api 21 --lib "$JAR" --classpath build/api.jar \
        --pg-conf rules.pro --output build/dex build/classes.jar "$stdlib" 2>&1 \
        | { grep -vE 'kotlin\.Metadata|[Kk]otlin metadata|R8_[0-9]|^\s+at |Should never be called|kotlin-d8-r8-versions|MANIFEST.MF|^\s*$' || true; }
    (cd build/dex && zip -q -u ../unsigned.apk classes*.dex)
fi
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
apk="build/PortableKeyboard-${name^}.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "${KEY_ALIAS:-androiddebugkey}" \
    --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEYSTORE_PASSWORD --out "$apk" build/aligned.apk
rm -f "$apk.idsig"
echo "done: $plugin/$apk"
