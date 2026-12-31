package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.ArchivePasswordRetryPolicy;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.io.ZipTransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

/** Confirmation, prompt and progress dialogs for archive entry delete and extract. */
final class FileOperationDialogHelper {

    private FileOperationDialogHelper() { }

    static void deleteZipEntry(final FileOperationsHelper host, TransferControl control, ZipEntryInfo... entryToDelete) throws IOException {
        if (entryToDelete == null || entryToDelete.length == 0) return;
        File f = entryToDelete[0].getZipFile();
        if (!ArchiveBrowseUtil.isZipLike(f))
            throw new IOException("Entries can only be deleted inside zip archives");
        if (ArchiveStagingStore.shouldStage(host.context, f)) {
            ArchiveParent outer = host.context.archiveParentOf(f.getAbsolutePath());
            ArchiveStagingSession session = ArchiveStagingStore.getOrCreateSession(
                    host.context.getCacheDir(),
                    f,
                    outer != null && outer.outerZip() != null ? outer.outerZip().getAbsolutePath() : null,
                    outer != null ? outer.entryPath() : null);
            for (ZipEntryInfo info : entryToDelete) {
                if (control != null) control.checkpoint();
                if (info == null || info.getFullPath() == null) continue;
                session.stageDelete(info.getFullPath(), info.isDirectory());
            }
            final int pending = session.pendingCount();
            host.context.handler.post(() -> {
                host.context.refreshPanesViewingArchive(f);
                if (pending > 0) {
                    host.feedback(host.context.getString(R.string.archive_staged_notice, pending));
                }
            });
            return;
        }
        // Selected entries carry names from the per-entry decoder; zip4j
        // decodes with one archive-wide charset and may spell the same entry
        // differently (mixed-charset archives). Matching through the
        // local-header offset ties the two views together without trusting
        // either spelling.
        List<String> toDelete = new ArrayList<>();
        try (ZipFile zf = ZipCompat.openZip(f, ArchiveBrowseUtil.getCachedPassword(f))) {
            ZipTransferControl zipControl = control != null ? ZipTransferControl.attach(zf, control) : null;
            try {
                if (control != null) control.checkpoint();
                Map<String, String> zip4jNamesByKey = new HashMap<>();
                for (FileHeader fh : zf.getFileHeaders()) {
                    if (control != null) control.checkpoint();
                    zip4jNamesByKey.put(ZipCompat.offsetKey(fh.getDiskNumberStart(), fh.getOffsetLocalHeader()),
                            fh.getFileName());
                }
                for (FileHeader fh : ZipCompat.listHeaders(f)) {
                    if (control != null) control.checkpoint();
                    String name = fh.getFileName().replace('\\', '/');
                    for (ZipEntryInfo info : entryToDelete) {
                        String target = info.getFullPath();
                        if (target == null) continue;
                        if (info.isDirectory() && !target.endsWith("/")) target += "/";
                        if (name.equals(target) || (info.isDirectory() && name.startsWith(target))) {
                            String key = ZipCompat.offsetKey(fh.getDiskNumberStart(), fh.getOffsetLocalHeader());
                            String zip4jName = zip4jNamesByKey.get(key);
                            toDelete.add(zip4jName != null ? zip4jName : name);
                            break;
                        }
                    }
                }
                if (control != null) control.checkpoint();
                if (toDelete.isEmpty()) return;
                zf.removeFiles(toDelete);
            } finally {
                if (zipControl != null) zipControl.detach();
            }
        }
        host.context.loadZipFolderInPane(f, host.adapter.currentZipPath, host.adapter.pane1, false);
    }

