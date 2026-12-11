# UI / Theme Consistency Plan — MP Manager

Updated: 2026-12-11. **Status: incremental adoption in progress; shared gallery gate accepted.**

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
| D — tools/databases | DatabaseOpen and SQLite/H2/Realm/key-value dialog/field migrations; Realm/H2/key-value app-font chrome; SQLite schema font/targets; SQLite viewer font/search/targets; SQLite query font/action targets; SetEdit dialogs and Logcat Settings dialog; StorageManager delete dialogs and page/cache chrome (current slice) | Database page/scaffold adoption and selected tab/query/scroll/edit draft restoration; remaining Logcat/SetEdit chrome, StorageManager auto-clear progress dialog, PartitionDumper |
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

Current slice: StorageManager page/cache chrome. The preceding single/batch
delete-confirmation checkpoint is preserved in Git history, as is the
SetEdit/Logcat checkpoint in commit `540ec5a4`.

- Build: `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain` — exit 0, **BUILD SUCCESSFUL in 6s** (169 actionable tasks; 8 executed).
- API 31 (`medium_phone_2(AVD) - 12`): `.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.feature.system.StorageManagerPageInstrumentedTest" --console=plain` — exit 0, **3 tests passed, 0 failures, 0 skipped** (build successful in 1m; an earlier run in this slice exposed UiButtons-created page buttons missing the app font, now applied and re-verified). Report: `app/build/reports/androidTests/connected/debug/flavors/lite/io.github.abdurazaaqmohammed.feature.system.StorageManagerPageInstrumentedTest.html`.
- Regression on the same device: `StorageManagerDeleteDialogsInstrumentedTest` — exit 0, **2 tests passed, 0 failures, 0 skipped** (build successful in 39s).
- Verified app/test APK IDs are `io.github.abdurazaaqmohammed.MPManager.editorregression` and `io.github.abdurazaaqmohammed.MPManager.editorregression.test`. `git diff --check` passed.

Coverage verifies toolbar title/subtitle, section headings, scan/type/cache status
text and the Scan button across light/dark/black themes with default and bundled
app fonts (emphasis preserved, unclipped text, theme on-surface/variant colors,
black toolbar surface). The plain cache-mode Spinner is now an
`MpFields.exposedSelect` under the same `storage_clear_mode` label and
`cache_clear_mode` pref: selecting each entry in the real dropdown persists the
same int and restores it after recreation (root/accessibility entries unchanged).
Bucket rows keep toggle/filter behavior with selected state, primary-color bold
label, accessible description and 48dp targets; volume cards are focusable with a
combined name/detail description; file and cache rows use `MaterialCheckBox`
(48dp, file/app accessible labels, theme text colors, app font) with unchanged
toggle contracts. The five remaining cache dialogs (enable-autoclear,
auto-clear confirm, root-needed, root clear confirm, some-not-cleared) now use
`BaseDialog.builder` + `DialogUtil.showHorizontal` with shared dialog font
chrome. On this non-root emulator the real Clear-selected entry point was driven
through root-needed into enable-autoclear (elevated branch computed from the same
API) and cancelled; empty selection opens no dialog, and cancelled dialogs
preserve cache rows and the clear-mode pref. No positive cache-clearing,
accessibility-enabling, scanning, file-deletion or app-info action was invoked;
the root-ready clear confirm, service-enabled auto-clear confirm/progress and
some-not-cleared dialog remain unexecuted (they require root or the enabled
accessibility service), as do accents/theme packs/system theme, large-font,
narrow/landscape, IME, RTL and real TalkBack acceptance.

Database page/scaffold and restoration acceptance remain open.

Keep this section to the latest implementation/verification result. Preserve older
details in Git history instead of growing another running log.
