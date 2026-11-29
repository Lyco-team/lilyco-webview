#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/28.2.13676358}"
cargo ndk -t arm64-v8a -t x86_64 -p 24 -o android/app/src/main/jniLibs build --locked --release -p lilyco-webview-android
gradle -p android assembleDebug
