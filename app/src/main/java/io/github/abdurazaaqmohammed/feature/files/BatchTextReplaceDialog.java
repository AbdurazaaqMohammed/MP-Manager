package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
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

    private static void feedback(android.app.Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(android.app.Activity activity,
                                 @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.getString(resId));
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
            feedback(activity, R.string.batch_replace_no_target);
            return;
        }

        final File targetArchive = archive;
        final File targetFolder = folder;
        final boolean inArchive = archive != null;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(dialogContext, 16);
        root.setPadding(pad, dp(dialogContext, 8), pad, 0);

        TextView targetView = smallLabel(dialogContext);
        String path = inArchive ? archive.getAbsolutePath() : folder.getAbsolutePath();
        targetView.setText(dialogContext.getString(
                inArchive ? R.string.batch_replace_target_archive
                        : R.string.batch_replace_target_folder, path));
        root.addView(targetView);

        TextInputLayout findBox = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.batch_replace_find), null, false);
        EditText findInput = findBox.getEditText();
        findInput.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(findBox);
        LinearLayout.LayoutParams findLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        findLp.topMargin = dp(dialogContext, 8);
        root.addView(findBox, findLp);

        TextInputLayout replaceBox = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.batch_replace_with), null, false);
        EditText replaceInput = replaceBox.getEditText();
        replaceInput.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(replaceBox);
        LinearLayout.LayoutParams replaceLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        replaceLp.topMargin = dp(dialogContext, 8);
        root.addView(replaceBox, replaceLp);

        MaterialCheckBox regexCheck = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.regex), false, null);
        root.addView(regexCheck);

        MaterialCheckBox caseCheck = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case), false, null);
        root.addView(caseCheck);

        MaterialCheckBox subfoldersCheck = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.batch_replace_subfolders), true, null);
        root.addView(subfoldersCheck);

        if (inArchive) {
            TextView note = smallLabel(dialogContext);
            note.setText(R.string.batch_replace_archive_note);
            note.setPadding(0, dp(dialogContext, 4), 0, 0);
            root.addView(note);
        }

        NestedScrollView scroll = new NestedScrollView(dialogContext);
        scroll.setFillViewport(false);
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder
                .setTitle(R.string.batch_replace)
                .setView(scroll)
                .setPositiveButton(R.string.batch_replace_apply, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            findBox.setError(null);
            replaceBox.setError(null);
            String find = text(findInput);
            String replacement = text(replaceInput);
            if (find.isEmpty()) {
                findBox.setError(activity.getString(R.string.batch_replace_empty_find));
                return;
            }
            boolean regex = regexCheck.isChecked();
            if (regex) {
                try {
                    BatchTextReplaceEngine.validateReplacement(find, replacement, true,
                            caseCheck.isChecked());
                } catch (PatternSyntaxException e) {
                    findBox.setError(e.getIndex() >= 0
                            ? activity.getString(R.string.invalid_regex_at_index, e.getIndex())
                            : activity.getString(R.string.invalid_regex));
                    InvalidRegexDialog.show(activity, e);
                    return;
                } catch (IllegalArgumentException e) {
                    replaceBox.setError(
                            activity.getString(R.string.batch_replace_invalid_replacement));
                    return;
                }
            }
            boolean matchCase = caseCheck.isChecked();
            boolean subfolders = subfoldersCheck.isChecked();

            ProgressManager pm = new ProgressManager(activity, false)
                    .setOperation(R.string.batch_replace_scanning)
                    .setControllable(true)
                    .setConfirmCancel(false)
                    .show();
            TransferControl control = pm.control();
            java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
                BatchTextReplaceEngine.Outcome outcome;
                try {
                    outcome = scan(targetArchive, targetFolder, find, replacement, regex,
                            matchCase, subfolders, control, pm);
                } catch (TransferCancelledException e) {
                    outcome = BatchTextReplaceEngine.Outcome.cancelled(0, 0, 0, 0);
                } catch (Exception e) {
                    outcome = new BatchTextReplaceEngine.Outcome(0, 0, 0, 0, false, true,
                            e.getMessage());
                } finally {
                    pm.onFinished();
                    pm.dismiss();
                }
                final BatchTextReplaceEngine.Outcome counted = outcome;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (counted.cancelled() || control.isCancelled()) {
                        feedback(activity, R.string.batch_replace_cancelled);
                        return;
                    }
                    if (counted.failed()) {
                        showFailed(activity, counted);
                        return;
                    }
                    if (counted.occurrences() == 0) {
                        feedback(activity, R.string.batch_replace_no_matches);
                        return;
                    }
                    if (counted.filesChanged() == 0) {
                        feedback(activity, R.string.batch_replace_no_change);
                        return;
                    }
                    AlertDialog confirmation = DialogUtil.showHorizontal(
                            BaseDialog.builder(activity)
                                    .setTitle(R.string.batch_replace_confirm_title)
                                    .setMessage(activity.getString(R.string.batch_replace_confirm,
                                            counted.occurrences(), counted.filesChanged()))
                                    .setPositiveButton(R.string.batch_replace_apply, (d2, w2) -> {
                                        dialog.dismiss();
                                        runApply(activity, targetArchive, targetFolder, find, replacement,
                                                regex, matchCase, subfolders, isPane1);
                                    })
                                    .setNegativeButton(android.R.string.cancel, null));
                    applyChrome(confirmation);
                });
            });
            pm.bindFuture(future);
        });
    }

    private static BatchTextReplaceEngine.Outcome scan(File archive, File folder, String find,
            String replacement, boolean regex, boolean matchCase, boolean subfolders,
            TransferControl control, ProgressManager pm) {
        BatchTextReplaceEngine.Progress progress = progress(pm, control);
        return archive != null
                ? BatchTextReplaceEngine.runArchive(archive, ArchiveStagingStore.getSession(archive),
                        find, replacement, regex, matchCase, subfolders, false, progress)
                : BatchTextReplaceEngine.runFolder(folder, find, replacement, regex,
                        matchCase, subfolders, false, progress);
    }

    private static BatchTextReplaceEngine.Progress progress(ProgressManager pm, TransferControl control) {
        return new BatchTextReplaceEngine.Progress() {
            @Override
            public void onFile(File file, int scanned) {
                pm.setText(file.getAbsolutePath());
            }

            @Override
            public void onEntry(File archiveFile, String entryName, int scanned) {
                pm.setText(entryName);
            }

            @Override
            public void onProgress(String label, int done, int total) {
                pm.setText(label);
                if (total > 0) {
                    pm.setProgress(Math.min(done, total), total);
                    pm.setItems(done, total);
                } else {
                    pm.setItems(done, 0);
                }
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

    private static void runApply(MainActivity activity, File archive, File folder, String find,
            String replacement, boolean regex, boolean matchCase, boolean subfolders,
            boolean isPane1) {
        ProgressManager pm = new ProgressManager(activity, false)
                .setOperation(R.string.batch_replace)
                .setControllable(true)
                .setConfirmCancel(false)
                .show();
        TransferControl control = pm.control();
        final boolean deferStage = archive != null && ArchiveStagingStore.shouldStage(activity, archive);
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            BatchTextReplaceEngine.Outcome outcome;
            ArchiveStagingSession stagingSession = null;
            try {
                BatchTextReplaceEngine.Progress progress = progress(pm, control);
                if (deferStage) {
                    MainActivity.ArchiveParent parent = activity.archiveParentOf(archive.getAbsolutePath());
                    stagingSession = ArchiveStagingStore.getOrCreateSession(
                            activity.getCacheDir(),
                            archive,
                            parent != null && parent.outerZip() != null ? parent.outerZip().getAbsolutePath() : null,
                            parent != null ? parent.entryPath() : null);
                }
                outcome = archive != null
                        ? BatchTextReplaceEngine.runArchive(archive, stagingSession, find, replacement, regex,
                                matchCase, subfolders, true, progress)
                        : BatchTextReplaceEngine.runFolder(folder, find, replacement, regex,
                                matchCase, subfolders, true, progress);
            } catch (TransferCancelledException e) {
                outcome = BatchTextReplaceEngine.Outcome.cancelled(0, 0, 0, 0);
            } catch (Exception e) {
                outcome = new BatchTextReplaceEngine.Outcome(0, 0, 0, 0, false, true,
                        e.getMessage());
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            final BatchTextReplaceEngine.Outcome applied = outcome;
            final ArchiveStagingSession finalStaged = stagingSession;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (applied.cancelled() || control.isCancelled()) {
                    feedback(activity, R.string.batch_replace_cancelled);
                    return;
                }
                if (applied.failed()) {
                    showFailed(activity, applied);
                    return;
                }
                feedback(activity, activity.getString(R.string.batch_replace_done,
                        applied.occurrences(), applied.filesChanged()));
                try {
                    if (deferStage && archive != null) {
                        activity.refreshPanesViewingArchive(archive);
                        if (finalStaged != null && !finalStaged.isEmpty()) {
                            feedback(activity, activity.getString(
                                    R.string.archive_staged_notice, finalStaged.pendingCount()));
                        }
                    } else {
                        activity.reloadPane(isPane1, true);
                    }
                } catch (Exception ignored) {
                }
            });
        });
        pm.bindFuture(future);
    }

    private static void showFailed(MainActivity activity, BatchTextReplaceEngine.Outcome outcome) {
        String detail = outcome.error();
        feedback(activity, detail != null && !detail.isEmpty()
                ? activity.getString(R.string.batch_replace_failed, detail)
                : activity.getString(R.string.batch_replace_failed_generic));
    }

    private static String text(EditText edit) {
        return edit.getText() != null ? edit.getText().toString() : "";
    }

    private static TextView smallLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(label);
        return label;
    }

    private static void applyChrome(AlertDialog dialog) {
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
