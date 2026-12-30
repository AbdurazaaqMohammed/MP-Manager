package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.FolderPinsPort;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.apk.ApkManifestEditor;
import io.github.abdurazaaqmohammed.ui.apk.ApkToolsHandler;
import io.github.abdurazaaqmohammed.ui.files.FileMenuOrder;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.domain.files.FileTypes;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.domain.settings.main.ListPrefsPort;
import io.github.abdurazaaqmohammed.feature.apk.ApkIconHelper;
import io.github.abdurazaaqmohammed.feature.apk.FolderCompiler;
import io.github.abdurazaaqmohammed.ui.apk.InstallUtil;
import io.github.abdurazaaqmohammed.ui.boot.BootInspectManager;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFormat;
import io.github.abdurazaaqmohammed.feature.database.DatabaseOpen;
import io.github.abdurazaaqmohammed.domain.files.BackupOpenPolicy;
import io.github.abdurazaaqmohammed.ui.files.BatchPermissionsDialog;
import io.github.abdurazaaqmohammed.ui.files.EntryDialogs;
import io.github.abdurazaaqmohammed.feature.files.FileOpener;
import io.github.abdurazaaqmohammed.ui.files.SplitDialog;
import io.github.abdurazaaqmohammed.feature.media.BatchImageTools;
import io.github.abdurazaaqmohammed.ui.system.SystemImageMountManager;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.ui.webpreview.integration.WebPreviewActionHandler;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.FileMenuAction;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginThemeRequests;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginTrust;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareArscDialog;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareAxmlActivity;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareDexOptionsDialog;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareHexActivity;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareTextActivity;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareZipDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;
import io.github.abdurazaaqmohammed.ui.files.ChecksumDialogs;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.SwipeTouchListener;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.SplitArchiveUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.text.MimeUtil;



import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Objects;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.ui.network.lan.QuickTransferDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter.MenuSelectionSnapshot;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter.RowMenuState;

/**
 * Builds the long-press row menu model for {@link MainFilesArrayAdapter}.
 * Extracted to keep the adapter within its line-count budget.
 */
final class MainFilesRowMenuHelper {

    private MainFilesRowMenuHelper() {
    }

