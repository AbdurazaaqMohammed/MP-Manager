package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import io.github.abdurazaaqmohammed.privilege.api.NativeCopyException;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveEntryCreation;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.CompressionLevelLabels;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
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
import java.io.InputStream;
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

public class FileOperationsHelper {

    public static final int UPDATE_MODE_REPLACE_ALL = 0;
    public static final int UPDATE_MODE_UPDATE_AND_REPLACE = 1;
    public static final int UPDATE_MODE_SKIP_ALL = 2;

    final MainActivity context;
    private final DialogUtil dialogUtil;
    final MainFilesArrayAdapter adapter;
    private final io.github.abdurazaaqmohammed.re.api.DexToolsFacade dex;
    /** Folder path -> entry names, so planning checks cost one listing per folder. */
    private final Map<String, String[]> dirListingCache = new HashMap<>();

    private volatile ProgressManager activeProgress;

    private interface IoOperation {
        void run() throws Exception;
    }

    public FileOperationsHelper(MainActivity context, DialogUtil dialogUtil, MainFilesArrayAdapter adapter) {
        this.context = context;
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

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(context.getString(resId));
    }

    public void showDexOptionsDialog(File dexFile, File zipFile, String entryPath, String displayName) {
        dex.showDexOptionsDialog(dexFile, zipFile, entryPath, displayName);
    }

    public void handleZipEntryClick(ZipEntryInfo zipEntry) {
        dex.handleZipEntryClick(zipEntry);
    }

    private void showActiveProgress(String text) {
        showActiveProgress(text, 0);
    }

    /**
     * Opens the dialog immediately as a spinner. The totals are filled in a
     * moment later by {@link #applyMeasure} on the worker thread, because
     * measuring a root-only tree needs a shell round trip and must never run on
     * the UI thread.
     */
    private void showActiveProgress(String text, int operationRes) {
        dismissActiveProgress();
        ProgressManager pm = new ProgressManager(context, true);
        pm.setText(text);
        if (operationRes != 0) pm.setOperation(operationRes);
        if (operationRes == R.string.op_copying
                || operationRes == R.string.op_moving
                || operationRes == R.string.op_extracting) {
            pm.setDualProgress(true);
            pm.setShowItemCounterInTitle(true);
            pm.setIncrementItemsOnFile(true);
        }
        // Copy, move and delete all honour the token, so the dialog offers
        // the pause and cancel buttons.
        pm.setControllable(true);
        activeProgress = pm;
        pm.show();
    }

    /** Pushes measured totals into the live dialog. Safe from any thread. */
    private void applyMeasure(FileUtils.Measure measure) {
        ProgressManager pm = activeProgress;
        if (pm == null || measure == null || measure.files <= 0) return;
        pm.setProgress(0, measure.files);
        pm.setBytes(0L, measure.bytes);
    }

    private void dismissActiveProgress() {
        ProgressManager pm = activeProgress;
        if (pm != null) pm.dismiss();
    }

    private void advanceActiveProgress(int done, int total) {
        ProgressManager pm = activeProgress;
        if (pm != null && total > 0) pm.setItemsAtLeast(Math.min(done, total), total);
    }

    /** Snaps the dialog to 100% right before it closes, so it never stops short. */
    private void completeActiveProgress(int totalFiles, long totalBytes) {
        ProgressManager pm = activeProgress;
        if (pm == null) return;
        if (totalFiles > 0) pm.setProgress(totalFiles, totalFiles);
        if (totalBytes > 0) pm.setBytes(totalBytes, totalBytes);
    }

