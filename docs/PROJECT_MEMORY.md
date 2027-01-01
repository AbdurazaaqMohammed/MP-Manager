# MP Manager — project memory

Persistent recovery reference for every active ticket. Update this file at the end
of every work session and after every shipped stage.

Last updated: 2027-01-02.
Branch: W-13 giant-file split campaign (shells + satellites landed per pass; see git log).
Production code baseline: `fbffab214` (not pushed to upstream).
CI workflow gate commit: `75ee16e4f` (adds the explicit CI line-count gate).
Upstream: https://github.com/Abdurazaaqmohammed/MP-Manager

Use [THREE_LAYER_ARCHITECTURE.md](THREE_LAYER_ARCHITECTURE.md) for dependency and layer rules.
Use [UI_STANDARD.md](UI_STANDARD.md) for mandatory UI rules.
Use [INTERFACE_STYLE.md](INTERFACE_STYLE.md) for port naming and signature rules.
Use [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md) for the folder and file map.
Use [PUBLIC_APIS.md](PUBLIC_APIS.md) for the public seam catalog.
Use [DEVELOPER_INTERFACE_GUIDE.md](DEVELOPER_INTERFACE_GUIDE.md) for interface examples and new-feature separation standards.
Sections A1–A9 preserve historical snapshots and their original counts.

## Current project structure and status — 2026-12-29

### Package ownership

The normative layer rules come from `docs/THREE_LAYER_ARCHITECTURE.md`.
This table describes the current source layout and remaining migration boundaries.

| Package | Current responsibility | Boundary note |
| --- | --- | --- |
| `app/src/main/java/io/github/abdurazaaqmohammed/ui/` | Screens, fragments, adapters, and UI bindings | New and changed screens follow UI_STANDARD. Legacy screens under `feature/` migrate separately. |
| `app/src/main/java/io/github/abdurazaaqmohammed/domain/` | Business models, pure rules, use cases, and port interfaces | Domain classes do not use Android UI or data implementations. |
| `app/src/main/java/io/github/abdurazaaqmohammed/data/` | Repository implementations, storage adapters, and persistence mappers | Data implementations implement domain ports and convert storage models. |
| `app/src/main/java/io/github/abdurazaaqmohammed/app/` | Composition root and object wiring | Use `ServiceLocator` and `App` to wire interfaces. |
| `app/src/main/java/io/github/abdurazaaqmohammed/feature/` | Business engines, feature models, and legacy screens | `feature/` and `re/` own remaining legacy UI edges tracked by `ArchRulesTest` ratchets. |
| `app/src/main/java/io/github/abdurazaaqmohammed/re/` | Reverse-engineering engines, DTOs, and legacy screens | Public headless seams belong in `re/api/`; screens belong in `ui/`. |
| `app/src/main/java/io/github/abdurazaaqmohammed/util/` | Shared file, hash, text, and concurrency utilities | Extend existing helpers instead of creating parallel implementations. |
| `app/src/main/java/io/github/abdurazaaqmohammed/privilege/` | Privileged operations and shell backends | Run privileged commands through `PrivilegeManager`. |
| `plugin-sdk/`, `sdk/`, `apkkit/` | Plugin contracts, SDK APIs, and APK signing utilities | Keep host internals out of public SDK contracts. |

### Wave local/three-layer-wave2 — structure changes (2026-12-31, uncommitted)

Closed families this wave (origin burn-down, all parse-verified):

| Origin | Result | New/updated classes |
| --- | --- | --- |
| `feature/apk/OverlayInjectorUtil.java` | 730 -> 354 lines (cap 354) | `domain/apk/OverlayPatchModel` 165, `feature/apk/OverlayPatchRunner` 359 (delegators + qualified calls) |
| `feature/crypto/FileCryptoEngine.java` | 1131 -> 284 lines (cap 284) | CryptoPipeline/CryptoCiphers/CryptoDetectors delegate rows; 4 javax.crypto imports swept |
| `ui/main/MainActivity.java` | 6217 lines (cap 6217) | `ui/apk/BuildApkDialogHelper` 317, `domain/apk/ApkBuildTypeDetector` 106, `ui/main/AppExitCoordinator` (in flight) |

New tests: OverlayPatchModelTest 81/3, OverlayPatchRunnerTest 142/4, ApkBuildTypeDetectorTest 20,
CryptoPipelineTest 122/8, CryptoCiphersTest 17/1, TESTGAP 8 files/16 tests (1 JVM-blocked archived).

