#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
cargo build --locked -p lilyco-webview-core
d=$(mktemp -d)
trap 'rm -rf "$d"' EXIT
cc -Iinclude tests/capi_smoke.c -Ltarget/debug -llilyco_webview_core -Wl,-rpath,"$PWD/target/debug" -o "$d/smoke"
"$d/smoke"
g++ -std=c++17 -fPIC -shared -DWEBVIEW_BUILD_SHARED vendor/webview-mini/webview.cpp $(pkg-config --cflags --libs gtk+-3.0 webkit2gtk-4.1) -o "$d/libwebview.so"
nm -D "$d/libwebview.so" | grep ' T webview_create$'
