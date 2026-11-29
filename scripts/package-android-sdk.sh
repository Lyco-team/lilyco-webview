#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
b="$sdk/build-tools/36.0.0"
j="$sdk/platforms/android-36/android.jar"
d=$(mktemp -d)
trap 'rm -rf "$d"' EXIT
mkdir -p "$d/classes" "$d/dex"
sed 's/<manifest /<manifest package="org.lilyco.webview" /' android/app/src/main/AndroidManifest.xml > "$d/AndroidManifest.xml"
"$b/aapt2" compile --dir android/app/src/main/res -o "$d/res.zip"
"$b/aapt2" link -I "$j" --manifest "$d/AndroidManifest.xml" --min-sdk-version 24 --target-sdk-version 36 --version-code 1 --version-name 0.1.0 -o "$d/base.apk" "$d/res.zip"
javac -source 8 -target 8 -cp "$j" -d "$d/classes" android/app/src/main/java/org/lilyco/webview/MainActivity.java
"$b/d8" --lib "$j" --min-api 24 --output "$d/dex" $(find "$d/classes" -name '*.class')
mkdir -p "$d/lib"
cp -r android/app/src/main/jniLibs/* "$d/lib/"
cp "$d/dex/classes.dex" "$d/"
(cd "$d"; zip -q -0 base.apk classes.dex; zip -q -0 -r base.apk lib)
mkdir -p android/app/build/outputs/apk/debug
"$b/zipalign" -f -P 16 4 "$d/base.apk" "$d/aligned.apk"
mkdir -p ~/.android
test -f ~/.android/debug.keystore || keytool -genkeypair -keystore ~/.android/debug.keystore -storepass android -keypass android -alias androiddebugkey -dname CN=Android -keyalg RSA -validity 10000
"$b/apksigner" sign --ks ~/.android/debug.keystore --ks-pass pass:android --key-pass pass:android --out android/app/build/outputs/apk/debug/app-debug.apk "$d/aligned.apk"
"$b/apksigner" verify android/app/build/outputs/apk/debug/app-debug.apk
