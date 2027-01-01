package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.main.ZipListingOps.ZipRead;
import java.io.File;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import static io.github.abdurazaaqmohammed.util.io.FileUtils.doesNotHaveStoragePerm;

/** W-13 pass 3 (R32): zip pane load cluster extracted from MainActivity. Collaborator holds back-ref {@code main}. Bodies byte-identical. */
final class ZipPaneLoadOps {
    private final MainActivity main;

    ZipPaneLoadOps(MainActivity activity) {
        this.main = activity;
    }

    public void loadZipFolderInPane(File zipFile, String path, boolean pane1, boolean addToHistory) {
        loadZipFolderInPane(zipFile, path, pane1, addToHistory, null);
    }

    /**
     * @param afterBind optional main-thread hook running right after the new
     *                  adapter is bound (e.g. scroll restore). Null to skip.
     */
    public void loadZipFolderInPane(File zipFile, String path, boolean pane1, boolean addToHistory, Runnable afterBind) {
        ArchiveExitGuardOps.guardPaneArchiveExit(main, pane1, zipFile,
                () -> loadZipFolderInPaneUnchecked(zipFile, path, pane1, addToHistory, afterBind));
    }

    void loadZipFolderInPaneUnchecked(File zipFile, String path, boolean pane1, boolean addToHistory, Runnable afterBind) {
        main.invalidatePaneLoad(pane1);
        final long gen = pane1 ? main.paneLoadGen1 : main.paneLoadGen2;
        main.saveCurrentPaneScroll(pane1);
        String targetKey = zipFile == null ? null : "zip:" + zipFile.getAbsolutePath() + "!" + (path == null ? "" : path);
        final int[] saved = main.sameZipFolderShown(zipFile, path, pane1) ? main.capturePaneScroll(pane1) : main.paneStateOps.getSavedScrollForLocation(pane1, targetKey);
        final ProgressManager[] zipPm = new ProgressManager[1];
        final Future<?>[] loadFuture = new Future<?>[1];
        final boolean[] loadFinished = new boolean[]{false};
        final Runnable dismissZipPm = () -> {
            ProgressManager pm = zipPm[0];
            zipPm[0] = null;
            if (pm != null) {
                try {
                    pm.onFinished();
                    pm.dismiss();
                } catch (Exception ignored) {
                }
            }
        };
        final Runnable showProgressRunnable = () -> {
            if (!loadFinished[0] && gen == (pane1 ? main.paneLoadGen1 : main.paneLoadGen2) && !main.isFinishing() && !main.isDestroyed()) {
                ProgressManager pm = new ProgressManager(main, true)
                        .setCancellable(true)
                        .setOperation(main.getString(R.string.loading))
                        .setFile(zipFile.getName());
                pm.setText(main.getString(R.string.loading));
                if (loadFuture[0] != null) pm.bindFuture(loadFuture[0]);
                pm.onCancel(() -> {
                    main.invalidatePaneLoad(pane1);
                    main.ensurePaneNotBlank(pane1);
                });
                zipPm[0] = pm;
                pm.show();
            }
        };
        if (zipFile != null && zipFile.length() > 20L * 1024 * 1024) {
            main.handler.postDelayed(showProgressRunnable, 120);
        }
        loadFuture[0] = main.listingExecutor.submit(() -> {
            if (zipFile == null || !zipFile.exists()
                    || (!main.pendingDeletes.isEmpty() && main.isPendingDeleteOrDescendant(zipFile))) {
                main.handler.post(() -> {
                    loadFinished[0] = true;
                    main.handler.removeCallbacks(showProgressRunnable);
                    dismissZipPm.run();
                });
                File validFallback = main.findNearestExistingParent(zipFile != null ? zipFile.getParentFile() : null);
                if (validFallback != null) {
                    AppExecutors.runOnUiIfAlive(main, () -> {
                        if (main.paneLoadOps.isNetworkPaneLoadCurrent(pane1, gen)) main.loadFolderInPaneAsync(validFallback, pane1, false);
                    });
                }
                return;
            }
            if (ArchiveBrowseUtil.detectArchiveType(zipFile) == ArchiveBrowseUtil.ArchiveType.NONE) {
                main.handler.post(() -> {
                    loadFinished[0] = true;
                    main.handler.removeCallbacks(showProgressRunnable);
                    dismissZipPm.run();
                    MpFeedback.show(main, main.getString(R.string.cannot_open_item) + " (" + zipFile.getName() + ")", main.findViewById(R.id.bottomBar));
                    main.ensurePaneNotBlank(pane1);
                });
                return;
            }
            final ZipRead[] readHolder = new ZipRead[1];
            try {
                ArchivePasswordPrompt.runWithPassword(
                        main, zipFile, false,
                        () -> main.handler.post(() -> {
                            main.handler.removeCallbacks(showProgressRunnable);
                            dismissZipPm.run();
                        }),
                        pw -> readHolder[0] = main.readZipFolder(zipFile, path, pw));
            } catch (OutOfMemoryError oom) {
                // A huge central directory can exhaust the heap; an Error is
                // not caught below and would crash instead of reporting.
                main.handler.post(() -> {
                    loadFinished[0] = true;
                    main.handler.removeCallbacks(showProgressRunnable);
                    dismissZipPm.run();
                    MpFeedback.show(main, main.getString(R.string.out_of_memory_operation), main.findViewById(R.id.bottomBar));
                    main.ensurePaneNotBlank(pane1);
                });
                return;
            } catch (Exception e) {
                main.handler.post(() -> {
                    loadFinished[0] = true;
                    main.handler.removeCallbacks(showProgressRunnable);
                    dismissZipPm.run();
                });
                if (TransferCancelledException.isCancellation(e)
                        || Thread.currentThread().isInterrupted()
                        || gen != (pane1 ? main.paneLoadGen1 : main.paneLoadGen2)) {
                    main.handler.post(() -> main.ensurePaneNotBlank(pane1));
                    return;
                }
                if (zipFile != null && !zipFile.exists()) {
                    File validFallback = main.findNearestExistingParent(zipFile.getParentFile());
                    if (validFallback != null) {
                        AppExecutors.runOnUiIfAlive(main, () -> {
                            if (main.paneLoadOps.isNetworkPaneLoadCurrent(pane1, gen)) main.loadFolderInPaneAsync(validFallback, pane1, false);
                        });
                    }
                    return;
                }
                main.handler.post(() -> {
                    try {
                        if (!main.isFinishing() && !main.isDestroyed()) new ErrorUtil(main).showError(e);
                    } catch (Exception ignored) {
                    }
                    main.ensurePaneNotBlank(pane1);
                });
                return;
            }
            final ZipRead read = readHolder[0];
            try {
                main.sortZipEntries(read.entries(), zipFile.getPath() + "!" + path);
            } catch (Exception ignored) {
            }
            main.handler.post(() -> {
                loadFinished[0] = true;
                main.handler.removeCallbacks(showProgressRunnable);
                dismissZipPm.run();
                try {
                    if (main.isFinishing() || main.isDestroyed()) return;
                    if (gen != (pane1 ? main.paneLoadGen1 : main.paneLoadGen2)) return;
                    main.bindZipFolder(read, zipFile, path, pane1, addToHistory);
                } catch (Exception ignored) {
                    return;
                }
                if (saved != null) main.restorePaneScroll(pane1, saved);
                if (afterBind != null) {
                    try {
                        afterBind.run();
                    } catch (Exception ignored) {
                    }
                }
            });
        });
    }
}
