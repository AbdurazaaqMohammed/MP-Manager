// ArscEditorPlusActivity strings page, filter and replace dialogs. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdu.app.UiPortsFiles;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.InvalidRegexDialog;
import io.github.abdu.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class ArscPlusStringsPageOps {

    private ArscPlusStringsPageOps() {
    }

    public static TextView stringsActionRow(ArscEditorPlusActivity host, String text, int icon, boolean bold) {
        TextView row = new TextView(host);
        row.setText(text);
        row.setTextSize(13);
        AppFont.setBold(row, bold);
        int pad = ArscPlusFeedbackOps.dp(host, 10);
        row.setPadding(pad, pad, pad, pad);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0);
        row.setCompoundDrawablePadding(ArscPlusFeedbackOps.dp(host, 8));
        TypedValue tv = new TypedValue();
        host.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setBackgroundResource(tv.resourceId);
        return row;
    }

    public static View buildStringsPage(ArscEditorPlusActivity host) {
        LinearLayout page = new LinearLayout(host);
        page.setOrientation(LinearLayout.VERTICAL);
        TextView reloadRow = stringsActionRow(host, host.getString(R.string.reload), R.drawable.baseline_refresh_24, false);
        reloadRow.setOnClickListener(v -> {
            host.stringsFilterQuery = "";
            host.stringsMatchCase = false;
            host.stringsRegex = false;
            host.stringsExact = false;
            saveStringsFilter(host);
            host.stringsAdapter.clearStaged();
            updateStringsApply(host);
            ArscPlusStringIoOps.refreshStrings(host);
        });
        TextView filterRow = stringsActionRow(host, host.getString(R.string.filter), R.drawable.baseline_filter_list_24, false);
        filterRow.setOnClickListener(v -> showStringsFilterDialog(host));
        TextView replaceRow = stringsActionRow(host, host.getString(R.string.replace), R.drawable.find_replace_24px, false);
        replaceRow.setOnClickListener(v -> showStringsReplaceDialog(host));
        page.addView(reloadRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(filterRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(replaceRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        host.stringsApplyBtn = stringsActionRow(host, host.getString(R.string.apply_changes), R.drawable.baseline_check_circle_24, true);
        host.stringsApplyBtn.setVisibility(View.GONE);
        host.stringsApplyBtn.setOnClickListener(v -> ArscPlusStringsStageOps.applyStringsStaged(host));
        page.addView(host.stringsApplyBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        host.stringsRv = new RecyclerView(host);
        host.stringsRv.setLayoutManager(new LinearLayoutManager(host));
        host.stringsAdapter = host.new StringsAdapter();
        host.stringsRv.setAdapter(host.stringsAdapter);
        page.addView(host.stringsRv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return page;
    }

    public static void updateStringsApply(ArscEditorPlusActivity host) {
        if (host.stringsApplyBtn == null || host.stringsAdapter == null) return;
        if (host.stringsAdapter.hasStaged()) {
            host.stringsApplyBtn.setVisibility(View.VISIBLE);
            host.stringsApplyBtn.setText(host.getString(R.string.apply_changes_x, host.stringsAdapter.stagedCount()));
        } else {
            host.stringsApplyBtn.setVisibility(View.GONE);
        }
    }

    /** Builds the field error text for an invalid pattern. */
    public static String invalidRegexMessage(ArscEditorPlusActivity host, PatternSyntaxException e) {
        return e.getIndex() >= 0
                ? host.getString(R.string.invalid_regex_at_index, e.getIndex())
                : host.getString(R.string.invalid_regex);
    }

    public static boolean matchOne(String text, String find, boolean matchCase, boolean regex, boolean exact, Pattern pattern) {
        if (text == null || find == null) return false;
        try {
            if (regex) {
                // Use the pattern from the caller.
                // Compile the pattern here only as a fallback.
                Pattern p = pattern != null
                        ? pattern
                        : (matchCase
                                ? Pattern.compile(find)
                                : Pattern.compile(find, Pattern.CASE_INSENSITIVE));
                Matcher m = p.matcher(text);
                return exact ? m.matches() : m.find();
            }
            if (exact) return matchCase ? text.equals(find) : text.equalsIgnoreCase(find);
            return matchCase
                    ? text.contains(find)
                    : text.toLowerCase(Locale.US).contains(find.toLowerCase(Locale.US));
        } catch (PatternSyntaxException e) {
            throw e;
        } catch (Exception e) {
            return false;
        }
    }

    public static String replaceOne(String text, String find, String repl, boolean matchCase, boolean regex, boolean exact, Pattern pattern) {
        if (text == null || find == null || repl == null) return text;
        try {
            if (regex) {
                // Use the pattern from the caller.
                // Compile the pattern here only as a fallback.
                Pattern p = pattern != null
                        ? pattern
                        : (matchCase
                                ? Pattern.compile(find)
                                : Pattern.compile(find, Pattern.CASE_INSENSITIVE));
                Matcher m = p.matcher(text);
                if (exact) return m.matches() ? m.replaceAll(repl) : text;
                return m.replaceAll(repl);
            }
            if (exact) return text;
            if (matchCase) return text.replace(find, repl);
            Matcher m = Pattern.compile(
                    Pattern.quote(find), Pattern.CASE_INSENSITIVE).matcher(text);
            return m.replaceAll(Matcher.quoteReplacement(repl));
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            // Do not hide a bad replacement as unchanged text.
            throw e;
        } catch (Exception e) {
            return text;
        }
    }

    @SuppressLint("SetTextI18n")
    public static void showStringsFilterDialog(ArscEditorPlusActivity host) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ArscPlusFeedbackOps.dp(host, 16);
        root.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout box = MpFields.outlinedText(dialogContext, "Filter", null, false);
        EditText input = box.getEditText();
        MpFields.allowLongText(input);
        input.setText(host.stringsFilterQuery == null ? "" : host.stringsFilterQuery);
        root.addView(box);
        MaterialCheckBox cbCase = new MaterialCheckBox(dialogContext);
        cbCase.setText(R.string.match_case);
        cbCase.setChecked(host.stringsMatchCase);
        MaterialCheckBox cbRegex = new MaterialCheckBox(dialogContext);
        cbRegex.setText(R.string.regex);
        cbRegex.setChecked(host.stringsRegex);
        MaterialCheckBox cbExact = new MaterialCheckBox(dialogContext);
        cbExact.setText(R.string.match_exactly);
        cbExact.setChecked(host.stringsExact);
        root.addView(cbCase);
        root.addView(cbRegex);
        root.addView(cbExact);
        AlertDialog dialog = builder
                .setTitle(R.string.filter_strings)
                .setView(root)
                .setNegativeButton(R.string.clear, (d, w) -> {
                    host.stringsFilterQuery = "";
                    host.stringsMatchCase = false;
                    host.stringsRegex = false;
                    host.stringsExact = false;
                    saveStringsFilter(host);
                    ArscPlusStringIoOps.refreshStrings(host);
                })
                .setPositiveButton(R.string.apply, null)
                .create();
        SearchHistoryDropdown.attach(box, input, "arsc_strings_filter_history", host, dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String q = input.getText() == null ? "" : input.getText().toString();
            if (cbRegex.isChecked() && !q.isEmpty()) {
                try {
                    Pattern.compile(q);
                } catch (PatternSyntaxException e) {
                    input.setError(invalidRegexMessage(host, e));
                    InvalidRegexDialog.show(host, e);
                    return;
                } catch (Exception e) {
                    Extensions.showMessage(dialog, R.string.bad_regex);
                    return;
                }
            }
            host.stringsFilterQuery = q;
            host.stringsMatchCase = cbCase.isChecked();
            host.stringsRegex = cbRegex.isChecked();
            host.stringsExact = cbExact.isChecked();
            saveStringsFilter(host);
            ArscPlusStringIoOps.refreshStrings(host);
            if (!q.trim().isEmpty()) {
                UiPortsFiles.searchHistoryStore().push("arsc_strings_filter_history", q);
            }
            dialog.dismiss();
        });
    }

    /** Keeps the strings filter across sessions (also re-applied on create). */
    public static void saveStringsFilter(ArscEditorPlusActivity host) {
        host.getSharedPreferences("search_prefs", host.MODE_PRIVATE).edit()
                .putString("arsc_strings_filter_query", host.stringsFilterQuery)
                .putBoolean("arsc_strings_filter_case", host.stringsMatchCase)
                .putBoolean("arsc_strings_filter_regex", host.stringsRegex)
                .putBoolean("arsc_strings_filter_exact", host.stringsExact)
                .apply();
    }

    public static void showStringsReplaceDialog(ArscEditorPlusActivity host) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ArscPlusFeedbackOps.dp(host, 16);
        root.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout findBox = MpFields.outlinedText(dialogContext, host.getString(R.string.find), null, false);
        EditText findInput = findBox.getEditText();
        MpFields.allowLongText(findInput);
        root.addView(findBox);
        TextInputLayout replBox = MpFields.outlinedText(dialogContext, host.getString(R.string.replace_with), null, false);
        EditText replInput = replBox.getEditText();
        MpFields.allowLongText(replInput);
        LinearLayout.LayoutParams replParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        replParams.topMargin = ArscPlusFeedbackOps.dp(host, 8);
        root.addView(replBox, replParams);
        CheckBox cbCase = new MaterialCheckBox(dialogContext);
        cbCase.setText(R.string.match_case);
        CheckBox cbRegex = new MaterialCheckBox(dialogContext);
        cbRegex.setText(R.string.regex);
        CheckBox cbExact = new MaterialCheckBox(dialogContext);
        cbExact.setText(R.string.match_exactly);
        // Remembered from the last replace, case-insensitive by default.
        SharedPreferences replacePrefs = host.getSharedPreferences("search_prefs", host.MODE_PRIVATE);
        cbCase.setChecked(replacePrefs.getBoolean("arsc_strings_replace_case", true));
        cbRegex.setChecked(replacePrefs.getBoolean("arsc_strings_replace_regex", false));
        cbExact.setChecked(replacePrefs.getBoolean("arsc_strings_replace_exact", false));
        root.addView(cbCase);
        root.addView(cbRegex);
        root.addView(cbExact);
        AlertDialog dialog = builder
                .setTitle(R.string.replace_in_all_strings)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.replace, null)
                .create();
        SearchHistoryDropdown.attach(findBox, findInput, "arsc_strings_filter_history", host, dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String find = findInput.getText() == null ? "" : findInput.getText().toString();
            String repl = replInput.getText() == null ? "" : replInput.getText().toString();
            if (find.isEmpty()) {
                dialog.dismiss();
                return;
            }
            boolean mc = cbCase.isChecked();
            boolean rx = cbRegex.isChecked();
            boolean ex = cbExact.isChecked();
            if (rx) {
                try {
                    Pattern.compile(find);
                } catch (PatternSyntaxException e) {
                    findInput.setError(invalidRegexMessage(host, e));
                    InvalidRegexDialog.show(host, e);
                    return;
                } catch (Exception e) {
                    Extensions.showMessage(dialog, R.string.bad_regex);
                    return;
                }
            }
            replacePrefs.edit()
                    .putBoolean("arsc_strings_replace_case", mc)
                    .putBoolean("arsc_strings_replace_regex", rx)
                    .putBoolean("arsc_strings_replace_exact", ex)
                    .apply();
            if (!find.trim().isEmpty()) {
                UiPortsFiles.searchHistoryStore().push("arsc_strings_filter_history", find);
            }
            ArscPlusStringsStageOps.stageStringsReplace(host, find, repl, mc, rx, ex, dialog, findInput, replInput);
        });
    }
}
