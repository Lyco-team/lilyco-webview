#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
ndk="${ANDROID_NDK_HOME:-${ANDROID_HOME:-$HOME/Android/Sdk}/ndk/28.2.13676358}"
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
for pair in aarch64-linux-android:arm64-v8a x86_64-linux-android:x86_64; do
 target=${pair%:*}; abi=${pair#*:}
 key=${target^^}; key=${key//-/_}
 export "CARGO_TARGET_${key}_LINKER=$bin/${target}24-clang"
 cargo build --locked --release --target "$target" -p lilyco-webview-android
 mkdir -p "android/app/src/main/jniLibs/$abi"
 cp "target/$target/release/liblilyco_webview_android.so" "android/app/src/main/jniLibs/$abi/"
done
