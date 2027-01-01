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
public class FileOperationsHelper implements FileOpsPort {
    public static final int UPDATE_MODE_REPLACE_ALL = 0;
    public static final int UPDATE_MODE_UPDATE_AND_REPLACE = 1;
    public static final int UPDATE_MODE_SKIP_ALL = 2;

    final MainActivity context;
    final DialogUtil dialogUtil;
    final MainFilesArrayAdapter adapter;
    private final io.github.abdurazaaqmohammed.re.api.DexToolsFacade dex;
    /** Folder path -> entry names, so planning checks cost one listing per folder. */
    private final DirEntryHelper dirEntries;
    private final TransferPlanHelper plans;
    private final CopyMoveEntryHelper entryOps;
    private final SafTransferHelper safTransfers;
    private final ZipStageHelper zipStaging;
    final FileOperationProgressHelper progress;
    final TransferMeasureHelper measure;
    private final ZipWriteHelper zipWrite;
    private final ZipExtractHelper zipExtract;


    public FileOperationsHelper(MainActivity context, DialogUtil dialogUtil, MainFilesArrayAdapter adapter) {
        this.context = context;
        this.measure = new TransferMeasureHelper(this);
        this.zipWrite = new ZipWriteHelper(this);
        this.zipExtract = new ZipExtractHelper(this);
        this.progress = new FileOperationProgressHelper(this);
        this.dirEntries = new DirEntryHelper(this);
        this.plans = new TransferPlanHelper(this);
        this.entryOps = new CopyMoveEntryHelper(this);
        this.safTransfers = new SafTransferHelper(this);
        this.zipStaging = new ZipStageHelper(this);
        this.dialogUtil = dialogUtil;
        this.adapter = adapter;
        this.dex = io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway()
                .newDexTools(context, context, adapter.pane1, new io.github.abdurazaaqmohammed.re.api.DexToolsFacade.OpenWith() {
            @Override
            public void open(File file, String fileName) {
                adapter.openWithForFile(file, fileName);
            }

            @Override
            public void open(File file, String fileName, File zipFile, String zipEntryPath) {
                adapter.openWithForFile(file, fileName, zipFile, zipEntryPath);
            }

            @Override
            public void openWithDefaults(File file, String name, File archive, String entry, Runnable fallback) {
                adapter.getFileOpener().openZipEntryWithDefault(file, name, archive, entry, fallback);
            }
        });
    }

    void feedback(CharSequence message) {
        if (context == null || context.isFinishing() || context.isDestroyed()) return;
        MpFeedback.show(context, message, context.findViewById(R.id.bottomBar));
    }

    void feedback(@androidx.annotation.StringRes int resId) {
        feedback(context.getString(resId));
    }

    @Override
    public void showDexOptionsDialog(File dexFile, File zipFile, String entryPath, String displayName) {
        dex.showDexOptionsDialog(dexFile, zipFile, entryPath, displayName);
    }

    public void handleZipEntryClick(ZipEntryInfo zipEntry) {
        dex.handleZipEntryClick(zipEntry);
    }

