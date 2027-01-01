# Public APIs — capability catalog

This catalog lists the public capabilities of the app.
Read it before you add a cross-domain capability or a new UI surface.
Every entry names the entry point, the path, and the extension location.
Do not re-implement an entry in another place.
For call patterns, result handling, and test examples, read [DEVELOPER_INTERFACE_GUIDE.md](DEVELOPER_INTERFACE_GUIDE.md).
For naming and signature rules, read [INTERFACE_STYLE.md](INTERFACE_STYLE.md).

## Registration rule

- Register a new public API in this catalog in the same change.
- Do not merge an interface without a real consumer.
- Name the consumer next to the entry.
- Update the path when the package moves.

## Reverse engineering — re.api

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| Host → domain seam | `ReGateway` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/re/api/ReGateway.java` | Launch RE flows from host code through intents | RE activity launches from host code | `ReGateway` + `re/impl/DefaultReGateway` |
| Minimized session discard | `ReGateway.discardMinimizedSession` | nested in `ReGateway` | Drop the retained domain session of a detached minimized editor | A second session store discard path | `re/impl/DefaultReGateway` |
| Dex editor navigation | `EditorNavigation` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/re/api/EditorNavigation.java` | Build DEX editor intents from feature or re callers | Importing DEX editor activity classes | `EditorNavigationHolder` + `DefaultEditorNavigation` |
| Host capability callbacks | `ReHost` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/re/api/ReHost.java` | Give the domain shell services without a MainActivity import | Direct `ui.main` access from `re/` | `ReHost` default methods with a real consumer |
| Dex tool session | `DexToolsFacade` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/re/api/DexToolsFacade.java` | Drive the per-pane dex dialog flows | Dex dialog construction in host code | `DexToolsFacade` + the host binding |
| Dex open-with routing | `DexToolsFacade.OpenWith` | nested in `DexToolsFacade` | Route a file into the dex tool session | A second open-with decision table | `DexToolsFacade.OpenWith` |
| Native analysis | `NativeReFacade` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/re/api/NativeReFacade.java` | Expose ELF, Dart AOT, CFG and decompiler analysis outside `re/` | Direct `re.*` internal imports from tools | `NativeReFacade` + `re/impl` |
| APK signature tools | `ReGateway.newApkSignatureTools` | nested in `ReGateway` | Bind signature tool workflows to one host pane | Constructing `ApkSignatureToolsBridge` in host code | `ReGateway` + `re/impl/DefaultReGateway` |
| DEX class decompile | `DexDecompiler.decompileClassFromFile` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/re/api/DexDecompiler.java` | Decompile one class from a DEX file | Direct `Smali2Java` or `re.dex` internal calls | `ReGateway.dexDecompiler` |

## MCP services — mcp.api

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| MCP feedback port | `McpFeedbackPort` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/mcp/api/McpFeedbackPort.java` | Deliver feedback from MCP services to the UI | Toast or snackbar code inside MCP services | `ui/mcp/McpFeedbackPortAdapter` + `ServiceLocator.mcpFeedbackPort` |
| MCP notification port | `McpNotificationPort<T>` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/mcp/api/McpNotificationPort.java` | Deliver typed notifications from MCP services to a host service | Direct host service access from MCP code | `ui/mcp/McpNotificationPortAdapter` + `ServiceLocator.mcpNotificationPort` |

## Privilege — privilege.api

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| Privileged operations | `PrivilegeManager` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/api/PrivilegeManager.java` | Run root, Shizuku and installer operations | Direct `su` or `sh` calls | The `PrivilegeManager` mirrors |

## Remote files — feature.files.network

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| Remote operations | `RemoteClient` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/network/common/RemoteClient.java` | One protocol client per profile | A second remote client abstraction | `RemoteClient` implementations |
| Protocol descriptor | `NetworkProtocol` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/feature/files/network/NetworkProtocol.java` | Describe one protocol to the connection editor | Per-protocol editor forms | `NetworkProtocol` implementations |
| Protocol registry | `NetworkProtocolRegistry` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/feature/files/network/NetworkProtocolRegistry.java` | List and register protocols | A second protocol list | `NetworkProtocolRegistry.register` |

