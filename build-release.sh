#!/usr/bin/env bash
# build-release.sh - local-only release build script for MP-Manager.
# Not for CI. Contains signing material; do not commit.
set -euo pipefail

# Local signing material (release.keystore, alias mido, password 000000).
# Only exported inside this script; never written to the repository.
export RELEASE_STORE_FILE="release.keystore"        # resolved against app/
export RELEASE_STORE_PASSWORD="000000"
export RELEASE_KEY_ALIAS="mido"
export RELEASE_KEY_PASSWORD="000000"

cd "$(dirname "$0")"

# Fit for the MuPDF AAR is served from ~/.m2 first (see settings.gradle);
# keep it installed or the flaky maven.ghostscript.com source is hit again.

# Chinese ships from translations/zh/values-zh-rCN directly (see
# app/build.gradle sourceSets); no mirror step is needed.

# Split build: one universal APK plus four per-ABI APKs, matching the
# release/ layout below. See gradle/release-optimization.gradle.
./gradlew assembleFullRelease -Pmp.abiSplits=true -Pmp.r8Optimize=true -x lint

OUT=release
SPLITS="$OUT/splits"
mkdir -p "$SPLITS"

REL_DIR=app/build/outputs/apk/full/release

copy_universal() {
  local apk
  apk=$(ls "$REL_DIR"/app-full-universal-release.apk 2>/dev/null | head -1)
  if [ -z "$apk" ]; then
    echo "ERROR: no universal release APK in $REL_DIR" >&2
    exit 1
  fi
  cp "$apk" "$OUT/MP-Manager-full-release.apk"
  echo "copied: $OUT/MP-Manager-full-release.apk ($(du -h "$OUT/MP-Manager-full-release.apk" | cut -f1))"
}

copy_splits() {
  local apk abi
  for apk in "$REL_DIR"/app-full-*-release.apk; do
    [ -f "$apk" ] || continue
    case "$apk" in *universal*) continue ;; esac
    abi=${apk##*app-full-}; abi=${abi%-release.apk}
    cp "$apk" "$SPLITS/app-full-$abi-release.apk"
    echo "copied: $SPLITS/app-full-$abi-release.apk ($(du -h "$SPLITS/app-full-$abi-release.apk" | cut -f1))"
  done
}

copy_universal
copy_splits

# Verify each APK against the keystore certificate fingerprint.
APKSIGNER="$(find /opt/android-sdk /usr/lib/android-sdk -name apksigner -type f 2>/dev/null | head -1 || true)"
EXPECT="491faec7068273194bd602176470b6e50aabb373a33854baddb5c8f9c9dbdc7e"
for apk in "$OUT"/MP-Manager-full-release.apk "$SPLITS"/app-full-*-release.apk; do
  got="$("$APKSIGNER" verify --print-certs "$apk" 2>/dev/null \
        | awk '/SHA-256 digest/{print tolower($NF); exit}')"
  if [ "$got" = "$EXPECT" ]; then
    echo "OK   $(basename "$apk") signed by mido cert"
  else
    echo "FAIL $(basename "$apk") cert mismatch (got: ${got:-none})" >&2
    exit 1
  fi
done

echo "done: $OUT/ (universal + $SPLITS/)"