    void showActiveProgress(String text) {
        progress.showActiveProgress(text);
    }
    void showActiveProgress(String text, int operationRes) {
        progress.showActiveProgress(text, operationRes);
    }
    void applyMeasure(FileUtils.Measure measure) {
        progress.applyMeasure(measure);
    }
    void dismissActiveProgress() {
        progress.dismissActiveProgress();
    }
    void advanceActiveProgress(int done, int total) {
        progress.advanceActiveProgress(done, total);
    }
    void completeActiveProgress(int totalFiles, long totalBytes) {
        progress.completeActiveProgress(totalFiles, totalBytes);
    }
    void runWithProgress(String text, FileOperationProgressHelper.IoOperation op) {
        progress.runWithProgress(text, op);
    }
    void runWithProgress(String text, List<?> items, FileOperationProgressHelper.IoOperation op) {
        progress.runWithProgress(text, items, op);
    }
    void runWithProgress(String text, List<?> items, int operationRes, FileOperationProgressHelper.IoOperation op) {
        progress.runWithProgress(text, items, operationRes, op);
    }
    void finishActiveProgress() {
        progress.finishActiveProgress();
    }
    ShellProgress.Listener shellProgress(List<CopyOp> ops, int totalFiles, long totalBytes,
            DestSizePoller poller) {
        return progress.shellProgress(ops, totalFiles, totalBytes, poller);
    }
    DestSizePoller newPoller(long totalBytes) {
        return progress.newPoller(totalBytes);
    }
    FileUtils.TransferListener transferListener() {
        return progress.transferListener();
    }
    TransferControl transferControl() {
        return progress.transferControl();
    }
    void checkpointTransfer() throws TransferCancelledException {
        progress.checkpointTransfer();
    }

    TransferMeasureHelper.MeasureInfo measureInfo(List<?> items) {
        return measure.measureInfo(items);
    }


    public void copyItemsAsync(List<Object> items) {
        entryOps.copyItemsAsync(items);
    }

    public void copyItemsToFolder(List<Object> items, File destinationFolder) {
        entryOps.copyItemsToFolder(items, destinationFolder);
    }

    public void moveItemsToFolder(List<Object> items, File destinationFolder) {
        entryOps.moveItemsToFolder(items, destinationFolder);
    }

    public void copyAsync(Object item) {
        entryOps.copyAsync(item);
    }

    public void moveAsync(Object item) {
        entryOps.moveAsync(item);
    }

    public void copy(Object item) throws IOException {
        entryOps.copy(item);
    }

    public void copyMultiple(List<Object> items) throws IOException {
        entryOps.copyMultiple(items);
    }

    public void move(Object item) throws IOException {
        entryOps.move(item);
    }

    public void moveZipEntryWithSigning(Object item, File zipFile, boolean autoSign, SigningKey sw) {
        entryOps.moveZipEntryWithSigning(item, zipFile, autoSign, sw);
    }

    private boolean confirmMoveSources(List<Object> items) {
        List<String> targets = new ArrayList<>();
        for (Object item : items) {
            if (item instanceof File source && !(source instanceof SafFile) && !(source instanceof RemoteFile)) {
                targets.add(source.getAbsolutePath());
            }
        }
        return DeadManWarningDialog.awaitConfirmFileOp(context,
                DeadManProtectionManager.OperationType.RENAME_OR_MOVE, targets,
                PrivilegeManager.Files.fileOpsOn(context));
    }

    boolean moveToDestination(List<Object> items) throws IOException {
        return moveToDestination(items, context.paneFolder(!adapter.pane1));
    }

