#!/usr/bin/env bash
# build.sh — 一键构建，默认直接产出签名 Release APK 到项目根目录的 release/ 文件夹
#
# 用法:
#   ./build.sh          # 全量签名包（默认）→ release/MP-Manager-full-release.apk
#   ./build.sh lite     # lite 签名包      → release/MP-Manager-lite-release.apk
#   ./build.sh debug    # debug 包（不签名）
#
# 签名密钥已写入项目（app/release.keystore），如需覆盖默认密码/别名：
#   RELEASE_STORE_PASSWORD=xxx RELEASE_KEY_ALIAS=xxx RELEASE_KEY_PASSWORD=xxx ./build.sh
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"

BUILD_TYPE="Release"
GRADLE_TASK="assembleFullRelease"
APK_DIR="app/build/outputs/apk/full/release"
DEST_NAME="MP-Manager-full-release.apk"

case "${1:-}" in
    debug)
        BUILD_TYPE="Debug"
        GRADLE_TASK="assembleFullDebug"
        APK_DIR="app/build/outputs/apk/full/debug"
        DEST_NAME="MP-Manager-full-debug.apk"
        ;;
    lite)
        GRADLE_TASK="assembleLiteRelease"
        APK_DIR="app/build/outputs/apk/lite/release"
        DEST_NAME="MP-Manager-lite-release.apk"
        ;;
    ""|full) ;;
    *)
        echo "用法: $0 [full|lite|debug]" >&2
        exit 1
        ;;
esac

# ---- 签名配置（密钥: app/release.keystore，与 packs/pack-ocr/build.gradle 一致）----
if [ "$BUILD_TYPE" == "Release" ]; then
    export RELEASE_STORE_PASSWORD="${RELEASE_STORE_PASSWORD:-000000}"
    export RELEASE_KEY_ALIAS="${RELEASE_KEY_ALIAS:-mido}"
    export RELEASE_KEY_PASSWORD="${RELEASE_KEY_PASSWORD:-000000}"
    if [ ! -f "app/release.keystore" ]; then
        echo "Error: app/release.keystore 不存在！" >&2
        exit 1
    fi
fi

# ---- Android SDK ----
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
if [ ! -d "$ANDROID_HOME" ]; then
    echo "Error: ANDROID_HOME ($ANDROID_HOME) 不存在！" >&2
    exit 1
fi

# ---- 自用语言裁剪: release 只保留英文+简中（库带入的 90+ 语言全裁掉）----
RES_LOCALE_ARGS=""
if [ "$BUILD_TYPE" == "Release" ]; then
    RES_LOCALE_ARGS="-PresLocales=en,zh-rCN"
fi

echo "=========================================="
echo "  Building MP-Manager ($GRADLE_TASK)..."
echo "=========================================="

bash ./gradlew "$GRADLE_TASK" --no-daemon $RES_LOCALE_ARGS

OUTPUT_APK=$(find "$APK_DIR" -name "*.apk" 2>/dev/null | sort | head -1)
if [ -z "$OUTPUT_APK" ] || [ ! -f "$OUTPUT_APK" ]; then
    echo "Error: 未找到输出 APK！" >&2
    exit 1
fi

# ---- 复制到 release/ 文件夹（小写）----
mkdir -p release
DEST="release/$DEST_NAME"
cp "$OUTPUT_APK" "$DEST"

# ---- 验签（仅 Release）----
VERIFY_MSG="Debug 包，跳过验签"
if [ "$BUILD_TYPE" == "Release" ]; then
    APKSIGNER=$(find "$ANDROID_HOME/build-tools" -name apksigner -type f 2>/dev/null | sort -V | tail -1)
    if [ -n "$APKSIGNER" ]; then
        echo "Verifying signature..."
        if "$APKSIGNER" verify --print-certs "$DEST" >/dev/null 2>&1; then
            VERIFY_MSG="签名验证通过"
        else
            echo "Error: APK 验签失败！" >&2
            exit 1
        fi
    else
        VERIFY_MSG="未找到 apksigner，跳过验签"
    fi
fi

echo "=========================================="
echo "  Build SUCCESSFUL! ($VERIFY_MSG)"
echo "  APK saved to: $PROJECT_DIR/$DEST"
echo "  Size: $(du -h "$DEST" | cut -f1)"
# ---- locales 自检（release 应只剩默认+en+zh）----
if [ -n "$RES_LOCALE_ARGS" ]; then
    AAPT2=$(find "$ANDROID_HOME/build-tools" -name aapt2 -type f 2>/dev/null | sort -V | tail -1)
    if [ -n "$AAPT2" ]; then
        echo "  Locales: $("$AAPT2" dump badging "$DEST" 2>/dev/null | grep -oP "locales: '\K[^']*")"
    fi
fi
echo "=========================================="
