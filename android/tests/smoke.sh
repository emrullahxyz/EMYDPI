#!/usr/bin/env bash
# Run on a disposable emulator only. This test changes EMYDPI's app selection.
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${1:?Pass an emulator serial, for example emulator-5554}"
[[ "$serial" == emulator-* ]] || exit 1
bt="$ANDROID_HOME/build-tools/35.0.0"
platform="$ANDROID_HOME/platforms/android-35/android.jar"
app=build/EMYDPI-Android-debug.apk
classes=$(ls -td build/package-*/classes | head -1)
out=$(mktemp -d build/test-XXXXXX)
mkdir -p "$out/classes"
"$bt/aapt2" link -I "$platform" --manifest tests/AndroidManifest.xml -o "$out/base.apk"
javac --release 8 -encoding UTF-8 -cp "$platform:$classes" -d "$out/classes" tests/Smoke.java
"$bt/d8" --min-api 26 --lib "$platform" --classpath "$classes" \
    --output "$out" "$out/classes/io/github/emydpi/"*.class
(cd "$out" && zip -q base.apk classes.dex)
"$bt/apksigner" sign --ks build/debug.jks --ks-pass pass:android --out "$out/test.apk" "$out/base.apk"
"$bt/aapt2" link -I "$platform" --manifest tests/Fixture.xml -o "$out/fixture-base.apk"
"$bt/apksigner" sign --ks build/debug.jks --ks-pass pass:android --out "$out/fixture.apk" "$out/fixture-base.apk"
adb -s "$serial" shell 'until [ "$(getprop sys.boot_completed)" = "1" ]; do sleep 4; done'
adb -s "$serial" install --no-incremental -r "$app"
adb -s "$serial" install --no-incremental -r -t "$out/fixture.apk"
adb -s "$serial" install --no-incremental -r -t "$out/test.apk"
adb -s "$serial" shell am instrument -w io.github.emydpi.smoke/io.github.emydpi.Smoke | tee "$out/results.txt"
grep -q 'INSTRUMENTATION_CODE: -1' "$out/results.txt"
