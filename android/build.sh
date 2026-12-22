#!/usr/bin/env bash
# Linux x86_64, Android SDK 35, NDK r27d, JDK 21, Go 1.25.7+
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:?Set ANDROID_HOME}"
bt="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-35/android.jar"
main=app/src/main
export ABIS="${ABIS:-arm64-v8a x86_64 armeabi-v7a}"
./native.sh
out=$(mktemp -d build/package-XXXXXX)
mkdir -p "$out"/{classes,gen,assets/licenses}
cp ../LICENSE "$out/assets/licenses/EMYDPI.txt"
cp "$(go env GOROOT)/LICENSE" "$out/assets/licenses/Go.txt"
for mod in gvisor.dev/gvisor github.com/google/btree golang.org/x/sys golang.org/x/time; do
    dir=$(cd engine && go list -m -f '{{.Dir}}' "$mod")
    cp "$dir/LICENSE" "$out/assets/licenses/${mod##*/}.txt"
done
"$bt/aapt2" compile --dir "$main/res" -o "$out/resources.zip"
"$bt/aapt2" link -I "$platform" --manifest "$main/AndroidManifest.xml" \
    --java "$out/gen" -A "$out/assets" -o "$out/base.apk" "$out/resources.zip"
javac -encoding UTF-8 --release 8 -classpath "$platform" -d "$out/classes" \
    "$out/gen/io/github/emydpi/R.java" "$main/java/io/github/emydpi/"*.java
"$bt/d8" --min-api 26 --lib "$platform" --output "$out" "$out/classes/io/github/emydpi/"*.class
(
    cd "$out"
    zip -q base.apk classes.dex
    for abi in $ABIS; do
        mkdir -p "lib/$abi"
        cp "../lib/$abi/libemydpi.so" "lib/$abi/"
        zip -q -0 base.apk "lib/$abi/libemydpi.so"
    done
)
"$bt/zipalign" -P 16 -f 4 "$out/base.apk" "$out/aligned.apk"
if [[ ! -f build/debug.jks ]]; then
    keytool -genkeypair -keystore build/debug.jks -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US"
fi
apk=build/EMYDPI-Android-debug.apk
"$bt/apksigner" sign --ks build/debug.jks --ks-pass pass:android --out "$apk" "$out/aligned.apk"
"$bt/apksigner" verify --verbose "$apk"
"$bt/zipalign" -c -P 16 4 "$apk"
sha256sum "$apk"
