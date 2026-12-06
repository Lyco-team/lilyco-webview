# lilyco-webview
Native desktop WebView runtime (Wry/Tao), validated TOML manifest and local CLI registry.
```sh
cargo build --workspace
target/debug/lilyco-webview-manager register apps/yuzu.toml
target/debug/lilyco-webview-manager list
target/debug/lilyco-webview-manager launch com.lilyco.yuzu
```
Desktop Yuzu currently requires a manually started local player server. Android installs and runs a native Yuzu rendering module on the Android device itself; no PC, Waydroid, LAN or Internet is required after installation and game import. To launch it from Lilyco Game, start a configured Lilyco Game dashboard and register `apps/lilyco-game.toml`. Adjust `entry` and `companion` to match your dashboard and Yuzu ports. The Android add-app dialog accepts the same optional local player address.
HTTP is loopback-only; HTTPS remote entries are allowed. Navigation is restricted to the entry origin and an optional explicitly configured companion loopback origin. Popups are denied and pages use distinct origins.
Desktop targets: Linux, Windows, macOS (CI build matrix). Android, iOS, HarmonyOS, C ABI, signed packages, backend supervision and graphical manager are not implemented yet.

## Android
Native Kotlin/Compose host with shared Rust JNI validation and local app registry. Build JNI via cargo ndk, then scripts/package-android-sdk.sh for a debug APK without Gradle dependencies. ARM64 and x86_64 included.

## Downloadable rendering modules (Android)

The host-pinned module catalog defines module ID, version, platform ABI, download URL,
SHA-256, native library and WebView entry. Yuzu ABI1 is the first adapter. The catalog pins r5 and retains the initial ABI1 release for compatibility.
Choose **Download** or **Import offline module package** with the official
`yuzu-android-arm64-abi1-r5.zip` release asset. Existing initial ABI1 installs can update to r5 and switch back without deleting game resources. Both paths enforce the same digest.
Packages are staged and installed in `files/modules/<id>/<version>/`; existing
verified legacy Yuzu installs are still recognized. Game imports remain separate.
The runtime uses a native on-device resource backend and WebAssembly frontend,
served through device-local loopback HTTP; this is not remote rendering.
Native downloaded code is intended for direct distribution, not a claim of
Google Play policy compliance. Only catalog-pinned releases can be installed.
Desktop module supervision, WASM-only modules, remote catalog updates and other native
ABIs are not yet implemented.

Regression test: `scripts/test-modules.sh /path/to/yuzu-android-arm64-abi1.zip` (JDK and Kotlin compiler required).

For non-destructive side-by-side host testing, use `gradle -p android assembleDebug -PsideBySide` and install the resulting `org.lilyco.webview.test` APK. x86_64 hosts can run the WebView shell but cannot load the current ARM64 Yuzu library, even when the device advertises translated ARM ABIs.

## RGSS3 / RPG Maker native runtime (Android)

The RGSS3 card manages the existing signed Lilyco Game Android v0.5.3
(mkxp-z) as an independently installed native companion. It chooses the APK
for the device ABI, pins the release size and SHA-256, verifies the expected
package and signing certificate, and hands installation to Android's installer
with user approval. A matching installed runtime can be launched directly.
No desktop server or LAN connection is required. A conflicting signature is
reported without uninstalling the existing app or modifying its saves.
The game library, RTP and saves belong to the companion's Android sandbox.
This is a native-app handoff, not an in-WebView GPU rendering plugin.
See [RGSS3 smoke test](docs/RGSS3_LOCAL_MODULE.md).
