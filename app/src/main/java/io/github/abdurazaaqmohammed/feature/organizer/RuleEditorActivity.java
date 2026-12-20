package io.github.abdurazaaqmohammed.feature.organizer;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.Gson;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.FormPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Form editor for a single {@link OrganizerRule}: no code, just fields. */
public final class RuleEditorActivity extends BaseActivity {

    public static final String EXTRA_RULE_ID = OrganizerActivity.EXTRA_RULE_ID;
    private static final String KEY_DRAFT = "org_editor_draft";

    private static final OrganizerRule.Action[] ACTIONS = OrganizerRule.Action.values();
    private static final OrganizerRule.Conflict[] CONFLICTS = OrganizerRule.Conflict.values();

    private final Gson gson = new Gson();
    private OrganizerStore store;
    private OrganizerRule editing;
    private FormPageScaffold form;

    private TextInputLayout nameField;
    private TextInputLayout sourceField;
    private TextInputLayout patternField;
    private TextInputLayout minSizeField;
    private TextInputLayout daysField;
    private MaterialCheckBox recursiveCheck;
    private TextInputLayout actionField;
    private TextInputLayout targetField;
    private TextInputLayout templateField;
    private TextInputLayout conflictField;
    private View targetRow;
    private View templateRow;

    private int actionIndex;
    private int conflictIndex;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        store = new OrganizerStore(this);
        editing = resolveEditing(savedInstanceState);

        form = FormPageScaffold.bind(this, getString(
                isExisting() ? R.string.organizer_edit_existing : R.string.organizer_edit_new));
        buildFields();
        fillFrom(editing);
        updateConditionalRows();

