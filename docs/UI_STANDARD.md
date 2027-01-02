# UI Standard — MP Manager

This document tells humans and agents how to build UI.
This document is the UI standard.
The UI plan is now archived.
Read the archived plan only for history.
Obey this document if a sentence here conflicts with the archived plan.
Write changes to this document in ASD-STE100.
Read the writing rule in `AGENTS.md` §2.

## 1. Scope

This standard applies to first-party screens and dialogs.
This standard applies to new UI and to changed UI.
This standard does not apply to vendored editor trees.
This standard applied to the dex editor tree before 2026-12-26.
The dex editor tree is first-party code now.
This standard does not apply to imported plugin packs.
A plugin pack applies this standard in the change that extracts the pack.
All main UI lives under `ui/`. See section 17.

## 2. Before You Write Code

Do these steps before you write UI code:

1. Find the screen in the remaining checklist, if the checklist names it.
2. Search `ui/common` for an existing helper.
3. Search the feature package for a shared component.
4. Extend the helper if the helper fits the need.
5. Build a reusable shared component if no helper fits.
6. Do not copy a helper to make a second implementation.

CAUTION: A second implementation of the same behavior is a defect.
CAUTION: A duplicate palette policy breaks theme packs and black mode.

## 3. Page Structure

Declare static page structure in XML.
Put the page hierarchy in `res/layout/`.
Use Java only to inflate the layout, bind state, and forward events.
Do not build page structure with Java view constructors.

Compose `BaseActivity` with one scaffold.
Do not add a new mandatory activity base class.

| Page type | Scaffold | Use for |
| --- | --- | --- |
| Settings page | `SettingsPageScaffold.bind` | Preference screens |
| Form page | `FormPageScaffold.bind` | Input and edit screens |
| List page | `ListPageScaffold.bind` | Row and list screens |

Bind the scaffold with the activity and the title.
The scaffold supplies page chrome around the XML body.
The scaffold does not replace XML page structure.
Keep existing preference keys and view identifiers.
Keep existing callbacks and result codes.

`docs/THREE_LAYER_ARCHITECTURE.md` governs layer boundaries.
Read that standard before you change screen structure.

## 4. Dialogs

Build every first-party dialog with `BaseDialog.builder`.
Do not write `new MaterialAlertDialogBuilder` in feature code.
The two factory sites are `BaseDialog` and `DialogUtil`.
`DialogUtil.getDialogBuilder` is a legacy host-bound factory.
Use `BaseDialog.builder` for new dialogs.
Do not add callers to `DialogUtil.getDialogBuilder`.
Build modal bottom sheets with `BaseDialog.bottomSheet`.
Do not write `new BottomSheetDialog` in feature code.

Follow these steps for a dialog:

1. Get the builder from `BaseDialog.builder(context)`.
2. Inflate custom content with the builder context.
3. Build programmatic widgets with `builder.getContext()`.
4. Do not build dialog widgets with the activity context.
5. Put long dialog bodies in a bounded scroll view.
6. Give dialog buttons a 48dp minimum height.
7. Show simple dialogs with `DialogUtil.showStyled(builder)`.
8. Use `create()` plus `keepButtonsHorizontal(dialog)` if you need the dialog object.
9. Keep buttons horizontal in narrow windows.
10. Apply the app font to the title and body texts.

NOTE: Builder-context construction keeps the applied theme.
NOTE: Activity-context construction can lose the applied theme.
NOTE: DialogScrollView shows a persistent scrollbar and a vertical fading edge only when content overflows.

### Form Dialog Shell

Use `DialogUtil.formShell` for a label-and-input row form with OK and Cancel buttons.
The signature is `formShell(builder, title, List<View> rows, onPositive)`.
Build every row with the builder context before the call.
The helper stacks the rows in one vertical body inside a bounded scroll view.
It adds OK and Cancel buttons, and it returns the shown dialog.
It shows the dialog with `showStyled` and `resizeForIme=true`.
It applies the app font to the title and the buttons.
Do not use `formShell` for read-only detail rows. Keep those rows on their existing shells.
Do not use `formShell` for weighted proportional layouts.
Do not use `formShell` for single-choice pickers. Keep single-choice pickers on their existing shells.

### Number Input Dialog

