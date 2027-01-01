package io.github.abdurazaaqmohammed.ui.system;
import io.github.abdurazaaqmohammed.feature.system.FilesystemUnpackEngine;
import io.github.abdurazaaqmohammed.feature.system.SystemImageEngine;

import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.content.Context;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.FileOpener;
import io.github.abdurazaaqmohammed.ui.dumper.PartitionSafetyGuard;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.files.HashPrefixRules;

/**
 * Manages mounting, browsing, and unmounting disk images (EROFS, EXT4, F2FS, ISO, NTFS, FAT)
 * and physical/mapper block devices directly inside the file manager panes via loop mount.
 */
public final class SystemImageMountManager {

    private SystemImageMountManager() {}

    private static final String MOUNT_BASE_DIR = "/data/local/tmp/mp_img_mount";

    public static class MountSession {
        public final File sourceFile;
        public final File mountPoint;
        public final String fsType;
        public final boolean isBlockDevice;
        public final File returnFolder;
        public final File returnZipFile;
        public final String returnZipPath;

        public MountSession(File sourceFile, File mountPoint, String fsType, boolean isBlockDevice) {
            this(sourceFile, mountPoint, fsType, isBlockDevice, null, null, null);
        }

        public MountSession(File sourceFile, File mountPoint, String fsType,
                            boolean isBlockDevice, File returnFolder) {
            this(sourceFile, mountPoint, fsType, isBlockDevice, returnFolder, null, null);
        }

        public MountSession(File sourceFile, File mountPoint, String fsType,
                            boolean isBlockDevice, File returnFolder,
                            File returnZipFile, String returnZipPath) {
            this.sourceFile = sourceFile;
            this.mountPoint = mountPoint;
            this.fsType = fsType;
            this.isBlockDevice = isBlockDevice;
            this.returnFolder = returnFolder;
            this.returnZipFile = returnZipFile;
            this.returnZipPath = returnZipPath;
        }
    }

    private static final Map<String, MountSession> activeSessions = new ConcurrentHashMap<>();

    public static boolean isMountedFolder(File folder) {
        if (folder == null) return false;
        String p = folder.getAbsolutePath();
        for (String mnt : activeSessions.keySet()) {
            if (p.equals(mnt) || p.startsWith(mnt + "/")) return true;
        }
        return false;
    }

    public static MountSession getSessionForFolder(File folder) {
        if (folder == null) return null;
        String p = folder.getAbsolutePath();
        for (Map.Entry<String, MountSession> entry : activeSessions.entrySet()) {
            if (p.equals(entry.getKey()) || p.startsWith(entry.getKey() + "/")) {
                return entry.getValue();
            }
        }
        return null;
    }

    public static File getParentOrImageOrigin(File folder) {
        MountSession session = getSessionForFolder(folder);
        if (session == null) return folder != null ? folder.getParentFile() : null;
        if (folder.equals(session.mountPoint)) {
            if (session.returnFolder != null) return session.returnFolder;
            String origin = PrivilegeManager.Staging.originOf(session.sourceFile);
            if (origin != null && !origin.isEmpty()) {
                File originParent = new File(origin).getParentFile();
                if (originParent != null) return originParent;
            }
            return session.sourceFile.getParentFile();
        }
        return folder.getParentFile();
    }

    /** Navigates back into the originating archive folder when exiting a mounted image root. */
    public static boolean navigateExitIfRoot(MainActivity context, File folder, boolean pane1) {
        MountSession session = getSessionForFolder(folder);
        if (session == null || !folder.equals(session.mountPoint)) return false;
        if (session.returnZipFile != null && session.returnZipFile.exists()) {
            checkUnmountOnExit(context, folder);
            context.loadZipFolderInPane(session.returnZipFile,
                    session.returnZipPath != null ? session.returnZipPath : "", pane1, true);
            return true;
        }
        return false;
    }

    /**
     * Checks if a file or block partition is a mountable filesystem image.
     */
    public static boolean isMountableImage(File file) {
        if (file == null) return false;
        SystemImageEngine.ImageIdentity id = SystemImageEngine.identifyImage(file);
        return id != null && id.isFilesystem;
    }