        Runnable cancel = () -> {
            setResult(RESULT_CANCELED);
            finish();
        };
        form.setOnCancel(cancel);
        form.addCancelAction(getString(android.R.string.cancel), v -> cancel.run());
        form.addSaveAction(getString(R.string.organizer_save), v -> save());
    }

    private boolean isExisting() {
        return getIntent() != null && getIntent().getStringExtra(EXTRA_RULE_ID) != null;
    }

    private OrganizerRule resolveEditing(@Nullable Bundle savedInstanceState) {
        OrganizerRule rule = null;
        String id = getIntent() != null ? getIntent().getStringExtra(EXTRA_RULE_ID) : null;
        if (id != null) {
            for (OrganizerRule r : store.load()) {
                if (id.equals(r.id)) {
                    rule = r.copy();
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
        nameField = MpFields.outlinedText(this, getString(R.string.org_edit_name_hint), null, false);
        form.addField(getString(R.string.org_edit_name_hint), null, nameField);
        sourceField = MpFields.outlinedText(this, getString(R.string.org_edit_source_hint), null, false);
        form.addField(getString(R.string.org_edit_source_hint), null, sourceField);

        form.addSection(getString(R.string.org_edit_filter));
        patternField = MpFields.outlinedText(this, getString(R.string.org_edit_pattern_hint), null, false);
        form.addField(getString(R.string.org_edit_pattern_hint), null, patternField);

        LinearLayout sizeRow = new LinearLayout(this);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        minSizeField = MpFields.outlinedText(this, getString(R.string.org_edit_minsize_hint), null, false);
        if (minSizeField.getEditText() != null) {
            minSizeField.getEditText().setInputType(
                    android.text.InputType.TYPE_CLASS_NUMBER);
        }
        daysField = MpFields.outlinedText(this, getString(R.string.org_edit_days_hint), null, false);
        if (daysField.getEditText() != null) {
            daysField.getEditText().setInputType(
                    android.text.InputType.TYPE_CLASS_NUMBER);
        }
        LinearLayout.LayoutParams halfLeft = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        halfLeft.setMarginEnd(UiButtons.dp(this, 6));
        LinearLayout.LayoutParams halfRight = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        halfRight.setMarginStart(UiButtons.dp(this, 6));
        sizeRow.addView(minSizeField, halfLeft);
        sizeRow.addView(daysField, halfRight);
        LinearLayout.LayoutParams sizeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sizeParams.topMargin = UiButtons.dp(this, 8);
        form.content().addView(sizeRow, sizeParams);

        recursiveCheck = MpFields.checkBox(this,
                getString(R.string.org_edit_recursive), editing.recursive, null);
        LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        checkParams.topMargin = UiButtons.dp(this, 8);
        form.content().addView(recursiveCheck, checkParams);

        form.addSection(getString(R.string.org_edit_action));
        String[] actionLabels = new String[ACTIONS.length];
        for (int i = 0; i < ACTIONS.length; i++) actionLabels[i] = OrganizerRule.actionLabel(ACTIONS[i]);
        actionField = MpFields.exposedSelect(this, getString(R.string.org_edit_action),
                actionLabels, Math.max(0, actionIndex(editing.action)), index -> {
                    actionIndex = index;
                    updateConditionalRows();
                });
        form.addField(getString(R.string.org_edit_action),
                getString(R.string.org_edit_action_hint), actionField);

        targetField = MpFields.outlinedText(this, getString(R.string.org_edit_target_hint), null, false);
        targetRow = form.addField(getString(R.string.org_edit_target_hint), null, targetField);

        templateField = MpFields.outlinedText(this, getString(R.string.org_edit_template_hint), null, false);
        templateRow = form.addField(getString(R.string.org_edit_template_hint),
                getString(R.string.org_edit_template_vars), templateField);

        String[] conflictLabels = new String[CONFLICTS.length];
        for (int i = 0; i < CONFLICTS.length; i++) conflictLabels[i] = CONFLICTS[i].name();
        conflictField = MpFields.exposedSelect(this, getString(R.string.org_edit_conflict),
                conflictLabels, Math.max(0, conflictIndex(editing.conflict)), index -> conflictIndex = index);
        form.addField(getString(R.string.org_edit_conflict), null, conflictField);
    }

    private void fillFrom(OrganizerRule r) {
        actionIndex = Math.max(0, actionIndex(r.action));
        conflictIndex = Math.max(0, conflictIndex(r.conflict));
        if (r.name != null && nameField.getEditText() != null) nameField.getEditText().setText(r.name);
        if (r.sourceDir != null && sourceField.getEditText() != null) {
            sourceField.getEditText().setText(r.sourceDir);
        }
        if (r.pattern != null && patternField.getEditText() != null) {
            patternField.getEditText().setText(r.pattern);
        }
        if (r.minSizeBytes > 0 && minSizeField.getEditText() != null) {
            minSizeField.getEditText().setText(String.valueOf(r.minSizeBytes));
        }
        if (r.modifiedWithinDays > 0 && daysField.getEditText() != null) {
            daysField.getEditText().setText(String.valueOf(r.modifiedWithinDays));
        }
        recursiveCheck.setChecked(r.recursive);
        if (r.targetDir != null && targetField.getEditText() != null) {
            targetField.getEditText().setText(r.targetDir);
        }
        if (r.renameTemplate != null && templateField.getEditText() != null) {
            templateField.getEditText().setText(r.renameTemplate);
        }
    }

    private void updateConditionalRows() {
        OrganizerRule.Action action = actionForIndex(actionIndex);
        boolean target = action == OrganizerRule.Action.MOVE || action == OrganizerRule.Action.COPY;
        boolean rename = action == OrganizerRule.Action.RENAME;
        targetRow.setVisibility(target ? View.VISIBLE : View.GONE);
        templateRow.setVisibility(rename ? View.VISIBLE : View.GONE);
        conflictField.setEnabled(target || rename);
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
        r.minSizeBytes = parseLong(textOf(minSizeField));
        r.modifiedWithinDays = parseInt(textOf(daysField));
        r.recursive = recursiveCheck.isChecked();
        r.action = actionForIndex(actionIndex);
        r.conflict = CONFLICTS[conflictIndex < 0 || conflictIndex >= CONFLICTS.length
                ? 0 : conflictIndex];
        r.targetDir = r.needsTargetDir() ? textOf(targetField) : null;
        r.renameTemplate = r.action == OrganizerRule.Action.RENAME ? textOf(templateField) : null;
    }

    private static long parseLong(String s) {
        try { return Long.parseLong(s); } catch (Exception e) { return 0; }
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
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
                        getString(R.string.organizer_need_target)),
                FormPageScaffold.FieldCheck.of(templateField,
                        draft.action != OrganizerRule.Action.RENAME
                                || (draft.renameTemplate != null && !draft.renameTemplate.isEmpty()),
                        getString(R.string.organizer_need_template)));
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
