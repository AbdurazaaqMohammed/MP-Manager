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
    private final CopyMoveCoreHelper coreOps;


    public FileOperationsHelper(MainActivity context, DialogUtil dialogUtil, MainFilesArrayAdapter adapter) {
        this.context = context;
        this.measure = new TransferMeasureHelper(this);
        this.zipWrite = new ZipWriteHelper(this);
        this.zipExtract = new ZipExtractHelper(this);
        this.coreOps = new CopyMoveCoreHelper(this);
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


    boolean moveToDestination(List<Object> items) throws IOException {
        return coreOps.moveToDestination(items, context.paneFolder(!adapter.pane1));
    }

    boolean moveToDestination(List<Object> items, File destinationFolder) throws IOException {
        return coreOps.moveToDestination(items, destinationFolder);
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

    boolean copyToRegularFolder(List<Object> items, File destinationFolder) throws IOException {
        return coreOps.copyToRegularFolder(items, destinationFolder);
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
