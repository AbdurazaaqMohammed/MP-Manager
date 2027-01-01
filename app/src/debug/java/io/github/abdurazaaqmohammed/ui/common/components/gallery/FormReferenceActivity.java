package io.github.abdurazaaqmohammed.ui.common.components.gallery;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.FormPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;

/**
 * Debug-only reference form for {@link FormPageScaffold}.
 *
 * <p>Declared only in {@code src/debug/AndroidManifest.xml}. It keeps a dummy
 * in-memory draft, validates real outlined fields, focuses the first invalid
 * editor and returns a small dummy result to its caller. Nothing here reads or
 * writes production settings.
 */
public class FormReferenceActivity extends BaseActivity {

    public static final String EXTRA_NAME = "form_name";
    public static final String EXTRA_NOTE = "form_note";
    public static final String EXTRA_COUNT = "form_count";
    public static final String EXTRA_CATEGORY = "form_category";
    public static final String EXTRA_INCLUDE = "form_include";

    private static final CharSequence[] CATEGORIES = {"Standard", "Detailed", "Compact"};
    private static final int COUNT_MIN = 1;
    private static final int COUNT_MAX = 99;

    // Debug-only review fixture (locale/font scale only), shared with the
    // component gallery so the form can be reviewed at RTL/large fonts.
    public static void setReviewConfiguration(@Nullable Configuration configuration) {
        ReviewConfiguration.set(configuration);
    }

    @Override
    public void applyOverrideConfiguration(Configuration overrideConfiguration) {
        ReviewConfiguration.applyTo(overrideConfiguration);
        super.applyOverrideConfiguration(overrideConfiguration);
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(ReviewConfiguration.wrap(base));
    }

    private FormPageScaffold scaffold;
    private TextInputLayout nameField;
    private TextInputLayout noteField;
    private TextInputLayout countField;
    private TextInputLayout choiceField;
    private MaterialCheckBox includeBox;

    private int choiceIndex;
    private boolean include = true;
    @Nullable private Intent savedResult;
    private int lastResultCode = Activity.RESULT_CANCELED;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (ReviewConfiguration.current() != null) {
            getWindow().getDecorView().setLayoutDirection(ReviewConfiguration.layoutDirection());
        }
        scaffold = FormPageScaffold.bind(this, "Form reference");
        scaffold.setOnCancel(this::cancel);

        addDetailsSection();
        addOptionsSection();
        addActions();

