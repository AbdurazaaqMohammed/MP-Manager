package io.github.abdurazaaqmohammed.ui.boot;
import android.content.Context;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.boot.BootImageEngine;
import io.github.abdurazaaqmohammed.feature.files.FileOpener;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.system.ImageInspectorPrefs;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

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
        public final String returnZipEntryPath;
        public final File writeBackFile;
        public long lastModifiedSnapshot;
        public final Map<String, Long> fileSnapshots = new HashMap<>();

        public Session(File originalImg, File inspectDir, File ramdiskDir) {
            this(originalImg, inspectDir, ramdiskDir, null, null, null, null, null);
        }

        public Session(File originalImg, File inspectDir, File ramdiskDir,
                       File returnFolder, File returnZipFile, String returnZipPath) {
            this(originalImg, inspectDir, ramdiskDir, returnFolder, returnZipFile, returnZipPath, null, null);
        }

        public Session(File originalImg, File inspectDir, File ramdiskDir,
                       File returnFolder, File returnZipFile, String returnZipPath,
                       String returnZipEntryPath, File writeBackFile) {
            this.originalImg = originalImg;
            this.inspectDir = inspectDir;
            this.ramdiskDir = ramdiskDir;
            this.returnFolder = returnFolder;
            this.returnZipFile = returnZipFile;
            this.returnZipPath = returnZipPath;
            this.returnZipEntryPath = returnZipEntryPath;
            this.writeBackFile = writeBackFile;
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
                boolean link = isSymlink(f);
                fileSnapshots.put(f.getAbsolutePath(), entryFingerprint(f, link));
                if (!link && isRealDirectory(f)) {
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
                boolean link = isSymlink(f);
                current.put(f.getAbsolutePath(), entryFingerprint(f, link));
                if (!link && isRealDirectory(f)) {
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

    /** Shows boot image inspection options with the shared preserve-symlinks toggle. */
    public static void showBootOptionsDialog(MainActivity context, FileOpener opener,
                                             File imageFile, String fileName, boolean pane1,
                                             File zipFile, String zipEntryPath, File originalFile) {
        if (imageFile == null || !AppExecutors.isActivityAlive(context)) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context)
                .setTitle(R.string.boot_image_inspector)
                .setMessage(context.getString(R.string.boot_options_message, fileName));

        Context dialogContext = builder.getContext();
        LinearLayout body = new LinearLayout(dialogContext);
        body.setOrientation(LinearLayout.VERTICAL);
        int padH = UiButtons.dp(dialogContext, 20);
        body.setPaddingRelative(padH, UiButtons.dp(dialogContext, 4), padH, 0);
        body.addView(MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.img_preserve_symlinks),
                ImageInspectorPrefs.isPreserveSymlinks(),
                ImageInspectorPrefs::setPreserveSymlinks));
        builder.setView(body);

        builder.setPositiveButton(R.string.boot_unpack_inspect, (d, w) ->
                openBootImage(context, imageFile, pane1, zipFile, zipEntryPath, originalFile));
        if (opener != null) {
            builder.setNeutralButton(R.string.open_with, (d, w) ->
                    opener.openWithDefaultOrDialog(originalFile != null ? originalFile : imageFile, fileName));
        }
        builder.setNegativeButton(android.R.string.cancel, null);
        DialogUtil.applyAppFont(DialogUtil.showHorizontal(builder));
    }

    public static void openBootImage(MainActivity context, File imageFile, boolean pane1) {
        openBootImage(context, imageFile, pane1, null, null, null);
    }

    public static void openBootImage(MainActivity context, File imageFile, boolean pane1,
                                     File explicitZipFile, String explicitZipEntryPath,
                                     File explicitOriginalFile) {
        if (imageFile == null || !imageFile.exists()) return;
        final boolean preserveSymlinks = ImageInspectorPrefs.isPreserveSymlinks();
        File currentPane = context.paneFolder(pane1);
        File capturedZipFile = explicitZipFile;
        String capturedZipPath = null;
        String capturedZipEntryPath = explicitZipEntryPath;
        RecyclerView paneView = context.paneView(pane1);
        if (paneView != null && paneView.getAdapter() instanceof MainFilesArrayAdapter adapter && adapter.isInZip) {
            if (capturedZipFile == null) capturedZipFile = currentPane;
            capturedZipPath = adapter.currentZipPath != null ? adapter.currentZipPath : "";
        }
        if (capturedZipFile != null && (capturedZipPath == null || capturedZipPath.isEmpty()) && capturedZipEntryPath != null) {
            String cleanEntry = capturedZipEntryPath.endsWith("/")
                    ? capturedZipEntryPath.substring(0, capturedZipEntryPath.length() - 1) : capturedZipEntryPath;
            int slash = cleanEntry.lastIndexOf('/');
            capturedZipPath = slash >= 0 ? cleanEntry.substring(0, slash) : "";
        }
        final File returnZipFile = capturedZipFile;
        final String returnZipPath = capturedZipPath;
        final String returnZipEntryPath = capturedZipEntryPath;
        final File writeBackTarget = (returnZipFile == null && explicitOriginalFile != null)
                ? explicitOriginalFile : null;
        final File returnFolder = resolveReturnFolder(context, currentPane,
                explicitOriginalFile != null ? explicitOriginalFile : imageFile);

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
                BootImageEngine.unpack(context, imageFile, cacheDir, preserveSymlinks,
                        new BootImageEngine.EngineCallback() {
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
                        returnFolder, returnZipFile, returnZipPath,
                        returnZipEntryPath, writeBackTarget);
                activeSessions.put(cacheDir.getAbsolutePath(), session);
                activeSessions.put(openTarget.getAbsolutePath(), session);

                AppExecutors.runOnUiIfAlive(context, () -> {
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
                AppExecutors.runOnUiIfAlive(context, () ->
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
        if (!session.isDirty()) return;

        String message;
        if (session.returnZipFile != null && session.returnZipEntryPath != null) {
            String zipOrigin = PrivilegeManager.Staging.originOf(session.returnZipFile);
            String zipName = (zipOrigin != null && !zipOrigin.isEmpty())
                    ? new File(zipOrigin).getName() : session.returnZipFile.getName();
            String entryName = new File(session.returnZipEntryPath).getName();
            message = context.getString(R.string.boot_repack_zip_confirm, entryName, zipName);
        } else {
            message = "Modifications were detected in the ramdisk. Do you want to repack and update '"
                    + session.originalImg.getName() + "'?";
        }

        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(context)
                .setTitle("Save Changes to Boot Image?")
                .setMessage(message)
                .setPositiveButton(R.string.yes, (d, which) -> executeRepack(context, session))
                .setNegativeButton(R.string.cancel, (d, which) -> session.takeSnapshot()));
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
                    BootRepackWriter.Result result = BootRepackWriter.commit(context, session, tempOut);
                    session.takeSnapshot();
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        if (result.staged()) {
                            context.refreshPanesViewingArchive(result.stagedZip());
                            feedback(context, context.getString(R.string.archive_staged_notice, result.pendingCount()));
                        } else {
                            feedback(context, R.string.boot_repacked_successfully);
                            context.refreshAllPanes();
                        }
                    });
                }
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () ->
                            feedback(context, R.string.cancelled));
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () ->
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
    private static long entryFingerprint(File file, boolean symlink) {
        if (symlink) {
            try { return 0x517cc1b7L ^ Os.readlink(file.getAbsolutePath()).hashCode(); } catch (Exception ignored) { return 0x517cc1b7L; }
        }
        return file.lastModified() ^ (file.length() << 16);
    }

    private static boolean isSymlink(File f) {
        if (f == null) return false;
        try {
            return OsConstants.S_ISLNK(Os.lstat(f.getAbsolutePath()).st_mode);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isRealDirectory(File f) {
        if (f == null) return false;
        try {
            StructStat st = Os.lstat(f.getAbsolutePath());
            return OsConstants.S_ISDIR(st.st_mode);
        } catch (Exception e) {
            return false;
        }
    }

    private static void cleanDirectory(File dir) {
        if (dir == null) return;
        try {
            StructStat st = Os.lstat(dir.getAbsolutePath());
            if (OsConstants.S_ISDIR(st.st_mode)) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        cleanDirectory(f);
                    }
                }
            }
            //noinspection ResultOfMethodCallIgnored
            dir.delete();
        } catch (Exception ignored) {
            // Entry may not exist or may already be removed.
        }
    }
}
