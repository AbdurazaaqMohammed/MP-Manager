# Module split plan

Status: **plan only, not an active change.** No extraction starts from this
file alone. Each slice lands as its own feature PR with tests, like every
other change (see `agent.md` §0).

Related plans: [`plugin_plan.md`](plugin_plan.md) for the plugin SDK tracks.
The UI standard lives in
[`docs/UI_THEME_CONSISTENCY_PLAN.md`](UI_THEME_CONSISTENCY_PLAN.md); it
governs every surface listed here.

## 1. Target boundaries

| Module | Contents today | Rationale |
| --- | --- | --- |
| `:app` core (stays together) | App shell + file manager: `ui/main`, `feature/files`, `util/io`, `privilege`, plus the **generic editors** from `ui/editor` (text/paged text/hex editing, `CodeFormatter`/`BraceFormatter`, `EditorSettingsActivity`, vendored `modder.hub.dexeditor` tree) | `MainActivity` is both the shell and the file-browser host; the file manager and the shell are one product surface. `FileOpener` opens any text/hex file through the generic editors, so they belong to the browsing experience, not to RE tooling |
| `:feature-re-tools` (standalone Gradle module) | The `re/` domain: `re/` (16 packages, 168 files) — `api`, `impl`, `dex`, `bytecode`, `jasm`, `apk`, `arm64`, `compare`, `diff`, `translation`, `cfg`, `decompile`, `disasm`, `elf`, `pseudocode`, `ui` — plus from `ui/editor` the RE-only **Compare\*** family (`CompareDex/Hex/Text/Axml/Zip`, diff minimap/overlay views) and Arsc editor plumbing. The old `feature/re`, `feature/dex`, `feature/arm64`, `feature/jasm`, `feature/translation`, `feature/diff` trees moved into `re/` on 2026-12-13 (see `docs/DOMAIN_BOUNDARIES_PLAN.md`); `feature/apk` split then too — its RE half became `re/apk`, its file-management half (59 files) stays in `feature/apk` and divides family by family per §5 | Largest coherent block (~168 files); architecture already documented in [`reverse-engineering/ARCHITECTURE.md`](reverse-engineering/ARCHITECTURE.md); RE Activities already live inside the domain |
| Format preview/edit → **plugin packs, split by file-type family** | `ui/viewer` seed set: document family (EpubReader, PdfViewer), image family (ImageViewer, ImageEdit, Svg, Zoomable), media family (MediaPlayer, MusicService, Subtitle) — plus future simple office previews | Simple preview/edit is exactly what packs are for (see §3). Built against the existing `ToolPlugin`/`ToolPack` SDK; first-party pack first so the boundary hardens, then the pack can move out of the APK wholesale |
| Phase 2 (sequenced later) | `feature/webpreview`, `feature/database`, `feature/sqlite`, `feature/lan`, `feature/ftp`, `feature/httpserv`, `feature/system` tools | Interface decoupling first; these follow the same playbook once §4 steps exist; triage per §5 F6 |

`ui/editor` dissolves three ways. Generic editors go to core.
Compare\*/Arsc-only pieces go to `:feature-re-tools`. File-type-neutral
diff rendering helpers (`DiffMinimapMath`, `DiffColumnSelection`) go to the
shared layer. Duplicated decoupled copies are the fallback when the shared
layer would drag core APIs with it.

## 2. Stray-UI inventory

Everything below lives outside `ui/` today and must route to a target module
or pack. Moving any of it follows the UI plan's rule. **Relocation is not
migration.** Rebuild with shared components and re-enter the wave gate.

Re-scan 2026-12-22. This pass re-verified: `feature/apk`, `feature/system`,
`feature/files`, the `ui/main` import count, and the dexeditor count.
`feature/apk` now holds 59 java files, down from 105. Its RE half moved to
`re/apk` on 2026-12-13. `feature/system` now holds 46 java files with 14
Activities. `feature/files` now holds 82 java files. Six ui/main files
import `re/` internals, down from 9 on 2026-12-13. `modder.hub.dexeditor`
now measures 55 files. The one-off Activities row drops arm64, dex and
translation; those trees moved into `re/`. The remaining rows keep their
2026-12-12 entries.

