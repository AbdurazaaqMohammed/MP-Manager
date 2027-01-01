package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import androidx.appcompat.app.AlertDialog;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.smali2.Smali;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexClassRenamer;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

final class DexRenameWorkflow {
    private DexRenameWorkflow() {
    }

    static void executeRename(DexEditorActivity activity, String oldSlash, String newSlash, boolean isPackage, boolean modifyCommonStrings) {
        if (activity.classTree == null) return;

        final Set<String> openSmaliTabClasses = new HashSet<>();
        final Map<String, String> openTabsContent = new HashMap<>();
        for (int i = 0; i < activity.tabs.size(); i++) {
            DexEditorActivity.EditorTab tab = activity.tabs.get(i);
            if (tab.type == 0) {
                openSmaliTabClasses.add(tab.className);
                UnifiedEditorFragment ef = activity.getFragmentAtIndex(i);
                String liveText = (ef != null && ef.getEditor() != null) ? ef.getEditor().getText().toString() : "";
                if (!liveText.isEmpty()) {
                    openTabsContent.put(tab.className, liveText);
                } else if (tab.content != null && !tab.content.isEmpty()) {
                    openTabsContent.put(tab.className, tab.content);
                }
            }
        }
        final Set<String> expandedPaths = new HashSet<>();
        DexEditorActivityMergeHelper.collectExpandedPaths(activity.treeRoots, expandedPaths);

        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final java.util.concurrent.atomic.AtomicReference<ExecutorService> poolRef =
                new java.util.concurrent.atomic.AtomicReference<>();
        final ProgressManager pd = new ProgressManager(activity, false)
                .setOperation(R.string.rename)
                .setText(activity.getString(R.string.dex_rename_processing))
                .setCancellable(true)
                .setHideable(false);
        pd.onCancel(() -> {
            cancelled.set(true);
            ExecutorService p = poolRef.get();
            if (p != null) p.shutdownNow();
        });
        pd.show();
        activity.progressDialog = pd;

        Runnable renameTask = () -> {
            try {
                Map<String, ClassDef> snapshot = activity.classTree.snapshotClassMap();
                Map<String, String> pendingMap = activity.classTree.getPendingSmaliMap();

                LinkedHashMap<String, String> renameMap = DexClassRenamer.buildRenameMap(
                        oldSlash, newSlash, isPackage, snapshot.keySet());
                if (renameMap.isEmpty()) return;
                DexClassRenamer.RenameContext ctx = DexClassRenamer.prepare(renameMap, modifyCommonStrings);

                Map<DexBackedDexFile, Boolean> dexRelevantCache = new HashMap<>();
                List<Map.Entry<String, ClassDef>> candidates = new ArrayList<>();
                for (Map.Entry<String, ClassDef> entry : snapshot.entrySet()) {
                    if (cancelled.get()) break;
                    String cls = entry.getKey();
                    if (renameMap.containsKey(cls)
                            || openTabsContent.containsKey(cls)
                            || pendingMap.containsKey(cls)) {
                        candidates.add(entry);
                        continue;
                    }
                    ClassDef def = entry.getValue();
                    if (def instanceof DexBackedClassDef backedDef) {
                        Boolean dexHit = dexRelevantCache.get(backedDef.dexFile);
                        if (dexHit == null) {
                            dexHit = DexClassRenamer.dexMayReference(backedDef.dexFile, ctx);
                            dexRelevantCache.put(backedDef.dexFile, dexHit);
                        }
                        if (!dexHit) {
                            continue;
                        }
                    }
                    if (DexClassRenamer.classMayReference(def, ctx)) {
                        candidates.add(entry);
                    }
                }

                if (cancelled.get()) return;

                int resolvedVer = activity.dexVersion > 0 ? activity.dexVersion : activity.classTree.getOpenedDexVersion();
                final int targetVer = resolvedVer > 0 ? resolvedVer : 35;

                final int total = candidates.size();
                final AtomicInteger processed = new AtomicInteger(0);
                final AtomicInteger totalReplaced = new AtomicInteger(0);
                final AtomicInteger affectedClasses = new AtomicInteger(0);
                final Map<String, ClassDef> assembledDefs = new ConcurrentHashMap<>();
                final Map<String, String> rawPendingSmali = new ConcurrentHashMap<>();
                final Map<String, String> updatedTabsSmali = new ConcurrentHashMap<>();
                final List<String> targetErrors = Collections.synchronizedList(new ArrayList<>());
                final List<String> failedRefClasses = Collections.synchronizedList(new ArrayList<>());

                int numThreads = total > 16
                        ? Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() - 1))
                        : 1;
                ExecutorService pool = numThreads > 1 ? AppExecutors.fixedWorkerPool(numThreads) : null;
                poolRef.set(pool);
                try {
                    if (pool == null) {
                        for (Map.Entry<String, ClassDef> entry : candidates) {
                            if (cancelled.get()) break;
                            activity.processRenameCandidate(entry.getKey(), entry.getValue(), renameMap, ctx,
                                    openSmaliTabClasses, openTabsContent, targetVer, assembledDefs, rawPendingSmali,
                                    updatedTabsSmali, targetErrors, failedRefClasses,
                                    totalReplaced, affectedClasses);
                            int p = processed.incrementAndGet();
                            if (p % 10 == 0 || p == total) {
                                pd.setProgress(p, total);
                            }
                        }
                    } else {
                        List<Future<?>> futures = new ArrayList<>(numThreads);
                        int chunk = Math.max(1, (total + numThreads - 1) / numThreads);
                        for (int start = 0; start < total; start += chunk) {
                            final int from = start;
                            final int to = Math.min(start + chunk, total);
                            futures.add(pool.submit(() -> {
                                for (int idx = from; idx < to; idx++) {
                                    if (cancelled.get()) return;
                                    Map.Entry<String, ClassDef> entry = candidates.get(idx);
                                    activity.processRenameCandidate(entry.getKey(), entry.getValue(), renameMap, ctx,
                                            openSmaliTabClasses, openTabsContent, targetVer, assembledDefs, rawPendingSmali,
                                            updatedTabsSmali, targetErrors, failedRefClasses,
                                            totalReplaced, affectedClasses);
                                    int p = processed.incrementAndGet();
                                    if (p % 10 == 0 || p == total) {
                                        pd.setProgress(p, total);
                                    }
                                }
                            }));
                        }
                        for (Future<?> f : futures) {
                            if (cancelled.get()) break;
                            try {
                                f.get();
                            } catch (InterruptedException | java.util.concurrent.CancellationException ignored) {
                                if (!cancelled.get()) throw ignored;
                            }
                        }
                    }
                } finally {
                    poolRef.set(null);
                    if (pool != null) pool.shutdownNow();
                }

                if (cancelled.get()) return;

                if (!targetErrors.isEmpty()) {
                    String errText = String.join("\n", targetErrors);
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            activity.showErrorDialog(activity.getString(R.string.dex_rename_target_failed, errText)));
                    return;
                }

