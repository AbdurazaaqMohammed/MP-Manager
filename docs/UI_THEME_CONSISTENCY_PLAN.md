# UI / Theme Consistency Plan — MP Manager

**Status:** shared control/gallery milestone implemented; **Wave A continued with ThemeDialogs, portrait/landscape and tablet-size gallery review, minimum-SDK compatibility, IME/feedback coverage, keyboard/accessibility semantics, shared themed popup construction and `MpFeedback` with simple production-message adoption; Phase 3 adds the form and list scaffolds/references (2026-12-06); whole-app migration pending**. The continuations add readable accent-history swatches, shared dialog construction, missing reference samples and repeatable gallery matrix coverage, and repair issues found through device execution. No settings/schema/theme-policy changes were made. See §8.4–8.14 for validation; the gallery matrix gate still applies.

### First milestone boundary

- **Included:** `MpFields` (+ two small outlined-field XML templates), `SettingsPageScaffold`, debug-only `ComponentGalleryActivity`, debug manifest entry, focused instrumentation with top/bottom screenshots in light/dark/black, `UiButtons` local type alignment (no production checkbox migration), `ProfileHelper` redundant color override removal.
- **Not included:** mass screen migration, `MpDialogs`/`MpPopups`/`ComponentGallery`-wide wrapper APIs, `FormPageScaffold`/`ListPageScaffold`, editor buffers, file operations, vendored code, `FileIconSpec` color branch (deferred — see F4), theme-policy changes.

The goal is a consistent Material 3 feel across the app while **keeping the existing brand and theme system intact**: dynamic/system/light/dark/black modes, user accent, theme packs and plugin themes must continue to work exactly as they do today. Work is incremental and screen-by-screen so a large app can be migrated without breaking stored settings, action IDs, JSON formats or state restoration (the same rule used in `docs/SYMBOL_CONFIGURATION_MATERIAL3.md`).

---

## 1. Scope and ground rules

- **Inspect/adopt first, invent second.** The app already has a substantial UI foundation. Extend it rather than adding a parallel system.
- **Composition over inheritance.** Almost every activity already extends `BaseActivity` (Java single inheritance); new "page structure" must be a view/scaffold helper attached to a screen, not another mandatory superclass. Dialogs/popups should be factories/wrappers around `MaterialAlertDialogBuilder` / `PopupMenu`, not new framework subclasses.
- **Theme tokens, not literal colors.** New controls resolve `?attr/color*` / Material roles so light, dark, black, theme-pack and dynamic-color paths all stay correct.
- **Behavior-preserving migrations.** Keep preference keys, IDs, strings, callbacks, result codes and JSON. Replace only presentation widgets/styling.
- **Prioritize shared and low-risk surfaces** before editor canvases and vendored code.

---

## 2. Verified current architecture (evidence paths)

Paths below are relative to repository root. Findings in this section were verified by reading the files, not inferred from screenshots.

### 2.1 Build and variants

- `app/build.gradle:15-23` — `minSdk 23`, `targetSdk 37`, Java 17 at `67-70`.
- `app/build.gradle:55-66` — flavors `full` / `lite` in dimension `version`. Use flavor-specific Gradle tasks; there is no generic `debug` variant to target.
- `app/build.gradle:179` — Material Components `1.12.0`; `198` — `androidx.preference`; `244-249` — unit/instrumentation test dependencies.
- `app/build.gradle:79-83` — unit-test JVM heap configuration.
- `app/build.gradle:41-43` — `-PeditorRegressionBuild` adds `.editorregression` to the debug application id; several instrumented tests assert this suffix.

### 2.2 Theme resources

- `app/src/main/res/values/styles.xml:6-73` — `Theme.MyApp.System/Light/Dark/Black` parented to `Theme.Material3.DynamicColors.*.NoActionBar`, with surface/status/nav-bar handling, shared shape appearances (`259-270`) and MP button styles (`276-357`).
- `app/src/main/res/values/styles.xml:74-77, 105-132` — popup overlay and dialog theme overlays (`ThemeOverlay.MPManager.MaterialAlertDialog`, `ThemeOverlay.MPManager.AlertDialog`, `ThemeOverlay.MPManager.Defaults`) centralizing dialog button styling.
- `app/src/main/res/values/styles.xml:163-258` — eight `ThemeOverlay.Accent.*` presets with literal hex values (fallback accent path).
- `app/src/main/res/values-night/styles.xml:3-17` and `app/src/main/res/values-v27/styles.xml:5-34` — night/API-27 navigation-bar corrections; `values/styles.xml:40-43` documents the pre-27 workaround (`mp_nav_bar_legacy`).
- `app/src/main/res/values/theme_pack_colors.xml:3-138` — host-owned color slots and styles for theme-pack palettes (primary/on-primary, surfaces, containers, outline, error, accent …).
- `app/src/main/res/values/colors.xml:4` — only one static brand-ish color (`md_theme_primary`); most color identity lives in theme attributes, overlays and packs.
- `app/src/main/res/values/splash.xml:3-5` and `values-v31/splash.xml` — launch theme `Theme.MPManager.Splash` (`Theme.Material3.DayNight.NoActionBar` parent).
- `app/src/main/AndroidManifest.xml:88` — application theme `Theme.MyApp.System`; `93` — MainActivity splash theme; many activity entries (e.g. `189-224`, `259-274`, `314-333`, `382-469`, `591-624`) declare the generic `Theme.Material3.DayNight.NoActionBar` as their manifest theme.

### 2.3 Runtime theme pipeline (already centralized)

- `app/src/main/java/io/github/abdurazaaqmohammed/ui/common/theme/ThemeRegistry.java`
  - `347-371` — current theme id with one-way bridge from the legacy int `theme` preference; `373-396` — id changes notify once and deliberately avoid process-global `setDefaultNightMode`.
  - `398-417` — per-theme night mode and `currentStyleRes()`.
  - `517-605` — `applyAccent()` precedence: API 30+ runtime `ThemePackPalette` roles (preferred, keeps pure-black surfaces); API 31+ seeded `DynamicColors` only as loader-install fallback (documented Material 1.12 long-resource-name crash risk); pre-30/final fallback `AccentOverlays`. Black theme skips the seeded dynamic path.
  - `1216-1248` — `applySaved()` sets base style, `delegate.setLocalNightMode(...)`, adds `ThemeOverlay_MPManager_Defaults`, then plugin hook — called before `super.onCreate()`.
  - `1261-1329` — `applyInPlace()` / night-mode update for live editors without activity recreation.
- `BuiltInThemes.java:26-33` — system/light/dark/black ids + night modes. `AccentOverlays.java:12-19` — preset overlays. `ThemePlugin.java:20-23` — plugin style/night-mode hook.
- `ThemePackPalette.java:144` — per-activity resource-loader slot application; `theme_pack_colors.xml` supplies the slots.
- `app/src/main/java/io/github/abdurazaaqmohammed/ui/common/base/BaseActivity.java:38-80` — applies saved theme + accent + font before `super.onCreate()`, registers theme listener, handles insets, system bars and background; `99-109` — `onThemeChanged()` hook (default `recreate()`, editors override); `145-172` — resume/configuration epoch catch-up.
- Static count: **48** source classes extend `BaseActivity`; the only feature activity still extending plain `AppCompatActivity` is `app/src/main/java/io/github/ratul/topactivity/ui/ClipboardActivity.java:28`, which is intentional — it uses the translucent `ClipboardCopyTheme` (`values/styles.xml:94-103`, manifest `626-630`) and is invisible.

### 2.4 Existing UI foundation to build on

- `ui/common/theme/ThemeRegistry.java:616-624, 891-910, 923-929` — existing color resolvers: `packColor()` / `packColorOrNull()` for theme-pack tokens, `elevatedSurfaceColor(Context)` with its day/night fallback chain, `onSurfaceColor(Context, int)` with contrast fallback for headless/custom themes, and `tintMenuIcons(...)`. Reuse these rather than defining a competing color policy.
- `ui/common/base/BaseDialog.java:16-27` — `builder(Context)` and `inflate()` helpers around `MaterialAlertDialogBuilder`; `inflate()` simply inflates with the Context it is given and does not apply a theme by itself.
- `ui/common/util/DialogUtil.java:37-53, 61-179` — shared builder creation and `keepButtonsHorizontal()` responsive button-bar logic.
- `ui/common/util/UiButtons.java:34-107` — `create(..., Variant.PRIMARY/TONAL/OUTLINED/TEXT)` inflates M3 XML templates (`res/layout/view_button_*.xml`), so tokens/corners/font scaling stay consistent; `146-197` — responsive bars and multi-choice headers; `223-272` — multi-choice panel. **Audit correction:** its row layout `res/layout/aapt2_dropdown_item.xml:12` already used `MaterialCheckBox` before this milestone (git diff confirms the XML was unchanged); only the Java local type was aligned.
- `ui/common/util/ThemeDialogs.java:37-60` — theme chooser via `BaseDialog.builder`; `65-137` — accent chooser; `171-260` — custom accent picker built imperatively with `EditText`/`ColorWheelView`.
- `ui/common/util/PopupMenus.java:28-44, 50-102` — toolbar overflow/popup helpers; `Haptics.java`, `KeyboardUtil.java`, `AppFont.java`, `ViewPagers.java`, `ResponsiveButtonBar.java` — other shared utilities.
- Static pattern counts (all Java under `app/src/main/java`, read-only scans): `MaterialAlertDialogBuilder` in **120 files / 553 uses**; `TextInputLayout` in **41 files / 256 uses**; `MaterialCheckBox` in **20 files / 86 uses**; `MaterialAutoCompleteTextView` in **14 files / 74 uses**; `MaterialToolbar` in **31 files / 71 uses**. Legacy patterns still present: `new EditText(` **46 files / 100 uses**, `new CheckBox(` **19 files / 34 uses**, platform `Spinner` imported in **10 files** (constructions listed below), `Toast.makeText` **41 files / 116 uses** vs `Snackbar.make` **8 files / 11 uses**, `PopupWindow`/`PopupMenu` **25 files / 56 uses**. Layout scans: `TextInputLayout` in 47 files, `TextInputEditText` in 38, `MaterialCheckBox` in 28, but platform `<CheckBox` in 4, `<EditText` in 6, `<Spinner` in 2, and literal color attributes in 12 files / 24 occurrences.

### 2.5 Existing tests and precedent (reuse, do not duplicate)

