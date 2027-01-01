package io.github.abdurazaaqmohammed.ui.main;

import android.os.Bundle;
import android.text.TextUtils;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginEvents;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.internal.StartupPrivileges;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.system.UpdateUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;
import java.util.List;

/**
 * W-13 pass 2 (R17): post-attach startup loads, warm-ups and the update
 * check extracted from MainActivity onCreate. Bodies byte-identical;
 * instance access via {@code main}; onCreate locals arrive as parameters.
 */
final class StartupLoadOps {
    private StartupLoadOps() {
    }

    static void runStartupLoads(MainActivity main, String locate, Bundle startupState, File startHome1, File startHome2, AppSettingsPrefsPort settings) {
        main.handler.post(() -> {
            try {
                // Filter bar is created lazily on first use (menu/back press);
                // it ships GONE so building it eagerly only delayed first frame.
                main.setupNavigationButtons();
                main.refreshSidebarAsync(main.getSidebarSectionOrder());
                // Main UI is attached: fire the once-per-process launch event
                // (guard lives in PluginEvents) and evaluate the toolbar hook.
                try {
                    PluginEvents.appLaunched(main.getApplicationContext());
                } catch (Exception ignored) {
                }
                main.refreshPluginToolbarButton();
                boolean deferredEnabled = main.uiPrefs().deferredArchiveSave();
                if (deferredEnabled) {
                    ArchiveStagingStore.init(main.getCacheDir());
                    List<ArchiveStagingSession> restoredSessions = ArchiveStagingStore.restoreFromDisk(main.getCacheDir());
                    for (ArchiveStagingSession s : restoredSessions) {
                        if (s.outerArchivePath() != null && s.outerEntryPath() != null) {
                            main.noteArchiveParent(s.archiveFile(), new File(s.outerArchivePath()), s.outerEntryPath());
                        }
                    }
                }
                boolean restored = false;
                if (TextUtils.isEmpty(locate) && startupState != null
                        && (startupState.containsKey("pane1_path") || startupState.containsKey("pane2_path"))) {
                    restored = StartupRestoreOps.restorePanesFromSavedState(main, startupState);
                    if (restored && deferredEnabled) main.updateArchiveSaveButtons();
                }
                if (!restored) {
                    boolean locateMode = !TextUtils.isEmpty(locate);
                    ArchiveStagingStore.OpenPanesState dirtyPanes = deferredEnabled
                            ? ArchiveStagingStore.readOpenPanes(main.getCacheDir()) : null;
                    boolean restoreDirtyP1 = !locateMode && dirtyPanes != null && dirtyPanes.pane1Archive() != null
                            && ArchiveStagingStore.hasPendingChanges(dirtyPanes.pane1Archive());
                    boolean restoreDirtyP2 = dirtyPanes != null && dirtyPanes.pane2Archive() != null
                            && ArchiveStagingStore.hasPendingChanges(dirtyPanes.pane2Archive());
                    // Real listing off the main thread. Startup-folder
                    // resolution can hit the elevated backend (shell), so it
                    // runs on the worker too, then binds back on the main thread.
                    main.listingExecutor.execute(() -> {
                        File target1 = null;
                        File target2 = null;
                        try {
                            if (!locateMode && !restoreDirtyP1) target1 = StartupRestoreOps.resolveStartupFolder(main, true, startHome1);
                        } catch (Exception ignored) {
                        }
                        try {
                            if (!restoreDirtyP2) target2 = StartupRestoreOps.resolveStartupFolder(main, false, startHome2);
                        } catch (Exception ignored) {
                        }
                        if (target1 == null) target1 = startHome1;
                        if (target2 == null) target2 = startHome2;
                        final File f1 = target1;
                        final File f2 = target2;
                        main.handler.post(() -> {
                            if (main.isFinishing() || main.isDestroyed()) return;
                            try {
                                if (restoreDirtyP1) {
                                    main.loadZipFolderInPaneUnchecked(
                                            dirtyPanes.pane1Archive(),
                                            dirtyPanes.pane1ZipPath() == null ? "" : dirtyPanes.pane1ZipPath(),
                                            true,
                                            true,
                                            main::updateArchiveSaveButtons);
                                } else if (!locateMode) {
                                    main.loadFolderInPaneAsyncUnchecked(f1, true, true, null);
                                }
                                // Locate mode: onResume loads the located folder
                                // into pane 1. This block runs after onResume,
                                // so loading home here would clobber the
                                // located folder — leave pane 1 alone.
                                if (restoreDirtyP2) {
                                    main.loadZipFolderInPaneUnchecked(
                                            dirtyPanes.pane2Archive(),
                                            dirtyPanes.pane2ZipPath() == null ? "" : dirtyPanes.pane2ZipPath(),
                                            false,
                                            true,
                                            main::updateArchiveSaveButtons);
                                } else {
                                    main.loadFolderInPaneAsyncUnchecked(f2, false, true, null);
                                }
                                if (restoreDirtyP1 || restoreDirtyP2) {
                                    main.paneStateOps.setCurrentPane(dirtyPanes.activePane());
                                    File noticeZip = restoreDirtyP1 && (dirtyPanes.activePane() == 1 || !restoreDirtyP2)
                                            ? dirtyPanes.pane1Archive()
                                            : dirtyPanes.pane2Archive();
                                    int pending = ArchiveStagingStore.pendingCount(noticeZip);
                                    if (noticeZip != null && pending > 0) {
                                        MpFeedback.show(main, main.getString(
                                                R.string.archive_restored_session, pending, noticeZip.getName()),
                                                main.findViewById(R.id.bottomBar));
                                    }
                                }
                            } catch (Exception ignored) {
                            }
                        });
                    });
                }
            } catch (Exception ignored) {
            }
            // Sidebar preload: its data fills shortly after first paint so
            // the drawer is already populated on first open. Cheap metadata
            // on the main thread, heavy I/O on a worker; never blocking paint.
            main.runWhenIdle(() -> {
                try {
                    main.bookmarksUI.ensureBookmarkMeta();
                } catch (Exception ignored) {
                }
                try {
                    main.sidebar.ensureSidebarData();
                } catch (Exception ignored) {
                }
            }, 800);
            // Deferred until first paint: backend warm-ups, root probe and the
            // update check must never block the cold-start critical path.
            main.runWhenIdle(() -> {
                AppExecutors.io().execute(() -> {
                    try {
                        StartupPrivileges.warmShell(main);
                    } catch (Exception ignored) {
                    }
                });
                AppExecutors.io().execute(() -> {
                    try {
                        PrivilegeManager.Files.warmUp(main);
                    } catch (Exception ignored) {
                    }
                });
                AppExecutors.io().execute(() -> {
                    try {
                        StartupPrivileges.apply(main, main.handler,
                                () -> main.refreshSidebarAsync(main.getSidebarSectionOrder()));
                    } catch (Exception ignored) {
                    }
                });
                AppExecutors.io().execute(() -> {
                    try {
                        int purged = RecycleBin.purgeExpired(main);
                        if (purged > 0) AppExecutors.runOnUiIfAlive(main, () ->
                                MpFeedback.show(main,
                                        main.rss.getString(R.string.recycle_bin_purged_x, purged),
                                        main.findViewById(R.id.bottomBar)));
                    } catch (Exception ignored) {
                    }
                });
            });
            if ((main.checkForUpdates = settings.getBoolean("checkForUpdates", true))) {
                main.runWhenIdle(() -> {
                    try {
                        UpdateUtil.checkForUpdates(false, main);
                        } catch (Exception ignored) {
                    }
                }, 2500);
            }
        });
    }
}
