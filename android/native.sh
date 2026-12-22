#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/engine"
export CGO_ENABLED=1 GOOS=android
ndk="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin"
for abi in ${ABIS:-arm64-v8a x86_64 armeabi-v7a}; do
    case "$abi" in
        arm64-v8a) export GOARCH=arm64 CC="$ndk/aarch64-linux-android26-clang" ;;
        x86_64) export GOARCH=amd64 CC="$ndk/x86_64-linux-android26-clang" ;;
        armeabi-v7a) export GOARCH=arm GOARM=7 CC="$ndk/armv7a-linux-androideabi26-clang" ;;
        *) echo "Unsupported ABI: $abi" >&2; exit 1 ;;
    esac
    echo "Building $abi"
    out="../build/lib/$abi"
    mkdir -p "$out"
    go build -mod=readonly -trimpath -buildmode=c-shared \
        -ldflags='-s -w -extldflags=-Wl,-z,max-page-size=16384' -o "$out/libemydpi.so" .
done
