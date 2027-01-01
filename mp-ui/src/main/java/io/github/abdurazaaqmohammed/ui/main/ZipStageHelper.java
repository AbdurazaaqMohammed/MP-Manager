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

/** Zip staging engine: builds an ArchiveStagingSession from a selection of items. */
final class ZipStageHelper {

    private final FileOperationsHelper host;

    ZipStageHelper(FileOperationsHelper host) {
        this.host = host;
    }

    boolean stageItemsIntoZipSession(
            List<?> items,
            File zipFile,
            String currentPath,
            CompressionLevel compressionLevel,
            int updateMode,
            boolean createOnly) throws IOException {
        ArchiveParent parent = host.context.archiveParentOf(zipFile.getAbsolutePath());
        ArchiveStagingSession session = ArchiveStagingStore.getOrCreateSession(
                host.context.getCacheDir(),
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
            existingEntries.put(ZipEntryPathUtils.normalizeEntryPath(re.path()), re.lastModified());
        }

        String targetDir = TextUtils.isEmpty(currentPath) ? ""
                : currentPath.replace('\\', '/').replaceAll("/+$", "") + "/";
        Boolean storeOverride = compressionLevel == CompressionLevel.NO_COMPRESSION
                ? Boolean.TRUE : Boolean.FALSE;

        if (items == null || items.isEmpty()) return true;

        File tempFileDir = null;
        try {
            host.showActiveProgress(host.context.rss.getString(R.string.adding_to, CopyMoveEntryHelper.summarizeItems(host, items), zipFile.getName()));
            TransferControl control = host.transferControl();
            if (items.get(0) instanceof File) {
                for (Object itemObj : items) {
                    if (control != null) control.checkpoint();
                    File f = (File) itemObj;
                    String entryName = targetDir.isEmpty() ? f.getName() : targetDir + f.getName();
                    if (createOnly && f.isDirectory()) {
                        session.stageMkdir(entryName + "/");
                        continue;
                    }
                    host.stagePlainItemRecursive(session, f, entryName, baseFileSet, existingEntries,
                            updateMode, storeOverride, control);
                }
            } else {
                tempFileDir = new File(host.context.getCacheDir(), "stage_zip_copy_" + UUID.randomUUID());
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

                    String dirPath = ZipEntryPathUtils.normalizeEntryPath(fullPath);
                    boolean isDir = zipEntry.isDirectory()
                            || fullPath.endsWith("/")
                            || ZipEntryPathUtils.hasRawDescendant(sourceEntries, dirPath);
                    if (isDir) {
                        if (dirPath.isEmpty()) continue;
                        String dirEntryName = targetDir + zipEntry.getName();
                        Map<String, File> batchTargets = new LinkedHashMap<>();
                        Map<File, String> stagedToEntry = new LinkedHashMap<>();
                        List<Object[]> directCopies = new ArrayList<>();
                        boolean anyChild = false;
                        for (ArchiveBrowseUtil.RawEntry child : sourceEntries) {
                            String childNorm = ZipEntryPathUtils.normalizeEntryPath(child.path());
                            if (!childNorm.startsWith(dirPath + "/")) continue;
                            anyChild = true;
                            String rel = childNorm.substring(dirPath.length() + 1);
                            String destEntry = dirEntryName + "/" + rel;
                            if (child.isDirectory()) {
                                if (!ZipEntryPathUtils.hasRawDescendant(sourceEntries, childNorm)) {
                                    session.stageMkdir(destEntry + "/");
                                }
                                continue;
                            }
                            if (!host.shouldStageAdd(destEntry, child.lastModified(), existingEntries, updateMode)) {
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
                                ArchivePasswordPrompt.extractEntries(host.context, srcArchive, batchTargets, host.transferListener());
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
                            if (ZipEntryPathUtils.normalizeEntryPath(re.path()).equals(dirPath)) {
                                srcMtime = re.lastModified();
                                break;
                            }
                        }
                        if (!host.shouldStageAdd(entryName, srcMtime, existingEntries, updateMode)) continue;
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
                            ArchivePasswordPrompt.extractEntry(host.context, srcArchive, basePath, tmp);
                            session.stageUpsertFile(entryName, tmp,
                                    baseFileSet.contains(ArchiveStagingSession.normalizePath(entryName, false)),
                                    storeOverride);
                        }
                        existingEntries.put(entryName, srcMtime);
                    }
                }
            }
        } finally {
            host.finishActiveProgress();
            if (tempFileDir != null) Util.deleteDir(tempFileDir);
        }

        final int pending = session.pendingCount();
        host.context.handler.post(() -> {
            host.context.refreshPanesViewingArchive(zipFile);
            if (pending > 0) {
                host.feedback(host.context.getString(R.string.archive_staged_notice, pending));
            }
        });
        return true;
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

    boolean shouldStageAdd(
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
        if (updateMode == FileOperationsHelper.UPDATE_MODE_SKIP_ALL) return existingTime == null;
        if (updateMode == FileOperationsHelper.UPDATE_MODE_UPDATE_AND_REPLACE) {
            return existingTime == null || sourceModified > existingTime;
        }
        return true;
    }
}