Use `DialogUtil.numberInputDialog` for a dialog with one numeric input field.
The signature is `numberInputDialog(activity, title, fieldLabel, fieldPlaceholder, initialText, selectAllOnFocus, styleChrome, onPositive)`.
The method builds the field with `MpFields.outlinedText` and returns `NumberInputHandles`.
`NumberInputHandles` holds the shown `dialog`, the `field`, and the `input`.
Pass `null` for `onPositive` when you attach your own handler later.
For validation, replace the positive button click listener on `handles.dialog`.
Use `handles.dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener` for the replacement.
Keep the dialog open on invalid input. Set the error with `handles.field.setError`.
Dismiss the dialog with `handles.dialog.dismiss()` after a valid input.

## 5. Fields and Buttons

Build fields with `MpFields`.
Use `outlinedText` for text input fields.
Use `searchField` for search fields.
Use `Widget.MPManager.SearchField` for search fields in XML layouts.
Use `Widget.MPManager.EmptyState` for empty list messages.
Use `Widget.MPManager.SectionHeader` for section headings.
Use `Widget.MPManager.Card` variants for grouped surfaces.
Use `exposedSelect` for exposed dropdown fields.
Use `attachActionSelect` for an exposed dropdown with one embedded
trailing text action. Inflate `view_field_exposed_select_action`
through an `<include>` tag. Pass the include tag, the hint, and the
action label to `attachActionSelect`. Use the returned `ActionSelect`
`input` for the adapter and the value text. Use the returned
`actionButton` for the click listener. The action row has no
background and the button has a transparent tint. Do not add a
background there: an opaque layer hides the field border behind it.
The action label truncates at 160dp. A long press shows a tooltip
with the full label.
Use `attachSelect` for a plain exposed dropdown without an action.
Use the same include tag. `attachSelect` hides the divider and the
button. Do not hand-write a `Widget.MPManager.Dropdown` block in a
page layout. Use `resolveSelect` on re-entry paths that only read or
write the value text. A second attach call re-runs the one-time
setup.
Use `checkBox` for checkboxes.
Use `switchControl` for switches.
Use `ConfirmingSwitch.attach` for a switch that needs a confirmation
dialog before it turns on.
Keep the thumb on while the dialog shows. Revert only on cancel,
dismiss, or a failed check. Use `Handle.revert` for programmatic
reverts. Never call `setChecked(false)` before the dialog.
Use `integerSlider` for integer sliders.
Use `setError` to show a field error.

### Settings Row Standard

Build settings rows inside section container cards.
Inflate the standard section template `view_settings_section` through an `<include>` tag.
Call `MpFields.attachSection` with the include tag and the title.
The section card applies `Widget.MPManager.SettingsContainer`.
The card style sets `contentPadding` to `0dp` so ripples clip cleanly to the rounded corners.
Give every row and custom content block `16dp` horizontal padding.
Use a hairline divider under the section header when the section is open.
Keep the three-layer model: section container card, plain row line, aligned body text.
Render body text below the row title in the row body container.
Keep the three-segment row line: icon column, title line, tail group.
Keep the icon column at `mp_row_icon_column` in every row variant.
Do not change the icon column geometry per row.
Inflate `view_settings_row` for a title with a trailing control.
Inflate `view_settings_row_stacked` when a wide control needs its own line.
Attach both with `MpFields.attachSettingsRow`.
Inflate `view_settings_row_select` for a select row.
Attach it with `MpFields.attachSelectRow`.
Stack the title above the current value so long values never crush the title.
Open a titled single-choice dialog on row click for the pick.
Write the preference in the pick callback.
Put trailing controls in the tail group in this order: info toggle, 2dp gap, switch or chevron or button.
Do not put tail controls outside the tail group.
Persist each page fold state in a bitset preference named `settings_fold_<page>`.
Set one bit per section index in declaration order.
Wire the section header click to toggle the bit and the expansion.
Use `MpInfoExpand` with the borderless `baseline_info_24` glyph for the explanation.
Host `bodyView` in the body container, or call `setExpanded` on the whole component.

Build buttons with `UiButtons`.
Use `create` for text buttons.
Use `createIcon` for icon buttons.
Use `createResponsiveBar` for button rows.
Keep a 48dp minimum target for every touch target.
Give every icon button a content description.
Use `PathBreadcrumbBar` for interactive filesystem path breadcrumbs with slanted segment dividers.

### Graph dialog frame

Use `GraphDialogFrame` for a full-screen graph canvas with actions and block details.
Supply the graph canvas and callbacks from the owning module.
Keep graph models outside the shared frame.
The frame uses `BaseDialog`, XML, `UiButtons`, and the app font.

### Padded input wrap

Use `UiFields.wrap` to place a field inside a horizontally padded container.
This pattern covers dialog input fields that need side margins.
Do not hand-write a padded `LinearLayout` around a field.
Extend `UiFields` with a new parameter instead.

