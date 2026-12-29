# Cortex runtime (third-party)

Vendored binaries, taken verbatim from upstream. Nothing here is modified.

| item | value |
| --- | --- |
| project | Cortex — https://github.com/ssfuisu/cortex |
| version | 1.40.2 (`cortex-runtime-1.40.2.zip`) |
| licence | Apache-2.0 (`LICENSE`), plus a BSD-licensed Zstandard decoder inside `libcortex-pty.so` (`LICENSE.zstd`) |

## What is vendored where

- `app/src/main/jniLibs/arm64-v8a/libcortex-{run,pty,exec,hook}.so`
- `app/src/main/jniLibs/armeabi-v7a/libcortex-{run,pty,exec,hook}.so`
- `app/src/main/java/org/cortex/terminal/pty/PtyNative.java` — the JNI declarations from the same
  archive. The class and package names are part of the library ABI (`System.loadLibrary` plus fixed
  native method signatures), so they must not be renamed or moved.

Cortex's own app, desktop and rootfs are not part of this package. `docs/CORTEX_RUNTIME.md`
describes how this app drives the runtime.

## Updating

Download the new `cortex-runtime-VERSION.zip`, replace the eight libraries and `PtyNative.java`,
then re-check `CortexRuntime` for any changed option or library name. Cortex's `docs/embedding.md`
is the authoritative description of the interface.