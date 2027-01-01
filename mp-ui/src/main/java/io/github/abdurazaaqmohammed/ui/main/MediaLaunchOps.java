package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsNetPlayer;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.player.media.MediaQueueBuilder;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionPort;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerActivity;
import io.github.abdurazaaqmohammed.ui.player.media.MiniPlayerDialog;
import io.github.abdurazaaqmohammed.ui.viewer.image.ImageViewerActivity;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

import java.io.File;
import java.util.Locale;

/**
 * W-13 pass 1 (R04): media open and bookmark flows extracted from
 * MainActivity. Bodies byte-identical; instance access goes through
 * {@code main}.
 */
final class MediaLaunchOps {
    private MediaLaunchOps() {
    }

    static void addBookmark(MainActivity main, File toBookmark) {
        try {
            // Needs group metadata; explicit user action so setup cost is fine.
            BookmarksLazyInitOps.ensureBookmarksReady(main);
        } catch (Exception ignored) {
        }
        main.bookmarksUI.addBookmark(toBookmark);
    }

    static void openImageViewer(MainActivity main, String filePath) {
        ImageViewerActivity.open(main, filePath);
    }

    static void openImageViewer(MainActivity main, String filePath, File zipFile, String zipEntryPath) {
        ArchiveParent parent = zipFile != null ? main.archiveParentOf(zipFile.getAbsolutePath()) : null;
        ImageViewerActivity.open(main, filePath, zipFile, zipEntryPath,
                parent != null && parent.outerZip() != null ? parent.outerZip().getAbsolutePath() : null,
                parent != null ? parent.entryPath() : null);
    }

    static String fileExtension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
    }

    static void playMediaFile(MainActivity main, String filePath) {
        String lower = filePath == null ? "" : filePath.toLowerCase(Locale.ROOT);
        boolean isVideo = FileUtils.matchExt(fileExtension(lower), FileUtils.VIDEO_EXTS);
        boolean useActivity = isVideo || UiPortsPrefs.appSettingsPrefs().getBoolean("player_open_activity", false);
        if (useActivity) MediaPlayerActivity.openAndPlay(main, filePath);
        else {
            PlayerSessionPort pm = UiPortsNetPlayer.playerSession();
            try {
                File cur = new File(filePath);
                if (!PrivilegeManager.Staging.isStagingFile(main, cur)) {
                    File dir = cur.getParentFile();
                    if (dir != null && dir.isDirectory()) {
                        File[] all = dir.listFiles();
                        if (all != null) {
                            String dirPath = dir.getAbsolutePath();
                            MediaQueueBuilder.QueueResult queue = MediaQueueBuilder.build( cur, all,
                                            UiPortsPrefs.appSettingsPrefs().folderSortBy(dirPath),
                                            UiPortsPrefs.appSettingsPrefs().folderSortReverse(dirPath),
                                            UiPortsFiles.dirSizeStore(), UiPortsFiles.elevatedDirSizer(), pm);
                            if (!queue.isEmpty()) {
                                pm.playQueue(queue.items, queue.startIndex);
                                main.showMiniPlayer();
                                return;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
            pm.playItem(pm.buildItem(filePath));
            main.showMiniPlayer();
        }
    }

    static void showMiniPlayer(MainActivity main) {
        if (main.miniPlayerDialog == null || !main.miniPlayerDialog.isShowing()) {
            (main.miniPlayerDialog = new MiniPlayerDialog(main)).show();
        }
    }
}