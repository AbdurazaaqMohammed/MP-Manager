# UI / Theme Consistency Plan — MP Manager

Updated: 2026-12-12. **Status: incremental adoption in progress; shared gallery gate accepted.**

This is the active implementation plan. The detailed audit, historical inventories,
commands, device results and scope limits through §8.188 are preserved in
[UI_THEME_CONSISTENCY_HISTORY.md](UI_THEME_CONSISTENCY_HISTORY.md).
References to legacy §8.x entries resolve in that archive. Historical inventories
describe their point in time; later validation entries supersede them.

## 1. Goal and implementation rules

Give first-party screens a consistent Material 3 feel while preserving the existing
brand, system/light/dark/black modes, accents, theme packs and plugin themes.

- Migrate one screen or shared helper at a time. Preserve preference keys, IDs,
  callbacks, strings, result codes, storage formats and edit/restoration behavior.
- Reuse `ThemeRegistry` and the calling view/activity's applied theme for colors.
  Preserve theme-pack precedence and the black-theme dynamic-color restrictions.
  Do not add a competing palette policy or infer colors from theme IDs.
- Compose existing `BaseActivity` with `SettingsPageScaffold`, `FormPageScaffold`
  or `ListPageScaffold` where appropriate; do not add a mandatory Activity base class.
- Use `MpFields` for outlined inputs, exposed selects, checkboxes, switches and
  integer sliders; `UiButtons` for actions. Maintain accessible labels and 48dp targets.
- Use `BaseDialog.builder` and `DialogUtil.showHorizontal` for action dialogs.
  Inflate custom content and construct widgets with `builder.getContext()`.
- Use `PopupMenus` for themed popups and `MpFeedback` where its footer/IME/Toast
  routing fits the existing behavior. Preserve action/dismissal contracts.
- Programmatic text calls `AppFont.applyTo`, preserving bold/italic. Keep intentional
  monospace data/pager text and system-font glyphs where required.
- Triage literals individually: white tint masks, over-video scrims, warning colors
  and accent token definitions can be intentional. Preserve icon/type-pack contracts.
- Treat vendored/editor trees as guarded. Change first-party chrome with focused
  restoration coverage, especially where `onThemeChanged()` is overridden.
- Do not add speculative `MpDialogs`, `MpPopups` or palette facade APIs.

## 2. Completed foundations

- [x] Audit of build variants, theme pipeline, shared controls and inconsistencies
  (historical §§2–4).
- [x] `MpFields`, shared popup/feedback and dialog action sizing; ThemeDialogs and
  archive-password prompt adoption (historical §§8.4–8.15).
- [x] Settings/form/list scaffolds and debug reference screens.
- [x] Gallery gate across API 23/26/27/31/36, built-in themes, accents/packs,
  font scaling, debug RTL, landscape/tablet sizing, keyboard and accessibility nodes
  (historical §8.16). Real TalkBack speech/gesture acceptance remains open.
- [x] Original F6 literal-color sites triaged (historical §§8.111–8.115).

## 3. Remaining adoption work

All waves remain partial. A migrated dialog or passing focused test does not establish
screen-wide theme, accessibility or restoration acceptance.

| Wave | Implemented baseline | Next / remaining scope |
| --- | --- | --- |
| A — common UI | Fields, scaffolds, ThemeDialogs, popup/feedback, search history, marquee motion gates; ErrorUtil dialogs; About/library dialogs (builder-context bounded-scroll body, body app-font walk, 48dp buttons); NativeToolManager prompts (consent + pack-server URL on `BaseDialog`, URL field via `MpFields`, download progress builder-context); Notify_MT + AlertProgress/AlertCircularProgress shared Dex helpers (builder-context construction, app-font chrome/body texts, press-again via `MpFeedback`, BadToken swallow preserved); plugin prompts (PackPrompts no-checksum confirm + activity Toasts via `MpFeedback`, PluginTrust consent, PluginThemeRequests apply, HookOrder manager — all on `BaseDialog` with shared chrome; trust/theme/hook dialogs need installed plugin packages); StorageUtil storage-row popup via `PopupMenus` + explicit app fonts on programmatic row texts; message-only trio (multi-select help, shared-root SFTP confirmation in FTP dialog + SFTP page) on `BaseDialog`/`showHorizontal` with per-file `applyChrome`; ProgressManager dialogs (builder-context progress body with app fonts, 48dp hide/pause/cancel buttons, confirm-cancel chrome on `BaseDialog`/`showHorizontal`, double-back and notifications-needed feedback via unanchored `MpFeedback`) | Remaining common utilities and feedback contracts; broader overlay/accessibility review |
| B — settings | EditorSettings, MainSettings and Dex Settings chrome; unified settings row coverage; privilege-channel cards (§8.189–8.190); SettingsController dialogs (installed-themes, bottom-bar reset, reboot options/confirm, clear-cache) + controller feedback via `MpFeedback`; LauncherIconDialog chooser (builder-context bounded scroll, app-font note/labels, 48dp rows, `MpFeedback` apply feedback); FileMenuDialog grid branch (builder-context construction, 48dp edit button/grid rows; bottom-sheet branch unchanged); SidebarController (storage/tool/pin long-press popups via `PopupMenus`, recycle-bin item/empty/delete-selection dialogs on `BaseDialog` with shared chrome, controller feedback via `MpFeedback`); BookmarksController (bar/item long-press popups via `PopupMenus`, add-group/adjust-height dialogs gain shared chrome, controller feedback via `MpFeedback` anchored at the bottom bar); ToolsHubActivity (plugin-info/external/event-consent/remove-pack dialogs on `BaseDialog`, card/tool long-press popups via `PopupMenus`, controller feedback via `MpFeedback`); MainActivity dialog tail (Shizuku guide prompt + recycle-bin list/item/empty dialogs on `BaseDialog` with shared chrome, recycle feedback via `MpFeedback` anchored at the bottom bar) + MainActivity feedback sweep (27 `Extensions` sites via `MpFeedback` anchored at the bottom bar; the 3-arg details overload at the create-failure site retained) + popup tail (hidden-files menu + plugin toolbar-actions menu via `PopupMenus`; no raw `PopupMenu` remains in the activity); DeadManProtectedRulesDialog (builder-context bounded body, app fonts); DeadManWarningDialog countdown gate + staging confirm (builder-context bounded body; timer/bind/cancel contracts preserved); ShellSafetyGateDialog countdown gate (builder-context bounded body, inactive-guard passthrough preserved); PartitionSafetyGuard countdown gate (builder-context bounded body; attachFlashCountdown existing-dialog path unchanged); ThemeEditorDialog manager cluster + editor body + subdialogs (manager/new-menu/actions/delete dialogs, `EditorState.show`, file-type-icons chooser and wallpaper-scope/launcher single-choice dialogs on `BaseDialog` with bounded bodies/lists, app-font chrome/rows, 48dp rows/buttons/chips, `MpFields` name field, `MpFeedback` toasts); DocumentsBrowserActivity dialogs (long-press actions + edit-pin-label on `BaseDialog` with builder-context input and shared chrome, `MpFeedback` no-picker feedback); WifiManagerActivity dialogs (add-profile/tile-help/QR/root-grant on `BaseDialog` with bounded bodies and shared chrome, copy/share menus via `PopupMenus`, `MpFeedback` feedback); AppOpsDetailActivity dialogs (disable/clear/uninstall confirms + kernel/op/standby single-choice pickers on `BaseDialog`/`showHorizontal` with shared chrome, `MpFeedback` feedback); ProcessMonitorActivity dialogs (force-stop confirmations on `BaseDialog`/`showHorizontal` with shared chrome, `MpFeedback` self-stop/stopped/app-info feedback); SystemImageMountManager image-options dialog (`BaseDialog`/`showHorizontal` with shared chrome, `MpFeedback` invalid-filesystem feedback anchored at the host bottom bar); ToolShortcuts feedback (pin outcomes via `MpFeedback` anchored at the host bottom bar); StorageManagerActivity feedback (all `Extensions` sites to unanchored `MpFeedback`; its dialogs were already on `BaseDialog`) | Preference rows and remaining settings; activity-monitor integration blocked (historical §8.20) |
| C — file/APK dialogs | Split/merge, command profiles, entry/bookmark/search/property/FTP dialogs; signing/archive managers, Open With, hardening, nine-patch and log-injection dialogs; Jiagu dump/unpack dialogs; batch-extract determinate progress dialog (§8.191); InstallInfo comparison sheet; AppDetails dialog; SignatureInfo dialog; log-injection level exposed-select; batch text-replace form/confirmation; bulk-AXML replace form/confirmation; Privacy Sanitizer audit dialog construction; Tools sheet + encrypt/decrypt password dialogs (#251: builder-context rows, bounded scroll, `showHorizontal`, app-font title/buttons/inputs/summary); OperationTasksDialog (builder-context construction, bounded scroll body, app fonts, 48dp rows/OK, `colorOutlineVariant` divider); FilePickerDialog (builder-context main/typed-path/sort subdialogs, bounded sort body, 48dp header buttons/rows/sort options, token selection colors, `MpFeedback` with the non-Activity Toast fallback preserved); SplitDialog feedback (all `Extensions` sites to `MpFeedback` anchored at the host bottom bar; too-small/failed/no-parts messages localized en+zh); ApkInstallDialogHelper install-complete dialog (`BaseDialog`/`showHorizontal` + chrome, `MpFeedback` for install-failed/cannot-launch/copied); Aapt2OptimizeDialog (main/chooser/profile-manager/edit/delete/install dialogs on `BaseDialog` with builder-context forms and chrome, `MpFeedback` profile-saved/install/opt-done feedback); ApkInfoDialogs feedback (all `Extensions` sites to `MpFeedback` anchored at the MainActivity bottom bar; cannot-share/path-not-accessible messages localized en+zh); ApkOverlayTools feedback (all `Extensions` sites to `MpFeedback` anchored at the MainActivity bottom bar; fourteen hardcoded messages localized en+zh); ApkResultHandler feedback (all `Extensions` sites to `MpFeedback` anchored at the MainActivity bottom bar); APKExtractorActivity feedback (all `Extensions` sites to unanchored `MpFeedback`; raw root-action confirm dialogs remain); FileOpener feedback (all 46 `Extensions` sites to `MpFeedback` anchored at the MainActivity bottom bar; error/unsparse/split-install messages localized en+zh); FilePropertiesDialog feedback (all `Extensions` sites to `MpFeedback` anchored at the MainActivity bottom bar; symlink updated/failed messages localized en+zh) | Runtime review of compile-only migrations; Open With drawer gestures verified on device (modal dialog blocks edge swipe, opens after dismiss); clone dialog migrated (builder-context, 48dp sign controls, invalid-name `MpFeedback`); Jiagu unpack messages verified on a crafted protected APK (not-protected/no-dump/confirm legs); Optimize APK dialog (#257: BaseDialog construction, bounded scroll body, 48dp/app-font chrome, files-to-delete editor/reset-confirm and deep-warning confirm); XposedPatcherDialogs (main patch dialog builder-context bounded scroll, bypass/profiles/save/install dialogs on `BaseDialog`, feedback via `MpFeedback`; full-flavor test source set added); natural-sort toggle/preview/execution verified on device (MultiRename leg) |
| D — tools/databases | DatabaseOpen and SQLite/H2/Realm/key-value dialog/field migrations; Realm/H2/key-value app-font chrome; SQLite schema font/targets; SQLite viewer font/search/targets; SQLite query font/action targets; SetEdit dialogs and Logcat Settings dialog; StorageManager delete dialogs and page/cache chrome; PartitionDumper dialogs; Logcat page chrome; SetEdit page chrome; StorageManager auto-clear progress dialog; PartitionDumper dump/flash flows; PartitionDumper dump-confirmation picker flow; KV viewer page/dialog chrome and restoration; H2 viewer page/dialog chrome and restoration; Realm viewer page/dialog chrome and restoration; SQLite viewer page/dialog chrome and restoration; PartitionDumper flash image-picker flow (current slice); LogcatActivity tail (clear-crashes/crash-delete/crash-detail dialogs on `BaseDialog`/`showHorizontal`, bounded detail body, `MpFeedback` anchored at the controls bar replacing all `Extensions` feedback); SqliteViewerActivity feedback (all `Extensions` sites to `MpFeedback` helpers; unanchored fallback as this layout has no bottom bar) | — |
| E — editor/dex | Rename/search/build/switcher controls, class viewer, paged-editor dialogs and save safety; flowchart export; DexTools dialogs; saved-dictionary manager/summary/delete dialogs; class access-flag/annotation editor dialogs; TranslationMode jump/filter/replace/language/edit/service/check/bottom-bar/auto-translate/exit dialogs + page chrome; status-strip jump/charset/linebreak/statistics dialogs + EOL `MpFeedback`; jump-to-line dialogs (Dex smali, text compare, dex compare); Smali instructions dialog chrome; editor edit/file popup menus via `PopupMenus`; reload/close/read-only dialogs; compilation-options + exit-confirmation dialogs; Unified syntax-picker trio; Dex load/compile-error dialogs (+ restored `COMPILE_ERROR:` producer); Dex batch-export dialog; Dex batch-failure dialogs (string-replace + rename); smali feedback via `MpFeedback` (Dex + Unified transforms); CompareHex saved-state (diff-only filter + scroll); CompareText/Dex saved-state (filter/mode + scroll/diff-screen); CompareAxml scroll restoration; Axml/Hex diff tokens via `colorError` + `diffAdded`/`diffModified` attrs; CompareDex diff palette via the same tokens (class-list badge blue remains literal); TextEditorActivity dialog tail (12 sites); HexEditorActivity dialog tail (11 sites); TranslationMode tail (format-check prompt + replacement-errors dialogs on `BaseDialog`/`showHorizontal` with shared chrome, activity feedback via `MpFeedback`; in-dialog `Extensions` feedback retained for dialog-window anchoring); HtmlViewerActivity security-warning + bounded view-source dialogs; EditorLongPressHints hint dialog (builder-context body, BadToken/persist-exactly-once contracts preserved); DrawablePreviewDialog (builder-context main/XML-source dialogs, bounded scroll bodies, token-colored 48dp state chips with selected state, 48dp action buttons, `MpFeedback` copy/share feedback; `ZoomableImageView` disallows parent interception so pan/zoom survives the bounded body); ApkEditorSwitcher feedback (loading + companion-launch failure via `MpFeedback` anchored at the host bottom bar); ArscEditorPlusActivity feedback (activity-level `Extensions` sites to `MpFeedback`; three in-dialog bad-regex sites retain dialog-window `Extensions` per the TranslationMode precedent; raw builders remain); HexEditorActivity feedback (all `Extensions` sites to `MpFeedback` helpers; unanchored fallback as the layout has no bottom bar) | Remaining TranslationMode/editor chrome; remaining Smali actions (none in builder tail); AIOverViewActivity dialogs (disclaimer + prompt-editor on `BaseDialog`, prompt field via `MpFields`, press-again via `MpFeedback`) |
| F — web/native/remaining | Existing shared foundations available; boot/payload inspect dialogs; FlutterTools dialogs; Frida module dialogs; Frida gadget dialog/patcher dialogs; FridaConsoleActivity picker/sort dialogs (builder-context app picker with app-font/48dp rows, `MpFeedback` root-required/pick-package feedback); Arm64DisassemblerActivity feedback (all `Extensions` sites + ELF-not-found `Toast` to `MpFeedback` helpers; 27 hardcoded messages localized en+zh); WebPreviewUiHelper and ProjectFileExplorer dialogs; Studio import dialogs, project popup and recent-card font; archive-subproject chooser; JS console details dialog; explorer row/badge sizing; smart web-opening dialog; comic tune dialog; search-within-results refine dialog + results title/row fonts; Rive viewer dialogs + spinner targets/labels; Studio page chrome (48dp more target with menu label, recent-card minimum height, toolbar navigation description, library search app font/behavior); explorer search chrome (48dp header/buttons/close, outlined TextInputLayout field, toggle description state); editor header/search-bar chrome (48dp row/actions, outlined field, toggle label state; `WorkspacePanelController` chrome estimate 138dp→146dp + 56dp search fallback); editor tabs/symbol/footer chrome (48dp rows, tab close, symbol chips, info button; chrome estimate →194dp); native inspector page chrome (toolbar up description, programmatic-label/search app fonts, selected tab state, go-to dialog construction, search-query restoration across recreation); native FunctionDetail/Cfg dialogs (BaseDialog construction, bounded scroll/graph bodies, app-font prose, selected tab state); native row adapter (48dp minimum rows, non-mono title/subtitle app fonts); ELF-compare chrome (toolbar up description, status app font, TabLayout verified); ELF-compare saved-state (files/labels/tab/picker flag, recompute-on-restore); native row/status localization (71 en+zh keys, exported-report contract preserved); search-history attachment (live-reload explorer + editor fields); native download-consent dialog (BaseDialog construction); Studio library-search history attachment + explicit query restoration + MpFields conversion; toolbar title fonts via BaseActivity walk; quick-transfer dialogs (builder-context peer/manual/PIN construction, bounded scrolls, 48dp manual/LAN rows, app-font chrome; peer PIN prompt not device-driven — no mDNS peers on emulator); MCP server panel (BaseDialog add/delete/mode dialogs, builder-context `MpFields` path field, `MpFeedback` feedback, 48dp page/rule rows, explicit app fonts on text-field inputs and programmatic labels); ImageViewer dialog tail (delete confirmation + properties on `BaseDialog`/`showHorizontal` with shared chrome, native-report dialog builder-context bounded scroll with intentional monospace, `showError` via `MpFeedback` anchored at the viewer bottom bar; comic-options bounded scroll extracted to a shared helper); MediaPlayer dialog tail (settings/subtitles/delay/skip-duration/codec dialogs on `BaseDialog`/`showHorizontal` with shared title/list/message chrome, `MpFeedback` aspect/subtitle feedback; codec download legs not device-driven); ImageEdit dialog tail (custom-aspect/resize forms on builder-context `MpFields`, EXIF editor bounded scroll with labeled fields + 48dp calendar buttons, strip/exit/crop-quality confirmations, more-menu via `PopupMenus`, `MpFeedback` errors; framework date/time pickers unchanged); MiniPlayer dialog (builder-context custom-view construction, app-font body walk, 48dp transport buttons, `MpFeedback` playback errors); SmaliMethodFieldList dialogs/popups (nav-menu prefs on `BaseDialog` with bounded scroll + 48dp switch rows, method/field/strings popups via `PopupMenus`, override prompt + strings/cleared feedback routed; override prompt needs an overriding subclass); Dex SearchFragment tail (unsaved-warning + exclude-list dialogs on `BaseDialog` — exclude field now builder-context `MpFields` multiline — tree-options popup via `PopupMenus`, replace-error/large-search dialogs shared construction, search-limit feedback via `MpFeedback`; in-dialog validation feedback retained on the activity-anchored route); TreeAdapter popups/dialogs (search/snippet/modified/history popups + copy submenu via `PopupMenus`, deleted-prompt + delete dialogs on `BaseDialog` with shared chrome; search/modified/history variants share the verified construction); DexEditorActivity popup tail (last raw `PopupMenu` — History "Recently" header Clear-all — via `PopupMenus`, header menu target 48dp with label; no raw PopupMenu remains in the activity); GraphFragment flowchart popup (drawer-button long-press copy/Locate menu via `PopupMenus`); LiveCodingWorkspace dialogs (unsaved/tab-close/guard/project-info/workspace-help on `BaseDialog` with shared chrome; workspace Toasts remain for a feedback slice); Pdf/Epub viewer feedback (`cannot_open_item` ×8 + EPUB open-failure via `MpFeedback` null-anchor Toast fallback; open-failure duration LONG→SHORT recorded) | Broader dialog layout/restoration acceptance; exported-report localization (product decision) |

Recent database evidence is in historical §§8.152–8.188. The signing branch matrix
and validation gate are in §§8.108–8.148; paged-editor save/session fixes are in
§§8.119–8.123. Preserve that coverage without repeating unrelated suites per slice.

Explicit deferrals and boundaries:

- `FileIconSpec` light-theme gray FILE artwork: runtime review of icon/type-pack
  behavior before changing its color branch (F4).
- Manifest placeholder themes (F10): verify a visible cold/warm-start mismatch
  before changing manifest policy.
- Activity-monitor settings: existing manifest/preference-resource integration
  defects must be resolved before migration (historical §8.20).
- Production RTL locale review and real TalkBack speech/gesture review remain open (accessibility-node contracts and forced-RTL drawer mirroring are now instrumented — see §5 TalkBack/RTL evidence; manifest already declares `supportsRtl`).
- Comic-viewer gesture interplay and 100-image performance remain open;
  synthetic pack coverage does not establish real-pack palette design contrast.
- New feature UI enters this plan when implemented. Merging a feature does not
  complete its theme migration. `agent.md` remains a separate feature roadmap.

### Module split interaction

[`MODULE_SPLIT_PLAN.md`](MODULE_SPLIT_PLAN.md) and
[`DOMAIN_BOUNDARIES_PLAN.md`](DOMAIN_BOUNDARIES_PLAN.md) move code into
domain packages, standalone modules and plugin packs. Moving code is not
migration: UI that relocates does not inherit acceptance. Rebuild such
screens with the shared components (`MpFields`, `UiButtons`, `BaseDialog`,
scaffolds, `ThemeRegistry`), re-enter the owning wave's adoption gate, and
record the slice as usual. The same-change adoption rule applies to pack UI
from the change that extracts it. Cross-module UI infrastructure that stays
in core (e.g. `ProgressManager`'s hosted dialogs) keeps its existing gates.

**UI freeze for the domain-boundary work (2026-12-13):** while this plan's
waves are being closed wave-by-wave, the `re/` relocation moves screens
**verbatim** — no shared-component re-splicing, no layout edits, no dialog
restyling in move changes. Moved surfaces keep their existing open gates in
the waves above, unchanged; rebuild-and-re-gate applies only when a
coordinated re-splice slice touches that surface after its wave closes.
Move changes may touch imports, package paths, manifest entries and facade
call-sites — never rendering or interaction code (also `agent.md` §0 rule 12).

### PR review intake — 2026-12-11

The following intake tracks feature branches under repair and corrected features as
they land. All 30 cohort PRs (#189–#219 reviewed 2026-12-11) have now merged after
repair; their focused behavioral checks do not complete UI adoption. Carry their
surfaces into the relevant wave below; do not mark migration complete from a feature
merge. Findings and merge evidence are in [PR_REVIEW_2026-12-11.md](PR_REVIEW_2026-12-11.md).

| Wave | Incoming scope (landed features; adoption pending) | Adoption / restoration gate |
| --- | --- | --- |
| A/B | #205 expanded theme color/syntax editor | Chip labels/state announcements, app font, large-font layout, draft/reset/cancel and wallpaper-scrim save/reload |
| C | #191/#194/#213 logging options; #198 encryption option; #199 signing import/export; #208 archive file/folder creation; #218 batch-rename ordering | Preserve shared builder context, MpFields and actions; scroll/focus/IME and drafts; explicit export protection; nested-container write-back and autosign; nonadjacent drag order, accessible move actions and no-clobber preview/apply |
| E | #193/#195 Jasm listing/editor; #201/#202 paged cache/search/results | First-party toolbar/fields/actions, bounded copy/share, query/case/match restoration, edit/save/discard/recreation and cache/session consistency |
| F | #189/#196 HTTP configuration/status/browser; #203 LAN receive/share/send/discovery; #204 S3 profile/region; #211 native JNI/decompiler/CFG/ELF comparison; #216 EPUB reader | Shared chrome and app font, theme-token reading palette, access-mode/permission feedback, dialog/picker/export/chapter/scroll restoration, lifecycle/Stop ownership, original-file write-back and CFG selection rendering |

The reviewed fixes #197/#206/#215 fit existing Wave C rename/restore/menu/Open With
coverage; #207/#209 fit Wave D SQLite schema/Info coverage. #214's PDF artwork belongs
to existing icon/type-pack checks (flat/3D, overrides, hidden-row dimming and readable
artwork). These changes add no new screen and do not establish full theme, layout or
accessibility acceptance. #192's roadmap rewrite must preserve this plan's authority
and same-change adoption rule before replacing `agent.md`.

Merged intake: #199 adds signing import/export actions and passphrase prompts to
Wave C; exports now contain protected P12 and public certificates. #200 extends the
existing Wave E syntax/formatter picker with Lua; #210 changes existing Wave F web
dependency reporting and cache invalidation; #212 changes existing Wave D metadata
fallback without adding controls. Their behavioral checks and exact merge evidence
belong in the review report, while screen/theme/restoration gates remain open here.
New #217 PDF brightness/contrast/page-fit settings entered conditional Wave F
viewer intake: themed controls/app font, bitmap/zoom/fit behavior, per-document
state, recreation, narrow/large-font layout and live-setting dismissal.

#201/#202 are merged: cache replacement and snapshot search passed actual Save,
revisit, search/cancel/Discard and recreation checks. #205 is merged after fresh
imported/provider scrim edit/transparent/Reset Save/reopen checks. Query/restoration
and full theme/accessibility acceptance remain open. #217 is merged after repair
(contrast/brightness/fit preserve zoom/pan; contrast no longer resets zoom/pan;
live settings persist when dismissed, so verify that existing dismissal contract
rather than imply a rollback). #218 is merged after repair (nonadjacent drag order,
accessible move actions with MenuItem enablement, unchanged-file destination
protection). #219 is merged (resource/format integrity verified on the final
candidate: 24 XML files, no duplicate names, 524 resources / 533 variants /
9 plurals); it translates existing surfaces and adds no UI area, and localized
layout review remains separate from full adoption acceptance.

Fifth-session completion (2026-12-11): the remaining cohort — #189/#196 HTTP
server + writes, #191/#194 logging injection, #213 log dialog, #193/#195 Jasm
view/assembly, #198 string encryption, #203 LAN transfer, #204 S3/R2, #208 archive
creation, #211 native RE/CFG, #216 EPUB reader, #217 PDF settings, #218 batch
rename, #219 zh-rCN translations — merged after repair on a combined candidate
verified with 244 JVM tests and 66/66 eligible API 31 device tests (API23-only
EPUB method SDK-excluded). Their screens/controls now sit in Waves C/E/F below;
theme/accessibility/restoration adoption gates for those surfaces remain open and
are not established by the merge checks. Two production fixes there directly
serve this plan: the log-injection and hardening dialogs now bound their scroll
body (24dp background insets, 48dp minimum viewport, 55% cap) in short/large-font
windows, and the hardening dialog title now receives `AppFont.applyTo` explicitly.
New PRs after #219 enter this intake when implemented (same-change rule in
`agent.md`); #220 (standalone `.arsc` write-back) merged after repair in the same
session — its write-back was made same-file-safe and atomic (shared
`ArscWriteBack`, SAF via `SafFs.writeBack`, privileged fallback, finish only on
success) with JVM regression tests and on-device staged-copy + in-place
scenarios verified; it edits existing Wave E editor surfaces and adds no new
screen, and full editor theme/restoration acceptance remains open.

