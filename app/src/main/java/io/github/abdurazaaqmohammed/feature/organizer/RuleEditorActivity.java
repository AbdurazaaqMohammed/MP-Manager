package io.github.abdurazaaqmohammed.feature.organizer;

import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.Gson;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.common.components.FormPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Form editor for a single {@link OrganizerRule}: no code, just fields. */
public final class RuleEditorActivity extends BaseActivity {

    public static final String EXTRA_RULE_ID = OrganizerActivity.EXTRA_RULE_ID;
    private static final String KEY_DRAFT = "org_editor_draft";

    private static final OrganizerRule.Action[] ACTIONS = OrganizerRule.Action.values();
    private static final OrganizerRule.Conflict[] CONFLICTS = OrganizerRule.Conflict.values();
    private static final OrganizerRule.Category[] CATEGORIES = OrganizerRule.Category.values();

    /** Min-size unit labels and their byte factors, kept in one parallel pair. */
    private static final String[] SIZE_UNITS = {"B", "KB", "MB", "GB"};
    private static final long[] SIZE_FACTORS = {1L, 1024L, 1024L * 1024L, 1024L * 1024L * 1024L};

    private final Gson gson = new Gson();
    private OrganizerStore store;
    private OrganizerRule editing;
    private FormPageScaffold form;

    private TextInputLayout nameField;
    private TextInputLayout sourceField;
    private TextInputLayout patternField;
    private TextInputLayout minSizeField;
    /** Selected min-size unit: index into SIZE_UNITS / SIZE_FACTORS. */
    private int sizeUnitIndex = 0;
    private TextInputLayout daysField;
    private MaterialCheckBox recursiveCheck;
    private TextInputLayout actionField;
    private TextInputLayout targetField;
    private TextInputLayout templateField;
    private TextView renameHelp;
    private TextView renamePreview;
    private TextInputLayout conflictField;
    private View targetRow;
    private View templateRow;
    private View presetRow;
    /** One-tap type chips keyed by category, for showing the active selection. */
    private final java.util.EnumMap<OrganizerRule.Category, MaterialButton> typeChipViews =
            new java.util.EnumMap<>(OrganizerRule.Category.class);

    private int actionIndex;
    private int conflictIndex;
    private int categoryIndex;
    private boolean existingRule;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        store = new OrganizerStore(this);
        editing = resolveEditing(savedInstanceState);

        form = FormPageScaffold.bind(this, getString(
                existingRule ? R.string.organizer_edit_existing : R.string.organizer_edit_new));
        buildFields();
        fillFrom(editing);
        updateConditionalRows();
        updateRenamePreview();

