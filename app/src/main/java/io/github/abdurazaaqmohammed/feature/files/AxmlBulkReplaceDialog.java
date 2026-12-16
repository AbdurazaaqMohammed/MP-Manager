package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.text.InputType;
import android.view.View;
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
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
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
 * Dialog for bulk find/replace across all binary AXML entries of the current
 * archive. Counting and applying run on the io executor; apply starts only
 * after a confirmation that states how many replacements and files change.
 */
public final class AxmlBulkReplaceDialog {

    private AxmlBulkReplaceDialog() {
    }

    private static void feedback(android.app.Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(android.app.Activity activity,
                                 @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.getString(resId));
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
            feedback(activity, R.string.axml_replace_no_target);
            return;
        }
        final File targetArchive = archive;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(dialogContext, 16);
        root.setPadding(pad, dp(dialogContext, 8), pad, 0);

        TextView targetView = smallLabel(dialogContext);
        targetView.setText(dialogContext.getString(R.string.axml_replace_target,
                archive.getAbsolutePath()));
        root.addView(targetView);

        final String[] modeLabels = {
                dialogContext.getString(R.string.axml_replace_mode_text),
                dialogContext.getString(R.string.axml_replace_mode_string),
                dialogContext.getString(R.string.axml_replace_mode_res_id),
                dialogContext.getString(R.string.axml_replace_mode_color)
        };