#192 is merged after preserving this plan's authority and same-change feature
intake in the roadmap. Its remote long-form plan additions must be reconciled into
this compact inventory when syncing main; preserve the history archive and this
checkout's latest StorageManager checkpoint. Code adoption gates above remain open.

### PR review intake — 2026-12-12

Cohort #221–#239 reviewed 2026-12-12: 15 merged after repair, 4 held
(#222, #224, #236, #238). Findings, merge order and unblock conditions are in
[PR_REVIEW_2026-12-12.md](PR_REVIEW_2026-12-12.md). Merged surfaces enter the
waves below with adoption gates open; held PRs' UI enters when they land.
Follow-up session (same day): held #222/#224/#236 merged after repair, new
#240/#241 merged, and #238 merged after the maintainer render-semantics
decision plus repairs, verified on the emulator against real
Root/Shizuku/Dhizuku services. Evidence is in
[PR_REVIEW_2026-12-12_FOLLOWUP.md](PR_REVIEW_2026-12-12_FOLLOWUP.md).

| Wave | Incoming scope (landed features; adoption pending) | Adoption / restoration gate |
| --- | --- | --- |
| B | #238 privilege-channel cards and Root settings page rewrite (Root/Dhizuku/Shizuku switches, status lines, grant actions, per-channel sub-toggles) | Probe-state rendering vs stored preference (render must never persist channel-off on transient unavailability; verified against real services), switch TalkBack/labels, large-font card layout, recreation with probe in flight, collapsed-group state restoration |
| C | #221 search-within-results dialog (header button, mode query, snippet subtitles); #226 nine-patch padding fields + dashed content overlay; #229/#230 hardening branch-padding/debug-guard checkboxes; #233 log-level selector; #222 batch search/replace dialog + right-menu items; #224 bulk AXML replace dialog + mode selector/help; #238 batch-extract determinate progress dialog and 2-column menu-customizer grid | #221 refined-state restore across dialog recreation, builder-context/`MpFields`/IME/large-font (raw checkboxes and dropdown today); #226 hardcoded canvas green vs light/black, IME focus traversal in scroll body; #229/#230 bounded-scroll viewport with two added rows at large font (longest labels wrap taller than the viewport in short narrow windows — see review report); #233 platform spinner to `MpFields.exposedSelect`, label association, selection restoration; #222/#224 raw `MaterialAlertDialogBuilder` + programmatic layouts (no scroll body), raw checkboxes/dropdown to `MpFields`, scan/confirm/apply draft and recreation state, large-font/short-window bounds; #238 batch dialog pause/cancel targets and progress announcements, customizer grid tile sizing/RTL and row-vs-grid state restoration |
| E | #228 paged-editor page-bar toggle (hidden by default) + subtitle counter; #234 access-flag editor; #237 annotation editor; #239 archive write-back relay | #228 checked-state/TalkBack announcement, short-page discoverability; #234/#237 dialog scroll bounds at large font, unbounded member-row scaling, annotation `EditText` input type/length; #239 `STATE_MODIFIED` recreation restore and archive prompt/signing path |
| F | #227 comic tune button + fit/spacing options dialog; #232 HTTP choose-folder picker host + Copy/New PIN row; #236 Rive viewer page, list thumbnails and `rive` icon kind (also Waves C/A); Rive native lib converted to download-on-demand 2026-12-12 (viewer consent/progress dialog, thumbnails gated on the installed library and never prompt) | #227 header crowding at narrow widths, slider step announcements; #232 picker theme/host context, `restoreLastPath` precedence over typed root, PIN row targets/RTL and sensitive-clipboard behavior, recreation with picker open; #236 platform spinners to `MpFields.exposedSelect` + label association, fixed bottom controls at large font/short windows, TalkBack play/pause announcements, thumbnail scroll jank/backpressure and theme-change mid-render, `rive` kind in all 33 chooser/pack slots and locale coverage for `shortcut_icon_rive` |

No new screen: #223 (resolver), #225 (archive search perf), #231/#235 (widened
method-editor text form), #240 (release build pipeline; no UI), #241
(elevated-backend routing predicate; no UI). #222/#224 (Wave C), #236
(Waves F/C/A) and #238 (Waves B/C: channel cards, Root page, menu-customizer
grid, batch-extract dialog) entered this intake after their held repairs
merged; adoption gates above remain open. Nothing from this cohort remains
pending intake.