```java
// Wrap a field with 16dp horizontal padding for a dialog body.
View wrapped = UiFields.wrap(input, 16);
builder.setView(wrapped);
```

| Consumer | Call site | Padding |
| --- | --- | --- |
| `ApkManifestEditor` | `.setView(UiFields.wrap(input, 16))` | 16dp |
| `HexEditorActivity` | `container.addView(UiFields.wrap(etStart, 0))` | 0dp |
| `HexEditorActivity` | `container.addView(UiFields.wrap(etLength, 0))` | 0dp |
| `APKExtractorActivity` | `layout.addView(UiFields.wrap(pwInput, 0))` | 0dp |

The helper returns a `LinearLayout` with `MATCH_PARENT` width and `WRAP_CONTENT` height.
It applies horizontal padding only, through the shared `dp()` conversion.
Pass `0` when the parent container already owns the margins.

## 6. Popup Menus

Show every popup menu with `PopupMenus.show`.
Do not write `new PopupMenu` in feature code.
`PopupMenus.show` wraps the anchor context in the popup overlay theme.
`PopupMenus.show` tints menu icons with `ThemeRegistry`.
Pass the anchor view, the menu populate action, and the click listener.
Preserve title-based and identifier-based item routing.
Preserve dismissal contracts.

## 7. Feedback

Send transient feedback with `MpFeedback.show`.
Pass the activity, the message, and the bottom bar anchor.
Pass a null anchor if the layout has no bottom bar.
`MpFeedback` shows a Snackbar at the anchor.
`MpFeedback` shows a short Toast if no anchor exists.
`MpFeedback` has no dialog-window anchor.
`MpFeedback` has no details overload.
`MpFeedback` has no action overload.

CAUTION: Do not invent a new feedback overload without a plan change.
CAUTION: Do not add a speculative facade API.

Keep a direct feedback call only in these cases:

- The code runs in a Service context with no activity.
- The code runs in a broadcast receiver with no live activity.
- The feedback must anchor to a dialog window.
- The feedback needs an action button.
- The code shows feedback while a dialog owns the screen.

State the reason in a comment at each kept direct call.
Use the `Extensions.showMessage` dialog overload for dialog-window feedback.
Keep `Snackbar.make` with `setAction` for action feedback.
Keep the Toast fallback inside a helper that first tries an activity.

NOTE: Service-context Toast sites are retained by design.
NOTE: The retained sites are in the archived plan §3 deferrals.

## 8. Colors and Themes

Get colors from `ThemeRegistry` and the applied theme.
Use the design-system resource files for shared tokens and defaults:

- `mp-ui/src/main/res/values/mp_tokens.xml` defines spacing, radius, touch, icon, stroke, and elevation tokens.
- `mp-ui/src/main/res/values/mp_typography.xml` defines the `TextAppearance.MPManager.*` scale.
- `mp-ui/src/main/res/values/mp_components.xml` defines shared shapes and widget styles.

Inherit concrete themes from `Base.Theme.MPManager.Light` or `Base.Theme.MPManager.Dark`.
These base themes wire the global widget defaults.
Keep `Theme.MyApp.Black` pure AMOLED monochrome and detached from Monet colors.
Use tonal `colorSurfaceContainer*` tokens for cards and containers.
Use `Widget.MPManager.Card.DialogItem` with `colorSurfaceContainerHighest` for action cards inside dialogs and modal bottom sheets.
Use `colorSurfaceContainer` with a `colorOutlineVariant` border for informational banners inside dialogs.
Resolve colors with the calling view or activity context.
Use Material 3 color tokens for chrome text and dividers.
Use `colorOnSurface` for primary row text.
Use `colorOnSurfaceVariant` for secondary row text.
Use `colorOutlineVariant` for row dividers.
Use `colorSurfaceVariant` for placeholders and containers.
Use `colorError` for error text and error states.
Use `colorPrimary` for supported and affirmative states.

Do not add a competing palette policy.
Do not infer colors from theme identifiers.
Preserve theme-pack precedence.
Preserve the black-theme dynamic-color restrictions.
Let `ColorSchemeDialog` offer `System`, `Monochrome`, preset seeds, and custom seeds.
Use an HCT hue slider and `Soft`, `Tonal`, or `Vibrant` styles for custom Monet seeds.
Hide custom seeds and Monet style toggles below Android 11 because runtime loaders require API 30.
Tint status and navigation bars with `colorSurfaceContainer` and decor scrims on Android 15+.

Triage each literal color on its own.
These literals can be intentional:

