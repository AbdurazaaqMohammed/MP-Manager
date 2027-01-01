package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;

/**
 * Progress, warning and result-delivery UI collaborators for {@link SearchTask}.
 * Extracted from SearchTask. W-13 SF P4.
 */
final class SearchTaskUiOps {

    private SearchTaskUiOps() {
    }

    static void finalizeResults(SearchTask task, List<TreeNode> results) {
        List<TreeNode> tree;
        if (results.isEmpty()) {
            tree = new ArrayList<>();
        } else {
            List<TreeNode> snapshot;
            synchronized (results) {
                snapshot = new ArrayList<>(results);
            }
            
            snapshot.sort(Comparator.comparing(TreeNode::getFullName));

            tree = SearchFragment.buildSearchTreeStructure(snapshot);
            tree.sort((n1, n2) -> {
                if (n1.isDirectory() != n2.isDirectory()) return n1.isDirectory() ? -1 : 1;
                return n1.getName().compareTo(n2.getName());
            });
        }

        task.mainHandler.post(() -> SearchTaskUiOps.onPostExecute(task, tree));
    }

    static void stopSearchWithLimit(SearchTask task, final DexEditorActivity activity) {
        if (!task.isStopped) {
            task.isStopped = true;
            ExecutorService ex = task.executor;
            if (ex != null) ex.shutdownNow();
            if (task.progressDialog != null) {
                task.progressDialog.onFinished();
                task.progressDialog.dismiss();
            }
            task.mainHandler.post(() ->
                    MpFeedback.show(activity, activity.getString(R.string.search_exceed), null));
        }
    }

    static void updateProgress(SearchTask task, int processed, int total) {
        long now = System.currentTimeMillis();
        long last = task.lastProgressUpdateTime.get();
        // The final update (processed == total) is always delivered so the dialog reaches 100%.
        boolean isFinalUpdate = processed >= total;
        if (!isFinalUpdate) {
            // Rate limit: at most one UI post per interval, and only one worker wins the window.
            // Previously `isStopped` forced a post for every remaining class, flooding the main thread.
            if (now - last <= SearchFragment.PROGRESS_UPDATE_INTERVAL_MS) return;
            if (!task.lastProgressUpdateTime.compareAndSet(last, now)) return;
        } else {
            task.lastProgressUpdateTime.set(now);
        }
        if (task.progressDialog != null) {
            task.progressDialog.setProgress(processed, total);
            task.progressDialog.setText("Found: " + task.foundCount.get());
        }
    }

    static void showWarningDialog(SearchTask task) {
        SearchFragment fragment = task.fragmentRef.get();
        if (fragment == null) return;
        DialogUtil.showStyled(BaseDialog.builder(fragment.requireContext())
                .setTitle(R.string.warning)
                .setMessage(R.string.kres)
                .setPositiveButton(R.string.cont, (dialog, which) -> {
                    synchronized (task) {
                        task.hasConfirmedLargeSearch = true;
                        task.warningShown = false;
                        task.notifyAll();
                    }
                })
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> {
                    task.isStopped = true;
                    synchronized (task) {
                        task.warningShown = false;
                        task.notifyAll();
                    }
                })
                .setCancelable(false));
    }

    static void onPostExecute(SearchTask task, final List<TreeNode> tree) {
        if (task.progressDialog != null) {
            task.progressDialog.onFinished(); task.progressDialog.dismiss();
        }
        SearchFragment fragment = task.fragmentRef.get(); if (fragment == null) return; fragment.currentQuery = task.query; final DexEditorActivity activity = (DexEditorActivity) fragment.getActivity();
        if (activity != null) {
            activity.searchNodes.clear(); activity.searchNodes.addAll(tree); fragment.updateSearchInfoBar(); fragment.updateUIState();
            if (fragment.adapter != null) {
                fragment.adapter.setSearchList(true, task.highlightQuery); fragment.adapter.refreshVisibleNodes(); fragment.adapter.notifyDataSetChanged();
            }
        }
    }
}
