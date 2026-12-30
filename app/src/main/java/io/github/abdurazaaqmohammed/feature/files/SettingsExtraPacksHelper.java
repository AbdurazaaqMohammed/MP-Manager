package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.reader.DjvuPack;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRootfsManager;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.util.misc.AddonsDir;

/**
 * Adds already-installed optional packs that have dedicated in-feature downloaders
 * (DjVu, Native RE, Cortex Linux) to the Packs and downloads screen so users can
 * inspect their size and delete them. Uses symlink-safe traversal for Linux rootfs.
 */
final class SettingsExtraPacksHelper {

    interface ConfirmDelete {
        void confirm(String name, long size, Runnable onConfirm);
    }

    interface ShowDeleted {
        void show(String name, boolean ok, Runnable refresh);
    }

    interface RowAdder {
        void add(String name, long size, Runnable deleteAction);
    }

    private SettingsExtraPacksHelper() {
    }

    static void addInstalledExtras(Context activity, Context app, Runnable refresh,
                                   ConfirmDelete confirmDelete, ShowDeleted showDeleted,
                                   RowAdder rowAdder) {
        if (DjvuPack.isInstalled(app)) {
            File djvuDir = DjvuPack.libdjvuFile(app).getParentFile();
            long size = dirSizeNoFollow(djvuDir);
            String label = activity.getString(R.string.packs_item_djvu);
            rowAdder.add(label, size, () -> confirmDelete.confirm(label, size, () -> {
                boolean ok = deleteTreeNoFollow(djvuDir);
                showDeleted.show(label, ok, refresh);
            }));
        }

        File nativeReDir = AddonsDir.migrateDir(app, "native-re",
                new File(app.getNoBackupFilesDir(), "native-re"));
        if (hasRegularFile(nativeReDir)) {
            long size = dirSizeNoFollow(nativeReDir);
            String label = activity.getString(R.string.packs_item_native_re);
            rowAdder.add(label, size, () -> confirmDelete.confirm(label, size, () -> {
                boolean ok = deleteTreeNoFollow(nativeReDir);
                showDeleted.show(label, ok, refresh);
            }));
        }

        if (CortexRuntime.isRootfsInstalled(app)) {
            File rootfs = CortexRuntime.rootfsDir(app);
            File stamp = CortexRuntime.aptStampFile(app);
            File cortexDir = CortexRuntime.cortexDir(app);
            long size = dirSizeNoFollow(rootfs) + (stamp.isFile() ? Math.max(0L, stamp.length()) : 0L);
            String label = activity.getString(R.string.packs_item_cortex);
            rowAdder.add(label, size, () -> confirmDelete.confirm(label, size, () -> {
                if (CortexRootfsManager.shared().isRunning()) {
                    showDeleted.show(label, false, refresh);
                    return;
                }
                boolean ok = deleteTreeNoFollow(rootfs)
                        & deleteTreeNoFollow(stamp)
                        & deleteTreeNoFollow(cortexDir);
                showDeleted.show(label, ok, refresh);
            }));
        }
    }

    private static boolean hasRegularFile(File node) {
        if (node == null || CortexRuntime.isSymlink(node) || !node.exists()) return false;
        if (node.isFile()) return true;
        File[] children = node.listFiles();
        if (children == null) return false;
        for (File child : children) {
            if (hasRegularFile(child)) return true;
        }
        return false;
    }

    static long dirSizeNoFollow(File node) {
        if (node == null || CortexRuntime.isSymlink(node) || !node.exists()) return 0L;
        if (node.isFile()) return Math.max(0L, node.length());
        File[] children = node.listFiles();
        if (children == null) return 0L;
        long total = 0L;
        for (File child : children) {
            total += dirSizeNoFollow(child);
        }
        return total;
    }

    static boolean deleteTreeNoFollow(File node) {
        if (node == null) return true;
        boolean symlink = CortexRuntime.isSymlink(node);
        if (!symlink && !node.exists()) return true;
        boolean ok = true;
        if (!symlink && node.isDirectory()) {
            File[] children = node.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (!deleteTreeNoFollow(child)) ok = false;
                }
            }
        }
        try {
            if (!node.delete() && (node.exists() || CortexRuntime.isSymlink(node))) {
                ok = false;
            }
        } catch (Exception ignored) {
            ok = false;
        }
        return ok;
    }
}
