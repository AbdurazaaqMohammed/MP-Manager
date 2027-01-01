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

/** Builds the short item list summary used by copy and move dialogs. */
final class CopyMoveEntryHelper {

    private final FileOperationsHelper host;

    CopyMoveEntryHelper(FileOperationsHelper host) {
        this.host = host;
    }

    static String summarizeItems(FileOperationsHelper host, List<?> items) {
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(items.size(), 3);
        for (int i = 0; i < limit; i++) {
            Object o = items.get(i);
            sb.append(o instanceof File ? ((File) o).getName() : ((ZipEntryInfo) o).getName());
            if (i < limit - 1) sb.append(", ");
        }
        if (items.size() > limit) sb.append(" ").append(host.context.rss.getString(R.string.plus_n_more, items.size() - limit));
        return sb.toString();
    }

    boolean copyToDestination(List<Object> items) throws IOException {
        return copyToDestination(items, host.context.paneFolder(!host.adapter.pane1));
    }

    boolean copyToDestination(List<Object> items, File destinationFolder) throws IOException {
        if (destinationFolder instanceof RemoteFile remote) {
            host.context.getNetwork().transferInto(items, remote, false, host.transferListener());
            return true;
        }
        if (host.transferFromSafPane(items, false)) return true;
        RecyclerView.Adapter rvAdapter = ((RecyclerView) host.context.paneView(!host.adapter.pane1)).getAdapter();
        if (rvAdapter instanceof FtpFilesArrayAdapter) {
            ((FtpFilesArrayAdapter) rvAdapter).uploadFiles(items);
            return true;
        }
        if (destinationFolder instanceof SafFile) {
            return host.transferIntoSafPane(items, destinationFolder, false);
        }
        MainFilesArrayAdapter otherPaneAdapter = (MainFilesArrayAdapter) rvAdapter;
        boolean destIsZip = isArchivePaneTarget(otherPaneAdapter, destinationFolder);
        if (destIsZip && !ArchiveBrowseUtil.isZipLike(destinationFolder)) {
            // Browsing a 7z/rar/tar: entries cannot be written back into it.
            host.feedback(R.string.archive_not_editable);
            return true;
        }
        if (destIsZip) {
            return host.copyToZip(items, destinationFolder, otherPaneAdapter.currentZipPath);
        } else {
            return host.copyToRegularFolder(items, destinationFolder);
        }
    }

    /**
     * True when {@code destinationFolder} is the archive the other pane is
     * browsing. A same-pane paste passes an explicit folder while the other
     * pane may still sit inside a zip; that folder is not the zip, so the
     * paste must stay on the regular-folder path instead of being routed
     * into the archive.
     */
    boolean isArchivePaneTarget(MainFilesArrayAdapter otherPaneAdapter, File destinationFolder) {
        if (otherPaneAdapter == null || !otherPaneAdapter.isInZip) return false;
        File otherPaneFolder = host.context.paneFolder(!host.adapter.pane1);
        if (otherPaneFolder == null || destinationFolder == null) return false;
        return io.github.abdurazaaqmohammed.util.io.RenameUtil.sameFile(
                destinationFolder, otherPaneFolder);
    }

    boolean copyFromZip(List<Object> items) throws IOException {
        File destinationFolder = host.context.paneFolder(!host.adapter.pane1);
        if (destinationFolder instanceof RemoteFile) {
            host.feedback(R.string.network_extract_first);
            // Move callers delete archive sources only when this returns true.
            return false;
        }
        RecyclerView.Adapter destAdapter = ((RecyclerView) host.context
                .paneView(!host.adapter.pane1)).getAdapter();
        if (SafFs.isSaf(destinationFolder)) {
            // Entries have to be extracted before they can be streamed into a
            // provider folder, which this path does not do yet.
            host.feedback(R.string.saf_transfer_unsupported);
            return true;
        }
        if (!(destAdapter instanceof MainFilesArrayAdapter)) {
            host.feedback(R.string.saf_transfer_unsupported);
            return true;
        }
        MainFilesArrayAdapter otherPaneAdapter = (MainFilesArrayAdapter) destAdapter;
        boolean destIsZip = otherPaneAdapter != null && otherPaneAdapter.isInZip;
        if (destIsZip && !ArchiveBrowseUtil.isZipLike(destinationFolder)) {
            // Browsing a 7z/rar/tar: entries cannot be written back into it.
            host.feedback(R.string.archive_not_editable);
            return true;
        }
        if (destIsZip) {
            return host.copyToZip(items, destinationFolder, otherPaneAdapter.currentZipPath);
        } else {
            return host.copyToRegularFolder(items, destinationFolder);
        }
    }
}
