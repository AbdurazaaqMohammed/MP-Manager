// Split from FileSearchController: find-in-files dialog and scan.
package io.github.abdu.ui.files;

import androidx.recyclerview.widget.RecyclerView;
import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import java.io.File;
import java.util.List;
import java.util.concurrent.Future;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdu.domain.files.ContentHit;
import io.github.abdu.domain.files.FileSearch;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.InvalidRegexDialog;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class FileSearchFindOps {

    private FileSearchFindOps() {}

    public static void showFindInFilesDialog(FileSearchController host) {
        MainActivity activity = host.activity;
        boolean isPane1 = activity.lastPaneSelected == 1;
        RecyclerView.Adapter a = activity.getCurrentPane().getAdapter();
        File targetFile = null;
        if (a instanceof MainFilesArrayAdapter adapter) {
            if (adapter.isInZip && adapter.values != null && adapter.values.length > 0 && adapter.values[0] instanceof ZipEntryInfo) {
                targetFile = ((ZipEntryInfo) adapter.values[0]).getZipFile();
            }
        }
        if (targetFile == null) {
            targetFile = isPane1 ? activity.pane1Folder : activity.pane2Folder;
        }
        if (targetFile == null) {
            host.feedback(R.string.find_needs_folder);
            return;
        }
        File startDir = targetFile;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout box = MpFields.outlinedText(
                dialogContext, activity.getString(R.string.text_to_find), null, false);
        EditText queryInput = box.getEditText();
        if (queryInput != null) {
            queryInput.setInputType(InputType.TYPE_CLASS_TEXT);
            MpFields.allowLongText(box);
            AppFont.applyTo(queryInput);
        }
        root.addView(box);
        MaterialCheckBox cbSubfolders = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.search_subfolders), true, null);
        root.addView(cbSubfolders);
        MaterialCheckBox cbCase = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case), false, null);
        MaterialCheckBox cbRegex = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.regex), false, null);
        root.addView(cbCase);
        root.addView(cbRegex);
        TextView scope = new TextView(dialogContext);
        scope.setText(startDir.getPath());
        scope.setTextSize(12);
        AppFont.applyTo(scope);
        root.addView(scope);
        AlertDialog findDialog = builder
                .setTitle(activity.getString(R.string.find_in_files))
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.search_go, null)
                .create();
        KeyboardUtil.focusOnShow(findDialog, queryInput, false);
        findDialog.show();
        host.dialogChrome.applySearchDialogWidth(findDialog);
        DialogUtil.keepButtonsHorizontal(findDialog);
        findDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            box.setError(null);
            String q = queryInput.getText() == null ? "" : queryInput.getText().toString();
            if (q.isEmpty()) {
                box.setError(activity.getString(R.string.search_query_needed));
                return;
            }
            boolean matchCase = cbCase.isChecked();
            boolean regex = cbRegex.isChecked();
            if (regex) {
                try {
                    Pattern.compile(q, matchCase ? 0 : Pattern.CASE_INSENSITIVE);
                } catch (PatternSyntaxException e) {
                    box.setError(FileSearchController.invalidRegexMessage(activity, e));
                    InvalidRegexDialog.show(activity, e);
                    return;
                }
            }
            findDialog.dismiss();
            runFindInFiles(host, startDir, q, cbSubfolders.isChecked(), matchCase, regex);
        });
    }

    static void runFindInFiles(FileSearchController host, File startDir, String query, boolean subfolders, boolean matchCase, boolean regex) {
        MainActivity activity = host.activity;
        if (regex) {
            try {
                Pattern.compile(query, matchCase ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                host.feedbackInvalidRegex(e);
                return;
            }
        }
        ProgressManager pm = new ProgressManager(activity, true)
                .setOperation(R.string.find_in_files)
                .setText(activity.rss.getString(R.string.searching))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            List<ContentHit> hits;
            try {
                hits = FileSearch.findInFiles(startDir, query, subfolders, matchCase, regex,
                        new FileSearch.Progress() {
                            @Override
                            public void onProgress(int scanned) {
                                if (scanned % 50 == 0) {
                                    pm.setText(scanned + " files…");
                                }
                            }

                            @Override
                            public boolean isCancelled() {
                                return pm.isCancelling() || Thread.currentThread().isInterrupted();
                            }
                        });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            activity.handler.post(() -> {
                if (pm.isCancelling() || activity.isFinishing() || activity.isDestroyed()) return;
                if (hits.isEmpty()) {
                    host.feedback(R.string.no_files_found);
                    return;
                }
                FileSearchContentHitsOps.showContentHitsDialog(host, hits, query, regex, matchCase);
            });
        });
        pm.bindFuture(future);
    }
}