### PR review intake — #244 (2026-12-12)

#244 (Privacy Sanitizer suite, Android/data perf, error summaries,
archive/recycle/mpio fixes) merged after repair; evidence in
[PR_REVIEW_2026-12-12_PR244.md](PR_REVIEW_2026-12-12_PR244.md). Several of its
commits duplicated #238-era work already on main and were dropped or grafted
onto main's versions (Dhizuku R8/binder commit, Android/data step-up,
batch-extract dialog, menu-customizer grid); the cloud-backup agent/toggle
was dropped per the operator decision scrapping cloud settings backup, so
Wave B gains no new surface. Merging completes none of these migrations.

| Wave | Incoming scope (landed features; adoption pending) | Adoption / restoration gate |
| --- | --- | --- |
| A | #244 `ErrorUtil` plain-language summary above technical details (title/summary + divider, clipboard copy of the full text) | Title/summary wording at large font and narrow widths, technical-details scroll bounds, clipboard truncation marker and failure feedback, dialog recreation, suppressed-cause summaries; `AppLogs` crash-file format shift (one-line offset, standard `Caused by:` chains) |
| C | #244 Privacy Sanitizer audit dialog (new APK-tool surface: scan progress, threat categories, Standard/Aggressive modes, sanitize + optional sign, jump buttons); batch-autosign signing phase on the #238 batch-extract dialog; nested-archive auto-open with parent-subfolder restore on Back; menu-customizer grid `onMove` remove/add shift fix on the #238 grid | Privacy dialog: bounded scroll body at large font/short windows (autosign row currently inside the scroll), 48dp targets (jump buttons fixed in #244 repair), app-font chrome, hardcoded English strings beyond the localized `privacy_*` set (en/zh only), threat-selection and mode drafts across recreation, cancel-during-write/sign honesty; autosign phase: sign-dialog targets, abandoned-auth unsigned note, combined extract+sign report; archive auto-open: nested-container gating (BACKUP/PAYLOAD/single-file compressors excluded), encrypted-nested password prompt, history-sync timing on failed restore loads |

No new screen: #244's RecycleBin self-nesting guard, mpio deep delete,
SizeFilter and batch-rename order fixes change existing surfaces only; its
Dhizuku and step-up commits were exact duplicates of merged main commits.

### PR review intake — #245–#247 (2026-12-12)

#245 (deep-opt validator strictness) and #247 (unit-test CI on PRs) add no
UI. #246 (pre-install security scan) merged after repair: scoring
rebalanced so verified same-signer updates cannot go HIGH on
packer+permissions alone and HIGH requires a signer component, warnings
localized as reason codes rendered via `R.string`/plurals (en/zh), scan
aggregated over all splits, debug-cert/v1-only signals added. Evidence in
[PR_REVIEW_2026-12-12_PR246.md](PR_REVIEW_2026-12-12_PR246.md).

| Wave | Incoming scope (landed features; adoption pending) | Adoption / restoration gate |
| --- | --- | --- |
| C | #246 security-scan card inside the existing InstallInfo sheet (HIGH always when shown, MEDIUM in ALWAYS mode, different-signer line deduped against the warning card) | Card contrast (error token on `MaterialCardView`) in light/dark/black + packs, large-font/short-window scroll bounds of the sheet, TalkBack semantics for reason lines, recreation with dialog open, zh rendering; instrumented matrix in `InstallInfoDialogsInstrumentedTest` (class currently times out in this emulator environment identically on main — see review doc) |

### PR review intake — #250–#257 (2026-12-13)

Reviewed 2026-12-13; evidence in
[PR_REVIEW_2026-12-13_PR250-257.md](PR_REVIEW_2026-12-13_PR250-257.md).
Nothing merged yet. #250 (zh display arrays), #255 (AXML robustness), #256
(word-wrap rendering) and #254 (audio routing; optionally note file-row
icon/type-pack checks for newly routed `.m4b/.mka/.ac3/.eac3/.mp2`) add no
new surface. #252 and #257 conflict on overlay audio in all 4 shared files —
at most one lands. No literal hex colors in this cohort; entries below are
layout/target/font/construction gates.

| Wave | Incoming scope (adoption pending) | Adoption / restoration gate |
| --- | --- | --- |
| C | #251 file menu: dismissable long-press hint row (32dp close target, below 48dp gate), blue-dot `colorPrimary` long-press markers, Tools row, Split/Merge/Symlink relocation into the Tools sheet (sheet ignores `filemenu_order`/`filemenu_hidden`), same-pane 48dp `colorSurfaceContainerHigh` header + 44dp cancel replacing the Snackbar hint | Hint-close and cancel targets, header push-down of `panesRow` in single/dual-pane, zip pane, large font and recreation (mode not preserved), customizer-vs-Tools-sheet order/hidden coherence, zh rendering |
| C | #251 Tools sheet (`FileToolsDialog`): programmatic 48dp rows, section heading, `ScrollView` body, disabled alpha 0.38, activity-context construction instead of `builder.getContext()`, all icons tinted `colorPrimary`; Encrypt/Decrypt dialogs (`BaseDialog` + `MpFields.outlinedText` but no scroll body; indeterminate `ProgressManager`, no cancel) | Builder-context construction, scroll bounds at large font/short windows in the password dialogs, app-font on the summary line, cancel behaviour for long crypt runs |
| C | #252 overlay editor Music mode (4th spinner mode reusing video widgets, audio `FilePickerDialog`, `overlay_audio` pref, en-only strings); #257 overlay audio section in `dialog_overlay_editor.xml` (Choose/Preview/Clear, loop `MaterialSwitch` in raw XML, `colorError` warning, preview label) — pick at most one | Mode-switching under locale fallback, disabled-while-video state (#257), raw-switch vs `MpFields`, generated-smali label localization |
| C/E | #257 `ApkOptimizeDialog` + restructured `dialog_opt.xml`: collapsible deep-option container, new "Remove unused resources" checkbox (20sp siblings vs 16sp safe-mode), nested files-to-delete editor + reset-confirm; nested confirms use raw `MaterialAlertDialogBuilder(context)`, raw `CheckBox`es | `BaseDialog`/`DialogUtil` construction, `MpFields` for checkboxes, nested-dialog scroll bounds and draft preservation, reset-confirm semantics |
| A | #257 `ProgressManager` keep-alive/background-service mode, resume re-show via `BaseActivity.onResume`, cached `DialogViews`, 500 ms indeterminate tick — ~50 call sites at HEAD, incl. compile/decompile dialogs | Acceptance across all progress hosts (compile/decompile/extract/optimize): pause/host-destroy/recreate, back-cancel, background completion feedback |
| F | #251 Quick transfer dialogs: peer-list (52dp rows), stacked PIN/manual host+PIN dialogs (`MpFields` aligned, activity-context construction, all-caps labels baked into en strings), determinate send progress, stale-peer rows | Stacked-dialog bounds/back behaviour, discovery lifecycle, labels localization, recreation |

## 4. Verification per slice

Choose the smallest evidence path that checks the changed behavior and its boundary.
Extend existing behavioral instrumentation where practical; avoid tests that merely
assert implementation strings. Record exact commands, exit status, test counts and
material scope limits in the latest checkpoint below.

```powershell
# Windows PowerShell; Lite is the default verification flavor.
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain

# Select only the affected instrumentation class, using the isolated package.
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=<fully.qualified.TestClass>"

git diff --check
```

`--tests` filters JVM unit tasks only. Before direct adb installation, verify both
APKs use `.editorregression`; never install over the user's production app/data.
The existing `tools/verify-ui-gallery.ps1` can capture runner output, APK hashes and
screenshots; historical §8.2 documents its invocation and direct adb alternatives.
Full-flavor checks belong to full-specific changes or broader milestones.

For appearance claims, inspect light/dark/black plus relevant accent/pack/system
cases. For layout claims, include relevant large fonts, narrow/landscape windows,
IME and focus/target checks. For state-sensitive changes, verify recreation,
selection/drafts and save/discard behavior. Do not claim unexecuted matrix coverage.

## 5. Latest checkpoint

Current slice: FilePropertiesDialog feedback routing (Wave C; Extensions sites migrated). Next candidates: FileSearchController feedback routing.
TextEditor-dialog evidence is preserved in commit `37fc2da2`;
Dex-palette evidence is preserved in commit `4748cd22`;
Token evidence is preserved in commit `369cfd63`;
Scroll evidence is preserved in commit `9d315ded`;
Text/Dex saved-state evidence is preserved in commit `b068b738`;
Translation-picker evidence is preserved in commit `7f703525`;
Remaining-feedback evidence is preserved in commit `5c752814`;
Hex saved-state evidence is preserved in commit `08f7b910`;
Feedback-routing evidence is preserved in commit `dc02a139`;
Batch-failure evidence is preserved in commit `3afe2862`;
Batch-export evidence is preserved in commit `aad08e95`;
Load/compile-error evidence is preserved in commit `c3eed949`;
Syntax-trio evidence is preserved in commit `6c1bbcd6`;
Compilation/exit evidence is preserved in commit `896e2279`;
Reload/close evidence is preserved in commit `43aea228`;
Popup-menu evidence is preserved in commit `a7a00f94`;
Edit/file-menu evidence is preserved in commit `5d537c23`;
Instructions-dialog evidence is preserved in commit `0e271a3e`;
Toolbar-title evidence is preserved in commit `2ee95d15`;
Conversion evidence is preserved in commit `af0799c7`;
Restoration evidence is preserved in commit `d08a8ae0`;
History evidence is preserved in commit `4a73e4f2`;
Consent-dialog evidence is preserved in commit `54ee3dd7`;
Search-history evidence is preserved in commit `7f1f8882`;
Localization evidence is preserved in commit `db06ab59`;
Saved-state evidence is preserved in commit `7bc0e6bf`;
Chrome evidence is preserved in commit `114e625a`;
Row-adapter evidence is preserved in commit `47477204`;
Function/Cfg-dialog evidence is preserved in commit `7910cbec`;
Page-chrome evidence is preserved in commit `c25bbe4c`;
Jump-dialog evidence is preserved in commit `ce0e6fbb`;
Tabs/symbol/footer evidence is preserved in commit `f2a60d5d`;
Editor header/search evidence is preserved in commit `fbb81973`;
Explorer search-chrome evidence is preserved in commit `68d8b806`;
Studio page-chrome evidence is preserved in commit `ae6ff0c9`;
Status-strip dialog evidence is preserved in commit `921a72f4`;
Exit-confirm evidence is preserved in commit `1ed9d75f`;
auto-translate evidence is preserved in commit `24761fac`;
bottom-bar evidence is preserved in commit `26f9f138`;
check-dialog evidence is preserved in commit `fd5ff82a`;
rive-dialog evidence is preserved in commit `6503c20e`;
service-dialog evidence is preserved in commit `1e3ba17c`;
edit-dialog evidence is preserved in commit `9bc5db7b`;
language-dialog evidence is preserved in commit `c1cf33c2`;
replace-dialog evidence is preserved in commit `43229eb7`;
filter-dialog evidence is preserved in commit `a3ebb23b`;
jump-dialog evidence is preserved in commit `35fee796`;
privacy Sanitizer evidence is preserved in commit `2f74062e`;
search-within-results evidence is preserved in commit `60600c96`;
comic tune evidence is preserved in commit `f8904e5a`;
class-editor evidence is preserved in commit `f5a210ee`;
bulk-AXML evidence is preserved in commit `c7e6346f`;
saved-dictionary evidence is preserved in commit `688942d8`;
batch text-replace evidence is preserved in commit `9f25b157`;
smart web-opening evidence is preserved in commit `5f7d5a6a`;
explorer row/badge evidence is preserved in commit `14d44c23`;
JS console details evidence is preserved in commit `72fca714`;
archive-subproject chooser evidence is preserved in commit `28d08c18`;
log-injection level exposed-select evidence is preserved in commit `37a785ca`;
Tools-sheet evidence is preserved in commit `df42fa740`;
quick-transfer evidence is preserved in commit `3a4023c6`.
Studio import-dialog evidence is preserved in commit `e27b7177f`; WebPreviewUiHelper
and ProjectFileExplorer dialog evidence is preserved in commit `fc50415b`.
Earlier ErrorUtil, SignatureInfo, AppDetails,
InstallInfo, Frida gadget/module, FlutterTools, BootInspect/Payload, DexTools,
Jiagu, PartitionDumper flash-picker, SQLite/Realm/H2/KV viewer, SetEdit/Logcat
page and StorageManager checkpoints are preserved in Git history, as is the
SetEdit/Logcat-dialog checkpoint in commit `540ec5a4`.

- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) FileProperties-feedback evidence: `FilePropertiesFeedbackInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 32s** (new class in this commit: reflective shared `feedback()` helper shows its marker Snackbar anchored at the bottom bar; public `showCreateSymlinkDialog` over a SAF target with no resolvable destination shows the localized symlink-create-failed Snackbar through the `@StringRes` helper overload; first run green after a test-side poll-lambda typo was corrected). Regression guard `FileOpenerFeedbackInstrumentedTest` BUILD SUCCESSFUL in 22s. No `Extensions` usage remains in `FilePropertiesDialog`. Prior HexEditor-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) HexEditor-feedback evidence: `HexEditorFeedbackInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 25s** (new class in this commit: missing-file launch finishes through the migrated guard; reflective `enableEditing` with `writable=false` returns through the read-only feedback path with the activity alive; reflective shared `feedback()` helper completes — first runs failed only a no-dialog assert because a pre-existing editor dialog window is present from load, fixed test-side by dropping that assert). Regression guard `HexEditorDialogsInstrumentedTest` BUILD SUCCESSFUL in 1m 14s. No `Extensions` usage remains in `HexEditorActivity`. Prior Arm64-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Arm64-feedback evidence: `Arm64DisassemblerFeedbackInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 24s** (new class in this commit: real bundled `.so` extracted from the test APK (primary ABI preferred) launches the disassembler — patch-mode toggle flips `isPatchMode` through the migrated feedback path, reflective shared `feedback()` helper completes with the activity alive, and a missing-ELF launch finishes the activity through the migrated guard; first runs failed only a no-dialog assert because a load-error dialog from the wrong-ABI fixture pre-existed both legs, fixed test-side by preferring the primary-ABI library and dropping that assert). Regression guard `NativeReChromeInstrumentedTest` BUILD SUCCESSFUL in 34s. No `Extensions` usage or raw `Toast` remains in `Arm64DisassemblerActivity`. Prior SqliteViewer-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) SqliteViewer-feedback evidence: `SqliteViewerFeedbackInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 23s** (new class in this commit: reflective shared `feedback()` helper completes with no dialog; reflective `copyToClipboard` lands its text on the clipboard after awaiting window focus — first runs read a null clip because the host window never had focus (Android drops unfocused clipboard writes), fixed test-side by polling `hasWindowFocus` in setUp). Regression guard `SqlitePageInstrumentedTest` BUILD SUCCESSFUL in 39s. No `Extensions` usage remains in `SqliteViewerActivity`. Prior ArscEditorPlus-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ArscEditorPlus-feedback evidence: `ArscEditorPlusFeedbackInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 23s** (new class in this commit: reflective shared `feedback()` helper completes with no dialog; reflective `promptDoublePressExit` arms on first press and finishes on the second within the window — first runs finished on the first press because the bogus arsc fixture made the activity finish itself on load error, fixed test-side by extracting the real `resources.arsc` from the test APK). Regression guard `CompareAxmlRecreationInstrumentedTest` BUILD SUCCESSFUL in 19s. The three in-dialog bad-regex `Extensions.showMessage(dialog, …)` sites are retained deliberately (dialog stays open on validation failure; activity-window feedback would be hidden behind the modal). Prior FileOpener-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) FileOpener-feedback evidence: `FileOpenerFeedbackInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 47s** (new class in this commit: reflective shared `feedback()` helper shows its marker Snackbar anchored at the bottom bar; public `showOpenWithDialog(null, ...)` guard shows the localized cannot-open Snackbar through the `@StringRes` helper overload; first run green). Regression guard `MainActivityFeedbackInstrumentedTest` BUILD SUCCESSFUL in 19s. No `Extensions` usage remains in `FileOpener`. Prior ApkExtractor-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ApkExtractor-feedback evidence: `APKExtractorFeedbackInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 26s** (new class in this commit: reflective `executeRootAction` under the non-root working mode returns without running its action and shows no dialog; reflective shared `feedback()` helper completes with no dialog and the activity alive — presentation is an unanchored Toast because this layout has no bottom bar, asserted only via its contracts). Regression guard `ApkResultHandlerFeedbackInstrumentedTest` BUILD SUCCESSFUL in 24s. No live `Extensions` usage remains in `APKExtractorActivity` (two commented-out call sites were rewired alongside). Prior ApkResultHandler-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ApkResultHandler-feedback evidence: `ApkResultHandlerFeedbackInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 31s** (new class in this commit: reflective shared `feedback()` helper shows its marker Snackbar anchored at the bottom bar; public `handleModifiedFileResult` with a cache-dir modified file and a missing archive shows the localized archive-no-longer-open Snackbar; with an existing non-zip archive it shows archive-not-editable; first run green). Regression guard `ApkInfoFeedbackInstrumentedTest` BUILD SUCCESSFUL in 21s. No `Extensions` usage remains in `ApkResultHandler`. Prior ApkEditorSwitcher-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ApkEditorSwitcher-feedback evidence: `ApkEditorSwitcherFeedbackInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 29s** (new class in this commit: reflective shared `feedback()` helper shows its marker Snackbar anchored at the bottom bar; real companion launch to a bogus component rolls back and shows the failure text naming the missing class with the host still alive; first run green). Regression guard `MainActivityFeedbackInstrumentedTest` BUILD SUCCESSFUL in 18s. No `Extensions` usage remains in `ApkEditorSwitcher`. Prior ApkOverlay-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ApkOverlay-feedback evidence: `ApkOverlayFeedbackInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 33s** (new class in this commit: reflective shared `feedback()` helper shows its marker Snackbar anchored at the bottom bar; real `showAddToastDialog` over a plain-text file shows the localized no-activities Snackbar with no dialog; first run green). Regression guard `ApkInfoFeedbackInstrumentedTest` BUILD SUCCESSFUL in 21s. No `Extensions.showMessage` remains in `ApkOverlayTools`. Prior ApkInfo-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ApkInfo-feedback evidence: `ApkInfoFeedbackInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 34s** (new class in this commit: reflective `onRefactorOk` — restore mode with an empty mapping path returns false and shows the localized missing-mapping Snackbar at the bottom bar; obfuscate mode with an invalid `bad//prefix` returns false and shows the validator message; first run green). Regression guard `SignatureInfoDialogsInstrumentedTest` BUILD SUCCESSFUL in 34s. No `Extensions.showMessage` remains in `ApkInfoDialogs` (its `dp2px` utility use is unchanged). Prior Aapt2 evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Aapt2 evidence: `Aapt2OptimizeDialogsInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 36s** (new class in this commit: reflective `showDialog` with fabricated specs — main dialog title/opt/cancel app fonts at 48dp, densities chooser opens from the field with options rendered and OK/cancel chrome; profile manager → add/edit dialog with builder-context name field (context != host) saving `ProbeProfile` (deleted by id in teardown) with saved-feedback Snackbar observed; binary-install confirmation chrome at 48dp with cancel dismissing, gated on the binary not being downloaded; first run failed main-button 48dp and name-field font asserts, both fixed production-side with `keepButtonsHorizontal` on the create()+show() dialogs and an explicit name-field font apply). Regression guard `ApkOptimizeDialogInstrumentedTest` BUILD SUCCESSFUL in 37s. No raw `MaterialAlertDialogBuilder`, `Extensions` feedback, or `Toast` remains in `Aapt2OptimizeDialog`. Prior StorageManager-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) StorageManager-feedback evidence: `StorageManagerFeedbackInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 27s** (new class in this commit: nothing-selected guards in `autoClearCaches`/`clearCaches` show no dialog and keep the activity alive; root round-trip probe completes on the unrooted emulator with its report appended to the status body on the same handler post as the migrated feedback). Regression guard `StorageManagerDeleteDialogsInstrumentedTest` BUILD SUCCESSFUL in 36s. No `Extensions` usage remains in `StorageManagerActivity`. Prior ToolShortcuts evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ToolShortcuts evidence: `ToolShortcutsFeedbackInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 25s** (new class in this commit: real `pin()` with a fabricated `ToolItem` on a MainActivity host shows the done-or-unsupported outcome Snackbar anchored at the bottom bar; any launcher pin dialog is backed out in teardown). Regression guard `ToolsHubDialogInstrumentedTest` BUILD SUCCESSFUL in 18s. No `Extensions` usage remains in `ToolShortcuts`. Prior SystemImageMount evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) SystemImageMount evidence: `SystemImageMountDialogsInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 24s** (new class in this commit: image-options dialog title/message/browse/open-with/cancel app fonts at 48dp with cancel dismissing over a probe file; plain-text file through `openFilesystemImage` shows the localized invalid-filesystem Snackbar anchored at the bottom bar with no dialog; first run failed only a filename-contains assert on the identified display name, fixed test-side). Regression guard `PartitionSafetyGuardInstrumentedTest` BUILD SUCCESSFUL in 29s. No raw `MaterialAlertDialogBuilder` or `Extensions` feedback remains in `SystemImageMountManager`. Prior ProcessMonitor evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ProcessMonitor evidence: `ProcessMonitorDialogsInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 33s** (new class in this commit: reflective `confirmForceStop` with fabricated entries — self-package guard shows no dialog; unprivileged dialog title/message/buttons app fonts at 48dp with cancel dismissing; privileged confirmation (backend seeded ROOT reflectively, restored after) with exact formatted message and chrome at 48dp, cancel dismissing; destructive positives never confirmed; first run green). Regression guard `WifiManagerDialogsInstrumentedTest` BUILD SUCCESSFUL in 26s. No raw `MaterialAlertDialogBuilder` or `Toast` remains in `ProcessMonitorActivity`. Prior WifiPopup evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) WifiPopup evidence: `WifiManagerDialogsInstrumentedTest` exit 0, **4/4 on each device, BUILD SUCCESSFUL in 28s** (new copy/share menu leg in this commit: reflective seeded entry after the unrooted load settles — copy menu via `PopupMenus` password-only item lands `secret123` on the clipboard; share menu QR item opens the migrated QR dialog through the real popup). Regression guard `DocumentsBrowserDialogsInstrumentedTest` BUILD SUCCESSFUL (1/1 on each device). No raw `PopupMenu` construction remains in `WifiManagerActivity`. Prior AppOpsDetail evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) AppOpsDetail evidence: `AppOpsDetailDialogsInstrumentedTest` exit 0, **4/4 on each device, BUILD SUCCESSFUL in 35s** (new class in this commit: standby-bucket picker chrome/options at 48dp with cancel; op-mode and kernel-op single-choice pickers driven reflectively with fabricated entries (chrome/options/cancel); disable and clear-data confirmations via the real action buttons (message names the package, chrome at 48dp, cancel dismisses — destructive positives never confirmed); refresh reload completes with the activity alive; first run green). Regression guard `AppOpsLayoutF6InstrumentedTest` BUILD SUCCESSFUL in 16s. No raw `MaterialAlertDialogBuilder`, `Extensions` feedback, or raw `Toast` remains in `AppOpsDetailActivity`. Prior FridaConsole evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) FridaConsole evidence: `FridaConsoleDialogsInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 2m 50s** (new class in this commit: `RootManager` cache seeded TRUE reflectively and restored — app-picker dialog builder-context search/rows with app fonts at 48dp, row click fills the package field; sort single-choice persists `frida_console_app_sort` and leaves the picker up; invalid package text starts no injection (buttons/process unchanged); first run failed the picker-cancel 48dp poll on the create()+show() path, fixed production-side with `keepButtonsHorizontal` on show). Regression guard `FridaModuleDialogsInstrumentedTest` BUILD SUCCESSFUL in 31s. Root-required feedback legs share the migrated helper but need an unrooted cache state to drive. Prior WifiManager-tail evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) WifiManager-tail evidence: `WifiManagerDialogsInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 40s** (new class in this commit: reflective add-profile — builder-context fields (context != host) with app fonts, bounded body within the 55% cap, 48dp buttons, empty-save adds nothing and a filled save persists via `DnsManager` (cleaned up by id); tile-help fallback dialog chrome/message on API 31; QR dialog chrome/SSID font/48dp buttons/bounded body; plain-copy clipboard contract; first run green). Regression guard `DocumentsBrowserDialogsInstrumentedTest` BUILD SUCCESSFUL in 18s. The root-grant dialog shares the verified construction but needs a rooted device and was not driven; the two raw `PopupMenu`s remain for a later slice. No `Extensions` feedback or raw `MaterialAlertDialogBuilder` remains in `WifiManagerActivity`. Prior DocumentsBrowser evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) DocumentsBrowser evidence: `DocumentsBrowserDialogsInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 19s** (new class in this commit: fake granted tree seeded in `documents_browser` prefs — row renders via authority fallback, long-press actions dialog chrome/items at 48dp, edit-label dialog builder-context input (context != host) seeded with the row title and persisted through `SidebarPins` with the row reloading under the custom label, Forget removes the granted tree and empties the list; first run failed only the final text-absence poll on recycled row views, fixed test-side by asserting the empty view). Regression guard `SidebarControllerDialogInstrumentedTest` BUILD SUCCESSFUL in 19s. The no-picker feedback path needs a DocumentsUI-less device and was not driven. Prior InstallComplete evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) InstallComplete evidence: `ApkInstallCompleteDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 29s** (new class in this commit: reflective `showInstallCompleteDialog` over the app's own APK — title/message/Launch/OK app fonts at 48dp, OK dismisses; warning leg seeds `PrivilegedInstaller.lastWarning` reflectively and verifies link-movement wiring, long-press copy to the clipboard and copied feedback). Regression guard `SignatureInfoDialogsInstrumentedTest` BUILD SUCCESSFUL in 29s. No raw `MaterialAlertDialogBuilder` or `Extensions` feedback remains in `ApkInstallDialogHelper`. Prior SplitDialog-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) SplitDialog-feedback evidence: `SplitFeedbackInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 30s** (new class in this commit: too-small guard shows the localized `split_too_small` Snackbar with no dialog; merge with both parts unchecked shows `split_no_parts_selected` and never confirms; real 11MiB split through the public entry writes both parts and shows `split_success` with count 2 — first runs timed out on a 3KB fixture because `SplitArchiveUtil` rejects single-part splits by contract, fixed test-side with the larger fixture). Regression guard `SplitDialogThemeInstrumentedTest` BUILD SUCCESSFUL in 2m 16s. No `Extensions.showMessage` remains in `SplitDialog` (its `dp2px` utility use is unchanged). Prior ProgressManager evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ProgressManager evidence: `ProgressManagerDialogInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 34s** (new class in this commit: controllable operation — body built under the dialog builder context (context != host) with app fonts on title/operation/file/buttons and 48dp hide/pause/cancel; cancel confirmation chrome with keep-waiting leaving the operation running and confirm cancelling it (reflective `TransferControl` state); double-back via dialog key dispatch arms then cancels within the 2s window; first run green). Regression guards `OperationTasksDialogInstrumentedTest` BUILD SUCCESSFUL in 21s and `NotifyProgressDialogInstrumentedTest` BUILD SUCCESSFUL in 23s. No raw `MaterialAlertDialogBuilder` or `Extensions` feedback remains in `ProgressManager`; its feedback is deliberately unanchored (shared infra serves many hosts, no page bottom bar exists to anchor to). Prior Logcat-tail evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Logcat-tail evidence: `LogcatDialogsInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 58s** (new crash-tail leg in this commit: seeded `AppCrash` via `onCrash` — detail dialog builder-context chrome with app fonts, bounded body within the 55% cap, Copy lands the dump on the clipboard; clear-crashes confirm cancel-keeps/OK-clears over the visible list; crash-menu delete confirm cancel-keeps/OK-removes, driven through the real popup). Regression guards: the same class's themed settings matrix stays green inside the 3/3; `LogcatPageInstrumentedTest` BUILD SUCCESSFUL in 1m 23s after a one-line test repair (its reflective `ParkedLogcatState` constructor lookup predated the production tab parameter — identical `NoSuchMethodException` stash-bisected on pristine HEAD `2de0be01f`, pre-existing). No `Extensions` feedback, raw `AlertDialog.Builder`, or raw `MaterialAlertDialogBuilder` remains in `LogcatActivity`. Prior ThemeEditor-subdialog evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ThemeEditor-subdialog evidence: `ThemeEditorBodyInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 43s** (new subdialog leg in this commit: file-type icons dialog title/Done/variant-toggle/hint/row-label app fonts, 48dp Done/toggle/rows, list height within the 55% cap via its own measure bound — first run bound only the header when the list was wrapped in a scroll container, fixed production-side by capping the `ListView` measure instead; wallpaper-scope single-choice writes `WALLPAPER_SCOPE_ALL` to the draft and dismisses; launcher chooser None+OK clears a seeded `launcherId`). Regression guards: `ThemeEditorDialogInstrumentedTest` exit 0, **4/4 on each device** (rerun BUILD SUCCESSFUL in 46s; earlier runs flaked at editor-open a11y lookup on `MPManager_UI_API31` — identical failure stash-bisected on pristine HEAD `cc37c4a15`, pre-existing environmental) and `ThemeEditorManagerInstrumentedTest` BUILD SUCCESSFUL in 22s. No raw `MaterialAlertDialogBuilder` construction remains in `ThemeEditorDialog`. Prior ThemeEditor-body evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ThemeEditor-body evidence: `ThemeEditorBodyInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 25s** (new class in this commit: reflective showEditor — title/save/cancel/apply app fonts at 48dp, `MpFields` name field seeded from the draft with watcher round-trip into `draft.name`, section-header app font (bold preserved), bounded body within the 55% cap climbed from the header, color-chip caption app font at 48dp, light/dark toggle flips `draft.dark`, blank-name Save keeps the editor open with buttons enabled, valid Save persists under the edited name and reopens on the saved draft, Cancel discards; first run failed the toggle leg on a test-side `performClick()` false return in the toggle group, fixed test-side via group `check()`). Regression guards: `ThemeEditorDialogInstrumentedTest` BUILD SUCCESSFUL in 33s; `ThemeEditorPersistenceInstrumentedTest` 2/2 on `medium_phone_2` and 1/2 on `MPManager_UI_API31` (`Install samples/theme-sample` precondition) — identical result stash-bisected on pristine HEAD `736cfc094`, pre-existing environmental. Prior FilePicker evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) FilePicker evidence: `FilePickerDialogInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 27s** (new class in this commit: seeded fixture dir — title/path/search/cancel app fonts, 48dp header buttons/rows/cancel, file-row click delivers the picked path; sort subdialog options at 48dp with app fonts + bounded 55% body, Size choice persists `custom_picker_sort` and reorders smaller-first; typed-path subdialog navigates to a typed subdir and an invalid path keeps it open; first run failed the sort leg on a test-side `performClick()` false return on the already-grouped radio, fixed test-side with `setChecked`). Regression guard `DexJumpDialogInstrumentedTest` (incl. the batch-export picker handoff) exit 0, **11/11 on each device, BUILD SUCCESSFUL in 1m 29s**. Prior ThemeEditor-manager evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ThemeEditor-manager evidence: `ThemeEditorManagerInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 25s** (new class in this commit: import-seeded theme — manager title/row/buttons app fonts, 48dp rows/buttons, bounded body within the 55% cap, new-theme menu cancel leaving the manager up, actions dialog, delete-confirm cancel keeping the theme, delete-confirm reopening the empty manager; first run 1/2 on `medium_phone_2` only — the reopen poll captured the outgoing manager before `dismissPreviousManager` replaced it, fixed test-side by rescanning for a window actually showing the empty state). Regression guard `ThemeEditorDialogInstrumentedTest` BUILD SUCCESSFUL in 32s (4/4). Prior DrawablePreview evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) DrawablePreview evidence: `DrawablePreviewDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 26s** (new class in this commit: loose `<shape>` fixture — title/info/error/action-button app fonts, 48dp action buttons, bounded body within the 55% cap, default→pressed chip selection at 48dp with app font, background cycle to white, XML-source dialog chrome with copy-to-clipboard verified; viewSource short-circuit leg runs the callback with no XML dialog stacked; first device run green after a test-side assert-arg-order fix). Regression guard `ImageViewerDialogsInstrumentedTest` BUILD SUCCESSFUL in 19s (ZoomableImageView pager host). Pinch/pan gesture legs and the share-chooser leg were not device-driven. Prior OperationTasks evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) OperationTasks evidence: `OperationTasksDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 26s** (new class in this commit: empty-state chrome with app fonts and a 48dp OK; live-row leg seeds a `ProgressManager` — operation/title/file/status rendered with app fonts, row at 48dp, climbed scroll within the 55% cap, row click dismisses Tasks and the operation progress dialog is visible again after the 180ms restore delay, seeded operation dismissed in teardown; first run green). Regression guard `PartitionSafetyGuardInstrumentedTest` BUILD SUCCESSFUL in 28s. The seeded `ProgressManager`'s own progress dialog remains unmigrated (shared-infra tail, out of scope here). Prior PartitionGate evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) PartitionGate evidence: `PartitionSafetyGuardInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 2m 7s** (new class in this commit: `/dev/block/boot` flash assessment drives the gate — critical banner/summary chrome, monospace targets, bounded body, positive disabled through the 5s countdown then enabled with the flash-proceed label and proceeding; cancel never proceeds; disabled guard proceeds with no dialog). Regression guard `ShellSafetyGateDialogInstrumentedTest` BUILD SUCCESSFUL in 1m 25s. The countdown trio (DeadManWarning/ShellSafetyGate/PartitionSafetyGuard) is now fully on shared construction. Prior ShellGate evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ShellGate evidence: `ShellSafetyGateDialogInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 1m 28s** (new class in this commit: `reboot` high-risk audit drives the gate — details/hint chrome, bounded body, positive disabled through the 5s countdown then enabled with the run-anyway label and proceeding; cancel routing; inactive guard (both prefs off) proceeding with no dialog). Regression guard `DeadManWarningDialogInstrumentedTest` BUILD SUCCESSFUL in 1m 1s. Prior DeadManWarning evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) DeadManWarning evidence: `DeadManWarningDialogInstrumentedTest` exit 0, **4/4 on each device, BUILD SUCCESSFUL in 1m 24s** (new class in this commit: 2s-countdown gate body chrome/monospaced targets/bounded scroll, positive disabled then enabled with the proceed label and proceeding; 30s gate cancel routing with positive disabled throughout; staging-confirm OK proceeding with protection seeded off; neutral button stacking the protected-rules dialog over the gate — first run caught the staging dialog's <48dp OK under plain `show()`, fixed production-side with `keepButtonsHorizontal`). Regression guard `DeadManProtectedRulesDialogInstrumentedTest` BUILD SUCCESSFUL in 32s. Prior DeadManRules evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) DeadManRules evidence: `DeadManProtectedRulesDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 1m 5s** (new class in this commit: live status summary + heading + first rule rendered with app fonts (bold preserved on card/heading), title/Close chrome at 48dp, body scroll within the 55% cap located by climbing from the rule row). Regression guard `HardeningDialogInstrumentedTest`: 3/3 on `medium_phone_2`, 2/3 on `MPManager_UI_API31` with the known `INJECT_EVENTS` injection SecurityException on that AVD (stash-bisected pre-existing earlier this session; untouched by this change). Prior EditorLongPressHints evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) EditorLongPressHints evidence: `EditorLongPressHintsInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 48s** (new class in this commit: hint dialog chrome with bold preserved under the app font on target rows; unchecked OK writes no dismissal pref; checked OK persists; checked + host destroy persists through the lifecycle dismiss — first runs hit nested `runOnMainSync` from the main thread, fixed test-side). Regression guard `TranslationCheckDialogInstrumentedTest` BUILD SUCCESSFUL in 55s. The hint body keeps its plain `ScrollView` (small fixed item lists; no bounded-height change in this slice). Prior HtmlViewer evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) HtmlViewer evidence: `HtmlViewerDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 40s** (new class in this commit: non-cancelable warning chrome with cancel finishing the viewer; Proceed sets `warningAccepted` and loads the page; view-source dialog on builder-context views with intentional monospace body and a 55%-capped scroll over a 3000-line fixture — first runs located AppCompat's internal title-panel `NestedScrollView` instead of the body scroll, fixed test-side by climbing from the body). Regression guard `ImageViewerDialogsInstrumentedTest` BUILD SUCCESSFUL in 37s. Prior ViewerFeedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ViewerFeedback evidence: `ViewerFeedbackInstrumentedTest` exit 0, **4/4 on each device, BUILD SUCCESSFUL in 38s** (new class in this commit: PDF missing-file and bad-header legs finish with `cannot_open_item` feedback; EPUB missing-file finishes with feedback; corrupt-EPUB open-failure shows `epub_open_failed` and keeps the reader alive — first run 3/4 on `medium_phone_2` only (EPUB launch idle timeout under parallel-emulator load; identical code green on the other device, rerun clean on both). The EPUB chapter-load failure site shares the migrated call shape but was not driven (needs a valid book with a failing chapter). Guard `PdfReaderSettingsInstrumentedTest`: 5/5 on `medium_phone_2`, 4/5 on `MPManager_UI_API31` (`INJECT_EVENTS` SecurityException on `sendKeyDownUpSync` in a valid-PDF settings leg) — identical failure stash-bisected on pristine HEAD `143ae9450`, pre-existing environmental. Prior MainActivityPopup evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) MainActivityPopup evidence: `MainActivityPopupMenuInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 45s** (new class in this commit: hidden-files popup rows with system/manual pref flips through the preserved manual checked handling; fabricated toolbar-actions entries dedup 3→2 rows, row click dismisses with consent cleanup — dispatch to an installed plugin package remains out of scope). Regression guard `ToolsHubDialogInstrumentedTest` BUILD SUCCESSFUL in 31s. No raw `PopupMenu` remains in `MainActivity`. Prior SharedRoot evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) SharedRoot evidence: `SharedRootDialogInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 2m 10s** (new class in this commit: multi-select help dialog chrome; FTP-hosted and SFTP-page shared-root confirmations — Cancel keeps the root unconfirmed and starts no service, Continue marks it confirmed, flips the FTP toggle / clears the held password and starts the service; first run 0/3 on dialog app-font chrome, fixed production-side with per-file `applyChrome`). Regression guard `SidebarControllerDialogInstrumentedTest` BUILD SUCCESSFUL in 42s. The HEAD compile break in `SettingsController` (cloud-backup-now `Extensions` feedback sites from #261 with no import, verified present at `7438c401d`) is fixed in the preceding commit by routing those sites through `MpFeedback` per the file precedent. Prior ToolsHub evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ToolsHub evidence: `ToolsHubDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 29s** (new class in this commit: plugin-info dialog via toolbar action, tool-menu popup via PopupMenus with sidebar toggle feedback; first run caught the present-by-default sidebar label, fixed test-side). Regression guard `StorageUtilPopupInstrumentedTest` BUILD SUCCESSFUL in 26s. External-plugin/event/remove-pack dialogs share the verified construction but need installed plugin/pack state. Prior StorageUtil evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) StorageUtil evidence: `StorageUtilPopupInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 38s** (new class in this commit: storage-row long-press popup rows, Open location navigates the pane to the storage path, row name app font — first run exposed the marquee row text missing the app font, fixed production-side with explicit applies). Regression guard `BookmarksControllerDialogInstrumentedTest` BUILD SUCCESSFUL in 33s. Prior BookmarksController evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) BookmarksController evidence: `BookmarksControllerDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 36s** (new class in this commit: bar-menu popup -> add-group dialog with empty-name MpFeedback, bookmark item popup head row; first runs caught the missing chrome on the previously migrated add-group/adjust-height dialogs, fixed production-side). Regression guard `SidebarControllerDialogInstrumentedTest` BUILD SUCCESSFUL in 27s. Prior TalkBack/RTL evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) TalkBack/RTL evidence (test-only slice, no production change): new `TalkBackRtlGateInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 32s** (MCP auth-switch checkable node state + pref/token follow-through, port hint and toggle label nodes; forced-RTL decor with START sidebar drawer laid out at the right edge). Regression guard `McpServerDialogInstrumentedTest` BUILD SUCCESSFUL in 35s. Real TalkBack speech/gesture and production RTL locale review remain open (above). Prior Drawer-gesture evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Drawer-gesture evidence (test-only slice, no production change): new `OpenWithDrawerGestureInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 33s** (injected edge swipe blocked by the modal Open With dialog, real injection; post-dismiss open via decor-level dispatch because injected drags do not engage ViewDragHelper in this harness — documented in the test). Regression attempt `OpenWithDialogInstrumentedTest#gridDefaultsCustomizerAndMimeToggle` still fails at first-tile layout, the stash-bisected pre-existing environmental failure from the last slice. Prior Jiagu-unpack evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Jiagu-unpack evidence (test-only slice, no production change): new `JiaguUnpackDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 1m 4s** (crafted zip APK with `assets/libjiagu_x64.so` entry over the app's own APK: not-protected message on the plain APK, no-dump message with package name on the crafted APK, seeded-dump confirm carrying count/path with cancel leaving the APK byte-identical; first run green). Regression guard `ApkCloneDialogInstrumentedTest` BUILD SUCCESSFUL in 28s. Prior Clone-dialog evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Clone-dialog evidence: `ApkCloneDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 34s** (new class in this commit: real APK-more-menu path with adapter-position row click, clone dialog preset/app-font/48dp sign controls, invalid-package keep-open MpFeedback; first runs caught hidden-row state and stale-holder dispatch, fixed test-side). Regression guard `SignatureInfoDialogsInstrumentedTest` BUILD SUCCESSFUL in 51s. Clone execution/signing auth itself is out of scope. Prior OpenWith-small-width evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) OpenWith-small-width evidence (test-only slice, no production change): new `OpenWithSmallWidthInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 35s** (wm override to 240dp before the single launch, display restored in teardown verified; grid tiles/edit/hide controls stay inside their dialog decors and the customizer round-trip works at small width — dialog windows size against maximum/physical metrics under the override, so bounds are asserted against the dialog decor, not the overridden screen). Regression attempt `OpenWithDialogInstrumentedTest#gridDefaultsCustomizerAndMimeToggle` fails at first-tile layout in this emulator state identically on the pristine file (stash-bisected) — pre-existing environmental, not caused by this slice. Prior Natural-sort evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Natural-sort evidence (test-only slice, no production change): new `naturalSortTogglePreviewAndExecution` leg in `MultiRenameDialogThemeInstrumentedTest` exit 0 **standalone on each device, BUILD SUCCESSFUL in 29s** (method-scoped run after force-stop: default natural order file1<file2<file10<file20, uncheck restores selection order, re-check re-sorts, preview numbering and confirmed execution follow natural order byte-for-byte). Full-class runs in this emulator state hang on sequential MainActivity launches (first launch per process passes; reproduced identically on the unmodified themedControls test alone, including after force-stop and auto-backup cleanup) — pre-existing environmental, not caused by this leg. Prior XposedPatcher evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) XposedPatcher evidence: `XposedPatcherDialogInstrumentedTest` (full flavor, new `androidTestFull` source set) exit 0, **1/1 on each device, BUILD SUCCESSFUL in 37s** (`connectedFullDebugAndroidTest`; bounded 55% scroll, 48dp rows/buttons, bypass level persists, profile save/load/delete round-trip, anchored saved feedback; first runs caught test-side nested-sync and string-vs-id mistakes). Regression guard `ApkOptimizeDialogInstrumentedTest` (lite) BUILD SUCCESSFUL in 58s. Patch execution itself is out of scope. Prior Plugin-prompts evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Plugin-prompts evidence: `PackPromptsDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 46s** (new class in this commit: fabricated checksum-less pack, prompt-view Download action opens the shared confirmation, Cancel re-enables the action; first run green). Regression guard `MainActivityFeedbackInstrumentedTest` BUILD SUCCESSFUL in 23s. PluginTrust/PluginThemeRequests/HookOrder dialogs share the construction but need installed plugin packages; PackPrompts receiver-side appContext Toasts stay (no Activity). Prior AIOverView evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) AIOverView evidence: `AIOverViewDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 48s** (new class in this commit: non-cancelable disclaimer chrome + BACK survival, press-again Toast via MpFeedback, agree persists and opens the MpFields prompt editor; analysis request itself is network work and only entered). Regression guard `SmaliMethodFieldListDialogInstrumentedTest` BUILD SUCCESSFUL in 37s. Prior Notify_MT/progress evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Notify_MT/progress evidence: `NotifyProgressDialogInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 1m 10s** (new class in this commit: Notify chrome + selectable message, finishing-host BadToken swallow, AlertProgress/AlertCircularProgress body texts; first run caught a test-side off-main construction of the animator-backed indicators). Regression guard `DexJumpDialogInstrumentedTest` BUILD SUCCESSFUL in 2m 36s (exercises Notify_MT.Dlg_Style paths). Prior MainActivity-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) MainActivity-feedback evidence: `MainActivityFeedbackInstrumentedTest` exit 0, **1/1 on each device** in a combined run with `MainActivityDialogTailInstrumentedTest` (tests=3 failures=0 per device XML, BUILD SUCCESSFUL in 41s; press-back-again feedback driven through handleBackToExit with decor-hierarchy Snackbar detection). The create-failure details site keeps the 3-arg Extensions overload (no MpFeedback details variant). Prior MainActivity-tail evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) MainActivity-tail evidence: `MainActivityDialogTailInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 54s** (new class in this commit: Shizuku guide prompt chrome across install/open/grant branches, recycle-bin list -> item dialog cancel, empty-confirm cancel/confirm over a real moveToBin-seeded entry, empty-state dialog; first run green). Regression guard `SidebarControllerDialogInstrumentedTest` BUILD SUCCESSFUL in 25s. Prior SidebarController evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) SidebarController evidence: `SidebarControllerDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 29s** (new class in this commit: recycle-bin item dialog details/chrome with cancel-keeps and delete-removes over fabricated bin entries, driven through the controller entry point; first run caught a reflection param-type mismatch, fixed test-side). Regression guard `FileMenuDialogInstrumentedTest` BUILD SUCCESSFUL in 24s. Sidebar long-press popups share the verified PopupMenus construction. Prior FileMenu evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) FileMenu evidence: `FileMenuDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 43s** (new class in this commit: grid dialog title/hint chrome, 48dp edit+hint-close+grid rows, hint dismissal persists, tap and long-press dispatch; first run green). Regression guard `LauncherIconDialogInstrumentedTest` BUILD SUCCESSFUL in 24s. Prior LauncherIcon evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) LauncherIcon evidence: `LauncherIconDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 40s** (new class in this commit: bounded 55% scroll, app-font note/labels, 48dp rows, pick applies selection + radio moves; first run green). Regression guard `SettingsControllerDialogInstrumentedTest` BUILD SUCCESSFUL in 29s. Prior SettingsController evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) SettingsController evidence: `SettingsControllerDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 33s** (new class in this commit: installed-themes dialog — empty-message and discovered-list variants both handled, discovery is package-based — and clear-cache confirm cancel-keeps/confirm-clears over a seeded cache file, driven through the controller's setup methods; first run 1/2 on the leftover-provider variant, fixed test-side). Regression guard `AboutDialogInstrumentedTest` BUILD SUCCESSFUL in 39s. Reboot/reset dialogs share the verified construction (root-mode gated). Prior NativeToolManager evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) NativeToolManager evidence: `NativeToolManagerDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 44s** (new class in this commit: missing-pack consent chrome across all three actions, cancel reports `op_cancelled`, Set-URL MpFields dialog persists `native_tools_url` and reports `url_saved_reopen`; first run green). Regression guard `AboutDialogInstrumentedTest` BUILD SUCCESSFUL in 36s. The download-progress dialog shares the construction but starts real network work. Prior LiveCodingWorkspace evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) LiveCodingWorkspace evidence: `LiveCodingWorkspaceDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 32s** (new class in this commit: LiveReloadActivity toolbar MENU_HELP drives the workspace help dialog across dark/light with app-font chrome; first run used the studio host whose empty library never builds the workspace toolbar — switched host test-side). Regression guard `WebPreviewDialogsInstrumentedTest` exit 0, **9/9 on each device, BUILD SUCCESSFUL in 5m 7s**. Unsaved/tab-close/guard dialogs share the verified construction but need dirty buffers. Prior GraphFragment-popup evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) GraphFragment-popup evidence: `GraphFragmentPopupInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 1m 11s** (new class in this commit: method popup -> View flowchart tab -> drawer-button long-press copy/Locate popup rows, with long-press-hint dismissal; first runs caught test-side import/lambda issues only). Regression guard `SmaliMethodFieldListDialogInstrumentedTest` BUILD SUCCESSFUL in 36s. Prior DexEditorActivity-popup evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) DexEditorActivity-popup evidence: `DexHistoryHeaderPopupInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 47s** (new class in this commit: open class seeds history, back to explorer, history-tab Recently header menu at 48dp with label, Clear-all popup back-dismiss keeps history and confirm clears it; first run green). Regression guard `TreeAdapterDialogInstrumentedTest` BUILD SUCCESSFUL in 36s. Prior TreeAdapter evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) TreeAdapter evidence: `TreeAdapterDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 39s** (new class in this commit: class-usage snippet popup via real tap/long-press gestures over a Bar-references-Foo fixture, class-tree delete confirmation chrome with cancel keeping the row; first runs exposed the long-press hint interception and zero-hit usage search, both handled test-side). Regression guard `SmaliMethodFieldListDialogInstrumentedTest` BUILD SUCCESSFUL in 33s. Search/modified/history popup variants and the deleted prompt share the verified PopupMenus/dialog construction. Prior SearchFragment-tail evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) SearchFragment-tail evidence: `SearchFragmentDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 47s** (new class in this commit: real explorer search tab — tree-options popup rows, exclude-list MpFields round-trip over search_prefs, unsaved-warning chrome with cancel keeping the search dialog closed; first run 1/2 on the hidden-pager instantiation order, fixed test-side by visiting the tab before opening the class). Regression guard `SmaliMethodFieldListDialogInstrumentedTest` BUILD SUCCESSFUL in 33s. Replace-error/large-search dialogs share the verified construction but need failing-replace/oversized-search triggers. Prior SmaliMethodFieldList evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) SmaliMethodFieldList evidence: `SmaliMethodFieldListDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 39s** (new class in this commit: real DexEditorActivity + showMethodFieldList, method-row long-press popup rows, nav-menu prefs bounded scroll with cancel-keeps/OK-persists over the smali_nav_menu_prefs store; first run green after an import fix). Regression guard `DexJumpDialogInstrumentedTest` BUILD SUCCESSFUL in 2m 40s. The override prompt needs an overriding subclass and was not device-driven. Prior MiniPlayer evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) MiniPlayer evidence: `MiniPlayerDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 27s** (new class in this commit: dark/light chrome, 48dp transport buttons, app-font title/artist/time labels, minimize-dismiss contract; queue-retention not asserted — the fake clip errors and the player clears its item independently). Prior ImageEdit-tail evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ImageEdit-tail evidence: `ImageEditDialogsInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 35s** (new class in this commit: custom-aspect W:H MpFields + resize seeded-ratio sync with focused-field watcher, EXIF editor bounded scroll with artist persisted across reopen, strip confirmation cancel, more-menu popup rows; first runs caught test-side crop-seed/focus/toolbar-lookup issues, production untouched in those fixes). Regression guard `ImageViewerDialogsInstrumentedTest` BUILD SUCCESSFUL in 30s. Prior MediaPlayer-tail evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) MediaPlayer-tail evidence: `MediaPlayerDialogsInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 45s** (new class in this commit: player-settings chrome across themes; settings → skip-duration 10s persist → subtitles → subtitle-settings → delay +100ms chain with reopened settings). Regression guard `MediaPlayerPipInstrumentedTest` BUILD SUCCESSFUL in 36s. Codec offer/license/progress/failure legs share the construction but need a missing-pack/download trigger. Prior About-dialog evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) About-dialog evidence: `AboutDialogInstrumentedTest` exit 0, **1/1 on each device, BUILD SUCCESSFUL in 1m 15s** (new class in this commit: About dialog across dark/light/black with bounded 55% scroll, 48dp buttons/rows and app-font body walk over the programmatic library rows; library license dialog chrome + GitHub/Close actions over the still-open About dialog; first run green). Prior ImageViewer-tail evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) ImageViewer-tail evidence: `ImageViewerDialogsInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 51s** (new class in this commit: properties dialog across light/dark/black with title/message/OK app fonts; delete confirmation cancel-keeps/OK-deletes over a real PNG fixture). Regression guard `ImageViewerComicModeInstrumentedTest` BUILD SUCCESSFUL in 51s over the extracted bounded-scroll helper. The native-report dialog's only trigger is an uncalled private probe, so that leg is construction-only. Prior TranslationMode-tail evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) TranslationMode-tail evidence: `TranslationCheckDialogInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 1m 43s** (new prompt leg: seeded placeholder mismatch, reflective prompt invocation, title/message/OK/Cancel/Never-show chrome at 48dp with app fonts, Never-show persists skip pref, OK hands off to the check dialog; first run green). Regression guard `TranslationServiceDialogInstrumentedTest` BUILD SUCCESSFUL in 1m 14s (its save-feedback leg now routes through `MpFeedback`). The replacement-errors dialog shares the verified construction but its failing-save trigger was not device-driven. Prior MCP-panel evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) MCP-panel evidence: `McpServerDialogInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 46s** (new class in this commit: page chrome across light/dark/black incl. toolbar up description, 48dp toggle/apply/add-rule/auth-switch/url/token targets and explicit app fonts on the text-field inputs the inflater factory does not reach; add-rule dialog with builder-context `MpFields` path field, mode chooser with ordered items and app-font rows, rule persisted (`ro`) and rendered as a 48dp row; delete confirmation cancel-keeps/OK-removes over seeded rules). JVM guard `ArchRulesTest` BUILD SUCCESSFUL in 2m 6s. Prior Optimize-dialog evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Optimize-dialog evidence: `ApkOptimizeDialogInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 1m 22s** (new class in this commit: main dialog across light/dark/black incl. bounded 55% scroll, 48dp/app-font checkboxes and XML buttons, uniform 16sp checkbox labels, per-toggle preference write-backs and the max-passes clamp; files-to-delete editor incl. pinned reset button, explicitly capped internal-scrolling list, MpFields add-entry with duplicate guard, delete/reset-cancel/reset-confirm legs and the Save write-back; deep-warning confirm chrome + cancel with no run started; first runs exposed GONE deep-option height gating and a wrap-content ListView inside a scroll view measuring unbounded — the latter fixed production-side with the command-profile explicit-height precedent). JVM guard `ArchRulesTest` BUILD SUCCESSFUL in 21s. Prior quick-transfer evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Quick-transfer evidence: `QuickTransferDialogInstrumentedTest` exit 0, **3/3 on each device, BUILD SUCCESSFUL in 52s** (new class in this commit: peer-sheet chrome across light/dark/black incl. bounded 55% scroll, count/status app fonts, 48dp manual button and LAN-screen row with content description, cancel dismissal; stacked manual-entry dialog incl. bounded-scroll field ancestry, app-font reapply after input-type changes, keep-open host/PIN validation and a closed-loopback send leg dismissing both dialogs; empty-selection guard shows no sheet; first runs caught a test-side ancestor-instance assert and a number-password variation mask, both fixed test-side). JVM guard `:app:testLiteDebugUnitTest --tests "*LanTransfer*"` BUILD SUCCESSFUL in 20s. Prior Tools-sheet evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12` + `MPManager_UI_API31(AVD) - 12`, both attached) Tools-sheet evidence: `FileToolsDialogInstrumentedTest` exit 0, **2/2 on each device, BUILD SUCCESSFUL in 1m 4s** (new class in this commit: sheet rows/title/buttons across light/dark/black incl. bounded 55% scroll, 48dp rows, disabled alpha/no-dispatch, themed icon tint and dispatch; encrypt/decrypt prompts incl. bounded scroll, app-font reapply after the password input-type change, summary app font, keep-open empty/short/mismatch validation, real encrypt worker round-trip and wrong-password no-output leg; first runs exposed the missing per-file `minimumHeight` helper and the dialog title/button app fonts — both fixed production-side — and a test-side null content-description lookup). JVM guards `FileToolsActionsTest` + `FileEncryptionToolTest` BUILD SUCCESSFUL in 29s. Prior HexEditor evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) HexEditor-dialog evidence: `HexEditorDialogsInstrumentedTest` exit 0, **11/11, BUILD SUCCESSFUL in 1m 14s** (first run 9/11: discard legs' post-finish fixture reads hit staged-cache deletion — fixtures moved to filesDir for exact byte asserts, rerun green). Regression guard `EditorRegressionTest` is red in this emulator at BOTH current HEAD and pre-toolbar commit `af0799c7` (identical 4 `assertSame` minimize/restore failures) — pre-existing/environmental, not caused by recent slices. Prior CompareDex-palette evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) CompareDex-palette evidence: `CompareDexJumpInstrumentedTest` exit 0, **4/4, BUILD SUCCESSFUL in 31s** (status name-color + row-background token asserts; first run green). Prior diff-token evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) diff-token evidence: `CompareAxmlRecreationInstrumentedTest` exit 0, **BUILD SUCCESSFUL in 19s**, and `CompareHexLifecycleInstrumentedTest` exit 0, **3/3, BUILD SUCCESSFUL in 21s** (badge/tint token asserts; first runs green). Prior AXML-scroll evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) TextEditor-dialog evidence: `EditorStatusStripInstrumentedTest` exit 0, **13/13, BUILD SUCCESSFUL in 1m 24s** (new reload/charset/close dialog test; first run 12/13 on its final fixture-bytes assert — activity finish deletes the cache-staged fixture, assert adjusted to unchanged-or-cleaned-up with the capture taken pre-click), and guard `TextEditorEncodingTest` exit 0, **4/4, BUILD SUCCESSFUL in 36s**. Prior AXML-scroll evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) AXML-scroll evidence: `CompareAxmlRecreationInstrumentedTest` exit 0, **1/1, BUILD SUCCESSFUL in 19s** (structure-mode recreate restore; first run green). Prior compare saved-state evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) compare saved-state evidence: `TextComparisonRegressionTest` exit 0, **5/5, BUILD SUCCESSFUL in 29s** (first attempts timed out at launch on the long-line fixture stacked over `prepare()`'s instance; fixed test-side with a short-line 2400-row fixture and finishing the prior instance) and `CompareDexJumpInstrumentedTest` exit 0, **2/2, BUILD SUCCESSFUL in 49s**. Prior hex evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) CompareHex saved-state evidence: `CompareHexLifecycleInstrumentedTest` exit 0, **2/2, BUILD SUCCESSFUL in 18s** (new recreation restore test incl. reflective bundle contract; first run green). Prior MpFeedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) translation-picker evidence: `EditorStatusStripInstrumentedTest` exit 0, **12/12, BUILD SUCCESSFUL in 1m 14s** (new picker test with fake-resolver seam incl. save/empty-selection legs; first run green). Prior remaining-feedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) remaining-feedback evidence: `EditorStatusStripInstrumentedTest` exit 0, **11/11, BUILD SUCCESSFUL in 1m 13s** (new no-match/syntax-set/invalid-line/go-to-dex-only feedback legs; first run green). Prior MpFeedback evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) MpFeedback-routing evidence: `DexJumpDialogInstrumentedTest` exit 0, **11/11, BUILD SUCCESSFUL in 1m 26s** (new feedback test incl. mode-toggle + clean/compress legs via accessibility/Snackbar capture; first run green). Prior batch-failure evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) batch-failure evidence: `DexJumpDialogInstrumentedTest` exit 0, **10/10, BUILD SUCCESSFUL in 1m 14s** (new string-replace + rename failure legs with deterministic broken-smali injection; first run green). Prior batch-export evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) batch-export evidence: `DexJumpDialogInstrumentedTest` exit 0, **8/8, BUILD SUCCESSFUL in 1m 2s** (new batch-export test incl. empty-selection guard, seeded selection, format items and folder-picker handoff; first run green). Prior load/compile-error evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) load/compile-error evidence: `DexJumpDialogInstrumentedTest` exit 0, **7/7, BUILD SUCCESSFUL in 1m 1s** (corrupt-dex load-error + broken-smali compile-error legs). First attempt 6/7: the compile leg's menu lookup failed because `action_compile` lives in the menu inflated while the editor pager is hidden — fixed test-side via the production hide path. Prior syntax-trio evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) syntax-trio evidence: `EditorStatusStripInstrumentedTest` exit 0, **10/10, BUILD SUCCESSFUL in 54s** (new syntax dialog test incl. stacked export/delete dialogs; first run green). Prior compilation/exit evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) compilation/exit evidence: `DexJumpDialogInstrumentedTest` exit 0, **5/5, BUILD SUCCESSFUL in 51s** (compilation persist/cancel + split minimize/exit legs; first combined run 4/5 on the minimize-park relaunch path, fixed test-side by splitting legs — production untouched). Prior reload/close evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) reload/close/read-only evidence: `DexJumpDialogInstrumentedTest` exit 0, **BUILD SUCCESSFUL in 27s**, and `EditorStatusStripInstrumentedTest` exit 0, **9/9, BUILD SUCCESSFUL in 54s** (first run 8/9 on the recurring popup-row lookup race against the new leg; helper hardened to poll list+row presence with window rescan, rerun clean). Prior popup evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) remaining-popup evidence: `EditorStatusStripInstrumentedTest` exit 0, **8/8, BUILD SUCCESSFUL in 46s** (first run 7/8 on a flaky prior-slice file-menu row lookup; rerun clean) and `DexSmaliInstructionsDialogInstrumentedTest` exit 0, **BUILD SUCCESSFUL in 26s** (new trace-popup legs incl. temp-anchor cleanup; first run green). Prior edit/file-menu evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) popup-menu evidence: `EditorStatusStripInstrumentedTest` exit 0, **7/7, BUILD SUCCESSFUL in 41s** (new edit/file/submenu menu test included; first run green). Prior instructions-dialog evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) Smali-instructions evidence: `DexSmaliInstructionsDialogInstrumentedTest` exit 0, **1/1, BUILD SUCCESSFUL in 22s** (real `smali_instruction` menu path under bundled font; first run green). Prior toolbar-title evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) toolbar-title evidence: `TranslationPageChromeInstrumentedTest` exit 0, **BUILD SUCCESSFUL in 25s** (title+subtitle app-font asserts incl. after recreation); shared-infra regressions `WebPreviewDialogsInstrumentedTest` exit 0, **BUILD SUCCESSFUL in 3m 3s** and `EditorStatusStripInstrumentedTest` exit 0, **6/6, BUILD SUCCESSFUL in 38s** (first runs green). Prior conversion evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) MpFields-conversion evidence: `WebPreviewDialogsInstrumentedTest` exit 0, **9/9, BUILD SUCCESSFUL in 3m 10s** (conversion asserts added in `checkStudioPageChrome`; first run green). Prior restoration evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) query-restoration evidence: `WebPreviewDialogsInstrumentedTest` exit 0, **9/9, BUILD SUCCESSFUL in 3m** (new recreation test incl. reflective bundle-contract assert; first run green). Prior studio-history evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) studio-search-history evidence: `WebPreviewDialogsInstrumentedTest` exit 0, **8/8, BUILD SUCCESSFUL in 2m 59s** (extended `checkStudioPageChrome` incl. seeded popup selection via real end icon and IME-done push; first run green). Prior consent-dialog evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) consent-dialog evidence: `NativeReChromeInstrumentedTest` exit 0, **7/7, BUILD SUCCESSFUL in 28s** (new forced-prompt consent test included; first run green). Prior search-history evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) search-history evidence: `WebPreviewDialogsInstrumentedTest` exit 0, **8/8, BUILD SUCCESSFUL in 2m 58s** (extended explorer/editor real-layout tests incl. seeded-history popup selection via the real end icon and push-on-hide; first run green). Prior localization evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) localization evidence: `NativeReChromeInstrumentedTest` exit 0, **6/6, BUILD SUCCESSFUL in 30s** (new localized-row test included; en values byte-identical to prior literals). Prior saved-state evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) ELF-compare saved-state evidence: `ElfCompareChromeInstrumentedTest` exit 0, **BUILD SUCCESSFUL in 18s** (3 tests incl. recreation tab/files and picker-flag no-relaunch; first run green), regression guard `ElfCompareThreadInstrumentedTest` exit 0, **BUILD SUCCESSFUL in 15s**. Prior chrome evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) ELF-compare evidence: `ElfCompareChromeInstrumentedTest` exit 0, **1/1, BUILD SUCCESSFUL in 16s**, and regression guard `ElfCompareThreadInstrumentedTest` exit 0, **1/1, BUILD SUCCESSFUL in 15s** (first runs green). Prior row-adapter evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) row-adapter evidence: `NativeReChromeInstrumentedTest` exit 0, **5/5, BUILD SUCCESSFUL in 26s** (new row height/font test included; first run green). Prior FunctionDetail/Cfg evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) FunctionDetail/Cfg evidence: `NativeReChromeInstrumentedTest` exit 0, **4/4, BUILD SUCCESSFUL in 26s** (new synthetic-function dialog tests included; first run green). Prior page-chrome evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) native-inspector evidence: `NativeReChromeInstrumentedTest` exit 0, **2/2, BUILD SUCCESSFUL in 32s** (download-consent gate clicked through to the fallback decoder; tiny synthetic ELF fixture). First runs failed on search-query restoration across recreation: bundle capture was proven correct (`re_search='Architecture'`, `queryAtPause` set), and presenter/menu re-creation after hierarchy restore was clearing the widget — fixed production-side with an immutable bundle query re-applied from deferred posts (menu + `onResume`), retiring only on intentional clear while expanded. Prior jump-dialog evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`) jump-dialog evidence: `DexJumpDialogInstrumentedTest` exit 0, **1/1, BUILD SUCCESSFUL in 24s** (first run 0/1 on the test passing a descriptor to `openClass` instead of the internal name — editor stayed empty; fixed test-side, production untouched); `TextComparisonRegressionTest` exit 0, **BUILD SUCCESSFUL in 20s** (incl. the new jump test); `CompareDexJumpInstrumentedTest` exit 0, **1/1, BUILD SUCCESSFUL in 17s**. Prior WebPreview evidence stands below.
- API 31 (`medium_phone_2(AVD) - 12`): `.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.feature.webpreview.ui.WebPreviewDialogsInstrumentedTest" --console=plain` — exit 0, **8 passed, 0 failures, 0 skipped**, **BUILD SUCCESSFUL in 2m 53s** (171 tasks; report XML tests=8 failures=0). Prior explorer run in the same class: 6/6 in 2m 49s (its first run was 5/6 on the test's `TextInputLayout` parent cast — Material re-parents the edit text into its internal frame layout; production was correct, fixed test-side with an ancestor walk). Prior Studio run: 5/5 in 3m 52s (first run 4/5 on the library search input's missing app font, fixed production-side). JVM guard `:app:testLiteDebugUnitTest --tests "*WorkspaceStateManagerTest*"` BUILD SUCCESSFUL in 12s (split-ratio math over the updated chrome estimate). Status-strip: `EditorStatusStripInstrumentedTest` exit 0, **5 passed**, **BUILD SUCCESSFUL in 48s**. Guards: JVM `EditorStatusHelperTest` (`:app:testLiteDebugUnitTest --tests "*EditorStatusHelperTest*"`) BUILD SUCCESSFUL in 22s; `TextEditorEncodingTest` passed **4/4** after a test-side await for the async (Dead-Man-guarded) save — the race reproduced identically on clean HEAD (stash-bisected) before the fix. System font scale restored to 1.0. Prior Translation page-chrome evidence: 2/2 in 28s (report XML `pageChromeAcrossThemes` 4.127s, `largeFontRowsAndRecreationScroll` 4.041s; earlier UiAutomation wedge and font-scale race noted in Git history).
- Verified app APK ID is `io.github.abdurazaaqmohammed.MPManager.editorregression`; the tests assert the isolated regression package at runtime.
- Exit-confirm dialogs passed 3/3 in commit `1ed9d75f`; auto-translate dialogs passed 2/2 in commit `24761fac`; bottom-bar dialogs passed 2/2 in commit `26f9f138`; check dialog passed 2/2 in commit `fd5ff82a`; rive dialogs passed 1/1 in commit `6503c20e`; service dialog passed 2/2 in commit `1e3ba17c` (first run 1/2 on the password field's reset app font; production reapplies it after setting the password variation); edit dialog passed 2/2 in commit `9bc5db7b`; language dialog passed 2/2 in commit `c1cf33c2`; replace dialog passed 2/2 in commit `43229eb7`; filter dialog passed 2/2 in commit `a3ebb23b`; jump dialog passed 2/2 in commit `35fee796` (two earlier runs failed 1/2 on exact-anchor scroll assertions; settled-position capture restored exactly); privacy Sanitizer passed 2/2 in commit `2f74062e` (first run 1/2 on a test-side radio `performClick()` assertion, fixed test-side); search-within-results passed 2/2 in commit `60600c96`; comic tune passed 2/2 in commit `f8904e5a` (first run 1/2 on the fit buttons' missing app font, fixed and re-verified); class-editor dialogs passed 4/4 (with the write-back regression) in commit `f5a210ee`; bulk-AXML passed 2/2 in commit `c7e6346f`; saved-dictionary passed 2/2 in commit `688942d8`; batch text-replace passed 2/2 in commit `9f25b157`; opening-dialog passed 1/1 in commit `5f7d5a6a`; explorer row/badge passed 1/1 in commit `14d44c23`; JS console details passed 1/1 in commit `72fca714`; the archive-chooser helper method passed 1/1 in commit `28d08c18`; the log-injection combined class passed 4/4 in commit `37a785ca`; status-strip dialogs passed 5/5 in commit `921a72f4`; Studio page chrome passed 5/5 in commit `ae6ff0c9` (first run 4/5 on the library search input's missing app font, fixed production-side); `TextEditorEncodingTest` guard passed 4/4 after the test-side async-save await; explorer search chrome passed 6/6 in commit `68d8b806` (first run 5/6 on the test-side `TextInputLayout` parent cast); editor header/search chrome passed 7/7 in commit `fbb81973` (including `LiveCodeEditor` construction and search navigation over the real layout); editor tabs/symbol/footer chrome passed 8/8 in commit `f2a60d5d` (including tab select/close, add-file, symbol insertion and info-toast behavior over the real layout); jump-to-line dialogs passed in this commit (Dex 1/1 after the test-side internal-name fix, CompareText class green incl. new jump test, CompareDex 1/1); the obsolete `JumpToLineLayoutInstrumentedTest` was removed with `dialog_jump_to_line.xml`; native inspector page chrome passed 2/2 in commit `c25bbe4c` (incl. download-gate handling, tab/search restoration across recreation under bundled font, and go-to → function-detail smoke); FunctionDetail/Cfg dialogs passed 4/4 in commit `7910cbec` (incl. synthetic-function tab/copy/DOT/bounds coverage); native row adapter passed 5/5 in commit `47477204` (incl. Overview/Report row heights and mono-vs-app-font switching on recycled holders); ELF-compare chrome passed 1/1 in commit `114e625a` (`ElfCompareThreadInstrumentedTest` regression also green there); ELF-compare saved-state passed 3/3 (chrome class) in commit `7bc0e6bf` (thread regression 1/1 there too); native localization passed 6/6 in commit `db06ab59` (incl. en-invariance row rendering and zh resource sampling); search-history attachment passed 8/8 in commit `7f1f8882` (WebPreview class incl. real end-icon popup selection and push-on-hide for both bars); download-consent dialog passed 7/7 in commit `54ee3dd7` (chrome class incl. forced-prompt consent chrome and fallback proceed); Studio library-search history passed 8/8 in commit `4a73e4f2` (WebPreview class incl. end-icon popup selection and IME-done push); studio query restoration passed 9/9 in commit `d08a8ae0` (incl. bundle contract + recreation restore); MpFields conversion passed 9/9 in commit `af0799c7` (incl. hint/start-icon asserts on the built field); toolbar title fonts passed in commit `2ee95d15` (TranslationMode title/subtitle typefaces under bundled font, incl. after recreation; WebPreview + status-strip regressions green); Smali instructions dialog passed 1/1 in commit `0e271a3e` (incl. menu-path drive, dialog fonts, search filter and dismiss); editor popup menus passed 7/7 in commit `5d537c23` (status-strip class incl. edit/file/submenu dispatch over the real editor); remaining popup menus passed 8/8 in commit `a7a00f94` (status-strip class incl. header/search menus, Dex instructions class incl. trace popups); reload/close/read-only dialogs passed in commit `43aea228` (Dex reload+close dispatch, status-strip read-only enable); compilation/exit dialogs passed 5/5 in commit `896e2279` (Dex class incl. persist/cancel and minimize/exit legs); syntax-picker trio passed 10/10 in commit `6c1bbcd6` (status-strip class incl. stacked export/delete and pending-refresh dismiss contract); load/compile-error dialogs passed 7/7 in commit `c3eed949` (Dex class incl. corrupt-dex Go-Back and compile-error Fix legs); batch-export dialog passed 8/8 in commit `aad08e95` (Dex class incl. empty-selection guard and folder-picker handoff); batch-failure dialogs passed 10/10 in commit `3afe2862` (Dex class incl. replace/rename failure injection); smali MpFeedback routing passed 11/11 in commit `dc02a139` (Dex class incl. mode-toggle and transform feedback capture); CompareHex saved-state passed 2/2 in commit `08f7b910` (lifecycle class incl. filter+scroll recreation restore); remaining Unified feedback passed 11/11 in commit `5c752814` (status-strip class incl. search/syntax/invalid-line/go-to feedback legs); translation picker passed 12/12 in commit `7f703525` (status-strip class incl. fake-resolver save/validation legs); CompareText/Dex saved-state passed 5/5 + 2/2 in commit `b068b738` (incl. filter/scroll/diff-screen recreation restores); CompareAxml scroll restoration passed 1/1 in commit `9d315ded` (structure-mode recreate restore); diff-token theming passed in commit `369cfd63` (Axml recreation class + Hex lifecycle class 3/3 incl. badge/tint token asserts); CompareDex palette passed 4/4 in commit `4748cd22` (jump class incl. status-name and row-background token asserts); TextEditorActivity dialogs passed 13/13 in commit `37fc2da2` (status-strip class incl. reload/charset/close legs, encoding guard 4/4); HexEditorActivity dialogs passed in this commit (new class 11/11 incl. dropdown/cell-menu/copy-as/delete/select-range/paste/revert/goto/discard/enable-editing legs; `EditorRegressionTest` guard is red pre-existing at both HEAD and `af0799c7`); OperationTasksDialog passes 2/2 (empty-state chrome + seeded live-row restore leg); DrawablePreviewDialog passes 2/2 (shape-fixture chrome/chips/background/XML-source + viewSource short-circuit legs); ThemeEditorDialog manager cluster passes 2/2 (import-seeded manager/menu/actions/delete legs); FilePickerDialog passes 3/3 (fixture file-select, sort persist/reorder and typed-path legs); ThemeEditorDialog editor body passes 2/2 (chrome/MpFields-name/toggle/blank-guard/save-reopen + cancel-discard legs); its subdialog tail passes 3/3 in the same class (icons/scope/launcher draft-contract legs); LogcatActivity tail passes 3/3 in `LogcatDialogsInstrumentedTest` (detail/copy, clear-confirm and menu-delete legs) with `LogcatPageInstrumentedTest` green after its stale reflective-constructor repair; ProgressManager dialogs pass 3/3 (builder-context chrome, confirm-cancel and double-back legs); SplitDialog feedback passes 3/3 (too-small, no-parts-selected and real-split success legs); ApkInstallDialogHelper install-complete passes 2/2 (chrome/OK + warning long-press copy legs); DocumentsBrowserActivity dialogs pass 1/1 (actions/edit-label/forget round-trip); WifiManagerActivity tail passes 3/3 (add-profile save, tile-help and QR/copy legs); FridaConsoleActivity tail passes 3/3 (picker select, sort persist and invalid-package legs); AppOpsDetailActivity tail passes 4/4 (standby/op/kernel pickers, disable/clear confirms and refresh legs); WifiManager PopupMenus pass 4/4 in the same class (copy-menu clipboard + share-menu QR legs); ProcessMonitorActivity tail passes 3/3 (self-guard, unprivileged and privileged confirm legs); SystemImageMountManager tail passes 2/2 (options chrome + invalid-filesystem feedback legs); ToolShortcuts feedback passes 1/1 (real pin outcome Snackbar leg); StorageManagerActivity feedback passes 2/2 (nothing-selected guards + round-trip completion legs); Aapt2OptimizeDialog tail passes 3/3 (main/chooser, profile save and install-confirm legs); ApkInfoDialogs feedback passes 2/2 (missing-mapping and invalid-prefix guard legs); ApkOverlayTools feedback passes 2/2 (helper Snackbar + no-activities guard legs); ApkEditorSwitcher feedback passes 2/2 (helper Snackbar + companion-launch failure legs); ApkResultHandler feedback passes 3/3 (helper Snackbar + both archive-guard legs); APKExtractorActivity feedback passes 2/2 (root-guard contract + helper legs); FileOpener feedback passes 2/2 (helper Snackbar + null-file guard legs); ArscEditorPlusActivity feedback passes 2/2 (helper + double-press-exit legs; three dialog-window bad-regex sites retained); SqliteViewerActivity feedback passes 2/2 (helper + clipboard-copy legs); Arm64DisassemblerActivity feedback passes 3/3 (elf-not-found, patch-toggle and helper legs); HexEditorActivity feedback passes 3/3 (missing-file, read-only guard and helper legs); FilePropertiesDialog feedback passes 2/2 (helper Snackbar + symlink-guard legs).

Studio page chrome now guarantees its targets, labels and fonts: the
library-row more button is 48×48dp with the `@string/more` description
(it opens the full project menu, not only structure inspection),
recent cards carry a 48dp minimum height, the toolbar navigation
carries the standard up description, and the library search input
receives `AppFont.applyTo` explicitly (the inflater factory does not
reach its typeface) with filter/empty-view behavior asserted across
light/dark/black × bundled-font on/off. The amber `0xFFE6A100`
partial-support color stays as the intentional warning token.
The library field itself
is now built with `MpFields.outlinedText` into an XML container
(search start icon preserved, stable input id kept for view-state
and lookups; the former XML field's 20dp pill corners are not
reproduced — this Material version exposes no corner-radius setter
or public box-background accessor, so the template default applies).
The library query now also restores
explicitly (`studio_search_query` bundle key saved from the
watcher-synced `currentQuery`, re-applied in `onCreate` after the
watcher attaches) instead of depending on view-state + watcher
timing. The Studio library
search now carries history attachment like the live bars
(dropdown end icon replacing the former clear-text icon, per the
shared attach precedent; queries push on IME Done, selecting an
entry re-runs the live filter).

Explorer search chrome now guarantees its targets and field: the
header row and its four actions are 48dp, the raw edit text became an
outlined `TextInputLayout` (search start icon, `actionSearch` IME,
explicit `AppFont.applyTo`) with a 48dp close button, and the search
toggle swaps its spoken label between the filter hint and the new
`wp_lc_close_search` string (en/zh) with open state. The new test
inflates the real `activity_web_live_reload` layout (the existing
synthetic-root explorer test remains for dialog behavior) and asserts
sizes, field structure, app font and filter/clear/restore behavior
with the bundled font off and on.

Editor header/search chrome in the same layout now matches: the
header row and all its actions (fullscreen-back, search, save,
expand, explorer, more) are 48dp, and the editor search field is the
same outlined `TextInputLayout` pattern (explicit app font,
`actionSearch` IME preserved with its navigate-next listener) with
48dp prev/next/close actions and toggle spoken-label/tooltip state
shared with the explorer bar (`wp_lc_close_search` reused). The
`WorkspacePanelController` keyboard-aware split estimate moved in
the same change: header 40→48dp (138→146dp base) and the search-bar
fallback 40→56dp (outlined-field height; measured height still wins
once laid out). The new test inflates the real layout, constructs
`LiveCodeEditor`, and drives search open/query/next/prev/close/
toggle with the bundled font off and on. The remaining rows of the
same layout now match at 48dp: the tabs row (add button and per-tab
close buttons in `item_live_editor_tab`), the symbol bar (48dp
scroll row with programmatic chips at 48dp `minHeight`; their
monospace/bold glyph typeface stays intentional) and the status
footer (48dp row, info button 48dp; the language/encoding/cursor
texts remain non-clickable status text, not targets). The
`WorkspacePanelController` estimate moved with them in the same
change: tabs/symbol/footer 34/34/28dp → 48dp each, base
146dp → 194dp (search fallback unchanged at 56dp). The new test
seeds two tabs over the real layout and drives add/select/close,
symbol insertion (+2 chars) and the info help toast. Both live-reload
search bars now carry search-history attachment
(`SearchHistoryDropdown.attach` on their `TextInputLayout` fields,
push-on-hide with the live explorer/editor history keys): selecting
a history entry fills the field and re-runs the existing
filter/search watchers, and hiding either bar records its trimmed
query. The Studio library search field's history/`MpFields`
conversion remains open (noted above).

Native inspector page chrome (programmatic UI, no layout XML) now
matches: toolbar carries the standard up description, programmatic
file/status labels and the SearchView text get explicit `AppFont`
(the inflater factory reaches only inflated views), tab chips carry
real selected state, and the go-to-address dialog is built with
`BaseDialog`/`builder.getContext()` + `DialogUtil.showHorizontal`
(handlers verbatim, including auto-dismiss-then-toast). The missing
zh-rCN `native_re_tabs` array was added. Testing surfaced a real
restoration defect: the framework collapse-on-pause cleared the
query before save, and presenter/menu re-creation after hierarchy
restore cleared it again — the bundle value itself was correct
(proven via a reflective pause/save diagnostic). The fix captures
the query in `onPause` before `super`, keeps an immutable
bundle-restored copy, and re-applies it from deferred posts (menu
creation and `onResume`) against the live `SearchView`, retiring it
only on an intentional clear while expanded. The FunctionDetail and
Cfg dialogs followed: both build with `BaseDialog` +
`builder.getContext()` + `DialogUtil.showHorizontal`, bound their
scroll/graph bodies with the 55%-cap `onMeasure` precedent (48dp
minimum viewport, button-panel aware), wrap action rows in
horizontal scroll views, apply the app font to prose (meta, note,
tabs with real selected state, Cfg summary, dialog buttons) while
title/code/heading/detail keep intentional monospace, and Cfg's
Close is now the builder positive button (Fit/DOT, node detail,
tab switching, decompile async flow and copy contracts preserved).
The shared row adapter now guarantees 48dp minimum row height with
centered content (no-subtitle rows were ~38dp), applies the app font
to subtitles at holder creation and to titles per-bind only on
non-mono rows — monospace data rows (hashes, symbols, report lines)
keep `MONOSPACE`, and recycled holders switch correctly in both
directions. ELF-compare chrome followed: toolbar up description,
status app font, and TabLayout verified at 48dp with correct
selected-tab behavior over a real comparison. ElfCompare saved-state
followed: left/right paths and labels, clamped selected tab and the
picker-launched flag round-trip through the bundle (saved left takes
precedence over the intent extra; deleted files fall back to the
pick flow), the comparison recomputes on restore when both files
are present, and a pending restored tab survives that recomputation
instead of being forced back to Summary (manual selection clears
the pending value). Recreation with the system picker open does not
relaunch it. The localization sweep replaced the hardcoded English
in the status line and Overview/ELF/Functions/Symbols/Imports/
Exports/Strings/JNI row builders plus CfgDialog/CfgView canvas text
with 71 `native_re_*` keys in en + zh-rCN (78 sites; en values
byte-identical to the former literals, placeholder types preserved
per site, existing keys reused where exact). Cfg summaries are now
composed in the UI from `CfgGraph`'s public counts (model
`summary()` untouched). The exported report text keeps its existing
contract (English export with only its already-localized lines) —
localizing the exported file is a separate product decision.
Badge/data codes remain intentional literals. The Capstone
download-consent dialog (`NativeReLibraries.ensureAtEntry`) now uses
the same `BaseDialog` construction with title/message/button app
fonts; its `proceedOnce` decline/download/cancel wiring is verbatim
(the download path itself is network-gated and untested on device —
the instrumented gate test forces the prompt state, asserts the
chrome and exact size-labelled message, and clicks only
Continue-without, after which fallback analysis proceeds).

