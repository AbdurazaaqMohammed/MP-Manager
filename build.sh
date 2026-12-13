#!/usr/bin/env bash
# Build MP-Manager and collect the APK(s) into ./release/.
#
# Runs both on desktop Linux and inside Termux on the build phone: the
# Termux layout (SDK under /data/user/0/com.agy, tmp redirect, no gradle
# daemon) is detected and applied automatically, and on the phone the
# finished APK is additionally copied to /storage/emulated/0/Download so
# it is installable straight from the Android UI. On desktop the APK
# lands only in ./release.
#
# Usage:
#   ./build.sh              # full release APK (default)
#   ./build.sh lite         # lite release APK
#   ./build.sh debug        # full debug APK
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
# Release is the default; "debug" as the first argument opts out.
BUILD_TYPE="Release"
FLAVOR="full"
GRADLE_TASK="assembleFullRelease"
APK_DIR="app/build/outputs/apk/full/release"
OUT_PREFIX="MP-Manager-release.apk"

if [ "${1:-}" == "debug" ]; then
    BUILD_TYPE="Debug"
    GRADLE_TASK="assembleFullDebug"
    APK_DIR="app/build/outputs/apk/full/debug"
    OUT_PREFIX="MP-Manager-debug.apk"
elif [ -n "${1:-}" ] && [ "${1:-}" != "lite" ]; then
    echo "Error: first argument must be 'debug' or 'lite' (got: '$1')." >&2
    exit 1
fi

if [ "${1:-}" == "lite" ] || [ "${2:-}" == "lite" ]; then
    FLAVOR="lite"
    GRADLE_TASK="assembleLite${BUILD_TYPE}"
    APK_DIR="app/build/outputs/apk/lite/${BUILD_TYPE,,}"
    OUT_PREFIX="MP-Manager-lite-${BUILD_TYPE,,}.apk"
elif [ -n "${2:-}" ]; then
    echo "Error: second argument must be 'lite' (got: '$2')." >&2
    exit 1
fi

# ---------------------------------------------------------------- build
echo "=========================================="
echo "  Building MP-Manager ($FLAVOR $BUILD_TYPE)..."
echo "=========================================="

# The repo ships its release keystore at app/release.keystore (PKCS12,
# password 000000, alias mido — recorded in commit 2326d04d's build.gradle).
# build.gradle finds the file but leaves storePassword empty unless these
# are set, silently producing an unsigned APK; export them so release
# builds sign with the project key. Override externally if desired.
if [ "$BUILD_TYPE" == "Release" ] && [ -z "${RELEASE_STORE_PASSWORD:-}" ]; then
    export RELEASE_STORE_PASSWORD="${RELEASE_STORE_PASSWORD:-000000}"
    export RELEASE_KEY_ALIAS="${RELEASE_KEY_ALIAS:-mido}"
    export RELEASE_KEY_PASSWORD="${RELEASE_KEY_PASSWORD:-000000}"
fi

GRADLE_CMD="./gradlew"
if [ -d "/data/user/0/com.agy/files" ] && command -v bash >/dev/null; then
    : # Termux: keep plain ./gradlew invocation (no daemon on device)
    GRADLE_CMD="bash ./gradlew --no-daemon"
fi
$GRADLE_CMD "$GRADLE_TASK"

# ---------------------------------------------------------------- collect
# Release builds come out unsigned when no release.keystore is present
# (build.gradle skips the signingConfig silently); Android refuses to
# install unsigned APKs, so sign with the debug key as a fallback. A real
# release.keystore in the project root still wins because Gradle signs the
# APK itself in that case and the fallback is skipped.
RELEASE_DIR="$PROJECT_DIR/release"
mkdir -p "$RELEASE_DIR"

DESTS=("$RELEASE_DIR/$OUT_PREFIX")

if [ -d "/data/user/0/com.agy/files" ] && [ -d "/storage/emulated/0/Download" ]; then
    DESTS+=("/storage/emulated/0/Download/$OUT_PREFIX")
fi

OUTPUT_APK=$(find "$APK_DIR" -name "*.apk" 2>/dev/null | head -1)

if [ -f "$OUTPUT_APK" ]; then
    if [ "$BUILD_TYPE" == "Release" ] && [[ "$OUTPUT_APK" == *-unsigned.apk ]]; then
        DEBUG_KS="${DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}"
        if [ ! -f "$DEBUG_KS" ]; then
            # Any gradle debug build generates it; do it explicitly if absent.
            $GRADLE_CMD ":app:assembleLiteDebug" >/dev/null 2>&1 || true
        fi
        if [ -f "$DEBUG_KS" ]; then
            BT="$(ls -1 "$SDK_DIR/build-tools" | sort -V | tail -1)"
            echo "Signing unsigned release APK with the debug key ($DEBUG_KS)..."
            "$SDK_DIR/build-tools/$BT/zipalign" -f -p 4 "$OUTPUT_APK" "$OUTPUT_APK.aligned"
            "$SDK_DIR/build-tools/$BT/apksigner" sign \
                --ks "$DEBUG_KS" --ks-pass pass:android \
                --ks-key-alias androiddebugkey \
                --out "$OUTPUT_APK.signed" "$OUTPUT_APK.aligned"
            rm -f "$OUTPUT_APK" "$OUTPUT_APK.aligned"
            mv "$OUTPUT_APK.signed" "$OUTPUT_APK"
            echo "  Signed (debug key — sideload only; a real release.keystore replaces this)."
        else
            echo "WARNING: no debug keystore found; the release APK stays UNSIGNED and will not install." >&2
        fi
    fi

    for DEST in "${DESTS[@]}"; do
        cp -f "$OUTPUT_APK" "$DEST"
        echo "  APK copied to: $DEST"
    done
    echo "=========================================="
    echo "  Build SUCCESSFUL!"
    echo "  Size: $(du -h "${DESTS[0]}" | cut -f1)"
    echo "=========================================="

    # Keep phone storage in check; harmless on desktop.
    rm -rf app/build/intermediates app/build/tmp
else
    echo "Error: Output APK not found in $APK_DIR!" >&2
    exit 1
fi