    /**
     * Mounts and navigates into a system image or partition in the given pane.
     */
    public static void openFilesystemImage(MainActivity context, File imageFile, boolean pane1) {
        if (imageFile == null || !AppExecutors.isActivityAlive(context)) return;
        SystemImageEngine.ImageIdentity id = SystemImageEngine.identifyImage(imageFile);
        if (id == null || !id.isFilesystem) {
            feedback(context, context.getString(R.string.mount_invalid_filesystem));
            return;
        }

        File currentPane = context.paneFolder(pane1);
        File capturedZipFile = null;
        String capturedZipPath = null;
        RecyclerView paneView = context.paneView(pane1);
        if (paneView != null && paneView.getAdapter() instanceof MainFilesArrayAdapter adapter && adapter.isInZip) {
            capturedZipFile = currentPane;
            capturedZipPath = adapter.currentZipPath != null ? adapter.currentZipPath : "";
        }
        File returnFolder = null;
        if (currentPane != null && !isMountedFolder(currentPane)
                && !PrivilegeManager.Staging.isStagingFile(context, currentPane)) {
            returnFolder = currentPane.isDirectory() ? currentPane : currentPane.getParentFile();
        }
        final File finalReturnFolder = returnFolder;
        final File finalZipFile = capturedZipFile;
        final String finalZipPath = capturedZipPath;
        PartitionSafetyGuard.confirmMount(context, imageFile,
                () -> performOpenFilesystemImage(context, imageFile, id, pane1,
                        finalReturnFolder, finalZipFile, finalZipPath), null);
    }

