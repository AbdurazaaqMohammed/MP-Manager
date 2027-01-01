package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.view.View;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.dex.BatchExportRules;
import io.github.abdurazaaqmohammed.domain.editor.dex.RemovalSnapshot;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.TreeAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexBatchExporter;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;

class DexBatchExportController {
    private final DexEditorActivity activity;

    DexBatchExportController(DexEditorActivity activity) {
        this.activity = activity;
    }

    TreeAdapter currentTreeAdapter() {
        try {
            Fragment currentFragment = activity.getSupportFragmentManager().findFragmentByTag("f" + (2000 + activity.explorerViewPager.getCurrentItem()));
            if (currentFragment instanceof ExplorerPageFragment) {
                RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
                if (rv != null && rv.getAdapter() instanceof TreeAdapter adapter) return adapter;
            }
        } catch (Exception ignored) {}
        return null;
    }

    void showBatchExportDialog() {
        TreeAdapter adapter = currentTreeAdapter();
        List<TreeNode> selected = adapter == null ? null : adapter.getSelectedNodes();
        if (selected == null || selected.isEmpty() || activity.classTree == null) {
            MpFeedback.show(activity, activity.getString(R.string.dex_export_none), null);
            return;
        }
        String[] formats = {activity.getString(R.string.dex_export_smali), activity.getString(R.string.dex_export_dex), activity.getString(R.string.dex_export_jar)};
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(activity)
                .setTitle(R.string.dex_export_title)
                .setItems(formats, (d, which) -> openExportFolderPicker(selected, which))
                .setNegativeButton(android.R.string.cancel, null));
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private void openExportFolderPicker(List<TreeNode> selected, int format) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.preferenceKey = "dex_export";
        FilePickerDialog picker = new FilePickerDialog(activity, props);
        picker.setTitle(activity.getString(R.string.dex_export_choose_folder));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0) return;
            runBatchExport(selected, format, new File(files[0]));
        });
        picker.show();
    }

    private void runBatchExport(List<TreeNode> selected, int format, File destDir) {
        if (destDir == null || !destDir.isDirectory()) {
            activity.showErrorDialog(activity.getString(R.string.dex_export_none));
            return;
        }
        final ProgressManager pm = new ProgressManager(activity, false)
                .setOperation(R.string.exporting)
                .setText(activity.getString(R.string.exporting))
                .setCancellable(true)
                .setHideable(false)
                .show();
        activity.progressDialog = pm;
        AppExecutors.io().execute(() -> {
            try {
                List<String> types = DexBatchExporter.resolveTypes(activity.classTree, selected);
                if (types.isEmpty()) throw new Exception(activity.getString(R.string.dex_export_none));
                int version = activity.classTree.getOpenedDexVersion();
                Map<String, ClassDef> defs = DexBatchExporter.resolveDefs(activity.classTree, types, version,
                        pm.control(), pm::setProgress);
                String done;
                if (format == DexBatchExporter.FORMAT_DEX) {
                    File out = DexBatchExporter.exportDex(defs, version, destDir, "classes",
                            pm.control(), pm::setProgress);
                    done = activity.getString(R.string.exported_to_X, out.getAbsolutePath());
                } else if (format == DexBatchExporter.FORMAT_JAR) {
                    File out = DexBatchExporter.exportJar(defs, version, activity.getCacheDir(), destDir, "classes",
                            pm.control(), pm::setProgress);
                    done = activity.getString(R.string.exported_to_X, out.getAbsolutePath());
                } else {
                    File smaliDir = new File(destDir, "smali");
                    smaliDir.mkdirs();
                    int n = DexBatchExporter.exportSmali(activity.classTree, defs, smaliDir,
                            pm.control(), pm::setProgress);
                    done = activity.getString(R.string.exported_to_X, smaliDir.getAbsolutePath()) + " (" + n + ")";
                }
                String finalDone = done;
                AppExecutors.runOnUiIfAlive(activity, () ->
                        MpFeedback.show(activity, finalDone, null));
            } catch (Exception e) {
                boolean cancelled = BatchExportRules.defaultInstance.isCancelFailure(pm.isCancelling(), TransferCancelledException.isCancellation(e));
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (cancelled) {
                        MpFeedback.show(activity, activity.getString(R.string.cancelled), null);
                    } else {
                        activity.showErrorDialog(e.toString());
                    }
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
    }

    View.OnClickListener deleteButtonClickListener() { return new DeleteButtonClickListener(); }

    // batch class deletion function
    private class DeleteButtonClickListener implements View.OnClickListener {
        @Override
        public void onClick(View view) {
            Fragment currentFragment = activity.getSupportFragmentManager().findFragmentByTag("f" + (2000 + activity.explorerViewPager.getCurrentItem()));
            if (!(currentFragment instanceof ExplorerPageFragment)) {
                return;
            }
            RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
            if (rv == null || !(rv.getAdapter() instanceof TreeAdapter adapter)) {
                return;
            }
            List<TreeNode> selected = adapter.getSelectedNodes();
            if (selected == null || selected.isEmpty()) {
                return;
            }
            MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
            builder.setTitle(R.string.delete);
            builder.setMessage(activity.getString(R.string.confirm_delete_selected_count, selected.size()));
            builder.setPositiveButton(R.string.delete, (dialog, which) ->
                    deleteTreeTargetsWithUndo(new ArrayList<>(selected), true, () -> {
                        adapter.removeSelectedNodes();
                        adapter.setSelectionMode(false);
                        activity.showMultipleFabs(false);
                        activity.fabDelete.hide();
                    }));
            builder.setNegativeButton(android.R.string.cancel, null);
            AlertDialog dialog = DialogUtil.showStyled(builder);
            AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
            AppFont.applyTo(dialog.findViewById(android.R.id.message));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        }
    }

    void deleteTreeTargetsWithUndo(List<TreeNode> targets, boolean batch, Runnable uiCleanup) {
        if (activity.classTree == null || targets == null || targets.isEmpty()) return;
        final List<String> namesToDelete = new ArrayList<>();
        final List<String> rawNames = new ArrayList<>();
        final List<Boolean> rawDirs = new ArrayList<>();
        for (TreeNode node : targets) {
            if (node == null || node.getFullName() == null) continue;
            String fullName = node.getFullName();
            namesToDelete.add(fullName + (node.isDirectory() ? "/" : ""));
            rawNames.add(fullName);
            rawDirs.add(node.isDirectory());
        }
        if (namesToDelete.isEmpty()) return;

        final List<DexEditorActivity.EditorTab> closedTabSnapshots = snapshotTabsForDeletion(rawNames, rawDirs);
        final ProgressManager pm = batch
                ? new ProgressManager(activity, false)
                        .setOperation(R.string.deleting_classes)
                        .setText(activity.getString(R.string.deleting_classes))
                        .setCancellable(true)
                        .setHideable(false)
                        .show()
                : null;
        if (pm != null) activity.progressDialog = pm;

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                if (pm != null) pm.control().checkpoint();
                RemovalSnapshot snapshot = activity.classTree.removeClassesWithSnapshot(namesToDelete);
                final List<TreeNode> roots = activity.classTree.buildFullTree();
                final List<TreeNode> modified = activity.classTree.buildEditedFullTree();
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    for (int i = 0; i < rawNames.size(); i++) {
                        activity.removeTabsForClass(rawNames.get(i), rawDirs.get(i));
                    }
                    if (uiCleanup != null) uiCleanup.run();
                    activity.treeRoots.clear();
                    activity.treeRoots.addAll(roots);
                    activity.modifiedNodes.clear();
                    activity.modifiedNodes.addAll(modified);
                    activity.needsModifiedTreeRebuild = false;
                    activity.needsExplorerRefresh = true;
                    activity.isChanged = true;
                    activity.refreshExplorerPage(0);
                    activity.refreshExplorerPage(1);
                    if (activity.tabsAdapter != null) activity.tabsAdapter.notifyDataSetChanged();
                    if (snapshot.size() > 0) showDeleteUndoSnackbar(snapshot, closedTabSnapshots);
                });
            } catch (Exception e) {
                if (pm != null && (TransferCancelledException.isCancellation(e) || pm.isCancelling())) {
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            MpFeedback.show(activity, activity.getString(R.string.cancelled), null));
                } else {
                    AppExecutors.runOnUiIfAlive(activity, () -> activity.showErrorDialog(e.toString()));
                }
            } finally {
                if (pm != null) {
                    pm.onFinished();
                    pm.dismiss();
                }
            }
        });
        if (pm != null) pm.bindFuture(future);
    }

    private List<DexEditorActivity.EditorTab> snapshotTabsForDeletion(List<String> rawNames, List<Boolean> rawDirs) {
        List<DexEditorActivity.EditorTab> snapshots = new ArrayList<>();
        for (DexEditorActivity.EditorTab tab : activity.tabs) {
            boolean matches = false;
            for (int i = 0; i < rawNames.size(); i++) {
                String name = rawNames.get(i);
                if (rawDirs.get(i) ? tab.className.startsWith(name + "/") : tab.className.equals(name)) {
                    matches = true;
                    break;
                }
            }
            if (matches) {
                DexEditorActivity.EditorTab copy = new DexEditorActivity.EditorTab(tab.className, tab.title, tab.subtitle, tab.content, tab.type);
                copy.originalContent = tab.originalContent;
                copy.isModified = tab.isModified;
                copy.isReadOnly = tab.isReadOnly;
                snapshots.add(copy);
            }
        }
        return snapshots;
    }

    private void showDeleteUndoSnackbar(RemovalSnapshot snapshot, List<DexEditorActivity.EditorTab> closedTabs) {
        View anchor = activity.viewPager != null ? activity.viewPager : activity.getWindow().getDecorView();
        // Feedback needs an action button: quick undo after class or package deletion.
        Snackbar.make(anchor, activity.getString(R.string.deleted_count, snapshot.size()), Snackbar.LENGTH_LONG)
                .setAction(R.string.undo, v -> undoClassDeletion(snapshot, closedTabs))
                .show();
    }

    private void undoClassDeletion(RemovalSnapshot snapshot, List<DexEditorActivity.EditorTab> closedTabs) {
        if (activity.classTree == null) return;
        AppExecutors.io().execute(() -> {
            int restored = activity.classTree.restoreRemovedClasses(snapshot);
            final List<TreeNode> roots = activity.classTree.buildFullTree();
            final List<TreeNode> modified = activity.classTree.buildEditedFullTree();
            AppExecutors.runOnUiIfAlive(activity, () -> {
                activity.treeRoots.clear();
                activity.treeRoots.addAll(roots);
                activity.modifiedNodes.clear();
                activity.modifiedNodes.addAll(modified);
                activity.needsModifiedTreeRebuild = false;
                activity.needsExplorerRefresh = true;
                for (DexEditorActivity.EditorTab saved : closedTabs) {
                    if (activity.getTabForClassName(saved.className, saved.type) != null) continue;
                    DexEditorActivity.EditorTab copy = new DexEditorActivity.EditorTab(saved.className, saved.title, saved.subtitle,
                            saved.content, saved.type);
                    copy.originalContent = saved.originalContent;
                    copy.isModified = saved.isModified;
                    copy.isReadOnly = saved.isReadOnly;
                    activity.tabs.add(copy);
                }
                if (activity.tabAdapter != null) activity.tabAdapter.notifyDataSetChanged();
                if (activity.tabsAdapter != null) activity.tabsAdapter.notifyDataSetChanged();
                activity.refreshExplorerPage(0);
                activity.refreshExplorerPage(1);
                MpFeedback.show(activity, activity.getString(R.string.undo_delete_restored, restored), null);
            });
        });
    }
}