- white tint masks on images
- scrims over video and image content
- warning colors with no Material 3 role
- accent token definitions
- terminal and PDF canvas colors
- syntax and semantic data colors in code views
- icon and type-pack artwork colors

Keep an intentional literal and record the reason.
Add a test or a comment that names the reason.
Do not change icon and type-pack contracts in a theme slice.

### Modern File Icon Mode

Use `UiPrefs.fileIconStyle` to choose `Classic`, `Modern`, or `3D` file icons.
Keep `use_3d_icons` synchronized so legacy preferences continue to work.
Let an active theme pack bitmap override every built-in icon mode.

Render `Modern` icons through `FileIconModernArt` at full tile bounds with zero outer inset.
Use a corner radius of `18.75%` so `Modern` tiles match the `Classic` `6dp` square at `32dp`.
Draw folders with neutral achromatic tiles (`#4E5257` light, `#242528` dark) and a thin dark-mode rim.
Draw file categories with the six matte hues (`FOLDER`, `BLUE`, `BRONZE`, `SAGE`, `CORAL`, `SLATE`).

Use official filled Google Material Symbols Rounded vectors in `mp-ui/src/main/res/drawable/`.
The glyph files are `ic_ms_*_24.xml` under the Apache 2.0 license.
Size full glyphs at `76%` of the tile for folders, parent rows, and extensionless files.
Size upper glyphs at `69.7%` when a file shows a bottom extension strip.

Draw the extension strip over the lower `29.1%` of the tile with a `28%` darker shade.
Separate the strip from the upper glyph with a `38%` darker divider line.
Render uppercase ASCII labels (`1..4` chars) in bold white with `0.10` letter spacing.
Do not draw an extension strip on folders or on extensionless unknown files.
Show automatic extension strips for unknown `1..4` character extensions on the `SLATE` tile.

## 9. Text and Fonts

Apply the app font with `AppFont.applyTo`.
Call `AppFont.applyTo` for every programmatic text view.
Preserve bold and italic when you apply the font.
Centralize bold monospace data text in `AppFont.monoBold`.
Keep monospace text only for data text and pager text.
Keep system-font glyphs where a glyph needs the system font.
Use `FileNameTextView` for file name rows so long file names keep their extension visible.
Set `isDirectory` to `true` through `FileNameTextView.setFileName` so folders use standard end truncation.

## 10. Layout, Accessibility, and RTL

Use start and end attributes.
Do not use left and right layout attributes.
Use `paddingStart` and `paddingEnd`.
Use `layout_marginStart` and `layout_marginEnd`.
Do not use `paddingLeft` or `paddingRight`.

Keep a 48dp minimum size for every touch target.
Give every icon button a content description.
Hide a decorative icon from accessibility traversal.
Mark a duplicate icon `IMPORTANT_FOR_ACCESSIBILITY_NO`.
Do not leave an `ImageButton` without a label in a layout.
Set the toolbar navigation description explicitly if the icon is not Up.
Hide a redundant icon only if a labeled element gives the same action.

Check these cases before you claim a layout:

- light theme and dark theme and black theme
- a large font scale case
- a narrow window and a landscape window
- the keyboard open case
- the RTL layout direction case

## 11. State Restoration

Test restoration for every stateful screen.
Recreate the activity and check the restored state.
Use framework view state only if the views have identifiers.
Save id-less scroll positions in the instance bundle.
Save programmatic text values in the instance bundle.
Save selections and drafts in the instance bundle.

CAUTION: An async reload can defeat framework view state.
CAUTION: A repopulate after recreation can reset a restored scroll.

Apply a restored scroll after a populate can reach the position.
Use the LayoutManager saved state for list scroll positions.
Re-apply a restored query after an async rebuild.
Apply a restored tab at view initialization.
Keep the post-load apply as a backstop.

## 12. Strings and Localization

Put user-visible text in string resources.
Do not hard-code user-visible text in Java code.
Add the English string and the Simplified Chinese string.
Add the Arabic string for new keys in screens that have Arabic strings.
Reuse an existing key if the key has the same meaning.
Keep format arguments identical across locales.

## 13. Boundaries

Treat vendored trees as guarded trees.
Do not restyle vendored code in a first-party slice.
Change first-party chrome around vendored code only.
Add focused restoration coverage for overridden `onThemeChanged()` code.

During a domain move, move screens verbatim.
A move change can touch imports and package paths.
A move change can touch manifest entries and facade call sites.
A move change must not touch rendering or interaction code.
A moved screen keeps its open wave gates.
Rebuild a moved screen only in a slice that closes its wave.

