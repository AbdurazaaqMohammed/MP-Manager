# Module split plan

Status: **plan, not an active change.** This records the agreed target
boundaries for splitting MP Manager into standalone Gradle modules and plugin
packs. No extraction starts under this file alone; each slice lands as its own
feature PR with its own tests, like every other change (see `agent.md` §0).

Related plans: [`plugin_plan.md`](plugin_plan.md) (plugin SDK tracks),
[`docs/UI_THEME_CONSISTENCY_PLAN.md`](UI_THEME_CONSISTENCY_PLAN.md) (UI
standardization — governs every surface listed here).

## 1. Target boundaries

| Module | Contents today | Rationale |
| --- | --- | --- |
| `:app` core (stays together) | App shell + file manager: `ui/main`, `feature/files`, `util/io`, `privilege`, plus the **generic editors** from `ui/editor` (text/paged text/hex editing, `CodeFormatter`/`BraceFormatter`, `EditorSettingsActivity`, vendored `modder.hub.dexeditor` tree) | `MainActivity` is both the shell and the file-browser host; the file manager and the shell are one product surface. `FileOpener` opens any text/hex file through the generic editors, so they belong to the browsing experience, not to RE tooling |
| `:feature-re-tools` (standalone Gradle module) | `feature/re` (+`ui` subpackage), `feature/dex`, `feature/apk`, `feature/arm64`, `feature/dumper`, `feature/jasm`, `feature/translation`, `feature/diff`, and from `ui/editor` the RE-only **Compare\*** family (`CompareDex/Hex/Text/Axml/Zip`, diff minimap/overlay views) and Arsc editor plumbing | Largest coherent block (~210 files); architecture already documented in [`reverse-engineering/ARCHITECTURE.md`](reverse-engineering/ARCHITECTURE.md); RE Activities already live inside their feature packages |
| Format preview/edit → **plugin packs, split by file-type family** | `ui/viewer` seed set: document family (EpubReader, PdfViewer), image family (ImageViewer, ImageEdit, Svg, Zoomable), media family (MediaPlayer, MusicService, Subtitle) — plus future simple office previews | Simple preview/edit is exactly what packs are for (see §3). Built against the existing `ToolPlugin`/`ToolPack` SDK; first-party pack first so the boundary hardens, then the pack can move out of the APK wholesale |
| Phase 2 (sequenced later) | `feature/webpreview`, `feature/database`, `feature/sqlite`, `feature/lan`, `feature/ftp`, `feature/httpserv`, `feature/system` tools | Interface decoupling first; these follow the same playbook once §4 steps exist |

`ui/editor` dissolves three ways: generic editors → core, Compare\*/Arsc-only
pieces → `:feature-re-tools`, and file-type-neutral diff rendering helpers
(`DiffMinimapMath`, `DiffColumnSelection`) → shared layer (or duplicated
decoupled copies when the shared layer would drag core APIs with it).

## 2. Stray-UI inventory (scanned 2026-12-12)

Everything below lives outside `ui/` today and must route to a target module
or pack. Moving any of it follows the UI plan's rule: **relocation is not
migration** — rebuild with shared components and re-enter the wave gate.

