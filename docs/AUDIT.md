# Initial upstream audit
Reviewed repository root listings, README and available LICENSE files via GitHub CLI.
- webview-mini: MIT, single-header Windows WebView2 wrapper, CMake/xmake; shared header with mc-webview-shell.
- webview-capi: MIT, C API design (create, navigate, run, destroy); ABI implementation deferred.
- web2app: MIT, Tauri + embedded static assets + loopback Axum server; loopback entry concept adopted.
- mc-webview-shell: MIT, lightweight Windows wrapper and proxy troubleshooting; no duplicate header imported.
- lilyco-ui: README lists Tauri and native UI modules; license not established.
- lilyco-android: README describes Tauri sidecar lifecycle, Android-only APK; mobile integration deferred.
No upstream source copied in this initial implementation. Detailed source-level audit and actual library integration remain open.

## Vendored source
webview-mini commit a9d10d5fccd5f4a471cc77ee027994a8df8cb60a; webview.h blob c119fc6832dfad81236655dad2ad88a302c391e9, identical to mc-webview-shell. MIT notices retained. Not linked yet.
