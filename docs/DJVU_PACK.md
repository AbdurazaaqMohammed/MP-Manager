# DjVuLibre runtime pack

The app downloads two pinned archives after user consent.
Each archive contains four ABIs with 16 KiB segment alignment.
The app verifies each archive size and SHA-256 before extraction.
The pack directory version prevents reuse of the earlier incompatible libraries.

The source comes from [axet/android-djvulibre](https://gitlab.com/axet/android-djvulibre).
The source revision is `f1457a41d9c7259fb6710bb7162dd2751cdeb400`.
The build uses NDK `29.0.14206865`, CMake `3.22.1`, and static C++ runtime libraries.
The source archive contains the complete upstream source, file hashes, build script, and GPL version 3 license.

Build the pack from the repository:

```powershell
python tools/build-djvu-pack.py --sdk "$env:LOCALAPPDATA/Android/Sdk"
```

Extract the source archive and rebuild from its root:

```powershell
python tools/build-djvu-pack.py --sdk "$env:LOCALAPPDATA/Android/Sdk" --source upstream
```

Read the output manifest for the sizes and SHA-256 values.
Upload new assets with new names to the `tool-packs-v1` release.
Update the pins in `DjvuPack.java` after verification.
Do not replace existing pinned release assets.

The clean source archive rebuild produced identical hashes for all three artifacts on Windows.
The API 36 device passed consent, verified download, and real page rendering.
The API 37 device passed the same two tests with 16 KiB memory pages.
The tests used the isolated `.editorregression` package.
ARM libraries passed build and segment checks; this review did not execute them on ARM devices.
