#!/usr/bin/env bash
set -euo pipefail
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/android-sdk}}"
BT="$SDK/build-tools/34.0.0"
PLATFORM_JAR="$SDK/platforms/android-35/android.jar"
cd "$(dirname "$0")"
for tool in "$BT/d8" "$BT/aapt2" "$BT/zipalign" "$BT/apksigner" "$PLATFORM_JAR"; do
  [ -e "$tool" ] || { echo "Missing Android SDK component: $tool" >&2; exit 1; }
done
rm -rf build/classes build/dex build/app-unsigned.apk build/app-aligned.apk assets
mkdir -p build/classes build/dex assets
cp ../lottie-viewer/index.html assets/index.html
echo "== Compile Java =="
javac --release 8 -encoding UTF-8 -cp "$PLATFORM_JAR" -d build/classes src/com/lottie/gallery/*.java
echo "== DEX =="
"$BT/d8" --lib "$PLATFORM_JAR" --min-api 26 --output build/dex build/classes/com/lottie/gallery/*.class
echo "== Package manifest and HTML assets =="
"$BT/aapt2" link -o build/app-unsigned.apk -I "$PLATFORM_JAR" --manifest AndroidManifest.xml -A assets --min-sdk-version 26 --target-sdk-version 34
python3 - <<'PY'
import zipfile
with zipfile.ZipFile("build/app-unsigned.apk","a",compression=zipfile.ZIP_DEFLATED) as z:
    z.write("build/dex/classes.dex","classes.dex")
PY
echo "== Align and sign =="
"$BT/zipalign" -f 4 build/app-unsigned.apk build/app-aligned.apk
if [ ! -f build/debug.keystore ]; then
  keytool -genkeypair -keystore build/debug.keystore -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -storepass android -keypass android -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks build/debug.keystore --ks-pass pass:android --key-pass pass:android --out app-debug.apk build/app-aligned.apk
"$BT/apksigner" verify --verbose app-debug.apk
"$BT/aapt2" dump badging app-debug.apk | head -n 5
ls -lh app-debug.apk
