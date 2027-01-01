#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to an Android SDK with platform and build tools 35}"
BT="$ANDROID_HOME/build-tools/35.0.0"
JAR="$ANDROID_HOME/platforms/android-35/android.jar"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work"/{gen,classes,dex,test} build
javac -encoding UTF-8 -d "$work/test" src/com/sett/livetxt/TextFile.java tests/TextFileTest.java
java -ea -cp "$work/test" com.sett.livetxt.TextFileTest
"$BT/aapt2" compile --dir res -o "$work/res.zip"
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java "$work/gen" \
    -o "$work/base.apk" "$work/res.zip"
javac -source 8 -target 8 -encoding UTF-8 -classpath "$JAR" -d "$work/classes" \
    $(find src "$work/gen" -name '*.java')
"$BT/d8" --min-api 26 --lib "$JAR" --output "$work/dex" $(find "$work/classes" -name '*.class')
(cd "$work/dex" && zip -q -j ../base.apk classes.dex)
"$BT/zipalign" -f 4 "$work/base.apk" build/aligned.apk
if [[ "${1:-}" == "--unsigned" ]]; then exit 0; fi
if [[ ! -f build/debug.jks ]]; then
    keytool -genkeypair -keystore build/debug.jks -storepass android -keypass android \
        -alias androiddebugkey -dname "CN=Live TXT Development" -keyalg RSA -keysize 2048 -validity 10000
fi
"$BT/apksigner" sign --ks build/debug.jks --ks-pass pass:android --key-pass pass:android \
    --out build/live-txt-debug.apk build/aligned.apk
"$BT/apksigner" verify --verbose build/live-txt-debug.apk