In flight: P4 micro-chains (TRANS/DEXT/ASIG+SIGNW/AOPT), W3M MainActivity chains (42 cards),
SLBURN split, MICRO2 pre-resolved card conversion, DEDUP merge census, TESTGAP-2 emission.
CP-1 repair lane: ~100 resolution errors from parse-only debt (AxmlBulkReplaceEngine 59,
OverlayInjectorUtil 11, SmbClient 7, NetworkController 6, DexEditorActivity 6, H2Editor 4 + singles).

Resolved user decisions: module namespaces io.github.abdu.{mpui,mpcore,mpdata} (R/BuildConfig only;
Java packages untouchable); privilege/plugins + manifest stay in :app; mid-chain red accepted;
vendored ratul/topactivity 2 Activities = TEMPORARY exemption; long-package rename VOID.

### Architecture cleanup committed in this branch

- Nine production cleanup commits after `3e3fc51fd` cover structural cleanup through `fbffab214`.
- Replaced repeated SHA-256, hex, ELF, and dialog font helpers with shared entry points.
- Moved signature trust and recycle-bin list rules into domain packages.
- Unified standard bounded dialog scroll blocks through `KeyboardUtil.boundedScroll`.
- Preserved feedback wrappers that own lifecycle guards or context fallbacks.
- Removed three zero-reference compatibility and adapter classes.
- Lowered 58 frozen line caps and graduated `JavaScriptConsoleActivity` below 600 lines.
- Kept 211 frozen entries for files above 600 lines. No cap value increased.

### Public seams added in this cleanup

Use these entry points instead of new private copies. Details live in [PUBLIC_APIS.md](PUBLIC_APIS.md).

| Seam | Production consumers |
| --- | --- |
| `ApkSignatureRules.defaultInstance` | `ApkInstallAnalysis` and `ApkInstallAnalysisBridge` |
| `RecycleBinFilterRules.defaultInstance` | `RecycleBinDialog` and `RecycleBinActivity` |
| `HashUtil.newSha256` and `HashUtil.toHex` | Native, Rive, database, SQLCipher, and OCR downloaders |
| `FileUtils.hasElfMagic` | Native RE, Rive, database, and SQLCipher runtime checks |
| `DialogUtil.applyAppFont` | Shared dialog title, message, and button font application |
| `KeyboardUtil.boundedScroll` | Shared bounded dialog scroll containers |

### Completed verification evidence

| Check or command | Executed result |
| --- | --- |
| `./gradlew :app:cleanTestFullDebugUnitTest :app:testFullDebugUnitTest --no-build-cache --console=plain` | Exit 0. 4152 tests, 0 failures, 0 errors, 11 skipped. |
| `./gradlew :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest'` | Exit 0. 6 tests, 0 failures. |
| `ArchRulesTest` inside the full unit run | 36 tests, 0 failures. |
| `FileLineCapsRatchetTest` and `UnwiredRulesRatchetTest` inside the full unit run | 2 and 3 tests, 0 failures. |
| `python3 tools/check-ui-system.py` | Exit 0. 0 violations across 197 layouts and 1775 Java files. |
| GitHub PR CI run `52488428962` at `75ee16e4f` | Success in 6m 12s. Explicit line-count ratchet step and full `./gradlew test` passed. |
| Chrome representative instrumentation on `emulator-5560` | Exit 0. 5 tests, 0 failures. |
| `RecycleBinFilterBindingInstrumentedTest` | Exit 0. 2 tests, 0 failures. |
| Five WebPreview instrumentation classes | Exit 0. 20 tests, 0 failures. |
| `HardeningDialogInstrumentedTest` run standalone | Exit 0. 3 tests, 0 failures. |
| `ApkInstallCompleteDialogInstrumentedTest` | Exit 0. 2 tests, 0 failures. |
| Unfiltered `connectedLiteDebugAndroidTest` run | Exit 1. XML: 1158 tests, 135 failures, 0 errors, 11 skipped. 81 classes had failures. |
| `KeyboardUtilBoundedScrollInstrumentedTest` two cases | Both cases passed inside a mixed batch. The batch itself had a separate Hardening launch-idle timeout. |

### Baseline-proven instrumentation failures and scope limits

