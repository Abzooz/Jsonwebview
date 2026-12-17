#!/bin/bash
# بناء APK يدوياً بدون Gradle: javac + aapt2 + d8 + apksigner
set -e
SDK="${ANDROID_SDK_ROOT:-$HOME/android-sdk}"
BT="$SDK/build-tools/34.0.0"
PLATFORM_JAR="$SDK/platforms/android-35/android.jar"
cd "$(dirname "$0")"

rm -rf build/classes build/dex
mkdir -p build/classes build/dex assets
cp -f ../lottie-viewer/index.html assets/index.html

echo "== compile java =="
javac --release 8 -encoding UTF-8 -cp "$PLATFORM_JAR" -d build/classes src/com/lottie/gallery/*.java

echo "== dex =="
"$BT/d8" --lib "$PLATFORM_JAR" --min-api 26 --no-minify --output build/dex build/classes/com/lottie/gallery/*.class

echo "== link resources/assets =="
"$BT/aapt2" link -o build/app-unsigned.apk \
  -I "$PLATFORM_JAR" \
  --manifest AndroidManifest.xml \
  --asset-dir assets \
  --min-sdk-version 26 --target-sdk-version 34

echo "== add dex =="
python3 -c "import zipfile; z=zipfile.ZipFile('build/app-unsigned.apk','a'); z.write('build/dex/classes.dex','classes.dex'); z.close()"

echo "== align + sign =="
"$BT/zipalign" -f 4 build/app-unsigned.apk build/app-aligned.apk
if [ ! -f build/debug.keystore ]; then
  keytool -genkeypair -keystore build/debug.keystore -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks build/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out app-debug.apk build/app-aligned.apk
"$BT/apksigner" verify app-debug.apk
ls -lh app-debug.apk
echo "APK جاهز: lottie-app/app-debug.apk"
