#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
scripts/build-android-native.sh
gradle -p android assembleDebug --build-cache --parallel --daemon --configuration-cache