    private void runWithProgress(String text, IoOperation op) {
        showActiveProgress(text, 0);
        ProgressManager pm = activeProgress;
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                op.run();
            } catch (Exception e) {
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    new ErrorUtil(context).showError(e);
                }
            } finally {
                //activeProgress = null;
                finishActiveProgress();
            }
        });
        if (pm != null) pm.bindFuture(future);
    }

    private void runWithProgress(String text, List<?> items, IoOperation op) {
        runWithProgress(text, items, 0, op);
    }

    /**
     * @param operationRes caption shown above the title ({@code COPY}, {@code MOVE}, …);
     *                     0 leaves it off
     */
    private void runWithProgress(String text, List<?> items, int operationRes, IoOperation op) {
        showActiveProgress(text, operationRes);
        ProgressManager pm = activeProgress;
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                // Measuring happens here, not on the UI thread: an elevated tree
                // needs a shell round trip to count.
                applyMeasure(measureInfo(items).total);
                op.run();
            } catch (Exception e) {
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    new ErrorUtil(context).showError(e);
                }
            } finally {
                //activeProgress = null;
                finishActiveProgress();
            }
        });
        if (pm != null) pm.bindFuture(future);
    }

    /**
     * Closes the dialog once the worker has stopped for good.
     *
     * <p>After a cancel the dialog stays up until the work really stopped, so
     * the user is never told "cancelled" while something is still running.
     */
    private void finishActiveProgress() {
        ProgressManager pm = activeProgress;
        if (pm != null) pm.onFinished();
        dismissActiveProgress();
    }

    private static final int PROGRESS_COUNT_CAP = 20000;

    /** Totals for the whole selection plus each item's own share of them. */
    private static final class MeasureInfo {
        final FileUtils.Measure total;
        final Map<String, FileUtils.Measure> byPath;

        MeasureInfo(FileUtils.Measure total, Map<String, FileUtils.Measure> byPath) {
            this.total = total;
            this.byPath = byPath;
        }

        FileUtils.Measure of(File f) {
            FileUtils.Measure m = f == null ? null : byPath.get(f.getAbsolutePath());
            return m != null ? m : new FileUtils.Measure(1, 0L);
        }
    }

    private volatile List<?> measuredItems;
    private volatile MeasureInfo measuredInfo;

    private FileUtils.Measure measureItems(List<?> items) {
        return measureInfo(items).total;
    }

    /** Cached totals only — never measures, so it is safe on the UI thread. */
    private FileUtils.Measure cachedMeasure(List<?> items) {
        MeasureInfo info = measuredInfo;
        if (info == null) return null;
        if (items != null && items != measuredItems) return null;
        return info.total;
    }

    /**
     * File and byte totals for {@code items}, computed at most once per list
     * instance.
     *
     * <p>A plain walk returns nothing for root-only paths — {@code listFiles()}
     * simply fails — which is why elevated transfers used to show a bar that
     * never moved. When the walk comes back blind and an elevated backend is
     * active, the same numbers are asked for over the shell instead.
     */
    private MeasureInfo measureInfo(List<?> items) {
        if (items != null && items == measuredItems && measuredInfo != null) return measuredInfo;
        MeasureInfo info = computeMeasure(items);
        measuredItems = items;
        measuredInfo = info;
        return info;
    }

    private MeasureInfo computeMeasure(List<?> items) {
        List<File> roots = new ArrayList<>();
        List<String> paths = new ArrayList<>();
        if (items != null) {
            for (Object item : items) {
                if (item instanceof File f) {
                    roots.add(f);
                    paths.add(f.getAbsolutePath());
                }
            }
        }

        Map<String, FileUtils.Measure> byPath = new HashMap<>();
        if (!paths.isEmpty() && PrivilegeManager.Files.fileBackend(context) == PrivilegeManager.Backend.ROOT) {
            FileUtils.MeasureSet nativeTotals = PrivilegeManager.Native.scan(context, paths);
            if (nativeTotals != null) {
                for (int i = 0; i < paths.size(); i++) byPath.put(paths.get(i), nativeTotals.each.get(i));
                return new MeasureInfo(nativeTotals.total, byPath);
            }
        }
        int files = 0;
        long bytes = 0L;
        boolean blind = false;
        for (File root : roots) {
            FileUtils.Measure m = FileUtils.measure(root, PROGRESS_COUNT_CAP);
            byPath.put(root.getAbsolutePath(), m);
            files += m.files;
            bytes += m.bytes;
            if (!root.canRead()) blind = true;
        }
        FileUtils.Measure local = new FileUtils.Measure(Math.max(1, files), bytes);

        if ((blind || local.bytes == 0) && PrivilegeManager.Files.fileOpsOn(context)) {
            FileUtils.MeasureSet elevated = PrivilegeManager.Files.measureSetElevated(context, paths);
            if (elevated != null && elevated.total.files > 0
                    && (elevated.total.files > local.files || elevated.total.bytes > local.bytes)) {
                Map<String, FileUtils.Measure> mapped = new HashMap<>();
                for (int i = 0; i < paths.size(); i++) {
                    FileUtils.Measure m = i < elevated.each.size() ? elevated.each.get(i) : null;
                    mapped.put(paths.get(i), m != null ? m : new FileUtils.Measure(1, 0L));
                }
                return new MeasureInfo(elevated.total, mapped);
            }
        }
        return new MeasureInfo(local, byPath);
    }

    /**
     * Bridges {@link ShellProgress} counters from a single elevated shell process
     * into the dialog. Select the current op by completed files rather than
     * treating every byte update from mpio as an item-completion marker.
     *
     * @param ops    ordered exactly as the shell will run them
     * @param poller optional sampler that fills in the bytes of the item in
     *               flight, between markers
     */
    private ShellProgress.Listener shellProgress(List<CopyOp> ops,
                                                 int totalFiles, long totalBytes,
                                                 DestSizePoller poller) {
        ProgressManager pm = activeProgress;
        if (pm == null) return null;
        // The shell counts from zero for its own ops; anything already handled
        // before the batch (the plain-rename fast path of a move) has to be
        // added on top, or the bar would jump backwards.
        int batchFiles = 0;
        long batchBytes = 0L;
        if (ops != null) {
            for (CopyOp op : ops) {
                batchFiles += Math.max(0, op.files);
                batchBytes += Math.max(0L, op.bytes);
            }
        }
        final int fileOffset = Math.max(0, totalFiles - batchFiles);
        final long byteOffset = Math.max(0L, totalBytes - batchBytes);
        return new ShellProgress.Listener() {
            private int current = -1;

            @Override
            public void onProgress(int filesDone, long bytesDone) {
                onProgress(filesDone, bytesDone, null);
            }

            @Override
            public void onProgress(int filesDone, long bytesDone, String currentItem) {
                if (totalFiles > 0) pm.setProgress(Math.min(fileOffset + filesDone, totalFiles), totalFiles);
                if (totalBytes > 0) pm.setBytes(Math.min(byteOffset + bytesDone, totalBytes), totalBytes);
                if (currentItem != null && !currentItem.isEmpty()) {
                    pm.setFile(new File(currentItem));
                }
                if (ops == null || ops.isEmpty()) return;
                int show = 0;
                long boundary = Math.max(1, ops.get(0).files);
                while (show < ops.size() - 1 && filesDone >= boundary) {
                    show++;
                    boundary += Math.max(1, ops.get(show).files);
                }
                if (show == current) return;
                current = show;
                CopyOp op = ops.get(show);
                pm.setPaths(op.src, op.dest);
                if (currentItem == null || currentItem.isEmpty()) {
                    pm.setFile(new File(op.dest));
                }
                if (poller != null) {
                    long before = 0L;
                    for (int i = 0; i < show; i++) before += Math.max(0L, ops.get(i).bytes);
                    poller.watch(new File(op.dest), before);
                }
            }
        };
    }

    /**
     * Starts a sampler for the item currently being written, so one large file
     * or folder still advances the bar instead of jumping at the end.
     */
    private DestSizePoller newPoller(long totalBytes) {
        if (totalBytes <= 0) return null;
        DestSizePoller poller = new DestSizePoller(absolute -> {
            ProgressManager pm = activeProgress;
            if (pm != null) pm.setBytes(Math.min(absolute, totalBytes), totalBytes);
        });
        poller.start();
        return poller;
    }

    public void copyItemsAsync(List<Object> items) {
        runWithProgress(context.rss.getString(R.string.copying, summarizeItems(items)), items, R.string.op_copying, () -> copyMultiple(items));
    }

    /** Copies the selection into an explicitly chosen folder (same-pane paste). */
    public void copyItemsToFolder(List<Object> items, File destinationFolder) {
        runWithProgress(context.rss.getString(R.string.copying, summarizeItems(items)), items, R.string.op_copying,
                () -> copyToDestination(items, destinationFolder));
    }

    /** Moves the selection into an explicitly chosen folder (same-pane paste). */
    public void moveItemsToFolder(List<Object> items, File destinationFolder) {
        runWithProgress(context.rss.getString(R.string.moving_f, summarizeItems(items)), items, R.string.op_moving,
                () -> moveToDestination(items, destinationFolder));
    }

    public void copyAsync(Object item) {
        if (adapter.isMultiSelectMode() && !adapter.getSelectedFiles().isEmpty()) copyItemsAsync(adapter.getSelectedFiles());
        else copyItemsAsync(Collections.singletonList(item));
    }

    public void moveAsync(Object item) {
        List<Object> items = (adapter.isMultiSelectMode() && !adapter.getSelectedFiles().isEmpty())
                ? adapter.getSelectedFiles() : Collections.singletonList(item);
        runWithProgress(context.rss.getString(R.string.moving_f, summarizeItems(items)), items, R.string.op_moving, () -> move(item));
    }

    public void copy(Object item) throws IOException {
        if (adapter.isMultiSelectMode() && !adapter.getSelectedFiles().isEmpty()) {
            copyMultiple(adapter.getSelectedFiles());
        } else {
            copyMultiple(Collections.singletonList(item));
        }
    }

    public void copyMultiple(List<Object> items) throws IOException {
        if (adapter.isInZip) {
            copyFromZip(items);
        } else {
            copyToDestination(items);
        }
    }

    public void move(Object item) throws IOException {
        if (adapter.isMultiSelectMode() && !adapter.getSelectedFiles().isEmpty()) {
            List<Object> itemsToMove = adapter.getSelectedFiles();
            if (adapter.isInZip) {
                if (!copyFromZip(itemsToMove)) return;
                List<ZipEntryInfo> toDelete = new ArrayList<>();
                for (Object o : itemsToMove) {
                    if (o instanceof ZipEntryInfo ze) toDelete.add(ze);
                }
                if (!toDelete.isEmpty()) deleteZipEntry(toDelete.toArray(new ZipEntryInfo[0]));
                context.handler.post(adapter::clearSelection);
            } else {
                moveToDestination(itemsToMove);
            }
        } else if (adapter.isInZip) {
            if (!copyToDestination(Collections.singletonList(item))) return;
            // Degrades to a copy when the source archive cannot be rewritten
            // (7z/rar/tar): the data is already out, nothing more to do.
            if (ArchiveBrowseUtil.isZipLike(((ZipEntryInfo) item).getZipFile()))
                deleteZipEntry((ZipEntryInfo) item);
            context.handler.post(adapter::clearSelection);
        } else {
            moveToDestination(Collections.singletonList(item));
        }
    }

    public void moveZipEntryWithSigning(Object item, File zipFile, boolean autoSign, SignWrapper sw) {
        List<Object> items = (adapter.isMultiSelectMode() && !adapter.getSelectedFiles().isEmpty())
                ? new ArrayList<>(adapter.getSelectedFiles())
                : (item != null ? Collections.singletonList(item) : Collections.emptyList());
        if (items.isEmpty()) return;

        final boolean deferStage = ArchiveStagingStore.shouldStage(context, zipFile);
        runWithProgress(context.rss.getString(R.string.moving_f, summarizeItems(items)), items, R.string.op_moving, () -> {
            if (!deferStage && zipFile != null && uiPrefs().genBackup()) {
                FileUtils.backupOnce(zipFile);
            }
            if (!copyFromZip(items)) return;
            List<ZipEntryInfo> toDelete = new ArrayList<>();
            for (Object o : items) {
                if (o instanceof ZipEntryInfo) toDelete.add((ZipEntryInfo) o);
            }
            if (!toDelete.isEmpty()) {
                deleteZipEntry(toDelete.toArray(new ZipEntryInfo[0]));
            }
            context.handler.post(adapter::clearSelection);
            if (!deferStage && autoSign && sw != null && zipFile != null) {
                ProgressManager pm = activeProgress;
                try {
                    if (pm != null) {
                        pm.setBytes(0L, 0L);
                        pm.setProgress(0, 100);
                        pm.setText(context.rss.getString(R.string.signing, zipFile.getName()));
                    }
                    sw.signApk(zipFile, pm, 0, 100);
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e)) {
                        throw e instanceof RuntimeException re ? re : new TransferCancelledException();
                    }
                    new ErrorUtil(context).showError(e);
                }
            }
            if (!deferStage && zipFile != null) {
                context.offerOuterUpdate(zipFile, adapter.pane1);
            }
        });
    }

    private static List<String> collectPlanTargets(Map<Object, File> plan, boolean includeSources) {
        List<String> targets = new ArrayList<>();
        for (Map.Entry<Object, File> entry : plan.entrySet()) {
            File destination = entry.getValue();
            if (destination == null) continue;
            if (entry.getKey() instanceof File source
                    && io.github.abdurazaaqmohammed.util.io.RenameUtil.sameFile(source, destination)) continue;
            if (includeSources && entry.getKey() instanceof File src) {
                targets.add(src.getAbsolutePath());
            }
            targets.add(destination.getAbsolutePath());
        }
        return targets;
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

    private boolean moveToDestination(List<Object> items) throws IOException {
        return moveToDestination(items, context.paneFolder(!adapter.pane1));
    }

    private boolean moveToDestination(List<Object> items, File destinationFolder) throws IOException {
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
        final MeasureInfo info = measureInfo(items);
        final int totalFiles = info.total.files;
        final long totalBytes = info.total.bytes;
        final FileUtils.TransferListener listener = transferListener();

        // A move needs the same replace / skip / keep-both choices a copy gets,
        // so plan the destinations up front exactly like copyToRegularFolder does.
        Map<Object, File> plan = planMoves(items, destinationFolder, useElevated);
        if (plan == null) return true;
        if (!DeadManWarningDialog.awaitConfirmFileOp(context,
                DeadManProtectionManager.OperationType.RENAME_OR_MOVE,
                collectPlanTargets(plan, true), useElevated)) {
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
                if (!dest.exists() || copySize(f) != copySize(dest)) {
                    throw new IOException("Move failed, copy mismatch: " + f.getName());
                }
                deleteRecursive(f);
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
            if (dest.isDirectory()) deleteRecursive(dest);
            else //noinspection ResultOfMethodCallIgnored
                dest.delete();
        } catch (Exception ignored) {
        }
    }

    private static long copySize(File f) {
        if (f.isFile()) return f.length();
        long total = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) total += copySize(k);
        return total;
    }

    private static void deleteRecursive(File f) throws IOException {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        if (f.exists() && !f.delete()) throw new IOException("Cannot delete " + f.getName());
    }

    private File getUnusedDest(File destDir, String name, boolean useElevated) {
        File first = FileUtils.getUnusedFile(destDir, name);
        if (!useElevated) return first;
        try {
            if (!dirHasEntry(destDir, name)) return first;
            String base = FilenameUtils.getBaseName(name);
            String ext = FilenameUtils.getExtension(name);
            String unique = FileUtils.getUnusedName(name, conflictStyle(), candidate -> {
                try {
                    return dirHasEntry(destDir, candidate);
                } catch (Exception ignored) {
                    return new java.io.File(destDir, candidate).exists();
                }
            });
            return new File(destDir, unique);
        } catch (Exception ignored) {
        }
        return first;
    }

    /**
     * Existence test inside one folder, backed by a single directory listing.
     * Asking the elevated backend per name costs one shell round trip each, which
     * dominated the runtime of every multi-selection copy.
     */
    private boolean dirHasEntry(File dir, String name) {
        if (dir == null || name == null) return false;
        try {
            if (new File(dir, name).exists()) return true;
        } catch (Exception ignored) {
        }
        // Shell copies of Android/data paths need the same answer as elevated
        // ones: with the file-ops toggle off the shell still does the copy, so
        // an existing directory destination must be detected before cp runs.
        final boolean elevated = PrivilegeManager.Files.fileOpsOn(context)
                || PrivilegeManager.Files.shellCopyOn(context);
        if (!elevated) return false;
        // When the app can list the folder itself, a missing name really is
        // missing: no su/Shizuku round trip needed. Only folders the uid
        // cannot read (/data/data, Android/data on 11+) go to the backend.
        try {
            String[] own = dir.list();
            if (own != null) {
                for (String n : own) if (n.equals(name)) return true;
                return false;
            }
        } catch (Exception ignored) {
        }
        String key = dir.getAbsolutePath();
        String[] names = dirListingCache.get(key);
        if (names == null) {
            try {
                File[] listed = PrivilegeManager.Files.listWithStat(context, key);
                if (listed != null) {
                    names = new String[listed.length];
                    for (int i = 0; i < listed.length; i++) names[i] = listed[i].getName();
                    dirListingCache.put(key, names);
                    for (String n : names) if (n.equals(name)) return true;
                    return false;
                }
            } catch (Exception ignored) {
            }
            return PrivilegeManager.Files.exists(context, new File(dir, name).getAbsolutePath());
        }
        for (String n : names) if (n.equals(name)) return true;
        return false;
    }

    private void clearDirListingCache() {
        dirListingCache.clear();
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

    private boolean copyToDestination(List<Object> items) throws IOException {
        return copyToDestination(items, context.paneFolder(!adapter.pane1));
    }

    private boolean copyToDestination(List<Object> items, File destinationFolder) throws IOException {
        if (destinationFolder instanceof RemoteFile remote) {
            context.getNetwork().transferInto(items, remote, false, transferListener());
            return true;
        }
        if (transferFromSafPane(items, false)) return true;
        RecyclerView.Adapter rvAdapter = ((RecyclerView) context.paneView(!adapter.pane1)).getAdapter();
        if (rvAdapter instanceof FtpFilesArrayAdapter) {
            ((FtpFilesArrayAdapter) rvAdapter).uploadFiles(items);
            return true;
        }
        if (destinationFolder instanceof SafFile) {
            return transferIntoSafPane(items, destinationFolder, false);
        }
        MainFilesArrayAdapter otherPaneAdapter = (MainFilesArrayAdapter) rvAdapter;
        boolean destIsZip = isArchivePaneTarget(otherPaneAdapter, destinationFolder);
        if (destIsZip && !ArchiveBrowseUtil.isZipLike(destinationFolder)) {
            // Browsing a 7z/rar/tar: entries cannot be written back into it.
            feedback(R.string.archive_not_editable);
            return true;
        }
        if (destIsZip) {
            return copyToZip(items, destinationFolder, otherPaneAdapter.currentZipPath);
        } else {
            return copyToRegularFolder(items, destinationFolder);
        }
    }

    /**
     * True when {@code destinationFolder} is the archive the other pane is
     * browsing. A same-pane paste passes an explicit folder while the other
     * pane may still sit inside a zip; that folder is not the zip, so the
     * paste must stay on the regular-folder path instead of being routed
     * into the archive.
     */
    private boolean isArchivePaneTarget(MainFilesArrayAdapter otherPaneAdapter, File destinationFolder) {
        if (otherPaneAdapter == null || !otherPaneAdapter.isInZip) return false;
        File otherPaneFolder = context.paneFolder(!adapter.pane1);
        if (otherPaneFolder == null || destinationFolder == null) return false;
        return io.github.abdurazaaqmohammed.util.io.RenameUtil.sameFile(
                destinationFolder, otherPaneFolder);
    }

    /**
     * Copies (or moves) the selection into a provider-backed pane.
     *
     * <p>The on-disk path cannot be used here: a {@code SafFile} has no
     * readable path, so the bytes go through the provider's own streams via
     * {@link SafFs}. Sources may themselves be provider documents (when the
     * other pane is the provider location), in which case the two providers
     * stream to each other.</p>
     *
     * @return true when the transfer was handled here
     */
    private boolean transferIntoSafPane(List<Object> items, File destinationFolder, boolean move) {
        if (!(destinationFolder instanceof SafFile)) return false;
        final SafFile dest = (SafFile) destinationFolder;
        final boolean destPane1 = !adapter.pane1;
        final MeasureInfo info = measureInfo(items);
        final int totalFiles = info.total.files;
        final FileUtils.TransferListener listener = transferListener();
        int done = 0;
        int skipped = 0;
        for (Object item : items) {
            if (!(item instanceof File) || item instanceof FTPFileWrapper) {
                skipped++;
                continue;
            }
            File f = (File) item;
            try {
                if (f instanceof SafFile) {
                    // Provider -> provider: every byte streams from one
                    // ContentResolver to the other.
                    if (listener != null) listener.onFile(f, new File(dest.getPath(), f.getName()));
                    SafFs.copySafToSaf((SafFile) f, dest, listener);
                } else {
                    if (listener != null) listener.onFile(f, new File(dest.getPath(), f.getName()));
                    if (f.isDirectory()) {
                        // Whole subtrees stream in document by document; the
                        // provider assigns every id, so folders are created
                        // through createDocument on the way down.
                        SafFs.copyFromRecursive(f, dest, listener);
                    } else {
                        SafFs.copyFrom(f, dest, null, listener);
                    }
                }
                if (move) {
                    if (f instanceof SafFile) SafFs.delete((SafFile) f);
                    else FileUtils.deleteTree(f, null);
                }
                FileUtils.Measure im = info.of(f);
                done += im.files;
                advanceActiveProgress(done, totalFiles);
                if (listener != null) listener.onBytes(im.bytes);
            } catch (Exception e) {
                // A cancelled transfer must not be reported as a failure.
                if (TransferCancelledException.isCancellation(e)) throw new TransferCancelledException();
                feedback(Exceptions.briefMessage(e));
            }
        }
        if (skipped > 0) feedback(R.string.saf_transfer_unsupported);
        context.handler.post(() -> context.loadFolderInPane(dest, destPane1, false));
        return true;
    }

    /**
     * Copies (or moves) provider documents out to the other pane. The plain
     * {@code java.io.File} copy machinery cannot read a {@code SafFile} by
     * path, so every byte goes through {@link SafFs} streams; the destination
     * can be a folder on disk, another provider location or an FTP server.
     *
     * @return true when any source was a provider document and the transfer
     *         was handled here
     */
    private boolean transferFromSafPane(List<Object> items, boolean move) throws IOException {
        boolean anySaf = false;
        for (Object item : items) {
            if (item instanceof SafFile) {
                anySaf = true;
                break;
            }
        }
        if (!anySaf) return false;

        File destinationFolder = context.paneFolder(!adapter.pane1);
        RecyclerView.Adapter rvAdapter = ((RecyclerView) context.paneView(!adapter.pane1)).getAdapter();
        final MeasureInfo info = measureInfo(items);
        final int totalFiles = info.total.files;
        final FileUtils.TransferListener listener = transferListener();
        int done = 0;
        int skipped = 0;
        try {
            if (rvAdapter instanceof FtpFilesArrayAdapter) {
                // The FTP uploader reads real files: stage each document into
                // the cache and hand the copies over. The upload reads the
                // staged copy, so a move can delete the source right away.
                List<Object> toUpload = new ArrayList<>();
                for (Object item : items) {
                    if (!(item instanceof SafFile)) {
                        skipped++;
                        continue;
                    }
                    try {
                        toUpload.add(PrivilegeManager.Staging.stageForRead(context, ((SafFile) item).getPath()));
                    } catch (Exception e) {
                        feedback(Exceptions.briefMessage(e));
                    }
                }
                if (toUpload.isEmpty()) return true;
                ((FtpFilesArrayAdapter) rvAdapter).uploadFiles(toUpload);
                if (move) for (Object item : items) {
                    if (item instanceof SafFile) SafFs.delete((SafFile) item);
                }
            } else if (destinationFolder instanceof SafFile) {
                for (Object item : items) {
                    if (!(item instanceof SafFile)) {
                        skipped++;
                        continue;
                    }
                    SafFile s = (SafFile) item;
                    try {
                        if (listener != null) listener.onFile(new File(s.getPath()), new File(destinationFolder.getPath(), s.getName()));
                        SafFs.copySafToSaf(s, (SafFile) destinationFolder, listener);
                        if (move) SafFs.delete(s);
                        FileUtils.Measure im = info.of(s);
                        done += im.files;
                        advanceActiveProgress(done, totalFiles);
                        if (listener != null) listener.onBytes(im.bytes);
                    } catch (Exception e) {
                        // A cancelled transfer must not be reported as a failure.
                        if (TransferCancelledException.isCancellation(e)) throw e;
                        feedback(Exceptions.briefMessage(e));
                    }
                }
            } else {
                if (destinationFolder == null) {
                    feedback(R.string.docs_copy_in_hint);
                    return true;
                }
                // Same replace / skip / keep-both planning as a regular copy;
                // it only consults the destination through the File API.
                Map<Object, File> plan = planTransfers(items, destinationFolder, false, move);
                if (plan == null) return true;
                for (Map.Entry<Object, File> planned : plan.entrySet()) {
                    Object item = planned.getKey();
                    File dest = planned.getValue();
                    if (!(item instanceof SafFile)) continue;
                    SafFile s = (SafFile) item;
                    if (dest == null || dest.equals(s)) continue;
                    try {
                        SafFs.copyToRecursive(s, dest, listener);
                        if (move) SafFs.delete(s);
                        FileUtils.Measure im = info.of(s);
                        done += im.files;
                        advanceActiveProgress(done, totalFiles);
                        if (listener != null) listener.onBytes(im.bytes);
                    } catch (Exception e) {
                        // A cancelled transfer must not be reported as a failure.
                        if (TransferCancelledException.isCancellation(e)) throw e;
                        feedback(Exceptions.briefMessage(e));
                    }
                }
            }
        } finally {
            if (skipped > 0) feedback(R.string.saf_transfer_unsupported);
            File sourcePane = context.paneFolder(adapter.pane1);
            if (move && sourcePane instanceof SafFile) {
                context.handler.post(() -> context.loadFolderInPane(sourcePane, adapter.pane1, false));
            }
            if (destinationFolder instanceof SafFile) {
                context.handler.post(() -> context.loadFolderInPane(destinationFolder, !adapter.pane1, false));
            }
        }
        return true;
    }

    private boolean copyToRegularFolder(List<Object> items, File destinationFolder) throws IOException {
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
                collectPlanTargets(plan, false), useElevated || shellBatch)) {
            return true;
        }

        int done = 0;
        final MeasureInfo info = measureInfo(items);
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

    /** Byte-reporting adapter for the dialog that owns the current transfer. */
    private FileUtils.TransferListener transferListener() {
        ProgressManager pm = activeProgress;
        return pm == null ? null : pm.listener();
    }

    /**
     * The pause / cancel token of the live dialog, or null when there is no
     * dialog. The elevated backends need it to signal the shell they started.
     */
    private TransferControl transferControl() {
        ProgressManager pm = activeProgress;
        return pm == null ? null : pm.control();
    }

    /**
     * Safe point between two items of the plain (non-batch) loops. Without it a
     * cancel or pause is only noticed when the copy helpers happen to run,
     * which is never on a pure-rename path.
     */
    private void checkpointTransfer() throws TransferCancelledException {
        TransferControl control = transferControl();
        if (control != null) control.checkpoint();
    }

    private static long sizeOf(File f) {
        if (f == null) return 0L;
        try {
            return f.isFile() ? f.length() : copySize(f);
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

    /**
     * Works out where every item should land before anything is written, so all
     * name conflicts in a multi-item copy can be shown in one dialog with a
     * choice that applies to all of them.
     *
     * @return source -> destination (null value means "skip"), or null when the
     *         user aborted the whole copy.
     */
    private Map<Object, File> planCopies(List<Object> items, File destinationFolder, boolean useElevated)
            throws IOException {
        return planTransfers(items, destinationFolder, useElevated, false);
    }

    /**
     * Same conflict handling as {@link #planCopies} for moves, so a move offers
     * the identical replace / skip / keep-both choices a copy does.
     */
    private Map<Object, File> planMoves(List<Object> items, File destinationFolder, boolean useElevated)
            throws IOException {
        return planTransfers(items, destinationFolder, useElevated, true);
    }

    private Map<Object, File> planTransfers(List<Object> items, File destinationFolder,
                                           boolean useElevated, boolean isMove) throws IOException {
        int singleTitle = isMove ? R.string.move_conflict_title : R.string.copy_conflict_title;
        int allTitle = isMove ? R.string.move_conflict_title_all : R.string.copy_conflict_title_all;
        Map<Object, File> plan = new LinkedHashMap<>();
        List<CopyConflictDialog.Conflict> conflicts = new ArrayList<>();
        for (Object item : items) {
            if (item instanceof File f) {
                plan.put(f, null);
                File existing = new File(destinationFolder, f.getName());
                if (existsAt(destinationFolder, f, existing, useElevated)) {
                    conflicts.add(describeConflict(f, existing, destinationFolder, useElevated));
                } else {
                    plan.put(f, getUnusedDest(destinationFolder, f.getName(), useElevated));
                }
            } else if (item instanceof ZipEntryInfo z) {
                plan.put(z, null);
                File existing = new File(destinationFolder, z.getName());
                if (candidateExists(destinationFolder, z.getName(), existing, useElevated)) {
                    conflicts.add(describeZipConflict(z, existing, destinationFolder, useElevated));
                } else {
                    plan.put(z, getUnusedDest(destinationFolder, z.getName(), useElevated));
                }
            }
        }
        if (conflicts.isEmpty()) return plan;

        int bulkAction = -1;
        for (int i = 0; i < conflicts.size(); i++) {
            CopyConflictDialog.Conflict c = conflicts.get(i);
            int action;
            if (bulkAction >= 0) {
                action = bulkAction;
            } else {
                dismissActiveProgress();
                List<CopyConflictDialog.Conflict> remaining = conflicts.subList(i, conflicts.size());
                CopyConflictDialog.Decision decision = CopyConflictDialog.askConflict(
                        context, dialogUtil, singleTitle, allTitle, remaining,
                        () -> {
                            showActiveProgress(transferLabel(isMove, summarizeItems(items)),
                                    isMove ? R.string.op_moving : R.string.op_copying);
                            // Cached by the worker before planning; measuring a
                            // root-only tree here would block the UI thread.
                            applyMeasure(cachedMeasure(items));
                        });
                if (decision == null || decision.action == CopyConflictDialog.ACTION_CANCEL) return null;
                action = decision.action;
                if (decision.applyToAll) {
                    bulkAction = action;
                }
            }
            plan.put(c.source, resolveDestination(c, destinationFolder, action, useElevated));
        }
        return plan;
    }

    private String transferLabel(boolean isMove, String items) {
        return isMove ? context.rss.getString(R.string.moving_f, items)
                : context.rss.getString(R.string.copying, items);
    }

    private File resolveDestination(CopyConflictDialog.Conflict c, File destinationFolder,
                                    int action, boolean useElevated) {
        switch (action) {
            case CopyConflictDialog.ACTION_SKIP:
                return null;
            case CopyConflictDialog.ACTION_KEEP_BOTH:
                // Recompute so two conflicts in the same batch cannot both claim
                // the same numbered name.
                return new File(destinationFolder,
                        getDuplicateName(c.sourceName, destinationFolder, useElevated));
            case CopyConflictDialog.ACTION_REPLACE:
            default:
                return new File(destinationFolder, c.sourceName);
        }
    }

    private CopyConflictDialog.Conflict describeConflict(File source, File existing,
                                                         File destinationFolder, boolean useElevated) {
        long sourceSize = -1, sourceTime = 0;
        try {
            sourceSize = source.length();
        } catch (Exception ignored) {
        }
        try {
            sourceTime = source.lastModified();
        } catch (Exception ignored) {
        }
        long existingSize = -1, existingTime = 0;
        try {
            existingSize = existing.length();
        } catch (Exception ignored) {
        }
        try {
            existingTime = existing.lastModified();
        } catch (Exception ignored) {
        }
        return new CopyConflictDialog.Conflict(source, source.getName(), sourceSize, sourceTime,
                existing.getName(), existingSize, existingTime,
                getDuplicateName(source.getName(), destinationFolder, useElevated));
    }

    private CopyConflictDialog.Conflict describeZipConflict(ZipEntryInfo source, File existing,
                                                             File destinationFolder, boolean useElevated) {
        long sourceSize = -1, sourceTime = 0;
        try {
            sourceSize = source.getSize();
        } catch (Exception ignored) {
        }
        try {
            sourceTime = source.getLastModified();
        } catch (Exception ignored) {
        }
        long existingSize = -1, existingTime = 0;
        try {
            existingSize = existing.length();
        } catch (Exception ignored) {
        }
        try {
            existingTime = existing.lastModified();
        } catch (Exception ignored) {
        }
        return new CopyConflictDialog.Conflict(source, source.getName(), sourceSize, sourceTime,
                existing.getName(), existingSize, existingTime,
                getDuplicateName(source.getName(), destinationFolder, useElevated));
    }

    private boolean candidateExists(File destinationFolder, String name, File candidate, boolean useElevated) {
        try {
            if (candidate.exists()) return true;
        } catch (Exception ignored) {
        }
        if (useElevated) {
            try {
                return dirHasEntry(destinationFolder, name);
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    /** True when the natural destination name is already taken (or is the source itself). */
    private boolean existsAt(File destinationFolder, File source, File candidate, boolean useElevated) {
        if (isSameDirectory(source, destinationFolder)) return true;
        return candidateExists(destinationFolder, source.getName(), candidate, useElevated);
    }

    private boolean isSameDirectory(File file, File destinationFolder) {
        File parent = file.getParentFile();
        if (parent == null || destinationFolder == null) return false;
        try {
            return parent.getCanonicalPath().equals(destinationFolder.getCanonicalPath());
        } catch (IOException e) {
            return parent.getAbsolutePath().equals(destinationFolder.getAbsolutePath());
        }
    }

    private String getDuplicateName(String fileName, File destinationFolder) {
        return getDuplicateName(fileName, destinationFolder, PrivilegeManager.Files.fileOpsOn(context));
    }

    private String getDuplicateName(String fileName, File destinationFolder, boolean useElevated) {
        String unique = FileUtils.getUnusedName(fileName, conflictStyle(), candidate -> {
            if (useElevated) {
                try {
                    return dirHasEntry(destinationFolder, candidate);
                } catch (Exception ignored) {
                    // fall through to the plain test
                }
            }
            return new File(destinationFolder, candidate).exists();
        });
        return unique;
    }

    /** Reads the files-settings naming style for duplicate operations. */
    private FileUtils.ConflictStyle conflictStyle() {
        String saved = uiPrefs().conflictNamingStyle();
        if (UiPrefsPort.CONFLICT_NAMING_PAREN.equals(saved)) return FileUtils.ConflictStyle.PAREN;
        if (UiPrefsPort.CONFLICT_NAMING_TIMESTAMP.equals(saved)) return FileUtils.ConflictStyle.TIMESTAMP;
        return FileUtils.ConflictStyle.UNDERSCORE;
    }

    private static UiPrefsPort uiPrefs() {
        return ServiceLocator.get().uiPrefs();
    }

    public boolean copyToZip(List items, File zipFile, String currentPath) throws IOException {
        return copyToZip(items, zipFile, currentPath, !adapter.pane1, false);
    }

    private boolean copyToZip(List items, File zipFile, String currentPath,
                              boolean destinationPane1, boolean createOnly) throws IOException {
        final boolean deferStage = ArchiveStagingStore.shouldStage(context, zipFile);
        final boolean isApk = !deferStage && zipFile.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".apk");
        final AppSettingsPrefsPort settings = ServiceLocator.get().appSettingsPrefs();
        final CountDownLatch latch = new CountDownLatch(1);
        final boolean[] proceed = {false};
        final CompressionLevel[] compressionLevel = new CompressionLevel[1];
        final int[] updateMode = {UPDATE_MODE_REPLACE_ALL};
        final boolean[] autosign = new boolean[1];

        dismissActiveProgress();
        context.handler.post(() -> {
            if (context.isFinishing() || context.isDestroyed()) {
                latch.countDown();
                return;
            }
            LinearLayout ll = (LinearLayout) LayoutInflater.from(context).inflate(R.layout.dialog_add_to_zip, null);
            ll.<TextView>findViewById(R.id.addToZipText).setText(context.rss.getString(R.string.confirm_add_to_zip_f, summarizeItems(items), zipFile.getName()));

            AutoCompleteTextView compressLevelInput = ll.findViewById(R.id.compress_level);
            List<String> compressionLevels = new ArrayList<>();
            for (CompressionLevel cl : CompressionLevel.values()) compressionLevels.add(cl.name());
            List<String> compressionLabels = new ArrayList<>();
            for (String level : compressionLevels) {
                compressionLabels.add(CompressionLevelLabels.label(context, level));
            }
            compressLevelInput.setAdapter(new ArrayAdapter<>(context, R.layout.dropdownitem, compressionLabels));
            String storedCompressLevel = settings.getString("compressLevel", CompressionLevel.NO_COMPRESSION.name());
            int storedCompressIndex = compressionLevels.indexOf(storedCompressLevel);
            compressLevelInput.setText(compressionLabels.get(storedCompressIndex >= 0 ? storedCompressIndex
                    : compressionLevels.indexOf(CompressionLevel.NO_COMPRESSION.name())), false);
            int[] pickedLevel = {compressionLevels.indexOf(storedCompressLevel) >= 0
                    ? compressionLevels.indexOf(storedCompressLevel)
                    : compressionLevels.indexOf(CompressionLevel.NO_COMPRESSION.name())};
            compressLevelInput.setOnItemClickListener((parent2, view1, position2, id1) -> {
                pickedLevel[0] = position2;
                settings.putString("compressLevel", compressionLevels.get(position2));
            });

            AutoCompleteTextView updateModeInput = ll.findViewById(R.id.update_mode);
            List<String> updateModes = new ArrayList<>(Arrays.asList(
                    context.rss.getString(R.string.replace_all),
                    context.rss.getString(R.string.update_and_replace),
                    context.rss.getString(R.string.skip_all)));
            updateModeInput.setText(updateModes.get(0));
            updateModeInput.setAdapter(new ArrayAdapter<>(context, R.layout.dropdownitem, updateModes));
            updateModeInput.setOnItemClickListener((parent2, view1, position2, id1) -> updateMode[0] = position2);

            View signRow = ll.findViewById(R.id.sign_row);
            if (isApk) {
                CheckBox autosignCb = ll.findViewById(R.id.autosign);
                autosignCb.setChecked(autosign[0] = settings.getBoolean("autosign", true));
                autosignCb.setOnCheckedChangeListener((buttonView, isChecked) -> settings.putBoolean("autosign", autosign[0] = isChecked));
                ll.findViewById(R.id.sign_settings).setOnClickListener(context.uiHelper.showSignSettingsDialog());
            } else signRow.setVisibility(View.GONE);

            String add = context.rss.getString(R.string.add);
            AlertDialog dialog = dialogUtil.getDialogBuilder()
                    .setTitle(add)
                    .setView(ll)
                    .setPositiveButton(add, (d, w) -> {
                        // The dropdown shows localized labels; resolve the
                        // token by tracked position instead of parsing the
                        // visible text, which is no longer a valid enum name.
                        String level = (pickedLevel[0] >= 0 && pickedLevel[0] < compressionLevels.size())
                                ? compressionLevels.get(pickedLevel[0])
                                : settings.getString("compressLevel", CompressionLevel.NO_COMPRESSION.name());
                        if (!compressionLevels.contains(level)) {
                            level = CompressionLevel.NO_COMPRESSION.name();
                        }
                        compressionLevel[0] = CompressionLevel.valueOf(level);
                        proceed[0] = true;
                        latch.countDown();
                    })
                    .setNegativeButton(android.R.string.cancel, (d, w) -> latch.countDown())
                    .setOnDismissListener(d -> latch.countDown())
                    .create();
            dialogUtil.styleAlertDialog(dialog);
        });
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
        if (!proceed[0]) return false;

        if (deferStage) {
            return stageItemsIntoZipSession(items, zipFile, currentPath,
                    compressionLevel[0], updateMode[0], createOnly);
        }

        // Authorize before editing so abandoning APK signing cancels creation
        // without leaving an unsigned change in the original archive.
        SignWrapper signer = isApk && autosign[0] ? requireZipSigner() : null;
        try {
            ArchivePasswordPrompt.runWithPassword(context, zipFile, true, this::dismissActiveProgress, password -> {
                // Adding a new encrypted entry does not read old payloads.
                // Verify first; otherwise even a wrong cached password can
                // silently create an entry encrypted under a different key.
                ArchiveBrowseUtil.verifyPassword(zipFile, password);
                showActiveProgress(context.rss.getString(R.string.adding_to, summarizeItems(items), zipFile.getName()));
                ArchiveEntryCreation.Edit edit = working -> {
                    performAddToZip(items, working, currentPath, compressionLevel[0], updateMode[0], password, createOnly);
                    if (signer != null) {
                        ProgressManager pm = activeProgress;
                        if (pm != null) {
                            pm.setBytes(0L, 0L);
                            pm.setProgress(0, 100);
                            pm.setText(context.rss.getString(R.string.signing, zipFile.getName()));
                        }
                        try {
                            signer.signApk(working, pm, 0, 100);
                        } catch (Exception e) {
                            if (TransferCancelledException.isCancellation(e)) {
                                throw e instanceof RuntimeException re ? re : new TransferCancelledException();
                            }
                            throw new IOException("Could not sign " + zipFile.getName(), e);
                        }
                    }
                };
                if (createOnly) {
                    ArchiveEntryCreation.commit(zipFile, uiPrefs().genBackup(), transferControl(),
                            FileUtils::backupCopy, edit);
                } else edit.run(zipFile);
                ArchiveBrowseUtil.invalidateCache(zipFile);
                ArchiveBrowseUtil.putCachedPassword(zipFile, password);
            });
        } finally {
            finishActiveProgress();
        }
        context.handler.post(() -> {
            context.loadZipFolderInPane(zipFile, currentPath == null ? "" : currentPath, destinationPane1, false);
            context.offerOuterUpdate(zipFile, destinationPane1);
        });
        return true;
    }

    private boolean stageItemsIntoZipSession(
            List<?> items,
            File zipFile,
            String currentPath,
            CompressionLevel compressionLevel,
            int updateMode,
            boolean createOnly) throws IOException {
        MainActivity.ArchiveParent parent = context.archiveParentOf(zipFile.getAbsolutePath());
        ArchiveStagingSession session = ArchiveStagingStore.getOrCreateSession(
                context.getCacheDir(),
                zipFile,
                parent != null && parent.outerZip() != null ? parent.outerZip().getAbsolutePath() : null,
                parent != null ? parent.entryPath() : null);

        List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                zipFile, ArchiveBrowseUtil.getCachedPassword(zipFile));
        List<ArchiveBrowseUtil.RawEntry> overlay = ArchiveStagingStore.applyOverlay(session, baseEntries);
        Map<String, Long> existingEntries = new LinkedHashMap<>();
        Set<String> baseFileSet = new HashSet<>();
        for (ArchiveBrowseUtil.RawEntry re : baseEntries) {
            if (!re.isDirectory()) {
                baseFileSet.add(ArchiveStagingSession.normalizePath(re.path(), false));
            }
        }
        for (ArchiveBrowseUtil.RawEntry re : overlay) {
            existingEntries.put(normalizeEntryPath(re.path()), re.lastModified());
        }

        String targetDir = TextUtils.isEmpty(currentPath) ? ""
                : currentPath.replace('\\', '/').replaceAll("/+$", "") + "/";
        Boolean storeOverride = compressionLevel == CompressionLevel.NO_COMPRESSION
                ? Boolean.TRUE : Boolean.FALSE;

        if (items == null || items.isEmpty()) return true;

        File tempFileDir = null;
        try {
            showActiveProgress(context.rss.getString(R.string.adding_to, summarizeItems(items), zipFile.getName()));
            TransferControl control = transferControl();
            if (items.get(0) instanceof File) {
                for (Object itemObj : items) {
                    if (control != null) control.checkpoint();
                    File f = (File) itemObj;
                    String entryName = targetDir.isEmpty() ? f.getName() : targetDir + f.getName();
                    if (createOnly && f.isDirectory()) {
                        session.stageMkdir(entryName + "/");
                        continue;
                    }
                    stagePlainItemRecursive(session, f, entryName, baseFileSet, existingEntries,
                            updateMode, storeOverride, control);
                }
            } else {
                tempFileDir = new File(context.getCacheDir(), "stage_zip_copy_" + UUID.randomUUID());
                //noinspection ResultOfMethodCallIgnored
                tempFileDir.mkdirs();
                int counter = 0;
                Map<String, List<ArchiveBrowseUtil.RawEntry>> rawByArchive = new HashMap<>();
                for (Object itemObj : items) {
                    if (control != null) control.checkpoint();
                    ZipEntryInfo zipEntry = (ZipEntryInfo) itemObj;
                    File srcArchive = zipEntry.getZipFile();
                    String fullPath = zipEntry.getFullPath();
                    if (srcArchive == null || fullPath == null || "..".equals(zipEntry.getName())) continue;
                    String archiveKey = srcArchive.getAbsolutePath();
                    List<ArchiveBrowseUtil.RawEntry> baseSrc = rawByArchive.get(archiveKey);
                    if (baseSrc == null) {
                        baseSrc = ArchiveBrowseUtil.listEntries(srcArchive, ArchiveBrowseUtil.getCachedPassword(srcArchive));
                        rawByArchive.put(archiveKey, baseSrc);
                    }
                    ArchiveStagingSession srcSession = ArchiveStagingStore.getSession(srcArchive);
                    List<ArchiveBrowseUtil.RawEntry> sourceEntries = srcSession != null
                            ? ArchiveStagingStore.applyOverlay(srcSession, baseSrc) : baseSrc;

                    String dirPath = normalizeEntryPath(fullPath);
                    boolean isDir = zipEntry.isDirectory()
                            || fullPath.endsWith("/")
                            || hasRawDescendant(sourceEntries, dirPath);
                    if (isDir) {
                        if (dirPath.isEmpty()) continue;
                        String dirEntryName = targetDir + zipEntry.getName();
                        Map<String, File> batchTargets = new LinkedHashMap<>();
                        Map<File, String> stagedToEntry = new LinkedHashMap<>();
                        List<Object[]> directCopies = new ArrayList<>();
                        boolean anyChild = false;
                        for (ArchiveBrowseUtil.RawEntry child : sourceEntries) {
                            String childNorm = normalizeEntryPath(child.path());
                            if (!childNorm.startsWith(dirPath + "/")) continue;
                            anyChild = true;
                            String rel = childNorm.substring(dirPath.length() + 1);
                            String destEntry = dirEntryName + "/" + rel;
                            if (child.isDirectory()) {
                                if (!hasRawDescendant(sourceEntries, childNorm)) {
                                    session.stageMkdir(destEntry + "/");
                                }
                                continue;
                            }
                            if (!shouldStageAdd(destEntry, child.lastModified(), existingEntries, updateMode)) {
                                continue;
                            }
                            ArchiveStagingSession.ResolvedEntry resolved = srcSession != null
                                    ? ArchiveStagingStore.resolveEntry(srcSession, baseSrc, child.path()) : null;
                            if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                                directCopies.add(new Object[]{resolved.stagedPayloadFile(), destEntry});
                            } else {
                                String basePath = resolved != null && resolved.originBasePath() != null
                                        ? resolved.originBasePath() : child.path();
                                File tmp = new File(tempFileDir, "entry_" + (counter++));
                                batchTargets.put(basePath, tmp);
                                stagedToEntry.put(tmp, destEntry);
                            }
                        }
                        if (!anyChild) {
                            session.stageMkdir(dirEntryName + "/");
                        } else {
                            if (!batchTargets.isEmpty()) {
                                ArchivePasswordPrompt.extractEntries(context, srcArchive, batchTargets, transferListener());
                                for (Map.Entry<File, String> e : stagedToEntry.entrySet()) {
                                    if (control != null) control.checkpoint();
                                    String dest = e.getValue();
                                    session.stageUpsertFile(dest, e.getKey(),
                                            baseFileSet.contains(ArchiveStagingSession.normalizePath(dest, false)),
                                            storeOverride);
                                    existingEntries.put(dest, e.getKey().lastModified());
                                }
                            }
                            for (Object[] dc : directCopies) {
                                if (control != null) control.checkpoint();
                                File payload = (File) dc[0];
                                String dest = (String) dc[1];
                                session.stageUpsertFile(dest, payload,
                                        baseFileSet.contains(ArchiveStagingSession.normalizePath(dest, false)),
                                        storeOverride);
                                existingEntries.put(dest, payload.lastModified());
                            }
                        }
                    } else {
                        String entryName = targetDir + zipEntry.getName();
                        long srcMtime = zipEntry.getLastModified();
                        for (ArchiveBrowseUtil.RawEntry re : sourceEntries) {
                            if (normalizeEntryPath(re.path()).equals(dirPath)) {
                                srcMtime = re.lastModified();
                                break;
                            }
                        }
                        if (!shouldStageAdd(entryName, srcMtime, existingEntries, updateMode)) continue;
                        ArchiveStagingSession.ResolvedEntry resolved = srcSession != null
                                ? ArchiveStagingStore.resolveEntry(srcSession, baseSrc, fullPath) : null;
                        if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                            session.stageUpsertFile(entryName, resolved.stagedPayloadFile(),
                                    baseFileSet.contains(ArchiveStagingSession.normalizePath(entryName, false)),
                                    storeOverride);
                        } else {
                            String basePath = resolved != null && resolved.originBasePath() != null
                                    ? resolved.originBasePath() : fullPath;
                            File tmp = new File(tempFileDir, "entry_" + (counter++));
                            ArchivePasswordPrompt.extractEntry(context, srcArchive, basePath, tmp);
                            session.stageUpsertFile(entryName, tmp,
                                    baseFileSet.contains(ArchiveStagingSession.normalizePath(entryName, false)),
                                    storeOverride);
                        }
                        existingEntries.put(entryName, srcMtime);
                    }
                }
            }
        } finally {
            finishActiveProgress();
            if (tempFileDir != null) Util.deleteDir(tempFileDir);
        }

        final int pending = session.pendingCount();
        context.handler.post(() -> {
            context.refreshPanesViewingArchive(zipFile);
            if (pending > 0) {
                feedback(context.getString(R.string.archive_staged_notice, pending));
            }
        });
        return true;
    }

    private void stagePlainItemRecursive(
            ArchiveStagingSession session,
            File item,
            String entryPath,
            Set<String> baseFileSet,
            Map<String, Long> existingEntries,
            int updateMode,
            Boolean storeOverride,
            TransferControl control) throws IOException {
        if (control != null) control.checkpoint();
        if (item.isDirectory()) {
            File[] children = item.listFiles();
            if (children == null || children.length == 0) {
                session.stageMkdir(entryPath + "/");
                return;
            }
            for (File child : children) {
                stagePlainItemRecursive(session, child, entryPath + "/" + child.getName(),
                        baseFileSet, existingEntries, updateMode, storeOverride, control);
            }
            return;
        }
        if (!shouldStageAdd(entryPath, item.lastModified(), existingEntries, updateMode)) return;
        session.stageUpsertFile(
                entryPath,
                item,
                baseFileSet.contains(ArchiveStagingSession.normalizePath(entryPath, false)),
                storeOverride);
        existingEntries.put(entryPath, item.lastModified());
    }

    private boolean shouldStageAdd(
            String targetName,
            long sourceModified,
            Map<String, Long> existingEntries,
            int updateMode) {
        Long existingTime = null;
        for (Map.Entry<String, Long> e : existingEntries.entrySet()) {
            if (e.getKey().equals(targetName) || e.getKey().startsWith(targetName + "/")) {
                existingTime = e.getValue();
                break;
            }
        }
        if (updateMode == UPDATE_MODE_SKIP_ALL) return existingTime == null;
        if (updateMode == UPDATE_MODE_UPDATE_AND_REPLACE) {
            return existingTime == null || sourceModified > existingTime;
        }
        return true;
    }

    private SignWrapper requireZipSigner() throws IOException {
        SignWrapper[] signer = new SignWrapper[1];
        CountDownLatch ready = new CountDownLatch(1);
        context.handler.post(() -> {
            if (context.isFinishing() || context.isDestroyed()) {
                ready.countDown();
                return;
            }
            SignWrapper.requireAuth(context, sw -> {
                signer[0] = sw;
                ready.countDown();
            }, ready::countDown);
        });
        try {
            ready.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransferCancelledException();
        }
        if (signer[0] == null) throw new TransferCancelledException();
        return signer[0];
    }

    private void performAddToZip(List items, File zipFile, String currentPath, CompressionLevel compressionLevel,
                                  int updateMode, char[] destPassword, boolean createOnly) throws IOException {
        ZipParameters zipParameters = new ZipParameters();
        zipParameters.setCompressionLevel(compressionLevel);
        if (compressionLevel == CompressionLevel.NO_COMPRESSION)
            zipParameters.setCompressionMethod(CompressionMethod.STORE);

        String targetDir = TextUtils.isEmpty(currentPath) ? ""
                : currentPath.replace('\\', '/').replaceAll("/+$", "") + "/";

        File bak = new File(zipFile.getParent(), zipFile.getName() + ".bak");
        if (!createOnly && uiPrefs().genBackup() && !bak.exists()) FileUtils.backupCopy(zipFile, bak);
        File tempFileDir = null;
        // Lets the dialog pause and stop the work while the archive is written.
        ZipTransferControl zipControl = null;
        // Charset applied so existing entry names decode exactly like the
        // names the user saw while browsing (legacy Chinese zips).
        try (ZipFile sourceZip = ZipCompat.openZip(zipFile, destPassword)) {
            if (destPassword != null && destPassword.length > 0) {
                if (sourceZip.isEncrypted()) {
                    zipParameters.setEncryptFiles(true);
                    zipParameters.setEncryptionMethod(EncryptionMethod.AES);
                }
            }
            zipControl = ZipTransferControl.attach(sourceZip, transferControl());
            // Existing entries are keyed by the names the browser showed
            // (per-entry charset decode), so update/replace logic matches what
            // the user sees. Removals are translated back to zip4j's spelling
            // through the local-header offset, which also works for archives
            // where one charset cannot decode every entry (mixed legacy GBK +
            // UTF-8-flagged names).
            Map<String, Long> existingEntries = new LinkedHashMap<>();
            Map<String, String> ourKeyByName = new LinkedHashMap<>();
            for (FileHeader fh : ZipCompat.listHeaders(zipFile)) {
                String name = fh.getFileName().replace('\\', '/');
                existingEntries.put(name, fh.getLastModifiedTime());
                ourKeyByName.put(name, ZipCompat.offsetKey(fh.getDiskNumberStart(), fh.getOffsetLocalHeader()));
            }
            if (createOnly) {
                for (Object item : items) {
                    ArchiveEntryCreation.addStagedEntry(sourceZip, (File) item, currentPath,
                            zipParameters, existingEntries.keySet());
                }
                return;
            }
            Map<String, String> zip4jNameByKey = new LinkedHashMap<>();
            for (FileHeader fh : sourceZip.getFileHeaders()) {
                zip4jNameByKey.put(ZipCompat.offsetKey(fh.getDiskNumberStart(), fh.getOffsetLocalHeader()),
                        fh.getFileName());
            }
            Set<String> toRemove = new LinkedHashSet<>();
            // {file, entryName}; a null entryName marks a directory added under targetDir keeping its own name
            List<Object[]> namedAdds = new ArrayList<>();
            List<File> plainFilesToAdd = new ArrayList<>();
            List<String> emptyFolders = new ArrayList<>();

            if (items.get(0) instanceof File) {
                for (Object itemObj : items) {
                    File f = (File) itemObj;
                    String entryName = targetDir.isEmpty() ? f.getName() : targetDir + f.getName();
                    if (!shouldAdd(entryName, f.lastModified(), existingEntries, updateMode, toRemove)) continue;
                    if (f.isDirectory()) namedAdds.add(new Object[] {f, null});
                    else if (targetDir.isEmpty()) plainFilesToAdd.add(f);
                    else namedAdds.add(new Object[] {f, entryName});
                }
            } else {
                tempFileDir = new File(context.getCacheDir(), UUID.randomUUID().toString());
                tempFileDir.mkdirs();
                int counter = 0;
                Map<String, List<ArchiveBrowseUtil.RawEntry>> entriesByArchive = new HashMap<>();
                for (Object itemObj : items) {
                    ZipEntryInfo zipEntry = (ZipEntryInfo) itemObj;
                    File srcArchive = zipEntry.getZipFile();
                    String fullPath = zipEntry.getFullPath();
                    if (srcArchive == null || fullPath == null || "..".equals(zipEntry.getName())) continue;
                    String archiveKey = srcArchive.getAbsolutePath();
                    List<ArchiveBrowseUtil.RawEntry> sourceEntries = entriesByArchive.get(archiveKey);
                    if (sourceEntries == null) {
                        sourceEntries = ArchiveBrowseUtil.listEntries(srcArchive);
                        entriesByArchive.put(archiveKey, sourceEntries);
                    }
                    String dirPath = normalizeEntryPath(fullPath);
                    boolean isDir = zipEntry.isDirectory()
                            || fullPath.endsWith("/")
                            || hasRawDescendant(sourceEntries, dirPath);
                    if (isDir) {
                        if (dirPath.isEmpty()) continue;
                        String dirEntryName = targetDir + zipEntry.getName();
                        Map<String, File> batchTargets = new LinkedHashMap<>();
                        List<Object[]> pendingBatchAdds = new ArrayList<>();
                        for (ArchiveBrowseUtil.RawEntry child : sourceEntries) {
                            if (child.isDirectory()) continue;
                            String childName = normalizeEntryPath(child.path());
                            if (!childName.startsWith(dirPath + "/")) continue;
                            String entryName = dirEntryName + "/" + childName.substring(dirPath.length() + 1);
                            if (!shouldAdd(entryName, child.lastModified(), existingEntries, updateMode, toRemove))
                                continue;
                            File staged = new File(tempFileDir, "entry_" + (counter++));
                            batchTargets.put(child.path(), staged);
                            pendingBatchAdds.add(new Object[]{staged, entryName});
                        }
                        if (batchTargets.isEmpty()) {
                            emptyFolders.add(dirEntryName);
                        } else {
                            ArchivePasswordPrompt.extractEntries(context, srcArchive, batchTargets, transferListener());
                            namedAdds.addAll(pendingBatchAdds);
                        }
                    } else {
                        long srcMtime = zipEntry.getLastModified();
                        for (ArchiveBrowseUtil.RawEntry re : sourceEntries) {
                            if (normalizeEntryPath(re.path()).equals(dirPath)) {
                                srcMtime = re.lastModified();
                                break;
                            }
                        }
                        String entryName = targetDir + zipEntry.getName();
                        if (!shouldAdd(entryName, srcMtime, existingEntries, updateMode, toRemove)) continue;
                        File staged = new File(tempFileDir, "entry_" + (counter++));
                        ArchivePasswordPrompt.extractEntry(context, srcArchive, fullPath, staged);
                        namedAdds.add(new Object[]{staged, entryName});
                    }
                }
            }
            if (!toRemove.isEmpty()) {
                List<String> translatedRemove = new ArrayList<>(toRemove.size());
                for (String name : toRemove) {
                    String key = ourKeyByName.get(name);
                    String zip4jName = key == null ? name
                            : zip4jNameByKey.getOrDefault(key, name);
                    translatedRemove.add(zip4jName);
                }
                sourceZip.removeFiles(translatedRemove);
            }

            if (!plainFilesToAdd.isEmpty()) sourceZip.addFiles(plainFilesToAdd, zipParameters);
            for (Object[] add : namedAdds) {
                // The checkpoint sits between entries, so a pause stops the
                // work here and a cancel unwinds it before the next entry.
                TransferControl control = transferControl();
                if (control != null) control.checkpoint();
                File f = (File) add[0];
                ZipParameters params = new ZipParameters(zipParameters);
                if (add[1] == null) {
                    if (!targetDir.isEmpty())
                        params.setRootFolderNameInZip(targetDir.substring(0, targetDir.length() - 1));
                    sourceZip.addFolder(f, params);
                } else {
                    params.setFileNameInZip((String) add[1]);
                    sourceZip.addFile(f, params);
                }
            }
            addEmptyFolders(tempFileDir != null ? tempFileDir : context.getCacheDir(), sourceZip, emptyFolders);
        } finally {
            if (zipControl != null) zipControl.detach();
            if (tempFileDir != null) Util.deleteDir(tempFileDir);
        }
    }

    /** True when at least one stored entry lives under {@code dirPath + "/"}. */
    private static boolean hasRawDescendant(List<ArchiveBrowseUtil.RawEntry> entries, String dirPath) {
        if (dirPath.isEmpty()) return false;
        for (ArchiveBrowseUtil.RawEntry re : entries) {
            if (re.isDirectory()) continue;
            if (normalizeEntryPath(re.path()).startsWith(dirPath + "/")) return true;
        }
        return false;
    }

    private static String normalizeEntryPath(String entryPath) {
        if (entryPath == null) return "";
        String name = entryPath.replace('\\', '/');
        while (name.endsWith("/")) name = name.substring(0, name.length() - 1);
        return name;
    }

    /** Keeps genuinely empty folders copied out of an archive visible in the target. */
    private static void addEmptyFolders(File tempDir, ZipFile zip, List<String> folderPaths) {
        if (folderPaths.isEmpty() || tempDir == null) return;
        int n = 0;
        for (String path : folderPaths) {
            String clean = normalizeEntryPath(path);
            if (clean.isEmpty()) continue;
            int cut = clean.lastIndexOf('/');
            String leaf = cut >= 0 ? clean.substring(cut + 1) : clean;
            if (leaf.isEmpty()) continue;
            try {
                // zip4j can only add a directory it can see on disk, so a scratch
                // one is created with the wanted leaf name under its wanted parent.
                File container = new File(tempDir, "empty_" + (n++));
                if (!container.mkdirs()) continue;
                File scratch = new File(container, leaf);
                if (!scratch.mkdirs()) continue;
                ZipParameters params = new ZipParameters();
                if (cut > 0) params.setRootFolderNameInZip(clean.substring(0, cut));
                zip.addFolder(scratch, params);
            } catch (Exception ignored) {
            }
        }
    }

    private boolean shouldAdd(String targetName, long sourceModified, Map<String, Long> existingEntries, int updateMode, Set<String> toRemove) {
        Long existingTime = null;
        for (Map.Entry<String, Long> e : existingEntries.entrySet()) {
            if (e.getKey().equals(targetName) || e.getKey().startsWith(targetName + "/")) {
                existingTime = e.getValue();
                break;
            }
        }
        switch (updateMode) {
            case UPDATE_MODE_SKIP_ALL:
                return existingTime == null;
            case UPDATE_MODE_UPDATE_AND_REPLACE:
                if (existingTime != null && sourceModified <= existingTime) return false;
                markExistingForRemoval(existingEntries.keySet(), targetName, toRemove);
                return true;
            default:
                markExistingForRemoval(existingEntries.keySet(), targetName, toRemove);
                return true;
        }
    }

    private void markExistingForRemoval(Set<String> existingNames, String targetName, Set<String> toRemove) {
        for (String name : existingNames)
            if (name.equals(targetName) || name.startsWith(targetName + "/")) toRemove.add(name);
    }

    private String summarizeItems(List<?> items) {
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(items.size(), 3);
        for (int i = 0; i < limit; i++) {
            Object o = items.get(i);
            sb.append(o instanceof File ? ((File) o).getName() : ((ZipEntryInfo) o).getName());
            if (i < limit - 1) sb.append(", ");
        }
        if (items.size() > limit) sb.append(" ").append(context.rss.getString(R.string.plus_n_more, items.size() - limit));
        return sb.toString();
    }

    private boolean copyFromZip(List<Object> items) throws IOException {
        File destinationFolder = context.paneFolder(!adapter.pane1);
        if (destinationFolder instanceof RemoteFile) {
            feedback(R.string.network_extract_first);
            // Move callers delete archive sources only when this returns true.
            return false;
        }
        RecyclerView.Adapter destAdapter = ((RecyclerView) context
                .paneView(!adapter.pane1)).getAdapter();
        if (SafFs.isSaf(destinationFolder)) {
            // Entries have to be extracted before they can be streamed into a
            // provider folder, which this path does not do yet.
            feedback(R.string.saf_transfer_unsupported);
            return true;
        }
        if (!(destAdapter instanceof MainFilesArrayAdapter)) {
            feedback(R.string.saf_transfer_unsupported);
            return true;
        }
        MainFilesArrayAdapter otherPaneAdapter = (MainFilesArrayAdapter) destAdapter;
        boolean destIsZip = otherPaneAdapter != null && otherPaneAdapter.isInZip;
        if (destIsZip && !ArchiveBrowseUtil.isZipLike(destinationFolder)) {
            // Browsing a 7z/rar/tar: entries cannot be written back into it.
            feedback(R.string.archive_not_editable);
            return true;
        }
        if (destIsZip) {
            return copyToZip(items, destinationFolder, otherPaneAdapter.currentZipPath);
        } else {
            return copyToRegularFolder(items, destinationFolder);
        }
    }

    public void extractZipEntry(ZipEntryInfo zipEntry, File destinationFolder) throws IOException {
        extractZipEntry(zipEntry, destinationFolder, null);
    }

    public void extractZipEntry(ZipEntryInfo zipEntry, File destinationFolder, String targetName) throws IOException {
        String zipEntryPath = zipEntry.getFullPath();
        if (zipEntryPath == null) return;
        File zipFile = zipEntry.getZipFile();
        String entryName = (targetName != null && !targetName.isEmpty()) ? targetName : zipEntry.getName();
        // Entries are written under the display name only, so a file inside
        // "docs/" does not land in destination/docs/.
        if (zipEntry.isDirectory()) {
            String prefix = zipEntryPath.endsWith("/") ? zipEntryPath : zipEntryPath + "/";
            ArchiveStagingSession srcSession = ArchiveStagingStore.getSession(zipFile);
            if (srcSession != null && !srcSession.isEmpty()) {
                List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                        zipFile, ArchiveBrowseUtil.getCachedPassword(zipFile));
                List<ArchiveBrowseUtil.RawEntry> overlay = ArchiveStagingStore.applyOverlay(srcSession, baseEntries);
                Map<String, File> extractTargets = new LinkedHashMap<>();
                Map<File, File> stagedCopies = new LinkedHashMap<>();
                List<File> emptyFoldersToCreate = new ArrayList<>();
                for (ArchiveBrowseUtil.RawEntry re : overlay) {
                    String name = re.path();
                    if (!name.startsWith(prefix)) continue;
                    String rel = name.substring(prefix.length());
                    if (rel.isEmpty()) continue;
                    if (re.isDirectory()) {
                        if (!hasRawDescendant(overlay, normalizeEntryPath(name))) {
                            emptyFoldersToCreate.add(new File(destinationFolder, entryName + "/" + rel));
                        }
                        continue;
                    }
                    File target = new File(destinationFolder, entryName + "/" + rel);
                    ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(srcSession, baseEntries, name);
                    if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                        stagedCopies.put(resolved.stagedPayloadFile(), target);
                    } else {
                        String origin = resolved != null && resolved.originBasePath() != null
                                ? resolved.originBasePath() : name;
                        extractTargets.put(origin, target);
                    }
                }
                if (extractTargets.isEmpty() && stagedCopies.isEmpty()) {
                    //noinspection ResultOfMethodCallIgnored
                    new File(destinationFolder, entryName).mkdirs();
                    for (File d : emptyFoldersToCreate) //noinspection ResultOfMethodCallIgnored
                        d.mkdirs();
                    return;
                }
                if (!extractTargets.isEmpty()) {
                    ArchivePasswordPrompt.runWithPassword(context, zipFile, true, null, pw -> {
                        for (File target : extractTargets.values()) {
                            if (target.exists()) RecycleBin.moveToBin(context, target, "overwrite");
                        }
                        ArchiveBrowseUtil.extractEntries(zipFile, extractTargets, pw, transferListener());
                    });
                }
                for (Map.Entry<File, File> sc : stagedCopies.entrySet()) {
                    File target = sc.getValue();
                    if (target.getParentFile() != null) //noinspection ResultOfMethodCallIgnored
                        target.getParentFile().mkdirs();
                    if (target.exists()) RecycleBin.moveToBin(context, target, "overwrite");
                    FileUtils.copyFile(sc.getKey(), target);
                }
                for (File d : emptyFoldersToCreate) //noinspection ResultOfMethodCallIgnored
                    d.mkdirs();
                return;
            }
            Map<String, File> targets = new LinkedHashMap<>();
            for (ArchiveBrowseUtil.RawEntry re : ArchiveBrowseUtil.listEntries(zipFile)) {
                String name = re.path();
                if (!name.startsWith(prefix) || re.isDirectory()) continue;
                File target = new File(destinationFolder, entryName + "/" + name.substring(prefix.length()));
                targets.put(name, target);
            }
            if (targets.isEmpty()) {
                //noinspection ResultOfMethodCallIgnored
                new File(destinationFolder, entryName).mkdirs();
                return;
            }
            ArchivePasswordPrompt.runWithPassword(context, zipFile, true, null, pw -> {
                for (File target : targets.values()) {
                    if (target.exists()) {
                        RecycleBin.moveToBin(context, target, "overwrite");
                    }
                }
                ArchiveBrowseUtil.extractEntries(zipFile, targets, pw, transferListener());
            });
        } else {
            File target = new File(destinationFolder, entryName);
            ArchiveStagingSession srcSession = ArchiveStagingStore.getSession(zipFile);
            if (srcSession != null && !srcSession.isEmpty()) {
                List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                        zipFile, ArchiveBrowseUtil.getCachedPassword(zipFile));
                ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(srcSession, baseEntries, zipEntryPath);
                if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                    if (target.exists()) {
                        RecycleBin.moveToBin(context, target, "overwrite");
                    }
                    FileUtils.copyFile(resolved.stagedPayloadFile(), target);
                    return;
                }
                String origin = resolved != null && resolved.originBasePath() != null
                        ? resolved.originBasePath() : zipEntryPath;
                ArchivePasswordPrompt.runWithPassword(context, zipFile, true, null, pw -> {
                    if (target.exists()) {
                        RecycleBin.moveToBin(context, target, "overwrite");
                    }
                    ArchiveBrowseUtil.extractEntry(zipFile, origin, target, pw);
                });
                return;
            }
            ArchivePasswordPrompt.runWithPassword(context, zipFile, true, null, pw -> {
                if (target.exists()) {
                    RecycleBin.moveToBin(context, target, "overwrite");
                }
                ArchiveBrowseUtil.extractEntry(zipFile, zipEntryPath, target, pw);
            });
        }
    }

    public void deleteZipEntry(ZipEntryInfo... entryToDelete) throws IOException {
        deleteZipEntry(transferControl(), entryToDelete);
    }

    /**
     * Confirmation, prompt and progress dialogs for archive entry delete and extract.
     */
    public void deleteZipEntry(TransferControl control, ZipEntryInfo... entryToDelete) throws IOException {
        if (entryToDelete == null || entryToDelete.length == 0) return;
        File f = entryToDelete[0].getZipFile();
        if (!ArchiveBrowseUtil.isZipLike(f))
            throw new IOException("Entries can only be deleted inside zip archives");
        if (ArchiveStagingStore.shouldStage(context, f)) {
            MainActivity.ArchiveParent outer = context.archiveParentOf(f.getAbsolutePath());
            ArchiveStagingSession session = ArchiveStagingStore.getOrCreateSession(
                    context.getCacheDir(),
                    f,
                    outer != null && outer.outerZip() != null ? outer.outerZip().getAbsolutePath() : null,
                    outer != null ? outer.entryPath() : null);
            for (ZipEntryInfo info : entryToDelete) {
                if (control != null) control.checkpoint();
                if (info == null || info.getFullPath() == null) continue;
                session.stageDelete(info.getFullPath(), info.isDirectory());
            }
            final int pending = session.pendingCount();
            context.handler.post(() -> {
                context.refreshPanesViewingArchive(f);
                if (pending > 0) {
                    feedback(context.getString(R.string.archive_staged_notice, pending));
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
        context.loadZipFolderInPane(f, adapter.currentZipPath, adapter.pane1, false);
    }

    /**
     * Creates an empty file or folder inside the zip-family archive the pane is
     * browsing. Existing names are never overwritten: a numeric suffix is
     * appended when the requested name is taken. The pane reloads after the
     * write so the new entry appears in place.
     */
    public void createArchiveEntry(String rawName, boolean directory) {
        final File zipFile = adapter.getUpZipFile();
        final String currentPath = adapter.currentZipPath == null ? "" : adapter.currentZipPath;
        final String requested = rawName == null ? "" : rawName.trim();
        if (zipFile == null || !zipFile.isFile() || !ArchiveBrowseUtil.isZipLike(zipFile)) {
            feedback(R.string.archive_not_editable);
            return;
        }
        if (requested.isEmpty() || ".".equals(requested) || "..".equals(requested)
                || requested.contains("/") || requested.contains("\\") || requested.contains("\0")) {
            feedback(R.string.invalid_file_path);
            return;
        }
        AppExecutors.io().execute(() -> {
            File stage = new File(context.getCacheDir(), "archive_create_" + UUID.randomUUID());
            try {
                List<String> existing = new ArrayList<>();
                ArchiveStagingSession activeSession = ArchiveStagingStore.getSession(zipFile);
                if (activeSession != null && !activeSession.isEmpty()) {
                    for (ArchiveBrowseUtil.RawEntry re : ArchiveStagingStore.applyOverlay(activeSession,
                            ArchiveBrowseUtil.listEntries(zipFile, ArchiveBrowseUtil.getCachedPassword(zipFile)))) {
                        existing.add(re.path());
                    }
                } else {
                    for (FileHeader header : ZipCompat.listHeaders(zipFile)) existing.add(header.getFileName());
                }
                String name = ArchiveEntryCreation.unusedName(existing, currentPath, requested);
                if (!stage.mkdirs()) throw new IOException("Could not create staging folder");
                File empty = new File(stage, name);
                if (!(directory ? empty.mkdir() : empty.createNewFile())) {
                    throw new IOException("Could not stage the new entry");
                }
                // Use the same add/compression/password/backup/APK signing and
                // outer-archive writeback path as adding an existing file.
                copyToZip(List.of(empty), zipFile, currentPath, adapter.pane1, true);
            } catch (Exception e) {
                if (!TransferCancelledException.isCancellation(e)) {
                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                }
            } finally {
                Util.deleteDir(stage);
            }
        });
    }

    public void extractArchive(File archive) {
        // Extract into the opposite pane, like copy/move. Fall back to the
        // archive's own folder when the opposite pane has no usable folder:
        // not loaded yet, browsing an archive (the pane folder is the archive
        // file itself), or a remote/FTP pane this writer cannot reach.
        File sourceParent = archive.getParentFile();
        File otherFolder = context.paneFolder(!adapter.pane1);
        boolean useOther = otherFolder != null
                && !(otherFolder instanceof RemoteFile)
                && !(otherFolder instanceof FTPFileWrapper)
                && !otherFolder.isFile();
        File parent = useOther ? otherFolder : sourceParent;
        boolean destPane1 = useOther ? !adapter.pane1 : adapter.pane1;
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
        File realDestParent = destIsSaf ? new File(context.getCacheDir(), "saf_extract") : parent;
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
                if (PrivilegeManager.Staging.needsStaging(context, archive)) {
                    staged = PrivilegeManager.Staging.stageForRead(
                            context, archive.getAbsolutePath());
                    readable = staged;
                }
                // Ask for a password BEFORE showing any progress UI, so
                // cancelling the prompt means nothing was ever started.
                boolean encrypted = ArchiveUtil.needsPassword(readable);
                if (encrypted) {
                    char[] cached = ArchiveBrowseUtil.getCachedPassword(archive);
                    if (cached != null && cached.length > 0) {
                        password = cached;
                    } else {
                        password = ArchivePasswordPrompt.prompt(context, false);
                        if (password == null) return;
                    }
                }
                if (!destDir.isDirectory() && !destDir.mkdirs() && !destIsSaf
                        && PrivilegeManager.Files.needsElevated(context, destDir.getAbsolutePath())) {
                    PrivilegeManager.Files.mkdir(context, destDir.getAbsolutePath(), true);
                }
                pm = new ProgressManager(context, false);
                pm.bindThread(Thread.currentThread());
                pm.showCount(true);
                pm.setControllable(true);
                int totalEntries = archiveEntryCount(readable);
                long totalBytes = archiveUncompressedSize(readable);
                pm.setOperation(R.string.op_extracting);
                pm.setDualProgress(true);
                pm.setShowItemCounterInTitle(true);
                pm.setIncrementItemsOnFile(true);
                pm.setDisplayBasePath(destDir);
                pm.setFile(archive);
                pm.setPaths(archive, destDir);
                pm.setProgress(0, totalEntries);
                pm.setBytes(0L, totalBytes);
                pm.setText(context.rss.getString(R.string.extracting_to_folder, destDir.getName()));
                pm.show();
                FileUtils.TransferListener listener = pm.listener();
                boolean keepTime = ServiceLocator.get().appSettingsPrefs().getBoolean("preserve_mtime", true);
                while (true) {
                    try {
                        ArchiveUtil.extract(readable, destDir, keepTime, password, listener);
                        if (password != null && password.length > 0) {
                            ArchiveBrowseUtil.putCachedPassword(archive, password);
                        }
                        break;
                    } catch (Exception e) {
                        // Missing or wrong password: prompt and retry until it
                        // succeeds or the user cancels. On a retry the previous
                        // password was wrong - say so.
                        if (!ArchiveUtil.isPasswordError(e)) throw e;
                        password = ArchivePasswordPrompt.prompt(context, password != null);
                        if (password == null) {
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
                    context.handler.post(() -> context.loadFolderInPane(safDest, destPane1, false));
                } else {
                    context.handler.post(() -> context.highlightAndFocusItem(destPane1, destDir.getName()));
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
                    context.handler.post(context::reloadCurrentFolder);
                } else {
                    context.handler.post(() -> new ErrorUtil(context).showError(e));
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