    private static void performOpenFilesystemImage(MainActivity context,
                                                   File imageFile,
                                                   SystemImageEngine.ImageIdentity id,
                                                   boolean pane1,
                                                   File returnFolder,
                                                   File returnZipFile,
                                                   String returnZipPath) {
        ProgressManager pm = new ProgressManager(context, true)
                .setCancellable(true)
                .setFile(imageFile.getName());
        pm.setText(context.getString(R.string.mounting_image, imageFile.getName()));
        pm.show();

        Future<?> future = AppExecutors.io().submit(() -> {
            File mountPoint = null;
            boolean mounted = false;
            try {
                pm.control().checkpoint();
                String hash = hashPath(imageFile.getAbsolutePath());
                mountPoint = new File(MOUNT_BASE_DIR, hash + "_" + sanitizeName(imageFile.getName()));

                boolean isBlockDev = imageFile.getAbsolutePath().startsWith("/dev/block/");
                String fsType = id.typeKey;
                String mountTypeOpt = "";
                if ("erofs".equalsIgnoreCase(fsType)) {
                    mountTypeOpt = "-t erofs ";
                } else if ("ext4".equalsIgnoreCase(fsType) || "ext3".equalsIgnoreCase(fsType) || "ext2".equalsIgnoreCase(fsType)) {
                    mountTypeOpt = "-t ext4 ";
                } else if ("f2fs".equalsIgnoreCase(fsType)) {
                    mountTypeOpt = "-t f2fs ";
                } else if ("iso".equalsIgnoreCase(fsType)) {
                    mountTypeOpt = "-t iso9660 ";
                } else if ("ntfs".equalsIgnoreCase(fsType)) {
                    mountTypeOpt = "-t ntfs ";
                } else if ("fat".equalsIgnoreCase(fsType)) {
                    mountTypeOpt = "-t vfat ";
                }

                String mntCmd = buildMountCommand(imageFile.getAbsolutePath(), mountPoint.getAbsolutePath(), mountTypeOpt, isBlockDev);

                // Execute mount via executeFs (which uses global ns if preferred) and try executeGlobalNs explicitly
                ShellSession.ShellResult res = PrivilegeManager.Root.executeFs(context, mntCmd, 15);
                pm.control().checkpoint();
                if (!res.isSuccess()) {
                    res = PrivilegeManager.Root.executeGlobalNs(context, mntCmd, 15);
                    pm.control().checkpoint();
                }
                if (!res.isSuccess()) {
                    // Try generic loop mount without explicit -t if specific fs failed
                    String fallbackCmd = buildFallbackMountCommand(imageFile.getAbsolutePath(), mountPoint.getAbsolutePath());
                    res = PrivilegeManager.Root.executeFs(context, fallbackCmd, 15);
                    pm.control().checkpoint();
                    if (!res.isSuccess()) {
                        res = PrivilegeManager.Root.executeGlobalNs(context, fallbackCmd, 15);
                    }
                }

                if (!res.isSuccess()) {
                    throw new Exception(res.error() != null && !res.error().isEmpty() ? res.error() : "Mount returned non-zero exit code");
                }
                mounted = true;
                pm.control().checkpoint();

                MountSession session = new MountSession(imageFile, mountPoint, fsType, isBlockDev,
                        returnFolder, returnZipFile, returnZipPath);
                activeSessions.put(mountPoint.getAbsolutePath(), session);

                File targetDir = mountPoint;
                AppExecutors.runOnUiIfAlive(context, () ->
                        context.loadFolderInPaneAsync(targetDir, pane1, true));
            } catch (Exception e) {
                if (mounted && mountPoint != null) {
                    String ucmd = buildUnmountCommand(mountPoint.getAbsolutePath());
                    try { PrivilegeManager.Root.executeFs(context, ucmd, 10); } catch (Exception ignored) {}
                    try { PrivilegeManager.Root.executeGlobalNs(context, ucmd, 10); } catch (Exception ignored) {}
                }
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () ->
                            feedback(context, context.getString(R.string.cancelled)));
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

    /**
     * Shows options dialog when an image file or partition is clicked.
     */
    public static void showImageOptionsDialog(MainActivity context, FileOpener opener, File file, String fileName, boolean pane1) {
        boolean isAr = Locale.getDefault().getLanguage().startsWith("ar");
        SystemImageEngine.ImageIdentity id = SystemImageEngine.identifyImage(file);
        String desc = id != null ? id.getDisplayName(isAr) : fileName;
        String details = (id != null && id.details != null && !id.details.isEmpty()) ? (" (" + id.details + ")") : "";

        String msg = context.getString(R.string.image_options_message, desc, details);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context)
                .setTitle(R.string.image_explorer_title)
                .setMessage(msg)
                .setPositiveButton(R.string.image_browse_files, (dialog, which) -> {
                    openFilesystemImage(context, file, pane1);
                })
                .setNeutralButton(R.string.open_with, (dialog, which) -> {
                    if (opener != null) opener.openWithDefaultOrDialog(file, fileName);
                })
                .setNegativeButton(android.R.string.cancel, null);

        AlertDialog[] holder = new AlertDialog[1];
        if (id != null && FilesystemUnpackEngine.isSupportedType(id.typeKey)
                && !file.getAbsolutePath().startsWith("/dev/block/")
                && (file.isFile() || PrivilegeManager.Files.needsElevated(context, file.getAbsolutePath()))) {
            Context dialogContext = builder.getContext();
            LinearLayout unpackBox = new LinearLayout(dialogContext);
            unpackBox.setOrientation(LinearLayout.VERTICAL);
            int padH = UiButtons.dp(dialogContext, 20);
            unpackBox.setPaddingRelative(padH, UiButtons.dp(dialogContext, 8), padH, 0);

            unpackBox.addView(MpFields.checkBox(dialogContext,
                    dialogContext.getString(R.string.img_preserve_symlinks),
                    ImageInspectorPrefs.isPreserveSymlinks(),
                    ImageInspectorPrefs::setPreserveSymlinks));

            FilesystemUnpackEngine.ResolvedTool resolved =
                    FilesystemUnpackEngine.resolveTool(context, id.typeKey);
            int labelRes = resolved != null
                    ? R.string.image_unpack_btn
                    : R.string.image_unpack_tool_info;
            MaterialButton unpackBtn = UiButtons.create(dialogContext, labelRes, UiButtons.Variant.TONAL);
            AppFont.applyTo(unpackBtn);
            unpackBtn.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            unpackBtn.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (resolved != null) {
                    unpackFilesystemImage(context, file, id.typeKey);
                } else {
                    showMissingUnpackerDialog(context, id.typeKey);
                }
            });
            unpackBox.addView(unpackBtn);
            builder.setView(unpackBox);
        }

        AlertDialog options = DialogUtil.showHorizontal(builder);
        holder[0] = options;
        DialogUtil.applyAppFont(options);
    }

