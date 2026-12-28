#!/usr/bin/env bash
set -euo pipefail

SDK="/opt/android-sdk"
BUILD_TOOLS="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
APP_DIR="/home/antigravity/vlc-amusicas-sync/android-app"
BUILD_DIR="$APP_DIR/build"
DIST_DIR="/home/antigravity/vlc-amusicas-sync/dist"

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR"/{compiled_res,gen,classes,dex} "$DIST_DIR"

echo "[1/4] Compilando recursos XML com aapt2..."
"$BUILD_TOOLS/aapt2" compile --dir "$APP_DIR/res" -o "$BUILD_DIR/compiled_res/res.zip"
"$BUILD_TOOLS/aapt2" link \
  -I "$PLATFORM" \
  --manifest "$APP_DIR/AndroidManifest.xml" \
  --java "$BUILD_DIR/gen" \
  -o "$BUILD_DIR/unaligned.apk" \
  "$BUILD_DIR/compiled_res/res.zip"

echo "[2/4] Compilando Java com javac..."
find "$APP_DIR/src" "$BUILD_DIR/gen" -name "*.java" > "$BUILD_DIR/sources.txt"
javac --release 11 -cp "$PLATFORM" -d "$BUILD_DIR/classes" @"$BUILD_DIR/sources.txt"

echo "[3/4] Convertendo bytecode para DEX com d8..."
find "$BUILD_DIR/classes" -name "*.class" > "$BUILD_DIR/classes.txt"
"$BUILD_TOOLS/d8" --lib "$PLATFORM" --min-api 26 --output "$BUILD_DIR/dex" @"$BUILD_DIR/classes.txt"

echo "[4/4] Empacotando, alinhando e assinando APK..."
(cd "$BUILD_DIR/dex" && zip -uj "$BUILD_DIR/unaligned.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 "$BUILD_DIR/unaligned.apk" "$BUILD_DIR/aligned.apk"

if [ ! -f "$APP_DIR/release.keystore" ]; then
  keytool -genkeypair -v \
    -keystore "$APP_DIR/release.keystore" \
    -storepass vlcsync123 -keypass vlcsync123 \
    -alias vlcsync -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=AMusicasSync, OU=Media, O=AMusicas, L=BR, ST=BR, C=BR"
fi

"$BUILD_TOOLS/apksigner" sign \
  --ks "$APP_DIR/release.keystore" \
  --ks-pass pass:vlcsync123 \
  --key-pass pass:vlcsync123 \
  --out "$DIST_DIR/AMusicas-VLC-Sync.apk" \
  "$BUILD_DIR/aligned.apk"

"$BUILD_TOOLS/apksigner" verify -v "$DIST_DIR/AMusicas-VLC-Sync.apk"
ls -lh "$DIST_DIR/AMusicas-VLC-Sync.apk"
