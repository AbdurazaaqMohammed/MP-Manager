package io.github.abdurazaaqmohammed.feature.files;

import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import android.widget.ArrayAdapter;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Dialog for bulk find/replace across all binary AXML entries of the current
 * archive. Counting and applying run on the io executor; apply starts only
 * after a confirmation that states how many replacements and files change.
 */
public final class AxmlBulkReplaceDialog {

    private AxmlBulkReplaceDialog() {
    }

    private static final AxmlBulkReplaceEngine.Mode[] MODES = {
            AxmlBulkReplaceEngine.Mode.TEXT,
            AxmlBulkReplaceEngine.Mode.STRING,
            AxmlBulkReplaceEngine.Mode.RES_ID,
            AxmlBulkReplaceEngine.Mode.COLOR
    };

    public static void show(MainActivity activity) {
        boolean isPane1 = activity.lastPaneSelected == 1;
        RecyclerView.Adapter<?> adapter = activity.getCurrentPane().getAdapter();
        File archive = null;
        if (adapter instanceof MainFilesArrayAdapter mfa && mfa.isInZip
                && mfa.values != null && mfa.values.length > 0
                && mfa.values[0] instanceof ZipEntryInfo info) {
            archive = info.getZipFile();
        }
        if (archive == null) {
            Extensions.showMessage(activity, R.string.axml_replace_no_target);
            return;
        }
        final File targetArchive = archive;

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 16);
        root.setPadding(pad, dp(activity, 8), pad, 0);

        TextView targetView = new TextView(activity);
        targetView.setTextSize(12);
        targetView.setText(activity.getString(R.string.axml_replace_target,
                archive.getAbsolutePath()));
        root.addView(targetView);

