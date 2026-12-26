# MP Manager — Project Memory

Persistent recovery reference for every active ticket. Update this file at the end of every work session and after every shipped stage.

Last updated: 2026-12-09 (T1–T3 and T5 shipped; T6 core stages shipped, PR #165)
Current branch: `feat/re-elf-inspector` (branched from `main` @ `39ae6012`)
Repo root: `C:\Users\WALTON\Documents\Default Project\repo`
Upstream: https://github.com/AbdurazaaqMohammed/MP-Manager
Fork remote: `fork`

---

## 1. Master task list

| # | Task | Status | Branch / PR |
|---|------|--------|-------------|
| T1 | Hex Diff feature | DONE — shipped, device-verified | `feat/hex-diff` / PR #164 |
| T2 | AXML editor / compare | DONE — shipped | PR #163 |
| T3 | Database viewer/editor | DONE — shipped; runtime SQLCipher provisioning in head `14d8750a` | PR #162 |
| T4 | MT Manager parity work (ongoing) | PAUSED — resume after T6 | per-feature branches |
| T5 | FocusCode residual hardening | DONE — audit rounds 1+2 applied and tested | `C:\Users\WALTON\FocusCode-src` |
| T6 | **Native Reverse Engineering module** | CORE SHIPPED — stages 1–6 landed | `feat/re-elf-inspector` / PR #165 |

Rules: T1–T5 must not be deleted, overwritten, cancelled or lost. T6 has priority. Never touch the files/PRs of T1–T3 while working T6.

---

## 2. Completed work

### T1 — Hex Diff (PR #164)
- Commit `d2532f23` on `feat/hex-diff`, pushed to `fork`.
- PR #164: MERGEABLE / CLEAN; 14 files, +2186/−1; feature-only.
- Device verification on emulator `emulator-5554` (API 35, x86_64):
  - 37-byte insert at `0x4E20` → compact green rows, `+0x25` shift.
  - 100-byte delete at `0x7530` → compact red rows, `−0x64` shift.
  - Identical pair → equality state.
  - 2 MiB pair → `700 B of 2.1 MB differ (<0.1%)`.
  - Differences-only filter, next/prev wraparound, go-to offset both sides: verified.
- `docs/HEX_DIFF.md` written; `HexDiffEngineTest` 11/11 pass; `:app:assembleFullDebug` green.

### T2 — AXML (PR #163)
- Commit `cf86bdc9`. MERGEABLE / CLEAN. Kept intact.
- Known limitation: AXML result UI is VIP-gated on MT side; only observable through MCP tools. Not a blocker unless AXML work resumes.

### T3 — Database viewer (PR #162)
- Original commit `9dcc94f9`; runtime SQLCipher work committed as `14d8750a`, docs follow-up `8695b26b`, both pushed to `fork/feat/sqlite-editor`; PR #162 points to `8695b26b`.
- `libsqlcipher.so` removed from the APK via Gradle `jniLibs.excludes`; Java SQLCipher API stays bundled.
- `SqlCipherLibraries` provisions the per-ABI library on first encrypted-database open:
  - pinned HTTPS Maven Central AAR, SHA-256 on the AAR and each `.so`, ELF magic check, host allow-list;
  - atomic install into app-private `files/runtime-libs/sqlcipher/4.21.0/<abi>/`, `chmod 0444`, `System.load(path)`;
  - plain databases never trigger the downloader;
  - progress dialog plus dependency-specific retry/cancel errors in `SqliteViewerActivity`; no silent failure.
- APK `assembleFullDebug` (full): 93.98 MB → 88.01 MB. Verified `libsqlcipher.so` absent from the APK.
- Behavioral doc: `docs/database-runtime-dependencies.md` (URLs, hashes, failure modes, cache layout).
- Tests: database instrumentation package 0 failures in the normal run (2 guarded failure-path tests skipped); corrupt-AAR and offline-first-use tests pass when run individually; encrypted-DB UI smoke passed with `SQLCipher 4.21.0 loaded from .../files/runtime-libs/sqlcipher/4.21.0/x86_64/libsqlcipher.so`.
- `:app:assembleFullDebug` green; JVM suite green apart from the pre-existing Windows-only symlink failure in `SftpServerIntegrationTest`, 3 skipped (baseline in §4).
- PR #162 has no CI checks reported.

### T5 — FocusCode residual hardening (DONE)
- Rounds 1 and 2 applied per `C:\Users\WALTON\FocusCode-src\AUDIT-REPORT.md`; the final follow-up section is the last record.
- Round 2 fixed the false `Public address: CHANGED` report: immutable `$initialIp` baseline, `Test-AddressChanged`/`Get-AddressChangeVerdict` (missing side = `unknown`, never a change), four independent stage lines (WARP, internet, public address, free usage), route-consistent `$finalIp` (direct-fallback trace no longer overwrites it), reconciliation guard (`network` outranks `limited` when connectivity is unverified).
- `wv()` now returns `void 0` on timeout instead of the unchanged last address; `gv()` rejects `ip === previous`.
- Verification: PS parser pass; `ps_tests.ps1` 31 checks; `summary_sim.ps1` 15/15; `js_wv_test.mjs` 4/4; `verify_patches.py` static anchors clean; asar repacked with identical file list and installed.
- Caveats: no live end-to-end reset was run; the installed bundle loads only after FocusCode restarts. Original bundle preserved at `app.asar.orig`.

### T6 — Completed so far
- Branch `feat/re-elf-inspector` created from `main` @ `39ae6012`.
- Full codebase audit (see §4).
- OSS research pass (see `docs/reverse-engineering/RESEARCH_MATRIX.md`).
- Stage 1: ELF core extension (`feature/re/elf/`) — relocations, PLT/GOT, versions, JNI detection, demangling.
- Stage 2: `NativeAnalyzer` function/block/xref analysis; Capstone 5.0.9 bridge (`c39ba13c`) with ARM/Thumb, AArch64, x86/x86-64, pure-Java fallback.
- Stage 3: background analysis with progress/cancel, bounded sweeps, report model.
- Stage 4: `NativeReActivity` nine-tab UI, function inspector dialog (`66c9eb81`), structural pseudocode, file hashes/entropy, go-to address, hex view.
- Stage 5: pseudocode labeled disassembly-derived, never decompiler output.
- Stage 6: `ARCHITECTURE.md`, `FEATURE_MATRIX.md`, `LICENSING.md`, `THIRD_PARTY_NOTICES`, Capstone license asset and pin (`37be8551`).
- Device verification on `emulator-5554`: Capstone 5.0 decoder, 2,341 functions / 145,478 instructions on `libc.so`; function dialog, pseudocode and hex view work; RE unit tests 22/22 pass.
- PR #165 open on `feat/re-elf-inspector`, containing stages 1–6 plus this memory update.

### T6 — Optional polish (not blocking merge)
- ELF tab is list-based; no collapsible tree.
- No landscape-specific pane layout.
- No per-tab filter chips.
- CFG rendering and real decompilation remain deliberately out of scope (`FEATURE_MATRIX.md`).

---

## 3. Pending work

### T4 — MT Manager parity (paused)
- Resume per-feature after T6 stages land. Priorities and remaining parity items are tracked per feature branch as they were; do not re-derive without checking existing branches/PRs.

### T5 — FocusCode residual hardening
DONE. See §2; only the manual live reset smoke remains optional on the operator side after a FocusCode restart.

### T6 — Native Reverse Engineering (core shipped)
Stages 1–6 are on `feat/re-elf-inspector` / PR #165. See §5 for the phase plan, §6 for stage detail and the optional polish list.
Remaining work is enhancement-only unless device testing finds a regression.

---

## 4. MP Manager architecture audit (facts verified in source)

- **Language/build**: Java 17, Gradle, single `:app` module, `com.android.application`.
- **SDKs**: `compileSdk 37`, `targetSdk 37`, `minSdk 23`, `multiDexEnabled true`.
- **Flavors**: `full` and `lite` (plus debug/release variants; tests run as `testFullDebugUnitTest`).
- **ABIs**: `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`.
- **Prebuilt native libs** (`app/src/main/jniLibs/<abi>/`):
  - `libmp_aapt2_jni.so` (AAPT2 bridge)
  - `libmp_zstd.so` (zstd)
  - per-ABI copies exist for all four ABIs.
- **CMake**: `app/src/main/cpp` with `README.md` and `mpio/mpio.c`; `libmpio` built by `tools/build-mpio.py` via a custom Gradle `BuildMpioNativeTask` registered per variant in `androidComponents.onVariants`.
- **NDK**: `29.0.14206865` (installed at `C:\Users\WALTON\AppData\Local\Android\Sdk\ndk\29.0.14206865`).
- **Package**: `io.github.abdurazaaqmohammed.MPManager`.

### Existing native/binary code (reuse, do not duplicate)
- `app/src/main/java/io/github/abdurazaaqmohammed/feature/apk/nativelib/ElfParser.java`
  - Pure Java, ELF32/ELF64 little-endian.
  - Parses: header, section headers, program headers, symbol tables (`.symtab`/`.dynsym`), dynamic entries (SONAME/NEEDED), build-id, export hash, strings, vaddr↔file-offset mapping.
  - `RandomAccessFile`-backed; `AutoCloseable`.
- `app/src/main/java/io/github/abdurazaaqmohammed/feature/apk/nativelib/InstructionDecoder.java`
  - Pure Java, dependency-free decoders for AArch64, A32, Thumb-2 subsets.
  - Covers branches/calls, load/store, ALU/move immediates, adr/adrp; unknown words degrade to raw values (never lies about size).
  - x86/x86-64: raw bytes only (variable-length ISA not decoded).
  - `supports(machine)` for EM_AARCH64 (0xB7) and EM_ARM (0x28).
- Both are used only by `mcp/McpNativeTools.java` (MCP tool surface: inspect / symbols / imports / xref / disasm / patch). **No user-facing ELF UI exists.**

### Existing native disassembler (found during T6 audit — corrects the earlier assumption)
- Legacy `Arm64DisassemblerActivity` UI (~231 KB) was removed and replaced by `re/ui/SOEditorActivity` + `FunctionDetailActivity` (the shared `re/arm64/` engine, decoders, ELF32 support, and `CppDemangler` remain in use).
- Reachable today from **Open With → SO Editor** (`OpenWithOrder.BUILTIN_SO_EDITOR` → `FileOpener.openSoEditor`), plus ELF detection in `FileOpener`.
- Engines already present:
  - `feature/arm64/decoder/ArmDisasmDecoder.java` (generated, AArch64),
  - `feature/arm64/decoder/Arm32DisasmDecoder.java` (A32/Thumb-2),
  - `feature/arm64/Elf32DisasmSupport.java` (stepping, patch presets, arch helpers),
  - `feature/arm64/util/CppDemangler.java` (Itanium C++ + JNI names).
- Therefore T6 must **extend and wire this feature**, not build a competing disassembler UI. New work adds what it lacks: relocations/versions/JNI/dependency inspection, basic blocks, xrefs, analysis reports, and a unified hub. `CppDemangler` is the single demangler for the module (no duplicate demangler).

### UI / navigation patterns
- Feature packages live under `feature/` (`apk`, `arm64`, `boot`, `crypto`, `dex`, `diff`, `dumper`, `editor`, `files`, `ftp`, `media`, `payload`, `sqlite`, `system`, `text`, `translation`, `webpreview`).
- File action menu order/constants: `ui/main/FileMenuOrder.java` (`DEFAULT_ORDER` array, string keys). New entry points are added as constants + order entries + menu handling.
- File selection/open dispatch: `ui/main/MainFilesArrayAdapter.java`; ZIP extraction patterns there too.
- Binary viewer reference: `ui/editor/HexEditorActivity.java`.
- Diff/compare feature reference: `feature/diff/HexDiffEngine.java`, `ui/editor/CompareTextActivity.java`, `CompareDexActivity.java`, etc.
- Design system: Material 3 based (see `docs/UI_THEME_CONSISTENCY_PLAN.md`, `docs/SYMBOL_CONFIGURATION_MATERIAL3.md`). Reuse it; no new visual language.
- Feature docs live in `docs/<FEATURE>.md` (see `docs/HEX_DIFF.md` pattern).

### Storage
- Scoped storage + SAF compatible; all-files access path exists in `MainActivity` (`Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`).
- File picking via `ui/editor/PickFileActivity.java` and `FilePickerDialog`/`FilePickerSupport`.

### Test/build workflow
- JVM unit tests: `:app:testFullDebugUnitTest --tests "<pattern>"`.
- APK: `:app:assembleFullDebug`.
- Env: `ANDROID_HOME=C:\Users\WALTON\AppData\Local\Android\Sdk`.
- JVM baseline before T6: **891 tests, 876 pass, 9 skipped, 6 Windows-host-only failures**.
- Emulator `emulator-5554` (API 35 x86_64), runs as root, app debuggable; test fixtures under `/data/data/<pkg>/cache/...`.

### Must stay uncommitted / untouched
- `CONTRIBUTORS_CHANGELOG.txt`
- `app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/database/`
- `docs/screenshots/`

---

## 5. T6 — Native Reverse Engineering: scope and phase plan

Source requirement: turn MP Manager into a native, offline, in-app Android reverse engineering environment. No WebView, no external browser, no desktop-GUI copying.

### Phase 1 — OSS research
- Investigate: Ghidra, Rizin, radare2, Capstone, Androguard, Cutter; plus other maintained candidates (LIEF, and any others found: e.g. LLVM MC disassembler, binutils, ELFIO, `pyelftools`-equivalent Java libs, `elfutils`, `capstone` Java bindings, `unicorn`).
- For each: features/sub-features, architectures/formats, Android compatibility, embeddability, native deps, NDK/JNI needs, performance/memory, maintenance activity, license/redistribution, limitations.
- Output: `docs/reverse-engineering/RESEARCH_MATRIX.md` with a feature comparison matrix. Distinguish engines from desktop GUIs.

### Phase 2 — architecture audit
- DONE for the baseline (see §4). Re-verify only if files change.

### Phase 3 — engine capabilities
- **A. ELF inspector**: header, ELF32/64, ARM/ARM64 identification, sections, segments, program headers, symbol tables, dynamic symbols, imports/exports, DT_NEEDED, relocations, PLT/GOT, JNI symbol detection, build-id, GNU version info, entry point.
- **B. Disassembler**: ARM32, ARM64; x86/x86-64 where supported; syntax highlighting; instruction details; function boundaries; basic blocks; CFG; xrefs; function/address navigation; registers/operands.
- **C. Decompiler**: assembly-to-C-like pseudocode where legally/technically practical; function-level; variable/parameter recovery where possible; signatures; xref navigation; side-by-side asm/pseudocode. **Never label disassembly as decompilation.**
- **D. Binary analysis tools**: hex viewer, structured ELF viewer, strings explorer, function explorer, symbol explorer, imports/exports viewer, xref explorer, memory/address navigation, binary comparison where practical, search/filter, analysis reports, exportable results.
- **E. Android native lib analysis**: auto-detect ABI from `lib/<abi>/` paths; recognize JNI functions and dependencies; open from APK or standalone `.so` via the existing file manager.

### Phase 4 — native integration
- Native Android UI in the existing design system; no WebView; fully offline.
- NDK/JNI where appropriate; background analysis with progress + cancel; never block UI thread.
- Large-file safe, memory-efficient parsing; scoped storage/SAF compatible; support minSdk 23 and all four ABIs.
- **Never execute imported `.so` files. Static analysis only.**

### Phase 5 — UI
- Dedicated section **Native Reverse Engineering** with: Overview, ELF Inspector, Disassembler, Decompiler, Functions, Symbols, Strings, Imports/Exports, Cross References, Hex Viewer, Dependencies, Analysis Reports.
- Mobile-first, portrait + landscape, resizable/collapsible panels, syntax highlighting, address navigation, searchable results, existing design system.

### Phase 6 — parity mapping
- Feature inventory of selected projects mapped to: fully implemented / partially implemented / requires adaptation / not feasible on Android / blocked by licensing.
- Select one implementation per overlapping feature. No unverified parity claims.

### Phase 7 — licensing
- `THIRD_PARTY_NOTICES`, `LICENSE`, copyright notices, attribution, source-distribution obligations where applicable (LGPL), full SBOM.
- Do not copy GPL/LGPL/Apache/BSD code without satisfying terms.

### Phase 8 — testing/QA
- Legit test ELFs + sample Android `.so` files; verify ABI detection, parse accuracy, symbol/function extraction, disassembly, decompiler output, xrefs, large files, memory, responsiveness, crash resistance, offline behavior, compatibility with existing features. Automated tests wherever practical.

### Development rules
1. No destructive changes. 2. No unrelated modifications. 3. Do not replace the file manager architecture. 4. No unnecessary deps. 5. No duplicating existing MP functionality. 6. Prefer maintained OSS. 7. Verify claims in source/docs. 8. Modular and maintainable. 9. Build/test after each stage. 10. Never report untested work as done.

---

## 6. Current T6 plan (staged)

**Decision: extend the existing pure-Java `ElfParser` + `InstructionDecoder` instead of writing a new ELF engine.** They already cover the core and are the base of MCP tools; adding a second engine would violate rule 5.

Planned stages (each independently testable, build after each):

1. **Stage 1 — ELF core extension (pure Java, no native):** DONE (2026-12-09)
   - `feature/re/elf/`: `ElfAnalysis`, `ElfRelocation`, `ElfVersionInfo`, `ItaniumDemangler`, `JniNames`.
   - Relocations (REL/RELA, all sections), PLT/GOT views, GNU version needs/definitions, JNI export detection, Itanium demangling, DT_NEEDED list.
   - Tests: 26/26 pass in `feature.re.elf.*` (real ARM64/ARM/x86/x86_64 `.so` fixtures from `jniLibs`, version-table byte fixtures).
   - `:app:assembleFullDebug` green. `ElfParser` untouched; MCP tools unaffected.

2. **Stage 2 — Disassembler/analysis core:** DONE (2026-12-09)
   - `feature/re/disasm/NativeAnalyzer`: symbol-driven function seeds + direct-call targets, basic blocks, branch/call/data xrefs, progress + cancel, hard caps (32 MB exec, 2M instructions, 50k functions).
   - Tests: `feature.re.disasm.*` green (synthetic A64 branch encodings + real arm64 `.so`).
   - Capstone 5.0.9 bridge (`c39ba13c`): `libmp_capstone_jni.so` for ARM/Thumb, AArch64, x86/x86-64; pure-Java `InstructionDecoder` retained as fallback. Decoder provenance shown in the Overview tab.
   - Function detail UI, xref navigation and pseudocode labeling landed with Stage 4; no TODO left here.

3. **Stage 3 — Analysis pipeline:** DONE (2026-12-09)
   - Background `ExecutorService`/handler with progress + cancel; streaming reads (`RandomAccessFile`/mapped buffers with windows), size caps and bounded loops.
   - Analysis report model (counts, arch, deps, JNI functions, hashes/entropy) plus text export and clipboard copy.

4. **Stage 4 — UI:** DONE (2026-12-09)
   - `feature/re/ui/NativeReActivity`: dedicated Native RE screen with nine tabs (Overview, ELF, Functions, Symbols, Imports, Exports, Strings, Xrefs, Report).
   - Background analysis on `AppExecutors.io()` with progress bar, cancel on destroy, SAF `ACTION_OPEN_DOCUMENT` picker, imports copied to app cache for `RandomAccessFile`.
   - Report generation plus `ACTION_CREATE_DOCUMENT` export and clipboard copy.
   - "Open in disassembler" and per-function jump into `SOEditorActivity` (passing `EXTRA_FUNCTION_ADDRESS` to jump to the Functions tab and open `FunctionDetailActivity`).
   - `FunctionDetailDialog` (`66c9eb81`): disassembly, structural pseudocode, hex view at address; menu adds Go to address and hex view.
   - `NativeReRowAdapter`: shared row model (title/subtitle/tag/mono/copy).
   - Entry points wired: `ToolRegistry` id `native_re`, `ToolLauncher`, `OpenWithOrder.BUILTIN_NATIVE_RE`, `FileOpener` dispatch (ELF-gated), manifest activity declaration.
   - Device verification on `emulator-5554` (API 35 x86_64): `libc.so` → Capstone 5.0 decoder, 2,341 functions / 145,478 instructions; function dialog, pseudocode and hex view work; no FATAL.
   - Optional polish only: list-based ELF tab, no landscape pane layout, no per-tab filter chips.

5. **Stage 5 — Decompiler stance:** DONE (2026-12-09)
   - No real decompiler engine is embeddable on Android today (Ghidra is Java desktop, Rizin has no production decompiler for ARM in-process, Androguard is DEX-only/Python).
   - Pseudocode view is structural, instruction-derived, and explicitly labeled disassembly-derived, never decompilation. Limitation documented in `RESEARCH_MATRIX.md` and `FEATURE_MATRIX.md`.

6. **Stage 6 — docs + licensing:** DONE (2026-12-09, `37be8551`)
   - `docs/reverse-engineering/ARCHITECTURE.md`, `FEATURE_MATRIX.md` (parity mapping), `LICENSING.md`, `THIRD_PARTY_NOTICES` update, Capstone 5.0.9 pin and license asset in APK assets.

**Open technical risks / limits**
- Capstone NDK cross-build completed (NDK 29); trimmed to ARM, AArch64 and x86 to keep APK size sane.
- Rizin/radare2 embeddability on Android: heavy C deps + LGPL-3.0 obligations; only revisit if Capstone plus the Java analyzer proves insufficient.
- x86/x86-64 listing requires Capstone; Java fallback remains ARM-only and is clearly labeled.
- Decompilation: no viable native Android engine; the UI stays honest about pseudocode.
- Large `.so` files: code sweeps are capped (32 MB executable, 2M instructions, 50k functions); cap state is surfaced in the Overview.
- Indirect branch targets are not invented; only direct calls/jumps become xrefs.

---

## 7. OSS research snapshot (details in RESEARCH_MATRIX.md)

| Project | License | Android feasibility | Role |
|---|---|---|---|
| Capstone 5.0.9 (pinned; 6.0.0-Alpha11 evaluated and rejected) | BSD-3 | Yes — NDK cross-build done for 4 ABIs | Primary disassembler (ARM/Thumb, ARM64, x86, x86-64) via JNI |
| Rizin | LGPL-3.0 | Yes — documented meson cross-build | Analysis engine candidate; LGPL obligations |
| radare2 | LGPL-3.0 (plugins vary) | Yes — documented Android build | Analysis engine candidate; LGPL obligations |
| Ghidra | Apache-2.0 | No practical in-app embed (Java desktop; Termux experiments only) | Reference for feature model; decompiler not embeddable |
| Androguard | Apache-2.0 | Python (5.x Rust core + Python); not directly embeddable | DEX/APK analysis reference only |
| Cutter | GPL-3.0 | Desktop Qt GUI | Not embeddable |
| LIEF | Apache-2.0 | Yes — Android ARM/AArch64/x86-64 SDKs | Optional ELF/DEX parsing engine (native dep) |

---

## 8. Workflows / commands

```powershell
# repo
cd "C:\Users\WALTON\Documents\Default Project\repo"

# JVM tests (single class)
.\gradlew.bat :app:testFullDebugUnitTest --tests "io.github.abdurazaaqmohammed.<pkg>.<Class>Test"

# APK build
.\gradlew.bat :app:assembleFullDebug

# git hygiene
git status --short
git add <explicit files only>   # never the untracked items listed in §4
git commit -m "<message>"
git push fork feat/re-elf-inspector
```

- `ANDROID_HOME=C:\Users\WALTON\AppData\Local\Android\Sdk`
- Never commit: `CONTRIBUTORS_CHANGELOG.txt`, `app/src/androidTest/.../feature/database/`, `docs/screenshots/`.

---

## 9. Resume checklist (next session)

1. Read this file top to bottom.
2. `git status --short` + `git log --oneline -5` on `feat/re-elf-inspector`.
3. Check the current stage in §6 and continue from the first unchecked item.
4. Build + test after every stage; update this memory file.
5. T4/T5 resume only after T6 reaches a stable checkpoint.
