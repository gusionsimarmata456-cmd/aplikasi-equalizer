#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="$PWD/tools/jdk"
export ANDROID_SDK_ROOT="$PWD/tools/android-sdk"
export PATH="$JAVA_HOME/bin:$PATH"

BT="$ANDROID_SDK_ROOT/build-tools/34.0.0"
ANDROID_JAR="$ANDROID_SDK_ROOT/platforms/android-34/android.jar"
BUILD="$PWD/build"

rm -rf "$BUILD"
mkdir -p "$BUILD/classes" "$BUILD/dex" "$BUILD/gen"

echo "== aapt2 compile =="
"$BT/aapt2" compile --dir app/res -o "$BUILD/res.zip"

echo "== aapt2 link =="
"$BT/aapt2" link \
  -o "$BUILD/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest app/AndroidManifest.xml \
  -A app/assets \
  --java "$BUILD/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code 10 \
  --version-name 3.4 \
  "$BUILD/res.zip"

echo "== javac =="
find app/src -name '*.java' > "$BUILD/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -nowarn \
  -classpath "$ANDROID_JAR" \
  -d "$BUILD/classes" \
  @"$BUILD/sources.txt"

echo "== d8 =="
JAVA_OPTS="-Xmx512m" "$BT/d8" --release --min-api 26 \
  --lib "$ANDROID_JAR" \
  --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name '*.class')

echo "== package dex =="
cd "$BUILD/dex"
zip -q "$BUILD/unsigned.apk" classes.dex
cd "$OLDPWD"

echo "== zipalign =="
"$BT/zipalign" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "== keystore =="
if [ ! -f debug.keystore ]; then
  keytool -genkeypair -v \
    -keystore debug.keystore \
    -storepass android -keypass android \
    -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

echo "== apksigner sign =="
mkdir -p "$HOME/workspace/your_files/aplikasi-equalizer"
JAVA_OPTS="-Xmx512m" "$BT/apksigner" sign \
  --ks debug.keystore \
  --ks-pass pass:android \
  --key-pass pass:android \
  --ks-key-alias androiddebugkey \
  --out "$HOME/workspace/your_files/aplikasi-equalizer/Aplikasi-Equalizer.apk" \
  "$BUILD/aligned.apk"

echo "DONE"
ls -lh "$HOME/workspace/your_files/aplikasi-equalizer/Aplikasi-Equalizer.apk"
