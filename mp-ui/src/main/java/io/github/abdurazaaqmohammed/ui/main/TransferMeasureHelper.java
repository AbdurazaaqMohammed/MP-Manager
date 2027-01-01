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

/** Measures selection file and byte totals with an elevated shell fallback. */
final class TransferMeasureHelper {

    private static final int PROGRESS_COUNT_CAP = 20000;

    private final FileOperationsHelper host;
    private volatile List<?> measuredItems;
    private volatile MeasureInfo measuredInfo;

    TransferMeasureHelper(FileOperationsHelper host) {
        this.host = host;
    }


    /** Totals for the whole selection plus each item's own share of them. */
    static final class MeasureInfo {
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


    private FileUtils.Measure measureItems(List<?> items) {
        return measureInfo(items).total;
    }

    /** Cached totals only — never measures, so it is safe on the UI thread. */
    FileUtils.Measure cachedMeasure(List<?> items) {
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
    MeasureInfo measureInfo(List<?> items) {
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
        if (!paths.isEmpty() && PrivilegeManager.Files.fileBackend(host.context) == PrivilegeManager.Backend.ROOT) {
            FileUtils.MeasureSet nativeTotals = PrivilegeManager.Native.scan(host.context, paths);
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

        if ((blind || local.bytes == 0) && PrivilegeManager.Files.fileOpsOn(host.context)) {
            FileUtils.MeasureSet elevated = PrivilegeManager.Files.measureSetElevated(host.context, paths);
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
}
