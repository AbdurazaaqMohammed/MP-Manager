# Release APK Installation Guide

This document explains which APK variant to install on which device.
The build can emit one universal APK and one APK per ABI.

## Pick your APK

Find your phone CPU architecture first. Most phones made after 2019
use `arm64-v8a`. If you do not know it, install the universal APK.

| File | Size | Who installs it |
|---|---:|---|
| `app-full-arm64-v8a-release.apk` | 21.7 MiB | Almost every modern phone. This is the recommended download. |
| `app-full-armeabi-v7a-release.apk` | 21.6 MiB | Very old phones (32-bit ARM, roughly before 2017). |
| `app-full-x86_64-release.apk` | 21.8 MiB | Emulators and x86 tablets. |
| `app-full-x86-release.apk` | 21.8 MiB | Old 32-bit x86 devices and 32-bit only emulator images. |
| `app-full-universal-release.apk` | 24.3 MiB | Anyone who cannot identify their CPU, or who manages one file for many devices. |

The per-ABI APKs are about 2.6 MiB smaller than the universal APK.
Each per-ABI APK contains only the native libraries for one ABI. The
universal APK contains all four.

## Install steps

1. Download the APK that matches your device from the table above.
2. Open the file and confirm the install prompt.
3. If Android blocks the install, allow install from this source in
   the system settings, then retry.

WARNING: Do not install an APK from an unknown mirror. Use the
GitHub release page for this project.

## Check which APK you already have

Open the app, then go to Settings, then About, then Version. The
version string is the same for every variant. The variant is visible
in the APK file name only, so keep the file name when you archive a
copy.

## Build these APKs yourself

Run this command from the repository root:

```bash
./gradlew assembleFullRelease -Pmp.abiSplits=true -x lint
```

This emits the universal APK and all four per-ABI APKs into
`app/build/outputs/apk/full/release/`. See
`docs/RELEASE_OPTIMIZATION.md` for the size levers, including the
optional `-Pmp.r8Optimize=true` deep optimization pass.
