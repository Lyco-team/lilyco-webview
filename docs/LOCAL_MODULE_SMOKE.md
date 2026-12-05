# Local module smoke test (V2230A, Android ARM64)

Tested host revision 75c0f69 with ADB USB.

- APK installed successfully; initial cold start 2122 ms.
- In-app Yuzu r5 download and installation completed in 3923 ms.
- Synthetic engine demo XP3 (1,350,706 bytes) was staged via debug run-as, not through the document picker.
- Native kernel process started; HTTP readiness succeeded in 73 ms.
- USB ADB forwarding verified the device-local archive API, two archive entries, version 0.1.4, HTML (HTTP 200, 10,625 bytes), and WASM (HTTP 200, 510,457 bytes).
- With Wi-Fi off, the same local endpoints remained available. Mobile data could not be confirmed off, and the airplane-mode command failed. Original network settings were restored. Full offline gameplay and import UI remain unverified.
- Waydroid x86_64 side-by-side host APK installed and cold-started (1085 ms); ARM64 Yuzu execution is not supported by that host.

No private game assets were committed or uploaded.
