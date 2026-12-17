#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
if [[ -z "$sdk" ]]; then printf '%s\n' 'Set ANDROID_SDK_ROOT to your Android SDK.' >&2; exit 2; fi
bt="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-35/android.jar"
if [[ ! -x "$bt/aapt2" || ! -f "$platform" || ! -f "$bt/core-lambda-stubs.jar" ]]; then
 printf '%s\n' 'Install Android SDK Platform 35 and Build Tools 35.0.0 using sdkmanager.' >&2; exit 2
fi
rm -rf build/classes build/dex
mkdir -p build/classes build/dex
"$bt/aapt2" compile --dir res -o build/resources.zip
"$bt/aapt2" link -I "$platform" --manifest AndroidManifest.xml -o build/unsigned.apk build/resources.zip
find src -type f -name '*.java' | LC_ALL=C sort > build/sources.args
javac -source 8 -target 8 -encoding UTF-8 -proc:none -bootclasspath "$platform:$bt/core-lambda-stubs.jar" -d build/classes @build/sources.args
jar --create --file build/classes.jar -C build/classes .
"$bt/d8" --min-api 29 --lib "$platform" --output build/dex build/classes.jar
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$bt/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [[ ! -f build/review-signing.p12 ]]; then
 od -An -N24 -tx1 /dev/urandom | tr -d ' \n' > build/review-signing-pass
 keytool -genkeypair -alias review -keyalg RSA -keysize 2048 -validity 1000 -keystore build/review-signing.p12 -storetype PKCS12 -storepass:file build/review-signing-pass -dname 'CN=Local Zoom Review Only'
fi
"$bt/apksigner" sign --ks build/review-signing.p12 --ks-pass file:build/review-signing-pass --v4-signing-enabled false --out build/gps-camera-zoom-review.apk build/aligned.apk
"$bt/apksigner" verify --min-sdk-version 29 --verbose build/gps-camera-zoom-review.apk
"$bt/aapt2" dump badging build/gps-camera-zoom-review.apk | sed -n '1,12p'
printf '%s\n' 'Created build/gps-camera-zoom-review.apk'
