package io.github.abdurazaaqmohammed.feature.files;

import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;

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
 * Dialog for batch find/replace across the current folder (optionally
 * recursive) or the current zip-family archive. Counting and applying both run
 * on the io executor; apply only starts after a confirmation that states how
 * many occurrences and files would change.
 */
public final class BatchTextReplaceDialog {

    private BatchTextReplaceDialog() {
    }

    public static void show(MainActivity activity) {
        boolean isPane1 = activity.lastPaneSelected == 1;
        RecyclerView.Adapter<?> adapter = activity.getCurrentPane().getAdapter();
        File archive = null;
        if (adapter instanceof MainFilesArrayAdapter mfa && mfa.isInZip
                && mfa.values != null && mfa.values.length > 0
                && mfa.values[0] instanceof ZipEntryInfo info) {
            archive = info.getZipFile();
        }
        File folder = archive != null ? null
                : (isPane1 ? activity.pane1Folder : activity.pane2Folder);
        if (archive == null && folder == null) {
            Extensions.showMessage(activity, R.string.batch_replace_no_target);
            return;
        }

        final File targetArchive = archive;
        final File targetFolder = folder;
        final boolean inArchive = archive != null;

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 16);
        root.setPadding(pad, dp(activity, 8), pad, 0);

        TextView targetView = new TextView(activity);
        targetView.setTextSize(12);
        String path = inArchive ? archive.getAbsolutePath() : folder.getAbsolutePath();
        targetView.setText(activity.getString(
                inArchive ? R.string.batch_replace_target_archive
                        : R.string.batch_replace_target_folder, path));
        root.addView(targetView);

        TextInputLayout findBox = UiFields.box(activity, activity.getString(R.string.batch_replace_find));
        EditText findInput = UiFields.field(findBox, InputType.TYPE_CLASS_TEXT);
        root.addView(findBox);

        TextInputLayout replaceBox = UiFields.box(activity, activity.getString(R.string.batch_replace_with));
        EditText replaceInput = UiFields.field(replaceBox, InputType.TYPE_CLASS_TEXT);
        root.addView(replaceBox);

        MaterialCheckBox regexCheck = new MaterialCheckBox(activity);
        regexCheck.setText(R.string.regex);
        root.addView(regexCheck);

        MaterialCheckBox caseCheck = new MaterialCheckBox(activity);
        caseCheck.setText(R.string.match_case);
        root.addView(caseCheck);

        MaterialCheckBox subfoldersCheck = new MaterialCheckBox(activity);
        subfoldersCheck.setText(R.string.batch_replace_subfolders);
        subfoldersCheck.setChecked(true);
        root.addView(subfoldersCheck);