- `docs/SYMBOL_CONFIGURATION_MATERIAL3.md:7-16` — previous bounded migration: switches, sliders, dropdowns, outlined fields, checkboxes, dialogs and buttons; `18-32` — recorded checks/commands.
- `app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/editor/symbols/SymbolConfigurationMaterialTest.java:37-90` — light/dark widget assertions (`MaterialSwitch`, `Slider`, `MaterialAutoCompleteTextView`, `TextInputLayout.BOX_BACKGROUND_OUTLINE`, absence of framework `Switch`/`SeekBar`/`Spinner`); `44-48` asserts the isolated `.editorregression` package.
- `app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/common/theme/ThemePackPaletteLifecycleTest.java:36-48, 71-82` — API 30+ (`@SdkSuppress(minSdkVersion = 30)`) real-activity palette lifecycle: user accent vs pack palette precedence, one loader per activity, palette clearing; asserts `.editorregression` package in `setUp()`.
- `app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/common/theme/ThemeEditorDialogInstrumentedTest.java` — icon-variant toggling, transparent-color draft and accessibility-window dialog coverage.
- `app/src/androidTest/java/modder/hub/dexeditor/ui/FloatingMenuRowThemeInstrumentedTest.java:103-154` — actual rendering tests: app-selected Dark beats a light OS, System follows OS light/dark, with sampled row luminance and icon/title contrast assertions.
- Other related suites: `SymbolDrawerIntegrationTest.java`, `ui/main/FileIconThemeCorrectnessTest.java`, `ui/main/BottomBarSelectionStabilityTest.java`, `plugins/themes/LocalThemesIntegrationTest.java`, `plugins/ipc/PluginThemeEditorInstrumentedTest.java`.
- JVM source/style guards also exist: `app/src/test/java/modder/hub/dexeditor/ui/TextActionWindowThemeTest.java:71-97` intentionally requires monochrome vector paths to use `@android:color/white` **so runtime tint works**, and asserts source-level style choices for `TextActionWindow`; `FloatingMenuRowThemeTest.java` similarly asserts source strings/styles. These guards catch regressions but **do not prove rendered appearance**; keep them, and validate appearance separately with targeted behavioral/rendering checks rather than writing tests that merely mirror implementation details.

---

## 3. Verified inconsistency findings (static evidence)

These are concrete code/resource observations. Whether each is *visibly* wrong in a given theme is marked in section 4.

| # | Area | Evidence | Observation | Intended direction | Phase |
|---|---|---|---|---|---|
| F1 | Dialog text inputs | `modder/hub/dexeditor/activity/DexEditorActivity.java:2845, 2885, 2990-3003`; `modder/hub/dexeditor/fragment/SearchFragment.java:425-438`; `feature/dex/DexTools.java:993-999, 1074`; `feature/arm64/Arm64DisassemblerActivity.java:536, 655, 718, 899, 1847`; `feature/webpreview/ui/WebPreviewUiHelper.java:151` | `new EditText(...)` inserted into `MaterialAlertDialogBuilder` dialogs; no outlined `TextInputLayout`, label or helper/error slot | Shared outlined field factory | 1, 4 |
| F2 | Dialog checkboxes | `DexEditorActivity.java:2925-2929`; `DexTools.java:999`; `feature/dumper/PartitionDumperDialog.java:640` remain valid raw-constructor findings. **Audit false-positive:** `UiButtons.java:237` local `CheckBox` type was inferred to mean a platform checkbox; its row layout `aapt2_dropdown_item.xml:12` was already `MaterialCheckBox` (git diff confirms XML unchanged) | No production checkbox migration was accomplished in `UiButtons`; only the local Java type was aligned to `MaterialCheckBox`, preserving adapter/public structure. Remaining per-screen raw `new CheckBox(...)` findings stay pending | Shared `MpFields.checkBox(...)` factory; per-screen migration later | 1, 4 |
| F3 | Selection menus | `feature/files/SplitDialog.java:110, 128, 158`; `feature/sqlite/SqliteViewerActivity.java:139`; `feature/system/LogcatActivity.java:189`; `feature/system/SetEditActivity.java:663`; `feature/system/StorageManagerActivity.java:231`; `feature/arm64/Arm64DisassemblerActivity.java:4579-4651`; `ui/main/CommandHelper.java:270` | Platform `Spinner` for enum/unit/encoding choices; the previously fixed symbol settings now use exposed dropdowns (`SymbolConfigurationMaterialTest.java:73, 76`), so the app has two selection languages | Exposed-dropdown select field with same API shape as text field | 1, 4 |
| F4 | Hard-coded light/dark branches in Java | `feature/ftp/ProfileHelper.java` (removed style-id override; layout `res/layout/dropdownitem.xml:10` already had `?attr/colorOnSurface`); `ui/main/FileIconSpec.java:123` (**deferred**) | **ProfileHelper fixed:** the redundant `theme == Theme_MyApp_Light ? Color.BLACK : Color.WHITE` override was removed so the themed dropdown attr wins for packs/accents/dynamic colors. **FileIconSpec deferred:** that branch returns a distinct gray `FILE` artwork spec for light themes; replacing it would change icon/type-pack color contracts and needs runtime review | Resolve `?attr/colorOnSurface` / Material roles via existing `ThemeRegistry` resolvers | 1 (partial), 4 |
| F5 | Accent-colored labels | Original `ui/common/util/ThemeDialogs.java:139-157` used `text.setTextColor(history.get(h))` | **Fixed in continuation:** history labels resolve `colorOnSurface`; user colors appear as separate outlined swatches, cleared on recycled plain rows | Wider palette/visual matrix remains open | 1, 2 |
| F6 | Literal colors in styles/layouts | `values/styles.xml:163-258` (accent presets); `res/layout/activity_app_ops_detail.xml:455, 465`; `res/layout/item_app_ops_app.xml:77-93`; `res/layout/dialog_jump_to_line.xml:16`; `res/layout/layout_activity_info.xml:21, 69, 80, 98, 109`; `res/layout/activity_media_player.xml:75, 94`; intentionally white vectors guarded by `app/src/test/java/modder/hub/dexeditor/ui/TextActionWindowThemeTest.java:71-97`. Note: `values/styles.xml:147-162` (`HexKey`) has a **stale comment** claiming fixed gray/white, but items `157-158` already use `?attr/colorOnSurface` and `?attr/selectableItemBackgroundBorderless` — not a literal-color defect | Literal hex fills/text survive in themed screens; some are **intentional** semantic colors (error/warning) or white vector masks that must stay white for runtime tinting — triage case by case, never blanket-remove literals | Semantic color tokens (`colorError`, `colorOnSurfaceVariant`, surface containers) only where the color is theme-dependent; preserve intentional white masks; optionally correct the stale `HexKey` comment | 1, 4 |
| F7 | Dialog infrastructure split | `values/styles.xml:90-92` (`inspectorDialogTheme` → `AppCompat.Dialog`) alongside `105-125` MP overlays; original `ThemeDialogs` mixed raw/shared builders; `DialogUtil.java:61-179` mutates `ButtonBarLayout` after show | **ThemeDialogs unified in continuation:** `BaseDialog` + `DialogUtil` and builder-context content. Other construction paths/custom layouts remain for later review | Reuse existing shared construction and overlays | 2 |
| F8 | Feedback inconsistency | 116 `Toast.makeText` uses vs 11 `Snackbar.make`; e.g. `feature/webpreview/ui/WebPreviewStudioActivity.java:104, 215, 283-296, 338`, `io/github/ratul/topactivity/extensions/ActivityExtensions.java:88`, `io/github/codehasan/colorpicker/extensions/Extensions.java:59-64` (already anchors Snackbar to bottom bar) | No shared rule for where transient messages appear relative to bottom nav / IME | `MpFeedback` helper: Snackbar when a bottom bar or keyboard is present, Toast otherwise | 2, 4 |
| F9 | Custom popups | 25 files use `PopupWindow`/`PopupMenu`; `ui/common/util/PopupMenus.java:33-44` still uses reflection to force icons | Popup surfaces are not guaranteed to use theme attrs; reflection helper is already centralized | Themed popup factory wrapping existing helper; no behavior change to long-press hooks | 2 |
| F10 | Manifest theme placeholders | `AndroidManifest.xml:189-624` declare `Theme.Material3.DayNight.NoActionBar` on many activities while `BaseActivity.java:38-47` applies the saved theme before `super.onCreate()` | Two sources of theme truth during activity start; possible launch flash/mismatch | Verify at runtime first; if visible, standardize manifest placeholder to one app theme without changing `BaseActivity` pipeline | 4 (runtime-gated) |

---

## 4. Areas requiring runtime review (not verified this turn)

Static evidence cannot answer these; they need device/emulator checks before or during migration:

1. Whether F10 produces a visible light/dark flash in system/light/dark/black themes, with theme packs, and on cold vs warm start.
2. Contrast of accent-colored text (F5), literal colors (F6) and theme-pack palettes in light, dark, **pure black**, and dynamic-color modes; also with large system font scaling.
3. Which remaining platform `Spinner`/`CheckBox`/`EditText` instances are on first-party user-facing screens versus vendored/internal/dex-editor code (`modder/hub/...`, `zero-symbol-input-view*`); migration order depends on this.
4. Whether `Toast` vs `Snackbar` messages are obscured by the bottom bar, IME or dialogs on small screens and landscape/tablets (F8).
5. API 23/26/27 vs API 30/31+ behavior: legacy nav-bar workaround, `ThemePackPalette` loader availability and `DynamicColors` fallback (documented in `ThemeRegistry.java:517-575`).
6. RTL/locale changes and theme-change recreation for editors with unsaved state (`BaseActivity.onThemeChanged` overrides) when restyling their chrome.
7. Floating menu rows, theme-editor dialog windows and plugin-supplied themes (`FloatingMenuRowThemeInstrumentedTest`, `ThemeEditorDialogInstrumentedTest`, `PluginThemeEditorInstrumentedTest`) — preserve their hooks.

---

## 5. Target design: component foundations

All new code goes under `app/src/main/java/io/github/abdurazaaqmohammed/ui/common/components/` (new package) and/or `res/layout/` templates. Names are proposals; implementation can adjust as long as one owner per concern remains.

### 5.1 Theme color resolution (reuse first)

- **Do not create a competing color policy.** `ThemeRegistry` already exposes `packColor()` / `packColorOrNull()` (`616-624`), `elevatedSurfaceColor(Context)` (`891-900`), `onSurfaceColor(Context, int)` with contrast fallback (`902-910`), and `tintMenuIcons(...)` (`923-929`). New controls must call these and `MaterialColors.getColor(...)` / `?attr` on the **calling Activity/view Context** for any additional tokens (`colorOutline`, `colorError`, etc.).
- `MpThemeColors` is only a **provisional thin facade if repeated call sites justify it**; it must delegate to the existing resolvers and preserve their night/day fallbacks, contrast fallback and theme-pack precedence — not reimplement them. **Not added in this milestone:** `MpFields` and `SettingsPageScaffold` call `ThemeRegistry`/`MaterialColors` directly.
- This replaces style-id checks (F4) and arbitrary swatch-as-text (F5) without changing the palette; theme packs and plugin overlays keep precedence because resolution reads the already-applied theme (see `ThemeRegistry.applySaved/applyAccent`, `ThemePackPalette`).

### 5.2 Input, selection and check controls

