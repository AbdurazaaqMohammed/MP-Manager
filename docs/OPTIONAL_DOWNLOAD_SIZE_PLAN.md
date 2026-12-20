# Optional-download size plan — candidates beyond Rive

Status update 2026-12-20: quick win one of three shipped. The release
build now enables ABI splits plus R8 deep optimization
(`-Pmp.abiSplits=true -Pmp.r8Optimize=true`). Measured on 1.1.4-14:
universal 25.77 to 24.34 MiB, arm64-v8a 21.71 MiB. Quick wins two and
three, and candidates C4, C5, and C6, stay open.

Baseline: full-flavor universal release APK **45.223 MiB** (compressed
entries 44.915) at `cccfcb06`. Rive conversion (this change) removes
`librive-android.so` (~10.3 MiB compressed universal; classes and the
vendored `libc++_shared.so` stay). The candidates below are measured on
that baseline; each needs maintainer-hosted release assets before its
code change can land, so they are sequenced as follow-ups, not bundled
into the Rive change.

Hosting prerequisite (C2/C3/C5): publish per-ABI zips to the existing
GitHub release `native-tools-v1` channel (same one `NativeToolManager`
uses for jpegtran/perl), then embed SHA-256 pins computed from the
uploaded artifacts. Embedded pins are required — do not reuse
`NativeToolManager`'s remote `packs.json` manifest, which accepts
downloads unchecked when the manifest fetch fails. Load via
`System.load(absolutePath)` from private storage after verify +
read-only (DatabaseRuntimeLibs/CodecPackManager pattern), prompt with
the ≈MB Download/Cancel dialog, and always keep the existing
no-library fallback path.

**Status 2026-12-12: C2 and C3 implemented.** Assets published to
`native-tools-v1`: `native-re-<abi>.zip` ×4 (stripped capstone per ABI;
ghidra + SLEIGH specs on arm64/x86_64) and `framework-apks.zip`
(android_23–36). Code: `NativeReLibraries`/`NativeReFiles` (prompt at
`NativeReActivity` entry; Java-decoder/pseudocode fallbacks preserved)
and `FrameworkExtractor` download-if-missing (prompt at decompile time;
startup extraction removed; bundled `res/raw/android_*.apk` and
`assets/ghidra` deleted). Verified on API 31 emulator: both device
tests download, hash-verify, and load/decode successfully; lite debug
APK 53.1 → 47.1 MiB across Rive+C2+C3 exclusions. C5/C6 remain
documented below, unimplemented (C5's 0.565 MiB does not justify a
prompt; C6 needs the DexClassLoader refactor).

## C2 — Native RE pack: Capstone + Ghidra + SLEIGH specs (~5.17 MiB)

- `libmp_capstone_jni.so` ×4: 2.200 comp / 15.985 unc (CMake-built,
  `cpp/capstone-jni`). `libmp_ghidra.so` ×2 (arm64/x86_64): 2.544 comp.
  `assets/ghidra/*` specs: 0.424 comp (already extracted to filesDir
  on use by `GhidraDecompiler.provisionSpecs`).
- Refactor `CapstoneBridge` and `GhidraDecompiler` from static-final
  `AVAILABLE` latches to lazy `ensureLoaded(Context)` (CodecPackManager
  pattern); a static latch would otherwise stay false for the process
  after a declined download. Prompt at NativeRe/Arm64 disassembler
  entry, before `NativeAnalyzer` runs (it has no Context).
- Fallbacks already exist: pure-Java decoder (`NativeDisassembler`),
  structural pseudocode when Ghidra is absent. Declined download must
  degrade to those, never fail the screen.
- Assets: per-ABI zips `native-<abi>.zip` additions or a dedicated
  `re-tools-v1` release with `libmp_capstone_jni.so` (+ `libmp_ghidra.so`
  for arm64/x86_64) and the `ghidra/` spec tree. All current `.so`s are
  16 KiB-aligned LOAD segments; re-verify per artifact.

## C3 — jadx framework APKs `res/raw/android_*.apk` (2.434 MiB stored)