- `FilePickerDialogInstrumentedTest.pickerChromeAndFileSelect` failed on both the candidate and detached baseline `98b660a42`.
- Four `LogcatDialogsInstrumentedTest` methods failed during launch readiness on both the candidate and the detached baseline.
- The two-class baseline batch reported 7 tests and 5 failures in JUnit XML. Its Gradle log reported `BUILD FAILED`.
- The unfiltered instrumentation run finished and failed with 135 failures across 81 classes.
- Only the FilePicker and Logcat groups above have detached-baseline proof here. Do not call all 135 failures pre-existing.
- Run device checks only against the isolated `.editorregression` package. Do not overwrite production app data.

## A1. Historical feature task list

| # | Task | Status | Branch / PR |
|---|---|---|---|
| T1 | Hex Diff feature | DONE — shipped, device-verified | `feat/hex-diff` / PR #164 |
| T2 | AXML editor / compare | DONE — shipped | PR #163 |
| T3 | Database viewer/editor | DONE — shipped; runtime SQLCipher provisioning in head `14d8750a` | PR #162 |
| T4 | MT Manager parity work | PAUSED — resume after T6 | per-feature branches |
| T5 | FocusCode residual hardening | DONE — audit rounds 1+2 applied and tested | `C:\Users\WALTON\FocusCode-src` |
| T6 | Native Reverse Engineering module | CORE SHIPPED — stages 1–6 landed | `feat/re-elf-inspector` / PR #165 |

Rules: T1–T5 must not be deleted, overwritten, cancelled or lost. T6 has priority.
Never touch the files/PRs of T1–T3 while working T6.

## A2. Historical ticket results