- **Implemented:** `app/src/main/java/io/github/abdurazaaqmohammed/ui/common/components/MpFields.java` provides the factories below and takes a themed `Context` from the caller (dialog content uses `builder.getContext()`).
- Programmatic controls bypass `AppFont`'s inflater `Factory2`, so they call the new `AppFont.applyTo(TextView)` helper, which reuses `AppFont.typeface(context)` and preserves bold/italic — no new font policy. The scaffold's section/label/support TextViews and the gallery state view do the same.
- `MpFields` factory (composition):
  - `outlinedText(context, label, hint, ...)` → `TextInputLayout` + `TextInputEditText`, outlined box, helper/error text, single/multi-line variants, IME options.
  - `exposedSelect(context, label, entries, selected, onSelected)` → `TextInputLayout` + `MaterialAutoCompleteTextView` with `setSimpleItems`/adapter, select-only input, same visual metrics as text fields.
  - `checkbox(context, label, checked, onChanged)` and `switchControl(...)` → `MaterialCheckBox` / `MaterialSwitch` with themed label and 48dp touch target.
  - `integerSlider(context, min, max, value, onChanged)` → `Slider` with step size 1, mirroring the verified settings pattern.
- Reuse `UiButtons.create(...)` and `res/layout/view_button_*.xml` for actions; add `res/layout/view_field_*.xml` templates rather than building widgets with Java dp math where practical.
- Keep `UiButtons.createMultiChoicePanel` behavior but swap its row checkbox to the Material factory.

### 5.3 Alerts and dialogs

