package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.files.FolderDiffEngine;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Future;

final class MainCompareOps {
    private final MainActivity main;

    MainCompareOps(MainActivity activity) {
        this.main = activity;
    }

    void performFolderCompare() {
        File baseDir = main.pane1Folder;
        File targetDir = main.pane2Folder;
        if (baseDir == null || targetDir == null) {
            MpFeedback.show(main, main.getString(R.string.compare_folders_err), main.findViewById(R.id.bottomBar));
            return;
        }

        ProgressManager pm = new ProgressManager(main, false)
                .setCancellable(true)
                .setOperation(main.getString(R.string.comparing_folders));
        pm.setText(main.getString(R.string.comparing_folders));
        pm.setProgress(0, 1);
        pm.show();

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                FolderDiffEngine.DiffResult res =
                        FolderDiffEngine.compare(baseDir, targetDir, pm.control(), (done, total, name) -> {
                            int safeTotal = Math.max(1, total);
                            pm.setProgress(done, safeTotal);
                            pm.setItems(done, safeTotal);
                            if (name != null) pm.setFile(name);
                        });
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                Map<String, Integer> colorMap = new HashMap<>();
                for (Map.Entry<String, FolderDiffEngine.DiffStatus> entry : res.statusByName.entrySet()) {
                    if (entry.getValue() == FolderDiffEngine.DiffStatus.ADDED) {
                        colorMap.put(entry.getKey(), main.COLOR_DIFF_ADDED);
                    } else if (entry.getValue() == FolderDiffEngine.DiffStatus.MODIFIED) {
                        colorMap.put(entry.getKey(), main.COLOR_DIFF_MODIFIED);
                    }
                }

                AppExecutors.runOnUiIfAlive(main, () -> {
                    if (pm.isCancelling()) return;
                    main.locateDiffOps.setDiffColorsPane2(colorMap);
                    String summary = main.getString(R.string.compare_folders_result, res.countAdded, res.countModified, res.countIdentical);
                    MpFeedback.show(main, summary, main.findViewById(R.id.bottomBar));
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)
                        || pm.isCancelling()
                        || Thread.currentThread().isInterrupted()) {
                    return;
                }
                AppExecutors.runOnUiIfAlive(main, () ->
                        new ErrorUtil(main).showError(e));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    File outermostArchive(File staged) {
        File cur = staged;
        try {
            for (int i = 0; i < 6 && cur != null; i++) {
                ArchiveParent p = main.archiveParentOf(cur.getAbsolutePath());
                if (p == null || p.outerZip() == null || !p.outerZip().isFile()) break;
                cur = p.outerZip();
            }
        } catch (Exception ignored) {
        }
        return cur;
    }
}