        Runnable cancel = () -> {
            setResult(RESULT_CANCELED);
            finish();
        };
        form.setOnCancel(cancel);
        form.addCancelAction(getString(android.R.string.cancel), v -> cancel.run());
        form.addSaveAction(getString(R.string.organizer_save), v -> save());
    }

    private OrganizerRule resolveEditing(@Nullable Bundle savedInstanceState) {
        OrganizerRule rule = null;
        String id = getIntent() != null ? getIntent().getStringExtra(EXTRA_RULE_ID) : null;
        if (id != null) {
            for (OrganizerRule r : store.load()) {
                if (id.equals(r.id)) {
                    rule = r.copy();
                    existingRule = true;
                    break;
                }
            }
        }
        if (rule == null) {
            rule = new OrganizerRule(OrganizerStore.newId(), "", "");
        }
        // A restored draft wins over the stored rule: unsaved edits survive
        // recreation and process death.
        if (savedInstanceState != null) {
            String draft = savedInstanceState.getString(KEY_DRAFT);
            if (draft != null) {
                try {
                    OrganizerRule restored = gson.fromJson(draft, OrganizerRule.class);
                    if (restored != null && restored.id != null) rule = restored;
                } catch (Exception ignored) {
                }
            }
        }
        return rule;
    }

    private void buildFields() {
        form.addSection(getString(R.string.org_edit_basics));
        // IMPORTANT: outlinedText's label/hint are left null. The label and
        // supporting text are rendered exactly once by form.addField/addRow.
        // Passing them here as well produced duplicate labels and, in narrow
        // fields, placeholder text that wrapped over the box (issue #6).
        nameField = MpFields.outlinedText(this, null, null, false);
        form.addField(getString(R.string.org_edit_name_hint), null, nameField);
        sourceField = MpFields.outlinedText(this, null, null, false);
        attachFolderPicker(sourceField);
        form.addField(getString(R.string.org_edit_source_hint),
                getString(R.string.org_edit_pick_hint), sourceField);

        form.addSection(getString(R.string.org_edit_filter));
        patternField = MpFields.outlinedText(this, null, null, false);
        form.addField(getString(R.string.org_edit_pattern_hint),
                getString(R.string.org_edit_pattern_hint_detail), patternField);
        // Single type entry: the one-tap chips ARE the category selector now
        // (no separate dropdown). buildQuickTypeRow marks the current chip.
        form.content().addView(buildQuickTypeRow());

        // Size: a plain number with the unit shown inline on the right side of
        // the field as a drop-down (B / KB / MB / GB). No separate chip row: the
        // unit lives inside the input, saving a full line. No letters typed into
        // a numeric field — the soft keyboard only needs digits + decimal.
        minSizeField = MpFields.outlinedText(this, null, null, false);
        if (minSizeField.getEditText() != null) {
            minSizeField.getEditText().setInputType(
                    android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        }
        minSizeField.setSuffixText(SIZE_UNITS[sizeUnitIndex]);
        minSizeField.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
        minSizeField.setEndIconDrawable(R.drawable.baseline_arrow_drop_down_24);
        minSizeField.setEndIconContentDescription(getString(R.string.org_edit_size_unit));
        minSizeField.setEndIconOnClickListener(v -> showSizeUnitMenu(v));
        form.addField(getString(R.string.org_edit_minsize_hint),
                getString(R.string.org_edit_minsize_hint_detail), minSizeField);

        daysField = MpFields.outlinedText(this, null, null, false);
        if (daysField.getEditText() != null) {
            daysField.getEditText().setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        }
        form.addField(getString(R.string.org_edit_days_hint),
                getString(R.string.org_edit_days_hint_detail), daysField);

        recursiveCheck = MpFields.checkBox(this,
                getString(R.string.org_edit_recursive), editing.recursive, null);
        LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        checkParams.topMargin = UiButtons.dp(this, 8);
        form.content().addView(recursiveCheck, checkParams);

        form.addSection(getString(R.string.org_edit_action));
        String[] actionLabels = new String[ACTIONS.length];
        for (int i = 0; i < ACTIONS.length; i++) actionLabels[i] = actionDisplayName(ACTIONS[i]);
        actionField = MpFields.exposedSelect(this, null,
                actionLabels, Math.max(0, actionIndex(editing.action)), index -> {
                    actionIndex = index;
                    updateConditionalRows();
                });
        form.addField(getString(R.string.org_edit_action),
                getString(R.string.org_edit_action_hint), actionField);

        targetField = MpFields.outlinedText(this, null, null, false);
        attachFolderPicker(targetField);
        targetRow = form.addField(getString(R.string.org_edit_target_hint),
                getString(R.string.org_edit_pick_hint), targetField);

        // Rename block: explicit input-mode toggle + one field + live preview.
        // Built manually (not via addRow) so the mode switch can update its own
        // help text without duplicating labels.
        templateRow = buildRenameBlock();
        form.content().addView(templateRow);

        String[] conflictLabels = new String[CONFLICTS.length];
        for (int i = 0; i < CONFLICTS.length; i++) conflictLabels[i] = conflictDisplayName(CONFLICTS[i]);
        conflictField = MpFields.exposedSelect(this, null,
                conflictLabels, Math.max(0, conflictIndex(editing.conflict)), index -> conflictIndex = index);
        form.addField(getString(R.string.org_edit_conflict), null, conflictField);
    }

    /** Build the whole rename editor: label, template input, help, preview, presets. */
    private View buildRenameBlock() {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(0, UiButtons.dp(this, 8), 0, UiButtons.dp(this, 8));

        TextView label = new TextView(this);
        label.setText(R.string.org_edit_template_hint);
        label.setTextSize(15f);
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(label);
        block.addView(label, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        templateField = MpFields.outlinedText(this, null, null, false);
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fieldParams.topMargin = UiButtons.dp(this, 8);
        block.addView(templateField, fieldParams);
        if (templateField.getEditText() != null) {
            templateField.getEditText().addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void afterTextChanged(Editable s) { updateRenamePreview(); }
            });
        }

        renameHelp = new TextView(this);
        renameHelp.setText(R.string.org_edit_template_vars);
        renameHelp.setTextSize(12f);
        renameHelp.setTextColor(MaterialColors.getColor(renameHelp,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        renameHelp.setPadding(0, UiButtons.dp(this, 4), 0, 0);
        AppFont.applyTo(renameHelp);
        block.addView(renameHelp, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        renamePreview = new TextView(this);
        renamePreview.setTextSize(13f);
        renamePreview.setTextColor(MaterialColors.getColor(renamePreview,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        renamePreview.setPadding(UiButtons.dp(this, 10), UiButtons.dp(this, 10),
                UiButtons.dp(this, 10), UiButtons.dp(this, 10));
        renamePreview.setBackgroundColor(MaterialColors.getColor(renamePreview,
                com.google.android.material.R.attr.colorSurfaceVariant));
        AppFont.applyTo(renamePreview);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        previewParams.topMargin = UiButtons.dp(this, 6);
        block.addView(renamePreview, previewParams);

        // Preset chips insert a ready-made template.
        presetRow = buildRenamePresetRow();
        block.addView(presetRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return block;
    }

    /** A small caption placed above a horizontal chip row. */
    private LinearLayout titledChipRow(int titleRes, LinearLayout chips) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        TextView caption = new TextView(this);
        caption.setText(titleRes);
        caption.setTextSize(12f);
        caption.setPadding(0, UiButtons.dp(this, 2), 0, 0);
        AppFont.applyTo(caption);
        wrapper.addView(caption, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.addView(chips);
        wrapper.addView(scroller, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return wrapper;
    }

    /**
     * The single type selector: one-tap chips set the category directly (the
     * old dropdown is gone). The active chip is visibly checked so the current
     * filter is always clear. One source of truth ({@link OrganizerRule#extensionsOf});
     * the pattern field stays an independent name/wildcard filter.
     */
    private View buildQuickTypeRow() {
        OrganizerRule.Category[] quickTypes = {
                OrganizerRule.Category.IMAGE,
                OrganizerRule.Category.VIDEO,
                OrganizerRule.Category.AUDIO,
                OrganizerRule.Category.DOCUMENT,
                OrganizerRule.Category.ARCHIVE,
                OrganizerRule.Category.APK
        };
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, UiButtons.dp(this, 4), 0, UiButtons.dp(this, 4));
        typeChipViews.clear();
        for (OrganizerRule.Category c : quickTypes) {
            MaterialButton chip = UiButtons.create(this, categoryLabel(c), UiButtons.Variant.OUTLINED);
            chip.setMinimumHeight(UiButtons.dp(this, 36));
            chip.setMinHeight(UiButtons.dp(this, 36));
            chip.setCheckable(true);
            chip.setOnClickListener(v -> selectCategory(c, true));
            typeChipViews.put(c, chip);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cp.setMarginEnd(UiButtons.dp(this, 6));
            row.addView(chip, cp);
        }
        MaterialButton clear = UiButtons.create(this,
                getString(R.string.org_quick_type_clear), UiButtons.Variant.TEXT);
        clear.setMinimumHeight(UiButtons.dp(this, 36));
        clear.setCheckable(true);
        clear.setOnClickListener(v -> selectCategory(OrganizerRule.Category.ALL, true));
        typeChipViews.put(OrganizerRule.Category.ALL, clear);
        row.addView(clear, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return titledChipRow(R.string.org_quick_types, row);
    }

    /** Highlight a chip only (used when restoring a saved rule; keep its pattern). */
    private void selectCategory(OrganizerRule.Category c) {
        selectCategory(c, false);
    }

    /**
     * Select a broad type from a one-tap chip. When {@code fillPattern} is true,
     * also write the matching wildcard list into the pattern field so the user
     * can see exactly which extensions are covered — built from the same table
     * the executor filters on ({@link OrganizerRule#patternForCategory}), so the
     * visible text and the actual category condition never disagree.
     */
    private void selectCategory(OrganizerRule.Category c, boolean fillPattern) {
        categoryIndex = categoryIndex(c);
        for (java.util.Map.Entry<OrganizerRule.Category, MaterialButton> e : typeChipViews.entrySet()) {
            e.getValue().setChecked(e.getKey() == c);
        }
        if (fillPattern && patternField.getEditText() != null) {
            patternField.getEditText().setText(OrganizerRule.patternForCategory(c));
        }
    }

    /** Drop-down anchored to the field's end icon for picking B / KB / MB / GB. */
    private void showSizeUnitMenu(View anchor) {
        PopupMenus.show(anchor, menu -> {
            for (int i = 0; i < SIZE_UNITS.length; i++) {
                menu.add(android.view.Menu.NONE, i, i, SIZE_UNITS[i]);
            }
        }, item -> {
            selectSizeUnit(item.getItemId());
            return true;
        });
    }

    /** Select one min-size unit and show it as the field's inline suffix. */
    private void selectSizeUnit(int index) {
        sizeUnitIndex = index >= 0 && index < SIZE_UNITS.length ? index : 0;
        if (minSizeField != null) minSizeField.setSuffixText(SIZE_UNITS[sizeUnitIndex]);
    }

    /** Row of rename preset chips that insert a ready-made template. */
    private View buildRenamePresetRow() {
        String[][] presets = {
                {getString(R.string.org_rename_preset_keep), "{name}.{ext}"},
                {getString(R.string.org_rename_preset_index), "{name}_{index}.{ext}"},
                {getString(R.string.org_rename_preset_date), "{date}_{name}.{ext}"}
        };
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, UiButtons.dp(this, 4), 0, UiButtons.dp(this, 4));
        for (String[] preset : presets) {
            MaterialButton chip = UiButtons.create(this, preset[0], UiButtons.Variant.OUTLINED);
            chip.setMinimumHeight(UiButtons.dp(this, 36));
            chip.setMinHeight(UiButtons.dp(this, 36));
            chip.setOnClickListener(v -> {
                if (templateField.getEditText() != null) {
                    templateField.getEditText().setText(preset[1]);
                }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cp.setMarginEnd(UiButtons.dp(this, 6));
            row.addView(chip, cp);
        }
        return titledChipRow(R.string.org_rename_presets, row);
    }

    /** Refresh the live, per-file "before → after" preview under the name field. */
    private void updateRenamePreview() {
        if (renamePreview == null || templateField == null) return;
        boolean rename = actionForIndex(actionIndex) == OrganizerRule.Action.RENAME;
        if (!rename) { renamePreview.setVisibility(View.GONE); return; }
        renamePreview.setVisibility(View.VISIBLE);
        String template = textOf(templateField);
        // An empty template is valid: renameFor() falls back to the default.
        // Show that exact fallback so preview and execution never disagree.
        String[] samples = {"IMG_20240101_001.jpg", "IMG_20240101_002.jpg", "report.pdf"};
        StringBuilder sb = new StringBuilder(getString(R.string.org_rename_preview_title)).append('\n');
        for (int i = 0; i < samples.length; i++) {
            String result = OrganizerRule.renameFor(samples[i], template, i + 1);
            sb.append(getString(R.string.org_rename_preview_line, samples[i], result));
            if (i < samples.length - 1) sb.append('\n');
        }
        renamePreview.setText(sb.toString());
    }

    private void fillFrom(OrganizerRule r) {
        actionIndex = Math.max(0, actionIndex(r.action));
        conflictIndex = Math.max(0, conflictIndex(r.conflict));
        // Pre-fill the two optional numeric fields with 0 (= no limit) so they
        // are never blank; a saved rule keeps its own value. For size, split the
        // stored bytes into a friendly value + unit (e.g. 10485760 -> 10 MB).
        long bytes = Math.max(0, r.minSizeBytes);
        int unit = pickSizeUnit(bytes);
        selectSizeUnit(unit);
        if (minSizeField.getEditText() != null) {
            minSizeField.getEditText().setText(sizeValueText(bytes, unit));
        }
        if (daysField.getEditText() != null) {
            daysField.getEditText().setText(String.valueOf(Math.max(0, r.modifiedWithinDays)));
        }
        if (r.name != null && nameField.getEditText() != null) nameField.getEditText().setText(r.name);
        if (r.sourceDir != null && sourceField.getEditText() != null) {
            sourceField.getEditText().setText(r.sourceDir);
        }
        // Pattern is the single source of truth for type filtering. Older
        // rules may carry only a category (no pattern): migrate them into an
        // explicit wildcard list so the field shows exactly what will run.
        OrganizerRule.Category storedCat = r.category == null
                ? OrganizerRule.Category.ALL : r.category;
        String pattern = r.pattern == null ? "" : r.pattern;
        if (pattern.trim().isEmpty() && storedCat != OrganizerRule.Category.ALL) {
            pattern = OrganizerRule.patternForCategory(storedCat);
        }
        if (patternField.getEditText() != null) patternField.getEditText().setText(pattern);
        recursiveCheck.setChecked(r.recursive);
        if (r.targetDir != null && targetField.getEditText() != null) {
            targetField.getEditText().setText(r.targetDir);
        }
        if (r.renameTemplate != null && templateField.getEditText() != null) {
            templateField.getEditText().setText(r.renameTemplate);
        }
        // Highlight the chip whose extension list matches this pattern (if any).
        // This keeps the visible selection in sync even for rules whose type
        // is expressed purely as a custom pattern.
        selectCategory(categoryForPattern(pattern));
    }

    /** Find the broad category whose generated pattern equals {@code pattern}. */
    private static OrganizerRule.Category categoryForPattern(String pattern) {
        if (pattern == null || pattern.trim().isEmpty()) return OrganizerRule.Category.ALL;
        for (OrganizerRule.Category c : CATEGORIES) {
            if (c != OrganizerRule.Category.ALL && OrganizerRule.patternForCategory(c).equals(pattern)) {
                return c;
            }
        }
        return OrganizerRule.Category.ALL; // custom pattern: no chip highlighted
    }

    private void updateConditionalRows() {
        OrganizerRule.Action action = actionForIndex(actionIndex);
        boolean target = action == OrganizerRule.Action.MOVE || action == OrganizerRule.Action.COPY;
        boolean rename = action == OrganizerRule.Action.RENAME;
        targetRow.setVisibility(target ? View.VISIBLE : View.GONE);
        templateRow.setVisibility(rename ? View.VISIBLE : View.GONE);
        if (presetRow != null) {
            presetRow.setVisibility(rename ? View.VISIBLE : View.GONE);
        }
        conflictField.setEnabled(target || rename);
        updateRenamePreview();
    }

    private static OrganizerRule.Action actionForIndex(int index) {
        if (index < 0 || index >= ACTIONS.length) return OrganizerRule.Action.MOVE;
        return ACTIONS[index];
    }

    private static int actionIndex(OrganizerRule.Action a) {
        if (a == null) return 0;
        for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i] == a) return i;
        return 0;
    }

    private static int conflictIndex(OrganizerRule.Conflict c) {
        if (c == null) return 0;
        for (int i = 0; i < CONFLICTS.length; i++) if (CONFLICTS[i] == c) return i;
        return 0;
    }

    private String textOf(TextInputLayout field) {
        return field.getEditText() == null ? "" : field.getEditText().getText().toString().trim();
    }

    private void readInto(OrganizerRule r) {
        r.name = textOf(nameField);
        r.sourceDir = textOf(sourceField);
        r.pattern = textOf(patternField);
        // A non-empty pattern already fully describes the type filter; keeping
        // a category too would AND two conditions and silently drop extensions
        // the user typed. So only fall back to the category chip when the
        // pattern is empty (i.e. the user picked "clear / all types").
        OrganizerRule.Category chipCategory = CATEGORIES[categoryIndex < 0
                || categoryIndex >= CATEGORIES.length ? 0 : categoryIndex];
        r.category = r.pattern.isEmpty() ? chipCategory : OrganizerRule.Category.ALL;
        // The field holds a plain number; the unit chip supplies the factor.
        double value = parseDouble(textOf(minSizeField));
        int unit = sizeUnitIndex >= 0 && sizeUnitIndex < SIZE_FACTORS.length ? sizeUnitIndex : 0;
        r.minSizeBytes = value <= 0 ? 0 : (long) Math.round(value * SIZE_FACTORS[unit]);
        r.modifiedWithinDays = parseInt(textOf(daysField));
        r.recursive = recursiveCheck.isChecked();
        r.action = actionForIndex(actionIndex);
        r.conflict = CONFLICTS[conflictIndex < 0 || conflictIndex >= CONFLICTS.length
                ? 0 : conflictIndex];
        r.targetDir = r.needsTargetDir() ? textOf(targetField) : null;
        r.renameTemplate = r.action == OrganizerRule.Action.RENAME ? textOf(templateField) : null;
    }

    private static int categoryIndex(OrganizerRule.Category c) {
        if (c == null) return 0;
        for (int i = 0; i < CATEGORIES.length; i++) if (CATEGORIES[i] == c) return i;
        return 0;
    }

    private String categoryLabel(OrganizerRule.Category c) {
        if (c == null) return getString(R.string.org_category_all);
        return switch (c) {
            case ALL -> getString(R.string.org_category_all);
            case IMAGE -> getString(R.string.org_category_image);
            case VIDEO -> getString(R.string.org_category_video);
            case AUDIO -> getString(R.string.org_category_audio);
            case DOCUMENT -> getString(R.string.org_category_document);
            case ARCHIVE -> getString(R.string.org_category_archive);
            case APK -> getString(R.string.org_category_apk);
        };
    }

    private String actionDisplayName(OrganizerRule.Action a) {
        if (a == null) return getString(R.string.organizer_action_move);
        return switch (a) {
            case MOVE -> getString(R.string.organizer_action_move);
            case COPY -> getString(R.string.organizer_action_copy);
            case RENAME -> getString(R.string.organizer_action_rename);
            case DELETE -> getString(R.string.organizer_action_delete);
        };
    }

    private String conflictDisplayName(OrganizerRule.Conflict c) {
        if (c == null) return getString(R.string.organizer_conflict_skip);
        return switch (c) {
            case SKIP -> getString(R.string.organizer_conflict_skip);
            case OVERWRITE -> getString(R.string.organizer_conflict_overwrite);
            case AUTO_RENAME -> getString(R.string.organizer_conflict_auto_rename);
        };
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    private static double parseDouble(String s) {
        try { return Double.parseDouble(s); } catch (Exception e) { return 0; }
    }

    /** Pick the largest unit whose value is still >= 1 (e.g. 1536 -> 1.5 KB). */
    private static int pickSizeUnit(long bytes) {
        if (bytes <= 0) return 0; // B, value 0
        for (int i = SIZE_FACTORS.length - 1; i >= 0; i--) {
            if (bytes >= SIZE_FACTORS[i]) return i;
        }
        return 0;
    }

    /** Format the value for the chosen unit, trimming trailing zeros. */
    private static String sizeValueText(long bytes, int unit) {
        if (unit < 0 || unit >= SIZE_FACTORS.length) unit = 0;
        double v = bytes / (double) SIZE_FACTORS[unit];
        if (v == Math.rint(v) && v < 1_000_000_000L) return String.valueOf((long) v);
        String s = String.format(java.util.Locale.US, "%.4f", v);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /** Attach a folder-picker end icon that fills the field with the chosen path. */
    private void attachFolderPicker(TextInputLayout field) {
        field.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
        field.setEndIconDrawable(R.drawable.folder_24px);
        field.setEndIconContentDescription(getString(R.string.org_edit_pick_folder));
        field.setEndIconOnClickListener(v -> {
            try {
                FilePickerDialog.Properties props = new FilePickerDialog.Properties();
                props.selection_mode = FilePickerDialog.SINGLE_MODE;
                props.selection_type = FilePickerDialog.DIR_SELECT;
                props.root = Environment.getExternalStorageDirectory();
                String current = field.getEditText() == null ? null
                        : field.getEditText().getText().toString().trim();
                if (current != null && !current.isEmpty()) {
                    java.io.File start = new java.io.File(current);
                    if (start.exists()) props.offset = start;
                }
                props.preferenceKey = "organizer_picker_last_dir";
                FilePickerDialog picker = new FilePickerDialog(this, props);
                picker.setTitle(getString(R.string.org_edit_pick_folder));
                picker.setDialogSelectionListener(files -> {
                    if (files != null && files.length > 0 && files[0] != null
                            && field.getEditText() != null) {
                        field.getEditText().setText(files[0]);
                    }
                });
                picker.show();
            } catch (Throwable ignored) {
                // Picker is optional; manual typing still works.
            }
        });
    }

    private void save() {
        OrganizerRule draft = editing.copy();
        readInto(draft);
        boolean valid = form.validate(
                FormPageScaffold.FieldCheck.of(nameField,
                        !draft.name.isEmpty(), getString(R.string.organizer_need_name)),
                FormPageScaffold.FieldCheck.of(sourceField,
                        !draft.sourceDir.isEmpty(), getString(R.string.organizer_need_source)),
                FormPageScaffold.FieldCheck.of(targetField,
                        !draft.needsTargetDir() || !draft.targetDir.isEmpty(),
                        getString(R.string.organizer_need_target)));
        // No template check: an empty RENAME template uses the safe default
        // {name}_{index}.{ext}, and the live preview shows exactly that result.
        if (!valid) return;
        editing = draft;
        store.upsert(editing);
        setResult(RESULT_OK);
        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        OrganizerRule draft = editing.copy();
        readInto(draft);
        outState.putString(KEY_DRAFT, gson.toJson(draft));
    }
}