| Location | UI code | Target |
| --- | --- | --- |
| `feature/apk` (59 files) | APKExtractorActivity, AppDetailsDialog, InstallInfoDialog, ApkProtectDialog, ApkOptimizeDialog, Aapt2 dialogs + adapters, flutter (FlutterToolsDialog), nativelib (ElfParser, InstructionDecoder) | divides family by family per §5; nativelib is shared infrastructure — see §5 F2 |
| `feature/system` (46 files) | 14 Activities (ToolsHub, ToolRunner, DocumentsBrowser, Logcat, SetEdit, StorageManager, CommandShell, AppOps×2, ScreenOcr, WifiManager, ProcessMonitor, FridaConsole, ToolShortcut) | core now; phase 2 decides per tool |
| `feature/webpreview` | `ui` subpackage (5 Activities) + livecoding (LiveCodeEditor, ProjectFileExplorer) | phase 2 |
| `re/ui` (6 files) | NativeReActivity, ElfCompareActivity chrome, FunctionDetailDialog, CfgDialog/CfgView, NativeReRowAdapter | `:feature-re-tools` |
| `re/apk` (2026-12-13) | Arsc editor family, Jiagu unpack/dump, signing trio, Il2Cpp dumper, frida/loginjection/deepopt/privacy subpackages | already inside `re/` — extraction rides with `:feature-re-tools` |
| `feature/files` (82 files) | MainSettingsActivity (settings host), SidebarController/SettingsController chrome logic, EntryDialogs/SplitDialog/BatchPermissionsDialog/BookmarkShortcutDialog/OperationTasksDialog + bottom-bar pickers | `:app` core |
| `feature/database`, `feature/sqlite` | H2/KV/Realm ViewerActivities; SQLite viewer/schema/query Activities | phase 2 |
| one-off Activities | httpserv, lan, crypto (FileCrypto), dumper (PartitionDumperDialog), payload (PayloadDialog), hardening (HardeningDialog) | re-tools or phase 2, per dependency direction |
| `mcp` | McpServerActivity | core (shell-owned surface) |
| `util` (7 files importing Activity/Fragment) | **ProgressManager** (dialog host used app-wide), ErrorUtil, CopyUtil, EditorTasks, AppExecutors, RunUtil, DnsManager | core; **ProgressManager is cross-module UI infrastructure** — it stays with core and does not follow features into modules |
| `data/prefs` | SearchHistoryDropdown (dropdown UI component in a prefs package) | core (`ui/common` candidate) |
| vendored `modder.hub.dexeditor` (55 files, 5 Activities) | DexEditorActivity, TranslationModeActivity, AIOverViewActivity, EditFloatingMenusActivity, SettingsActivity | stays guarded per the UI plan; re-evaluate only with focused restoration coverage |

## 3. Format preview/edit packs — by file-type family

The host routes by **family**, not by format: formats are open-ended, families
are few and stable. Adding a format later means editing the pack's extension
list, never the host.

- The initial host-defined families: `document` (PDF, EPUB, office…),
  `image` (bitmap, vector, SVG, drawable), and `media` (audio, video,
  subtitles). A simple fallback `data` preview covers the rest. Archives
  stay host-owned initially.
- A pack declares the **families it claims** plus its handled extensions/MIME
  list per family. The host resolves the family. The host asks the pack
  registry. The host falls back to its built-in simple preview (text/hex).
  The host falls back to the system "open with" dialog when nobody claims
  the file.
- Extension point: build on the existing `ToolPlugin`/`ToolPack` SDK and the
  `file.opened` event track from [`plugin_plan.md`](plugin_plan.md). Add a
  declarative **preview handler** claim. The claim names the family and its
  extensions. The claim maps them to `createView` or an explicit-activity
  launch. Verify the pack certificate like other host-native rows.
- Existing `ui/viewer` screens become the seed of the first first-party pack
  (document/image/media). They keep working unchanged until their pack
  slice. Pack extraction also rebuilds their UI against the shared
  components. The rebuilt surfaces re-enter the wave gate (§ UI governance
  in the UI plan).
- Simple office previews (xls/docx/…) start life as packs; nothing
  format-specific enters the core.

## 4. Sequencing and dependency direction

1. **Interface decoupling first.** Feature code talks to core through narrow
   interfaces (service lookup / events). A module then compiles against
   `:core-util` without the app shell.
2. **Gradle module extraction second.** One module per PR. Dependencies point
   one way (`:feature-x` → shared/core). The app shell aggregates. The
   extraction PR makes no behavior change beyond wiring.
3. **Pack extraction third for viewer surfaces.** The first-party pack hosts
   the seed viewers behind the preview-handler claim. Only then consider
   moving the pack out of the repo build.
4. **Non-goals.** No behavior changes. No DI framework introduction. Every
   step stays reversible (`git revert` of one PR). Do not force a Big-Bang
   move of `feature/system`. Its tools graduate to modules only when their
   phase-2 slice happens.