        TextInputLayout findBox = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.axml_replace_find), null, false);
        EditText findInput = findBox.getEditText();
        findInput.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(findBox);
        LinearLayout.LayoutParams findLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        findLp.topMargin = dp(dialogContext, 8);

        TextInputLayout replaceBox = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.axml_replace_with), null, false);
        EditText replaceInput = replaceBox.getEditText();
        replaceInput.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(replaceBox);
        LinearLayout.LayoutParams replaceLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        replaceLp.topMargin = dp(dialogContext, 8);

        TextView modeHelp = smallLabel(dialogContext);
        modeHelp.setText(R.string.axml_replace_mode_text_help);

        MaterialCheckBox regexCheck = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.regex), false, null);

        MaterialCheckBox caseCheck = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case), false, null);

        final int[] mode = {0};
        TextInputLayout modeLayout = MpFields.exposedSelect(dialogContext,
                dialogContext.getString(R.string.axml_replace_mode), modeLabels, 0, position -> {
            mode[0] = position;
            int help = position == 0 ? R.string.axml_replace_mode_text_help
                    : position == 1 ? R.string.axml_replace_mode_string_help
                    : position == 2 ? R.string.axml_replace_mode_res_id_help
                    : R.string.axml_replace_mode_color_help;
            modeHelp.setText(help);
            boolean structural = position == 2 || position == 3;
            // TextInputEditText exposes the layout label as its hint; use the
            // separate placeholder for mode-specific input guidance.
            findBox.setPlaceholderText(position == 2 ? activity.getString(R.string.axml_replace_find_res_id)
                    : position == 3 ? activity.getString(R.string.axml_replace_find_color)
                    : activity.getString(R.string.axml_replace_find));
            replaceBox.setPlaceholderText(position == 2 ? activity.getString(R.string.axml_replace_with_res_id)
                    : position == 3 ? activity.getString(R.string.axml_replace_with_color)
                    : activity.getString(R.string.axml_replace_with));
            regexCheck.setVisibility(structural ? android.view.View.GONE : android.view.View.VISIBLE);
            caseCheck.setVisibility(structural ? android.view.View.GONE : android.view.View.VISIBLE);
        });
        LinearLayout.LayoutParams modeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        modeLp.topMargin = dp(dialogContext, 8);
        root.addView(modeLayout, modeLp);
        root.addView(findBox, findLp);
        root.addView(replaceBox, replaceLp);
        root.addView(modeHelp);
        root.addView(regexCheck);
        root.addView(caseCheck);

        // Bound measurement because AppCompat replaces custom-view LayoutParams.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout initially reserves only the footer minimum.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog dialog = builder
                .setTitle(R.string.axml_replace)
                .setView(scroll)
                .setPositiveButton(R.string.axml_replace_apply, null)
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
                    // TEXT feeds the replacement to Matcher.replaceAll, so
                    // its group references are validated too; STRING mode
                    // only compiles the pattern (replacement is literal).
                    if (selected == AxmlBulkReplaceEngine.Mode.TEXT) {
                        BatchTextReplaceEngine.validateReplacement(find, replacement, true,
                                caseCheck.isChecked());
                    } else {
                        BatchTextReplaceEngine.buildPattern(find, true, caseCheck.isChecked());
                    }
                } catch (PatternSyntaxException e) {
                    findBox.setError(e.getIndex() >= 0
                            ? activity.getString(R.string.invalid_regex_at_index, e.getIndex())
                            : activity.getString(R.string.invalid_regex));
                    InvalidRegexDialog.show(activity, e);
                    return;
                } catch (IllegalArgumentException e) {
                    replaceBox.setError(activity.getString(
                            R.string.axml_replace_invalid_replacement));
                    return;
                }
            }
            boolean matchCase = caseCheck.isChecked();
            boolean regex = regexCheck.isChecked();
            AxmlBulkReplaceEngine.Options options = new AxmlBulkReplaceEngine.Options(
                    selected, find, replacement, regex, matchCase);

            ProgressManager pm = new ProgressManager(activity, false)
                    .setOperation(R.string.axml_replace_scanning)
                    .setControllable(true)
                    .setConfirmCancel(false)
                    .show();
            TransferControl control = pm.control();
            java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
                AxmlBulkReplaceEngine.Outcome outcome;
                try {
                    outcome = AxmlBulkReplaceEngine.run(targetArchive, activity,
                            ArchiveStagingStore.getSession(targetArchive), options,
                            false, progress(pm, control));
                } catch (TransferCancelledException e) {
                    outcome = AxmlBulkReplaceEngine.Outcome.cancelled(0, 0, 0, 0);
                } catch (Exception e) {
                    outcome = new AxmlBulkReplaceEngine.Outcome(0, 0, 0, 0, false, true,
                            e.getMessage());
                } finally {
                    pm.onFinished();
                    pm.dismiss();
                }
                final AxmlBulkReplaceEngine.Outcome counted = outcome;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (counted.cancelled() || control.isCancelled()) {
                        feedback(activity, R.string.axml_replace_cancelled);
                        return;
                    }
                    if (counted.failed()) {
                        showFailed(activity, counted);
                        return;
                    }
                    if (counted.replacements() == 0) {
                        feedback(activity, R.string.axml_replace_no_matches);
                        return;
                    }
                    if (counted.filesChanged() == 0) {
                        feedback(activity, R.string.axml_replace_no_change);
                        return;
                    }
                    AlertDialog confirmation = DialogUtil.showHorizontal(
                            BaseDialog.builder(activity)
                                    .setTitle(R.string.axml_replace_confirm_title)
                                    .setMessage(activity.getString(R.string.axml_replace_confirm,
                                            counted.replacements(), counted.filesChanged()))
                                    .setPositiveButton(R.string.axml_replace_apply, (d2, w2) -> {
                                        dialog.dismiss();
                                        runApply(activity, targetArchive, options, isPane1);
                                    })
                                    .setNegativeButton(android.R.string.cancel, null));
                    applyChrome(confirmation);
                });
            });
            pm.bindFuture(future);
        });
    }

    private static void runApply(MainActivity activity, File archive,
            AxmlBulkReplaceEngine.Options options, boolean isPane1) {
        ProgressManager pm = new ProgressManager(activity, false)
                .setOperation(R.string.axml_replace)
                .setControllable(true)
                .setConfirmCancel(false)
                .show();
        TransferControl control = pm.control();
        final boolean deferStage = archive != null && ArchiveStagingStore.shouldStage(activity, archive);
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            AxmlBulkReplaceEngine.Outcome outcome;
            ArchiveStagingSession stagingSession = null;
            try {
                if (deferStage) {
                    MainActivity.ArchiveParent parent = activity.archiveParentOf(archive.getAbsolutePath());
                    stagingSession = ArchiveStagingStore.getOrCreateSession(
                            activity.getCacheDir(),
                            archive,
                            parent != null && parent.outerZip() != null ? parent.outerZip().getAbsolutePath() : null,
                            parent != null ? parent.entryPath() : null);
                }
                outcome = AxmlBulkReplaceEngine.run(archive, activity, stagingSession, options, true,
                        progress(pm, control));
            } catch (TransferCancelledException e) {
                outcome = AxmlBulkReplaceEngine.Outcome.cancelled(0, 0, 0, 0);
            } catch (Exception e) {
                outcome = new AxmlBulkReplaceEngine.Outcome(0, 0, 0, 0, false, true,
                        e.getMessage());
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            final AxmlBulkReplaceEngine.Outcome applied = outcome;
            final ArchiveStagingSession finalStaged = stagingSession;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (applied.cancelled() || control.isCancelled()) {
                    feedback(activity, R.string.axml_replace_cancelled);
                    return;
                }
                if (applied.failed()) {
                    showFailed(activity, applied);
                    return;
                }
                feedback(activity, activity.getString(R.string.axml_replace_done,
                        applied.replacements(), applied.filesChanged()));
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

    private static void showFailed(MainActivity activity, AxmlBulkReplaceEngine.Outcome outcome) {
        String detail = outcome.error();
        feedback(activity, detail != null && !detail.isEmpty()
                ? activity.getString(R.string.axml_replace_failed, detail)
                : activity.getString(R.string.axml_replace_failed_generic));
    }

    private static AxmlBulkReplaceEngine.Progress progress(ProgressManager pm, TransferControl control) {
        return new AxmlBulkReplaceEngine.Progress() {
            @Override
            public void onFile(String entryName, int scanned) {
                pm.setText(entryName);
            }

            @Override
            public void onProgress(String entryName, int done, int total) {
                pm.setText(entryName);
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

    private static String text(EditText edit) {
        return edit.getText() != null ? edit.getText().toString() : "";
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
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