Status-strip dialogs in `UnifiedEditorFragment` now use
`BaseDialog.builder` + `DialogUtil.showHorizontal`: jump-to-line is an
`MpFields.outlinedText` keeping `TYPE_CLASS_TEXT` (line:col targets)
and the record-position/set-selection contract; the charset
single-choice dialog (and nested Info dialog) applies the app font to
list rows and preserves dismiss-before-`changeTextFileEncoding`
ordering; the linebreak `setItems` dialog keeps its button-less
contract. `toggleLineEndings` and the linebreak selector now report
via `MpFeedback`, and `showStatistics` uses `BaseDialog` with
explicit message-dialog app-font chrome (both in this commit; the
status-strip class passes 6/6 — first run hit an emulator
key-dispatch wedge on the jump test, rerun clean). The Dex smali
and both compare jump dialogs now use the same construction
(`BaseDialog` + `MpFields.outlinedText` numeric field with dynamic
range placeholder, errors on the `TextInputLayout`, keep-open on
empty/out-of-range, dismiss-and-jump on valid input); the obsolete
`dialog_jump_to_line.xml` layout and its tint-only test were
deleted with the migration. The Smali instructions dialog followed
in the same mold (`BaseDialog`/`builder.getContext()` inflation,
`DialogUtil.showHorizontal`, app fonts on toolbar title, search
query text, row prose and OK button with BOLD highlight spans
preserved; filter/highlight logic untouched). The editor edit/file
popup menus (`showEditMenu`/`showFileMenu`/`showSubFileMenu`) now
go through `PopupMenus.show` (overlay context, themed icon tinting,
shared force-icons) with populate/listener bodies verbatim, and the
hand-rolled reflective `forceShowIcons` was deleted. The last raw
`PopupMenu` sites in `UnifiedEditorFragment` (method-name trace
popup, header long-press copy/locate popup, search-options popup,
and the string-trace popup with its temp-anchor dismiss cleanup,
whose show deferral is preserved around the synchronous
`PopupMenus.show`) now use the shared helper too, so no raw
`PopupMenu` construction remains in the fragment. The Dex
reload-with-unsaved confirm, the Dex close-tab prompt (already
`showHorizontal`-wrapped; builder source + chrome fonts were the
remainder), and the Unified large-file read-only-enable dialog
(shared `applyMessageDialogChrome`, extended with the negative
button) migrated next, handlers verbatim. The Dex
compilation-options dialog (builder-first inflation + spinner
adapter on the dialog context, in-layout title/switch/button fonts;
platform Spinner itself unchanged) and the exit-confirmation
dialog (multi-choice panel on the dialog context, manual
`keepButtonsHorizontal` dropped for `showHorizontal`, shared
`checked[]` contract preserved) followed in the same mold. The
Unified syntax-picker trio migrated next (retained host dialog and
stacked export/delete dialogs on `BaseDialog`/`DialogUtil` with
dialog-context adapter/header rows, app fonts on title/import/
radio labels, 48dp row action buttons and import button,
pending-refresh dismiss contract preserved). The Dex load-error
and UI-update-error dialogs (including the `Notify_MT.Dlg_Style`
BadToken swallow, preserved as a targeted catch around
`showHorizontal`) and the compile-error Fix dialog migrated next;
testing exposed that the `COMPILE_ERROR:` producer had been
dropped in the chunked-compile refactor (`eca611c23`), leaving the
Fix dialog unreachable — the type-tagged wrap is restored in
`compileAndWriteDex` with its pre-refactor format. The Dex
batch-export format dialog migrated next on the same construction
(empty-selection toast path unchanged). The two Dex batch-failure
dialogs (string-replace completion and rename completion, both
stacked over their `Notify_MT` info dialogs) followed, with
deterministic failure injection in tests (broken tab smali
carrying a matching literal; broken referencing-class pending
smali). Smali-flow feedback now routes through `MpFeedback`
(all DexEditorActivity `Extensions.showMessage` sites and the
Unified clean-control-flow/compress-format transform feedback;
texts byte-identical, activity expressions preserved). The
remaining Unified feedback sites (search no-matches, syntax
import/export/delete/set results, invalid-line, go-to-dex-only and
translation-service messages) followed, removing the last
`Extensions` uses from the fragment. The translation-service
picker migrated next (single-choice records-only selection, save
validation/persist and feedback verbatim; a narrow
`@VisibleForTesting` resolver-supplier seam makes it reachable in
instrumentation, where no `PROCESS_TEXT` resolver exists).
Remaining Smali actions are complete in the builder tail.
TranslationMode page chrome (48dp rows/bottom bar,
row app fonts, recreation scroll restore at 1.3×) is preserved in
commit `37f3de33`; its selection-mode chrome, API-provider
execution, draft retention and real TalkBack acceptance remain
open. The exit-confirm slice is preserved in commit `1ed9d75f`.

Toolbar title/subtitle fonts are now applied centrally in
`BaseActivity`: after layout (onPostCreate), on
`setSupportActionBar`, and on guarded resumes, the decor is walked
(skipping `RecyclerView` subtrees) and direct-child `TextView`s of
any `Toolbar` whose text matches the toolbar's title/subtitle get
`AppFont.applyTo` (style preserved; no-op without a custom font).
Font/theme epoch recreations re-run the walk on the new instance.
Verified on TranslationMode (title + late-set subtitle under the
bundled font, incl. after recreation) with WebPreview and
status-strip suites as shared-infra regressions.

Earlier same-day checkpoint from the PR #238 branch (preserved in full in
merge history/PR_REVIEW_2026-12-12_FOLLOWUP.md): privilege-channel cards,
batch-extract determinate dialog and recycle-bin row relocation, verified by
the author on an API 30 emulator (PrivilegeChannelsInstrumentedTest,
BatchExtractProgressTest) at merge time; re-verified after repair fixes in
the follow-up session. Its §8.189–8.191 history entries are retained.

Keep this section to the latest implementation/verification result. Preserve older
details in Git history instead of growing another running log.