        if (inArchive) {
            TextView note = new TextView(activity);
            note.setTextSize(12);
            note.setText(R.string.batch_replace_archive_note);
            note.setPadding(0, dp(activity, 4), 0, 0);
            root.addView(note);
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.batch_replace)
                .setView(root)
                .setPositiveButton(R.string.batch_replace_apply, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            findBox.setError(null);
            String find = text(findInput);
            String replacement = text(replaceInput);
            if (find.isEmpty()) {
                findBox.setError(activity.getString(R.string.batch_replace_empty_find));
                return;
            }
            boolean regex = regexCheck.isChecked();
            if (regex) {
                try {
                    BatchTextReplaceEngine.buildPattern(find, true, caseCheck.isChecked());
                } catch (Exception e) {
                    findBox.setError(activity.getString(R.string.invalid_regex));
                    return;
                }
            }
            boolean matchCase = caseCheck.isChecked();
            boolean subfolders = subfoldersCheck.isChecked();

            ProgressManager pm = new ProgressManager(activity, true)
                    .setOperation(R.string.batch_replace_scanning)
                    .setControllable(true)
                    .setConfirmCancel(false)
                    .show();
            TransferControl control = pm.control();
            AppExecutors.io().execute(() -> {
                BatchTextReplaceEngine.Outcome outcome;
                try {
                    outcome = scan(targetArchive, targetFolder, find, replacement, regex,
                            matchCase, subfolders, control, pm);
                } finally {
                    pm.onFinished();
                    pm.dismiss();
                }
                final BatchTextReplaceEngine.Outcome counted = outcome;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (control.isCancelled()) {
                        Extensions.showMessage(activity, R.string.batch_replace_cancelled);
                        return;
                    }
                    if (counted.occurrences() == 0) {
                        Extensions.showMessage(activity, R.string.batch_replace_no_matches);
                        return;
                    }
                    if (counted.filesChanged() == 0) {
                        Extensions.showMessage(activity, R.string.batch_replace_no_change);
                        return;
                    }
                    new MaterialAlertDialogBuilder(activity)
                            .setTitle(R.string.batch_replace_confirm_title)
                            .setMessage(activity.getString(R.string.batch_replace_confirm,
                                    counted.occurrences(), counted.filesChanged()))
                            .setPositiveButton(R.string.batch_replace_apply, (d2, w2) -> {
                                dialog.dismiss();
                                runApply(activity, targetArchive, targetFolder, find, replacement,
                                        regex, matchCase, subfolders, isPane1);
                            })
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                });
            });
        });
    }

    private static BatchTextReplaceEngine.Outcome scan(File archive, File folder, String find,
            String replacement, boolean regex, boolean matchCase, boolean subfolders,
            TransferControl control, ProgressManager pm) {
        BatchTextReplaceEngine.Progress progress = new BatchTextReplaceEngine.Progress() {
            @Override
            public void onFile(File file, int scanned) {
                pm.setText(file.getAbsolutePath());
                pm.setItems(scanned, 0);
            }

            @Override
            public void onEntry(File archiveFile, String entryName, int scanned) {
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
        return archive != null
                ? BatchTextReplaceEngine.runArchive(archive, find, replacement, regex,
                        matchCase, subfolders, false, progress)
                : BatchTextReplaceEngine.runFolder(folder, find, replacement, regex,
                        matchCase, subfolders, false, progress);
    }

    private static void runApply(MainActivity activity, File archive, File folder, String find,
            String replacement, boolean regex, boolean matchCase, boolean subfolders,
            boolean isPane1) {
        ProgressManager pm = new ProgressManager(activity, true)
                .setOperation(R.string.batch_replace)
                .setControllable(true)
                .setConfirmCancel(false)
                .show();
        TransferControl control = pm.control();
        AppExecutors.io().execute(() -> {
            BatchTextReplaceEngine.Outcome outcome;
            try {
                BatchTextReplaceEngine.Progress progress = new BatchTextReplaceEngine.Progress() {
                    @Override
                    public void onFile(File file, int scanned) {
                        pm.setText(file.getAbsolutePath());
                        pm.setItems(scanned, 0);
                    }

                    @Override
                    public void onEntry(File archiveFile, String entryName, int scanned) {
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
                outcome = archive != null
                        ? BatchTextReplaceEngine.runArchive(archive, find, replacement, regex,
                                matchCase, subfolders, true, progress)
                        : BatchTextReplaceEngine.runFolder(folder, find, replacement, regex,
                                matchCase, subfolders, true, progress);
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            final BatchTextReplaceEngine.Outcome applied = outcome;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (control.isCancelled()) {
                    Extensions.showMessage(activity, R.string.batch_replace_cancelled);
                    return;
                }
                Extensions.showMessage(activity, activity.getString(R.string.batch_replace_done,
                        applied.occurrences(), applied.filesChanged()));
                try {
                    activity.reloadPane(isPane1, true);
                } catch (Exception ignored) {
                }
            });
        });
    }

    private static String text(EditText edit) {
        return edit.getText() != null ? edit.getText().toString() : "";
    }

    private static int dp(MainActivity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