## Reading — domain.reader.core

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| Document reading | `ReaderEngine` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/reader/core/ReaderEngine.java` | TOC and search over one open document | A second reader abstraction | `ReaderEngine` implementations |

## Databases — feature.sqlite, feature.database

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| SQLite access | `SqliteSession` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/feature/sqlite/SqliteSession.java` | The SQLite slice the editor needs | A second SQLite wrapper | `SqliteSession` implementations |
| Database routing | `DatabaseOpen` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database/DatabaseOpen.java` | Send a database file to its editor | A second database router | `DatabaseOpen` detection table |

## Archives — util.archive

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| Deferred archive edits | `ArchiveStagingStore` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/util/archive/ArchiveStagingStore.java` | Stage and persist archive edits | A second archive staging cache | `ArchiveStagingStore` |

## Signing utilities — apkkit

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| Zip alignment | `ApkZipAlignUtil` | `apkkit/src/main/java/io/github/abdurazaaqmohammed/utils/ApkZipAlignUtil.java` | Align APK entries before signing | A second zipalign implementation | `ApkZipAlignUtil` |
| Certificate helpers | `CertUtil` | `apkkit/src/main/java/io/github/abdurazaaqmohammed/utils/CertUtil.java` | Read and build signing certificates | A second certificate parser | `CertUtil` |