| Location | UI code | Target |
| --- | --- | --- |
| `feature/apk` (105 files) | APKExtractorActivity, ArscEditorActivity/Plus/Text, ArscTreeAdapter + ~14 dialogs (AppDetails, SignatureInfo, InstallInfo, Jiagu×2, Frida×2, Flutter, LogInjection, Aapt2Optimize…) | `:feature-re-tools` |
| `feature/system` (43 files) | 13 Activities (ToolsHub, ToolRunner, DocumentsBrowser, Logcat, SetEdit, StorageManager, CommandShell, AppOps×2, ScreenOcr + OcrSelectionView, WifiManager, ProcessMonitor, FridaConsole, shortcuts) | core now; phase 2 decides per tool |
| `feature/webpreview` | `ui` subpackage (5 Activities) + livecoding (LiveCodeEditor, ProjectFileExplorer) | phase 2 |
| `feature/re/ui` | NativeRe, ElfCompare, FunctionDetailDialog, CfgDialog/CfgView, NativeReRowAdapter | `:feature-re-tools` |
| `feature/files` (70 files) | MainSettingsActivity (settings host), SidebarController/SettingsController chrome logic, EntryDialogs/SplitDialog/BatchPermissionsDialog/BookmarkShortcutDialog/OperationTasksDialog + bottom-bar pickers | `:app` core |
| `feature/database`, `feature/sqlite` | H2/KV/Realm ViewerActivities; SQLite viewer/schema/query Activities | phase 2 |
| one-off Activities | httpserv, lan, crypto (FileCrypto), arm64, dex (DexBrowser), translation, dumper (PartitionDumperDialog), payload (PayloadDialog), hardening (HardeningDialog) | re-tools or phase 2, per dependency direction |
| `mcp` | McpServerActivity | core (shell-owned surface) |
| `util` (7 files importing Activity/Fragment) | **ProgressManager** (dialog host used app-wide), ErrorUtil, CopyUtil, EditorTasks, AppExecutors, RunUtil, DnsManager | core; **ProgressManager is cross-module UI infrastructure** — it stays with core and does not follow features into modules |
| `data/prefs` | SearchHistoryDropdown (dropdown UI component in a prefs package) | core (`ui/common` candidate) |
| vendored `modder.hub.dexeditor` (58 files, 5 Activities) | DexEditorActivity, TranslationModeActivity, AIOverView, EditFloatingMenus, Settings | stays guarded per the UI plan; re-evaluate only with focused restoration coverage |

## 3. Format preview/edit packs — by file-type family

The host routes by **family**, not by format: formats are open-ended, families
are few and stable. Adding a format later means editing the pack's extension
list, never the host.

- Host-defined families (initial): `document` (PDF, EPUB, office…), `image`
  (bitmap, vector, SVG, drawable), `media` (audio, video, subtitles), and a
  fallback simple `data` preview. Archives stay host-owned initially.
- A pack declares the **families it claims** plus its handled extensions/MIME
  list per family. Routing: host resolves the family, asks the pack registry,
  falls back to the host's built-in simple preview (text/hex) or the system
  "open with" dialog when nobody claims the file.
- Extension point: build on the existing `ToolPlugin`/`ToolPack` SDK and the
  `file.opened` event track from [`plugin_plan.md`](plugin_plan.md), adding a
  declarative **preview handler** claim (family + extensions → `createView`
  or explicit-activity launch, certificate-verified like other host-native
  rows).
- Existing `ui/viewer` screens become the seed of the first first-party pack
  (document/image/media). They keep working unchanged until their pack slice;
  extraction into the pack is also the moment their UI is rebuilt against the
  shared components and re-gated (§ UI governance in the UI plan).
- Simple office previews (xls/docx/…) start life as packs; nothing
  format-specific enters the core.

## 4. Sequencing and dependency direction

1. **Interface decoupling first.** Feature code talks to core through narrow
   interfaces (service lookup / events), so a module can compile against
   `:core-util` without the app shell.
2. **Gradle module extraction second.** One module per PR, dependencies point
   one way (`:feature-x` → shared/core); the app shell aggregates. No behavior
   change in the extraction PR beyond wiring.
3. **Pack extraction third for viewer surfaces.** First-party pack hosts the
   seed viewers behind the preview-handler claim; only then consider moving
   the pack out of the repo build.
4. **Non-goals:** no behavior changes, no DI framework introduction, every
   step reversible (`git revert` of one PR), no forced Big-Bang move of
   `feature/system` — its tools graduate to modules only when their phase-2
   slice happens.

Verification per slice follows the UI plan's §4 evidence rules: JVM suite +
focused instrumented class on the emulator + manual smoke of the moved
surface, recorded in that plan's latest checkpoint when UI moved.
