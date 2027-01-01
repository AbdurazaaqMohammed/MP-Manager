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

/** SAF and provider-pane transfers, streamed through SafFs in both directions. */
final class SafTransferHelper {

    private final FileOperationsHelper host;

    SafTransferHelper(FileOperationsHelper host) {
        this.host = host;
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
    boolean transferIntoSafPane(List<Object> items, File destinationFolder, boolean move) {
        if (!(destinationFolder instanceof SafFile)) return false;
        final SafFile dest = (SafFile) destinationFolder;
        final boolean destPane1 = !host.adapter.pane1;
        final TransferMeasureHelper.MeasureInfo info = host.measureInfo(items);
        final int totalFiles = info.total.files;
        final FileUtils.TransferListener listener = host.transferListener();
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
                host.advanceActiveProgress(done, totalFiles);
                if (listener != null) listener.onBytes(im.bytes);
            } catch (Exception e) {
                // A cancelled transfer must not be reported as a failure.
                if (TransferCancelledException.isCancellation(e)) throw new TransferCancelledException();
                host.feedback(Exceptions.briefMessage(e));
            }
        }
        if (skipped > 0) host.feedback(R.string.saf_transfer_unsupported);
        host.context.handler.post(() -> host.context.loadFolderInPane(dest, destPane1, false));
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
    boolean transferFromSafPane(List<Object> items, boolean move) throws IOException {
        boolean anySaf = false;
        for (Object item : items) {
            if (item instanceof SafFile) {
                anySaf = true;
                break;
            }
        }
        if (!anySaf) return false;

        File destinationFolder = host.context.paneFolder(!host.adapter.pane1);
        RecyclerView.Adapter rvAdapter = ((RecyclerView) host.context.paneView(!host.adapter.pane1)).getAdapter();
        final TransferMeasureHelper.MeasureInfo info = host.measureInfo(items);
        final int totalFiles = info.total.files;
        final FileUtils.TransferListener listener = host.transferListener();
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
                        toUpload.add(PrivilegeManager.Staging.stageForRead(host.context, ((SafFile) item).getPath()));
                    } catch (Exception e) {
                        host.feedback(Exceptions.briefMessage(e));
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
                        host.advanceActiveProgress(done, totalFiles);
                        if (listener != null) listener.onBytes(im.bytes);
                    } catch (Exception e) {
                        // A cancelled transfer must not be reported as a failure.
                        if (TransferCancelledException.isCancellation(e)) throw e;
                        host.feedback(Exceptions.briefMessage(e));
                    }
                }
            } else {
                if (destinationFolder == null) {
                    host.feedback(R.string.docs_copy_in_hint);
                    return true;
                }
                // Same replace / skip / keep-both planning as a regular copy;
                // it only consults the destination through the File API.
                Map<Object, File> plan = host.planTransfers(items, destinationFolder, false, move);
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
                        host.advanceActiveProgress(done, totalFiles);
                        if (listener != null) listener.onBytes(im.bytes);
                    } catch (Exception e) {
                        // A cancelled transfer must not be reported as a failure.
                        if (TransferCancelledException.isCancellation(e)) throw e;
                        host.feedback(Exceptions.briefMessage(e));
                    }
                }
            }
        } finally {
            if (skipped > 0) host.feedback(R.string.saf_transfer_unsupported);
            File sourcePane = host.context.paneFolder(host.adapter.pane1);
            if (move && sourcePane instanceof SafFile) {
                host.context.handler.post(() -> host.context.loadFolderInPane(sourcePane, host.adapter.pane1, false));
            }
            if (destinationFolder instanceof SafFile) {
                host.context.handler.post(() -> host.context.loadFolderInPane(destinationFolder, !host.adapter.pane1, false));
            }
        }
        return true;
    }
}
