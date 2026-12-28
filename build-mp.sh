#!/usr/bin/env bash
# 一键构建并收集到 release/：universal → release/，per-ABI → release/splits/
# 用法: ./build-mp.sh            # full + lite + splits + 归档
#       ./build-mp.sh fast       # 只 full + splits
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"

PROPS="-Pmp.abiSplits=true -Pmp.r8Optimize=true"

if [ "${1:-}" == "fast" ]; then
    TASKS="assembleFullRelease"
else
    TASKS="assembleFullRelease assembleLiteRelease"
fi

./gradlew $TASKS $PROPS

# ---- collect into release/ ----
SDK_DIR="$(sed -n 's/^sdk\.dir=//p' local.properties | head -1)"
BT="$(ls -1 "$SDK_DIR/build-tools" | sort -V | tail -1)"
RELEASE_DIR="release"
mkdir -p "$RELEASE_DIR/splits"

collect() { # collect <src-apk> <dest-name>
    local src="$1" dest="$RELEASE_DIR/$2"
    if [[ "$src" == *-unsigned.apk ]]; then
        "$SDK_DIR/build-tools/$BT/zipalign" -f -p 4 "$src" "$src.aligned"
        "$SDK_DIR/build-tools/$BT/apksigner" sign \
            --ks "${DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}" --ks-pass pass:android \
            --ks-key-alias androiddebugkey --out "$dest" "$src.aligned"
        rm -f "$src.aligned"
    else
        cp -f "$src" "$dest"
    fi
    echo "  $(basename "$dest")  $(du -h "$dest" | cut -f1)"
}

echo "---- 收集到 release/ ----"
shopt -s nullglob
collect_variant() { # collect_variant <dir> <flavor> <dest-prefix>
    for apk in "$1"/app-"$2"-*release*.apk; do
        local name="${apk##*/}"; name="${name%-unsigned.apk}"; name="${name%-release}.apk"
        if [[ "$name" == *universal* ]]; then collect "$apk" "$3-release.apk"
        else collect "$apk" "splits/$name"; fi
    done
}
collect_variant app/build/outputs/apk/full/release full MP-Manager-full
if [ "$TASKS" != "assembleFullRelease" ]; then
    collect_variant app/build/outputs/apk/lite/release lite MP-Manager-lite
fi
ls -lt "$RELEASE_DIR"
