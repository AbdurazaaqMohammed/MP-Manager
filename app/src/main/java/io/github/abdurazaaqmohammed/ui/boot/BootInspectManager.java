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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Map;
import java.util.UUID;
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

    public static class Session {
        public final File originalImg;
        public final File inspectDir;
        public final File ramdiskDir;
        public final File returnFolder;
        public final File returnZipFile;
        public final String returnZipPath;
        public final String returnZipEntryPath;
        public final File writeBackFile;
        private volatile Map<String, String> fileSnapshots;
        private final AtomicBoolean prompting = new AtomicBoolean();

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
            takeSnapshot();
        }

        public void takeSnapshot() {
            try {
                fileSnapshots = BootImageEngine.snapshot(inspectDir, ramdiskDir);
            } catch (Exception failure) {
                fileSnapshots = null;
            }
        }

        public boolean isDirty() {
            try {
                return !BootImageEngine.snapshot(inspectDir, ramdiskDir).equals(fileSnapshots);
            } catch (Exception failure) {
                return true;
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
                cacheDir = new File(context.getCacheDir(), "boot_inspect_" + hash + "_" + UUID.randomUUID());
                if (!cacheDir.mkdir()) throw new java.io.IOException("Cannot create " + cacheDir);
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
        if (session == null || !isInspectionRoot(folder, session) || !session.prompting.compareAndSet(false, true)) return;
        AppExecutors.io().execute(() -> {
            try {
                Map<String, String> current = BootImageEngine.snapshot(session.inspectDir, session.ramdiskDir);
                if (current.equals(session.fileSnapshots)) {
                    session.prompting.set(false);
                    return;
                }
                AppExecutors.mainHandler().post(() -> {
                    if (context.isFinishing() || context.isDestroyed()) session.prompting.set(false);
                    else showRepackPrompt(context, session, current);
                });
            } catch (Exception failure) {
                session.prompting.set(false);
                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(failure));
            }
        });
    }

    private static void showRepackPrompt(MainActivity context, Session session, Map<String, String> current) {

        String message;
        if (session.returnZipFile != null && session.returnZipEntryPath != null) {
            String zipOrigin = PrivilegeManager.Staging.originOf(session.returnZipFile);
            String zipName = (zipOrigin != null && !zipOrigin.isEmpty())
                    ? new File(zipOrigin).getName() : session.returnZipFile.getName();
            String entryName = new File(session.returnZipEntryPath).getName();
            message = context.getString(R.string.boot_repack_zip_confirm, entryName, zipName);
        } else {
            message = context.getString(R.string.boot_repack_confirm, session.originalImg.getName());
        }

        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(context)
                .setTitle(R.string.boot_repack_title)
                .setMessage(message)
                .setPositiveButton(R.string.yes, (d, which) -> executeRepack(context, session))
                .setNegativeButton(R.string.cancel, (d, which) -> session.fileSnapshots = current));
        dialog.setOnDismissListener(d -> session.prompting.set(false));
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
            File tempOut = new File(context.getCacheDir(), "repack_" + UUID.randomUUID() + ".img");
            try {
                pm.control().checkpoint();
                Map<String, String> submitted = BootImageEngine.snapshot(session.inspectDir, session.ramdiskDir);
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
                    session.fileSnapshots = submitted;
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
