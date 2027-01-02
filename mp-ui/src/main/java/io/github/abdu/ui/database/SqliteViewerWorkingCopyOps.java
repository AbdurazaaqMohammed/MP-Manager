package io.github.abdu.ui.database;

import io.github.abdu.feature.sqlite.SqliteSave;
import io.github.abdu.privilege.api.PrivilegeManager;

import java.io.File;
import java.io.IOException;

// SqliteViewerActivity working-copy sidecar staging helpers. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerWorkingCopyOps {

    private SqliteViewerWorkingCopyOps() {
    }

    static void stageSidecar(SqliteViewerActivity host, String originalSidecar, String destination) throws IOException {
        File direct = new File(originalSidecar);
        if (direct.isFile() && direct.canRead()) {
            try {
                SqliteSave.copyFile(direct, new File(destination));
            } catch (IOException e) {
                throw new IOException("Could not read database sidecar: " + direct.getName(), e);
            }
            return;
        }

        boolean elevated = false;
        try {
            elevated = PrivilegeManager.Files.fileOpsOn(host)
                    && PrivilegeManager.Files.exists(host, originalSidecar);
        } catch (Exception ignored) {
        }
        if (!elevated) {
            if (direct.isFile()) {
                throw new IOException("Could not read database sidecar: " + direct.getName());
            }
            return;
        }

        File staged = null;
        try {
            staged = PrivilegeManager.Files.stageForRead(host, originalSidecar);
            SqliteSave.copyFile(staged, new File(destination));
        } catch (Exception e) {
            throw new IOException("Could not read database sidecar: " + originalSidecar, e);
        } finally {
            SqliteSave.deleteQuiet(staged);
        }
    }

    static File workDir(SqliteViewerActivity host) throws IOException {
        File dir = new File(host.getCacheDir(), host.WORK_DIR);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Could not create the working folder");
        }
        return dir;
    }

    static void cleanupStaleCopies(SqliteViewerActivity host) {
        try {
            File dir = new File(host.getCacheDir(), host.WORK_DIR);
            File[] files = dir.listFiles();
            if (files == null) return;
            long now = System.currentTimeMillis();
            for (File file : files) {
                if (now - file.lastModified() > host.STALE_COPY_MS) {
                    SqliteSave.deleteWorkingCopy(file);
                }
            }
        } catch (Exception ignored) {
        }
    }
}
