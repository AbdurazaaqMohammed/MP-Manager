package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.os.Handler;

import java.util.List;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.dex.CompilationOptions;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Loads the dex workspace off the UI thread and publishes trees to the activity. */
final class DexLoadDexTask implements Runnable {
    private final DexEditorActivity activity;

    DexLoadDexTask(DexEditorActivity activity) {
        this.activity = activity;
    }

    @Override
    public void run() {
        try {
            if (activity.coreLoadCancelled || Thread.currentThread().isInterrupted()
                    || activity.isDestroyed() || activity.session.isClosed()) return;
            boolean firstLoad = activity.session.tree() == null;
            DexTreePort loaded = activity.session.load();
            if (activity.coreLoadCancelled || Thread.currentThread().isInterrupted()
                    || activity.isDestroyed() || activity.session.isClosed()) return;
            activity.classTree = loaded;
            activity.classTree.setSaveStateListener((changed, saved) -> { activity.isChanged = changed; activity.isSaved = saved; });
            if (firstLoad) activity.applyPersistedCompilationOptions();
            else {
                CompilationOptions options = activity.classTree.getCompilationOptions();
                activity.sessionOptions.dexVersion = options.dexVersion;
                activity.sessionOptions.removeAllDebug = options.removeAllDebug;
                activity.sessionOptions.removeDebugSource = options.removeDebugSource;
                activity.sessionOptions.removeDebugLine = options.removeDebugLine;
                activity.sessionOptions.removeDebugParam = options.removeDebugParam;
                activity.sessionOptions.removeDebugPrologue = options.removeDebugPrologue;
                activity.sessionOptions.removeDebugLocal = options.removeDebugLocal;
            }
            // Pre-build trees in background to avoid UI lag
            final List<TreeNode> roots = activity.classTree.buildFullTree();
            if (activity.coreLoadCancelled || Thread.currentThread().isInterrupted()
                    || activity.isDestroyed() || activity.session.isClosed()) return;
            final List<TreeNode> modified = activity.classTree.buildEditedFullTree();

            int loadedDexVer = 35;
            try {
                loadedDexVer = activity.classTree.getOpenedDexVersion();
            } catch (Exception ignored) {
            }
            if (loadedDexVer <= 0) loadedDexVer = activity.dexPref.getInt("dexVer", 35);
            final int finalVer = loadedDexVer > 0 ? loadedDexVer : 35;

            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (activity.coreLoadCancelled || activity.isDestroyed() || activity.session.isClosed()) return;
                try {
                    activity.dexVersion = finalVer;
                    activity.treeRoots.clear();
                    activity.treeRoots.addAll(roots);
                    activity.modifiedNodes.clear();
                    activity.modifiedNodes.addAll(modified);
                    activity.needsModifiedTreeRebuild = false;
                    activity.needsExplorerRefresh = true;
                    // update toolbar
                    activity.updateToolbar();
                    activity.refreshExplorerPage(0);
                    // Strings are expensive to parse, so they load on
                    // demand when the Strings tab is opened (see the
                    // ViewPager callback) - never eagerly at startup.
                    // Only exception: the tab is already on screen here,
                    // e.g. entered via the "openTab" extra, whose tab
                    // callback ran before the class tree existed.
                    if (activity.explorerViewPager.getCurrentItem() == 3 && activity.stringList.isEmpty()) activity.loadStrings();
                    if (activity.retainedView.editorVisible && activity.retainedView.selectedTab >= 0
                            && activity.retainedView.selectedTab < activity.tabs.size()) activity.showEditor(activity.retainedView.selectedTab);
                    else if (activity.openTabRequested < 0) activity.showTreeView();
                    EditorLongPressHints.showIfNeeded(activity, "dex_editor", R.string.dex_editor_plus,
                            EditorLongPressHints.minimizeHint(),
                            EditorLongPressHints.hint(R.string.lp_target_class_header, R.string.lp_action_class_menu),
                            EditorLongPressHints.hint(R.string.lp_target_method_header, R.string.lp_action_select_method),
                            EditorLongPressHints.hint(R.string.lp_target_dex_tree_item, R.string.lp_action_dex_tree_menu),
                            EditorLongPressHints.translateHint());
                } catch (Exception e) {
                    handleUiThreadError(e);
                }
            });
        } catch (final Exception e) {
            activity.showProcessingProgress(false);
            if (activity.coreLoadCancelled || TransferCancelledException.isCancellation(e)) {
                AppExecutors.runOnUiIfAlive(activity, activity::finish);
            } else {
                AppExecutors.runOnUiIfAlive(activity, () -> showErrorDialog(e));
            }
        } finally {
            if (!activity.isDestroyed()) activity.showProcessingProgress(false);
        }
    }

    private void handleUiThreadError(Exception e) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(activity.getString(R.string.error));
        builder.setMessage(activity.getString(R.string.ui_update_failed, e.getMessage()));
        builder.setPositiveButton(android.R.string.ok, null);
        try {
            AlertDialog dialog = DialogUtil.showStyled(builder);
            AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
            AppFont.applyTo(dialog.findViewById(android.R.id.message));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        } catch (android.view.WindowManager.BadTokenException ignored) {
            // Same swallow as Notify_MT.Dlg_Style: window token not yet valid.
        }
    }

    private void showErrorDialog(final Exception e) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(activity.getString(R.string.error));
        builder.setMessage(activity.getString(R.string.failed_to_process_dex_files, e.getMessage()));
        builder.setPositiveButton(R.string.go_back, (dialog, which) -> activity.finish());
        builder.setCancelable(false);
        try {
            AlertDialog dialog = DialogUtil.showStyled(builder);
            AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
            AppFont.applyTo(dialog.findViewById(android.R.id.message));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        } catch (android.view.WindowManager.BadTokenException ignored) {
            // Same swallow as Notify_MT.Dlg_Style: window token not yet valid.
        }
    }
}
