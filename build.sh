#!/data/data/com.termux/files/usr/bin/bash
# Masud Studio Builder - one command APK build for Termux
# Usage: bash build.sh
# Output: app/build/outputs/apk/debug/*.apk (also copied to Download)

set -euo pipefail
trap 'echo "[masud] FAILED (exit code $?) at line $LINENO" >&2' ERR

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$PROJECT_DIR"

GRADLE_VERSION="8.2"
ANDROID_PLATFORM="34"
BUILD_TOOLS="34.0.0"
SDK_DIR="$HOME/android-sdk"
TOOLS_DIR="$HOME/.masud-tools"
OUT_DIR="/storage/emulated/0/Download"
CMDLINE_URL="https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"

log()  { echo "[masud] $*"; }
fail() { echo "[masud] ERROR: $*" >&2; exit 1; }

# 1. Termux packages
log "Step 1/6: Termux packages check"
MISSING=""
command -v java  >/dev/null 2>&1 || MISSING="$MISSING openjdk-17"
command -v aapt2 >/dev/null 2>&1 || MISSING="$MISSING aapt2"
command -v unzip >/dev/null 2>&1 || MISSING="$MISSING unzip"
command -v wget  >/dev/null 2>&1 || MISSING="$MISSING wget"
if [ -n "$MISSING" ]; then
    log "installing:$MISSING"
    pkg install -y $MISSING || fail "pkg install failed"
fi

PREFIX_DIR="${PREFIX:-/data/data/com.termux/files/usr}"
JAVA_HOME="$PREFIX_DIR/lib/jvm/java-17-openjdk"
if [ ! -d "$JAVA_HOME" ]; then
    JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"
fi
export JAVA_HOME
AAPT2="$(command -v aapt2)"
log "JAVA_HOME=$JAVA_HOME"
log "aapt2=$AAPT2"

if [ ! -d "$OUT_DIR" ]; then
    log "WARNING: Download folder dekha jachhe na. 'termux-setup-storage' ekbar chalao. APK project folder-e thakbe."
fi

# 2. Android SDK
log "Step 2/6: Android SDK"
SDKMANAGER="$SDK_DIR/cmdline-tools/latest/bin/sdkmanager"
if [ ! -x "$SDKMANAGER" ]; then
    log "Android command-line tools download hocche"
    TMP="$(mktemp -d)"
    wget -q "$CMDLINE_URL" -O "$TMP/cmdtools.zip" || fail "command-line tools download failed (internet check koro)"
    unzip -q "$TMP/cmdtools.zip" -d "$TMP/x"
    mkdir -p "$SDK_DIR/cmdline-tools"
    rm -rf "$SDK_DIR/cmdline-tools/latest"
    mv "$TMP/x/cmdline-tools" "$SDK_DIR/cmdline-tools/latest"
    rm -rf "$TMP"
fi

if [ ! -d "$SDK_DIR/platforms/android-$ANDROID_PLATFORM" ] || [ ! -d "$SDK_DIR/build-tools/$BUILD_TOOLS" ] || [ ! -d "$SDK_DIR/platform-tools" ]; then
    log "SDK packages install hocche (prothombar onek boro, opekkha koro)"
    yes | bash "$SDKMANAGER" --licenses >/dev/null 2>&1 || true
    bash "$SDKMANAGER" "platform-tools" "platforms;android-$ANDROID_PLATFORM" "build-tools;$BUILD_TOOLS" || fail "sdkmanager failed"
fi

echo "sdk.dir=$SDK_DIR" > local.properties

# 3. Gradle (local install, no wrapper needed)
log "Step 3/6: Gradle $GRADLE_VERSION"
GRADLE_BIN="$TOOLS_DIR/gradle-$GRADLE_VERSION/bin/gradle"
if [ ! -x "$GRADLE_BIN" ]; then
    mkdir -p "$TOOLS_DIR"
    log "Gradle $GRADLE_VERSION download hocche"
    wget -q "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" -O "$TOOLS_DIR/gradle.zip" || fail "Gradle download failed"
    unzip -q -o "$TOOLS_DIR/gradle.zip" -d "$TOOLS_DIR"
    rm -f "$TOOLS_DIR/gradle.zip"
fi
[ -x "$GRADLE_BIN" ] || fail "Gradle install holo na: $GRADLE_BIN"
export GRADLE_OPTS="-Dorg.gradle.native=false"

# 4. Build
rm -f app/build/outputs/apk/debug/*.apk
log "Step 4/6: debug APK build (prothombar 10-20 min lagte pare)"
bash "$GRADLE_BIN" --no-daemon assembleDebug -Pandroid.aapt2FromMavenOverride="$AAPT2"

# 5. Verify APK
log "Step 5/6: APK verify"
APK="$(ls -t app/build/outputs/apk/debug/*.apk 2>/dev/null | head -n 1 || true)"
[ -n "$APK" ] && [ -s "$APK" ] || fail "APK pawa jay ni (app/build/outputs/apk/debug)"

# 6. Copy to Download
log "Step 6/6: Download-e copy"
if cp -f "$APK" "$OUT_DIR/" 2>/dev/null; then
    log "Copy holo: $OUT_DIR/$(basename "$APK")"
else
    log "WARNING: Download-e copy hoy nai. 'termux-setup-storage' chalao. APK ekhane: $PROJECT_DIR/$APK"
fi

log "SUCCESS: $APK"
