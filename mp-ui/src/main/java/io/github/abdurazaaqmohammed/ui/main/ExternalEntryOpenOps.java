package io.github.abdurazaaqmohammed.ui.main;

import android.content.Intent;
import android.os.Environment;
import android.text.TextUtils;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.ui.files.BookmarkShortcuts;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

import java.io.File;

/** Shared archive + bookmark shortcut open moved byte-identical from MainActivity. */
final class ExternalEntryOpenOps {

    private ExternalEntryOpenOps() {
    }

    static boolean isDirectlyReadableFile(File f) {
    if (f == null) return false;
    try {
        if (!f.isFile()) return false;
        try (InputStream in = new FileInputStream(f)) {
            return true;
        }
    } catch (Exception ignored) {
        return false;
    }
    }

    static void ensurePaneNotBlank(MainActivity main, boolean pane1) {
    try {
        RecyclerView rv = main.paneView(pane1);
        if (rv != null && rv.getAdapter() == null) {
            File fallback = pane1 ? main.homeDir1 : main.homeDir2;
            if (fallback == null) fallback = Environment.getExternalStorageDirectory();
            main.loadFolderInPaneAsync(fallback, pane1, false);
        }
    } catch (Exception ignored) {
    }
    }

    static void openSharedArchiveInPane1(MainActivity main, String openArchive) {
    File archive = new File(openArchive);
    if (isDirectlyReadableFile(archive)) {
        main.loadZipFolderInPane(archive, "", true, false,
                () -> MpFeedback.show(main, main.rss.getString(R.string.loaded_X, archive.getName()), main.findViewById(R.id.bottomBar)));
        return;
    }
    if (PrivilegeManager.Files.fileOpsOn(main)) {
        AppExecutors.io().execute(() -> {
            File staged = null;
            try {
                if (PrivilegeManager.Files.elevatedExists(main, openArchive)) {
                    staged = PrivilegeManager.Files.stageForRead(main, openArchive);
                }
            } catch (Exception ignored) {
            }
            final File ready = staged;
            main.handler.post(() -> {
                if (main.isFinishing() || main.isDestroyed()) return;
                if (ready != null && isDirectlyReadableFile(ready)) {
                    main.loadZipFolderInPane(ready, "", true, false,
                            () -> MpFeedback.show(main, main.rss.getString(R.string.loaded_X, archive.getName()), main.findViewById(R.id.bottomBar)));
                } else {
                    MpFeedback.show(main, main.rss.getString(R.string.cannot_open_item), main.findViewById(R.id.bottomBar));
                    ensurePaneNotBlank(main, true);
                }
            });
        });
        return;
    }
    MpFeedback.show(main, main.rss.getString(R.string.cannot_open_item), main.findViewById(R.id.bottomBar));
    ensurePaneNotBlank(main, true);
    }

    static void openBookmarkShortcut(MainActivity main) {
    Intent intent = main.getIntent();
    if (intent == null || !BookmarkShortcuts.ACTION_OPEN.equals(intent.getAction())) return;
    String path = intent.getStringExtra(BookmarkShortcuts.EXTRA_PATH);
    if (path == null || path.isEmpty()) return;
    boolean directory = intent.getBooleanExtra(BookmarkShortcuts.EXTRA_DIRECTORY, true);
    intent.removeExtra(BookmarkShortcuts.EXTRA_PATH);
    intent.removeExtra("locatePath");
    AppExecutors.io().execute(() -> {
        File target;
        try {
            SafFs.init(main);
            target = SafFs.isSafPath(path)
                    ? SafFs.statWrap(path)
                    : io.github.abdurazaaqmohammed.util.io.PathCaseResolver.resolve(path);
            if (!SafFs.isSaf(target)
                    && !PrivilegeManager.Files.exists(main, target.getAbsolutePath())) {
                main.handler.post(() -> MpFeedback.show(main, main.getString(R.string.cannot_open_item), main.findViewById(R.id.bottomBar)));
                return;
            }
            if (!(target instanceof SafFile) && directory) {
                target = new RootFile(path, true, true, false, 0, 0, "d");
            }
        } catch (Exception error) {
            main.handler.post(() -> new ErrorUtil(main).showError(error));
            return;
        }
        File resolved = target;
        main.handler.post(() -> {
            if (main.isFinishing() || main.isDestroyed()) return;
            main.paneStateOps.setSelectedPane(1);
            if (directory) {
                main.loadFolderInPaneAsync(resolved, true, true);
            } else {
                File parent = resolved.getParentFile();
                if (parent == null) { MpFeedback.show(main, main.getString(R.string.cannot_open_item), main.findViewById(R.id.bottomBar)); return; }
                main.loadFolderInPaneAsync(parent, true, true, () -> {
                    main.highlightAndFocusItem(true, resolved.getName());
                    var adapter = main.paneFilesAdapter(true);
                    if (adapter != null) adapter.getFileOpener().handleFileClick(resolved, resolved.getName());
                });
            }
        });
    });
    }
}
