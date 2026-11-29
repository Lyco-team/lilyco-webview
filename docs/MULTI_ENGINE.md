# Multi-engine game import

Goal: one library, explicit engine routing, no execution of imported APK native binaries.

| Format | Recognition / import | Runtime |
| --- | --- | --- |
| KiriKiri XP3 | APK, ZIP, loose XP3 | Existing signed Yuzu ABI1 |
| ONScripter NSA/SAR/NS2 | APK/ZIP with arc archive + nscript.dat or 0.txt | Pending |
| Ren'Py | APK/ZIP with game or x-game directory and RPYC/RPA/RPY | Pending |
| RPG Maker MV/MZ | APK/ZIP with index.html, data/System.json and core JS | Experimental offline WebView on Android 9+ |

Old game directories without an engine marker remain KiriKiri. New imports validate archive paths, cap entries and bytes, reject ambiguous engine roots and case-insensitive target collisions. Content-provider packages are temporarily spooled for central-directory scanning; direct-file imports avoid the extra copy. Temporary source files require extra free disk space. No imported .so, .dex or desktop executable is launched.

RPG Maker uses a dedicated process and WebView data directory, a per-game HTTPS .invalid origin, intercepted local files, disabled network/file/content access and no native JS bridge. The runtime supports local resource reads and basic single byte ranges. Games needing NW.js, native plugins, external services or unsupported codecs are not guaranteed to work. Browser storage is per game. Compatibility and network isolation require device validation.

ONS and Ren'Py resources are stored, not interpreted. Future adapters should use reviewed, separately built upstream runtimes, respecting their licenses and ABI/version compatibility. Do not evaluate untrusted serialized Python objects. Do not copy commercial game fixtures into the repository or cloud CI. Synthetic unit tests cover classification and path handling.
