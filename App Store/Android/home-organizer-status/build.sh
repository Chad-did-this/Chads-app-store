#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to an Android SDK with platform and build tools 35}"
BT="$ANDROID_HOME/build-tools/35.0.0"
JAR="$ANDROID_HOME/platforms/android-35/android.jar"
rm -rf build/gen build/classes build/dex build/res.zip build/unsigned.apk build/aligned.apk
mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java build/gen -o build/unsigned.apk build/res.zip
javac --release 8 -classpath "$JAR" -d build/classes $(find src build/gen -name '*.java') ../home-screen-organizer/src/com/sett/homeorganizer/StatusWire.java
"$BT/d8" --min-api 26 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q -j ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [[ "${1:-}" == "--unsigned" ]]; then exit 0; fi
if [[ ! -f build/debug.jks ]]; then
keytool -genkeypair -keystore build/debug.jks -storepass android -keypass android -alias androiddebugkey -dname "CN=Home Organizer Status Development" -keyalg RSA -keysize 2048 -validity 10000
fi
"$BT/apksigner" sign --ks build/debug.jks --ks-pass pass:android --key-pass pass:android --out build/HomeOrganizerStatus.apk build/aligned.apk
"$BT/apksigner" verify --verbose build/HomeOrganizerStatus.apk
