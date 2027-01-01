package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.DexResourceResolveApi;
import io.github.abdurazaaqmohammed.re.api.DexResourceResolveHolder;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;

/** Resource-id resolution runner for the current smali tab. */
final class DexResourceResolveRunner {

    private DexResourceResolveRunner() {
    }

    static void resolveResourceIdsInCurrentSmali(DexEditorActivity activity) {
        UnifiedEditorFragment frag = activity.getCurrentFragment();
        if (frag == null || frag.getEditor() == null) return;
        String currentText = frag.getEditor().getText().toString();
        java.util.List<String> dexPaths = activity.getIntent().getStringArrayListExtra("SelectedDexFiles");
        String explicitApk = activity.getIntent().getStringExtra("apkPath");
        java.io.File candidate = DexResourceResolveHolder.getDefault()
                .findCandidateArscOrApk(dexPaths, explicitApk);
        if (candidate != null) {
            applyResourceResolutionFromFile(activity, frag, candidate, currentText);
            return;
        }
        io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog.Properties props =
                new io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog.Properties();
        props.selection_type = io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog.FILE_SELECT;
        props.selection_mode = io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog.SINGLE_MODE;
        props.extensions = new String[]{"apk", "arsc", "zip"};
        io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog picker =
                new io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog(activity, props);
        picker.setTitle(activity.getString(R.string.dex_resolve_res_pick_apk));
        picker.setDialogSelectionListener(paths -> {
            if (paths != null && paths.length > 0) {
                applyResourceResolutionFromFile(activity, frag, new java.io.File(paths[0]), currentText);
            }
        });
        picker.show();
    }

    private static void applyResourceResolutionFromFile(DexEditorActivity activity, UnifiedEditorFragment frag,
                                                 java.io.File apkOrArsc,
                                                 String originalSmali) {
        io.github.abdurazaaqmohammed.util.misc.AppExecutors.io().execute(() -> {
            try {
                // Extraction scans the whole snapshot; keep it off the UI thread.
                if (DexResourceResolveHolder.getDefault()
                        .extractUniqueResourceIds(originalSmali).isEmpty()) {
                    io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(activity,
                            () -> MpFeedback.show(activity, activity.getString(R.string.dex_resolve_res_none_found), null));
                    return;
                }
                java.util.Map<Integer, String> resMap =
                        DexResourceResolveHolder.getDefault().loadResourceMapFromFile(apkOrArsc);
                DexResourceResolveApi.Report result = DexResourceResolveHolder.getDefault()
                        .annotateSmaliResourceIdsWithReport(originalSmali, resMap);
                io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(activity, () -> {
                    // The editor is editable while the table loads; never replace
                    // newer content with the snapshot that was sent to the worker.
                    if (frag != activity.getCurrentFragment() || frag.getEditor() == null
                            || !frag.getEditor().getText().toString().equals(originalSmali)) {
                        MpFeedback.show(activity, activity.getString(R.string.dex_resolve_res_stale), null);
                        return;
                    }
                    if (result.resolvedIds == 0 || result.text.equals(originalSmali)) {
                        MpFeedback.show(activity, activity.getString(R.string.dex_resolve_res_none_found), null);
                        return;
                    }
                    io.github.rosemoe.sora.text.Content content = frag.getEditor().getText();
                    int lastLine = content.getLineCount() - 1;
                    int lastColumn = content.getColumnCount(lastLine);
                    content.beginBatchEdit();
                    try {
                        content.replace(0, 0, lastLine, lastColumn, result.text);
                    } finally {
                        content.endBatchEdit();
                    }
                    MpFeedback.show(activity, activity.getString(R.string.dex_resolve_res_applied,
                            result.resolvedIds), null);
                });
            } catch (Exception e) {
                io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(activity,
                        () -> activity.showErrorDialog(e.getMessage()));
            }
        });
    }
}
