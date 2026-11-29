# lilyco-webview
Native desktop WebView runtime (Wry/Tao), validated TOML manifest and local CLI registry.
```sh
cargo build --workspace
target/debug/lilyco-webview-manager register apps/yuzu.toml
target/debug/lilyco-webview-manager list
target/debug/lilyco-webview-manager launch com.lilyco.yuzu
```
Yuzu requires an existing server at 127.0.0.1:4302. No backend is started automatically.
HTTP is loopback-only; HTTPS remote entries are allowed. Navigation is restricted to the entry origin, popups denied, no privileged JS bridge exposed.
Desktop targets: Linux, Windows, macOS (CI build matrix). Android, iOS, HarmonyOS, C ABI, signed packages, backend supervision and graphical manager are not implemented yet.
