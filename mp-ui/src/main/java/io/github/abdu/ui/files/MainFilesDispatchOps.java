package io.github.abdu.ui.files;
// MainFilesArrayAdapter row-menu action dispatch. Bodies move verbatim from MainFilesArrayAdapter.
import io.github.abdu.ui.main.FilePropertiesDialog;
import io.github.abdu.util.misc.AppExecutors;
import android.content.Intent;
import android.net.Uri;
import androidx.core.content.FileProvider;
import io.github.abdu.domain.files.FileTypes;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.plugins.ipc.ExternalActions;
import io.github.abdu.privilege.internal.ShizukuFile;
import io.github.abdu.ui.common.util.Haptics;
import io.github.abdu.ui.database.DatabaseOpen;
import io.github.abdu.ui.signing.SignatureKeyDialog;
import io.github.abdu.ui.system.PackImageDialog;
import io.github.abdu.ui.viewer.compare.CompareArscDialog;
import io.github.abdu.ui.viewer.compare.CompareAxmlActivity;
import io.github.abdu.ui.viewer.compare.CompareDexOptionsDialog;
import io.github.abdu.ui.viewer.compare.CompareHexActivity;
import io.github.abdu.ui.viewer.compare.CompareTextActivity;
import io.github.abdu.ui.viewer.compare.CompareZipDialog;
import io.github.abdu.ui.webpreview.WebPreviewManager;
import io.github.abdu.ui.webpreview.integration.WebPreviewActionHandler;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.SafFile;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.text.MimeUtil;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.FileMenuAction;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
public final class MainFilesDispatchOps {
    public static void dispatchRowMenuAction(MainFilesArrayAdapter host, MainFilesArrayAdapter.RowMenuState s, String actionId) {
        final int finalPosition = s.finalPosition;
        final File file = s.file;
        final ZipEntryInfo entry = s.entry;
        final String fileName = s.fileName;
        final Object item = s.item;
        final boolean multi = s.multi;
        try {
            FileMenuAction pluginAction = ExtensionRegistry.findFileMenu(actionId);
            if (pluginAction != null) {
                pluginAction.run(host.context, s.pluginFiles);
                return;
            }
            ExternalActions.Entry externalFile =
                    ExternalActions.findById(s.externalFileEntries, actionId);
            if (externalFile != null) {
                MainFilesAdapterBindOps.runExternalFileAction(host.context, externalFile, s.pluginFiles, s.externalFileUris);
                return;
            }
            switch (actionId) {
                case FileMenuOrder.CMP_DEX:
                    if (s.finalDexCompare1 != null && s.finalDexCompare2 != null) {
                        if (MainFilesCompareOps.allRealFiles(host, s.finalDexCompare1) && MainFilesCompareOps.allRealFiles(host, s.finalDexCompare2)) {
                            new CompareDexOptionsDialog(host.context, MainFilesCompareOps.toFileList(host, s.finalDexCompare1), MainFilesCompareOps.toFileList(host, s.finalDexCompare2)).show();
                        } else {
                            AppExecutors.io().execute(() -> {
                                try {
                                    List<File> f1 = MainFilesCompareOps.resolveCompareFileList(host, s.finalDexCompare1);
                                    List<File> f2 = MainFilesCompareOps.resolveCompareFileList(host, s.finalDexCompare2);
                                    if (!f1.isEmpty() && !f2.isEmpty()) {
                                        AppExecutors.runOnUiIfAlive(host.context, () -> new CompareDexOptionsDialog(host.context, f1, f2).show());
                                    }
                                } catch (Exception e) {
                                    if (!io.github.abdu.util.io.TransferCancelledException.isCancellation(e)) {
                                        AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(e));
                                    }
                                }
                            });
                        }
                    }
                    return;
                case FileMenuOrder.CMP_TEXT:
                    host.context.startActivity(new Intent(host.context, CompareTextActivity.class)
                            .putExtra("file1", s.finalCompareFile1 instanceof File ? ((File) s.finalCompareFile1).getAbsolutePath() : ((ZipEntryInfo) s.finalCompareFile1).getFullPath())
                            .putExtra("file2", s.finalCompareFile2 instanceof File ? ((File) s.finalCompareFile2).getAbsolutePath() : ((ZipEntryInfo) s.finalCompareFile2).getFullPath())
                            .putExtra("isZip1", s.finalCompareFile1 instanceof ZipEntryInfo)
                            .putExtra("isZip2", s.finalCompareFile2 instanceof ZipEntryInfo)
                            .putExtra("zip1", s.finalCompareFile1 instanceof ZipEntryInfo ? ((ZipEntryInfo) s.finalCompareFile1).getZipFile().getAbsolutePath() : null)
                            .putExtra("zip2", s.finalCompareFile2 instanceof ZipEntryInfo ? ((ZipEntryInfo) s.finalCompareFile2).getZipFile().getAbsolutePath() : null)
                    );
                    return;
                case FileMenuOrder.CMP_HEX: {
                    Object hexFile1 = s.finalCompareFile1;
                    Object hexFile2 = s.finalCompareFile2;
                    if (hexFile1 == null || hexFile2 == null) return;
                    String hexName1 = hexFile1 instanceof File
                            ? ((File) hexFile1).getName()
                            : ((ZipEntryInfo) hexFile1).getName();
                    String hexName2 = hexFile2 instanceof File
                            ? ((File) hexFile2).getName()
                            : ((ZipEntryInfo) hexFile2).getName();
                    AppExecutors.io().execute(() -> {
                        try {
                            File f1 = MainFilesCompareOps.resolveCompareFile(host, hexFile1);
                            File f2 = MainFilesCompareOps.resolveCompareFile(host, hexFile2);
                            if (f1 != null && f2 != null) {
                                AppExecutors.runOnUiIfAlive(host.context, () ->
                                        host.context.startActivity(new Intent(host.context, CompareHexActivity.class)
                                                .putExtra("file1", f1.getAbsolutePath())
                                                .putExtra("file2", f2.getAbsolutePath())
                                                .putExtra("name1", hexName1)
                                                .putExtra("name2", hexName2)));
                            }
                        } catch (Exception e) {
                            if (!io.github.abdu.util.io.TransferCancelledException.isCancellation(e)) {
                                AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(e));
                            }
                        }
                    });
                    return;
                }
                case FileMenuOrder.CMP_ZIP: {
                    Object zipObj1 = s.finalCompareFile1;
                    Object zipObj2 = s.finalCompareFile2;
                    String label1 = zipObj1 instanceof File f1
                            ? f1.getName()
                            : ((ZipEntryInfo) zipObj1).getZipFile().getName() + "/" + ((ZipEntryInfo) zipObj1).getName();
                    String label2 = zipObj2 instanceof File f2
                            ? f2.getName()
                            : ((ZipEntryInfo) zipObj2).getZipFile().getName() + "/" + ((ZipEntryInfo) zipObj2).getName();
                    if (zipObj1 instanceof File f1 && zipObj2 instanceof File f2) {
                        new CompareZipDialog(host.context, f1, f2, label1, label2).show();
                        return;
                    }
                    ProgressManager zipStageProgress = new ProgressManager(host.context, true)
                            .setCancellable(true)
                            .setOperation(host.context.getString(R.string.loading))
                            .show();
                    zipStageProgress.setText(host.context.getString(R.string.loading));
                    Future<?> stageFuture = AppExecutors.io().submit(() -> {
                        try {
                            File f1 = MainFilesCompareOps.resolveCompareFile(host, zipObj1);
                            if (zipStageProgress.isCancelling() || Thread.currentThread().isInterrupted()) return;
                            File f2 = MainFilesCompareOps.resolveCompareFile(host, zipObj2);
                            if (zipStageProgress.isCancelling() || Thread.currentThread().isInterrupted()) return;
                            AppExecutors.runOnUiIfAlive(host.context, () -> {
                                if (!zipStageProgress.isCancelling() && f1 != null && f2 != null) {
                                    new CompareZipDialog(host.context, f1, f2, label1, label2).show();
                                }
                            });
                        } catch (Exception e) {
                            if (io.github.abdu.util.io.TransferCancelledException.isCancellation(e)
                                    || zipStageProgress.isCancelling()
                                    || Thread.currentThread().isInterrupted()) {
                                return;
                            }
                            AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(e));
                        } finally {
                            zipStageProgress.onFinished();
                            zipStageProgress.dismiss();
                        }
                    });
                    zipStageProgress.bindFuture(stageFuture);
                    return;
                }
                case FileMenuOrder.CMP_ARSC: {
                    Object arscObj1 = s.finalCompareFile1;
                    Object arscObj2 = s.finalCompareFile2;
                    String label1 = arscObj1 instanceof File
                            ? ((File) arscObj1).getName()
                            : ((ZipEntryInfo) arscObj1).getZipFile().getName() + "/" + ((ZipEntryInfo) arscObj1).getName();
                    String label2 = arscObj2 instanceof File
                            ? ((File) arscObj2).getName()
                            : ((ZipEntryInfo) arscObj2).getZipFile().getName() + "/" + ((ZipEntryInfo) arscObj2).getName();
                    AppExecutors.io().execute(() -> {
                        try {
                            File f1 = MainFilesCompareOps.resolveCompareFile(host, arscObj1);
                            File f2 = MainFilesCompareOps.resolveCompareFile(host, arscObj2);
                            if (f1 != null && f2 != null) {
                                AppExecutors.runOnUiIfAlive(host.context, () ->
                                        new CompareArscDialog(host.context, f1.getAbsolutePath(), f2.getAbsolutePath(), label1, label2).show());
                            }
                        } catch (Exception e) {
                            if (!io.github.abdu.util.io.TransferCancelledException.isCancellation(e)) {
                                AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(e));
                            }
                        }
                    });
                    return;
                }
                case FileMenuOrder.CMP_HASH:
                    host.checksumDialogs.showCompareHashesDialog((File) s.finalCompareFile1, (File) s.finalCompareFile2);
                    return;
                case FileMenuOrder.CMP_AXML: {
                    Object axml1 = s.finalCompareFile1;
                    Object axml2 = s.finalCompareFile2;
                    if (MainFilesCompareOps.needsAxmlStaging(host, axml1) || MainFilesCompareOps.needsAxmlStaging(host, axml2)) {
                        // A nested APK/ZIP/JAR entry is an archive, not an XML
                        // document: stage it to a real file (like the hex
                        // comparator does) so the activity opens it as an
                        // archive instead of reading it as XML text.
                        String label1 = axml1 instanceof File
                                ? ((File) axml1).getName() : ((ZipEntryInfo) axml1).getName();
                        String label2 = axml2 instanceof File
                                ? ((File) axml2).getName() : ((ZipEntryInfo) axml2).getName();
                        AppExecutors.io().execute(() -> {
                            try {
                                File f1 = MainFilesCompareOps.resolveAxmlCompareFile(host, axml1);
                                File f2 = MainFilesCompareOps.resolveAxmlCompareFile(host, axml2);
                                if (f1 != null && f2 != null) {
                                    AppExecutors.runOnUiIfAlive(host.context, () ->
                                            host.context.startActivity(new Intent(host.context, CompareAxmlActivity.class)
                                                    .putExtra("file1", f1.getAbsolutePath())
                                                    .putExtra("file2", f2.getAbsolutePath())
                                                    .putExtra("label1", label1)
                                                    .putExtra("label2", label2)));
                                }
                            } catch (Exception e) {
                                if (!io.github.abdu.util.io.TransferCancelledException.isCancellation(e)) {
                                    AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(e));
                                }
                            }
                        });
                        return;
                    }
                    host.context.startActivity(new Intent(host.context, CompareAxmlActivity.class)
                            .putExtra("file1", axml1 instanceof File
                                    ? ((File) axml1).getAbsolutePath()
                                    : ((ZipEntryInfo) axml1).getFullPath())
                            .putExtra("file2", axml2 instanceof File
                                    ? ((File) axml2).getAbsolutePath()
                                    : ((ZipEntryInfo) axml2).getFullPath())
                            .putExtra("isZip1", axml1 instanceof ZipEntryInfo)
                            .putExtra("isZip2", axml2 instanceof ZipEntryInfo)
                            .putExtra("zip1", axml1 instanceof ZipEntryInfo
                                    ? ((ZipEntryInfo) axml1).getZipFile().getAbsolutePath() : null)
                            .putExtra("zip2", axml2 instanceof ZipEntryInfo
                                    ? ((ZipEntryInfo) axml2).getZipFile().getAbsolutePath() : null));
                    return;
                }
                case FileMenuOrder.VERIFY_ARCHIVE:
                    if (file != null && !(file instanceof SafFile) && !(file instanceof ShizukuFile)
                            && file.isFile() && !host.isInZip) {
                        host.archiveIntegrityDialog.show(file);
                    }
                    return;
                case FileMenuOrder.CHECK:
                    if (host.isInZip) {
                        if (multi) {
                            MainFilesAdapterFeedbackOps.feedback(host,  R.string.checksums_for_multiple_zip_entries_not_supported);
                        } else {
                            ZipEntryInfo zipEntry = (ZipEntryInfo) item;
                            if (!zipEntry.isDirectory()) {
                                host.checksumDialogs.showZipEntryChecksumsDialog(zipEntry);
                            }
                        }
                        return;
                    }
                    List<File> checksumFiles = new ArrayList<>();
                    if (multi) {
                        for (Object target : s.targetItems) {
                            if (target instanceof File cf && cf.isFile()) checksumFiles.add(cf);
                        }
                    } else if (file != null && file.isDirectory()) {
                        File[] kids = file.listFiles();
                        if (kids != null) for (File k : kids) if (k.isFile()) checksumFiles.add(k);
                    } else if (file != null) {
                        checksumFiles.add(file);
                    }
                    if (checksumFiles.isEmpty()) {
                        MainFilesAdapterFeedbackOps.feedback(host,  R.string.no_files_found);
                        return;
                    }
                    host.checksumDialogs.showChecksumsDialog(checksumFiles);
                    return;
                case FileMenuOrder.CMP_APK:
                    host.apkTools.showCompareApksDialog((File) s.finalCompareFile1, (File) s.finalCompareFile2);
                    return;
                case FileMenuOrder.BATCH_SIGN: {
                    List<File> apks = new ArrayList<>();
                    if (multi) {
                        for (Object target : s.targetItems) if (target instanceof File f) apks.add(f);
                    } else if (file != null) {
                        apks.add(file);
                    }
                    host.apkTools.batchSignApks(apks);
                    return;
                }
                case FileMenuOrder.BATCH_OPT: {
                    List<File> apks = new ArrayList<>();
                    if (multi) {
                        for (Object target : s.targetItems) if (target instanceof File f) apks.add(f);
                    } else if (file != null) {
                        apks.add(file);
                    }
                    host.apkTools.batchOptimizeApks(apks);
                    return;
                }
                case FileMenuOrder.BATCH_INSTALL: {
                    MainFilesRowMenuOps.batchInstall(host, s, multi, file);
                    return;
                }
                case FileMenuOrder.BATCH_CROP: {
                    host.batchImages.batchCrop();
                    return;
                }
                case FileMenuOrder.BATCH_EXIF: {
                    host.batchImages.batchExif();
                    return;
                }
                case FileMenuOrder.BATCH_STRIP_META: {
                    host.batchImages.batchStrip();
                    return;
                }
                case FileMenuOrder.CMD:
                    if (host.isInZip) {
                        MainFilesAdapterFeedbackOps.feedback(host,  R.string.command_helper_not_supported_for_zip_entries);
                        return;
                    }
                    ArrayList<String> cmdFilePaths = new ArrayList<>();
                    if (multi) {
                        for (Object target : s.targetItems) {
                            if (target instanceof File cf) cmdFilePaths.add(cf.getAbsolutePath());
                        }
                    } else if (file != null) {
                        cmdFilePaths.add(file.getAbsolutePath());
                    }
                    host.commandHelper.showCommandHelperDialog(cmdFilePaths);
                    return;
                case FileMenuOrder.EXTRACT:
                    if (host.isInZip || multi) return;
                    host.fileOps.extractArchive(file);
                    return;
                case FileMenuOrder.SIGN_FILE:
                    if (host.isInZip || multi || file == null || file.isDirectory() || file instanceof SafFile) return;
                    String lowerSignName = file.getName().toLowerCase(Locale.ROOT);
                    boolean isSplitArchive = lowerSignName.endsWith(".xapk")
                            || lowerSignName.endsWith(".apks")
                            || lowerSignName.endsWith(".apkm")
                            || lowerSignName.endsWith(".aspk");
                    SignatureKeyDialog.show(host.context, file, isSplitArchive);
                    return;
                case FileMenuOrder.SPLIT:
                    if (host.isInZip || multi || file == null || !FileTypes.isPlainLocal(file)) return;
                    SplitDialog.showSplit(host.context, file);
                    return;
                case FileMenuOrder.MERGE_SPLIT:
                    if (host.isInZip || !multi || s.targetItems.size() < 2) return;
                    {
                        List<File> partsToMerge = new ArrayList<>(s.targetItems.size());
                        for (Object target : s.targetItems) {
                            if (target instanceof File f && f.isFile()) {
                                partsToMerge.add(f);
                            }
                        }
                        if (partsToMerge.size() >= 2) {
                            SplitDialog.showMerge(host.context, partsToMerge);
                        }
                    }
                    return;
                case FileMenuOrder.WEB_PREVIEW_OPEN:
                    if (file != null) {
                        WebPreviewActionHandler.openWithWebPreview(
                                host.context, file, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, null);
                    }
                    return;
                case FileMenuOrder.WEB_PREVIEW_PROJECT:
                    if (file != null) {
                        WebPreviewActionHandler.openWithWebPreview(
                                host.context, file, WebPreviewManager.ToolTarget.LIVE_RELOAD, null);
                    }
                    return;
                case FileMenuOrder.WEB_PREVIEW_ADD_LIBRARY:
                    if (file != null) {
                        WebPreviewActionHandler.addToLibrary(host.context, file);
                    }
                    return;
                case FileMenuOrder.WEB_PREVIEW_INSPECT:
                    if (file != null && s.finalWebPreviewReport != null) {
                        WebPreviewActionHandler.inspectStructure(host.context, file, s.finalWebPreviewReport);
                    }
                    return;
                case FileMenuOrder.WEB_PREVIEW_REFRESH:
                    if (file != null) {
                        WebPreviewActionHandler.refreshDetection(host.context, file, refreshed -> {
                            if (finalPosition >= 0) host.notifyItemChanged(finalPosition);
                            else host.context.reloadCurrentFolder();
                        });
                    }
                    return;
                case FileMenuOrder.COMPILE:
                    if (file != null && s.decompiledApkBuildType != null) {
                        host.context.showBuildApkDialog(file, s.decompiledApkBuildType, true);
                    }
                    return;
                case FileMenuOrder.COMPILE_RES:
                    if (file != null) host.context.compileResourceFolder(file);
                    return;
                case FileMenuOrder.COMPILE_SMALI:
                    if (file != null) host.context.compileSmaliFolder(file);
                    return;
                default:
                    switch (actionId) {
                        case FileMenuOrder.COPY:
                            if (multi) {
                                List<Object> itemsToCopy = new ArrayList<>(s.targetItems);
                                host.fileOps.copyItemsAsync(itemsToCopy);
                            } else host.fileOps.copyAsync(item);
                            break;
                        case FileMenuOrder.MOVE:
                            if (host.context.arePanesInSameFolder()) {
                                MainFilesAdapterFeedbackOps.feedback(host, 
                                        host.context.getString(R.string.move) + ": "
                                                + host.context.getString(R.string.same_pane_move_hint));
                                break;
                            }
                            host.entryDialogs.showMoveDialog(finalPosition, file, entry, multi);
                            break;
                        case FileMenuOrder.RENAME:
                            host.entryDialogs.showRenameDialog(finalPosition, file, entry, fileName, multi);
                            break;
                        case FileMenuOrder.TOOLS:
                            MainFilesToolsOps.showFileTools(host, s);
                            break;
                        case FileMenuOrder.DELETE:
                            host.entryDialogs.showDeleteDialog(finalPosition, file, entry, multi);
                            break;
                        case FileMenuOrder.HIDE:
                            if (s.finalAllAlreadyHidden) {
                                for (String tp : s.targetPaths) host.listPrefs.unhide(tp);
                            } else {
                                for (String tp : s.targetPaths) host.listPrefs.hide(tp);
                            }
                            if (multi) MainFilesMultiSelectOps.clearSelection(host);
                            AppExecutors.runOnUiIfAlive(host.context, () -> host.context.reloadCurrentFolder());
                            break;
                        case FileMenuOrder.COMPRESS:
                            host.entryDialogs.showCompressDialog(file, fileName, multi);
                            break;
                        case FileMenuOrder.PACK_IMG:
                            PackImageDialog.showForFolder(host.context, file);
                            break;
                        case FileMenuOrder.RESTORE:
                            host.entryDialogs.showRestoreDialog(finalPosition, file, multi);
                            break;
                        case FileMenuOrder.PROPERTIES:
                            String displayNames = finalPosition >= 0
                                    ? host.entryDialogs.getFilesToDisplay(multi, finalPosition).toString()
                                    : fileName;
                            host.propertiesDialog.show(multi, host.values, new HashSet<>(s.selectionPositions), host.isInZip, file, entry, fileName, displayNames);
                            break;
                        case FileMenuOrder.SHARE:
                            if (host.isInZip && multi) {
                                List<ZipEntryInfo> shareEntries = new ArrayList<>();
                                for (Object target : s.targetItems) {
                                    if (target instanceof ZipEntryInfo ze) {
                                        shareEntries.add(ze);
                                    }
                                }
                                boolean allZipDirs = !shareEntries.isEmpty();
                                for (ZipEntryInfo ze : shareEntries) {
                                    if (!ze.isDirectory()) {
                                        allZipDirs = false;
                                        break;
                                    }
                                }
                                if (allZipDirs && shareEntries.size() == 1) {
                                    host.fileOpener.shareZipFolderAsZip(shareEntries.get(0));
                                } else {
                                    List<ZipEntryInfo> plainEntries = new ArrayList<>();
                                    for (ZipEntryInfo ze : shareEntries) {
                                        if (!ze.isDirectory()) plainEntries.add(ze);
                                    }
                                    if (plainEntries.size() == 1) host.fileOpener.shareZipEntry(plainEntries.get(0), plainEntries.get(0).getName());
                                    else if (plainEntries.size() > 1) host.fileOpener.shareZipEntries(plainEntries);
                                }
                            } else if (host.isInZip) {
                                if (entry != null && entry.isDirectory()) {
                                    host.fileOpener.shareZipFolderAsZip(entry);
                                } else {
                                    host.fileOpener.shareZipEntry(item, fileName);
                                }
                            } else if (multi) {
                                List<File> shareFiles = new ArrayList<>();
                                for (Object target : s.targetItems) {
                                    if (target instanceof File f) {
                                        shareFiles.add(f);
                                    }
                                }
                                List<File> folders = new ArrayList<>();
                                List<File> plainFiles = new ArrayList<>();
                                for (File f : shareFiles) {
                                    if (f.isDirectory()) folders.add(f);
                                    else plainFiles.add(f);
                                }
                                if (!folders.isEmpty() && plainFiles.isEmpty()) {
                                    if (folders.size() == 1) host.fileOpener.shareFolderAsZip(folders.get(0));
                                    else host.fileOpener.shareFoldersAsZip(folders);
                                } else if (folders.isEmpty() && !plainFiles.isEmpty()) {
                                    if (plainFiles.size() == 1) {
                                        File only = plainFiles.get(0);
                                        host.fileOpener.withReadableCopy(only, readable -> {
                                            Uri uri = FileProvider.getUriForFile(host.context, "io.github.abdurazaaqmohammed.MPManager.provider", readable);
                                            String shareMime = MimeUtil.getMimeTypeForAction(host.context, readable);
                                            host.context.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                                                    .setType(shareMime != null ? shareMime : "application/octet-stream")
                                                    .putExtra(Intent.EXTRA_STREAM, uri)
                                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share " + only.getName()));
                                        });
                                    } else if (plainFiles.size() > 1) {
                                        List<Uri> uris = Collections.synchronizedList(new ArrayList<>());
                                        AtomicInteger pending = new AtomicInteger(plainFiles.size());
                                        for (File sf : plainFiles) {
                                            host.fileOpener.withReadableCopy(sf, readable -> {
                                                try {
                                                    Uri uri = FileProvider.getUriForFile(host.context, "io.github.abdurazaaqmohammed.MPManager.provider", readable);
                                                    uris.add(uri);
                                                } catch (Exception ignored) {
                                                }
                                                if (pending.decrementAndGet() == 0) {
                                                    Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
                                                    intent.setType("*/*");
                                                    intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(uris));
                                                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                                    host.context.startActivity(Intent.createChooser(intent, "Share " + uris.size() + " files"));
                                                }
                                            });
                                        }
                                    }
                                } else if (!folders.isEmpty() && !plainFiles.isEmpty()) {
                                    host.fileOpener.shareMixedFilesAndFolders(folders, plainFiles);
                                }
                            } else if (file != null && file.isDirectory()) {
                                host.fileOpener.shareFolderAsZip(file);
                            } else host.fileOpener.withReadableCopy(file, readable -> {
                                Uri uri = FileProvider.getUriForFile(host.context, "io.github.abdurazaaqmohammed.MPManager.provider", readable);
                                String shareMime = MimeUtil.getMimeTypeForAction(host.context, readable);
                                host.context.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType(shareMime != null ? shareMime : "application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share " + fileName));
                            });
                            break;
                        case FileMenuOrder.OPEN_WITH:
                            if (host.isInZip) {
                                host.fileOpener.openWithZipEntry(item, fileName);
                            } else if (multi && MainFilesMultiSelectOps.openSelectedTextEditors(host)) {
                                // Multiple text files selected: open them all as
                                // editor tabs instead of a single-file chooser.
                            } else host.fileOpener.showOpenWithDialog(file, fileName);
                            break;
                        case FileMenuOrder.OPEN_DATABASE:
                            if (!host.isInZip && file != null && file.isDirectory()) {
                                DatabaseOpen.openDirectory(host.context, file);
                            }
                            break;
                        case FileMenuOrder.BOOKMARK:
                            if (!host.isInZip) host.context.addBookmark(file);
                            break;
                        case FileMenuOrder.LOCATE:
                            if (!host.isInZip && file != null) host.context.locateFileInPane(file, host.pane1, true);
                            break;
                        case FileMenuOrder.LOCATE_OTHER_PANE:
                            if (!host.isInZip && file != null) host.context.locateFileInPane(file, !host.pane1, false);
                            break;
                        case FileMenuOrder.PIN_FOLDER:
                            MainFilesAdapterAccessOps.folderPins().set(s.foldersToPin, !s.removePin);
                            MainFilesMultiSelectOps.clearSelection(host);
                            host.context.reloadPane(host.pane1, true);
                            Haptics.perform(host.context.getWindow().getDecorView(), Haptics.Event.ACTION);
                            break;
                        case FileMenuOrder.SYMLINK:
                            if (FilePropertiesDialog.canCreateSymlinkForTarget(host.context, file, host.pane1, multi, host.isInZip)) {
                                host.propertiesDialog.showCreateSymlinkDialog(file, host.pane1);
                            }
                            break;
                        case FileMenuOrder.BATCH_CHMOD: {
                            List<String> permPaths = new ArrayList<>();
                            for (File selectedFile : s.pluginFiles) {
                                permPaths.add(selectedFile.getAbsolutePath());
                            }
                            BatchPermissionsDialog.showBatchChmodChownDialog(host.context, permPaths, () -> {
                                MainFilesMultiSelectOps.clearSelection(host);
                                host.context.reloadCurrentFolder();
                            });
                            break;
                        }
                    }
                    break;
            }
        } catch (Exception e) {
            new ErrorUtil(host.context).showError(e);
        }
    }
}
