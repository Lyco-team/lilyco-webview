#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
ndk="${ANDROID_NDK_HOME:-${ANDROID_HOME:-$HOME/Android/Sdk}/ndk/28.2.13676358}"
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
build_one() (
 pair=$1
 target=${pair%:*}; abi=${pair#*:}
 key=${target^^}; key=${key//-/_}
 export "CARGO_TARGET_${key}_LINKER=$bin/${target}24-clang"
 CARGO_TARGET_DIR="$PWD/target/android-$abi" cargo build --locked --release --target "$target" -p lilyco-webview-android
 mkdir -p "android/app/src/main/jniLibs/$abi"
 cp "target/android-$abi/$target/release/liblilyco_webview_android.so" "android/app/src/main/jniLibs/$abi/"
)
build_one aarch64-linux-android:arm64-v8a &
pid_arm=$!
build_one x86_64-linux-android:x86_64 &
pid_x86=$!
status=0
wait "$pid_arm" || status=1
wait "$pid_x86" || status=1
exit "$status"
