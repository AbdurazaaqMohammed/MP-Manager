package io.github.abdurazaaqmohammed.ui.common.components;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;

/**
 * Composition-only page structure for edit forms.
 *
 * <p>It reuses {@link SettingsPageScaffold} for the toolbar, scroll container,
 * gutters, accessible row labels, footer bar and the existing
 * {@code BaseActivity}-owned system-bar/IME insets instead of duplicating that
 * structure. On top of it a form adds:
 *
 * <ul>
 *   <li>a toolbar up-navigation affordance that discards the draft and
 *       returns {@link Activity#RESULT_CANCELED}; hardware back is not
 *       intercepted (call {@link #cancel()} from the screen if it needs the
 *       same result);</li>
 *   <li>looser vertical rhythm for fields so helper/error text has room;</li>
 *   <li>{@link #validate(FieldCheck...)} which writes the supplied error
 *       messages, focuses the first invalid editor and scrolls its whole
 *       field/message into view before returning {@code false};</li>
 *   <li>Save/Cancel actions in the responsive footer bar.</li>
 * </ul>
 *
 * <p>It stores no form values itself: the owning activity keeps the draft in
 * its normal saved-instance state, exactly like other app screens.
 */
public final class FormPageScaffold {

    private final Activity activity;
    private final SettingsPageScaffold settings;
    @Nullable private Runnable onCancel;

    private FormPageScaffold(@NonNull Activity activity,
                             @NonNull SettingsPageScaffold settings) {
        this.activity = activity;
        this.settings = settings;
    }

    /**
     * Installs the shared page structure and returns the form affordances.
     * Call after {@code super.onCreate()}; theme, font and insets are already
     * applied by {@code BaseActivity}.
     */
    @NonNull
    public static FormPageScaffold bind(@NonNull Activity activity, @Nullable CharSequence title) {
        SettingsPageScaffold settings = SettingsPageScaffold.bind(activity, title);
        MaterialToolbar toolbar = settings.toolbar();
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationContentDescription(
                androidx.appcompat.R.string.abc_action_bar_up_description);
        FormPageScaffold form = new FormPageScaffold(activity, settings);
        toolbar.setNavigationOnClickListener(v -> form.cancel());
        return form;
    }

    /**
     * Replaces the toolbar up-navigation/cancel behavior. The caller is
     * responsible for returning {@link Activity#RESULT_CANCELED} and finishing.
     */
    public void setOnCancel(@Nullable Runnable onCancel) {
        this.onCancel = onCancel;
    }

    /**
     * Runs the toolbar up-navigation behavior: discard the draft and return
     * canceled. Hardware back is owned by the activity, not this helper.
     */
    public void cancel() {
        if (onCancel != null) {
            onCancel.run();
            return;
        }
        if (activity.isFinishing()) return;
        activity.setResult(Activity.RESULT_CANCELED);
        activity.finish();
    }

    /**
     * Adds a labelled outlined field with form spacing. Label association,
     * focus targets and accessibility fallbacks stay in
     * {@link SettingsPageScaffold#addRow(CharSequence, CharSequence, View)}.
     *
     * @return the created row, so callers can add their own trailing content.
     */
    @NonNull
    public View addField(@NonNull CharSequence label,
                         @Nullable CharSequence supporting,
                         @NonNull TextInputLayout field) {
        View row = settings.addRow(label, supporting, field);
        int bottom = UiButtons.dimen(activity, R.dimen.mp_space_md);
        row.setPaddingRelative(row.getPaddingStart(), row.getPaddingTop(), row.getPaddingEnd(), bottom);
        return row;
    }

    /** A non-field row (checkbox, switch, readout) using the shared row template. */
    @NonNull
    public View addRow(@NonNull CharSequence label,
                       @Nullable CharSequence supporting,
                       @NonNull View control) {
        return settings.addRow(label, supporting, control);
    }

    public void addSection(@NonNull CharSequence title) {
        settings.addSection(title);
    }

    /**
     * Applies validation results to the supplied fields.
     *
     * <p>Valid fields have a stale error cleared. Invalid fields show the
     * supplied message; the first one receives focus and is scrolled into the
     * visible viewport, then {@code false} is returned. The activity must not
     * finish in that case. Nothing is persisted here.
     */
    public boolean validate(@NonNull FieldCheck... checks) {
        TextInputLayout firstInvalid = null;
        for (FieldCheck check : checks) {
            if (check.valid) {
                if (check.field.getError() != null) MpFields.setError(check.field, null);
            } else {
                MpFields.setError(check.field, check.message);
                if (firstInvalid == null) firstInvalid = check.field;
            }
        }
        if (firstInvalid == null) return true;
        focusAndReveal(firstInvalid);
        return false;
    }

    /** Adds a Cancel action to the responsive footer; returns the button. */
    @NonNull
    public MaterialButton addCancelAction(@NonNull CharSequence label,
                                          @NonNull View.OnClickListener onCancel) {
        MaterialButton button = UiButtons.create(activity, label, UiButtons.Variant.TEXT);
        button.setOnClickListener(onCancel);
        settings.actions().addView(button);
        return button;
    }

    /** Adds a primary Save action to the responsive footer; returns the button. */
    @NonNull
    public MaterialButton addSaveAction(@NonNull CharSequence label,
                                        @NonNull View.OnClickListener onSave) {
        MaterialButton button = UiButtons.create(activity, label, UiButtons.Variant.PRIMARY);
        button.setOnClickListener(onSave);
        settings.actions().addView(button);
        return button;
    }

    @NonNull
    public MaterialToolbar toolbar() {
        return settings.toolbar();
    }

    @NonNull
    public LinearLayout content() {
        return settings.content();
    }

    @NonNull
    public LinearLayout root() {
        return settings.root();
    }

    @NonNull
    public ResponsiveButtonBar actions() {
        return settings.actions();
    }

    public int onSurfaceColor() {
        return settings.onSurfaceColor();
    }

    private void focusAndReveal(@NonNull TextInputLayout field) {
        EditText editor = field.getEditText();
        View focusTarget = editor != null ? editor : field;
        focusTarget.requestFocus();
        // Reveal the whole field, not only the editor: the error/helper slot
        // below the box is part of what the user needs to see.
        reveal(field);
        field.post(() -> {
            if (ViewCompat.isAttachedToWindow(field)) reveal(field);
        });
    }

    private static void reveal(@NonNull View target) {
        if (target.getWidth() <= 0 || target.getHeight() <= 0) return;
        target.requestRectangleOnScreen(
                new Rect(0, 0, target.getWidth(), target.getHeight()), true);
    }

    /** One expected validation outcome for a single field. */
    public static final class FieldCheck {
        private final TextInputLayout field;
        private final boolean valid;
        @Nullable private final CharSequence message;

        private FieldCheck(@NonNull TextInputLayout field, boolean valid,
                           @Nullable CharSequence message) {
            this.field = field;
            this.valid = valid;
            this.message = message;
        }

        @NonNull
        public static FieldCheck of(@NonNull TextInputLayout field, boolean valid,
                                    @Nullable CharSequence message) {
            return new FieldCheck(field, valid, message);
        }
    }
}
