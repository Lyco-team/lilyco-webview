# RGSS3 local runtime integration

- Runtime: Lyco-team/lilyco-game-android v0.5.3, package com.hatkid.mkxpz,
  versionCode 30, signing certificate pinned to the existing release key.
- Download catalog covers ARM64, ARMv7, x86_64 and x86. Downloaded bytes
  must match the pinned release size and SHA-256. The local APK import uses
  the same validation. Android handles installation consent.
- Verified the actual cached ARM64 release against GitHub's release asset
  digest and apksigner certificate output.
- Built the side-by-side debug host successfully using Gradle.
- Waydroid x86_64: installed test host without deleting the existing host
  or runtime; cold start 1673 ms. Host identified the existing trusted
  ARM64 companion running through translation. Tapping the RGSS3 card
  opened the local native launcher with BLACKSOULS II in its library.
  Tapping the game opened mkxp-z MainActivity; logcat reported RGSS 3
  (RPG Maker VX Ace) and AMD Radeon graphics initialization.
- V2230A: ADB install of the official ARM64 runtime was rejected by
  Android's installation authorization; no package was installed.
- Not verified in this change: in-app download and package installer
  end-to-end, native x86_64 APK installation, new in-game map movement,
  complete offline operation, or an embedded WebView rendering surface.
  The previously tested companion's offline gameplay is separate evidence.
- No game assets, RTP, signing keys or save data are included.