- T1 (PR #164, commit `d2532f23`): hex diff shipped with device verification on
  API 35. `HexDiffEngineTest` 11/11 pass; `:app:assembleFullDebug` green. See
  `docs/EDITOR_IO.md` for the current doc.
- T2 (PR #163, commit `cf86bdc9`): AXML editor/compare shipped. Known limit: the
  MT result UI is VIP-gated; observable only through MCP tools.
- T3 (PR #162, head `8695b26b`): database viewer/editor shipped. `libsqlcipher.so`
  removed from the APK via Gradle `jniLibs.excludes`. On the first
  encrypted-database open, `SqlCipherLibraries` provisions the per-ABI library.
  It uses a pinned HTTPS Maven Central AAR. It checks SHA-256 on the AAR and each
  `.so`, and it checks the ELF magic. It installs atomically into app-private
  `files/runtime-libs/sqlcipher/4.21.0/<abi>/`, runs `chmod
  0444`, and calls `System.load(path)`. Behavioral doc:
  `docs/database-runtime-dependencies.md`.
  JVM suite green apart from the pre-existing Windows-only symlink failure in
  `SftpServerIntegrationTest` (3 skipped).
- T5: FocusCode rounds 1+2 applied per `C:\Users\WALTON\FocusCode-src\AUDIT-REPORT.md`.
  Verification ran `ps_tests.ps1` (31 checks) and `summary_sim.ps1` (15/15).
  It ran `js_wv_test.mjs` (4/4) and `verify_patches.py`. Original bundle preserved at
  `app.asar.orig`.
- T6 (PR #165, `feat/re-elf-inspector`): stages 1–6 shipped 2026-12-09.
  Stage 1 is the ELF core extension (`feature/re/elf/` — relocations, PLT/GOT,
  versions, JNI detection, Itanium demangling, DT_NEEDED). Stage 2 is
  `NativeAnalyzer` with the Capstone 5.0.9 JNI bridge (`c39ba13c`, ARM/Thumb,
  AArch64, x86/x86-64, pure-Java fallback). Stage 3 is background analysis with
  progress/cancel and report model. Stage 4 is the `NativeReActivity` nine-tab UI
  plus `FunctionDetailDialog` (`66c9eb81`). Stage 5 pseudocode is labeled
  disassembly-derived, never decompiler output. Stage 6 is docs + licensing
  (`ARCHITECTURE.md`, `FEATURE_MATRIX.md`, `LICENSING.md`, `THIRD_PARTY_NOTICES`,
  Capstone license asset, `37be8551`).
  Device-verified on `emulator-5554` (API 35): Capstone 5.0 decoder. It decoded
  2,341 functions / 145,478 instructions on `libc.so`. RE unit tests 22/22 pass.
  Optional polish only: list-based ELF tab, no landscape pane layout, no per-tab
  filter chips.

## A3. Historical ticket backlog

- T4: resume per-feature after T6 stages land; priorities stay on the feature
  branches.
- T6: remaining work is enhancement-only unless device testing finds a regression.

## A4. Historical architecture audit (2026-12-09 baseline)

- Java 17, Gradle, single `:app` module, `com.android.application`; `compileSdk
  37`, `targetSdk 37`, `minSdk 23`, `multiDexEnabled true`.
- Flavors `full` and `lite` (tests run as `testFullDebugUnitTest`); ABIs
  `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`.
- Prebuilt native libs in `app/src/main/jniLibs/<abi>/`: `libmp_aapt2_jni.so`,
  `libmp_zstd.so`. CMake `app/src/main/cpp` (`mpio/mpio.c`) is built by
  `tools/build-mpio.py` via `BuildMpioNativeTask`.
- Existing ELF/parsers to reuse: `nativelib/ElfParser.java`
  (ELF32/64, symbols, dynamic entries, build-id, vaddr mapping;
  `RandomAccessFile`-backed). Also `nativelib/InstructionDecoder.java`
  (pure-Java AArch64/A32/Thumb-2 subsets; x86 raw bytes only). Both feed only
  `mcp/McpNativeTools.java`.
- Existing disassembler to extend, not replace:
  `re/ui/SOEditorActivity.java` plus `re/ui/FunctionDetailActivity.java`.
  The legacy `Arm64DisassemblerActivity` UI was removed. The shared engine
  remains in use: `ArmDisasmDecoder` (AArch64), `Arm32DisasmDecoder`
  (A32/Thumb-2), `Elf32DisasmSupport` and `CppDemangler` (the single demangler).
  Reachable from Open With -> SO Editor (`OpenWithOrder.BUILTIN_SO_EDITOR`).
  T6 adds relocations/versions/JNI/dependencies, basic blocks, xrefs,
  analysis reports and a unified hub.
- Feature packages live under `feature/`. File action menu constants live in
  `ui/main/FileMenuOrder.java`. Dispatch lives in `ui/main/MainFilesArrayAdapter.java`.
  The design system is Material 3 (see `docs/UI_THEME_CONSISTENCY_PLAN.md`).
- Storage: scoped storage + SAF; all-files access path exists in `MainActivity`.
- Must stay uncommitted: `CONTRIBUTORS_CHANGELOG.txt`,
  `app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/database/`,
  `docs/screenshots/`.
- JVM baseline before T6: 891 tests, 876 pass, 9 skipped, 6 Windows-host-only
  failures. Emulator `emulator-5554` (API 35 x86_64), runs as root, app debuggable.

## A5. Historical T6 scope and phase plan

Goal: a native, offline, in-app Android reverse engineering environment. No WebView,
no external browser, no desktop-GUI copying. Never execute imported `.so` files;
static analysis only.

- Phase 1 OSS research → `docs/reverse-engineering/RESEARCH_MATRIX.md`.
- Phase 3 engine capabilities: ELF inspector. Disassembler (ARM32, ARM64, x86
  where supported). Decompiler stance (structural pseudocode only, never label
  disassembly as decompilation). Binary analysis tools. Android native lib
  analysis from APK or standalone `.so`.
- Phase 4 native integration: existing design system, background analysis with
  progress + cancel, large-file safe, minSdk 23, all four ABIs.
- Phase 7 licensing: `THIRD_PARTY_NOTICES`, attribution, LGPL obligations, SBOM.
- Phase 8 testing: legit test ELFs + sample Android `.so`; automated tests where
  practical.
- Engine decision: extend the pure-Java `ElfParser` + `InstructionDecoder` instead
  of writing a new ELF engine. A second engine would violate the no-duplication
  rule.

Open technical risks: Capstone NDK cross-build trimmed to ARM, AArch64 and x86.
Rizin/radare2 embeddability is heavy with LGPL-3.0 obligations. Revisit it only if
Capstone plus the Java analyzer proves insufficient. No viable native Android
decompiler engine. Analysis caps (32 MB executable, 2M instructions, 50k
functions) are surfaced in the Overview. Only direct calls/jumps become xrefs.

## A6. Historical T6 workflows

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests "io.github.abdurazaaqmohammed.<pkg>.<Class>Test"
.\gradlew.bat :app:assembleFullDebug
git status --short
git add <explicit files only>
git commit -m "<message>"
git push fork <branch>
```

`ANDROID_HOME=C:\Users\WALTON\AppData\Local\Android\Sdk`. Never commit the
untracked items listed in §4.

## A8. Historical decoupling snapshot (2026-12-26)

Scope: package-level decoupling only. No Gradle modules, no build variants,
no behavior changes.

- **Gate** (`ArchRulesTest`, 497 lines). Ratchet entries are exact
  `source -> target` pairs. Stale entries fail. The scanner reads imports,
  inline FQNs and string constants. Rule 2 bans `feature.apk`.
  Frozen at 94 Rule-1 pairs / 42 files, 31 Rule-2 pairs. 22 pairs pruned as
  waves landed. Now 94/9.
- **Upward edges cleared.** BatchRenameNaturalSorter + BatchTextReplaceEngine
  moved to `util/io`. FolderPins + MinimizedEditors use class-name constants
  (with `shortcut:` comments). PrivilegedInstaller uses `SignatureMismatchProbe`.
  `App.java` registers the probe. Remaining upward edge: `RenameUtil` →
  `re.apk.SignWrapper`. The gateway needs a `signApk` align+sign method first.
- **nativelib shared move.** `ElfParser`, `InstructionDecoder` and their test
  moved to the top-level `nativelib/` package. Java reserves `native`.
  16 consumers re-pointed. `re.api` now imports no `feature.*` type.
- **D6 + ReHost inversion.** `FileIconSpec` and `UIHelper` moved to
  `ui/common/util`. `MyDrawerLayout` moved to `ui/common/views`.
  Five re/ dialogs take `ReHost`. ReHost gained `refreshAllPanes()` and
  `rss()` as defaults. `re/` → `ui.main` = 1 edge (SignatureKeyDialog, W3/D3).
- Evidence. `./gradlew test` exit 0. `:app:testFullDebugUnitTest` ran 2363
  tests with 0 failures. `assembleFullDebug` and `assembleLiteDebug` exit 0.
  mpio C tests pass 3/3. ste100 OK on the touched docs.
- Known drift fix: `TextActionWindowThemeTest` source path updated after the
  UIHelper move. Plan docs now point at `nativelib`, not `native/`.

## A9. Historical UI-centralization snapshot (2026-12-26)

Scope: architecture rules and gate only. No screens moved. No code changed.

- **Rule.** `ui/` owns all main UI. `feature/`, `re/` and `mcp/` supply
  capability through public APIs. Pages compose standard `ui/common`
  components. See `docs/UI_STANDARD.md` §17. See also the amendment in
  `docs/DOMAIN_BOUNDARIES_PLAN.md` and the superseded notes in
  `docs/MODULE_SPLIT_PLAN.md`.
- **Catalog.** New `docs/PUBLIC_APIS.md` lists the existing public
  entry points and the PLANNED surface. New public APIs register there.
- **Gate.** `ArchRulesTest` gained three ratchets seeded at `a60e679ea`.
  `featureDomainsDeclareNoMainUi` froze 225 pairs across 139 files.
  `featureDomainsDoNotImportUiMain` froze 98 pairs across 53 files.
  `uiCommonStaysIndependent` froze 12 pairs across 6 files.
  Those pairs are the common-boundary cleanup. Entries go stale as
  lanes B/C land; the integrator prunes.
- **Evidence pointer.** `app/src/test/java/io/github/abdurazaaqmohammed/arch/ArchRulesTest.java`;
  run log in this lane's shell history. Verify with the arch test filter,
  `compileFullDebugJavaWithJavac` and the compliance scan.

## Current resume checklist

1. Read `AGENTS.md`, `docs/THREE_LAYER_ARCHITECTURE.md`, and `docs/UI_STANDARD.md`.
2. Run `git status --short` and `git log --oneline -10` on the current branch.
3. Treat sections A1–A9 as historical references rather than current task state.
4. Read remaining dependency edges from `ArchRulesTest` ratchet lists.
5. Read line-count budgets from `FileLineCapsRatchetTest` before splitting files.
6. Run architecture tests and UI checks after each reconciled slice.
7. Update this snapshot and `PUBLIC_APIS.md` when structure or public seams change.
8. Keep commits local unless the user explicitly asks for a push.
