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

/** Progress dialog state, pollers, and shell-progress bridging for transfers. */
final class FileOperationProgressHelper {

    private final FileOperationsHelper host;
    private volatile ProgressManager activeProgress;

    FileOperationProgressHelper(FileOperationsHelper host) {
        this.host = host;
    }

    interface IoOperation {
        void run() throws Exception;
    }

    void showActiveProgress(String text) {
        showActiveProgress(text, 0);
    }

    /**
     * Opens the dialog immediately as a spinner. The totals are filled in a
     * moment later by {@link #applyMeasure} on the worker thread, because
     * measuring a root-only tree needs a shell round trip and must never run on
     * the UI thread.
     */
    void showActiveProgress(String text, int operationRes) {
        dismissActiveProgress();
        ProgressManager pm = new ProgressManager(host.context, true);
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
    void applyMeasure(FileUtils.Measure measure) {
        ProgressManager pm = activeProgress;
        if (pm == null || measure == null || measure.files <= 0) return;
        pm.setProgress(0, measure.files);
        pm.setBytes(0L, measure.bytes);
    }

    void dismissActiveProgress() {
        ProgressManager pm = activeProgress;
        if (pm != null) pm.dismiss();
    }

    void advanceActiveProgress(int done, int total) {
        ProgressManager pm = activeProgress;
        if (pm != null && total > 0) pm.setItemsAtLeast(Math.min(done, total), total);
    }

    /** Snaps the dialog to 100% right before it closes, so it never stops short. */
    void completeActiveProgress(int totalFiles, long totalBytes) {
        ProgressManager pm = activeProgress;
        if (pm == null) return;
        if (totalFiles > 0) pm.setProgress(totalFiles, totalFiles);
        if (totalBytes > 0) pm.setBytes(totalBytes, totalBytes);
    }

    void runWithProgress(String text, IoOperation op) {
        showActiveProgress(text, 0);
        ProgressManager pm = activeProgress;
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                op.run();
            } catch (Exception e) {
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    new ErrorUtil(host.context).showError(e);
                }
            } finally {
                //activeProgress = null;
                finishActiveProgress();
            }
        });
        if (pm != null) pm.bindFuture(future);
    }

    void runWithProgress(String text, List<?> items, IoOperation op) {
        runWithProgress(text, items, 0, op);
    }

    /**
     * @param operationRes caption shown above the title ({@code COPY}, {@code MOVE}, …);
     *                     0 leaves it off
     */
    void runWithProgress(String text, List<?> items, int operationRes, IoOperation op) {
        showActiveProgress(text, operationRes);
        ProgressManager pm = activeProgress;
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                // Measuring happens here, not on the UI thread: an elevated tree
                // needs a shell round trip to count.
                applyMeasure(host.measureInfo(items).total);
                op.run();
            } catch (Exception e) {
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    new ErrorUtil(host.context).showError(e);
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
    void finishActiveProgress() {
        ProgressManager pm = activeProgress;
        if (pm != null) pm.onFinished();
        dismissActiveProgress();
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
    ShellProgress.Listener shellProgress(List<CopyOp> ops,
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
    DestSizePoller newPoller(long totalBytes) {
        if (totalBytes <= 0) return null;
        DestSizePoller poller = new DestSizePoller(absolute -> {
            ProgressManager pm = activeProgress;
            if (pm != null) pm.setBytes(Math.min(absolute, totalBytes), totalBytes);
        });
        poller.start();
        return poller;
    }

    /** Byte-reporting adapter for the dialog that owns the current transfer. */
    FileUtils.TransferListener transferListener() {
        ProgressManager pm = activeProgress;
        return pm == null ? null : pm.listener();
    }

    /**
     * The pause / cancel token of the live dialog, or null when there is no
     * dialog. The elevated backends need it to signal the shell they started.
     */
    TransferControl transferControl() {
        ProgressManager pm = activeProgress;
        return pm == null ? null : pm.control();
    }

    /**
     * Safe point between two items of the plain (non-batch) loops. Without it a
     * cancel or pause is only noticed when the copy helpers happen to run,
     * which is never on a pure-rename path.
     */
    void checkpointTransfer() throws TransferCancelledException {
        TransferControl control = transferControl();
        if (control != null) control.checkpoint();
    }


    ProgressManager activeProgress() {
        return activeProgress;
    }
}
