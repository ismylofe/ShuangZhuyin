#!/usr/bin/env bash
# Builds dist/ZhuyinKeyboard.apk without Gradle / Android Studio.
# Needs: JDK 17+, aapt, dalvik-exchange (dx), zipalign, apksigner
#   (Ubuntu: apt install aapt dalvik-exchange zipalign apksigner)
# and an Android platform android.jar (API 34) at tools/android.jar.
set -euo pipefail
cd "$(dirname "$0")"

ANDROID_JAR=${ANDROID_JAR:-tools/android.jar}
KEYSTORE=${KEYSTORE:-keystore/zhuyin.jks}
# Keystore password: $KS_PASS, else keystore/ks_pass.txt (kept out of git), else a
# default for a brand-new local key.
if [ -z "${KS_PASS:-}" ] && [ -f keystore/ks_pass.txt ]; then KS_PASS=$(cat keystore/ks_pass.txt); fi
KS_PASS=${KS_PASS:-android}
SRC=app/src/main
B=build

if [ ! -f "$ANDROID_JAR" ]; then
  echo "Downloading android.jar (API 34)..."
  curl -L -o "$ANDROID_JAR" https://raw.githubusercontent.com/Sable/android-platforms/master/android-34/android.jar
fi

if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -alias zhuyin -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Zhuyin Keyboard, O=Personal, C=TW" >/dev/null
fi

rm -rf "$B" && mkdir -p "$B/gen" "$B/classes" dist

echo "[1/5] aapt: resources + R.java"
aapt package -f -m -J "$B/gen" -M "$SRC/AndroidManifest.xml" -S "$SRC/res" -A "$SRC/assets" \
  -I "$ANDROID_JAR" -F "$B/unsigned.apk"

echo "[2/5] javac"
javac --release 8 -encoding UTF-8 -Xlint:-options -nowarn -classpath "$ANDROID_JAR" -d "$B/classes" \
  $(find "$SRC/java" "$B/gen" -name '*.java')

echo "[3/5] dx -> classes.dex"
dalvik-exchange --dex --min-sdk-version=24 --output="$B/classes.dex" "$B/classes"

echo "[4/5] package + zipalign"
(cd "$B" && aapt add -f unsigned.apk classes.dex >/dev/null)
zipalign -f -p 4 "$B/unsigned.apk" "$B/aligned.apk"

echo "[5/5] sign"
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --min-sdk-version 24 --v4-signing-enabled false --out dist/ZhuyinKeyboard.apk "$B/aligned.apk"
apksigner verify dist/ZhuyinKeyboard.apk
ls -lh dist/ZhuyinKeyboard.apk