    static RowMenuState buildRowMenuState(final MainFilesArrayAdapter host, int finalPosition,
                                          File file, ZipEntryInfo entry, String fileName, Object item,
                                          MenuSelectionSnapshot snapshot) {
        Set<Integer> selection = snapshot.positions;
        List<Object> targetItems = new ArrayList<>(selection.size());
        for (int pos : selection) {
            if (pos >= 0 && pos < host.values.length && host.values[pos] != null) targetItems.add(host.values[pos]);
        }
        boolean multi = !selection.isEmpty();
        String direction = host.pane1 ? "->" : "<-";
        boolean canMutate = !host.isInZip || host.archiveMutable;
        List<FileMenuOrder.MenuItem> visibleMenu = new ArrayList<>();
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.COPY, FileMenuOrder.labelFor(host.context, FileMenuOrder.COPY, direction)));
        if (host.isSearchResultsMode && !host.isInZip && !multi && file != null) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.LOCATE_OTHER_PANE,
                    FileMenuOrder.labelFor(host.context, FileMenuOrder.LOCATE_OTHER_PANE, direction)));
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.LOCATE,
                    FileMenuOrder.labelFor(host.context, FileMenuOrder.LOCATE, direction)));
        }
        if (canMutate) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.MOVE, FileMenuOrder.labelFor(host.context, FileMenuOrder.MOVE, direction)));
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.DELETE, FileMenuOrder.labelFor(host.context, FileMenuOrder.DELETE, direction)));
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.RENAME, FileMenuOrder.labelFor(host.context, FileMenuOrder.RENAME, direction)));
            if (!host.isInZip) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.TOOLS,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.TOOLS, direction)));
            }
        }

        final List<String> targetPaths = new ArrayList<>();
        if (multi) {
            for (Object target : targetItems) {
                if (target instanceof File targetFile) targetPaths.add(targetFile.getPath());
                else if (target instanceof ZipEntryInfo targetEntry) targetPaths.add(targetEntry.getFullPath());
            }
        } else {
            if (file != null) targetPaths.add(file.getPath());
            else if (entry != null) targetPaths.add(entry.getFullPath());
        }

        Set<String> disabledIds = new HashSet<>();
        boolean isTargetFolder = host.isTargetOnlyFolder(multi, host.isInZip, file, entry, selection);
        List<File> foldersToPin = new ArrayList<>();
        if (!host.isInZip && isTargetFolder) {
            if (multi) {
                for (Object target : targetItems)
                    if (target instanceof File folder) foldersToPin.add(folder);
            } else if (file != null) foldersToPin.add(file);
        }
        boolean unpin = !foldersToPin.isEmpty();
        for (File folder : foldersToPin) unpin &= host.pinnedFolders.contains(MainFilesArrayAdapter.folderPins().key(folder));
        final boolean removePin = unpin;
        if (!foldersToPin.isEmpty()) visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.PIN_FOLDER,
                host.context.getString(removePin ? R.string.unpin_folder : R.string.pin_folder)));
        if (!host.isInZip && (multi || file != null)) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_CHMOD,
                    FileMenuOrder.labelFor(host.context, FileMenuOrder.BATCH_CHMOD, direction)));
        }
        if (isTargetFolder || (multi && host.selectedTextFiles(selection).size() < 2)) {
            disabledIds.add(FileMenuOrder.OPEN_WITH);
        }
        if (!host.isInZip && host.isSafTarget(multi, file, selection)) {
            disabledIds.add(FileMenuOrder.BATCH_SIGN);
            disabledIds.add(FileMenuOrder.SIGN_FILE);
            disabledIds.add(FileMenuOrder.BATCH_OPT);
            disabledIds.add(FileMenuOrder.BATCH_INSTALL);
            disabledIds.add(FileMenuOrder.BATCH_CROP);
            disabledIds.add(FileMenuOrder.BATCH_EXIF);
            disabledIds.add(FileMenuOrder.BATCH_STRIP_META);
            disabledIds.add(FileMenuOrder.BATCH_CHMOD);
            disabledIds.add(FileMenuOrder.CMD);
        }

        Set<String> manualHidden = host.listPrefs.manuallyHidden();
        boolean allAlreadyHidden = !targetPaths.isEmpty();
        for (String tp : targetPaths) {
            if (!manualHidden.contains(tp)) {
                allAlreadyHidden = false;
                break;
            }
        }
        String hideLabel = allAlreadyHidden ? host.context.getString(R.string.unhide) : host.context.getString(R.string.hide);
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.HIDE, hideLabel));

        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.COMPRESS, FileMenuOrder.labelFor(host.context, FileMenuOrder.COMPRESS, direction)));
        if (!multi && !host.isInZip && file != null && !(file instanceof SafFile) && file.isDirectory()) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.PACK_IMG,
                    FileMenuOrder.labelFor(host.context, FileMenuOrder.PACK_IMG, direction)));
        }
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.PROPERTIES, FileMenuOrder.labelFor(host.context, FileMenuOrder.PROPERTIES, direction)));
        String shareLabel = isTargetFolder ? host.context.getString(R.string.share_zip) : FileMenuOrder.labelFor(host.context, FileMenuOrder.SHARE, direction);
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.SHARE, shareLabel));
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.OPEN_WITH, FileMenuOrder.labelFor(host.context, FileMenuOrder.OPEN_WITH, direction)));
        if (!host.isInZip && !multi && file != null && file.isDirectory()) {
            DatabaseFormat.Kind kind = DatabaseFormat.detect(file).kind;
            if (kind == DatabaseFormat.Kind.REALM
                    || kind == DatabaseFormat.Kind.LEVELDB
                    || kind == DatabaseFormat.Kind.ROCKSDB) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.OPEN_DATABASE,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.OPEN_DATABASE, direction)));
            }
        }
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BOOKMARK, FileMenuOrder.labelFor(host.context, FileMenuOrder.BOOKMARK, direction)));
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMD, FileMenuOrder.labelFor(host.context, FileMenuOrder.CMD, direction)));
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CHECK, FileMenuOrder.labelFor(host.context, FileMenuOrder.CHECK, direction)));
        if (!host.isInZip && !multi && file != null && !(file instanceof SafFile) && !(file instanceof ShizukuFile)
                && file.isFile() && ArchiveBrowseUtil.isBrowsable(file)) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.VERIFY_ARCHIVE,
                    FileMenuOrder.labelFor(host.context, FileMenuOrder.VERIFY_ARCHIVE, direction)));
        }

        if (!host.isInZip) {
            boolean canRestore = false;
            if (multi) {
                canRestore = !selection.isEmpty();
                for (int bp : selection) {
                    if (bp < 0 || bp >= host.values.length || !(host.values[bp] instanceof File f)
                            || !BackupOpenPolicy.isBackupName(f.getName())) {
                        canRestore = false;
                        break;
                    }
                }
            } else if (file != null && BackupOpenPolicy.isBackupName(file.getName())) {
                canRestore = true;
            }
            if (canRestore) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.RESTORE, FileMenuOrder.labelFor(host.context, FileMenuOrder.RESTORE, direction)));
            }
            if (!multi && file != null
                    && FilePropertiesDialog.canCreateSymlinkForTarget(host.context, file, host.pane1, false, false)) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.SYMLINK,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.SYMLINK, direction)));
            }
            if (!multi && file != null && FileTypes.isPlainLocal(file)
                    && ((file.isFile() && file.length() > 0) || file.isDirectory())) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.SPLIT,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.SPLIT, direction)));
            }
            if (multi && selection.size() >= 2) {
                List<File> mergeCandidates = new ArrayList<>(selection.size());
                boolean allLocalRegular = true;
                for (int bp : selection) {
                    if (bp < 0 || bp >= host.values.length || !(host.values[bp] instanceof File candidate)
                            || !candidate.isFile() || !FileTypes.isPlainLocal(candidate)) {
                        allLocalRegular = false;
                        break;
                    }
                    mergeCandidates.add(candidate);
                }
                if (allLocalRegular && SplitArchiveUtil.areMergeableParts(mergeCandidates)) {
                    visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.MERGE_SPLIT,
                            FileMenuOrder.labelFor(host.context, FileMenuOrder.MERGE_SPLIT, direction)));
                }
            }
        }

        if (multi && !host.isInZip) {
            boolean allApks = true;
            for (int bp : selection) {
                if (bp < 0 || bp >= host.values.length) {
                    allApks = false;
                    break;
                }
                Object selected = host.values[bp];
                if (!(selected instanceof File) || !((File) selected).getName().toLowerCase(Locale.ENGLISH).endsWith(".apk")) {
                    allApks = false;
                    break;
                }
            }
            if (allApks) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_SIGN, FileMenuOrder.labelFor(host.context, FileMenuOrder.BATCH_SIGN, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_OPT, FileMenuOrder.labelFor(host.context, FileMenuOrder.BATCH_OPT, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_INSTALL, FileMenuOrder.labelFor(host.context, FileMenuOrder.BATCH_INSTALL, direction)));
            }
            boolean hasImage = false;
            for (int bp : selection) {
                if (bp < 0 || bp >= host.values.length) {
                    continue;
                }
                Object selected = host.values[bp];
                if (selected instanceof File && FileUtils.isImageFile(((File) selected).getName())) {
                    hasImage = true;
                    break;
                }
            }
            if (hasImage) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_CROP, FileMenuOrder.labelFor(host.context, FileMenuOrder.BATCH_CROP, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_EXIF, FileMenuOrder.labelFor(host.context, FileMenuOrder.BATCH_EXIF, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_STRIP_META, FileMenuOrder.labelFor(host.context, FileMenuOrder.BATCH_STRIP_META, direction)));
            }
        }

        if (!multi && !host.isInZip && file != null && !file.isDirectory() && (ArchiveUtil.isSupportedArchive(fileName) || ArchiveBrowseUtil.isBrowsable(file) || ArchiveUtil.isMiuiOrAndroidBackup(file))) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.EXTRACT, FileMenuOrder.labelFor(host.context, FileMenuOrder.EXTRACT, direction)));
        }
        if (!multi && !host.isInZip && file != null && !file.isDirectory() && MainFilesArrayAdapter.isSignableFile(fileName)) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.SIGN_FILE, FileMenuOrder.labelFor(host.context, FileMenuOrder.SIGN_FILE, direction)));
        }

        RecyclerView.Adapter a = ((RecyclerView) host.context.paneView(!host.pane1)).getAdapter();
        Object compareFile1 = null;
        Object compareFile2 = null;
        List<Object> dexCompareItems1 = null;
        List<Object> dexCompareItems2 = null;
        Object[] pair = null;

        if (selection.size() == 2) {
            Iterator<Integer> it = selection.iterator();
            int i1 = it.next();
            int i2 = it.next();
            if (i1 >= 0 && i1 < host.values.length && i2 >= 0 && i2 < host.values.length) {
                Object o1 = host.values[i1];
                Object o2 = host.values[i2];
                if (host.isComparableEntry(o1) && host.isComparableEntry(o2)) {
                    compareFile1 = o1;
                    compareFile2 = o2;
                    pair = new Object[]{o1, o2};
                    List<Object> sameDex1 = host.singleDexItemList(o1);
                    List<Object> sameDex2 = host.singleDexItemList(o2);
                    if (sameDex1 != null && sameDex2 != null) {
                        dexCompareItems1 = sameDex1;
                        dexCompareItems2 = sameDex2;
                        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_DEX, FileMenuOrder.labelFor(host.context, FileMenuOrder.CMP_DEX, direction)));
                    }
                }
            }
        } else if (a instanceof MainFilesArrayAdapter otherPaneAdapter) {
            Set<Integer> otherSelection = MainFilesArrayAdapter.sanitizeSelectionPositions(
                    snapshot.otherPanePositions, otherPaneAdapter.values.length);
            dexCompareItems1 = host.collectDexCompareItems(selection);
            dexCompareItems2 = otherPaneAdapter.collectDexCompareItems(otherSelection);
            if (dexCompareItems1 != null && dexCompareItems2 != null) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_DEX, FileMenuOrder.labelFor(host.context, FileMenuOrder.CMP_DEX, direction)));
            }
            if (selection.size() == 1 && otherSelection.size() == 1) {
                int i1 = selection.iterator().next();
                int i2 = otherSelection.iterator().next();
                if (i1 >= 0 && i1 < host.values.length && i2 >= 0 && i2 < otherPaneAdapter.values.length) {
                    Object o1 = host.values[i1];
                    Object o2 = otherPaneAdapter.values[i2];
                    if (host.isComparableEntry(o1) && host.isComparableEntry(o2)) {
                        compareFile1 = o1;
                        compareFile2 = o2;
                        pair = new Object[]{o1, o2};
                    }
                }
            }
        }

        if (pair != null) {
            Object o1 = pair[0];
            Object o2 = pair[1];
            String name1 = o1 instanceof File ? ((File) o1).getName() : ((ZipEntryInfo) o1).getName();
            String name2 = o2 instanceof File ? ((File) o2).getName() : ((ZipEntryInfo) o2).getName();
            String ext1 = FilenameUtils.getExtension(BackupOpenPolicy.originalName(name1)).toLowerCase(Locale.ROOT);
            String ext2 = FilenameUtils.getExtension(BackupOpenPolicy.originalName(name2)).toLowerCase(Locale.ROOT);
            boolean isZip1 = ext1.equals("zip") || ext1.equals("apk") || ext1.equals("jar");
            boolean isZip2 = ext2.equals("zip") || ext2.equals("apk") || ext2.equals("jar");
            boolean isArsc1 = ext1.equals("arsc") || ext1.equals("apk");
            boolean isArsc2 = ext2.equals("arsc") || ext2.equals("apk");
            if (isZip1 && isZip2) visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_ZIP, FileMenuOrder.labelFor(host.context, FileMenuOrder.CMP_ZIP, direction)));
            if (isArsc1 && isArsc2) visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_ARSC, FileMenuOrder.labelFor(host.context, FileMenuOrder.CMP_ARSC, direction)));
            if (MainFilesArrayAdapter.isAxmlComparable(name1, ext1) && MainFilesArrayAdapter.isAxmlComparable(name2, ext2))
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_AXML, FileMenuOrder.labelFor(host.context, FileMenuOrder.CMP_AXML, direction)));
            if (!isZip1 && !isZip2 && !ext1.equals("arsc") && !ext2.equals("arsc")) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_TEXT, FileMenuOrder.labelFor(host.context, FileMenuOrder.CMP_TEXT, direction)));
                if (o1 instanceof File && o2 instanceof File
                        && !((File) o1).isDirectory() && !((File) o2).isDirectory())
                    visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_HASH, FileMenuOrder.labelFor(host.context, FileMenuOrder.CMP_HASH, direction)));
            }
            boolean hexFile1 = o1 instanceof File
                    ? ((File) o1).isFile()
                    : !((ZipEntryInfo) o1).isDirectory();
            boolean hexFile2 = o2 instanceof File
                    ? ((File) o2).isFile()
                    : !((ZipEntryInfo) o2).isDirectory();
            if (hexFile1 && hexFile2)
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_HEX, FileMenuOrder.labelFor(host.context, FileMenuOrder.CMP_HEX, direction)));
            if (ext1.equals("apk") && ext2.equals("apk")
                    && o1 instanceof File && o2 instanceof File)
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_APK, FileMenuOrder.labelFor(host.context, FileMenuOrder.CMP_APK, direction)));
        }

        final List<File> pluginFiles = new ArrayList<>();
        if (!host.isInZip) {
            if (multi) {
                for (Object target : targetItems) {
                    if (target instanceof File fileTarget) pluginFiles.add(fileTarget);
                }
            } else if (file != null) {
                pluginFiles.add(file);
            }
            if (!pluginFiles.isEmpty()) {
                for (FileMenuAction action : ExtensionRegistry.fileMenuActions()) {
                    if (action == null || action.id() == null) continue;
                    boolean show = false;
                    try {
                        show = action.visibleFor(pluginFiles);
                    } catch (Exception ignored) {
                    }
                    if (show) {
                        String label = action.label() == null || action.label().isEmpty()
                                ? action.id() : action.label();
                        visibleMenu.add(new FileMenuOrder.MenuItem(action.id(), label));
                    }
                }
            }
        }

        final List<ExternalActions.Entry> externalFileEntries = new ArrayList<>();
        final List<Uri> externalFileUris;
        if (!host.isInZip && !pluginFiles.isEmpty()) {
            List<Uri> staged = ExternalActions.stageUris(host.context, pluginFiles);
            if (staged != null && staged.size() == pluginFiles.size()) {
                for (ExternalActions.Entry e : ExternalActions.fileEntries(host.context, pluginFiles)) {
                    if (e == null || e.id == null) continue;
                    externalFileEntries.add(e);
                    String label = e.title == null || e.title.isEmpty() ? e.id : e.title;
                    visibleMenu.add(new FileMenuOrder.MenuItem(e.id, label));
                }
            }
            externalFileUris = staged;
        } else {
            externalFileUris = null;
        }

        ProjectStructureReport webPreviewReport = null;
        if (!multi && !host.isInZip && file != null && file.canRead() && WebProjectDetector.isQuickCandidate(file)) {
            webPreviewReport = WebProjectDetector.detectSync(file);
            if (webPreviewReport != null && webPreviewReport.isPreviewable()) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.WEB_PREVIEW_OPEN,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.WEB_PREVIEW_OPEN, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.WEB_PREVIEW_PROJECT,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.WEB_PREVIEW_PROJECT, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.WEB_PREVIEW_ADD_LIBRARY,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.WEB_PREVIEW_ADD_LIBRARY, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.WEB_PREVIEW_INSPECT,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.WEB_PREVIEW_INSPECT, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.WEB_PREVIEW_REFRESH,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.WEB_PREVIEW_REFRESH, direction)));
            }
        }

        String decompiledApkBuildType = null;
        if (!multi && !host.isInZip && file != null && !(file instanceof SafFile) && file.isDirectory() && file.canRead()) {
            decompiledApkBuildType = MainActivity.detectDecompiledApkBuildType(file);
            if (decompiledApkBuildType != null) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.COMPILE,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.COMPILE, direction)));
            } else if (FolderCompiler.isResourceFolder(file)) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.COMPILE_RES,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.COMPILE_RES, direction)));
            } else if (FolderCompiler.isSmaliFolder(file)) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.COMPILE_SMALI,
                        FileMenuOrder.labelFor(host.context, FileMenuOrder.COMPILE_SMALI, direction)));
            }
        }

        Set<String> longPressIds = new HashSet<>();
        if (!host.isInZip && !pluginFiles.isEmpty()) {
            longPressIds.add(FileMenuOrder.COPY);
            longPressIds.add(FileMenuOrder.MOVE);
            boolean allPlainFiles = true;
            for (File selectedFile : pluginFiles) {
                // SAF, Shizuku, root and remote rows cannot be streamed by the
                // LAN sender directly, so they must not advertise quick transfer.
                if (!selectedFile.isFile() || !FileTypes.isPlainLocal(selectedFile)) {
                    allPlainFiles = false;
                    break;
                }
            }
            // Share long-press is the MT Quick transfer shortcut; folders have
            // to go through Compress/Share instead.
            if (allPlainFiles) longPressIds.add(FileMenuOrder.SHARE);
        }

        return new RowMenuState(finalPosition, file, entry, fileName, item, multi, visibleMenu, disabledIds,
                longPressIds, targetPaths, allAlreadyHidden, foldersToPin, removePin, pluginFiles,
                externalFileEntries, externalFileUris, compareFile1, compareFile2,
                dexCompareItems1, dexCompareItems2, webPreviewReport, decompiledApkBuildType,
                selection, targetItems);
    }
}
