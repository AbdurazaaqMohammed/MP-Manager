package io.github.abdurazaaqmohammed.ui.main;


import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;
import io.github.abdurazaaqmohammed.feature.files.FileOpsPort;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import io.github.abdurazaaqmohammed.privilege.api.NativeCopyException;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.re.api.ApkSigningApi.SigningKey;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveEntryCreation;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.ui.common.util.CompressionLevelLabels;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.DestSizePoller;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.io.ZipTransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.reandroid.apkeditor.Util;

import java.util.Locale;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

/** Copy/move core: move execution, destination repair, and static size helpers. */
final class CopyMoveCoreHelper {

    private final FileOperationsHelper host;

    CopyMoveCoreHelper(FileOperationsHelper host) {
        this.host = host;
    }

    static long copySize(File f) {
        if (f.isFile()) return f.length();
        long total = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) total += copySize(k);
        return total;
    }

    static void deleteRecursive(File f) throws IOException {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        if (f.exists() && !f.delete()) throw new IOException("Cannot delete " + f.getName());
    }

    private boolean confirmMoveSources(List<Object> items) {
        List<String> targets = new ArrayList<>();
        for (Object item : items) {
            if (item instanceof File source && !(source instanceof SafFile) && !(source instanceof RemoteFile)) {
                targets.add(source.getAbsolutePath());
            }
        }
        return DeadManWarningDialog.awaitConfirmFileOp(host.context,
                DeadManProtectionManager.OperationType.RENAME_OR_MOVE, targets,
                PrivilegeManager.Files.fileOpsOn(host.context));
    }

    boolean moveToDestination(List<Object> items, File destinationFolder) throws IOException {
        if (destinationFolder instanceof RemoteFile remote) {
            if (!confirmMoveSources(items)) return true;
            host.context.getNetwork().transferInto(items, remote, true, host.transferListener());
            return true;
        }
        if (items.stream().anyMatch(item -> item instanceof SafFile) && !confirmMoveSources(items)) return true;
        if (host.transferFromSafPane(items, true)) return true;
        RecyclerView.Adapter rvAdapter = ((RecyclerView) host.context.paneView(!host.adapter.pane1)).getAdapter();
        if (rvAdapter instanceof FtpFilesArrayAdapter) {
            if (!confirmMoveSources(items)) return true;
            ((FtpFilesArrayAdapter) rvAdapter).uploadFiles(items);
            return true;
        }
        if (destinationFolder instanceof SafFile) {
            if (!confirmMoveSources(items)) return true;
            return host.transferIntoSafPane(items, destinationFolder, true);
        }
        MainFilesArrayAdapter otherPaneAdapter = (MainFilesArrayAdapter) rvAdapter;
        boolean destIsZip = host.isArchivePaneTarget(otherPaneAdapter, destinationFolder);
        if (destIsZip && !ArchiveBrowseUtil.isZipLike(destinationFolder)) {
            // Browsing a 7z/rar/tar: entries cannot be written back into it.
            host.feedback(R.string.archive_not_editable);
            return true;
        }
        if (destIsZip) {
            if (!confirmMoveSources(items)) return true;
            if (!host.copyToZip(items, destinationFolder, otherPaneAdapter.currentZipPath)) return false;
            for (Object item : items) {
                if (item instanceof File) ((File) item).delete();
                else if (item instanceof ZipEntryInfo) host.deleteZipEntry((ZipEntryInfo) item);
            }
            return true;
        }

        boolean useElevated = PrivilegeManager.Files.fileOpsOn(host.context);
        int done = 0;
        final TransferMeasureHelper.MeasureInfo info = host.measureInfo(items);
        final int totalFiles = info.total.files;
        final long totalBytes = info.total.bytes;
        final FileUtils.TransferListener listener = host.transferListener();

        // A move needs the same replace / skip / keep-both choices a copy gets,
        // so plan the destinations up front exactly like copyToRegularFolder does.
        Map<Object, File> plan = host.planMoves(items, destinationFolder, useElevated);
        if (plan == null) return true;
        if (!DeadManWarningDialog.awaitConfirmFileOp(host.context,
                DeadManProtectionManager.OperationType.RENAME_OR_MOVE,
                TransferPlanHelper.collectPlanTargets(plan, true), useElevated)) {
            return true;
        }

        Set<Object> batchDone = new HashSet<>();

        // Fast path, and the reason a move no longer feels like a copy: try a
        // plain rename for every item the app itself can reach. On one
        // filesystem that is a directory-entry update — instant for any size —
        // and it costs no su/Shizuku round trip at all, so the elevated
        // backends are only used for the items that really need them (a
        // source or destination the app uid cannot touch).
        int renamedFiles = 0;
        for (Map.Entry<Object, File> planned : plan.entrySet()) {
            host.checkpointTransfer();
            Object item = planned.getKey();
            if (!(item instanceof File f)) continue;
            File dest = planned.getValue();
            if (dest == null || dest.equals(f)) {
                batchDone.add(item);
                continue;
            }
            // An existing destination needs the replace handling below, and a
            // destination the app cannot stat is left to the elevated path.
            if (dest.exists()) continue;
            FileUtils.Measure im = info.of(f);
            if (!f.renameTo(dest)) continue;
            if (listener != null) {
                listener.onFile(f, dest);
                listener.onBytes(im.bytes);
            }
            renamedFiles += im.files;
            batchDone.add(item);
        }
        if (renamedFiles > 0) {
            done += renamedFiles;
            host.advanceActiveProgress(done, totalFiles);
        }

        if (useElevated) {
            List<CopyOp> ops = new ArrayList<>();
            List<Object> opItems = new ArrayList<>();
            long opFiles = 0;
            for (Map.Entry<Object, File> planned : plan.entrySet()) {
                Object item = planned.getKey();
                if (!(item instanceof File f)) continue;
                if (batchDone.contains(item)) continue;
                File dest = planned.getValue();
                if (dest == null || dest.equals(f)) {
                    batchDone.add(item);
                    continue;
                }
                boolean destExists;
                try {
                    destExists = host.dirHasEntry(destinationFolder, dest.getName());
                } catch (Exception e) {
                    destExists = false;
                }
                FileUtils.Measure im = info.of(f);
                // The batch already removes replaced destinations, so the per-item
                // clear below must not run for the items it handled.
                ops.add(new CopyOp(f.getAbsolutePath(), dest.getAbsolutePath(),
                        f.isDirectory(), destExists, im.files, im.bytes));
                opItems.add(item);
                opFiles += im.files;
            }
            if (!ops.isEmpty()) {
                PrivilegeManager.Backend moveBackend = PrivilegeManager.Files.fileBackend(host.context);
                boolean mpioHandlesMove = moveBackend == PrivilegeManager.Backend.ROOT
                        || (moveBackend == PrivilegeManager.Backend.SHIZUKU
                            && PrivilegeManager.Native.hasNativeBinary(host.context));
                DestSizePoller poller = mpioHandlesMove ? null : host.newPoller(totalBytes);
                try {
                    if (listener != null) {
                        listener.onFile(new File(ops.get(0).src), new File(ops.get(0).dest));
                    }
                    if (poller != null) poller.watch(new File(ops.get(0).dest), 0L);
                    // One `mv` per item in a single shell: a rename on the
                    // same filesystem, so the move no longer streams every
                    // byte the way copy+delete did. The batch reports its own
                    // counters through the marker stream.
                    PrivilegeManager.Files.moveAll(host.context, ops,
                            host.shellProgress(ops, totalFiles, totalBytes, poller), host.transferControl());
                    batchDone.addAll(opItems);
                    done += opFiles;
                    host.advanceActiveProgress(done, totalFiles);
                } catch (Exception e) {
                    // A cancelled native batch must not fall through to the plain path.
                    // A failed batch may still have moved some items, so other
                    // failures fall through to the per-item salvage loop below.
                    if (TransferCancelledException.isCancellation(e)) throw e;
                } finally {
                    if (poller != null) poller.stop();
                }
            }
        }

        for (Map.Entry<Object, File> planned : plan.entrySet()) {
            host.checkpointTransfer();
            Object item = planned.getKey();
            if (batchDone.contains(item)) continue;
            File dest = planned.getValue();
            if (item instanceof File f) {
                if (dest == null || dest.equals(f)) continue;
                FileUtils.Measure im = info.of(f);
                int itemTotal = im.files;
                long itemBytes = im.bytes;
                // A failed batch can still have moved some items (mv exits
                // non-zero after the data landed). For those the source is
                // gone and the destination is the moved data — the replace
                // logic below must not run, it would recycle the good copy
                // and then fail to re-copy from the vanished source.
                boolean srcGone = useElevated
                        ? !PrivilegeManager.Files.exists(host.context, f.getAbsolutePath())
                        : !f.exists();
                boolean destThere = useElevated
                        ? PrivilegeManager.Files.exists(host.context, dest.getAbsolutePath())
                        : dest.exists();
                if (srcGone && destThere) {
                    done += itemTotal;
                    host.advanceActiveProgress(done, totalFiles);
                    if (listener != null) listener.onBytes(itemBytes);
                    continue;
                }
                clearReplacedDestination(dest, useElevated);
                if (useElevated) {
                    try {
                        // `mv` keeps mode, ownership and timestamps and is a
                        // rename on the same filesystem; it only streams bytes
                        // across filesystems, which is exactly move semantics.
                        if (listener != null) listener.onFile(f, dest);
                        PrivilegeManager.Files.move(host.context, f.getAbsolutePath(), dest.getAbsolutePath(), true, host.transferControl());
                        done += itemTotal;
                        host.advanceActiveProgress(done, totalFiles);
                        if (listener != null) listener.onBytes(itemBytes);
                        continue;
                    } catch (Exception e) {
                        // A cancelled move must not fall through to the plain path.
                        if (TransferCancelledException.isCancellation(e)) throw e;
                    }
                }
                if (PrivilegeManager.Shizuku.involvesShizukuPath(f, destinationFolder) && PrivilegeManager.Shizuku.shellMove(f, destinationFolder, dest.getName())) {
                    if (listener != null) {
                        listener.onFile(f, dest);
                        listener.onBytes(itemBytes);
                    }
                    done += itemTotal;
                    host.advanceActiveProgress(done, totalFiles);
                    continue;
                }
                if (dest.exists()) {
                    RecycleBin.moveToBin(host.context, dest, "overwrite");
                }
                if (f.renameTo(dest)) {
                    if (listener != null) {
                        listener.onFile(f, dest);
                        listener.onBytes(itemBytes);
                    }
                    done += itemTotal;
                    host.advanceActiveProgress(done, totalFiles);
                    continue;
                }
                if (f.isDirectory()) {
                    if (useElevated) {
                        try {
                            PrivilegeManager.Files.mkdir(host.context, dest.getAbsolutePath(), true);
                        } catch (Exception ignored) {
                            //noinspection ResultOfMethodCallIgnored
                            dest.mkdir();
                        }
                    } else {
                        //noinspection ResultOfMethodCallIgnored
                        dest.mkdir();
                    }
                    FileUtils.copyFolder(f, dest, listener);
                    PrivilegeManager.Files.preserveTime(host.context, f.getAbsolutePath(), dest.getAbsolutePath());
                } else {
                    FileUtils.copyFile(f, dest, listener);
                    PrivilegeManager.Files.preserveTime(host.context, f.getAbsolutePath(), dest.getAbsolutePath());
                }
                if (!dest.exists() || CopyMoveCoreHelper.copySize(f) != CopyMoveCoreHelper.copySize(dest)) {
                    throw new IOException("Move failed, copy mismatch: " + f.getName());
                }
                CopyMoveCoreHelper.deleteRecursive(f);
                done += itemTotal;
                host.advanceActiveProgress(done, totalFiles);
            } else if (item instanceof ZipEntryInfo z) {
                if (dest != null) {
                    host.extractZipEntry(z, destinationFolder, dest.getName());
                }
                done++;
                host.advanceActiveProgress(done, totalFiles);
            }
        }
        host.completeActiveProgress(totalFiles, totalBytes);
        List<String> affectedNames = new ArrayList<>();
        for (File destFile : plan.values()) {
            if (destFile != null) affectedNames.add(destFile.getName());
        }
        // Highlight in the pane that actually holds the destination (the
        // same-pane paste mode targets the source pane itself).
        boolean destPane1 = destinationFolder.equals(host.context.pane1Folder) || (!destinationFolder.equals(host.context.pane2Folder) && host.adapter.pane1);
        host.context.handler.post(() -> {
            host.adapter.clearSelection();
            host.clearDirListingCache();
            if (!affectedNames.isEmpty()) {
                host.context.locateDiffOps.highlightAndFocusItems(destPane1, affectedNames);
            } else {
                host.context.loadFolderInPane(destinationFolder, destPane1);
            }
            // Source pane also changed after a move (files deleted) — reload only source without clearing dest highlights
            try {
                if (destPane1 != host.adapter.pane1) {
                    host.context.loadFolderInPane(host.context.paneFolder(host.adapter.pane1), host.adapter.pane1);
                }
            } catch (Exception ignored) { }
        });
        return true;
    }

    /**
     * Removes whatever already sits at the planned destination, so "replace"
     * really replaces instead of failing the rename or appending into the old
     * folder.
     */
    private void clearReplacedDestination(File dest, boolean useElevated) {
        if (dest == null) return;
        try {
            String binMode = RecycleBin.mode(host.context);
            if (!RecycleBin.MODE_NEVER.equals(binMode) && !RecycleBin.isInsideBin(host.context, dest)) {
                RecycleBin.moveToBin(host.context, dest, "overwrite");
            }
            if (useElevated) {
                if (!PrivilegeManager.Files.exists(host.context, dest.getAbsolutePath())) return;
                PrivilegeManager.Files.delete(host.context, dest.getAbsolutePath(), true);
                return;
            }
            if (!dest.exists()) return;
            if (dest.isDirectory()) CopyMoveCoreHelper.deleteRecursive(dest);
            else //noinspection ResultOfMethodCallIgnored
                dest.delete();
        } catch (Exception ignored) {
        }
    }

    boolean copyToRegularFolder(List<Object> items, File destinationFolder) throws IOException {
        boolean useElevated = PrivilegeManager.Files.fileOpsOn(host.context);
        // Android/data is only reachable as the shell user. With the file-ops
        // toggle off those items used to fall through to a Java copy that staged
        // every file in the cache first, so a batch cost one shell process per
        // file and crossed the pipe twice. Hand them to the shell batch instead:
        // one process, native cp speed.
        boolean shellBatch = !useElevated && PrivilegeManager.Files.shellCopyOn(host.context);
        Map<Object, File> plan = host.planCopies(items, destinationFolder, useElevated || shellBatch);
        if (plan == null) return true;
        if (!DeadManWarningDialog.awaitConfirmFileOp(host.context,
                DeadManProtectionManager.OperationType.WRITE_OR_MODIFY,
                TransferPlanHelper.collectPlanTargets(plan, false), useElevated || shellBatch)) {
            return true;
        }

        int done = 0;
        final TransferMeasureHelper.MeasureInfo info = host.measureInfo(items);
        final int totalFiles = info.total.files;
        final long totalBytes = info.total.bytes;
        final FileUtils.TransferListener listener = host.transferListener();

        Set<Object> batchDone = new HashSet<>();
        if (useElevated || shellBatch) {
            List<CopyOp> ops = new ArrayList<>();
            List<Object> opItems = new ArrayList<>();
            long opFiles = 0;
            for (Map.Entry<Object, File> entry : plan.entrySet()) {
                Object item = entry.getKey();
                if (!(item instanceof File f)) continue;
                File dest = entry.getValue();
                if (dest == null || dest.equals(f)) {
                    batchDone.add(item);
                    continue;
                }
                if (!useElevated && !PrivilegeManager.Files.needsShellCopy(host.context, f, dest)) continue;
                FileUtils.Measure im = info.of(f);
                ops.add(new CopyOp(f.getAbsolutePath(), dest.getAbsolutePath(),
                        f.isDirectory(), host.dirHasEntry(destinationFolder, dest.getName()),
                        im.files, im.bytes));
                opItems.add(item);
                opFiles += im.files;
            }
            if (!ops.isEmpty()) {
                // mpio already reports every disk-synced chunk. Sampling a raw
                // /data/media copy through FUSE can return stale sizes and race
                // those counters, making the bar jump backwards.
                PrivilegeManager.Backend copyBackend = PrivilegeManager.Files.fileBackend(host.context);
                boolean mpioHandlesCopy = copyBackend == PrivilegeManager.Backend.ROOT
                        || (copyBackend == PrivilegeManager.Backend.SHIZUKU
                            && PrivilegeManager.Native.hasNativeBinary(host.context));
                DestSizePoller poller = mpioHandlesCopy ? null : host.newPoller(totalBytes);
                try {
                    if (listener != null) {
                        listener.onFile(new File(ops.get(0).src), new File(ops.get(0).dest));
                    }
                    if (poller != null) poller.watch(new File(ops.get(0).dest), 0L);
                    // One shell process still does the whole batch, but it now
                    // echoes a counter after every item.
                    PrivilegeManager.Files.copyAllPreserving(host.context, ops,
                            host.shellProgress(ops, totalFiles, totalBytes, poller), host.transferControl());
                    batchDone.addAll(opItems);
                    done += opFiles;
                    host.advanceActiveProgress(done, totalFiles);
                } catch (Exception e) {
                    // A cancelled batch must not fall through to the plain
                    // copy path below: the user asked to stop.
                    if (TransferCancelledException.isCancellation(e) || e instanceof NativeCopyException) throw e;
                } finally {
                    if (poller != null) poller.stop();
                }
            }
        }

        for (Map.Entry<Object, File> entry : plan.entrySet()) {
            host.checkpointTransfer();
            Object item = entry.getKey();
            if (batchDone.contains(item)) continue;
            if (!(item instanceof File f)) continue;
            File dest = entry.getValue();
            if (dest == null || dest.equals(f)) continue;
            FileUtils.Measure im = info.of(f);
            int itemTotal = im.files;
            long itemBytes = im.bytes;
            boolean itemNeedsElevated = useElevated && (PrivilegeManager.Files.needsElevated(host.context, f.getAbsolutePath())
                    || PrivilegeManager.Files.needsElevated(host.context, dest.getAbsolutePath())
                    || PrivilegeManager.Files.needsShellCopy(host.context, f, dest));
            if (itemNeedsElevated) {
                try {
                    if (listener != null) listener.onFile(f, dest);
                    PrivilegeManager.Files.copyPreserving(host.context, f.getAbsolutePath(), dest.getAbsolutePath(),
                            f.isDirectory(), true);
                    done += itemTotal;
                    host.advanceActiveProgress(done, totalFiles);
                    if (listener != null) listener.onBytes(itemBytes);
                    continue;
                } catch (Exception e) {
                    // A cancelled copy must not fall through to the plain path.
                    if (TransferCancelledException.isCancellation(e)) throw e;
                }
            }
            if (PrivilegeManager.Shizuku.involvesShizukuPath(f, destinationFolder)
                    && PrivilegeManager.Shizuku.shellCopy(f, destinationFolder, dest.getName()) != null) {
                if (listener != null) {
                    listener.onFile(f, dest);
                    listener.onBytes(itemBytes);
                }
                done += itemTotal;
                host.advanceActiveProgress(done, totalFiles);
                continue;
            }
            if (dest.exists()) {
                RecycleBin.moveToBin(host.context, dest, "overwrite");
            }
            if (listener != null) listener.onFile(f, dest);
            if (f.isDirectory()) {
                if (useElevated) {
                    try {
                        PrivilegeManager.Files.mkdir(host.context, dest.getAbsolutePath(), true);
                    } catch (Exception ignored) {
                        //noinspection ResultOfMethodCallIgnored
                        dest.mkdir();
                    }
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    dest.mkdir();
                }
                FileUtils.copyFolder(f, dest, listener);
                PrivilegeManager.Files.preserveTime(host.context, f.getAbsolutePath(), dest.getAbsolutePath());
            } else {
                FileUtils.copyFile(f, dest, listener);
                PrivilegeManager.Files.preserveTime(host.context, f.getAbsolutePath(), dest.getAbsolutePath());
            }
            done += itemTotal;
            host.advanceActiveProgress(done, totalFiles);
        }
        for (Object item : items) {
            if (item instanceof ZipEntryInfo z) {
                File dest = plan.get(z);
                if (dest == null) continue; // skipped by user conflict choice
                host.extractZipEntry(z, destinationFolder, dest.getName());
                host.advanceActiveProgress(++done, totalFiles);
            }
        }
        host.completeActiveProgress(totalFiles, totalBytes);
        List<String> affectedNames = new ArrayList<>();
        for (File destFile : plan.values()) {
            if (destFile != null) affectedNames.add(destFile.getName());
        }
        // Highlight in the pane that actually holds the destination.
        boolean destPane1 = destinationFolder.equals(host.context.pane1Folder) || (!destinationFolder.equals(host.context.pane2Folder) && host.adapter.pane1);
        host.context.handler.post(() -> {
            host.clearDirListingCache();
            if (!affectedNames.isEmpty()) {
                host.context.locateDiffOps.highlightAndFocusItems(destPane1, affectedNames);
            } else {
                host.context.loadFolderInPane(destinationFolder, destPane1);
            }
        });
        return true;
    }
}