                activity.classTree.applyClassRenames(renameMap, assembledDefs, rawPendingSmali);
                final List<TreeNode> roots = activity.classTree.buildFullTree();
                final List<TreeNode> modified = activity.classTree.buildEditedFullTree();

                Set<String> mappedExpanded = DexEditorActivityMergeHelper.remapExpandedPaths(expandedPaths, oldSlash, newSlash, isPackage);
                DexEditorActivityMergeHelper.addAncestorPaths(mappedExpanded, newSlash);
                if (isPackage) mappedExpanded.add(newSlash);
                DexEditorActivityMergeHelper.restoreExpandedPaths(roots, mappedExpanded);

                final int finalReplaced = totalReplaced.get();
                final int finalAffected = affectedClasses.get();

                AppExecutors.runOnUiIfAlive(activity, () -> {
                    activity.treeRoots.clear();
                    activity.treeRoots.addAll(roots);
                    activity.modifiedNodes.clear();
                    activity.modifiedNodes.addAll(modified);

                    for (int i = 0; i < activity.historyNodes.size(); i++) {
                        TreeNode hn = activity.historyNodes.get(i);
                        String mapped = renameMap.get(hn.getFullName());
                        if (mapped != null) {
                            activity.historyNodes.set(i, new TreeNode(
                                    SmaliHelper.extractSimpleName(mapped), mapped, 0, false));
                        }
                    }

                    // Pass 1: update open Smali tabs in place before shifting indices.
                    for (int i = 0; i < activity.tabs.size(); i++) {
                        DexEditorActivity.EditorTab tab = activity.tabs.get(i);
                        if (tab.type != 0) continue;
                        String oldTabCls = tab.className;
                        String newCls = renameMap.get(oldTabCls);
                        String updatedSmali = updatedTabsSmali.get(oldTabCls);
                        if (newCls != null) {
                            String newTitle = SmaliHelper.extractSimpleName(newCls);
                            tab.className = newCls;
                            tab.title = newTitle;
                            tab.subtitle = null;
                            UnifiedEditorFragment ef = activity.getFragmentAtIndex(i);
                            if (ef != null) {
                                ef.updateClassInfo(newCls, newTitle);
                                if (updatedSmali != null) {
                                    ef.replaceTextUndoable(updatedSmali);
                                }
                            } else if (updatedSmali != null) {
                                tab.content = updatedSmali;
                            }
                            if (updatedSmali != null) {
                                tab.content = updatedSmali;
                                tab.originalContent = updatedSmali;
                                // Live smali tabs project dirty state from the business session.
                                tab.isModified = ef != null && ef.isBusinessDirty();
                            }
                        } else if (updatedSmali != null) {
                            UnifiedEditorFragment ef = activity.getFragmentAtIndex(i);
                            if (ef != null) {
                                ef.replaceTextUndoable(updatedSmali);
                            }
                            tab.content = updatedSmali;
                            tab.originalContent = updatedSmali;
                            // Live smali tabs project dirty state from the business session.
                            tab.isModified = ef != null && ef.isBusinessDirty();
                        }
                    }

                    // Pass 2: remove stale Java/Graph tabs for renamed classes while preserving selection.
                    boolean removedCurrentTab = false;
                    boolean shiftedCurrentTab = false;
                    for (int i = activity.tabs.size() - 1; i >= 0; i--) {
                        DexEditorActivity.EditorTab tab = activity.tabs.get(i);
                        if (tab.type != 0 && renameMap.containsKey(tab.className)) {
                            activity.tabs.remove(i);
                            if (i == activity.currentTabIndex) {
                                removedCurrentTab = true;
                            } else if (i < activity.currentTabIndex) {
                                activity.currentTabIndex--;
                                shiftedCurrentTab = true;
                            }
                        }
                    }
                    activity.tabAdapter.notifyDataSetChanged();
                    activity.tabsAdapter.notifyDataSetChanged();
                    if (removedCurrentTab || shiftedCurrentTab) {
                        if (activity.tabs.isEmpty()) {
                            activity.currentTabIndex = -1;
                            activity.hideEditor();
                        } else {
                            activity.currentTabIndex = Math.max(0, Math.min(activity.currentTabIndex, activity.tabs.size() - 1));
                            activity.viewPager.setCurrentItem(activity.currentTabIndex, false);
                        }
                    }
                    activity.updateToolbar();

                    activity.needsModifiedTreeRebuild = false;
                    activity.needsExplorerRefresh = true;
                    activity.isChanged = true;
                    activity.refreshExplorerPage(0);
                    activity.refreshExplorerPage(1);

                    Notify_MT.Notify(activity,
                            activity.getString(R.string.info),
                            activity.getString(R.string.dex_rename_result_fmt, finalReplaced, finalAffected),
                            activity.getString(R.string.close));

                    if (!failedRefClasses.isEmpty() && !activity.isFinishing() && !activity.isDestroyed()) {
                        StringBuilder errSb = new StringBuilder();
                        int limit = Math.min(failedRefClasses.size(), 20);
                        for (int i = 0; i < limit; i++) {
                            if (i > 0) errSb.append("\n");
                            errSb.append(failedRefClasses.get(i));
                        }
                        if (failedRefClasses.size() > 20) {
                            errSb.append("\n... and ").append(failedRefClasses.size() - 20).append(" more.");
                        }
                        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(activity)
                                .setTitle(R.string.replacement_errors)
                                .setMessage(errSb.toString())
                                .setPositiveButton(android.R.string.ok, null));
                        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
                        AppFont.applyTo(dialog.findViewById(android.R.id.message));
                        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
                    }
                });
            } catch (Exception e) {
                if (cancelled.get() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(activity, () ->
                        activity.showErrorDialog(e.getMessage() != null ? e.getMessage() : e.toString()));
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
        };
        Future<?> future = AppExecutors.io().submit(renameTask);
        pd.bindFuture(future);
    }
}