- **Milestone decision:** no `MpDialogs` wrapper API was added. The gallery uses `BaseDialog.builder(...)` + `DialogUtil.showHorizontal(...)` directly for confirm/input/single/multi-choice samples, satisfying the reference page without speculative abstraction. The factory list below remains a later option if several screens need it.
- Extend `BaseDialog` (or add `MpDialogs` alongside it) with **factory methods**, not subclasses:
  - `confirm(...)`, `input(...)`, `singleChoice(...)`, `multiChoice(...)`, `customView(...)`, `progress(...)`.
  - Every method returns/configures `MaterialAlertDialogBuilder`, applies `ThemeOverlay.MPManager.*` through the theme, and routes `show()` through `DialogUtil.showHorizontal(...)` where action buttons are used.
  - Custom views come from XML templates, but `BaseDialog.inflate(context, layout)` only uses the Context passed to it. Pass `builder.getContext()` (or the builder's themed ContextWrapper) to `BaseDialog.inflate(...)`, layout inflation and any widget factory creation so the dialog's `ThemeOverlay.MPManager.*` is inherited — never a raw Activity or application Context. This fixes F1/F2/F7 incrementally.
- `ProgressManager`, `AlertProgress`, `AlertCircularProgress` stay as engines; restyle their views through the same factory rather than rewriting progress logic.

### 5.4 Popups and transient feedback

- **Implemented through the existing helper:** `PopupMenus.show(anchor, populate, onItemClick)` constructs an AppCompat popup using the anchor's applied context plus the existing `AppTheme.PopupOverlay`, tints populated icons through `ThemeRegistry.tintMenuIcons`, and returns the shown popup for dismissal/drag APIs. The gallery consumes it. No separate `MpPopups` or color facade was added; existing toolbar long-press hooks remain in `PopupMenus`. The legacy platform `forceShowIcons` helper now uses the public API on API 29+, retaining reflection below 29. See §8.12.
- **Implemented:** `MpFeedback.show(activity, message, bottomBarAnchor)` shows a short Snackbar above an explicitly supplied visible footer, an unanchored Snackbar when a real IME occupies screen space, or a short Toast otherwise. The gallery is the first consumer (§8.13); `ActivityExtensions.showMessage` adopts the simple resource-message path (§8.14). Existing shared utilities with action, diagnostics and dismissal contracts need separate behavior-preserving adoption. The host activity continues to own system-bar/IME insets.

### 5.5 Foundational page structure (composition)

- **Implemented:** `app/src/main/java/io/github/abdurazaaqmohammed/ui/common/components/SettingsPageScaffold.java`. It binds into an existing activity content view from `onCreate()` after `BaseActivity` applied the theme/font/insets; no new Activity base class was introduced. It is reached via `SettingsPageScaffold.bind(this, title)`.
- `SettingsPageScaffold` — a helper that binds into an existing activity/fragment content view:
  - `MaterialToolbar` header with standard navigation/actions.
  - Scroll container with consistent 16dp gutters.
  - Section header + row template (leading icon, label, supporting text, trailing control from 5.2).
  - Sticky/footer action bar via `UiButtons.createResponsiveBar(...)`, using `ResponsiveButtonBar` for small screens.
- `FormPageScaffold` composes `SettingsPageScaffold` for edit forms, adding field spacing, validation focus/reveal, up-navigation and responsive Save/Cancel actions. Its debug-only `FormReferenceActivity` is reachable through the gallery toolbar overflow; see §8.10 for evidence. `ListPageScaffold` uses the same package-private `PageFrame` as the settings scaffold for toolbar/body/footer structure, with a dedicated `RecyclerView`, themed selectable rows, an empty state, optional detail header, footer actions and explicit scroll restoration. Its debug-only `ListReferenceActivity` is reachable through **Open list reference** in the gallery toolbar overflow; see §8.11.
- **No new base Activity class is required.** Screens keep extending `BaseActivity`; they call `SettingsPageScaffold.bind(this, container)` (or equivalent). A thin base class is only acceptable if a future audit shows a majority of screens sharing lifecycle code not already in `BaseActivity`.
- Publish one **reference screen** per scaffold (settings, form, list) and use it as the conformance example; the already-migrated symbol configuration screens are the precedent.
- The **early component gallery** in 5.6 is the first required consumer of `SettingsPageScaffold`; it is the review target before any mass screen migration.

### 5.6 Early component gallery / reference page (implemented, debug-only)

- **Implemented:** `app/src/debug/java/io/github/abdurazaaqmohammed/ui/common/components/gallery/ComponentGalleryActivity.java`, declared only in `app/src/debug/AndroidManifest.xml` with `android:exported="true"` and no launcher icon. It uses in-memory/dummy state only and writes no production settings.
- Launch from adb (replace the package with the active debug application id; with `-PeditorRegressionBuild` it ends in `.editorregression`):
```
adb shell am start -n io.github.abdurazaaqmohammed.MPManager.editorregression/io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity
```
  Without the isolation property the component is `io.github.abdurazaaqmohammed.MPManager/io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity`.
- Assemble, inside the shared page structure from 5.5 (`MaterialToolbar` header, scrollable sections, 16dp gutters, row template, footer action bar):
  - **Text inputs:** outlined field with label/hint, helper text, error state, disabled state, single-line and multi-line variants.
  - **Selection controls:** exposed dropdown (single select), select-only dropdown with long labels, and a choice row using `MaterialAutoCompleteTextView`; no platform `Spinner`.
  - **Check controls:** `MaterialCheckBox` (checked/unchecked/disabled) and `MaterialSwitch` (on/off/disabled).
  - **Supporting controls:** integer `Slider` with step 1, `UiButtons` primary/tonal/outlined/text variants, icon button, and themed divider/badge.
  - **Common states:** default, focused, filled, error, disabled, long-text/truncation, and large-font scaling; each row shows both the control and its label so contrast can be judged.
  - **Overlay samples:** buttons that open a confirm dialog, input dialog, single/multi-choice dialog, progress dialog, popup menu and Snackbar, so dialogs/popups can be reviewed in the same page context.
- The gallery is the **review gate** for the component layer: review it in system/light/dark/black, with a user accent and an active theme pack, plus RTL and 1.3× font scale, before Wave B begins. Findings are fixed in the factories/scaffold once, not per screen.
- **Milestone evidence:** `ComponentGalleryInstrumentedTest.captureGalleryScreenshotsInLightDarkAndBlack()` writes six PNGs into `context.getExternalFilesDir(null)`: `component_gallery_light.png`, `component_gallery_light_bottom.png`, `component_gallery_dark.png`, `component_gallery_dark_bottom.png`, `component_gallery_black.png`, `component_gallery_black_bottom.png` (`_bottom` follows `ScrollView.fullScroll(FOCUS_DOWN)` so checkboxes/switch/slider are visible). Pull from `/sdcard/Android/data/io.github.abdurazaaqmohammed.MPManager.editorregression/files/`. Parent runs the capture/build; no screenshots were generated by this writer.
- API 36 portrait review now covers system, accents, local theme packs, RTL and 1.3× font scale (§8.5). Older APIs, additional form factors and remaining overlay/accessibility states still need review (§8.3).
- Continuation adds the missing multiline/helper/disabled text, disabled switch, icon action, badge, divider and progress-dialog samples. `ComponentGalleryMatrixInstrumentedTest` captures overlapping scroll pages (rather than top/bottom alone), input dialogs and progress dialogs across system light/dark, RTL at 1.3×, preset/custom accents and palette/colorless local packs. Its debug-only activity configuration fixture scopes font scale and RTL to the gallery; real System-mode checks temporarily toggle OS night mode and restore the original mode afterward. Settled results are recorded in §8.5.

---

## 6. Adoption strategy for a large app

- **Rule:** one screen or one shared helper per change; never a repo-wide widget sweep. Keep IDs/strings/preference keys stable so tests and user data survive.
- **Review gate:** build and review the early component gallery (5.6) before Wave B; no mass screen migration until its light/dark/black/accent/theme-pack and accessibility states are accepted.
- **Wave A — shared infrastructure (highest leverage):** reuse/extend existing `ThemeRegistry` resolvers (thin facade only if justified), field/control factories, dialog factory, popup/feedback helpers; risk-based behavior/accessibility/state checks rather than construction-mirroring unit tests.
- **Wave B — settings surfaces:** `MainSettingsActivity`, `EditorSettingsActivity`, `modder/hub/dexeditor/activity/SettingsActivity.java`, `io/github/ratul/topactivity/ui/SettingsActivity.java` / `SettingsFragment.java`; reuse the symbol settings pattern.
- **Wave C — file-management dialogs:** `SplitDialog`, `CommandHelper`, rename/copy prompts, `FileIconSpec` / `ProfileHelper` color branches.
- **Wave D — tools:** `LogcatActivity`, `SetEditActivity`, `StorageManagerActivity`, `SqliteViewerActivity`, `PartitionDumperDialog`.
- **Wave E — APK/dex/editor chrome:** `DexEditorActivity`, `SearchFragment`, `DexTools`, `TranslationModeActivity`, editor settings; only after state-restoration tests, because these activities override `onThemeChanged()`.
- **Wave F — web preview and remaining areas:** `WebPreviewUiHelper`, `WebPreviewStudioActivity`, `ProjectFileExplorer`.
- **Deferred / guarded:** vendored and upstream-derived trees (`modder/hub/dexeditor/views`, `zero-symbol-input-view`, `zero-symbol-input-view-v2`, plugin SDK samples) — touch only where first-party chrome wraps them, and keep their contracts.
- After each wave: update this file's checkboxes, record evidence (screens/commits) and run the wave's validation slice.

---

## 7. Phased task list and progress

Legend: `[x]` = genuinely completed audit/planning work; `[ ]` = pending implementation/verification. Nothing implementation-related is pre-marked complete.

### Phase 0 — Audit and plan (this turn)

- [x] Map build variants, theme resources, night/API qualifiers and manifest theme declarations (`app/build.gradle`, `res/values*/styles.xml`, `AndroidManifest.xml`, `splash.xml`).
- [x] Trace runtime theme/application pipeline (`ThemeRegistry`, `BaseActivity`, `ThemePackPalette`, `BuiltInThemes`, `AccentOverlays`, `ThemePlugin`).
- [x] Inventory existing shared UI foundations (`BaseDialog`, `DialogUtil`, `UiButtons`, `ThemeDialogs`, `PopupMenus`, `ResponsiveButtonBar`, `AppFont`).
- [x] Collect representative static evidence for inconsistent widgets, colors, dialogs, popups and feedback (section 3).
- [x] Inventory existing light/dark, palette-lifecycle, theme-editor and floating-menu instrumented coverage to reuse (section 2.5).
- [x] Write this single plan/progress file in `docs/`; no source/resource files changed.
- [ ] Complete runtime review of section 4 questions (partial API 36 gallery coverage in §8.4–8.6).

### Phase 1 — Theme tokens and control factories

- [x] Reuse `ThemeRegistry` color resolvers directly; **no `MpThemeColors` facade added** (would duplicate existing policy).
- [x] Add `MpFields` outlined text / exposed select / checkbox / switch / integer slider factories using two small XML templates (`res/layout/view_field_outlined.xml`, `res/layout/view_field_exposed_select.xml`) so Material 3 outlined padding/styles are inherited; dropdown rows still reuse `res/layout/dropdownitem.xml`.
- [x] Apply the existing app font to programmatic controls via `AppFont.applyTo(TextView)`, preserving bold/italic; no new font policy.
- [x] Align `UiButtons` multi-choice local type to `MaterialCheckBox`; the row layout (`aapt2_dropdown_item.xml:12`) already used `MaterialCheckBox`, and adapter/public structure is unchanged.
- [x] Remove the redundant theme-id text-color override in `ProfileHelper`; `dropdownitem.xml:10` already supplies `?attr/colorOnSurface`.
- [ ] `FileIconSpec.java:123` **deferred**: the light-theme gray `FILE` spec is an icon/type-pack color contract; changing it by guesswork would risk pack behavior. Needs runtime review.
- [ ] F6 literal-color triage remains pending (semantic colors and white vector masks stay as-is).

### Phase 2 — Dialog, popup and feedback foundations

- [x] Gallery dialog samples use `BaseDialog.builder(...)` + `DialogUtil.showHorizontal(...)`; custom input content is created with `builder.getContext()`. Focused test covers themed custom content.
- [x] Gallery popup uses shared `PopupMenus.show(...)` with the existing popup overlay and icon tint policy (§8.12); gallery feedback uses `MpFeedback` (§8.13).
- [ ] `MpDialogs` / `MpPopups` wrapper APIs **not added** — deliberately deferred until more screens need them.
- [x] Add the narrow `MpFeedback` entry point with explicit footer anchoring, real-IME Snackbar routing and Toast fallback; adopt in the gallery and the simple `ActivityExtensions.showMessage` utility (§8.13–8.14). Utilities with actions, diagnostics or custom dismissal remain pending.
- [x] Fix `ThemeDialogs` accent swatch text contrast (F5) and consolidate its raw builders (F7): themed on-surface hex labels, separate outlined swatches, recycled-row reset, `BaseDialog` + `DialogUtil`, and builder-context custom content with an `MpFields` hex field. Focused runtime validation is recorded below.
- [x] Enforce 48dp minimum dialog action dimensions through `DialogUtil`, including responsive row/stack width calculations; keep existing themed visual insets and callbacks (§8.7).
- [ ] Broader dialog/popup accessibility and state checks in light/dark/black remain pending.
- [x] Verify shared popup text/surface contrast, row sizing, unclipped labels, stable selection IDs and selection/Back dismissal on API 36 in light/dark/black at RTL/1.3× fonts (§8.12).

### Phase 3 — Foundational page scaffolds + early gallery

- [x] Build `SettingsPageScaffold` (toolbar, scrollable sections, rows, `UiButtons` action bar) and bind from `BaseActivity.onCreate()` via `SettingsPageScaffold.bind(this, title)`; no competing Activity hierarchy.
- [x] Assemble the debug-only `ComponentGalleryActivity` as the scaffold's first consumer: inputs, error state, exposed select, checkboxes/switch (including disabled), integer slider, long labels, action variants and dialog/popup/Snackbar samples; dummy in-memory state only.
- [x] Add `ComponentGalleryInstrumentedTest` covering real popup selection (displayed popup `ListView.performItemClick`, API 29+ window inspection), validation/focus via `TextInputLayout.getEditText()`, actual `Activity.recreate()` state survival via `ActivityMonitor`, themed dialog content, single-choice Apply/Cancel staging, and six top/bottom screenshots in light/dark/black. Device-discovered fixes are recorded in §8.4.
- [x] Expand gallery samples and add `ComponentGalleryMatrixInstrumentedTest` for system, accent, local theme-pack, RTL and 1.3× review, including overlapping scroll-page and dialog captures. Matrix checks cover contrast, touch targets, label clipping and palette precedence; execution/review evidence is recorded in §8.5.
- [x] Review API 36 portrait gallery captures across system light/dark, light/dark/black with RTL and 1.3× fonts, preset/custom accents and local palette/colorless packs; 60 settled captures reviewed (§8.5).
- [x] Extend API 36 review to real landscape windows, confirm/single/multi-choice overlays, keyboard check-control activation and popup action feedback (§8.6).
- [x] Add minimum-SDK-safe locale review fixture and review API 23 light/dark/black with RTL, 1.3× fonts, custom input dialogs and recreation (§8.7).
- [x] Review API 36 tablet-size portrait/landscape gallery and choice overlays using a real display-size override (§8.8); this establishes layout sizing, not physical tablet hardware behavior.
- [x] Anchor gallery feedback above sticky actions and check real IME geometry, action visibility and draft preservation on API 36 phone/tablet-size displays in light/dark/black with RTL/large fonts (§8.8).
- [x] Preserve control names and field label associations in scaffold rows, give field instances unique IDs, and remove the noninteractive badge's keyboard focus stop (§8.9).
- [x] Verify API 36 keyboard Tab reachability, checkbox/switch Space activation, dropdown Enter/arrow selection and accessibility-node semantics in light/dark/black with RTL and 1.3× fonts (§8.9); TalkBack acceptance remains pending.
- [ ] Complete the broader gallery gate: remaining older-API combinations, remaining popup/feedback/choice/focus states and accessibility navigation. API 23 built-in RTL/large-font review is recorded in §8.7 and API 36 tablet-size review in §8.8; production RTL opt-in remains a separate decision (§8.5).
- [x] Build `FormPageScaffold` and publish its debug reference form, with validation, Save/Cancel results and explicit draft restoration (§8.10).
- [x] Build `ListPageScaffold` and publish its debug reference screen with selection/detail, empty/content states and explicit item/selection/scroll restoration (§8.11).

### Phase 4 — Incremental migration waves (gated on gallery review)

- [ ] Gate: do not start Wave B until the gallery review above is accepted.
- [ ] Wave A: partial — `UiButtons` and `ProfileHelper` adoptions done; remaining common utilities pending.
- [ ] Wave B: settings screens.
- [ ] Wave C: file-management dialogs and color branches (`FileIconSpec` decision included here).
- [ ] Wave D: tools.
- [ ] Wave E: dex/editor chrome (state-sensitive; requires restoration checks).
- [ ] Wave F: web preview and remaining first-party screens.
- [ ] Runtime-gate F10: decide on manifest placeholder themes only after visual verification.
- [ ] Re-run section 4 matrix after each wave; update findings/progress here.

### Phase 5 — Validation and documentation

- [x] Lite-flavor app + instrumentation compilation executed successfully during continuation (§8.4); focused device results recorded there. Full builds remain for broader milestones (§8.2).
- [x] Instrumented test writes six PNGs (light/dark/black × top/bottom) to the isolated app's external files dir.
- [x] Pull and visually review the API 36 matrix captures, including accent/theme-pack/RTL/font-scale cases (§8.5); broader review remains open above.
- [ ] Final review of later migrations: no new framework widgets in migrated screens, no theme-id color branches, no settings/ID/JSON changes.

---

## 8. Validation strategy

### 8.1 Original milestone writer checks

- Writer-local checks (this milestone): source/file reads, PowerShell XML parse of `app/src/debug/AndroidManifest.xml` and both new field templates (passed), brace/parenthesis delimiter balance across all changed Java files (all balanced), stale-claim grep of this plan (none), and `javap` inspection of cached Material 1.12 / AppCompat classes confirming the constructors, `getEditText()`/`getEndIconDrawable()`/`END_ICON_DROPDOWN_MENU`, `getContext()`/`setItems`/`setView` signatures used (passed).
- **No Gradle build, unit test, instrumented test, device run or lint was executed by the original milestone writer.** Later continuation checks are recorded in §8.4.

### 8.2 Verification commands

From repository root in this **Windows PowerShell workspace** use `.\gradlew.bat`. Lite flavor is the default verification target; flavors are verified at `app/build.gradle:55-66` and `-PeditorRegressionBuild` at `41-43`.

```powershell
.\gradlew.bat :app:compileLiteDebugJavaWithJavac

# Isolated instrumented build; required for tests that assert the .editorregression package
# (No unrelated JVM source-guard test is needed for this milestone; TextActionWindow is unchanged.)
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild

# Connected instrumentation filtering uses an Android runner argument, NOT Gradle JVM --tests
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.editor.symbols.SymbolConfigurationMaterialTest"
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.common.theme.ThemePackPaletteLifecycleTest"
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.common.theme.ThemeEditorDialogInstrumentedTest"
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=modder.hub.dexeditor.ui.FloatingMenuRowThemeInstrumentedTest"

# New milestone test (selection callback, validation/focus, state restore,
# themed dialog content, light/dark/black screenshots):
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryInstrumentedTest"

# Extended gallery review matrix (API 30+):
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryMatrixInstrumentedTest"

# Real IME and sticky-action feedback bounds (API 30+):
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryFeedbackInstrumentedTest"

# Keyboard traversal/activation and accessibility-node semantics (API 30+):
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryAccessibilityInstrumentedTest"

# Form reference: validation, Save/Cancel, draft recreation and themed layout:
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.common.components.FormPageScaffoldInstrumentedTest"

# List reference: selection/detail, empty state, recreation and themed layout:
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffoldInstrumentedTest"

# Shared anchored popup: rendered contrast, selection and Back dismissal (API 29+):
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryPopupInstrumentedTest"
```

- `--tests` above applies to the **JVM unit-test task only**. `connected*AndroidTest` must be filtered with `-Pandroid.testInstrumentationRunnerArguments.class="fully.qualified.TestClass"`.
- These lines are **example targets, not a checklist**: choose the tests affected by the current wave and run only those; do not run every line each wave.
- Full-flavor builds are for broader milestones or full-specific changes, not every wave:
```powershell
.\gradlew.bat :app:testFullDebugUnitTest
.\gradlew.bat :app:assembleFullDebug :app:assembleFullDebugAndroidTest -PeditorRegressionBuild
```
- Instrumented tests that assert `.editorregression` (`SymbolConfigurationMaterialTest.java:46`, `ThemePackPaletteLifecycleTest.java:74-75`, and the new gallery test) **must** be run with `-PeditorRegressionBuild`; never install that build over the user's release/data. Connected tasks require a connected device/emulator.
- If Gradle's connected task uninstalls the test APK before screenshots are pulled, run the already-built APKs directly instead (adjust paths to the actual `liteDebug` outputs):
```powershell
adb install -r <app-lite-debug.apk>
adb install -r <app-lite-debug-androidTest.apk>
adb shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/io.github.abdurazaaqmohammed.MPManager.editorregression/files/component_gallery_light.png .
adb pull /sdcard/Android/data/io.github.abdurazaaqmohammed.MPManager.editorregression/files/component_gallery_dark.png .
adb pull /sdcard/Android/data/io.github.abdurazaaqmohammed.MPManager.editorregression/files/component_gallery_black.png .
adb pull /sdcard/Android/data/io.github.abdurazaaqmohammed.MPManager.editorregression/files/component_gallery_light_bottom.png .
adb pull /sdcard/Android/data/io.github.abdurazaaqmohammed.MPManager.editorregression/files/component_gallery_dark_bottom.png .
adb pull /sdcard/Android/data/io.github.abdurazaaqmohammed.MPManager.editorregression/files/component_gallery_black_bottom.png .
```
- Add new per-wave tests next to the suites above; prefer risk-based view-hierarchy/behavior assertions (Material widget class, `TextInputLayout.BOX_BACKGROUND_OUTLINE`, absence of framework `Spinner`/`CheckBox` **in targeted screens where no intentional exception applies**, attr-resolved colors and accessible labels) over brittle pixel checks or factory-construction assertions. Keep existing source-assertion guards (`TextActionWindowThemeTest`, `FloatingMenuRowThemeTest`) but do **not** add tests that merely mirror implementation strings/styles; verify the rendered result with targeted behavioral/rendering checks (section 8.3) instead.
- `.\gradlew.bat :app:lintLiteDebug` is optional advisory only: `app/build.gradle:9-14` sets `abortOnError = false` and disables release/lint-dependency checks.

### 8.3 Manual/device matrix

- Themes: system, light, dark, black, user accent (preset + custom), theme pack with palette, colorless theme pack, dynamic colors where available.
- API levels: 23/26/27 (legacy nav bar / preset accent fallback), 30 (palette loader), 31+ (DynamicColors fallback), current target.
- Display: font scale 1.0 and 1.3+, RTL locale, portrait/landscape, small phone and tablet; bottom bar + IME visible.
- Gallery gate (before Wave B): every documented state (default, focused, filled, error, disabled, long text) is legible in the theme matrix; overlay samples open and behave according to their own cancelability/validation/progress rules; findings are fixed in the shared factories/scaffold and the gallery is re-reviewed.
- Screens per wave: migrated screen opens; dialogs/popups honor their **existing** semantics (a validation dialog may block dismissal; a progress/non-cancelable operation must not be cancelled by back/outside tap); no state loss on theme change; background task/progress dialogs still resume.
- Acceptance: no **new** framework input/select/check widgets in migrated first-party screens, except documented intentional exceptions (vendored widgets, platform widgets with no suitable Material equivalent, guarded white vector masks); text and icons readable in every theme; controls have accessible labels, work with focus/keyboard navigation and meet ~48dp minimum touch targets; no regression in settings persistence, editor state or plugin/theme-pack behavior.

---

### 8.4 ThemeDialogs continuation (2026-12-06)

- Bounded Wave A adoption: `ThemeDialogs` uses `colorOnSurface` labels and separate 24dp outlined history swatches; its adapter clears swatches on recycled non-history rows. Existing single-choice checked semantics, labels, preference keys and callbacks remain. All three dialogs use `BaseDialog` / `DialogUtil`; custom picker views use the builder context, an outlined `MpFields` hex input and relative preview spacing.
- Added `ThemeDialogsInstrumentedTest` (API 29+ window inspection): light/dark/black label roles, swatch recycling, checked selection, history/selection Cancel persistence, and actual custom-picker entry/draft cancellation. Runs only in the isolated regression package and restores preferences.
- First compile: `:app:compileLiteDebugJavaWithJavac :app:compileLiteDebugAndroidTestJavaWithJavac -PeditorRegressionBuild --console=plain`, exit 0. Fixed an undeclared gallery-test dialog local discovered before compilation. Log: `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-compile.log`.
- Device execution exposed and repaired the existing dropdown filter crash (attempt to clear the fixed-size array adapter). Filtering now only notifies because all entries always remain available. Gallery recreation also exposed duplicate XML editor IDs interfering with explicit restoration; gallery field subtrees now use the gallery's explicit state owner. Popup tests use API 29+ window inspection to select displayed popup rows instead of assuming `performCompletion()` controls Material's popup. These two popup-dependent methods are skipped below API 29; other gallery coverage remains available.
- Initial connected runs failed (exit 1): first on the adapter crash, then popup/restoration assertions; the second also lost the emulator when its launch shell timed out. Logs: `ui-theme-gallery.log`, `ui-theme-focused.log` in the same temporary directory. Emulator was relaunched independently for settled-state checks.
- Subsequent full focused runs isolated popup test interaction (`ui-theme-focused-final.log`, 5/7 passed), then passed popup selection/recreation but exposed a posted dialog-button callback race (`ui-theme-settled.log`, 6/7 passed). Added `waitForIdleSync()` after dialog button clicks before asserting the committed selection. Final APK/direct-run evidence is recorded below.
- First successful direct run: `OK (7 tests)` on API 36. Pulled all six PNGs after direct instrumentation (Gradle connected cleanup removes the installed app/files). Visual review found empty outlined labels overlapping editor hints; `MpFields.outlinedText` now uses `TextInputLayout.setPlaceholderText` for optional hints and keeps the label floated with `setExpandedHintEnabled(false)`, including before first focus. Rebuilt and reran after that fix.
- **Final settled result:** `:app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain` passed (exit 0, log `ui-theme-apks.log`). Installed both isolated APKs with `adb install -r`, then ran `adb shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ThemeDialogsInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (7 tests), 29.897s**, exit 0; log `ui-theme-instrumentation-final.log` in the temporary directory above. `git diff --check` passed.
- Pulled and reviewed six final light/dark/black top/bottom captures; outlined labels and placeholders no longer overlap, controls/footers are readable, and the black surface remains black on this API 36 emulator at default font scale. Final PNGs and `review.png` contact sheet: `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-screenshots\files\`. Earlier PNGs in its parent directory are superseded. Stopped the emulator launched for verification.
- At this checkpoint, the remaining matrix included system/accent/theme-pack palettes, RTL, large fonts and older APIs. The next continuation records additional review in §8.5; the whole gallery gate remains open.

### 8.5 Gallery matrix continuation (2026-12-06)

- Existing work checkpointed locally as `98b1a2ce`; no push. This continuation stays within the shared infrastructure/gallery milestone.
- Filled reference-page omissions: multiline text with helper text and a filled value, disabled outlined input, disabled switch, an accessible icon action, noninteractive badge, themed divider and a closable progress sample. Multiline draft text is included in the gallery's explicit state capture/restoration and recreation test. Icon/badge samples wrap to their natural width; custom dialog content has themed side gutters.
- Added an API 30+ matrix suite with ten configurations: System on light/dark OS; light/dark/black with RTL and 1.3× fonts; Red preset; custom teal accent with black/RTL/1.3×; light/dark local palettes; and a colorless local pack with a custom accent. Checks cover real activity day/night configuration, resolved text contrast, measured 48dp action/check touch targets, untruncated action/check labels, pack-over-accent precedence, colorless-pack accent fallback and preservation of black surfaces. Every scroll page is captured with overlap, alongside input/progress dialog captures.
- The first device run found standard `UiButtons` actions below 48dp. The shared standard button/icon factories now preserve themed visual insets while enforcing a minimum 48dp touch target (also width for icon actions). Explicit `configureCompactPill` sizing remains an opt-in compact exception.
- Fixture corrections: AppCompat's System mode reads the real OS/application mode, so the test uses `cmd uimode night` and restores the original mode in teardown. Font scale and RTL configuration are scoped to the debug gallery. Temporary local themes are deleted; default preferences, active-pack preferences and launcher selection are restored.
- **RTL limitation discovered:** the production manifest does not declare `android:supportsRtl`. Only the **debug** manifest opts in for gallery review. These RTL captures establish the shared component layout under mirroring; they do not establish production-wide RTL support or translated screen correctness. Release RTL opt-in remains a separate screen-review decision.
- **Settled build:** `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, `BUILD SUCCESSFUL in 16s`. Log: `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-matrix-build.log`.
- **Settled device run:** installed both isolated lite APKs with `adb install -r` (both successful), then `adb shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ThemeDialogsInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryMatrixInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (10 tests), 74.025s**, command/runner exit 0 on API 36. The command wrapper also checks for `OK (10 tests)` because adb can return 0 when the runner reports failures. Log: `ui-theme-matrix-device.log` in the same temporary directory. `git diff --check` passed.
- Pulled **60 final PNGs** and reviewed ten contact sheets: `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-matrix-final\` (`review_*.jpg`). In these portrait configurations, field labels/placeholders and enabled text are readable, long checkbox text wraps, action labels fit, input dialogs have side gutters, icon/badge widths are natural, mirroring is visible and custom accents preserve black surfaces. These supersede the earlier partial matrix captures in `ui-theme-matrix-screenshots`. The verification emulator was stopped afterward.
- **Remaining scope:** no older-API, landscape/tablet, TalkBack/keyboard, IME/Snackbar anchoring, plugin-supplied theme, arbitrary user palette, or complete popup/choice-overlay visual matrix was accepted by this run. No Wave B migration or whole-app RTL opt-in was performed. Standard button minimum sizing is verified here on the gallery, not on every existing factory consumer.

### 8.6 Landscape and interaction continuation (2026-12-06)

- Checkpointed the existing gallery matrix work locally as `53db1d82`; no push.
- Fixed the debug review fixture to override only locale/font scale. Copying the full display configuration could pin portrait resources when the real activity rotates. The new landscape matrix requests actual activity rotation, checks the real window dimensions and resource orientation, and reuses overlapping page/input/progress captures in light/dark/black with RTL and 1.3× fonts.
- Added confirm/single/multi-choice captures through the visible sample picker, multi-choice Cancel/Apply state checks, hardware Space activation of focused checkbox/switch controls, and real popup action selection with Snackbar feedback and preservation of the input draft.
- **Build:** `./gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0 (`BUILD SUCCESSFUL in 6s`); log `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-landscape-build.log`.
- Installed both isolated lite APKs with `adb install -r` (both successful). Direct runner command: `adb shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ThemeDialogsInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryMatrixInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (13 tests), 79.957s**, command/runner exit 0. Log: `ui-theme-landscape-device.log` in the same temporary directory. This includes all previous portrait matrix cases after narrowing the configuration override.
- Pulled 108 PNGs, including 48 new landscape page/dialog captures, to `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-landscape-final\gallery_matrix\`. Reviewed `review_landscape_light.jpg`, `review_landscape_dark.jpg` and `review_landscape_black.jpg`: action labels fit, fields and long check/choice labels remain readable, scrolling exposes the full reference page and black surfaces remain black. Off-screen `View.draw()` dialog captures show light corner artifacts in some dark dialogs; compositor captures were added to distinguish actual window rendering from software-canvas clipping.
- **Capture follow-up:** same isolated APK build tasks passed again (exit 0, 6s; `ui-theme-landscape-capture-build.log`). After installing the updated test APK, ran the same direct runner with `-e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryMatrixInstrumentedTest#landscapeOverlaysAtLargeFontAndRtl`: **OK (1 test), 25.124s**, command/runner exit 0; `ui-theme-landscape-capture-device.log`. This reruns all three landscape cases after adding compositor captures; other test behavior is unchanged. Pulled the final 114 PNGs and reviewed all six `_confirm_window` / `_progress_window` captures: real window corners are correctly rounded with no white wedges. Software-only corner artifacts do not justify changing the production dialog theme. Final landscape contact sheets now contain 18 captures each (54 total). `git diff --check` passed. Stopped the verification emulator afterward.
- These checks do not establish complete keyboard traversal, TalkBack navigation, IME anchoring, tablet/older-API behavior or production RTL support. Popup/Snackbar checks establish behavior on the default device configuration, not their complete visual/theme matrix. Wave B remains gated.

### 8.7 Minimum-SDK continuation (2026-12-06)

- Checkpointed the existing landscape/interaction work locally as `7209e487`; no push.
- Fixed the debug gallery's review fixture to use `Configuration.setLocale` on API 23, retaining `getLocales`/`setLocales` on API 24+. Both paths override only locale/font scale so real orientation remains owned by the device.
- Added `ComponentGalleryLegacyInstrumentedTest`, runnable from API 23 without `WindowInspector` or palette-loader APIs. It exercises light/dark/black with scoped Arabic RTL and 1.3× fonts, application-configuration isolation, on-surface contrast, overlapping page captures, outlined custom-dialog content, action touch targets and draft survival across actual activity recreation. Pages use synchronous view drawing because the legacy compositor could return the preceding scroll frame; dialog captures use the compositor after window-event settling to preserve rounded corners.
- Initial isolated lite APK build passed (exit 0, 17s; `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-legacy-build.log`). API 23 execution reached the dialog and failed the minimum-height assertion (`ui-theme-api23-device.log`, runner failure; wrapper exit 1). The shared dialog styles supply 42dp buttons; `DialogUtil` now enforces at least 48dp height and width while preserving themed insets. Its row-fit calculation also uses the 48dp width floor, and neither responsive layout branch clears it.
- **Settled build:** `./gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, 65s (`ui-theme-legacy-final-build.log`). After improving capture synchronization only, the same tasks passed again, exit 0, 9s (`ui-theme-legacy-capture-build.log`). Logs are in `C:\Users\zaqas\AppData\Local\Temp\opencode\`.
- **API 23:** installed both isolated APKs with `adb -s emulator-5554 install -r`. Direct runner: `adb -s emulator-5554 shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryLegacyInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (1 test), 13.045s**, command/wrapper exit 0 (`ui-theme-api23-final-device.log`). Reran after the capture-only change: **OK (1 test), 14.214s**, command/wrapper exit 0 (`ui-theme-api23-capture-device.log`). The wrapper requires the runner's `OK` marker because adb exit 0 alone does not establish success.
- Pulled and reviewed 24 settled API 23 PNGs and three `review_*.jpg` contact sheets in `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-api23-final\`: enabled labels/values remain readable, long check labels wrap, the full page is scrollable, dialog labels/actions fit and black surfaces remain black. Disabled controls retain their themed low-emphasis appearance.
- API 27 emulator preparation succeeded, but the emulator remained adb-offline and was stopped; **no API 27 result is claimed**.
- **API 36 regression:** installed both settled isolated APKs successfully, then ran `adb -s emulator-5558 shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryLegacyInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ThemeDialogsInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryMatrixInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (14 tests), 157.953s**, command/wrapper exit 0 (`ui-theme-legacy-api36-device.log`). This rechecks portrait/landscape, accent/pack precedence, dialog staging, keyboard activation and the new locale/recreation case after the shared dialog sizing change. `git diff --check` passed. Verification emulators were stopped afterward.
- Remaining gallery gates include tablet, complete accessibility traversal/TalkBack, IME/feedback anchoring and the unreviewed theme/platform combinations. Production RTL opt-in and Wave B remain gated.

### 8.8 Tablet-size and feedback continuation (2026-12-06)

- Checkpointed the existing minimum-SDK work locally as `711b6db1`; no push. This increment stays in Wave A/the gallery, with no settings-screen migration.
- Gallery Snackbar feedback now anchors above the scaffold's sticky action bar; the existing `BaseActivity` remains the sole owner of system-bar/IME content insets. No speculative feedback wrapper or global inset policy was added.
- Added `ComponentGalleryFeedbackInstrumentedTest` for light/dark/black with scoped RTL and 1.3× fonts: real keyboard visibility **and occupied screen area**, feedback/footer/window bounds, untruncated feedback, visible actions and preservation of the input draft. The fixture restores the selected theme, scoped review configuration and `show_ime_with_hard_keyboard` setting. This checks the existing icon callback directly, not a physical tap on the off-screen icon.
- Initial isolated lite app/test APK build passed: `./gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, 13s; log `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-feedback-build.log`. The initial phone runner passed 2 tests, but screenshot review exposed that the IME visibility flag alone could be true with zero keyboard area. That run is **not accepted as real-keyboard evidence**; the new assertion rejects that state.
- API 36 tablet-size review used `adb -s emulator-5558 shell wm size 1600x2560` and `wm density 240`: `am get-config` reported `sw1067dp-w1067dp-h1707dp-xlarge-port`. `ComponentGalleryMatrixInstrumentedTest#systemAndBuiltInThemesAtLargeFontAndRtl` passed for System light/dark and built-in light/dark/black RTL/large-font. The same runner's landscape method failed because Android 16 ignored the activity orientation request at this display size (log `ui-theme-feedback-tablet-device.log`, wrapper exit 1). Setting **display** rotation with `wm user-rotation lock 1` produced `sw1067dp-w1707dp-h1067dp-xlarge-land`; the landscape method then passed for all three themes (log `ui-theme-feedback-tablet-landscape-device.log`). That runner still exited 1 because the stricter, separate IME test rejected zero keyboard area; this is not an all-tests-passed claim.
- Reviewed 20 current portrait page/input/progress captures in `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-tablet-portrait\` (`review_portrait.jpg`, `review_dialogs.jpg`) and 30 fresh landscape page/confirm/input/single/multi/progress captures in `ui-theme-tablet-landscape\` (`review_landscape.jpg`). Fields/actions are readable, long choice labels wrap, scrolling exposes all controls, real dialog windows have rounded corners and the black page remains black. The portrait pull also contains older screenshots from previous runs; only the 20 captures named by the two review sheets are evidence for this run.
- Corrected the IME fixture to wait for actual window focus and the editor's active input connection before `InputMethodManager.showSoftInput`. Enabling software input with a hardware keyboard alone was insufficient (`ui-theme-feedback-tablet-ime-device.log`, wrapper exit 1). The final test requires both visibility and a nonzero inset before triggering feedback, then checks that the keyboard inset exceeds the system-bar inset.
- **Settled test build:** `./gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, 6s (`ui-theme-feedback-final-build.log`); the app APK is unchanged from the successful initial build. Installed the updated test APK with `adb install -r` (success). **Tablet-size landscape:** direct runner `adb -s emulator-5558 shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryFeedbackInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (1 test), 25.217s**, command/wrapper exit 0 (`ui-theme-feedback-tablet-final-device.log`).
- **Original phone size:** reset size/density/rotation, then used the same runner with `-e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryInstrumentedTest#popupActionPreservesDraftAndShowsFeedback`: **OK (2 tests), 24.631s**, command/wrapper exit 0 (`ui-theme-feedback-phone-final-device.log`). Wrappers require the runner's `OK` marker; adb exit 0 alone is insufficient.
- Pulled and reviewed six final feedback captures each in `ui-theme-feedback-tablet-final\` and `ui-theme-feedback-phone-final\` (`review.jpg`). Feedback and footer clear the keyboard area and remain readable; entered drafts persist. The phone Light/IME compositor capture shows the keyboard area before its key glyphs paint; its geometry is asserted, but this single capture does not establish the keyboard's completed rendering. Black/dark phone and all three tablet-size keyboard captures show keys. Earlier `ui-theme-feedback-phone\` and `ui-theme-feedback-tablet-initial\` captures are superseded. All paths/logs above are under `C:\Users\zaqas\AppData\Local\Temp\opencode\`.
- Confirmed hardware-keyboard IME setting restored to `0`, display reset to 1080×2400 / 420dpi and rotation `free`; stopped the verification emulator. `git diff --check` passed. Full keyboard traversal/TalkBack, physical tablets, older-platform combinations, plugin theme coverage and the complete popup/feedback visual matrix remain open; Wave B stays gated.

### 8.9 Keyboard and accessibility continuation (2026-12-06)

- Checkpointed the existing tablet-size/IME work locally as `53cde49e`; no push. This continuation stays within Wave A and the shared-component gallery gate.
- Verification scope: keyboard focus traversal/activation and accessibility semantics in shared controls and the debug reference page. Device node assertions establish exposed semantics; they do not establish a complete TalkBack experience. Wave B remains gated.
- Shared scaffold rows now associate their visible labels with the real editor and preserve controls' own text instead of replacing it with a generic row description. Nameless leaf controls retain a fallback label. Each `MpFields` instance receives distinct layout/editor IDs, avoiding ambiguous label targets; no caller outside the factories looks up the template IDs. Page pane titles, a polite state live region, a non-focusable badge and an accessibility-hidden decorative divider complete the reference-page changes. Visual styling and stored settings are unchanged.
- The specialist committed implementation as `790dad9e` locally. Parent review checked its four-file diff and identifier consumers. Initial isolated lite app/test APK assembly passed (exit 0, 8s; `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-navigation-build.log`). API 36 execution ran 11 tests: keyboard activation and the existing eight gallery/one ThemeDialogs tests passed; the new semantics/traversal method failed because it requested slider range information from the host node rather than Material's virtual thumb node (`ui-theme-navigation-device.log`, wrapper exit 1). The correction and settled evidence follow below.
- Corrected only the slider assertion to read its virtual thumb through `AccessibilityNodeProvider`: the exposed node includes the label/current value, 0–10 range and progress adjustment action. No product behavior changed in this repair; the accompanying `MpFields` edit fixes comment wording only.
- **Settled build:** `./gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, 4s (`ui-theme-navigation-final-build.log`). Installed the corrected test APK with `adb -s emulator-5554 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk` (success). The installed app is behaviorally identical to the initial successful build; its only subsequent source edit is the comment wording above.
- **Settled API 36 evidence:** the initial direct runner selected `ComponentGalleryAccessibilityInstrumentedTest,ComponentGalleryInstrumentedTest,ThemeDialogsInstrumentedTest` with `adb -s emulator-5554 shell am instrument -w -e class <classes> io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner` (33.647s). Reused its ten passing results because the repair changes only the failed method's semantics assertion. Reran that method using the same command with `-e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryAccessibilityInstrumentedTest#tabTraversalAndSpokenSemanticsAcrossBuiltInThemes`: **OK (1 test), 5.706s**, command/wrapper exit 0 (`ui-theme-navigation-final-device.log`). The wrapper requires the runner's `OK` marker. Thus all 11 selected tests have passing evidence at the settled behavior, across the two runs; this is not a claim that the initial 11-test invocation passed.
- Both new methods cover light/dark/black with scoped RTL and 1.3× fonts. Tab reaches enabled fields, checks, slider and actions while skipping disabled/decorative samples; Space toggles checks; Enter/arrows commit a dropdown choice. Node checks cover names, field labels, state readout, slider semantics and page title. Existing tests cover gallery recreation, staged dialogs, popup selection and custom accent cancellation. No additional visual acceptance or TalkBack navigation is claimed; older-platform/accessibility/plugin-theme combinations and the broader gallery gate remain open.

### 8.10 Form scaffold/reference continuation (2026-12-06)

- Bounded Phase 3 increment: `FormPageScaffold` composes the existing settings structure rather than duplicating toolbar, scrolling, colors or insets. It adds field spacing, supplied validation messages with first-invalid-field focus/reveal, up-navigation and responsive Save/Cancel actions.
- Debug-only `FormReferenceActivity` demonstrates outlined text/multiline/numeric fields, an exposed dropdown and checkbox. It owns draft/error restoration explicitly, returns dummy result extras on valid Save and discards on Cancel/up; it writes no production settings. Reach it from the component gallery toolbar overflow, **Open form reference**. The two debug references share the locale/font-scale fixture without overriding real display orientation.
- Focused verification covers form validation/focus, result values, actual recreation and gallery launch wiring, plus rendered light/dark/black RTL/1.3× layout captures. Result assertions inspect the values supplied by the debug form to `setResult`; they do not exercise delivery to a requesting activity. This increment does not accept the broader gallery gate or start Wave B; `ListPageScaffold` remains pending.
- **Build:** `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, `BUILD SUCCESSFUL in 26s`. Log: `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-form-build.log`.
- Installed both isolated APKs successfully, then ran `adb -s emulator-5554 shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.FormPageScaffoldInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryAccessibilityInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (13 tests), 57.857s**, command/wrapper exit 0 on API 36. Log: `ui-theme-form-device.log` in the same temporary directory. The wrapper requires the runner's `OK` marker as well as adb success.
- Review of the initial 12 compositor captures found stale scroll/value frames, so those captures are superseded. The follow-up changes capture synchronization only; settled capture evidence follows below.
- **Capture follow-up:** `.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain` passed, exit 0, 7s (`ui-theme-form-capture-build.log`). After installing the updated test APK successfully, reran the direct runner above with `-e class io.github.abdurazaaqmohammed.ui.common.components.FormPageScaffoldInstrumentedTest#formLayoutAndValidationAcrossThemesAtRtlLargeFont`: **OK (1 test), 13.33s**, command/wrapper exit 0 (`ui-theme-form-capture-device.log`). The other 12 passing results remain valid: only this method's capture timing and typed-value assertion changed; product behavior is unchanged.
- Pulled and reviewed 12 fresh compositor PNGs and `review.jpg` in `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-form-settled\`. At API 36 phone portrait size with RTL/1.3× fonts, labels/values, error messages and footer actions are readable; scrolling exposes the final checkbox, and filled captures now show count `12`. The count error remains until the next Save validation, as intended. Initial page captures include the scroll container's focus highlight; these are not assertions that every focused surface is pure black. Earlier captures under `ui-theme-form-final` are superseded.
- `git diff --check` passed. Form-specific older-API, landscape/tablet, accent/pack/plugin and TalkBack acceptance are not established by this run; existing gallery evidence is unchanged. The verification emulator was stopped afterward. No push.

### 8.11 List scaffold/reference continuation (2026-12-06)

- Bounded Phase 3 increment: `ListPageScaffold` and debug-only `ListReferenceActivity`, with in-memory sample data and no production migrations. A package-private `PageFrame` extraction keeps settings/form/list toolbar, transparent root, pane title and footer conventions together; `BaseActivity` still owns backgrounds/insets. The list uses its own recycling viewport rather than nesting inside the settings scroll container.
- The reference demonstrates position-based single selection with a detail header, Add/Remove/Clear actions and an empty message; the activity owns item, selection and scroll restoration. Rows use themed primary/supporting text, wrap long labels, expose one accessible row name/selected state and retain keyboard focus with a 56dp minimum height. Footer actions reuse `UiButtons` and the responsive bar.
- Focused instrumentation targets row selection/detail, empty/content transitions, actual recreation, gallery launch wiring and built-in light/dark/black layout at RTL/1.3× font scale. Review repaired initial-empty initialization, replacement-item detail refresh and sample-counter restoration, and tightened normal-text contrast checks to 4.5:1. Because `PageFrame` also serves settings/forms, the final device slice includes the existing form, gallery behavior and gallery accessibility suites.
- **Build:** `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, `BUILD SUCCESSFUL in 19s`. Log: `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-list-build.log`.
- **Initial API 36 run:** installed both isolated APKs successfully, then direct instrumentation with classes `ListPageScaffoldInstrumentedTest,FormPageScaffoldInstrumentedTest,ComponentGalleryInstrumentedTest,ComponentGalleryAccessibilityInstrumentedTest` (all under `io.github.abdurazaaqmohammed.ui.common.components`): **OK (17 tests), 58.318s**, command/wrapper exit 0. Log: `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-list-device.log`. The wrapper requires the runner's `OK` marker as well as adb success.
- Initial six compositor captures in `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-list-settled\` exposed short row roots wrapping to their text width despite passing behavior/contrast checks. These captures are superseded. Rows now explicitly fill the recycler and labels align to the view start edge, including English labels in RTL. Geometry assertions check full row width, common selection-strip position and label gutters/alignment. Intermediate reruns rejected a one-pixel density-rounding assumption and text-direction alignment (`ui-theme-list-final-device.log`, `ui-theme-list-settled-device.log`, wrapper exit 1); gutter checks now allow one pixel of rounding and label alignment is explicit.
- **Settled build:** same isolated APK assembly command above, exit 0, `BUILD SUCCESSFUL in 11s` (`ui-theme-list-alignment-build.log`). Both APK installs succeeded. Direct runner: `adb -s emulator-5554 shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffoldInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (4 tests), 13.404s**, command/wrapper exit 0 (`ui-theme-list-alignment-device.log`). The other 13 passing tests from the initial run remain valid because only list row rendering and the list test changed afterward.
- Pulled and reviewed six fresh light/dark/black detail/empty compositor captures plus `review.jpg` in `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-list-aligned\`. At API 36 phone portrait, RTL/1.3× fonts, rows fill the viewport, labels and selection strips align, long supporting labels wrap, and empty messages/footer actions remain readable. Black unselected surfaces remain black; the selected/focused row retains its themed highlight. `git diff --check` passed. This increment does not establish older-platform, accent/pack/plugin, landscape/tablet or TalkBack acceptance for the list reference; the broader gallery gate and Wave B remain open. No push.

### 8.12 Shared popup continuation (2026-12-06)

- Bounded Wave A increment: extended `PopupMenus` with one anchored show helper rather than a parallel wrapper. It uses the anchor's applied theme, existing `AppTheme.PopupOverlay`, AppCompat's public icon API and `ThemeRegistry.tintMenuIcons`. The gallery preserves its menu IDs, labels and callbacks. Existing toolbar hooks are unchanged; the platform icon helper uses the public API from API 29 and retains its older-platform fallback.
- Added `ComponentGalleryPopupInstrumentedTest` (API 29+ window inspection). It opens real icon-bearing menus in light/dark/black with scoped Arabic RTL and 1.3× fonts, checks on-surface text, compositor-sampled contrast (4.5:1), 48dp rows and untruncated labels, then verifies stable-ID selection and Back cancellation. Dismissal assertions wait for window detachment so exit animations do not produce false failures. Theme and review configuration are restored.
- **Build:** `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, 15s; `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-popup-build.log`. The initial direct runner passed all eight existing `ComponentGalleryInstrumentedTest` methods; the new method failed because it used the framework title ID instead of AppCompat's. A test-only correction then exposed a dismissal-animation timing assumption (`ui-theme-popup-device.log`, `ui-theme-popup-final-device.log`, wrapper exit 1).
- **Settled test build:** `.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, 6s (`ui-theme-popup-settled-build.log`). Both APK installs succeeded. Direct runner: `adb -s emulator-5554 shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryPopupInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (1 test), 8.743s**, command/wrapper exit 0 (`ui-theme-popup-settled-device.log`). The wrapper requires the runner's `OK` marker. The eight earlier gallery passes remain valid because subsequent edits affect only the new test; all nine selected tests have passing evidence across the runs.
- Tightened the Back assertion by resetting the selection sentinel before reopening, so any callback fails cancellation. Test APK assembly passed again (exit 0, 5s; `ui-theme-popup-cancel-build.log`); the same direct single-class runner passed **OK (1 test), 8.777s**, command/wrapper exit 0 (`ui-theme-popup-cancel-device.log`). Product behavior and screenshot assertions were unchanged.
- Pulled and reviewed three fresh compositor PNGs and `review.jpg` under `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-popup-settled\`: labels/icons are readable, titles fit, and the black page retains its black background beneath the themed elevated popup. `git diff --check` passed. This establishes the shared helper on API 36 phone portrait; older APIs, accent/pack/plugin palettes, landscape/tablet and TalkBack remain open. No Wave B migration or gallery-gate acceptance is claimed. No push.

### 8.13 Shared feedback continuation (2026-12-06)

- Bounded Wave A increment: establish `MpFeedback` and use the gallery as its first consumer. Feedback uses the caller's applied context and explicit footer anchor; the existing activity remains the owner of system-bar/IME content insets. No new global inset or theme policy is introduced.
- Hidden footers are treated as absent. Without a usable footer, Snackbar routing requires both IME visibility and a nonzero bottom inset. The helper adds no action API, extra margins or inset listener. Gallery labels, action IDs and draft state remain unchanged.
- Existing shared message utilities retain their action, diagnostic-detail, dismissal and margin contracts. Their adoption needs separate focused migrations; introducing the helper does not mark all feedback consumers migrated or accept the gallery gate.
- Extended the existing feedback test across light/dark/black at RTL/1.3× font scale with a real IME and hidden footer, plus the no-footer/no-IME fallback. Geometry checks establish visible Snackbar placement; fallback checks establish no in-app Snackbar and preserved drafts, not system-rendered Toast appearance.
- Review tightened the no-footer sample to wait for the preceding anchored Snackbar to leave the hierarchy before triggering a new message, then require a fresh text view. This avoids accepting the old anchored message as evidence for unanchored routing.
- Initial isolated build passed (`:app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, 23s; `ui-theme-feedback-helper-build.log`). Both APK installs succeeded. The first API 36 runner passed all eight existing gallery methods but the feedback fixture timed out waiting for real keyboard area (`ui-theme-feedback-helper-device.log`, wrapper exit 1). A feedback-only retry passed the initial wait but failed the existing nonzero-IME geometry check during a LatinIME configuration reset (`ui-theme-feedback-helper-final-device.log`, wrapper exit 1). These are not accepted feedback results; settled evidence follows below. Logs are under `C:\Users\zaqas\AppData\Local\Temp\opencode\`.
- Restarted the verification AVD without loading a saved snapshot before the next focused run; no product or test assertions were changed in response to these two failures.
- The cold-boot runner started before boot completion stalled and was interrupted; a fresh post-boot invocation still failed the IME precondition (`ui-theme-feedback-helper-cold-ready-device.log`). Manual inspection reproduced an IME-visible/input-view-hidden state; refreshing the hardware-keyboard IME setting and reopening the field produced a real rendered keyboard. The fixture therefore needs bounded keyboard-show retries and stable geometry checks, retaining the real-area assertions.
- Added bounded controller/IMM show retries with a hide between attempts, stable real-area observations and failure artifacts. Test APK assembly passed (exit 0, 6s; `ui-theme-feedback-helper-fixture-build.log`), and the focused runner reported **OK (1 test), 39.398s** (`ui-theme-feedback-helper-settled-device.log`). This is **not final placement acceptance**: review of nine compositor captures found that the unanchored Snackbar was offset too far above the keyboard, because the padded content host and Snackbar both accounted for the IME. The placement assertion is being tightened alongside the host correction.
- Corrected the unanchored host to the window decor, outside the activity's inset-padded content; Material's own Snackbar inset handling now applies once. Explicit footer anchoring continues to use the content host. The no-footer check now also limits the keyboard-to-message gap to 24dp, preventing the excessive offset from passing as merely "above the keyboard." Isolated app/test APK assembly passed again (exit 0, 13s; `ui-theme-feedback-helper-placement-build.log`).
- **Final API 36 run:** both isolated APK installs succeeded, then `adb -s emulator-5554 shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (9 tests), 64.755s**, command/wrapper exit 0 (`ui-theme-feedback-helper-placement-device.log`). The wrapper requires the runner's `OK` marker because adb may exit 0 on test failures.
- Pulled and reviewed nine fresh compositor captures and `review.jpg` in `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-feedback-helper-screens\`. In API 36 phone portrait with RTL/1.3× fonts, feedback is readable above footer actions and immediately above the real keyboard when the footer is hidden; drafts survive. Initial captures in `ui-theme-feedback-helper-screens-initial` are superseded. System-rendered Toast appearance, older platforms, landscape/tablet and accent/pack/plugin feedback combinations remain unaccepted; Wave B and the broader gallery gate stay open.
- Confirmed hardware-keyboard IME setting restored to its original `0`; `git diff --check` passed. Verification emulator stopped after review. No push.

### 8.14 Simple production feedback adoption (2026-12-06)

- Bounded Wave A adoption: `io/github/ratul/topactivity/extensions/ActivityExtensions.showMessage` delegates its short resource message to `MpFeedback`. Its sole current caller is the activity-monitor settings **Checking for update** preference; that screen has no bottom bar, so the utility explicitly supplies no footer. Message resource resolution stays on the calling activity. With no keyboard the message now uses a short Toast; a real keyboard routes it to a Snackbar above the IME. No settings widgets, callbacks, preferences or service behavior change.
- Extended the existing `ComponentGalleryFeedbackInstrumentedTest` to exercise this production entry point as well as the gallery path in light/dark/black, scoped RTL and 1.3× fonts. The fixture checks fresh Snackbar text, keyboard clearance and gutter, draft preservation and absence of an in-app Snackbar on the Toast path. It continues to check gallery footer anchoring. It calls the production utility on the controlled gallery host; it does not claim end-to-end activity-monitor settings coverage or system-rendered Toast appearance.
- **Build:** `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain`, exit 0, `BUILD SUCCESSFUL in 23s`; log `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-monitor-feedback-build.log`. Both isolated APK installs succeeded.
- Initial API 36 runner failed before feedback execution because the real IME never occupied screen space (`ui-theme-monitor-feedback-device.log`, wrapper exit 1). The saved input-method dump shows a LatinIME configuration reset and cancelled show requests. Restarted/reselected the existing LatinIME, with no product or test changes, and reran `adb -s emulator-5554 shell am instrument -w -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryFeedbackInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner`: **OK (1 test), 63.827s**, command/wrapper exit 0 (`ui-theme-monitor-feedback-retry-device.log`). The wrapper requires the runner's `OK` marker.
- Pulled captures to `C:\Users\zaqas\AppData\Local\Temp\opencode\ui-theme-monitor-feedback-settled\` and reviewed the three fresh `*_monitor_message_ime.png` images in `review.jpg`: translated update text fits, feedback sits immediately above the rendered keyboard and the input draft persists. Other pulled files include earlier gallery captures/failure artifacts and are not new production-adoption visual evidence. `git diff --check` passed. The broader gallery gate and Wave B remain open; older platforms, other palettes and actual activity-monitor screen navigation are not established by this increment.

## 9. Risks and constraints

- **Single inheritance:** do not introduce another mandatory Activity base class; use composition with `BaseActivity`.
- **Theme precedence:** user accent, theme packs, plugin styles and built-in themes have a tested precedence chain (`ThemeRegistry.applyAccent`, `ThemePackPaletteLifecycleTest`). Token helpers must read the applied theme, never re-derive it from style ids.
- **Black theme / Material 1.12:** keep the documented dynamic-color restrictions (`ThemeRegistry.java:524-529`); new controls must not hard-code surface colors.
- **Vendored code:** `modder/hub/dexeditor` and `zero-symbol-input-view*` have their own contracts; change only first-party wrappers.
- **State-sensitive editors:** activities overriding `onThemeChanged()` need restoration checks before restyling their chrome.
- **Programmatic text needs the app font explicitly:** `AppFont` installs an inflater `Factory2` (lines 132-172), so Java-created `TextView`s bypass it. New controls call `AppFont.applyTo(TextView)`, which reuses `AppFont.typeface(context)` and preserves bold/italic; no separate font policy was introduced.
- **Not all literals are defects:** monochrome drawables intentionally use `@android:color/white` so tint works in every theme (`TextActionWindowThemeTest.java:71-97`); semantic error/warning colors may be literal by design. Triage individually and validate appearance behaviorally, not with implementation-mirroring assertions.
- **Scope discipline:** no settings/schema/migration changes, no mass rename, no brand-color replacement.

---

## 10. Progress log

| Date | Work | Result |
|---|---|---|
| 2026-12-06 | Static UI/theme audit of app module + pertinent modules, existing theme docs/tests, and foundation inventory | Completed; findings in sections 2-4 |
| 2026-12-06 | Created this plan/progress file | Completed; only file changed this turn |
| 2026-12-06 | Defined early component gallery/reference page as the pre-migration review gate (5.6, Phase 3) | Superseded: implemented in the first milestone below |
| 2026-12-06 | First bounded implementation milestone: `MpFields` + two field XML templates, `SettingsPageScaffold`, debug-only `ComponentGalleryActivity` + manifest entry, `AppFont.applyTo`, focused instrumentation with six screenshots and actual recreation check, `UiButtons` local type alignment (no production checkbox migration), `ProfileHelper` color override removal | Implemented; Gradle/device execution pending parent |
| 2026-12-06 | Deferred `FileIconSpec.java:123` color branch | Explicitly deferred: icon/type-pack color contract needs runtime review |
| 2026-12-06 | Continued Wave A with ThemeDialogs swatches/shared builders/outlined hex input; added dialog coverage and repaired dropdown filtering, gallery restoration and overlapping field hints discovered on API 36 | Isolated lite APK builds passed; 7/7 focused device tests passed; six final screenshots reviewed (§8.4). Wider gallery gate remains open |
| 2026-12-06 | Committed existing work as `98b1a2ce`; expanded reference states, added repeatable gallery matrix, corrected standard action touch targets and debug RTL opt-in | Isolated lite APK builds passed; 10/10 focused device tests passed; 60 matrix captures reviewed (§8.5). No push; broader gallery gate remains open |
| 2026-12-06 | Checkpointed existing work as `53db1d82`; narrowed the debug configuration override and extended gallery review to landscape overlays, multi-choice staging, keyboard activation and popup feedback | Isolated lite builds passed; 13/13 focused device tests passed; 48 landscape captures reviewed (§8.6). No push; broader gallery gate remains open |
| 2026-12-06 | Checkpointed existing work as `7209e487`; fixed API 23 gallery locale configuration and shared dialog action touch targets; added legacy-safe RTL/font/recreation review | Isolated lite builds, API 23 test and all 14 focused API 36 tests passed; 24 API 23 captures reviewed (§8.7). No push; broader gallery gate remains open |
| 2026-12-06 | Checkpointed existing work as `711b6db1`; anchored gallery feedback above sticky actions and extended review to tablet-size portrait/landscape | Tablet-size gallery/overlay captures reviewed; focused IME validation recorded in §8.8. No push; broader gallery gate remains open |
| 2026-12-06 | Checkpointed existing work as `53cde49e`; continued Wave A with scaffold label semantics, distinct field IDs and gallery keyboard/accessibility coverage (`790dad9e`) | Isolated lite builds passed; all 11 selected API 36 tests have passing evidence after correcting the virtual-slider-node assertion (§8.9). No push; TalkBack and the broader gallery gate remain open |
| 2026-12-06 | Continued Phase 3 with `FormPageScaffold`, a debug reference form and shared review configuration; added validation/focus, draft recreation, result-value and gallery launch checks | Isolated lite APK builds and 13 focused API 36 tests passed; capture-only follow-up passed and 12 fresh images reviewed (§8.10). `ListPageScaffold` and the broader gallery gate remain open |
| 2026-12-06 | Continued Phase 3 with `ListPageScaffold`, debug list/detail reference and shared package-private page frame; selection, empty states and explicit draft restoration | Isolated lite APK builds passed; all 17 selected API 36 tests have passing evidence, including four list tests rerun after row-width/alignment fixes. Six fresh captures reviewed (§8.11). Broader gallery gate remains open |
| 2026-12-06 | Continued Wave A with shared anchored popup construction through `PopupMenus`, gallery adoption and public platform icon API on API 29+ | Isolated lite APK builds passed; eight existing gallery tests and the new popup matrix test have passing API 36 evidence. Three captures reviewed (§8.12). Broader gallery gate remains open |
| 2026-12-06 | Continued Wave A with `MpFeedback`, explicit footer/real-IME Snackbar routing, Toast fallback and gallery adoption; repaired duplicate keyboard offset found through screenshot review | Isolated lite APK builds and all nine focused API 36 tests passed; nine fresh captures reviewed (§8.13). Production utility adoption and broader gallery gate remain open |
| 2026-12-06 | Adopted `MpFeedback` in the activity-monitor simple message utility; extended the existing real-IME fixture to exercise the production resource-message entry point | Isolated lite APK builds and the focused API 36 feedback test passed after resetting LatinIME; three new captures reviewed (§8.14). Broader gallery gate remains open |
| — | Gallery visual review, remaining waves and final validation | Pending |
