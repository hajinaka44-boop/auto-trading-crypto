#!/usr/bin/env bash
# Build APK tanpa Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-$HOME/workspace/tools/android-sdk}"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT_DIR="$HOME/workspace/your_files/auto-trading-android"
BUILD=build
export JAVA_OPTS="${JAVA_OPTS:--Xmx512m}"
if [ -z "${JAVA_HOME:-}" ] && [ -x "$HOME/workspace/tools/jdk17/bin/java" ]; then
  export JAVA_HOME="$HOME/workspace/tools/jdk17"
fi
[ -n "${JAVA_HOME:-}" ] && export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p "$BUILD/classes" "$BUILD/dex" "$OUT_DIR"

# Keystore rilis pribadi (dibuat sekali; WAJIB sama untuk update berikutnya)
if [ ! -f release.keystore ]; then
  keytool -genkeypair -keystore release.keystore -alias autotrading \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "${KS_PASS:?set KS_PASS}" -keypass "${KS_PASS}" \
    -dname "CN=Auto Trading Crypto Gold, O=Astro, C=ID"
  echo "Keystore baru dibuat: release.keystore (backup file ini!)"
fi

"$BT/aapt2" compile --dir res -o "$BUILD/res.zip"
"$BT/aapt2" link -o "$BUILD/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml "$BUILD/res.zip" \
  --min-sdk-version 26 --target-sdk-version 34

find src -name '*.java' > "$BUILD/sources.txt"
javac -encoding UTF-8 --release 11 -classpath "$ANDROID_JAR" \
  -d "$BUILD/classes" @"$BUILD/sources.txt"

"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name '*.class')

cp "$BUILD/unsigned.apk" "$BUILD/with-dex.apk"
(cd "$BUILD/dex" && zip -q ../with-dex.apk classes.dex)
"$BT/zipalign" -f 4 "$BUILD/with-dex.apk" "$BUILD/aligned.apk"
"$BT/apksigner" sign --ks release.keystore --ks-pass "pass:${KS_PASS:?set KS_PASS}" \
  --key-pass "pass:${KS_PASS}" --out "$OUT_DIR/auto-trading-crypto-gold.apk" "$BUILD/aligned.apk"

"$BT/apksigner" verify --verbose "$OUT_DIR/auto-trading-crypto-gold.apk"
"$BT/aapt2" dump badging "$OUT_DIR/auto-trading-crypto-gold.apk" > "$BUILD/badging.txt"
head -5 "$BUILD/badging.txt"
ls -lh "$OUT_DIR/auto-trading-crypto-gold.apk"
echo "APK jadi: $OUT_DIR/auto-trading-crypto-gold.apk"
