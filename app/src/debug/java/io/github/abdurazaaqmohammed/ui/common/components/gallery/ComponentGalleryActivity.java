package io.github.abdurazaaqmohammed.ui.common.components.gallery;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.components.SettingsPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.MarqueeTextView;

/**
 * Debug-only review page for the shared control layer.
 *
 * <p>Declared only in {@code src/debug/AndroidManifest.xml}. All values are
 * in-memory/dummy; nothing here writes user preferences or production data.
 */
public class ComponentGalleryActivity extends BaseActivity {

    private static final CharSequence[] SELECTION_ENTRIES = {
            "Short option",
            "A deliberately long option label that must stay readable at large font scales",
            "Third option"
    };
    private static final String[] DIALOG_SAMPLES = {
            "Confirm", "Input (themed custom view)", "Single choice", "Multi choice", "Progress", "Popup menu", "Snackbar"
    };
    /** Stable ID for instrumentation; the item lives in the toolbar overflow. */
    public static final int MENU_FORM_REFERENCE = 0x4D504631;
    /** Stable ID for instrumentation; the item lives in the toolbar overflow. */
    public static final int MENU_LIST_REFERENCE = 0x4D504632;

    // Debug-only, activity-scoped display fixture (locale/font scale only).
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

    private SettingsPageScaffold scaffold;
    private TextInputLayout nameField;
    private TextInputLayout selectField;
    private TextInputLayout errorField;
    private TextInputLayout noteField;
    private MaterialCheckBox checkBox;
    private MaterialSwitch switchControl;
    private Slider slider;
    private TextView stateView;
    private MaterialButton dialogButton;

    private int selectedIndex = 0;
    private boolean checked = true;
    private boolean switched;
    private int sliderValue = 3;
    private String appliedMessage = "Nothing applied yet";
    private AlertDialog lastDialog;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (ReviewConfiguration.current() != null) {
            getWindow().getDecorView().setLayoutDirection(ReviewConfiguration.layoutDirection());
        }
        scaffold = SettingsPageScaffold.bind(this, "Component gallery");
        installReferenceMenu();

        addTextSection();
        addSelectionSection();
        addCheckSection();
        addMarqueeSection();
        addFeedbackSection();
        addActions();