## Plugin SDK — sdk and plugins.api

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| Tool contract | `ToolPlugin` | `sdk/src/main/java/io/github/abdurazaaqmohammed/plugins/api/ToolPlugin.java` | Declare one tool to the hub | A second tool interface | `ToolPlugin` implementations |
| Tool pack | `ToolPack` | `sdk/src/main/java/io/github/abdurazaaqmohammed/plugins/api/ToolPack.java` | Ship a group of tools | A second pack format | `ToolPack` implementations |
| Host extension points | `ExtensionRegistry` | `sdk/src/main/java/io/github/abdurazaaqmohammed/plugins/ext/ExtensionRegistry.java` | Register sidebar, menu and editor extensions | A second extension bus | `ExtensionRegistry` |
| Tool aggregation | `PluginRegistry` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/plugins/api/PluginRegistry.java` | Aggregate custom and legacy tools | A second tool registry | `PluginRegistry.register` |
| Pack hook base | `ExtensibleToolPlugin` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/plugins/api/ExtensibleToolPlugin.java` | Keep SDK hooks overridable in release builds | A second hook-preservation subclass | `ExtensibleToolPlugin` |
| Translation engines | `TranslationEnginePlugin`, `TranslationPluginRegistry` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/plugins/api/` | Register translation engines | A second translation registry | `TranslationPluginRegistry` |

## Business rules and model seams — domain and feature

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| APK signature trust | `ApkSignatureRules.defaultInstance` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/apk/ApkSignatureRules.java` | Shared by ApkInstallAnalysis and ApkInstallAnalysisBridge | Another v1-only or debug-certificate check | `ApkSignatureRules` with its JUnit tests |
| Recycle bin list rules | `RecycleBinFilterRules.defaultInstance` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/recyclebin/RecycleBinFilterRules.java` | Shared by RecycleBinDialog and RecycleBinActivity | Another recycle-bin filter or sort loop | `RecycleBinFilterRules` with its JUnit tests |
| Terminal history storage | `ServiceLocator.terminalHistoryRepository()` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/system/linux/TerminalHistoryRepository.java` | Load and save history for `CortexTerminalStore` | UI-owned history files | `data/system/linux/TerminalHistoryFileAdapter` |
| Terminal transcript rules | `TerminalTranscript` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/system/linux/TerminalTranscript.java` | Bound and render output for `CortexTerminalSession` | A second transcript engine | `TerminalTranscript` with its JUnit tests |
| Terminal history rules | `TerminalHistory` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/system/linux/TerminalHistory.java` | Merge and recall commands for `CortexTerminalStore` | A second command history | `TerminalHistory` with its JUnit tests |
| Translation entry storage | `ServiceLocator.translationEntriesStore()` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/editor/text/TranslationEntriesStore.java` | Read and write entries for `TranslationEntriesIoHelper` | UI-owned streams and provider access | `data/editor/text/TranslationEntriesStoreAdapter` |
| Installed extra packs | `ServiceLocator.installedExtraPacks()` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/settings/InstalledExtraPacks.java` | Supply removable engine packs to `SettingsExtraPacksHelper` | UI-owned pack storage operations | `data/settings/InstalledExtraPacksFileAdapter` |
| APK regex rules | `RegexRuleHelper` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/apk/RegexRuleHelper.java` | Shared by `ApkOptEngineBridge` | Another regex install check | `RegexRuleHelper` with its JUnit tests |
| Split base rules | `SplitBaseHelper` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/apk/SplitBaseHelper.java` | Shared by `MergeUtil` and `ApkOptEngineBridge` | A second split base lookup | `SplitBaseHelper` with its JUnit tests |
| APK optimization compression rules | `ApkOptCompressionRules` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/apk/ApkOptCompressionRules.java` | Shared by `MergeUtil` and `ApkOptEnginesAdapter` | A second compression decision table | `ApkOptCompressionRules` with its JUnit tests |
| Archive store method rules | `ArchiveStoreMethodRules` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/apk/ArchiveStoreMethodRules.java` | Shared by `ApkResultHandler` | A second store method decision | `ArchiveStoreMethodRules` with its JUnit tests |
| Modified entry rules | `ModifiedEntryRules` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/apk/ModifiedEntryRules.java` | Shared by `ApkResultHandler` | A second modified entry decision | `ModifiedEntryRules` with its JUnit tests |
| Staged entry rules | `StagedEntryRules` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/apk/StagedEntryRules.java` | Shared by `ApkResultHandler` | A second staged entry decision | `StagedEntryRules` with its JUnit tests |
| Install queue policy | `InstallQueuePolicy` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/apk/InstallQueuePolicy.java` | Shared by `ApkInstallDialogHelper` | A second install queue decision | `InstallQueuePolicy` with its JUnit tests |
| APK endpoint extraction | `ServiceLocator.apkToolsEndpoints()` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/domain/apk/tools/ApkEndpointTools.java` | Scan APK DEX and resource strings for `ApkEndpointDialog` and MCP `mp_apk_extract_endpoints` | A second DEX or ARSC endpoint scanner | `data/apk/tools/ApkEndpointToolsImpl` |