    static void extractArchive(final FileOperationsHelper host, File archive) {
        // Extract into the opposite pane, like copy/move. Fall back to the
        // archive's own folder when the opposite pane has no usable folder:
        // not loaded yet, browsing an archive (the pane folder is the archive
        // file itself), or a remote/FTP pane this writer cannot reach.
        File sourceParent = archive.getParentFile();
        File otherFolder = host.context.paneFolder(!host.adapter.pane1);
        boolean useOther = otherFolder != null
                && !(otherFolder instanceof RemoteFile)
                && !(otherFolder instanceof FTPFileWrapper)
                && !otherFolder.isFile();
        File parent = useOther ? otherFolder : sourceParent;
        boolean destPane1 = useOther ? !host.adapter.pane1 : host.adapter.pane1;
        String baseName = archive.getName();
        String folderName = baseName;
        // ".tar.zst" and friends are in ArchiveBrowseUtil's strip list, so
        // zstd archives get a proper folder name too; lastIndexOf covers the rest.
        String stripped = ArchiveBrowseUtil.stripCompressorExtension(baseName);
        int dot = baseName.lastIndexOf('.');
        if (!stripped.equals(baseName)) folderName = stripped;
        else if (dot > 0) folderName = baseName.substring(0, dot);
        else folderName = baseName;
        // "Extract here" inside a provider location: the writers below need a
        // real folder, so the archive is extracted into a temp dir and the
        // results are streamed into the provider afterwards.
        final boolean destIsSaf = SafFs.isSaf(parent);
        final SafFile safDest = destIsSaf ? (SafFile) parent : null;
        File realDestParent = destIsSaf ? new File(host.context.getCacheDir(), "saf_extract") : parent;
        if (destIsSaf) {
            //noinspection ResultOfMethodCallIgnored
            realDestParent.mkdirs();
        }
        File destDir = FileUtils.getUnusedFile(new File(realDestParent, folderName));
        AppExecutors.io().execute(() -> {
            char[] password = null;
            File staged = null;
            ProgressManager pm = null;
            try {
                // Stage root/SAF archives once so both password probing and
                // extraction share the same readable copy without leaking duplicates.
                File readable = archive;
                if (PrivilegeManager.Staging.needsStaging(host.context, archive)) {
                    staged = PrivilegeManager.Staging.stageForRead(
                            host.context, archive.getAbsolutePath());
                    readable = staged;
                }
                // Ask for a password BEFORE showing any progress UI, so
                // cancelling the prompt means nothing was ever started.
                boolean encrypted = ArchiveUtil.needsPassword(readable);
                char[] cached = encrypted ? ArchiveBrowseUtil.getCachedPassword(archive) : null;
                if (ArchivePasswordRetryPolicy.needsInitialPrompt(encrypted, cached)) {
                    password = ArchivePasswordPrompt.prompt(host.context, false);
                    if (password == null) return;
                } else if (encrypted) {
                    password = cached;
                }
                if (!destDir.isDirectory() && !destDir.mkdirs() && !destIsSaf
                        && PrivilegeManager.Files.needsElevated(host.context, destDir.getAbsolutePath())) {
                    PrivilegeManager.Files.mkdir(host.context, destDir.getAbsolutePath(), true);
                }
                pm = new ProgressManager(host.context, false);
                pm.bindThread(Thread.currentThread());
                pm.showCount(true);
                pm.setControllable(true);
                int totalEntries = FileOperationsHelper.archiveEntryCount(readable);
                long totalBytes = FileOperationsHelper.archiveUncompressedSize(readable);
                pm.setOperation(R.string.op_extracting);
                pm.setDualProgress(true);
                pm.setShowItemCounterInTitle(true);
                pm.setIncrementItemsOnFile(true);
                pm.setDisplayBasePath(destDir);
                pm.setFile(archive);
                pm.setPaths(archive, destDir);
                pm.setProgress(0, totalEntries);
                pm.setBytes(0L, totalBytes);
                pm.setText(host.context.rss.getString(R.string.extracting_to_folder, destDir.getName()));
                pm.show();
                FileUtils.TransferListener listener = pm.listener();
                boolean keepTime = ServiceLocator.get().appSettingsPrefs().getBoolean("preserve_mtime", true);
                while (true) {
                    try {
                        ArchiveUtil.extract(readable, destDir, keepTime, password, listener);
                        if (ArchivePasswordRetryPolicy.cacheOnSuccess(password)) {
                            ArchiveBrowseUtil.putCachedPassword(archive, password);
                        }
                        break;
                    } catch (Exception e) {
                        // Missing or wrong password: prompt and retry until it
                        // succeeds or the user cancels. Any other error propagates.
                        if (ArchivePasswordRetryPolicy.decideFailure(ArchiveUtil.isPasswordError(e))
                                == ArchivePasswordRetryPolicy.FailureDecision.PROPAGATE) throw e;
                        password = ArchivePasswordPrompt.prompt(host.context,
                                ArchivePasswordRetryPolicy.wrongPasswordRetry(password));
                        if (ArchivePasswordRetryPolicy.decidePrompt(password) == ArchivePasswordRetryPolicy.PromptDecision.ABORT) {
                            FileUtils.deleteTree(destDir, null);
                            return;
                        }
                        // A retry restarts the byte and entry counters from zero.
                        pm.setProgress(0, totalEntries);
                        pm.setBytes(0L, totalBytes);
                    }
                }
                if (destIsSaf) {
                    File[] kids = destDir.listFiles();
                    if (kids != null) {
                        for (File kid : kids) SafFs.copyFromRecursive(kid, safDest, listener);
                    }
                    FileUtils.deleteTree(destDir, null);
                }
                pm.setProgress(totalEntries, totalEntries);
                pm.setBytes(totalBytes, totalBytes);
                pm.onFinished();
                pm.dismiss();
                if (destIsSaf) {
                    host.context.handler.post(() -> host.context.loadFolderInPane(safDest, destPane1, false));
                } else {
                    host.context.handler.post(() -> host.context.highlightAndFocusItem(destPane1, destDir.getName()));
                }
            } catch (Exception e) {
                if (pm != null) {
                    pm.onFinished();
                    pm.dismiss();
                }
                // A cancelled extraction leaves a half-written tree behind, so
                // it is removed: the user asked to stop, not to keep a mess.
                FileUtils.deleteTree(destDir, null);
                if (TransferCancelledException.isCancellation(e)) {
                    // The partial folder is gone; refresh so it leaves the list.
                    host.context.handler.post(host.context::reloadCurrentFolder);
                } else {
                    host.context.handler.post(() -> new ErrorUtil(host.context).showError(e));
                }
            } finally {
                if (pm != null) {
                    pm.onFinished();
                    pm.dismiss();
                }
                if (staged != null) {
                    //noinspection ResultOfMethodCallIgnored
                    staged.delete();
                }
            }
        });
    }
}
