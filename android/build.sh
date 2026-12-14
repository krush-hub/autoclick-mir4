#!/bin/bash
# Compila o APK sem Gradle: aapt2 + javac + d8 + zipalign + apksigner
set -e
export JAVA_HOME=$HOME/Android/jdk17
export PATH=$JAVA_HOME/bin:$PATH
SDK=$HOME/Android/sdk
BT=$SDK/build-tools/34.0.0
AJAR=$SDK/platforms/android-34/android.jar
HERE=$(cd "$(dirname "$0")" && pwd)
OUT=$HERE/build
KEYSTORE=$HOME/workspace/goals/mir4-autoclicker/hidden_files/autoclique-android.keystore
APK=$HERE/../AutoClique-MIR4-Android.apk

rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/classes" "$OUT/dex"

sed 's|<manifest |<manifest package="com.krush.autoclique" android:versionCode="7" android:versionName="1.2.1" |' \
  "$HERE/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"
"$BT/aapt2" compile --dir "$HERE/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$AJAR" \
  --manifest "$OUT/AndroidManifest.xml" "$OUT/res.zip" \
  --java "$OUT/gen" --min-sdk-version 26 --target-sdk-version 34

find "$HERE/src" -name "*.java" > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -cp "$AJAR" -d "$OUT/classes" @"$OUT/sources.txt"

"$BT/d8" --min-api 26 --lib "$AJAR" --output "$OUT/dex" $(find "$OUT/classes" -name "*.class")

cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes.dex
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [ ! -f "$KEYSTORE" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" -alias autoclique \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass autoclique -keypass autoclique \
    -dname "CN=AutoClique MIR4 by KRUSH, O=KRUSH, C=BR"
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:autoclique \
  --key-pass pass:autoclique --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out "$APK" "$OUT/aligned.apk"
"$BT/apksigner" verify "$APK"
ls -lh "$APK"