The dex editor tree moved from `modder/hub/dexeditor` to `io.github.abdurazaaqmohammed.ui.editor.dex` on 2026-12-26.
The tree is no longer vendored.
The tree is first-party code under the editor domain.
The move ships no theme or style migration.
The moved screens stay verbatim.

## 14. Verification Per Slice

Use the Lite flavor for slice verification.
Run these verification commands.
Run only the affected instrumentation class.
Extend existing behavioral instrumentation where practical.
Do not write tests that only assert implementation strings.

```powershell
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=<fully.qualified.TestClass>"
python3 tools/check-ui-system.py --files <changed files>
git diff --check
```

Run `python3 tools/check-ui-system.py` with no flags to print the repository baseline.
The tool scans the `mp-ui` source and resource roots.

WARNING: Verify the isolated `.editorregression` package before adb install.
WARNING: Do not install a test APK over production app data.

Record the exact command in the pull request text.
Record the exit status and the test count.
Record material scope limits.
Do not claim unexecuted matrix coverage.

## 15. Definition of Done Checklist

Complete every item before you close a slice:

1. The screen uses a scaffold or a documented reason.
2. Dialogs use `BaseDialog.builder` and the builder context.
3. Fields use `MpFields` and buttons use `UiButtons`.
4. Menus use `PopupMenus.show`.
5. Feedback uses `MpFeedback.show` or a recorded retention.
6. Colors use theme tokens or a recorded intentional literal.
7. Programmatic texts use `AppFont.applyTo`.
8. Touch targets meet 48dp.
9. Icon buttons have content descriptions.
10. Layout attributes use start and end.
11. Stateful screens pass a recreation check.
12. New strings have English and Simplified Chinese values.
13. The remaining checklist names any open item for the slice.
14. The pull request text records the exact evidence.
15. `git diff --check` passes.

## 16. Anti-Patterns

Do not do these things:

- Do not write `new MaterialAlertDialogBuilder` in feature code.
- Do not write `new BottomSheetDialog` in feature code.
- Do not write `new PopupMenu` in feature code.
- Do not call `Snackbar.make` without an action or a factory reason.
- Do not call `Toast.makeText` in activity code.
- Do not hard-code chrome colors as hex literals.
- Do not infer a color from a theme identifier string.
- Do not use left and right padding attributes.
- Do not build dialog widgets with the activity context.
- Do not copy a shared helper into a feature class.
- Do not restyle a screen in a verbatim move change.
- Do not claim device coverage that you did not execute.
- Do not construct `Button` or `MaterialButton` outside `UiButtons` and the theme previews.
- Do not construct `TextInputLayout` or `TextInputEditText` outside `MpFields`.
- Do not set a bold typeface override outside `AppFont`, the canvas art owners, and the theme previews.

## 17. Central UI Ownership

All main UI lives under `ui/`.
This rule covers Activities, Fragments, Dialogs and screen interaction.
The `feature/`, `re/` and `mcp/` trees must not own main UI.
Feature code supplies data and actions through public APIs.
The UI renders that data and sends the actions back.

Compose every page from the standard components in `ui/common`.
Use the page scaffolds, `BaseActivity`, `BaseDialog`, `MpFields`, `UiButtons`,
`PopupMenus`, `MpFeedback`, `AppFont` and `ThemeRegistry`.
Build new UI from these components from the first change.
Do not hand-build a page per feature.
The component catalog lives in `docs/PUBLIC_APIS.md`.

Legacy screens in feature-owned homes move to `ui/` verbatim.
Rebuild a moved screen in a separate later slice.
Relocation is not migration. See section 13.

### Composition Enforcement

The scan enforces page composition mechanically. See AGENTS.md section 7.
`DesignRulesComplianceTest` holds three shrink-only ratchets:

- `rawButtonRatchet` at 11. Build buttons with `UiButtons`.
- `rawFieldRowRatchet` at 8. Build field rows with `MpFields`.
- `boldOverrideRatchet` at 110. Apply fonts with `AppFont.applyTo`.

A ratchet counts hand-built sites outside the exempt owners.
The owners are the theme previews, the canvas art classes, and `AppFont` internals.
Lower a ratchet constant in the same commit that removes sites.
Never raise a ratchet constant.

Add a button in one of two ways:

1. Call a `UiButtons` factory. Extend `UiButtons` with a new factory when you need a new shape. A factory call never enters the count.
2. Put a `// shortcut:` marker within 5 lines above a raw construction. State the limit and the upgrade path in the marker. The `shortcutExemptionBudget` test caps all markers at 24 lines.

Use path 1 as the default. Path 2 is a recorded escape hatch with a budget.
