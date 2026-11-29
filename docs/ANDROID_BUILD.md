# Android incremental builds
Goal: shorten local feedback without weakening release checks.
Run scripts/build-android-local.sh on a configured Linux SDK/NDK host.
Cargo reuses target directories for both ABIs; Gradle reuses its daemon,
task cache and configuration cache. First build requires network access
for missing dependencies. The local debug APK is not a signed release.
CI retains assembleDebug, lintDebug and the existing release signing checks.
Configuration-cache compatibility and warm build timing must be verified locally.
