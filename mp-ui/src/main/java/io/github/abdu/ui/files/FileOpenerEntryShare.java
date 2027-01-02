package io.github.abdu.ui.files;
/** Zip-entry share and open workflows extracted from FileOpener: staging, share sheets, mixed zip share. */
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.domain.files.ZipShareRules;
import io.github.abdu.ui.common.ArchivePasswordPrompt;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.archive.ArchiveBrowseUtil;
import io.github.abdu.util.archive.ArchiveStagingSession;
import io.github.abdu.util.archive.ArchiveStagingStore;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.SafFs;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.archive.ZipProgressPump;
import io.github.abdu.util.io.ZipTransferControl;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.text.FileSize;
import io.github.abdu.util.text.MimeUtil;
import io.github.abdurazaaqmohammed.MPManager.R;
import android.content.Intent;
import android.net.Uri;
import androidx.core.content.FileProvider;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class FileOpenerEntryShare {
    private FileOpenerEntryShare() {}

    static File stageZipEntry(FileOpener opener, ZipEntryInfo zipEntry) throws IOException {
        if (zipEntry == null || zipEntry.isDirectory() || zipEntry.getFullPath() == null) throw new IOException(opener.host.hostContext().getString(R.string.cannot_open_item));
        File out = new File(opener.host.hostContext().getCacheDir(), "zip_entry_" + System.currentTimeMillis() + "_" + zipEntry.getName().replaceAll("[^a-zA-Z0-9._-]", "_"));
        ArchiveStagingSession stagedSession = ArchiveStagingStore.getSession(zipEntry.getZipFile());
        if (stagedSession != null && !stagedSession.isEmpty()) {
            List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                    zipEntry.getZipFile(), ArchiveBrowseUtil.getCachedPassword(zipEntry.getZipFile()));
            ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(stagedSession, baseEntries, zipEntry.getFullPath());
            if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                FileUtils.copyFile(resolved.stagedPayloadFile(), out);
                return out;
            }
            String origin = resolved != null && resolved.originBasePath() != null
                    ? resolved.originBasePath() : zipEntry.getFullPath();
            ArchivePasswordPrompt.extractEntry(((android.app.Activity) opener.host.hostContext()), zipEntry.getZipFile(), origin, out);
            return out;
        }
        ArchivePasswordPrompt.extractEntry(((android.app.Activity) opener.host.hostContext()), zipEntry.getZipFile(), zipEntry.getFullPath(), out);
        return out;
    }

    public static void shareZipEntry(FileOpener opener, Object item, String fileName) {
        if (!(item instanceof ZipEntryInfo)) {
            opener.feedback(R.string.cannot_open_item);
            return;
        }
        AppExecutors.io().execute(() -> {
            try {
                File staged = stageZipEntry(opener, (ZipEntryInfo) item);
                opener.host.mainHandler().post(() -> {
                    try {
                        Uri uri = FileProvider.getUriForFile(opener.host.hostContext(), opener.host.hostContext().getPackageName() + ".provider", staged);
                        String shareMime = MimeUtil.getMimeTypeForAction(opener.host.hostContext(), staged);
                        opener.host.hostContext().startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType(shareMime != null ? shareMime : "application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share " + fileName));
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                    }
                });
            } catch (Exception e) {
                if (!TransferCancelledException.isCancellation(e)) {
                    opener.host.mainHandler().post(() -> new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e));
                }
            }
        });
    }

    public static void shareZipEntries(FileOpener opener, List<ZipEntryInfo> entries) {
        if (entries == null || entries.isEmpty()) return;
        AppExecutors.io().execute(() -> {
            ArrayList<Uri> uris = new ArrayList<>();
            IOException failure = null;
            boolean cancelled = false;
            for (ZipEntryInfo entry : entries) {
                if (entry == null || entry.isDirectory()) continue;
                try {
                    File staged = stageZipEntry(opener, entry);
                    uris.add(FileProvider.getUriForFile(opener.host.hostContext(), opener.host.hostContext().getPackageName() + ".provider", staged));
                } catch (IOException e) {
                    if (TransferCancelledException.isCancellation(e)) {
                        cancelled = true;
                        break;
                    }
                    if (failure == null) failure = e;
                }
            }
            final IOException finalFailure = failure;
            final boolean wasCancelled = cancelled;
            opener.host.mainHandler().post(() -> {
                try {
                    if (uris.isEmpty()) {
                        if (wasCancelled) return;
                        if (finalFailure != null) new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(finalFailure);
                        else opener.feedback(R.string.cannot_open_item);
                        return;
                    }
                    if (uris.size() == 1) {
                        opener.host.hostContext().startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                                .setType("application/octet-stream")
                                .putExtra(Intent.EXTRA_STREAM, uris.get(0))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share 1 file"));
                    } else {
                        Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE)
                                .setType("*/*")
                                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        opener.host.hostContext().startActivity(Intent.createChooser(intent, "Share " + uris.size() + " files"));
                    }
                } catch (Exception e) {
                    new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                }
            });
        });
    }

    public static void openWithZipEntry(FileOpener opener, Object item, String fileName) {
        if (!(item instanceof ZipEntryInfo)) {
            opener.feedback(R.string.cannot_open_item);
            return;
        }
        final ZipEntryInfo entry = (ZipEntryInfo) item;
        AppExecutors.io().execute(() -> {
            try {
                File staged = stageZipEntry(opener, entry);
                opener.host.mainHandler().post(() -> {
                    try {
                        opener.showOpenWithDialog(staged, fileName, entry.getZipFile(), entry.getFullPath());
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                    }
                });
            } catch (Exception e) {
                opener.host.mainHandler().post(() -> new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e));
            }
        });
    }

    private static void showShareZipConfirmDialog(FileOpener opener, String baseName, List<File> filesToMeasure, Runnable onConfirm) {
        AtomicBoolean shown = new AtomicBoolean(false);
        AtomicReference<androidx.appcompat.app.AlertDialog> dialogRef = new AtomicReference<>();

        Runnable showInitial = () -> {
            if (shown.compareAndSet(false, true)) {
                var d = DialogUtil.showStyled(BaseDialog.builder(opener.host.hostContext())
                        .setTitle(R.string.share_zip)
                        .setMessage(opener.host.hostContext().getString(R.string.confirm_share_zip, baseName))
                        .setPositiveButton(R.string.share, (dia, w) -> onConfirm.run())
                        .setNegativeButton(android.R.string.cancel, null));
                dialogRef.set(d);
            }
        };
        opener.host.mainHandler().postDelayed(showInitial, 80);

        AppExecutors.io().execute(() -> {
            long size = FileOpenerShareZipTransfer.calculateTotalSize(filesToMeasure, opener.host);
            String nameWithSize = size > 0
                    ? baseName + " (" + FileSize.getHumanReadableFileSize(size) + ")"
                    : baseName;
            opener.host.mainHandler().post(() -> {
                opener.host.mainHandler().removeCallbacks(showInitial);
                if (shown.compareAndSet(false, true)) {
                    DialogUtil.showStyled(BaseDialog.builder(opener.host.hostContext())
                            .setTitle(R.string.share_zip)
                            .setMessage(opener.host.hostContext().getString(R.string.confirm_share_zip, nameWithSize))
                            .setPositiveButton(R.string.share, (dia, w) -> onConfirm.run())
                            .setNegativeButton(android.R.string.cancel, null));
                } else {
                    var d = dialogRef.get();
                    if (d != null && d.isShowing()) {
                        d.setMessage(opener.host.hostContext().getString(R.string.confirm_share_zip, nameWithSize));
                    }
                }
            });
        });
    }

    public static void shareFolderAsZip(FileOpener opener, File folder) {
        if (folder == null) return;
        showShareZipConfirmDialog(opener, folder.getName(), Collections.singletonList(folder), () -> FileOpenerShareZipTransfer.doShareFolderAsZip(opener.host, folder));
    }

    public static void shareFoldersAsZip(FileOpener opener, List<File> files) {
        if (files == null || files.isEmpty()) return;
        if (files.size() == 1 && files.get(0).isDirectory()) {
            shareFolderAsZip(opener, files.get(0));
            return;
        }
        String name = files.get(0).getParentFile() != null ? files.get(0).getParentFile().getName() : files.get(0).getName();
        showShareZipConfirmDialog(opener, name, files, () -> FileOpenerShareZipTransfer.doShareFilesAsZip(opener.host, files, name));
    }

    public static void shareMixedFilesAndFolders(FileOpener opener, List<File> folders, List<File> plainFiles) {
        if (folders == null || folders.isEmpty()) return;
        String name = ZipShareRules.defaultInstance.mixedShareBaseName(folders.get(0).getName(), folders.size() == 1);
        List<File> all = new ArrayList<>(folders.size() + (plainFiles != null ? plainFiles.size() : 0));
        all.addAll(folders);
        if (plainFiles != null) all.addAll(plainFiles);
        showShareZipConfirmDialog(opener, name, all, () -> doShareMixedFilesAndFolders(opener, folders, plainFiles, name));
    }

    private static void doShareMixedFilesAndFolders(FileOpener opener, List<File> folders, List<File> plainFiles, String baseName) {
        ProgressManager pm = new ProgressManager(((android.app.Activity) opener.host.hostContext()), false)
                .setOperation(R.string.compressing)
                .setText(opener.host.hostContext().getString(R.string.compressing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File zipFile = null;
            File stagedDir = null;
            try {
                pm.control().checkpoint();
                File cacheDir = new File(opener.host.hostContext().getCacheDir(), "shared_zips");
                if (!cacheDir.exists()) cacheDir.mkdirs();
                File[] existing = cacheDir.listFiles();
                if (existing != null) {
                    long cutoff = System.currentTimeMillis() - (60 * 60 * 1000L);
                    for (File f : existing) {
                        if (f.lastModified() < cutoff) FileUtils.deleteTree(f, null);
                    }
                }
                zipFile = new File(cacheDir, ZipShareRules.defaultInstance.baseNameOrArchiveZipName(baseName));
                if (zipFile.exists()) zipFile.delete();
                pm.setBytes(0, Math.max(1L, FileOpenerShareZipTransfer.measureBytes(folders, pm)));

                ZipParameters params = new ZipParameters();
                params.setCompressionMethod(CompressionMethod.DEFLATE);
                params.setCompressionLevel(CompressionLevel.NORMAL);
                try (ZipFile zf = new ZipFile(zipFile)) {
                    ZipTransferControl zControl = ZipTransferControl.attach(zf, pm.control());
                    ZipProgressPump pump = new ZipProgressPump(
                            zControl != null ? zControl.monitor() : zf.getProgressMonitor(),
                            pm.listener(), null);
                    pump.start();
                    try {
                        for (int i = 0; i < folders.size(); i++) {
                            pm.control().checkpoint();
                            pm.setItems(i, folders.size());
                            File f = folders.get(i);
                            File source = f;
                            if (PrivilegeManager.Staging.needsStaging(opener.host.hostContext(), f)) {
                                if (stagedDir == null) {
                                    stagedDir = new File(opener.host.hostContext().getCacheDir(), "stage_share_" + System.currentTimeMillis());
                                    stagedDir.mkdirs();
                                }
                                source = new File(stagedDir, f.getName());
                                PrivilegeManager.Files.stageTree(opener.host.hostContext(), f.getAbsolutePath(), source);
                            }
                            pm.control().checkpoint();
                            if (source.isDirectory()) zf.addFolder(source, params);
                            else zf.addFile(source, params);
                            pm.setItems(i + 1, folders.size());
                        }
                    } finally {
                        pump.stop();
                        if (zControl != null) zControl.detach();
                    }
                }
                pm.control().checkpoint();

                List<Uri> uris = new ArrayList<>();
                uris.add(FileProvider.getUriForFile(opener.host.hostContext(), opener.host.hostContext().getPackageName() + ".provider", zipFile));

                if (plainFiles != null) {
                    for (File sf : plainFiles) {
                        pm.control().checkpoint();
                        File readableFile = sf;
                        if (SafFs.isSaf(sf) || PrivilegeManager.Staging.needsReadableCopy(opener.host.hostContext(), sf)) {
                            if (PrivilegeManager.Files.fileOpsOn(opener.host.hostContext())) {
                                readableFile = PrivilegeManager.Staging.stageForRead(opener.host.hostContext(), sf.getAbsolutePath());
                            }
                        }
                        if (readableFile != null && readableFile.exists()) {
                            try {
                                Uri uri = FileProvider.getUriForFile(opener.host.hostContext(), opener.host.hostContext().getPackageName() + ".provider", readableFile);
                                uris.add(uri);
                            } catch (Exception ignored) {}
                        }
                    }
                }
                pm.control().checkpoint();

                opener.host.mainHandler().post(() -> {
                    if (pm.isCancelling()) return;
                    try {
                        Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
                        intent.setType("*/*");
                        intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(uris));
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        opener.host.hostContext().startActivity(Intent.createChooser(intent, opener.host.hostContext().getString(R.string.share) + " " + uris.size() + " files"));
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                    }
                });
            } catch (Exception e) {
                if (zipFile != null && zipFile.exists()) zipFile.delete();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    opener.host.mainHandler().post(() -> new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
                if (stagedDir != null) {
                    FileUtils.deleteTree(stagedDir, null);
                }
            }
        });
        pm.bindFuture(future);
    }

    public static void shareZipFolderAsZip(FileOpener opener, ZipEntryInfo entry) {
        if (entry == null) return;
        AtomicBoolean shown = new AtomicBoolean(false);
        AtomicReference<androidx.appcompat.app.AlertDialog> dialogRef = new AtomicReference<>();

        Runnable showInitial = () -> {
            if (shown.compareAndSet(false, true)) {
                var d = DialogUtil.showStyled(BaseDialog.builder(opener.host.hostContext())
                        .setTitle(R.string.share_zip)
                        .setMessage(opener.host.hostContext().getString(R.string.confirm_share_zip, entry.getName()))
                        .setPositiveButton(R.string.share, (dia, w) -> FileOpenerShareZipTransfer.doShareZipFolderAsZip(opener.host, entry))
                        .setNegativeButton(android.R.string.cancel, null));
                dialogRef.set(d);
            }
        };
        opener.host.mainHandler().postDelayed(showInitial, 80);

        AppExecutors.io().execute(() -> {
            long size = FileOpenerShareZipTransfer.calculateZipEntryFolderSize(entry);
            String nameWithSize = size > 0
                    ? entry.getName() + " (" + FileSize.getHumanReadableFileSize(size) + ")"
                    : entry.getName();
            opener.host.mainHandler().post(() -> {
                opener.host.mainHandler().removeCallbacks(showInitial);
                if (shown.compareAndSet(false, true)) {
                    DialogUtil.showStyled(BaseDialog.builder(opener.host.hostContext())
                            .setTitle(R.string.share_zip)
                            .setMessage(opener.host.hostContext().getString(R.string.confirm_share_zip, nameWithSize))
                            .setPositiveButton(R.string.share, (dia, w) -> FileOpenerShareZipTransfer.doShareZipFolderAsZip(opener.host, entry))
                            .setNegativeButton(android.R.string.cancel, null));
                } else {
                    var d = dialogRef.get();
                    if (d != null && d.isShowing()) {
                        d.setMessage(opener.host.hostContext().getString(R.string.confirm_share_zip, nameWithSize));
                    }
                }
            });
        });
    }
}