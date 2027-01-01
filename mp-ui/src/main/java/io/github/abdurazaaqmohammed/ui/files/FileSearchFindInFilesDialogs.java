package io.github.abdurazaaqmohammed.ui.files;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.ContentHit;
import io.github.abdurazaaqmohammed.domain.files.FileSearch;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.io.File;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.concurrent.Future;

/** Find-in-files dialog and scan runner feeding the content-hits dialog. */
final class FileSearchFindInFilesDialogs {

    private final FileSearchController ctrl;

    FileSearchFindInFilesDialogs(FileSearchController ctrl) {
        this.ctrl = ctrl;
    }
    public void showFindInFilesDialog() {
        boolean isPane1 = ctrl.activity.lastPaneSelected == 1;
        RecyclerView.Adapter a = ctrl.activity.getCurrentPane().getAdapter();
        File targetFile = null;
        if (a instanceof MainFilesArrayAdapter adapter) {
            if (adapter.isInZip && adapter.values != null && adapter.values.length > 0 && adapter.values[0] instanceof ZipEntryInfo) {
                targetFile = ((ZipEntryInfo) adapter.values[0]).getZipFile();
            }
        }
        if (targetFile == null) {
            targetFile = isPane1 ? ctrl.activity.pane1Folder : ctrl.activity.pane2Folder;
        }
        if (targetFile == null) {
            ctrl.feedback(R.string.find_needs_folder);
            return;
        }
        File startDir = targetFile;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(ctrl.activity);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout box = MpFields.outlinedText(
                dialogContext, ctrl.activity.getString(R.string.text_to_find), null, false);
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
                .setTitle(ctrl.activity.getString(R.string.find_in_files))
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.search_go, null)
                .create();
        KeyboardUtil.focusOnShow(findDialog, queryInput, false);
        findDialog.show();
        ctrl.dialogChrome.applySearchDialogWidth(findDialog);
        DialogUtil.keepButtonsHorizontal(findDialog);
        findDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            box.setError(null);
            String q = queryInput.getText() == null ? "" : queryInput.getText().toString();
            if (q.isEmpty()) {
                box.setError(ctrl.activity.getString(R.string.search_query_needed));
                return;
            }
            boolean matchCase = cbCase.isChecked();
            boolean regex = cbRegex.isChecked();
            if (regex) {
                try {
                    Pattern.compile(q, matchCase ? 0 : Pattern.CASE_INSENSITIVE);
                } catch (PatternSyntaxException e) {
                    box.setError(ctrl.invalidRegexMessage(ctrl.activity, e));
                    InvalidRegexDialog.show(ctrl.activity, e);
                    return;
                }
            }
            findDialog.dismiss();
            runFindInFiles(startDir, q, cbSubfolders.isChecked(), matchCase, regex);
        });
    }

    private void runFindInFiles(File startDir, String query, boolean subfolders, boolean matchCase, boolean regex) {
        if (regex) {
            try {
                Pattern.compile(query, matchCase ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                ctrl.feedbackInvalidRegex(e);
                return;
            }
        }
        ProgressManager pm = new ProgressManager(ctrl.activity, true)
                .setOperation(R.string.find_in_files)
                .setText(ctrl.activity.rss.getString(R.string.searching))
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
            ctrl.activity.handler.post(() -> {
                if (pm.isCancelling() || ctrl.activity.isFinishing() || ctrl.activity.isDestroyed()) return;
                if (hits.isEmpty()) {
                    ctrl.feedback(R.string.no_files_found);
                    return;
                }
                ctrl.showContentHitsDialog(hits, query, regex, matchCase);
            });
        });
        pm.bindFuture(future);
    }

}
