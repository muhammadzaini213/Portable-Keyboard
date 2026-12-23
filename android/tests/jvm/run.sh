#!/usr/bin/env bash
# Checks of the layouts and the Shift logic on this computer, without a phone.
# Needs a built app (../../build.sh).
set -euo pipefail
cd "$(dirname "$0")/../.."
[[ -d build/classes ]] || { echo "error: run ./build.sh first" >&2; exit 1; }
rm -rf build/jvm && mkdir -p build/jvm
kotlinc -jvm-target 11 -no-reflect -classpath build/classes -include-runtime \
    -d build/jvm/checks.jar tests/jvm/Checks.kt
java -cp build/jvm/checks.jar:build/classes ChecksKt