- 14 files, one per API 23–36 (0.127–0.229 each), extracted at startup
  (`MainActivity` → `FrameworkExtractor.extractAllMissing`). Only the
  target APK's API level is ever needed at decompile time.
- Convert `FrameworkExtractor` to download-if-missing from a
  `frameworks-v1` release (one zip of all 14, or per-API files), embeds
  14 SHA-256s, remove the startup extraction, prompt at decompile time
  (hook already exists in `ApkInfoDialogs`). Offline decompile proceeds
  without framework resources (jadx degrades; offer "continue without").
- Moving to `assets/` instead saves only ~0.15 MiB — not worth it.

## C5 — `assets/viz-standalone.js` (0.565 comp / 1.340 unc)

- Graph WebView (`GraphFragment`). Download once to filesDir and load
  `file://` instead of `android_asset`; missing-lib error UI already
  exists. Host viz.js 3.14.0 standalone on a release with embedded SHA.

## C6 — juniversalchardet tables (1.264 comp, 715 entries)

- Sole caller is `TextFileEncoding` (charset detection). Download the
  0.233 MiB Maven jar and load via isolated `DexClassLoader`
  (DatabaseRuntimeLibs H2 pattern) behind a reflective shim; fall back
  to UTF-8/BOM heuristics when absent. Tables cannot stay classpath
  resources once externalized (the library loads `/tables/*.bin` via
  its own classloader).

## C4 — LSPatch payload assets, full flavor only (1.953 comp)

- `loader.dex` + 4×`liblspatch.so` + `public.xml` are data copied into
  target APKs, never loaded by the host — the easiest asset class to
  externalize (`NativeToolManager`-style zip). First verify the
  vendored patcher API accepts an external directory. The patcher jars
  (0.444 MiB) stay. Collapsing lite/full is a product call: only
  full-flavor users gain (~45.2 → ~43.3 before C1–C3).

## Phase-2 whole-feature packs (signed catalog, higher effort)

- jadx (~1.1–1.4 comp): needs an sdk-interface seam for its 4 call-site
  files, then an OCR-style pack APK.
- Server stack (sshd jars 2.923 on disk + ftpserver): manual-start
  SFTP/FTP servers behind existing activities; ~1–1.8 comp saving.
- Not recommended: SMB/JSch/FTP clients, bcprov, Sora editor, guava —
  pervasive or core (signing) paths.
- OCR pack: already a separate signed pack APK (per-ABI splits
  14.1–22.9 MiB) — excluded from the host baseline above.

## Quick wins needing no download infrastructure (release-process calls)

1. **ABI splits** (`-Pmp.abiSplits=true`, already implemented,
   `universalApk true`): arm64 split ≈32.5 MiB vs 45.2 universal today;
   after C1–C3 the remaining per-ABI delta shrinks to ~0.6 MiB.
   Requires CI/upload changes so the universal is not published as a
   split (or is clearly labeled).
2. **`resLocales` in CI** (e.g. `-PresLocales=en,zh-rCN`): estimated
   −2.5…−3.5 MiB from the 6.045 MiB stored `resources.arsc` (17 locales
   ship today). Product call for the other 15 locales; needs one
   measurement build.
3. **`-Pmp.r8Optimize=true`**: measured −1.16 MiB previously; needs one
   pack-matrix validation pass (OCR/tool packs + runtime-downloaded
   libs) because `-dontoptimize` exists for DexClassLoader packs.

Combined C2+C3 after Rive: full universal ≈30 MiB; plus C5+C6 ≈29 MiB;
plus quick wins 1–3 (before download conversions) ≈28–29 MiB per-ABI.

## Not worth touching

Duplicate payload: 0.05 MiB reclaimable. Syntax grammars, eruda,
mono.ttf, HRTF, il2cppdumper assets: <0.35 MiB combined. `libmp_zstd`
(0.645) is core archive decompression. `NOT` bundled: packs/plugins/
samples are separate apps; no ffmpeg, no Termux binaries.