## Shared utilities — util

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| Stream, file, and ELF helpers | `FileUtils` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/util/io/FileUtils.java` | Copy streams and check strict ELF magic | A new copy loop or ELF magic reader | `FileUtils` |
| Hashing and hex | `HashUtil` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/util/hash/HashUtil.java` | Hash streams and format lowercase hex | A second SHA-256 factory or hex loop | `HashUtil` |
| Threading | `AppExecutors` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/util/misc/AppExecutors.java` | Background pools and main dispatch | Ad-hoc threads and handlers | `AppExecutors` |
| Credential storage | `CredentialVault` | `mp-core/src/main/java/io/github/abdurazaaqmohammed/util/security/CredentialVault.java` | Store archive and network secrets | A second credential store | `CredentialVault` |

## UI components — ui.common

All screens live under `ui/`. Features do not own main UI.
Compose pages from these standard components.

| Capability | Entry point | Path | Use it for | Do not re-implement | Extend at |
| --- | --- | --- | --- | --- | --- |
| Page base | `BaseActivity` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/base/BaseActivity.java` | Base for every screen | A new mandatory activity base | `BaseActivity` |
| Dialog factory | `BaseDialog` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/base/BaseDialog.java` | Build every dialog and bottom sheet | Raw `MaterialAlertDialogBuilder` or `BottomSheetDialog` calls | `BaseDialog` |
| Fields and rows | `MpFields` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/components/MpFields.java` | Text, search, select, checkbox, switch, slider rows | Hand-built field layouts | `MpFields` |
| Buttons | `UiButtons` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/util/UiButtons.java` | Text, icon and responsive bar buttons | Hand-built button styles | `UiButtons` |
| Popup menus | `PopupMenus` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/util/PopupMenus.java` | Show every popup menu | Raw `PopupMenu` construction | `PopupMenus` |
| Feedback | `MpFeedback` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/components/MpFeedback.java` | Snackbar and Toast feedback in activity code | `Toast.makeText` in activity code | `MpFeedback` |
| App font | `AppFont` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/util/AppFont.java` | Apply the font to programmatic text | A second font applier | `AppFont` |
| Dialog font and layout | `DialogUtil` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/util/DialogUtil.java` | Apply fonts to dialog chrome | A private applyChrome wrapper | `DialogUtil.applyAppFont` |
| Dialog scroll bounds | `KeyboardUtil` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/util/KeyboardUtil.java` | Bound dialog content above the keyboard | A private boundedScroll wrapper | `KeyboardUtil.boundedScroll` |
| Activity receiver unwrap | `UIHelper` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/util/UIHelper.java` | Unwrap a View context to its host Activity | A private asActivity helper per screen | `UIHelper.asActivity` |
| Minimum touch height | `KeyboardUtil` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/util/KeyboardUtil.java` | Measure the minimum usable height for a view | A private minimumHeight wrapper | `KeyboardUtil.minimumHeight` |
| Theme colors | `ThemeRegistry` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/theme/ThemeRegistry.java` | Resolve colors from the applied theme | A new palette policy | `ThemeRegistry` |
| Page scaffolds | `SettingsPageScaffold`, `FormPageScaffold`, `ListPageScaffold` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/components/` | Bind the page structure for each page type | A second scaffold family | The scaffold classes |
| Confirming switch | `ConfirmingSwitch` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/util/ConfirmingSwitch.java` | Switch with a confirmation dialog | Hand-rolled revert logic | `ConfirmingSwitch` |
| Info expander | `MpInfoExpand` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/components/MpInfoExpand.java` | Explanation body in settings rows | A second expander component | `MpInfoExpand` |
| Path breadcrumb | `PathBreadcrumbBar` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/views/PathBreadcrumbBar.java` | Filesystem path breadcrumbs | A second breadcrumb bar | `PathBreadcrumbBar` |
| File name text | `FileNameTextView` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/views/FileNameTextView.java` | File name rows with visible extensions | A second file name view | `FileNameTextView` |
| Minimized editor registry | `MinimizedEditors` | `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/common/util/MinimizedEditors.java` | Park, restore and discard minimized editor sessions | A second minimize registry | `MinimizedEditors` + the `Host` port |
| Minimized host port | `MinimizedEditors.Host` | nested in `MinimizedEditors` | Supply the shell: main activity class, staged archive lookup, detached session discard, drawer refresh | Reflection into `ui.main` or `re.*` from `ui/common` | `App` composition root binding |

## Graph dialog frame

`GraphDialogFrame` hosts a graph canvas with actions and collapsible block details.
Path: `app/src/main/java/io/github/abdurazaaqmohammed/ui/common/components/GraphDialogFrame.java`.
Consumer: `re/ui/CfgDialog`.
Pass a canvas view and callbacks without graph model dependencies.
Extend this frame instead of copying its controls.

## PLANNED (not existing)

These capabilities are planned. No code exists for them today.
Do not call them. Do not add partial implementations.

| Capability | Planned entry point | Use it for | Status |
| --- | --- | --- | --- |
| Signing surface | apkkit `sign` / `analyze` | Sign an APK and inspect its signature record | planned |
| Remote display path | `RemoteClient.displayPath()` | Show a stable display path for a remote entry | planned |
| Result callbacks | `ResultSink` host callbacks | Return tool results to the host without an activity result | planned |
| Preview registry | `PreviewRegistry` | Route file previews by family | deferred |