    boolean moveToDestination(List<Object> items, File destinationFolder) throws IOException {
        if (destinationFolder instanceof RemoteFile remote) {
            if (!confirmMoveSources(items)) return true;
            context.getNetwork().transferInto(items, remote, true, transferListener());
            return true;
        }
        if (items.stream().anyMatch(item -> item instanceof SafFile) && !confirmMoveSources(items)) return true;
        if (transferFromSafPane(items, true)) return true;
        RecyclerView.Adapter rvAdapter = ((RecyclerView) context.paneView(!adapter.pane1)).getAdapter();
        if (rvAdapter instanceof FtpFilesArrayAdapter) {
            if (!confirmMoveSources(items)) return true;
            ((FtpFilesArrayAdapter) rvAdapter).uploadFiles(items);
            return true;
        }
        if (destinationFolder instanceof SafFile) {
            if (!confirmMoveSources(items)) return true;
            return transferIntoSafPane(items, destinationFolder, true);
        }
        MainFilesArrayAdapter otherPaneAdapter = (MainFilesArrayAdapter) rvAdapter;
        boolean destIsZip = isArchivePaneTarget(otherPaneAdapter, destinationFolder);
        if (destIsZip && !ArchiveBrowseUtil.isZipLike(destinationFolder)) {
            // Browsing a 7z/rar/tar: entries cannot be written back into it.
            feedback(R.string.archive_not_editable);
            return true;
        }
        if (destIsZip) {
            if (!confirmMoveSources(items)) return true;
            if (!copyToZip(items, destinationFolder, otherPaneAdapter.currentZipPath)) return false;
            for (Object item : items) {
                if (item instanceof File) ((File) item).delete();
                else if (item instanceof ZipEntryInfo) deleteZipEntry((ZipEntryInfo) item);
            }
            return true;
        }

        boolean useElevated = PrivilegeManager.Files.fileOpsOn(context);
        int done = 0;
        final TransferMeasureHelper.MeasureInfo info = measureInfo(items);
        final int totalFiles = info.total.files;
        final long totalBytes = info.total.bytes;
        final FileUtils.TransferListener listener = transferListener();

        // A move needs the same replace / skip / keep-both choices a copy gets,
        // so plan the destinations up front exactly like copyToRegularFolder does.
        Map<Object, File> plan = planMoves(items, destinationFolder, useElevated);
        if (plan == null) return true;
        if (!DeadManWarningDialog.awaitConfirmFileOp(context,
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
            checkpointTransfer();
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
            advanceActiveProgress(done, totalFiles);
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
                    destExists = dirHasEntry(destinationFolder, dest.getName());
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
                PrivilegeManager.Backend moveBackend = PrivilegeManager.Files.fileBackend(context);
                boolean mpioHandlesMove = moveBackend == PrivilegeManager.Backend.ROOT
                        || (moveBackend == PrivilegeManager.Backend.SHIZUKU
                            && PrivilegeManager.Native.hasNativeBinary(context));
                DestSizePoller poller = mpioHandlesMove ? null : newPoller(totalBytes);
                try {
                    if (listener != null) {
                        listener.onFile(new File(ops.get(0).src), new File(ops.get(0).dest));
                    }
                    if (poller != null) poller.watch(new File(ops.get(0).dest), 0L);
                    // One `mv` per item in a single shell: a rename on the
                    // same filesystem, so the move no longer streams every
                    // byte the way copy+delete did. The batch reports its own
                    // counters through the marker stream.
                    PrivilegeManager.Files.moveAll(context, ops,
                            shellProgress(ops, totalFiles, totalBytes, poller), transferControl());
                    batchDone.addAll(opItems);
                    done += opFiles;
                    advanceActiveProgress(done, totalFiles);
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
            checkpointTransfer();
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
                        ? !PrivilegeManager.Files.exists(context, f.getAbsolutePath())
                        : !f.exists();
                boolean destThere = useElevated
                        ? PrivilegeManager.Files.exists(context, dest.getAbsolutePath())
                        : dest.exists();
                if (srcGone && destThere) {
                    done += itemTotal;
                    advanceActiveProgress(done, totalFiles);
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
                        PrivilegeManager.Files.move(context, f.getAbsolutePath(), dest.getAbsolutePath(), true, transferControl());
                        done += itemTotal;
                        advanceActiveProgress(done, totalFiles);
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
                    advanceActiveProgress(done, totalFiles);
                    continue;
                }
                if (dest.exists()) {
                    RecycleBin.moveToBin(context, dest, "overwrite");
                }
                if (f.renameTo(dest)) {
                    if (listener != null) {
                        listener.onFile(f, dest);
                        listener.onBytes(itemBytes);
                    }
                    done += itemTotal;
                    advanceActiveProgress(done, totalFiles);
                    continue;
                }
                if (f.isDirectory()) {
                    if (useElevated) {
                        try {
                            PrivilegeManager.Files.mkdir(context, dest.getAbsolutePath(), true);
                        } catch (Exception ignored) {
                            //noinspection ResultOfMethodCallIgnored
                            dest.mkdir();
                        }
                    } else {
                        //noinspection ResultOfMethodCallIgnored
                        dest.mkdir();
                    }
                    FileUtils.copyFolder(f, dest, listener);
                    PrivilegeManager.Files.preserveTime(context, f.getAbsolutePath(), dest.getAbsolutePath());
                } else {
                    FileUtils.copyFile(f, dest, listener);
                    PrivilegeManager.Files.preserveTime(context, f.getAbsolutePath(), dest.getAbsolutePath());
                }
                if (!dest.exists() || CopyMoveCoreHelper.copySize(f) != CopyMoveCoreHelper.copySize(dest)) {
                    throw new IOException("Move failed, copy mismatch: " + f.getName());
                }
                CopyMoveCoreHelper.deleteRecursive(f);
                done += itemTotal;
                advanceActiveProgress(done, totalFiles);
            } else if (item instanceof ZipEntryInfo z) {
                if (dest != null) {
                    extractZipEntry(z, destinationFolder, dest.getName());
                }
                done++;
                advanceActiveProgress(done, totalFiles);
            }
        }
        completeActiveProgress(totalFiles, totalBytes);
        List<String> affectedNames = new ArrayList<>();
        for (File destFile : plan.values()) {
            if (destFile != null) affectedNames.add(destFile.getName());
        }
        // Highlight in the pane that actually holds the destination (the
        // same-pane paste mode targets the source pane itself).
        boolean destPane1 = destinationFolder.equals(context.pane1Folder) || (!destinationFolder.equals(context.pane2Folder) && adapter.pane1);
        context.handler.post(() -> {
            adapter.clearSelection();
            clearDirListingCache();
            if (!affectedNames.isEmpty()) {
                context.highlightAndFocusItems(destPane1, affectedNames);
            } else {
                context.loadFolderInPane(destinationFolder, destPane1);
            }
            // Source pane also changed after a move (files deleted) — reload only source without clearing dest highlights
            try {
                if (destPane1 != adapter.pane1) {
                    context.loadFolderInPane(context.paneFolder(adapter.pane1), adapter.pane1);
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
            String binMode = RecycleBin.mode(context);
            if (!RecycleBin.MODE_NEVER.equals(binMode) && !RecycleBin.isInsideBin(context, dest)) {
                RecycleBin.moveToBin(context, dest, "overwrite");
            }
            if (useElevated) {
                if (!PrivilegeManager.Files.exists(context, dest.getAbsolutePath())) return;
                PrivilegeManager.Files.delete(context, dest.getAbsolutePath(), true);
                return;
            }
            if (!dest.exists()) return;
            if (dest.isDirectory()) CopyMoveCoreHelper.deleteRecursive(dest);
            else //noinspection ResultOfMethodCallIgnored
                dest.delete();
        } catch (Exception ignored) {
        }
    }


    File getUnusedDest(File destDir, String name, boolean useElevated) {
        return dirEntries.getUnusedDest(destDir, name, useElevated);
    }
    boolean dirHasEntry(File dir, String name) {
        return dirEntries.dirHasEntry(dir, name);
    }
    void clearDirListingCache() {
        dirEntries.clearDirListingCache();
    }

    private void syncDirTimes(File srcDir, File dstDir) {
        try {
            PrivilegeManager.Files.preserveTime(context, srcDir.getAbsolutePath(), dstDir.getAbsolutePath());
            File[] kids = srcDir.listFiles();
            if (kids == null) return;
            for (File k : kids) {
                File d = new File(dstDir, k.getName());
                if (!d.exists()) continue;
                if (k.isDirectory()) syncDirTimes(k, d);
                else PrivilegeManager.Files.preserveTime(context, k.getAbsolutePath(), d.getAbsolutePath());
            }
        } catch (Exception ignored) {
        }
    }

    boolean copyToDestination(List<Object> items) throws IOException {
        return entryOps.copyToDestination(items);
    }

    boolean copyToDestination(List<Object> items, File destinationFolder) throws IOException {
        return entryOps.copyToDestination(items, destinationFolder);
    }

    boolean isArchivePaneTarget(MainFilesArrayAdapter otherPaneAdapter, File destinationFolder) {
        return entryOps.isArchivePaneTarget(otherPaneAdapter, destinationFolder);
    }

    boolean transferIntoSafPane(List<Object> items, File destinationFolder, boolean move) {
        return safTransfers.transferIntoSafPane(items, destinationFolder, move);
    }

    boolean transferFromSafPane(List<Object> items, boolean move) throws IOException {
        return safTransfers.transferFromSafPane(items, move);
    }

    boolean copyToRegularFolder(List<Object> items, File destinationFolder) throws IOException {
        boolean useElevated = PrivilegeManager.Files.fileOpsOn(context);
        // Android/data is only reachable as the shell user. With the file-ops
        // toggle off those items used to fall through to a Java copy that staged
        // every file in the cache first, so a batch cost one shell process per
        // file and crossed the pipe twice. Hand them to the shell batch instead:
        // one process, native cp speed.
        boolean shellBatch = !useElevated && PrivilegeManager.Files.shellCopyOn(context);
        Map<Object, File> plan = planCopies(items, destinationFolder, useElevated || shellBatch);
        if (plan == null) return true;
        if (!DeadManWarningDialog.awaitConfirmFileOp(context,
                DeadManProtectionManager.OperationType.WRITE_OR_MODIFY,
                TransferPlanHelper.collectPlanTargets(plan, false), useElevated || shellBatch)) {
            return true;
        }

        int done = 0;
        final TransferMeasureHelper.MeasureInfo info = measureInfo(items);
        final int totalFiles = info.total.files;
        final long totalBytes = info.total.bytes;
        final FileUtils.TransferListener listener = transferListener();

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
                if (!useElevated && !PrivilegeManager.Files.needsShellCopy(context, f, dest)) continue;
                FileUtils.Measure im = info.of(f);
                ops.add(new CopyOp(f.getAbsolutePath(), dest.getAbsolutePath(),
                        f.isDirectory(), dirHasEntry(destinationFolder, dest.getName()),
                        im.files, im.bytes));
                opItems.add(item);
                opFiles += im.files;
            }
            if (!ops.isEmpty()) {
                // mpio already reports every disk-synced chunk. Sampling a raw
                // /data/media copy through FUSE can return stale sizes and race
                // those counters, making the bar jump backwards.
                PrivilegeManager.Backend copyBackend = PrivilegeManager.Files.fileBackend(context);
                boolean mpioHandlesCopy = copyBackend == PrivilegeManager.Backend.ROOT
                        || (copyBackend == PrivilegeManager.Backend.SHIZUKU
                            && PrivilegeManager.Native.hasNativeBinary(context));
                DestSizePoller poller = mpioHandlesCopy ? null : newPoller(totalBytes);
                try {
                    if (listener != null) {
                        listener.onFile(new File(ops.get(0).src), new File(ops.get(0).dest));
                    }
                    if (poller != null) poller.watch(new File(ops.get(0).dest), 0L);
                    // One shell process still does the whole batch, but it now
                    // echoes a counter after every item.
                    PrivilegeManager.Files.copyAllPreserving(context, ops,
                            shellProgress(ops, totalFiles, totalBytes, poller), transferControl());
                    batchDone.addAll(opItems);
                    done += opFiles;
                    advanceActiveProgress(done, totalFiles);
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
            checkpointTransfer();
            Object item = entry.getKey();
            if (batchDone.contains(item)) continue;
            if (!(item instanceof File f)) continue;
            File dest = entry.getValue();
            if (dest == null || dest.equals(f)) continue;
            FileUtils.Measure im = info.of(f);
            int itemTotal = im.files;
            long itemBytes = im.bytes;
            boolean itemNeedsElevated = useElevated && (PrivilegeManager.Files.needsElevated(context, f.getAbsolutePath())
                    || PrivilegeManager.Files.needsElevated(context, dest.getAbsolutePath())
                    || PrivilegeManager.Files.needsShellCopy(context, f, dest));
            if (itemNeedsElevated) {
                try {
                    if (listener != null) listener.onFile(f, dest);
                    PrivilegeManager.Files.copyPreserving(context, f.getAbsolutePath(), dest.getAbsolutePath(),
                            f.isDirectory(), true);
                    done += itemTotal;
                    advanceActiveProgress(done, totalFiles);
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
                advanceActiveProgress(done, totalFiles);
                continue;
            }
            if (dest.exists()) {
                RecycleBin.moveToBin(context, dest, "overwrite");
            }
            if (listener != null) listener.onFile(f, dest);
            if (f.isDirectory()) {
                if (useElevated) {
                    try {
                        PrivilegeManager.Files.mkdir(context, dest.getAbsolutePath(), true);
                    } catch (Exception ignored) {
                        //noinspection ResultOfMethodCallIgnored
                        dest.mkdir();
                    }
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    dest.mkdir();
                }
                FileUtils.copyFolder(f, dest, listener);
                PrivilegeManager.Files.preserveTime(context, f.getAbsolutePath(), dest.getAbsolutePath());
            } else {
                FileUtils.copyFile(f, dest, listener);
                PrivilegeManager.Files.preserveTime(context, f.getAbsolutePath(), dest.getAbsolutePath());
            }
            done += itemTotal;
            advanceActiveProgress(done, totalFiles);
        }
        for (Object item : items) {
            if (item instanceof ZipEntryInfo z) {
                File dest = plan.get(z);
                if (dest == null) continue; // skipped by user conflict choice
                extractZipEntry(z, destinationFolder, dest.getName());
                advanceActiveProgress(++done, totalFiles);
            }
        }
        completeActiveProgress(totalFiles, totalBytes);
        List<String> affectedNames = new ArrayList<>();
        for (File destFile : plan.values()) {
            if (destFile != null) affectedNames.add(destFile.getName());
        }
        // Highlight in the pane that actually holds the destination.
        boolean destPane1 = destinationFolder.equals(context.pane1Folder) || (!destinationFolder.equals(context.pane2Folder) && adapter.pane1);
        context.handler.post(() -> {
            clearDirListingCache();
            if (!affectedNames.isEmpty()) {
                context.highlightAndFocusItems(destPane1, affectedNames);
            } else {
                context.loadFolderInPane(destinationFolder, destPane1);
            }
        });
        return true;
    }

    private static long sizeOf(File f) {
        if (f == null) return 0L;
        try {
            return f.isFile() ? f.length() : CopyMoveCoreHelper.copySize(f);
        } catch (Exception e) {
            return 0L;
        }
    }

    private static long bytesOf(List<?> items) {
        long total = 0L;
        for (Object item : items) {
            if (item instanceof File f) total += sizeOf(f);
        }
        return total;
    }

    Map<Object, File> planCopies(List<Object> items, File destinationFolder, boolean useElevated)
            throws IOException {
        return plans.planCopies(items, destinationFolder, useElevated);
    }
    Map<Object, File> planMoves(List<Object> items, File destinationFolder, boolean useElevated)
            throws IOException {
        return plans.planMoves(items, destinationFolder, useElevated);
    }
    Map<Object, File> planTransfers(List<Object> items, File destinationFolder,
                                           boolean useElevated, boolean isMove) throws IOException {
        return plans.planTransfers(items, destinationFolder, useElevated, isMove);
    }
    FileUtils.ConflictStyle conflictStyle() {
        return plans.conflictStyle();
    }

    static UiPrefsPort uiPrefs() {
        return UiPortsPrefs.uiPrefs();
    }

    public boolean copyToZip(List items, File zipFile, String currentPath) throws IOException {
        return zipWrite.copyToZip(items, zipFile, currentPath, !adapter.pane1, false);
    }


    boolean stageItemsIntoZipSession(
            List<?> items,
            File zipFile,
            String currentPath,
            CompressionLevel compressionLevel,
            int updateMode,
            boolean createOnly) throws IOException {
        return zipStaging.stageItemsIntoZipSession(items, zipFile, currentPath, compressionLevel, updateMode, createOnly);
    }

    void stagePlainItemRecursive(
            ArchiveStagingSession session,
            File item,
            String entryPath,
            Set<String> baseFileSet,
            Map<String, Long> existingEntries,
            int updateMode,
            Boolean storeOverride,
            TransferControl control) throws IOException {
        zipStaging.stagePlainItemRecursive(session, item, entryPath, baseFileSet, existingEntries, updateMode, storeOverride, control);
    }

    boolean shouldStageAdd(
            String targetName,
            long sourceModified,
            Map<String, Long> existingEntries,
            int updateMode) {
        return zipStaging.shouldStageAdd(targetName, sourceModified, existingEntries, updateMode);
    }




    boolean copyFromZip(List<Object> items) throws IOException {
        return entryOps.copyFromZip(items);
    }

    public void extractZipEntry(ZipEntryInfo zipEntry, File destinationFolder) throws IOException {
        zipExtract.extractZipEntry(zipEntry, destinationFolder, null);
    }


    public void extractZipEntry(ZipEntryInfo zipEntry, File destinationFolder, String targetName) throws IOException {
        zipExtract.extractZipEntry(zipEntry, destinationFolder, targetName);
    }

    public void deleteZipEntry(ZipEntryInfo... entryToDelete) throws IOException {
        deleteZipEntry(transferControl(), entryToDelete);
    }

    public void deleteZipEntry(TransferControl control, ZipEntryInfo... entryToDelete) throws IOException {
        FileOperationDialogHelper.deleteZipEntry(this, control, entryToDelete);
    }


    public void createArchiveEntry(String rawName, boolean directory) {
        zipWrite.createArchiveEntry(rawName, directory);
    }

    public void extractArchive(File archive) {
        FileOperationDialogHelper.extractArchive(this, archive);
    }

    /** Entry count for the extraction progress bar; 1 when the archive cannot be read cheaply. */
    static int archiveEntryCount(File archive) {
        String lower = archive.getName().toLowerCase(Locale.ROOT);
        try {
            if (lower.endsWith(".zip")) {
                int files = 0;
                for (FileHeader fh : ZipCompat.listHeadersOrEmpty(archive)) {
                    if (!fh.isDirectory()) files++;
                }
                return Math.max(1, files);
            }
            File[] kids = archive.listFiles();
            if (kids != null && kids.length > 0) return kids.length;
        } catch (Exception ignored) {
        }
        return 1;
    }

    /**
     * Total uncompressed size the extraction will write, so the dialog can show
     * a byte bar and a live rate. Falls back to the archive size when the entry
     * table is not readable cheaply (7z/rar/tar), which still gives a usable
     * denominator and a sensible "left" figure.
     */
    static long archiveUncompressedSize(File archive) {
        String lower = archive.getName().toLowerCase(Locale.ROOT);
        try {
            if (lower.endsWith(".zip")) {
                long total = 0L;
                for (FileHeader fh : ZipCompat.listHeadersOrEmpty(archive)) {
                    if (fh.isDirectory()) continue;
                    long size = fh.getUncompressedSize();
                    if (size > 0) total += size;
                }
                if (total > 0) return total;
            }
        } catch (Exception ignored) {
        }
        try {
            return Math.max(0L, archive.length());
        } catch (Exception e) {
            return 0L;
        }
    }

}