        TextInputLayout modeLayout = UiFields.dropdownBox(activity,
                activity.getString(R.string.axml_replace_mode));
        final String[] modeLabels = {
                activity.getString(R.string.axml_replace_mode_text),
                activity.getString(R.string.axml_replace_mode_string),
                activity.getString(R.string.axml_replace_mode_res_id),
                activity.getString(R.string.axml_replace_mode_color)
        };
        MaterialAutoCompleteTextView modeView = new MaterialAutoCompleteTextView(modeLayout.getContext());
        UiFields.ensureInputPadding(modeView);
        modeView.setInputType(InputType.TYPE_NULL);
        modeView.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_list_item_1, modeLabels));
        modeView.setText(modeLabels[0], false);
        modeView.setOnClickListener(v -> modeView.showDropDown());
        modeView.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) modeView.showDropDown();
        });
        modeLayout.addView(modeView);
        root.addView(modeLayout);

        TextInputLayout findBox = UiFields.box(activity, activity.getString(R.string.axml_replace_find));
        EditText findInput = UiFields.field(findBox, InputType.TYPE_CLASS_TEXT);
        root.addView(findBox);

        TextInputLayout replaceBox = UiFields.box(activity, activity.getString(R.string.axml_replace_with));
        EditText replaceInput = UiFields.field(replaceBox, InputType.TYPE_CLASS_TEXT);
        root.addView(replaceBox);

        TextView modeHelp = new TextView(activity);
        modeHelp.setTextSize(12);
        modeHelp.setText(R.string.axml_replace_mode_text_help);
        root.addView(modeHelp);

        MaterialCheckBox regexCheck = new MaterialCheckBox(activity);
        regexCheck.setText(R.string.regex);
        root.addView(regexCheck);

        MaterialCheckBox caseCheck = new MaterialCheckBox(activity);
        caseCheck.setText(R.string.match_case);
        root.addView(caseCheck);

        final int[] mode = {0};
        modeView.setOnItemClickListener((parent, view, position, id) -> {
            mode[0] = position;
            int help = position == 0 ? R.string.axml_replace_mode_text_help
                    : position == 1 ? R.string.axml_replace_mode_string_help
                    : position == 2 ? R.string.axml_replace_mode_res_id_help
                    : R.string.axml_replace_mode_color_help;
            modeHelp.setText(help);
            boolean structural = position == 2 || position == 3;
            findInput.setHint(position == 2 ? activity.getString(R.string.axml_replace_find_res_id)
                    : position == 3 ? activity.getString(R.string.axml_replace_find_color)
                    : activity.getString(R.string.axml_replace_find));
            replaceInput.setHint(position == 2 ? activity.getString(R.string.axml_replace_with_res_id)
                    : position == 3 ? activity.getString(R.string.axml_replace_with_color)
                    : activity.getString(R.string.axml_replace_with));
            regexCheck.setVisibility(structural ? android.view.View.GONE : android.view.View.VISIBLE);
            caseCheck.setVisibility(structural ? android.view.View.GONE : android.view.View.VISIBLE);
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.axml_replace)
                .setView(root)
                .setPositiveButton(R.string.axml_replace_apply, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            findBox.setError(null);
            replaceBox.setError(null);
            String find = text(findInput);
            String replacement = text(replaceInput);
            if (find.isEmpty()) {
                findBox.setError(activity.getString(R.string.axml_replace_empty_find));
                return;
            }
            AxmlBulkReplaceEngine.Mode selected = MODES[mode[0]];
            if (selected == AxmlBulkReplaceEngine.Mode.RES_ID) {
                if (AxmlBulkReplaceEngine.parseResourceId(find) == null) {
                    findBox.setError(activity.getString(R.string.axml_replace_invalid_res_id));
                    return;
                }
                if (AxmlBulkReplaceEngine.parseResourceId(replacement) == null) {
                    replaceBox.setError(activity.getString(R.string.axml_replace_invalid_res_id));
                    return;
                }
            } else if (selected == AxmlBulkReplaceEngine.Mode.COLOR) {
                if (AxmlBulkReplaceEngine.parseColor(find) == null) {
                    findBox.setError(activity.getString(R.string.axml_replace_invalid_color));
                    return;
                }
                if (AxmlBulkReplaceEngine.parseColor(replacement) == null) {
                    replaceBox.setError(activity.getString(R.string.axml_replace_invalid_color));
                    return;
                }
            } else if (regexCheck.isChecked()) {
                try {
                    BatchTextReplaceEngine.buildPattern(find, true, caseCheck.isChecked());
                } catch (Exception e) {
                    findBox.setError(activity.getString(R.string.invalid_regex));
                    return;
                }
            }
            boolean matchCase = caseCheck.isChecked();
            boolean regex = regexCheck.isChecked();
            AxmlBulkReplaceEngine.Options options = new AxmlBulkReplaceEngine.Options(
                    selected, find, replacement, regex, matchCase);

            ProgressManager pm = new ProgressManager(activity, true)
                    .setOperation(R.string.axml_replace_scanning)
                    .setControllable(true)
                    .setConfirmCancel(false)
                    .show();
            TransferControl control = pm.control();
            AppExecutors.io().execute(() -> {
                AxmlBulkReplaceEngine.Outcome outcome;
                try {
                    outcome = AxmlBulkReplaceEngine.run(targetArchive, activity, options,
                            false, progress(pm, control));
                } finally {
                    pm.onFinished();
                    pm.dismiss();
                }
                final AxmlBulkReplaceEngine.Outcome counted = outcome;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (control.isCancelled()) {
                        Extensions.showMessage(activity, R.string.axml_replace_cancelled);
                        return;
                    }
                    if (counted.replacements() == 0) {
                        Extensions.showMessage(activity, R.string.axml_replace_no_matches);
                        return;
                    }
                    if (counted.filesChanged() == 0) {
                        Extensions.showMessage(activity, R.string.axml_replace_no_change);
                        return;
                    }
                    new MaterialAlertDialogBuilder(activity)
                            .setTitle(R.string.axml_replace_confirm_title)
                            .setMessage(activity.getString(R.string.axml_replace_confirm,
                                    counted.replacements(), counted.filesChanged()))
                            .setPositiveButton(R.string.axml_replace_apply, (d2, w2) -> {
                                dialog.dismiss();
                                runApply(activity, targetArchive, options, isPane1);
                            })
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                });
            });
        });
    }

    private static void runApply(MainActivity activity, File archive,
            AxmlBulkReplaceEngine.Options options, boolean isPane1) {
        ProgressManager pm = new ProgressManager(activity, true)
                .setOperation(R.string.axml_replace)
                .setControllable(true)
                .setConfirmCancel(false)
                .show();
        TransferControl control = pm.control();
        AppExecutors.io().execute(() -> {
            AxmlBulkReplaceEngine.Outcome outcome;
            try {
                outcome = AxmlBulkReplaceEngine.run(archive, activity, options, true,
                        progress(pm, control));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            final AxmlBulkReplaceEngine.Outcome applied = outcome;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (control.isCancelled()) {
                    Extensions.showMessage(activity, R.string.axml_replace_cancelled);
                    return;
                }
                Extensions.showMessage(activity, activity.getString(R.string.axml_replace_done,
                        applied.replacements(), applied.filesChanged()));
                try {
                    activity.reloadPane(isPane1, true);
                } catch (Exception ignored) {
                }
            });
        });
    }

    private static AxmlBulkReplaceEngine.Progress progress(ProgressManager pm, TransferControl control) {
        return new AxmlBulkReplaceEngine.Progress() {
            @Override
            public void onFile(String entryName, int scanned) {
                pm.setText(entryName);
                pm.setItems(scanned, 0);
            }

            @Override
            public boolean isCancelled() {
                return control.isCancelled();
            }

            @Override
            public void checkpoint() {
                control.checkpoint();
            }
        };
    }

    private static String text(EditText edit) {
        return edit.getText() != null ? edit.getText().toString() : "";
    }

    private static int dp(MainActivity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
