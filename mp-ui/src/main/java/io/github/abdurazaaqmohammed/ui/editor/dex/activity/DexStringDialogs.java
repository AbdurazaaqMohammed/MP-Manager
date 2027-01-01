package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.StringAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.RegexGuard;

class DexStringDialogs {

    private final DexEditorActivity activity;

    DexStringDialogs(DexEditorActivity activity) {
        this.activity = activity;
    }

    void showStringEditDialog(final StringAdapter adapter, final View btnApply, final String original) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        // MT translation-mode style: the original string is shown read-only on
        // top, the editable field below holds the translation.
        final TextView originalView = new TextView(dialogContext);
        originalView.setText(original);
        originalView.setTextIsSelectable(true);
        originalView.setTextColor(activity.onSurfaceColor());
        AppFont.applyTo(originalView);
        int textPad = (int) activity.getDip(6);
        originalView.setPadding(textPad, textPad, textPad, textPad);
        // A long source string scrolls inside its own small viewport, capped
        // near 20% of the screen. A thin scroll wrapper keeps the text
        // selectable; ScrollingMovementMethod would break text selection.
        final NestedScrollView originalScroll =
                KeyboardUtil.boundedScroll(dialogContext, originalView, 0.20f);

        TextInputLayout editBox = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.edit_string), null, true);
        // MarginLayoutParams: TextInputLayout.onMeasure casts its params, and
        // the scroll wrapper must not leave plain LayoutParams in place.
        editBox.setLayoutParams(new TextInputLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextInputEditText editText = (TextInputEditText) editBox.getEditText();
        editText.setText(adapter.getPendingValue(original));
        editText.setSelection(editText.getText().length());
        // Keep the three-line floor of the old dialog for short strings.
        // Long strings wrap instead of scrolling sideways. Past the height
        // cap set below, the field scrolls its own content and shows the
        // vertical scrollbar.
        editText.setMinLines(3);
        editText.setGravity(Gravity.TOP | Gravity.START);
        editText.setHorizontallyScrolling(false);
        editText.setVerticalScrollBarEnabled(true);
        // The outer dialog scroll intercepts vertical drags past the touch
        // slop. When the field content overflows, ask the ancestors not to
        // intercept. The field then keeps the drag and its internal scroll
        // wins. The framework clears the flag on the next DOWN gesture. This
        // is the same pattern CommandHelperSettingsDialog uses for its list.
        editText.setOnTouchListener((view, event) -> {
            if (view.getParent() == null) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                view.getParent().requestDisallowInterceptTouchEvent(
                        view.canScrollVertically(1) || view.canScrollVertically(-1));
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                view.getParent().requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });

        int pad = (int) activity.getDip(16);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);
        container.addView(originalScroll);
        container.addView(editBox);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Fallback viewport: if the body needs more space than the window
        // leaves, this scroll keeps everything reachable. The title and the
        // button bar stay visible.
        final NestedScrollView scroll =
                KeyboardUtil.boundedScroll(dialogContext, container, 0.85f);

        final AlertDialog dialog = builder
                .setTitle(R.string.edit_string)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(android.R.string.search_go, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        KeyboardUtil.focusOnShow(dialog, editText, false);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);

        // Custom click listeners so "Search" doesn't auto-dismiss before we can read the field.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String newValue = editText.getText().toString();
            adapter.markModified(original, newValue);
            btnApply.setVisibility(adapter.hasModifications() ? View.VISIBLE : View.GONE);
            dialog.dismiss();
        });
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            dialog.dismiss();
            activity.searchStringInClasses(original);
        });

        // Cap the field height on every measure pass instead of writing
        // LayoutParams from a layout listener: TextInputLayout casts its
        // child params during onMeasure, and swapped param types crash
        // with a ClassCastException. maxHeight keeps the type stable and
        // still scrolls the content inside the field past the cap.
        editText.setMaxHeight(Math.round(activity.getResources().getDisplayMetrics()
                .heightPixels * 0.55f));
    }

    AlertDialog showStringFilterDialog(final StringAdapter adapter) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        TextInputLayout filterBox = MpFields.outlinedText(dialogContext, null,
                activity.getString(R.string.type_to_filter), false);
        MpFields.allowLongText(filterBox);
        filterBox.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextInputEditText editText = (TextInputEditText) filterBox.getEditText();
        editText.setId(R.id.dex_strings_filter_input);
        if (adapter.getCurrentFilter() != null) editText.setText(adapter.getCurrentFilter());

        int pad = (int) activity.getDip(16);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        container.addView(filterBox);

        // Match case / regex / exactly match, like the other search dialogs of the app.
        UiStorePort.Store searchPrefs = UiPortsPrefs.uiStore().open("search_prefs");
        StringAdapter.FilterSpec current = adapter.getCurrentSpec();
        boolean matchCase = searchPrefs.getBoolean("strings_filter_match_case", false);
        boolean regex = searchPrefs.getBoolean("strings_filter_regex", false);
        boolean exactlyMatch = searchPrefs.getBoolean("strings_filter_exactly_match", false);
        if (current != null && current.active && (current.matchCase || current.regex || current.exact)) {
            matchCase = current.matchCase;
            regex = current.regex;
            exactlyMatch = current.exact;
        }
        MaterialCheckBox cbMatchCase = MpFields.checkBox(dialogContext,
                activity.getString(R.string.match_case), matchCase, null);
        MaterialCheckBox cbRegex = MpFields.checkBox(dialogContext,
                activity.getString(R.string.regex), regex, null);
        MaterialCheckBox cbExactlyMatch = MpFields.checkBox(dialogContext,
                activity.getString(R.string.exactly_match), exactlyMatch, null);
        container.addView(cbMatchCase);
        container.addView(cbRegex);
        container.addView(cbExactlyMatch);

        AlertDialog filterDialog = builder
                .setTitle(R.string.filter_strings)
                .setView(container)
                .setPositiveButton(R.string.apply, null)
                .setNegativeButton(R.string.clear, (d, w) -> adapter.setFilter(null))
                .setNeutralButton(android.R.string.cancel, null)
                .create();
        SearchHistoryDropdown.attach(filterBox, editText, SearchHistoryStore.KEY_DEX_STRINGS_FILTER, activity, filterDialog);
        KeyboardUtil.focusOnShow(filterDialog, editText, false);
        filterDialog.show();
        DialogUtil.keepButtonsHorizontal(filterDialog);
        // Custom click so an invalid regex keeps the dialog open instead of
        // silently closing and applying nothing.
        filterDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String filter = editText.getText().toString();
            if (cbRegex.isChecked() && !filter.isEmpty()) {
                try {
                    RegexGuard.compile(filter, cbMatchCase.isChecked());
                } catch (PatternSyntaxException e) {
                    activity.showInvalidRegexError(filterBox, e);
                    return;
                }
            }
            StringAdapter.FilterSpec spec = new StringAdapter.FilterSpec();
            spec.query = filter;
            spec.matchCase = cbMatchCase.isChecked();
            spec.regex = cbRegex.isChecked();
            spec.exact = cbExactlyMatch.isChecked();
            spec.active = !filter.trim().isEmpty();
            try {
                adapter.applyFilter(spec);
            } catch (PatternSyntaxException e) {
                activity.showInvalidRegexError(filterBox, e);
                return;
            }
            searchPrefs.edit()
                    .putBoolean("strings_filter_match_case", cbMatchCase.isChecked())
                    .putBoolean("strings_filter_regex", cbRegex.isChecked())
                    .putBoolean("strings_filter_exactly_match", cbExactlyMatch.isChecked())
                    .apply();
            UiPortsFiles.searchHistoryStore().push(
                    SearchHistoryStore.KEY_DEX_STRINGS_FILTER, filter);
            filterDialog.dismiss();
        });
        return filterDialog;
    }

    void showInvalidRegexError(TextInputLayout field, PatternSyntaxException e) {
        String message = e.getIndex() >= 0
                ? activity.getString(R.string.invalid_regex_at_index, e.getIndex())
                : activity.getString(R.string.invalid_regex);
        MpFields.setError(field, message);
        if (!activity.isFinishing() && !activity.isDestroyed()) InvalidRegexDialog.show(activity, e);
    }

    public void updateTranslationCounter(int modified, int total) {
        if (activity.getSupportActionBar() == null) return;
        if (activity.explorerViewPager != null && activity.explorerViewPager.getCurrentItem() == 3) {
            activity.translationCounterShown = true;
            activity.getSupportActionBar().setSubtitle(modified + "/" + total);
        }
    }
}