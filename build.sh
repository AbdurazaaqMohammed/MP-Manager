#!/usr/bin/env bash
# Build MP-Manager and collect the APK(s) into ./release/.
#
# Works on desktop Linux (this repo's CI/dev boxes) and still tolerates the
# Termux on-device layout the script originally targeted: environment paths
# are only defaulted when unset, the Android SDK is located from
# local.properties / ANDROID_HOME / ANDROID_SDK_ROOT / the well-known
# /opt/android-sdk, and every device-specific directory is created on demand.
#
# Usage:
#   ./build.sh              # full debug APK
#   ./build.sh release      # full release APK
#   ./build.sh release lite # lite release APK
#   ./build.sh debug lite   # lite debug APK
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"

# ---------------------------------------------------------------- environment
# Termux on-device defaults (only applied when the vars are not already set,
# so desktop Linux environments are untouched).
if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ] && [ -d "/data/user/0/com.agy/files/android-sdk" ]; then
    export ANDROID_HOME="/data/user/0/com.agy/files/android-sdk"
fi
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$PROJECT_DIR/.gradle-home}"
if [ -z "${JAVA_TOOL_OPTIONS:-}" ] && [ -d "/data/user/0/com.agy/files/usr/tmp" ]; then
    export JAVA_TOOL_OPTIONS="-Djava.io.tmpdir=/data/user/0/com.agy/files/usr/tmp -Duser.home=/data/user/0/com.agy/files"
    mkdir -p /data/user/0/com.agy/files/usr/tmp
fi

# Locate the SDK for Gradle: local.properties wins, then env, then /opt/sdk.
SDK_DIR=""
if [ -f local.properties ] && grep -q '^sdk.dir=' local.properties; then
    SDK_DIR="$(sed -n 's/^sdk\.dir=//p' local.properties | head -1)"
fi
SDK_DIR="${SDK_DIR:-${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}}"
if [ ! -d "$SDK_DIR" ]; then
    echo "Error: Android SDK not found (looked at local.properties, ANDROID_HOME, ANDROID_SDK_ROOT, /opt/android-sdk)." >&2
    echo "Set sdk.dir in local.properties or export ANDROID_HOME." >&2
    exit 1
fi
# Persist the discovered SDK so Gradle picks it up even without env vars.
if ! grep -q '^sdk.dir=' local.properties 2>/dev/null; then
    echo "sdk.dir=$SDK_DIR" > local.properties
fi

# ---------------------------------------------------------------- flavor/type
BUILD_TYPE="Debug"
FLAVOR="full"
GRADLE_TASK="assembleFullDebug"
APK_DIR="app/build/outputs/apk/full/debug"
OUT_PREFIX="MP-Manager-debug.apk"

if [ "${1:-}" == "release" ]; then
    BUILD_TYPE="Release"
    GRADLE_TASK="assembleFullRelease"
    APK_DIR="app/build/outputs/apk/full/release"
    OUT_PREFIX="MP-Manager-release.apk"
elif [ "${1:-}" != "debug" ] && [ -n "${1:-}" ]; then
    echo "Error: first argument must be 'debug' or 'release' (got: '$1')." >&2
    exit 1
fi

if [ "${2:-}" == "lite" ]; then
    FLAVOR="lite"
    GRADLE_TASK="assemble${FLAVOR^}${BUILD_TYPE}"
    APK_DIR="app/build/outputs/apk/lite/${1,,}"
    OUT_PREFIX="MP-Manager-lite-${1,,}.apk"
elif [ -n "${2:-}" ]; then
    echo "Error: second argument must be 'lite' (got: '$2')." >&2
    exit 1
fi

# ---------------------------------------------------------------- build
echo "=========================================="
echo "  Building MP-Manager ($FLAVOR $BUILD_TYPE)..."
echo "=========================================="

GRADLE_CMD="./gradlew"
if [ -d "/data/user/0/com.agy/files" ] && command -v bash >/dev/null; then
    : # Termux: keep plain ./gradlew invocation (no daemon on device)
    GRADLE_CMD="bash ./gradlew --no-daemon"
fi
$GRADLE_CMD "$GRADLE_TASK"

# ---------------------------------------------------------------- collect
RELEASE_DIR="$PROJECT_DIR/release"
mkdir -p "$RELEASE_DIR"

DEST="$RELEASE_DIR/$OUT_PREFIX"
OUTPUT_APK=$(find "$APK_DIR" -name "*.apk" 2>/dev/null | head -1)

if [ -f "$OUTPUT_APK" ]; then
    cp -f "$OUTPUT_APK" "$DEST"
    echo "=========================================="
    echo "  Build SUCCESSFUL!"
    echo "  APK copied to: $DEST"
    echo "  Size: $(du -h "$DEST" | cut -f1)"
    echo "=========================================="

    # Keep phone storage in check; harmless on desktop.
    rm -rf app/build/intermediates app/build/tmp
else
    echo "Error: Output APK not found in $APK_DIR!" >&2
    exit 1
fi