        if (savedInstanceState != null) {
            restoreState(savedInstanceState);
        } else {
            pushValuesToViews();
        }
        refreshState();
    }

    /**
     * Reference pages are reached from the toolbar so the existing footer
     * action tags/order stay unchanged for current gallery checks.
     */
    private void installReferenceMenu() {
        scaffold.toolbar().getMenu().add(Menu.NONE, MENU_FORM_REFERENCE, Menu.NONE,
                        "Open form reference")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        scaffold.toolbar().getMenu().add(Menu.NONE, MENU_LIST_REFERENCE, Menu.NONE,
                        "Open list reference")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        scaffold.toolbar().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == MENU_FORM_REFERENCE) {
                openFormReference();
                return true;
            }
            if (item.getItemId() == MENU_LIST_REFERENCE) {
                openListReference();
                return true;
            }
            return false;
        });
    }

    /** Public so focused instrumentation can verify the launch wiring. */
    public void openFormReference() {
        startActivity(new Intent(this, FormReferenceActivity.class));
    }

    /** Public so focused instrumentation can verify the launch wiring. */
    public void openListReference() {
        startActivity(new Intent(this, ListReferenceActivity.class));
    }

    private void addTextSection() {
        scaffold.addSection("Text fields");
        nameField = MpFields.outlinedText(this, "Name", "Type a value", false);
        // The XML field templates reuse child IDs. This gallery owns restoration
        // explicitly, so framework hierarchy restore must not cross-fill editors.
        nameField.setSaveFromParentEnabled(false);
        nameField.setTag("gallery_name");
        scaffold.addRow("Outlined text", "Required for Apply", nameField);

        errorField = MpFields.outlinedText(this, "Field with error", "Helper text", false);
        errorField.setSaveFromParentEnabled(false);
        MpFields.setError(errorField, "Example validation message");
        scaffold.addRow("Error state", "Validation and helper slot", errorField);

        noteField = MpFields.outlinedText(this, "Notes", "Multiple lines", true);
        noteField.setSaveFromParentEnabled(false);
        noteField.setTag("gallery_multiline");
        noteField.setHelperText("Optional supporting text");
        scaffold.addRow("Multiline text", "Helper text and a filled value", noteField);
        noteField.getEditText().setText("First line\nSecond line");

        TextInputLayout disabled = MpFields.outlinedText(this, "Unavailable", null, false);
        disabled.setSaveFromParentEnabled(false);
        disabled.setTag("gallery_disabled_text");
        disabled.getEditText().setText("Disabled value");
        disabled.setEnabled(false);
        scaffold.addRow("Disabled text", "Label and value remain legible", disabled);
    }

    private void addSelectionSection() {
        scaffold.addSection("Selection");
        selectField = MpFields.exposedSelect(this, "Choose an option", SELECTION_ENTRIES, selectedIndex,
                index -> {
                    selectedIndex = index;
                    refreshState();
                });
        selectField.setTag("gallery_select");
        selectField.setSaveFromParentEnabled(false);
        scaffold.addRow("Exposed dropdown", "Select-only; no editable input", selectField);

        Slider other = MpFields.integerSlider(this, 0, 10, 0, ignored -> { });
        other.setTag("gallery_disabled_slider");
        other.setEnabled(false);
        scaffold.addRow("Disabled slider", "Integer steps, unavailable state", other);
    }

    private void addCheckSection() {
        scaffold.addSection("Check controls");
        checkBox = MpFields.checkBox(this, "A checkbox with a fairly long label so wrapping can be reviewed",
                checked, value -> {
                    checked = value;
                    refreshState();
                });
        checkBox.setTag("gallery_checkbox");
        scaffold.addRow("Checkbox", "Checked / unchecked", checkBox);

        switchControl = MpFields.switchControl(this, "Switch", switched, value -> {
            switched = value;
            refreshState();
        });
        switchControl.setTag("gallery_switch");
        scaffold.addRow("Switch", "On / off", switchControl);

        MaterialCheckBox disabled = MpFields.checkBox(this, "Disabled option", true, null);
        disabled.setTag("gallery_disabled_checkbox");
        disabled.setEnabled(false);
        scaffold.addRow("Disabled checkbox", "Contrast in unavailable state", disabled);

        MaterialSwitch disabledSwitch = MpFields.switchControl(this, "Disabled switch", true, null);
        disabledSwitch.setTag("gallery_disabled_switch");
        disabledSwitch.setEnabled(false);
        scaffold.addRow("Disabled switch", "Unavailable on state", disabledSwitch);
    }

    /** Marquee samples (§8.58): active/inactive, RTL text, programmatic app font. */
    private void addMarqueeSection() {
        scaffold.addSection("Marquee text");

        MarqueeTextView longMarquee = new MarqueeTextView(this);
        longMarquee.setText("A deliberately long marquee label that keeps scrolling until the whole text has been shown");
        longMarquee.setTextSize(14);
        AppFont.applyTo(longMarquee);
        longMarquee.setTag("gallery_marquee_long");
        scaffold.addRow("Marquee (active)", "Long label scrolls; full text preserved", longMarquee);
        longMarquee.setMarqueeActive(true);

        MarqueeTextView rtlMarquee = new MarqueeTextView(this);
        rtlMarquee.setText("هذا نص عربي طويل جدًا للتمرير الأفقي لمراجعة اتجاه النص");
        rtlMarquee.setTextSize(14);
        AppFont.applyTo(rtlMarquee);
        rtlMarquee.setTag("gallery_marquee_rtl");
        scaffold.addRow("Marquee (RTL text)", "Right-to-left first-strong text", rtlMarquee);
        rtlMarquee.setMarqueeActive(true);

        MarqueeTextView inactive = new MarqueeTextView(this);
        inactive.setText("A deliberately long marquee label that stays still when marquee is inactive");
        inactive.setTextSize(14);
        AppFont.applyTo(inactive);
        inactive.setTag("gallery_marquee_inactive");
        scaffold.addRow("Marquee (inactive)", "Static ellipsized label", inactive);
    }

    private void addFeedbackSection() {
        scaffold.addSection("Feedback and values");
        slider = MpFields.integerSlider(this, 0, 10, sliderValue, value -> {
            sliderValue = value;
            refreshState();
        });
        slider.setTag("gallery_slider");
        scaffold.addRow("Integer slider", "Step size 1", slider);

        stateView = new TextView(this);
        stateView.setTextSize(13f);
        stateView.setTextColor(scaffold.onSurfaceColor());
        AppFont.applyTo(stateView);
        stateView.setTag("gallery_state");
        // The readout changes after every control edit; announce it politely
        // instead of requiring a screen-reader user to re-focus the row.
        ViewCompat.setAccessibilityLiveRegion(stateView, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE);
        scaffold.addRow("Current dummy state", "Updated by the controls above", stateView);

        View divider = new View(this);
        divider.setTag("gallery_divider");
        divider.setBackgroundColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOutlineVariant, 0));
        // Purely decorative: no spoken stop and no keyboard focus target.
        ViewCompat.setImportantForAccessibility(divider,
                ViewCompat.IMPORTANT_FOR_ACCESSIBILITY_NO);
        scaffold.content().addView(divider, new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiButtons.dp(this, 1)));

        MaterialButton icon = UiButtons.createIcon(this, android.R.drawable.ic_menu_info_details,
                "Show sample information");
        icon.setTag("gallery_icon");
        icon.setOnClickListener(v -> showFeedback("Gallery information"));
        scaffold.addRow("Icon action", "Accessible label without visible button text", icon);
        ViewGroup.LayoutParams iconParams = icon.getLayoutParams();
        iconParams.width = ViewGroup.LayoutParams.WRAP_CONTENT;
        icon.setLayoutParams(iconParams);

        Chip badge = new Chip(this);
        badge.setText("Sample badge");
        badge.setCheckable(false);
        badge.setClickable(false);
        // Chips are CompoundButtons: without this they would be a dead
        // keyboard focus stop even though the sample is not interactive.
        badge.setFocusable(false);
        badge.setTag("gallery_badge");
        AppFont.applyTo(badge);
        scaffold.addRow("Badge", "Non-interactive status label", badge);
        ViewGroup.LayoutParams badgeParams = badge.getLayoutParams();
        badgeParams.width = ViewGroup.LayoutParams.WRAP_CONTENT;
        badge.setLayoutParams(badgeParams);
    }

    private void addActions() {
        MaterialButton apply = UiButtons.create(this, "Apply", UiButtons.Variant.PRIMARY);
        apply.setTag("gallery_apply");
        apply.setOnClickListener(v -> applyValues());
        scaffold.actions().addView(apply);

        dialogButton = UiButtons.create(this, "Dialogs", UiButtons.Variant.TONAL);
        dialogButton.setTag("gallery_dialogs");
        dialogButton.setOnClickListener(v -> showDialogSamples());
        scaffold.actions().addView(dialogButton);

        MaterialButton popupButton = UiButtons.create(this, "Popup", UiButtons.Variant.OUTLINED);
        popupButton.setTag("gallery_popup");
        popupButton.setOnClickListener(this::showPopupSample);
        scaffold.actions().addView(popupButton);

        MaterialButton close = UiButtons.create(this, "Close", UiButtons.Variant.TEXT);
        close.setTag("gallery_close");
        close.setOnClickListener(v -> finish());
        scaffold.actions().addView(close);
    }

    private void applyValues() {
        String value = editText(nameField) == null ? "" : editText(nameField).getText().toString().trim();
        if (value.isEmpty()) {
            MpFields.setError(nameField, "Name is required");
            nameField.requestFocus();
            return;
        }
        MpFields.setError(nameField, null);
        appliedMessage = "Applied: " + value;
        refreshState();
    }

    private void refreshState() {
        if (stateView == null) return;
        String selection = selectedIndex >= 0 && selectedIndex < SELECTION_ENTRIES.length
                ? SELECTION_ENTRIES[selectedIndex].toString() : "none";
        stateView.setText("Selection: " + selection
                + "\nCheckbox: " + checked
                + "\nSwitch: " + switched
                + "\nSlider: " + sliderValue
                + "\n" + appliedMessage);
    }

    private void showDialogSamples() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle("Dialog samples")
                .setItems(DIALOG_SAMPLES, (dialog, which) -> {
                    switch (which) {
                        case 0 -> showConfirmSample();
                        case 1 -> showInputSample();
                        case 2 -> showSingleChoiceSample();
                        case 3 -> showMultiChoiceSample();
                        case 4 -> showProgressSample();
                        case 5 -> showPopupSample(dialogButton);
                        default -> showFeedback("Snackbar sample");
                    }
                })
                .setNegativeButton(android.R.string.cancel, null);
        lastDialog = DialogUtil.showHorizontal(builder);
    }

    private void showConfirmSample() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle("Confirm")
                .setMessage("Keep the current dummy values?")
                .setPositiveButton("Keep", (dialog, which) -> showFeedback("Values kept"))
                .setNegativeButton(android.R.string.cancel, null);
        lastDialog = DialogUtil.showHorizontal(builder);
    }

    /** Custom content is created with the builder's Context so the dialog overlay is inherited. */
    public void showInputSample() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext, "Dialog note", "Type here", false);
        field.setTag("gallery_dialog_field");
        lastDialog = DialogUtil.showHorizontal(builder
                .setTitle("Input (themed custom view)")
                .setView(dialogContent(dialogContext, field))
                .setPositiveButton("Save", (dialog, which) -> showFeedback("Note: "
                        + (field.getEditText() == null ? "" : field.getEditText().getText())))
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Public for focused instrumentation of Apply vs Cancel staging. */
    public void showSingleChoiceSample() {
        final int[] draft = {selectedIndex};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle("Single choice")
                .setSingleChoiceItems(SELECTION_ENTRIES, draft[0],
                        (dialog, which) -> draft[0] = which)
                .setPositiveButton("Apply", (dialog, which) -> {
                    setSelection(draft[0]);
                    refreshState();
                })
                .setNegativeButton(android.R.string.cancel, null);
        lastDialog = DialogUtil.showHorizontal(builder);
    }

    private void showMultiChoiceSample() {
        boolean[] flags = {checked, switched};
        String[] labels = {"Checkbox value", "Switch value"};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle("Multi choice")
                .setMultiChoiceItems(labels, flags, (dialog, which, value) -> flags[which] = value)
                .setPositiveButton("Apply", (dialog, which) -> {
                    checked = flags[0];
                    switched = flags[1];
                    pushValuesToViews();
                    refreshState();
                })
                .setNegativeButton(android.R.string.cancel, null);
        lastDialog = DialogUtil.showHorizontal(builder);
    }

    public void showProgressSample() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        CircularProgressIndicator progress = new CircularProgressIndicator(builder.getContext());
        progress.setIndeterminate(true);
        progress.setContentDescription("Sample operation in progress");
        lastDialog = DialogUtil.showHorizontal(builder
                .setTitle("Progress sample")
                .setMessage("Demonstration only; no background operation is running.")
                .setView(dialogContent(builder.getContext(), progress))
                .setNegativeButton("Close", null));
    }

    private View dialogContent(Context context, View child) {
        android.widget.FrameLayout content = new android.widget.FrameLayout(context);
        int padding = UiButtons.dp(context, 24);
        content.setPadding(padding, UiButtons.dp(context, 8), padding, 0);
        content.addView(child, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return content;
    }

    private void showPopupSample(@NonNull View anchor) {
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 1, 0, "Copy dummy state");
            menu.add(0, 2, 0, "Clear dummy note");
        }, this::onPopupItem);
    }

    private boolean onPopupItem(@NonNull MenuItem item) {
        if (item.getItemId() == 1) {
            showFeedback("State: " + stateView.getText());
            return true;
        }
        appliedMessage = "Nothing applied yet";
        refreshState();
        showFeedback("Dummy note cleared");
        return true;
    }

    private void showFeedback(@NonNull CharSequence message) {
        // The scaffold's sticky bar is the explicit anchor; the helper falls
        // back to the keyboard check (then a Toast) when it is not shown.
        // BaseActivity still owns the system-bar/IME insets around both.
        MpFeedback.show(this, message, scaffold.actions());
    }

    private void setSelection(int index) {
        selectedIndex = index;
        MaterialAutoCompleteTextView input = autoComplete(selectField);
        if (input != null && index >= 0 && index < SELECTION_ENTRIES.length) {
            input.setText(SELECTION_ENTRIES[index], false);
        }
    }

    @Nullable
    private static MaterialAutoCompleteTextView autoComplete(@Nullable TextInputLayout layout) {
        if (layout == null) return null;
        // TextInputLayout wraps its editor in an internal FrameLayout; always
        // use the public accessor instead of scanning direct children.
        return layout.getEditText() instanceof MaterialAutoCompleteTextView input ? input : null;
    }

    @Nullable
    private static android.widget.EditText editText(@Nullable TextInputLayout layout) {
        if (layout == null) return null;
        return layout.getEditText();
    }

    private void pushValuesToViews() {
        if (nameField == null) return;
        // Never reset entered text here: applying a sample must preserve it.
        setSelection(selectedIndex);
        checkBox.setChecked(checked);
        switchControl.setChecked(switched);
        slider.setValue(sliderValue);
    }

    /** In-memory state used by both onSaveInstanceState and behavioral tests. */
    @NonNull
    public Bundle captureState() {
        Bundle state = new Bundle();
        android.widget.EditText nameInput = editText(nameField);
        state.putString("name", nameInput == null ? "" : nameInput.getText().toString());
        state.putString("notes", noteField.getEditText().getText().toString());

        // Capture live control values so programmatic changes (which do not
        // fire fromUser callbacks) still round-trip through save/restore.
        int liveSelection = selectedIndex;
        MaterialAutoCompleteTextView input = autoComplete(selectField);
        if (input != null) {
            String text = String.valueOf(input.getText());
            for (int i = 0; i < SELECTION_ENTRIES.length; i++) {
                if (text.contentEquals(SELECTION_ENTRIES[i])) {
                    liveSelection = i;
                    break;
                }
            }
        }
        state.putInt("selection", liveSelection);
        state.putBoolean("checked", checkBox.isChecked());
        state.putBoolean("switched", switchControl.isChecked());
        state.putInt("slider", Math.round(slider.getValue()));
        state.putString("applied", appliedMessage);
        return state;
    }

    /** Restores the captured in-memory state; no SharedPreferences are touched. */
    public void restoreState(@NonNull Bundle state) {
        selectedIndex = state.getInt("selection", 0);
        checked = state.getBoolean("checked", true);
        switched = state.getBoolean("switched", false);
        sliderValue = state.getInt("slider", 3);
        appliedMessage = state.getString("applied", "Nothing applied yet");
        // Listeners are installed once when the controls are created; restore
        // only assigns values so recreation cannot stack duplicate callbacks.
        String name = state.getString("name", "");
        android.widget.EditText nameInput = editText(nameField);
        if (nameInput != null) nameInput.setText(name);
        noteField.getEditText().setText(state.getString("notes", "First line\nSecond line"));
        setSelection(selectedIndex);
        checkBox.setChecked(checked);
        switchControl.setChecked(switched);
        slider.setValue(sliderValue);
        refreshState();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (scaffold != null) outState.putAll(captureState());
    }

    @Nullable
    public AlertDialog lastDialog() {
        return lastDialog;
    }

    /** Debug-only access for instrumentation that inspects the shared scaffold. */
    @Nullable
    public SettingsPageScaffold scaffold() {
        return scaffold;
    }

    @Override
    protected void onDestroy() {
        if (lastDialog != null && lastDialog.isShowing()) lastDialog.dismiss();
        lastDialog = null;
        super.onDestroy();
    }

    /** Allows tests to find the action buttons without relying on text matching. */
    @Nullable
    public View findTagged(@NonNull String tag) {
        return findTagged(scaffold.root(), tag);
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
