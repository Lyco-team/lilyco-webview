#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -ne 1 ]; then
  echo "Usage: $0 /path/to/yuzu-android-arm64-abi1.zip" >&2
  exit 2
fi
archive="$(realpath "$1")"
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
kotlinc android/app/src/main/java/org/lilyco/webview/ModulePackage.kt tests/modules/ModuleStoreTest.kt -include-runtime -d "$tmp/test.jar"
java -jar "$tmp/test.jar" "$archive"
