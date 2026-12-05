# lilyco-webview
Native desktop WebView runtime (Wry/Tao), validated TOML manifest and local CLI registry.
```sh
cargo build --workspace
target/debug/lilyco-webview-manager register apps/yuzu.toml
target/debug/lilyco-webview-manager list
target/debug/lilyco-webview-manager launch com.lilyco.yuzu
```
Yuzu requires a local player server. To launch it from Lilyco Game, start a configured Lilyco Game dashboard and register `apps/lilyco-game.toml`. Adjust `entry` and `companion` to match your dashboard and Yuzu ports. The Android add-app dialog accepts the same optional local player address.
HTTP is loopback-only; HTTPS remote entries are allowed. Navigation is restricted to the entry origin and an optional explicitly configured companion loopback origin. Popups are denied and pages use distinct origins.
Desktop targets: Linux, Windows, macOS (CI build matrix). Android, iOS, HarmonyOS, C ABI, signed packages, backend supervision and graphical manager are not implemented yet.

## Android
Native Java host with shared Rust JNI validation and local app registry. Build JNI via cargo ndk, then scripts/package-android-sdk.sh for a debug APK without Gradle dependencies. ARM64 and x86_64 included.