    private static void showMissingUnpackerDialog(MainActivity context, String typeKey) {
        AlertDialog info = DialogUtil.showHorizontal(BaseDialog.builder(context)
                .setTitle(R.string.image_unpack_btn)
                .setMessage(context.getString(R.string.image_unpack_missing_tool, typeKey))
                .setPositiveButton(android.R.string.ok, null));
        DialogUtil.applyAppFont(info);
    }

    private static void unpackFilesystemImage(MainActivity context, File imageFile, String typeKey) {
        ArchiveParent ap = context.archiveParentOf(imageFile.getAbsolutePath());
        File parent = (ap != null && ap.outerZip() != null && ap.outerZip().getParentFile() != null)
                ? ap.outerZip().getParentFile() : imageFile.getParentFile();
        if (parent == null) return;
        String baseName = imageFile.getName();
        int dot = baseName.lastIndexOf('.');
        if (dot > 0) baseName = baseName.substring(0, dot);
        File outDir = new File(parent, baseName + "_unpacked");

        ProgressManager pm = new ProgressManager(context, true)
                .setCancellable(true)
                .setOperation(context.getString(R.string.extracting))
                .setFile(imageFile.getName())
                .show();
        pm.setText(context.getString(R.string.image_unpacking_progress, imageFile.getName()));

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                boolean preserveSymlinks = ImageInspectorPrefs.isPreserveSymlinks();
                FilesystemUnpackEngine.ResolvedTool used = FilesystemUnpackEngine.unpack(
                        context, imageFile, typeKey, outDir, preserveSymlinks,
                        line -> pm.setText(line), pm.control());
                AppExecutors.runOnUiIfAlive(context, () -> {
                    feedback(context, context.getString(
                            R.string.image_unpacked_success, outDir.getName(), used.backend.displayName));
                    context.reloadCurrentFolder();
                });
            } catch (TransferCancelledException ignored) {
                AppExecutors.runOnUiIfAlive(context, () ->
                        feedback(context, context.getString(R.string.cancelled)));
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(context, () ->
                        new ErrorUtil(context).showError(e));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    /**
     * Prompts to unsparse a sparse Android image next to its source archive or file.
     */
    public static void promptUnsparseImage(MainActivity context, File file, String fileName,
                                           File zipFile, Runnable onOpenWith) {
        SystemImageEngine.SparseInfo sInfo = SystemImageEngine.readSparseInfo(file);
        long uncompressedSize = (sInfo != null) ? sInfo.uncompressedSizeBytes : 0;
        String sizeStr = uncompressedSize > 0
                ? context.getString(R.string.unsparse_size_prefix, FileSize.getHumanReadableFileSize(uncompressedSize))
                : "";
        String msg = context.getString(R.string.unsparse_image_msg) + sizeStr;
        DialogUtil.applyAppFont(DialogUtil.showHorizontal(BaseDialog.builder(context)
                .setTitle(R.string.unsparse_image_title)
                .setMessage(msg)
                .setPositiveButton(R.string.unsparse_btn, (d, w) -> {
                    String baseName = fileName;
                    int dotIdx = baseName.lastIndexOf('.');
                    if (dotIdx > 0) baseName = baseName.substring(0, dotIdx);
                    File outParent = resolveUnsparseParent(context, file, zipFile);
                    File outRaw = new File(outParent, baseName + "_raw.img");
                    ProgressManager pm = new ProgressManager(context, false)
                            .setOperation(R.string.unsparse_image_title)
                            .setText(context.getString(R.string.unsparsing_progress, fileName))
                            .setControllable(true)
                            .setHideable(false)
                            .show();
                    Future<?> future = AppExecutors.io().submit(() -> {
                        try {
                            SystemImageEngine.unsparseToFile(file, outRaw, new SystemImageEngine.ProgressCallback() {
                                @Override
                                public void onProgress(String message, int percent) {
                                    pm.setText(message);
                                    pm.setProgress(percent, 100);
                                }

                                @Override
                                public void onError(String error) {
                                    AppExecutors.runOnUiIfAlive(context, () ->
                                            feedback(context, context.getString(R.string.fileopener_error, error)));
                                }

                                @Override
                                public void onSuccess(File result) {
                                    AppExecutors.runOnUiIfAlive(context, () -> {
                                        feedback(context, context.getString(
                                                R.string.unsparsed_success, result.getName()));
                                        context.reloadCurrentFolder();
                                    });
                                }
                            }, pm.control());
                        } catch (TransferCancelledException ignored) {
                            AppExecutors.runOnUiIfAlive(context, () ->
                                    feedback(context, context.getString(R.string.op_cancelled)));
                        } catch (Exception e) {
                            AppExecutors.runOnUiIfAlive(context, () ->
                                    feedback(context, context.getString(R.string.unsparse_failed, e.getMessage())));
                        } finally {
                            pm.onFinished();
                            pm.dismiss();
                        }
                    });
                    pm.bindFuture(future);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.open_with, (d, w) -> {
                    if (onOpenWith != null) onOpenWith.run();
                })));
    }

    private static File resolveUnsparseParent(MainActivity context, File file, File zipFile) {
        if (zipFile != null && zipFile.getParentFile() != null) return zipFile.getParentFile();
        ArchiveParent ap = context.archiveParentOf(file.getAbsolutePath());
        if (ap != null && ap.outerZip() != null && ap.outerZip().getParentFile() != null) {
            return ap.outerZip().getParentFile();
        }
        String origin = PrivilegeManager.Staging.originOf(file);
        if (origin != null && !origin.isEmpty()) {
            File originParent = new File(origin).getParentFile();
            if (originParent != null) return originParent;
        }
        return file.getParentFile();
    }

    private static void feedback(MainActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }


    /**
     * Checks if user is exiting a mounted image folder and asks if they want to unmount it.
     */
    public static void checkUnmountOnExit(MainActivity context, File folder) {
        MountSession session = getSessionForFolder(folder);
        if (session == null) return;
        // If navigating strictly outside the mount point, unmount in background
        AppExecutors.io().execute(() -> {
            try {
                String ucmd = buildUnmountCommand(session.mountPoint.getAbsolutePath());
                PrivilegeManager.Root.executeFs(context, ucmd, 10);
                PrivilegeManager.Root.executeGlobalNs(context, ucmd, 10);
                activeSessions.remove(session.mountPoint.getAbsolutePath());
            } catch (Exception ignored) {
            }
        });
    }

    /**
     * Builds the mkdir/chmod/mount command for an image. Pure string builder
     * (no execution) so tests can verify quoting of hostile filenames.
     */
    static String buildMountCommand(String sourcePath, String mountPointPath, String mountTypeOpt, boolean isBlockDev) {
        return "mkdir -p " + ShellQuote.quoteForSh(mountPointPath)
                + " && chmod 755 " + ShellQuote.quoteForSh(MOUNT_BASE_DIR) + " && "
                + "mount -o ro" + (isBlockDev ? " " : ",loop ") + mountTypeOpt
                + ShellQuote.quoteForSh(sourcePath) + " " + ShellQuote.quoteForSh(mountPointPath);
    }

    /** Builds the generic loop-mount fallback command (no explicit -t). */
    static String buildFallbackMountCommand(String sourcePath, String mountPointPath) {
        return "mount -o ro,loop " + ShellQuote.quoteForSh(sourcePath) + " " + ShellQuote.quoteForSh(mountPointPath);
    }

    /** Builds the lazy-unmount plus rmdir cleanup command. */
    static String buildUnmountCommand(String mountPointPath) {
        return "umount -l " + ShellQuote.quoteForSh(mountPointPath)
                + " && rmdir " + ShellQuote.quoteForSh(mountPointPath) + " 2>/dev/null";
    }

    private static String hashPath(String path) {
        return HashPrefixRules.defaultInstance.hashPath(path);
    }
    private static String sanitizeName(String name) {
        if (name == null) return "img";
        return name.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