        if (savedInstanceState != null) {
            restoreDraft(savedInstanceState);
        } else {
            pushDefaults();
        }
    }

    private void addDetailsSection() {
        scaffold.addSection("Details");

        nameField = MpFields.outlinedText(this, "Name", "Required", false);
        nameField.setTag("form_name");
        // Field IDs are generated per construction. The reference activity
        // owns restoration explicitly, so the framework must not cross-fill
        // these subtrees by ID.
        nameField.setSaveFromParentEnabled(false);
        scaffold.addField("Display name", "Required before saving", nameField);

        noteField = MpFields.outlinedText(this, "Notes", "Optional", true);
        noteField.setTag("form_note");
        noteField.setSaveFromParentEnabled(false);
        scaffold.addField("Additional notes", "Multiline draft, not persisted", noteField);

        countField = MpFields.outlinedText(this, "Count", "1 to 99", false);
        countField.setTag("form_count");
        countField.setSaveFromParentEnabled(false);
        EditText countInput = countField.getEditText();
        if (countInput != null) countInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        scaffold.addField("Item count", "A number from " + COUNT_MIN + " to " + COUNT_MAX, countField);
    }

    private void addOptionsSection() {
        scaffold.addSection("Options");

        choiceField = MpFields.exposedSelect(this, "Category", CATEGORIES, choiceIndex,
                index -> choiceIndex = index);
        choiceField.setTag("form_choice");
        choiceField.setSaveFromParentEnabled(false);
        scaffold.addField("Grouping", "Select-only exposed dropdown", choiceField);

        includeBox = MpFields.checkBox(this, "Include in summary", include,
                value -> include = value);
        includeBox.setTag("form_include");
        scaffold.addRow("Summary", "Checkbox control", includeBox);
    }

    private void addActions() {
        scaffold.addCancelAction("Cancel", v -> cancel()).setTag("form_cancel");
        scaffold.addSaveAction("Save", v -> save()).setTag("form_save");
    }

    /**
     * Real save path: validation first, then a dummy result to the caller.
     * A failed validation neither finishes nor writes a result.
     */
    public void save() {
        if (isFinishing()) return;
        String name = textOf(nameField);
        String countText = textOf(countField).trim();
        int count = parseCount(countText);
        boolean valid = scaffold.validate(
                FormPageScaffold.FieldCheck.of(nameField, !name.trim().isEmpty(),
                        "Enter a name"),
                FormPageScaffold.FieldCheck.of(countField,
                        count >= COUNT_MIN && count <= COUNT_MAX,
                        "Enter a number from " + COUNT_MIN + " to " + COUNT_MAX));
        if (!valid) return;

        Intent result = new Intent()
                // Keep the draft as typed; only validation ignores surrounding space.
                .putExtra(EXTRA_NAME, name)
                .putExtra(EXTRA_NOTE, textOf(noteField))
                .putExtra(EXTRA_COUNT, count)
                .putExtra(EXTRA_CATEGORY, CATEGORIES[choiceIndex].toString())
                .putExtra(EXTRA_INCLUDE, includeBox.isChecked());
        savedResult = result;
        lastResultCode = Activity.RESULT_OK;
        setResult(Activity.RESULT_OK, result);
        finish();
    }

    /** Cancel/up path: discard the draft and report a canceled result. */
    public void cancel() {
        if (isFinishing()) return;
        savedResult = null;
        lastResultCode = Activity.RESULT_CANCELED;
        setResult(Activity.RESULT_CANCELED);
        finish();
    }

    private void pushDefaults() {
        choiceIndex = 0;
        setChoice(choiceIndex);
        if (includeBox != null) includeBox.setChecked(include);
    }

    /** In-memory draft used by onSaveInstanceState and recreation checks. */
    @NonNull
    public Bundle captureDraft() {
        Bundle state = new Bundle();
        state.putString("name", textOf(nameField));
        state.putString("notes", textOf(noteField));
        state.putString("count", textOf(countField));
        state.putInt("choice", choiceIndex);
        state.putBoolean("include", includeBox != null && includeBox.isChecked());
        // Validation feedback is form state too: preserve the visible errors
        // across recreation without stealing focus or re-validating.
        state.putString("name_error", textOf(nameField.getError()));
        state.putString("count_error", textOf(countField.getError()));
        return state;
    }

    /** Restores the captured in-memory draft; no SharedPreferences are touched. */
    public void restoreDraft(@NonNull Bundle state) {
        setText(nameField, state.getString("name", ""));
        setText(noteField, state.getString("notes", ""));
        setText(countField, state.getString("count", ""));
        choiceIndex = clampChoice(state.getInt("choice", 0));
        setChoice(choiceIndex);
        include = state.getBoolean("include", true);
        if (includeBox != null) includeBox.setChecked(include);
        restoreError(nameField, state.getString("name_error"));
        restoreError(countField, state.getString("count_error"));
    }

    private static void restoreError(@NonNull TextInputLayout field, @Nullable String message) {
        if (message != null && !message.isEmpty()) MpFields.setError(field, message);
    }

    private static void setText(@NonNull TextInputLayout field, @Nullable String value) {
        EditText editor = field.getEditText();
        if (editor != null) editor.setText(value == null ? "" : value);
    }

    private void setChoice(int index) {
        MaterialAutoCompleteTextView input = choiceInput();
        if (input != null && index >= 0 && index < CATEGORIES.length) {
            input.setText(CATEGORIES[index], false);
        }
    }

    @Nullable
    private MaterialAutoCompleteTextView choiceInput() {
        return choiceField != null && choiceField.getEditText() instanceof MaterialAutoCompleteTextView input
                ? input : null;
    }

    private static int clampChoice(int index) {
        return index >= 0 && index < CATEGORIES.length ? index : 0;
    }

    private static String textOf(@Nullable TextInputLayout layout) {
        if (layout == null) return "";
        EditText editor = layout.getEditText();
        return editor == null || editor.getText() == null ? "" : editor.getText().toString();
    }

    @Nullable
    private static String textOf(@Nullable CharSequence value) {
        return value == null ? null : value.toString();
    }

    private static int parseCount(@Nullable String value) {
        if (value == null || value.isEmpty()) return -1;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (scaffold != null) outState.putAll(captureDraft());
    }

    @Nullable
    public FormPageScaffold scaffold() {
        return scaffold;
    }

    /** The dummy result this screen passed to {@code setResult}, if any. */
    @Nullable
    public Intent savedResult() {
        return savedResult;
    }

    /**
     * Result code passed to {@code setResult}; exposed because {@link Activity}
     * has no public result getter for instrumentation.
     */
    public int lastResultCode() {
        return lastResultCode;
    }

    @Nullable
    public View findTagged(@NonNull String tag) {
        return scaffold == null ? null : findTagged(scaffold.root(), tag);
    }

    @Nullable
    private static View findTagged(@Nullable View root, @NonNull String tag) {
        if (root == null) return null;
        if (tag.equals(root.getTag())) return root;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findTagged(group.getChildAt(i), tag);
                if (found != null) return found;
            }
        }
        return null;
    }
}
