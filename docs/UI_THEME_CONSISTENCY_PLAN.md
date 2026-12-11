# UI / Theme Consistency Plan — MP Manager

Updated: 2026-12-10. **Status: incremental adoption in progress; shared gallery gate accepted.**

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
| A — common UI | Fields, scaffolds, ThemeDialogs, popup/feedback, search history, marquee motion gates | Remaining common utilities and feedback contracts; broader overlay/accessibility review |
| B — settings | EditorSettings, MainSettings and Dex Settings chrome; unified settings row coverage | Preference rows and remaining settings; activity-monitor integration blocked (historical §8.20) |
| C — file/APK dialogs | Split/merge, command profiles, entry/bookmark/search/property/FTP dialogs; signing/archive managers, Open With, hardening, nine-patch and log-injection dialogs | Runtime review of compile-only migrations; natural-sort preview/execution, clone/signing appearance, Open With customizer/small-width and drawer gestures |
| D — tools/databases | DatabaseOpen and SQLite/H2/Realm/key-value dialog/field migrations; Realm/H2/key-value app-font chrome; SQLite schema font/targets; SQLite viewer font/search/targets; SQLite query font/action targets; SetEdit dialogs and Logcat Settings dialog; StorageManager delete dialogs (current slice) | Database page/scaffold adoption and selected tab/query/scroll/edit draft restoration; remaining Logcat/SetEdit chrome, StorageManager page/cache UI, PartitionDumper |
| E — editor/dex | Rename/search/build/switcher controls, class viewer, paged-editor dialogs and save safety; flowchart export | Remaining DexTools/TranslationMode/editor chrome; status-strip jump/EOL/charset, Smali actions, AXML/hex comparison tokens and selection/scroll restoration |
| F — web/native/remaining | Existing shared foundations available | WebPreviewUiHelper/Studio/ProjectFileExplorer; native inspector toolbar, fields/actions, localization, saved path/tab/search and dialog rendering |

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
- Production RTL opt-in and real TalkBack speech/gesture review remain open.
- Comic-viewer gesture interplay and 100-image performance remain open;
  synthetic pack coverage does not establish real-pack palette design contrast.
- New feature UI enters this plan when implemented. Merging a feature does not
  complete its theme migration. `agent.md` remains a separate feature roadmap.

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

Current slice: StorageManager single/batch delete confirmations. The preceding
SetEdit/Logcat checkpoint is preserved in commit `540ec5a4`.

- Build: `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain` — exit 0, **BUILD SUCCESSFUL in 9s** (169 actionable tasks; 12 executed).
- API 31 (`medium_phone_2(AVD) - 12`): `.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.feature.system.StorageManagerDeleteDialogsInstrumentedTest" --console=plain` — exit 0, **2 tests passed, 0 failures, 0 skipped** (19.079s suite; build successful in 34s). Report: `app/build/reports/androidTests/connected/debug/flavors/lite/io.github.abdurazaaqmohammed.feature.system.StorageManagerDeleteDialogsInstrumentedTest.html`.
- Verified app/test APK IDs are `io.github.abdurazaaqmohammed.MPManager.editorregression` and `io.github.abdurazaaqmohammed.MPManager.editorregression.test`. `git diff --check` passed.

Coverage verifies the single/batch dialog title, message and actions; shared horizontal
button-bar layout; light/dark/black themes with default and bundled app fonts; app-font
emphasis, accessible action labels, 48dp actions and unclipped text. It clicks the
Delete Selected button and dispatches the file list's configured long-click listener
to open the confirmations. Empty visible selection disables the action and opens no
dialog; Cancel and Back preserve visible/hidden selection, row snapshots and exact
fixture bytes. Cleanup attempts host, preference/theme and fixture restoration
independently. Positive Delete is never invoked. Actual deletion/result messaging,
scanner/root behavior, StorageManager page/cache chrome and restoration, accents/theme
packs/system theme, large-font, narrow/landscape, IME, RTL and TalkBack acceptance
remain outside this slice.

The previous SQLite query checkpoint is preserved in Git history; database
page/scaffold and restoration acceptance remain open.

Keep this section to the latest implementation/verification result. Preserve older
details in Git history instead of growing another running log.
