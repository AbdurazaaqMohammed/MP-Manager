// ArscEditorPlusActivity strings stage, staged replace and staged apply. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import androidx.appcompat.app.AlertDialog;

import android.widget.EditText;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ValueType;

import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.InvalidRegexDialog;
import io.github.abdu.util.misc.AppExecutors;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class ArscPlusStringsStageOps {

    public static void stageStringsReplace(ArscEditorPlusActivity host, String find, String repl, boolean matchCase, boolean regex, boolean exact,
                                           AlertDialog dialog, EditText findInput, EditText replInput) {
        if (host.data == null) {
            if (dialog != null) dialog.dismiss();
            return;
        }
        ArscPlusFeedbackOps.feedback(host, R.string.matching);
        AppExecutors.io().execute(() -> {
            Map<ResourceEntry, String> staged = new LinkedHashMap<>();
            try {
                // Compile the pattern once for all entries.
                Pattern pattern = null;
                if (regex) {
                    pattern = matchCase
                            ? Pattern.compile(find)
                            : Pattern.compile(find, Pattern.CASE_INSENSITIVE);
                }
                for (ResourceEntry re : host.data.stringEntries("")) {
                    if (re == null) continue;
                    Entry e = host.data.defaultEntry(re);
                    if (e == null || e.isNull()) continue;
                    ValueType vt = null;
                    try {
                        vt = e.getValueType();
                    } catch (Exception ignored) {
                    }
                    if (vt != ValueType.STRING) continue;
                    String current = null;
                    try {
                        current = e.getValueAsString();
                    } catch (Exception ignored) {
                    }
                    if (current == null) continue;
                    if (!ArscPlusStringsPageOps.matchOne(current, find, matchCase, regex, exact, pattern)) continue;
                    String next = exact && !regex ? repl : ArscPlusStringsPageOps.replaceOne(current, find, repl, matchCase, regex, exact, pattern);
                    if (!next.equals(current)) staged.put(re, next);
                }
            } catch (PatternSyntaxException e) {
                AppExecutors.runOnUiIfAlive(host, () -> {
                    if (findInput != null) {
                        findInput.setError(ArscPlusStringsPageOps.invalidRegexMessage(host, e));
                    }
                    InvalidRegexDialog.show(host, e);
                });
                return;
            } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
                AppExecutors.runOnUiIfAlive(host, () -> {
                    String reason = host.getString(
                            R.string.batch_replace_invalid_replacement);
                    if (replInput != null) replInput.setError(reason);
                    ArscPlusFeedbackOps.feedback(host, 
                            e.getMessage() != null && !e.getMessage().isEmpty()
                                    ? e.getMessage() : reason);
                });
                return;
            } catch (Exception ignored) {
            }
            final int n = staged.size();
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (dialog != null) dialog.dismiss();
                host.stringsAdapter.setStaged(staged);
                ArscPlusStringsPageOps.updateStringsApply(host);
                ArscPlusFeedbackOps.feedback(host, host.getString(R.string.staged_tap_apply_changes_to_apply, n));
            });
        });
    }

    public static void showStageDialog(ArscEditorPlusActivity host, ResourceEntry re) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        TextInputLayout inputBox = MpFields.outlinedText(dialogContext, "Value", null, false);
        EditText input = inputBox.getEditText();
        input.setText(host.stringsAdapter.pendingValue(re));
        input.setSingleLine(false);
        String name = re.getName();
        DialogUtil.showStyled(builder
                .setTitle(name)
                .setView(inputBox)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String text = input.getText() == null ? "" : input.getText().toString();
                    host.stringsAdapter.stage(re, text);
                    ArscPlusStringsPageOps.updateStringsApply(host);
                }));
    }

    public static void applyStringsStaged(ArscEditorPlusActivity host) {
        if (host.data == null || !host.stringsAdapter.hasStaged()) return;
        final Map<ResourceEntry, String> staged = host.stringsAdapter.stagedCopy();
        ArscPlusFeedbackOps.feedback(host, host.getString(R.string.arsc_applying));
        AppExecutors.io().execute(() -> {
            int updated = 0;
            int invalid = 0;
            for (Map.Entry<ResourceEntry, String> kv : staged.entrySet()) {
                try {
                    Entry e = host.data.defaultEntry(kv.getKey());
                    if (e == null || e.isNull()) {
                        invalid++;
                        continue;
                    }
                    if (host.data.setEntryValue(e, kv.getValue())) updated++;
                    else invalid++;
                } catch (Exception ex) {
                    invalid++;
                }
            }
            final int done = updated;
            final int bad = invalid;
            AppExecutors.runOnUiIfAlive(host, () -> {
                host.stringsAdapter.clearStaged();
                ArscPlusStringsPageOps.updateStringsApply(host);
                if (done > 0) {
                    host.data.pushHistory("Strings replace (" + done + ")", null);
                    ArscPlusDocLifecycleOps.markDirty(host);
                    ArscPlusDocLifecycleOps.rebuildTree(host);
                    host.historyAdapter.refresh();
                }
                ArscPlusStringIoOps.refreshStrings(host);
                ArscPlusFeedbackOps.feedback(host, host.getString(R.string.arsc_updated_invalid, done, bad));
            });
        });
    }
}