Verification per slice follows the UI plan's §4 evidence rules. The JVM
suite runs. A focused instrumented class runs on the emulator. The moved
surface gets a manual smoke test. Record the evidence in that plan's latest
checkpoint when UI moved.

## 5. Code-state review, 2026-12-22

All numbers below come from commands run on this checkout on 2026-12-22.
No Gradle extraction has started. This section records design-review
findings and updates the sequence in §4. §4 governs general sequencing; §5
governs the re-sequenced order at the end.

### F1. Enforcement gap in ArchRulesTest Rule 2

Rule 2 in `ArchRulesTest` forbids `re/` imports of `ui.main`,
`feature.files`, `ui.viewer` and `feature.system`. The file lives at
`app/src/test/java/io/github/abdurazaaqmohammed/arch/ArchRulesTest.java`.
Rule 2 does not forbid `feature.apk`. The split plan divides
`feature/apk` in half, so this gap matters.

Measured 2026-12-22. `re/` files hold 12 import lines of
`io.github.abdurazaaqmohammed.feature.apk.*`. Seven lines import
`feature.apk.nativelib` (ElfParser, InstructionDecoder) from 7 files in 5
`re/` packages. Five lines are rider classes: DocumentsProviderInjector,
ApkInstallAnalysis, ApkEditorSwitcher, ApkPermissionAnalyzer,
FlutterToolsDialog. Separate count: `re/` files hold 12 import lines of
`io.github.abdurazaaqmohammed.ui.main.*` across 9 files. These edges are
legal today. They become compile errors on extraction day.

Fix: extend Rule 2 with `feature.apk` and seed the allow-list honestly.

### F2. Shared infrastructure misplaced in feature/apk/nativelib

`feature/apk/nativelib` holds ElfParser and InstructionDecoder. Consumers:
`re/` (7 files in 5 packages), `feature/files/FileOpener.java`, and
`mcp/McpNativeTools.java`. The grep count is 11 hits. The count includes the
two nativelib files themselves.
Both classes import only `java.*`. A test exists
(`app/src/test/java/io/github/abdurazaaqmohammed/feature/apk/nativelib/ElfParserTest.java`).

Decision recorded: this is shared low-layer infrastructure, not a
file-manager asset. Extract it first, candidate `:libs/native-lib`. It is
small, tested, and has clean downward dependencies. Use it as the rehearsal
for Gradle extraction.

### F3. Graduation gate for :feature-re-tools

A `:feature-re-tools` extraction PR must not start until the
`feature.apk`-edge ratchet reaches zero. The ratchet is Rule 2 extended with
`feature.apk` (see F1). The Rule 2 `ui.main` ratchet must reach zero too.

### F4. ApkInfoDialogs has no owning slice

`feature/apk/ApkInfoDialogs.java` measures 2,635 lines with 13 re imports.
No slice in this plan owns its split. Add a split slice. The `feature/apk`
family division cannot start before that slice lands. The 13 imports are
ratcheted under Rule 1 and flip to the gateway per
`docs/DOMAIN_BOUNDARIES_PLAN.md`.

### F5. Stale-data rule

Re-scan the counts in this file after each merged batch. Record the scan
date in §2 each time.

### F6. Phase-2 triage rule

Apply this triage to each Phase 2 package before its slice:

- consumed only by `re/` → re-tools;
- consumed by the shell and by `re/` → shared layer;
- serves file browsing only → core;
- pure preview → plugin pack.

### F7. Vendor-tree mapping requirement

The java roots outside `io/` and `modder/` are `android`, `com`, `mpmanager`,
`mt`, `rikka`. Each root needs a target-module mapping before extraction.
Known hints: `mt/signature` serves `re/apk` signing. `rikka/shizuku` sits at
the privilege layer. `com/luoye/dpt` serves jiagu unpack (`re/apk`).

### Resequence

The new order is plan-only. It replaces the sequence above for extraction
start. No extraction starts from this document.

0. Extend `ArchRulesTest` Rule 2 with `feature.apk`. Ratchet the measured
   edges from ~24 to zero.
1. Extract `:libs/native-lib` as the Gradle rehearsal.
2. Split ApkInfoDialogs.
3. Resolve the `feature/apk` family by family. The Aapt2 family needs an
   ownership decision: file-management half vs re half.
4. Extract `:feature-re-tools` once the ratchets reach zero.
5. Viewer surfaces become a pack via the preview-handler claim. FileOpener
   switches to the `file.opened` event track.
