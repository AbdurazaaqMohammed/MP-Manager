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
| D — tools/databases | DatabaseOpen and SQLite/H2/Realm/key-value dialog/field migrations; Realm/H2/key-value app-font chrome; SQLite schema font/targets; SQLite viewer font/search/targets (current slice) | SQLite query chrome; database page/scaffold adoption and selected tab/query/scroll/edit draft restoration; Logcat, SetEdit, StorageManager, PartitionDumper |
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

Current slice: SQLite viewer programmatic app-font conformance, shared outlined
search and 48dp action/grid/pager targets. Preserve existing data/code typography,
sort/filter behavior and pager callbacks. **Focused verification passed.**

Device execution found a real 2px first-row action clipping defect: mixed font
baselines shifted the target below its parent. Rows now disable baseline alignment;
strict clipping checks pass. The picker fixture waits for DocumentsUI before Back,
and empty-filter checks wait for the visible empty state while retaining the
existing minimum-one-page convention.

- Build: `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`
  — exit 0, **BUILD SUCCESSFUL in 10s**.
- API 31 emulator: `adb -s emulator-5554 shell am instrument -w -e class io.github.abdurazaaqmohammed.feature.sqlite.SqlitePickersInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`
  — adb/wrapper exit 0, **OK (2 tests), 43.684s**.
- Both APK package IDs verified isolated before installation; `git diff --check` passed.
- Evidence: `C:\Users\zaqas\AppData\Local\Temp\opencode\sqlite-viewer-chrome-settled-20261210`
  (`build.log`, `device.log`, `verification.txt` with APK hashes, `result.txt`).

Coverage added to `SqlitePickersInstrumentedTest`: light/dark/black with default
and bundled custom fonts, bold preservation, measured target dimensions and
clipping, pager-edge touch, page-size/previous/next, table-picker cancellation,
sort/filter/clear, Structure/Info text and Copy SQL. Read-only text is checked
while hidden; no screenshot/contrast, large-font, RTL, TalkBack, edit/save or
restoration matrix is established by this slice.

The prior checkpoint (historical §8.188) is SQLite schema browser app-font and
48dp details targets: isolated Lite assembly passed; API 31
`SqliteSchemaDetailsInstrumentedTest` passed 3 tests. Full page scaffold/restoration
and the wider theme, large-font and TalkBack matrix remain open.

Keep this section to the latest implementation/verification result. Preserve older
details in Git history instead of growing another running log.
