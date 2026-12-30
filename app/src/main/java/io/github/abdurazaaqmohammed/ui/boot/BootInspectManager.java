package io.github.abdurazaaqmohammed.ui.boot;
import io.github.abdurazaaqmohammed.feature.boot.BootImageEngine;

import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.files.HashPrefixRules;

/**
 * Manages Boot Image virtual archives in cache.
 * Unpacks to cache folder, watches for edits, and provides repack back to original file.
 */
public class BootInspectManager {

    private static final Map<String, Session> activeSessions = new ConcurrentHashMap<>();

    private static void feedback(MainActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(MainActivity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    private static final Set<String> TRACKED_BOOT_COMPONENTS = Set.of(
            "kernel", "kernel_dtb", "dtb", "second", "extra",
            "recovery_dtbo", "bootconfig", "header");

    public static class Session {
        public final File originalImg;
        public final File inspectDir;
        public final File ramdiskDir;
        public final File returnFolder;
        public final File returnZipFile;
        public final String returnZipPath;
        public long lastModifiedSnapshot;
        public final Map<String, Long> fileSnapshots = new HashMap<>();

        public Session(File originalImg, File inspectDir, File ramdiskDir) {
            this(originalImg, inspectDir, ramdiskDir, null, null, null);
        }

        public Session(File originalImg, File inspectDir, File ramdiskDir,
                       File returnFolder, File returnZipFile, String returnZipPath) {
            this.originalImg = originalImg;
            this.inspectDir = inspectDir;
            this.ramdiskDir = ramdiskDir;
            this.returnFolder = returnFolder;
            this.returnZipFile = returnZipFile;
            this.returnZipPath = returnZipPath;
            this.lastModifiedSnapshot = originalImg.lastModified();
            takeSnapshot();
        }

        public void takeSnapshot() {
            fileSnapshots.clear();
            File target = (ramdiskDir != null && ramdiskDir.exists()) ? ramdiskDir : inspectDir;
            snapshotDirectory(target);
            snapshotBootComponents(fileSnapshots);
        }

        private void snapshotBootComponents(Map<String, Long> out) {
            if (inspectDir == null || !inspectDir.isDirectory()) return;
            for (String component : TRACKED_BOOT_COMPONENTS) {
                File f = new File(inspectDir, component);
                if (f.isFile()) {
                    out.put(f.getAbsolutePath(), f.lastModified() ^ (f.length() << 16));
                }
            }
        }

        private boolean shouldSkip(String name) {
            return name.startsWith("temp_repack.")
                    || name.equals("header_info.json")
                    || name.equals("ramdisk_tree.json")
                    || name.equals("magiskboot_state.json")
                    || name.equals("ramdisk.cpio")
                    || name.equals("vendor_ramdisk");
        }

        private void snapshotDirectory(File dir) {
            if (dir == null || !dir.exists()) return;
            File[] files = dir.listFiles();
            if (files == null) return;
            for (File f : files) {
                if (shouldSkip(f.getName())) continue;
                fileSnapshots.put(f.getAbsolutePath(), f.lastModified() ^ (f.length() << 16));
                if (f.isDirectory()) {
                    snapshotDirectory(f);
                }
            }
        }

        public boolean isDirty() {
            Map<String, Long> current = new HashMap<>();
            File target = (ramdiskDir != null && ramdiskDir.exists()) ? ramdiskDir : inspectDir;
            collectCurrent(target, current);
            snapshotBootComponents(current);
            return !fileSnapshots.equals(current);
        }

        private void collectCurrent(File dir, Map<String, Long> current) {
            if (dir == null || !dir.exists()) return;
            File[] files = dir.listFiles();
            if (files == null) return;
            for (File f : files) {
                if (shouldSkip(f.getName())) continue;
                current.put(f.getAbsolutePath(), f.lastModified() ^ (f.length() << 16));
                if (f.isDirectory()) {
                    collectCurrent(f, current);
                }
            }
        }
    }

    public static boolean isBootInspectFolder(File folder) {
        if (folder == null) return false;
        File check = folder;
        while (check != null) {
            if (activeSessions.containsKey(check.getAbsolutePath())) return true;
            check = check.getParentFile();
        }
        return false;
    }

    public static Session getSessionForFolder(File folder) {
        if (folder == null) return null;
        File check = folder;
        while (check != null) {
            Session s = activeSessions.get(check.getAbsolutePath());
            if (s != null) return s;
            check = check.getParentFile();
        }
        return null;
    }

    /**
     * Resolves the parent directory for navigation. If the folder is the root of an unpacked
     * boot image inspection (inspectDir or ramdiskDir if ramdisk is top-level),
     * returns the folder from which inspection started instead of going up into cache.
     */
    public static File getParentOrImageOrigin(File folder) {
        if (folder == null) return null;
        Session session = getSessionForFolder(folder);
        if (session != null) {
            if (isInspectionRoot(folder, session)) {
                if (session.returnFolder != null) return session.returnFolder;
                String origin = PrivilegeManager.Staging.originOf(session.originalImg);
                if (origin != null && !origin.isEmpty()) {
                    File originParent = new File(origin).getParentFile();
                    if (originParent != null) return originParent;
                }
                return session.originalImg.getParentFile();
            }
        }
        return folder.getParentFile();
    }

    /** Navigates back into the originating archive folder when exiting inspection root. */
    public static boolean navigateExitIfRoot(MainActivity context, File folder, boolean pane1) {
        Session session = getSessionForFolder(folder);
        if (session == null || !isInspectionRoot(folder, session)) return false;
        if (session.returnZipFile != null && session.returnZipFile.exists()) {
            context.loadZipFolderInPane(session.returnZipFile,
                    session.returnZipPath != null ? session.returnZipPath : "", pane1, true);
            return true;
        }
        return false;
    }

    private static boolean isInspectionRoot(File folder, Session session) {
        return folder.equals(session.inspectDir) || folder.equals(session.ramdiskDir);
    }

    private static boolean isNonEmptyDir(File dir) {
        if (dir == null || !dir.isDirectory()) return false;
        String[] children = dir.list();
        return children != null && children.length > 0;
    }

    private static File resolveReturnFolder(MainActivity context, File candidate, File imageFile) {
        if (candidate != null && !isBootInspectFolder(candidate)
                && !PrivilegeManager.Staging.isStagingFile(context, candidate)) {
            return candidate;
        }
        if (candidate != null) {
            String origin = PrivilegeManager.Staging.originOf(candidate);
            if (origin != null && !origin.isEmpty()) {
                File parent = new File(origin).getParentFile();
                if (parent != null) return parent;
            }
        }
        String imgOrigin = PrivilegeManager.Staging.originOf(imageFile);
        if (imgOrigin != null && !imgOrigin.isEmpty()) {
            File parent = new File(imgOrigin).getParentFile();
            if (parent != null) return parent;
        }
        return imageFile != null ? imageFile.getParentFile() : null;
    }

    public static void openBootImage(MainActivity context, File imageFile, boolean pane1) {
        if (imageFile == null || !imageFile.exists()) return;
        File currentPane = context.paneFolder(pane1);
        File capturedZipFile = null;
        String capturedZipPath = null;
        RecyclerView paneView = context.paneView(pane1);
        if (paneView != null && paneView.getAdapter() instanceof MainFilesArrayAdapter adapter && adapter.isInZip) {
            capturedZipFile = currentPane;
            capturedZipPath = adapter.currentZipPath != null ? adapter.currentZipPath : "";
        }
        final File returnZipFile = capturedZipFile;
        final String returnZipPath = capturedZipPath;
        final File returnFolder = resolveReturnFolder(context, currentPane, imageFile);

        ProgressManager pm = new ProgressManager(context, true)
                .setCancellable(true)
                .setOperation(context.getString(R.string.extracting))
                .setFile(imageFile.getName());
        pm.setText(context.getString(R.string.extracting));
        pm.show();

        Future<?> future = AppExecutors.io().submit(() -> {
            File cacheDir = null;
            try {
                String hash = hashPath(imageFile.getAbsolutePath());
                cacheDir = new File(context.getCacheDir(), "boot_inspect_" + hash);
                cleanDirectory(cacheDir);
                cacheDir.mkdirs();
                // Unpack with bundled libmagiskboot.so
                BootImageEngine.unpack(context, imageFile, cacheDir, new BootImageEngine.EngineCallback() {
                    @Override
                    public void onProgress(String status, int percent) {
                        pm.control().checkpoint();
                        pm.setText(status);
                    }

                    @Override
                    public void onLog(String log) {
                        pm.control().checkpoint();
                    }
                });
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    cleanDirectory(cacheDir);
                    return;
                }

                File ramdiskDir = new File(cacheDir, "ramdisk");
                File openTarget = isNonEmptyDir(ramdiskDir) ? ramdiskDir : cacheDir;

                Session session = new Session(imageFile, cacheDir, ramdiskDir,
                        returnFolder, returnZipFile, returnZipPath);
                activeSessions.put(cacheDir.getAbsolutePath(), session);
                activeSessions.put(openTarget.getAbsolutePath(), session);

                AppExecutors.mainHandler().post(() -> {
                    if (!pm.isCancelling()) context.loadFolderInPane(openTarget, pane1, true);
                });
            } catch (Exception e) {
                if (cacheDir != null && (pm.isCancelling() || Thread.currentThread().isInterrupted()
                        || TransferCancelledException.isCancellation(e))) {
                    cleanDirectory(cacheDir);
                    return;
                }
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()
                        || TransferCancelledException.isCancellation(e)) {
                    return;
                }
                AppExecutors.mainHandler().post(() ->
                        new ErrorUtil(context).showError(e));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    public static void checkAndRepackIfNeeded(MainActivity context, File folder, boolean pane1) {
        Session session = getSessionForFolder(folder);
        if (session == null || !session.originalImg.exists()) return;

        // Dirty checking: if no files were added, deleted or modified, skip repack entirely
        if (!session.isDirty()) {
            return;
        }

        // Changes were made — ask the user before overwriting the boot image
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(context)
                .setTitle("Save Changes to Boot Image?")
                .setMessage("Modifications were detected in the ramdisk. Do you want to repack and update '" + session.originalImg.getName() + "'?")
                .setPositiveButton(R.string.yes, (d, which) -> {
                    executeRepack(context, session);
                })
                .setNegativeButton(R.string.cancel, (d, which) -> {
                    // Discard changes snapshot so subsequent navigation doesn't prompt again unless modified
                    session.takeSnapshot();
                }));
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private static void executeRepack(MainActivity context, Session session) {
        ProgressManager pm = new ProgressManager(context, false)
                .setCancellable(true)
                .setHideable(true)
                .setProgress(0, 100)
                .setOperation(context.getString(R.string.compressing))
                .setFile(session.originalImg.getName());
        pm.setText(context.getString(R.string.compressing));
        pm.show();

        Future<?> future = AppExecutors.io().submit(() -> {
            File tempOut = new File(context.getCacheDir(), "repack_" + System.currentTimeMillis() + ".img");
            try {
                pm.control().checkpoint();
                BootImageEngine.repack(context, session.inspectDir, tempOut, new BootImageEngine.EngineCallback() {
                    @Override
                    public void onProgress(String status, int percent) {
                        pm.control().checkpoint();
                        pm.setText(status);
                        pm.setProgress(percent, 100);
                    }

                    @Override
                    public void onLog(String log) {
                        pm.control().checkpoint();
                    }
                });
                pm.control().checkpoint();
                if (tempOut.exists() && tempOut.length() > 0) {
                    // Create .bak backup file if not already present by renaming original file to keep last modified time
                    File bakFile = new File(session.originalImg.getParentFile(), session.originalImg.getName() + ".bak");
                    if (!bakFile.exists() && session.originalImg.exists()) {
                        long origMtime = session.originalImg.lastModified();
                        boolean renamed = session.originalImg.renameTo(bakFile);
                        if (!renamed) {
                            FileUtils.copyFile(session.originalImg, bakFile);
                            bakFile.setLastModified(origMtime);
                        }
                    }

                    // Move or copy repacked temp image to original image path
                    boolean moved = tempOut.renameTo(session.originalImg);
                    if (!moved) {
                        FileUtils.copyFile(tempOut, session.originalImg);
                        //noinspection ResultOfMethodCallIgnored
                        tempOut.delete();
                    }
                    session.takeSnapshot();
                    AppExecutors.mainHandler().post(() -> {
                        feedback(context, R.string.boot_repacked_successfully);
                        context.refreshAllPanes();
                    });
                }
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.mainHandler().post(() ->
                            feedback(context, R.string.cancelled));
                    return;
                }
                AppExecutors.mainHandler().post(() ->
                        new ErrorUtil(context).showError(e));
            } finally {
                if (tempOut.exists()) //noinspection ResultOfMethodCallIgnored
                    tempOut.delete();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static String hashPath(String path) {
        return HashPrefixRules.defaultInstance.hashPath(path);
    }
    private static void cleanDirectory(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) cleanDirectory(f);
                f.delete();
            }
        }
        dir.delete();
    }
}
