package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.ui.main.LeaveArchiveOps;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.apk.ApkInfoFormatRules;
import io.github.abdurazaaqmohammed.domain.files.FolderPinsPort;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.apk.ApkManifestEditor;
import io.github.abdurazaaqmohammed.ui.apk.ApkToolsHandler;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.domain.files.FileTypes;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.domain.settings.main.ListPrefsPort;
import io.github.abdurazaaqmohammed.ui.apk.InstallUtil;
import io.github.abdurazaaqmohammed.ui.boot.BootInspectManager;
import io.github.abdurazaaqmohammed.ui.database.DatabaseOpen;
import io.github.abdurazaaqmohammed.domain.files.BackupOpenPolicy;
import io.github.abdurazaaqmohammed.ui.files.BatchPermissionsDialog;
import io.github.abdurazaaqmohammed.ui.files.EntryDialogs;
import io.github.abdurazaaqmohammed.ui.files.SplitDialog;
import io.github.abdurazaaqmohammed.ui.media.BatchImageTools;
import io.github.abdurazaaqmohammed.ui.system.PackImageDialog;
import io.github.abdurazaaqmohammed.ui.system.SystemImageMountManager;
import io.github.abdurazaaqmohammed.ui.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.ui.webpreview.integration.WebPreviewActionHandler;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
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
import io.github.abdurazaaqmohammed.ui.main.FileIconLoader;
import io.github.abdurazaaqmohammed.ui.main.ArchiveIntegrityDialog;
import io.github.abdurazaaqmohammed.ui.main.CommandHelper;
import io.github.abdurazaaqmohammed.ui.main.FileOperationsHelper;
import io.github.abdurazaaqmohammed.ui.main.FilePropertiesDialog;
import io.github.abdurazaaqmohammed.ui.main.FileRowStyle;
import io.github.abdurazaaqmohammed.ui.main.FileMenuDialog;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;
import io.github.abdurazaaqmohammed.ui.files.ChecksumDialogs;
import io.github.abdurazaaqmohammed.ui.files.FileMenuOrder;
import io.github.abdurazaaqmohammed.ui.main.SwipeTouchListener;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.text.MimeUtil;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.feature.apk.FolderCompiler;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFormat;
import io.github.abdurazaaqmohammed.feature.files.FileEncryptionTool;
import io.github.abdurazaaqmohammed.feature.files.FileToolsActions;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.files.BookmarkShortcutDialog;
import io.github.abdurazaaqmohammed.ui.files.FileEncryptionDialog;
import io.github.abdurazaaqmohammed.ui.files.FileToolsDialog;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.SplitArchiveUtil;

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
public class MainFilesArrayAdapter extends RecyclerView.Adapter<MainFilesArrayAdapter.ViewHolder> {
    /** Pane folder pins through the domain port. */
    static FolderPinsPort folderPins() {
        return UiPortsFiles.folderPins();
    }

    /** Upper bound for plugin-supplied result text shown to the user. */

    final MainActivity context;
    public final Object[] values;
    public final boolean isInZip;
    public final String currentZipPath;
    /**
     * True when the browsed archive is a zip-family container whose entries can
     * be rewritten in place. 7z/rar/tar are browse-only, so mutating menu items
     * are hidden inside them.
     */
    public final boolean archiveMutable;
    boolean isSearchResultsMode = false;
    public void setSearchResultsMode(boolean mode) {
        this.isSearchResultsMode = mode;
    }
    public boolean isSearchResultsMode() {
        return isSearchResultsMode;
    }
    public final boolean pane1; //THIS IS WHETHER THE ADAPTER IS FOR PANE 1 OR 2 NOT THE LAST CLICKED PANE
    private final DialogUtil dialogUtil;
    private final UIHelper uiHelper;
    private final FileIconLoader iconLoader;
    private final ApkManifestEditor manifestEditor;
    private final ChecksumDialogs checksumDialogs;
    private final ArchiveIntegrityDialog archiveIntegrityDialog;
    final FilePropertiesDialog propertiesDialog;
    final FileOperationsHelper fileOps;
    public FileOperationsHelper getFileOperations() {
        return fileOps;
    }
    private final ApkToolsHandler apkTools;
    private final CommandHelper commandHelper;
    private final BatchImageTools batchImages;
    private final FileOpener fileOpener;
    public FileOpener getFileOpener() {
        return fileOpener;
    }
    private final EntryDialogs entryDialogs;
    final ListPrefsPort listPrefs;

    /** Row metrics snapshotted once: bind previously re-read prefs per row. */
    private final FileRowStyle rowStyle;
    /** Memoized isDir per listing (one adapter instance == one listing). */
    private final Map<String, Boolean> dirMemo = new HashMap<>();
    final Set<String> pinnedFolders;
    public void setMultiSelectMode(boolean multiSelectMode) {
        context.multiSelect.setMultiSelectModeUI(isMultiSelectMode = multiSelectMode);
    }
    private boolean isMultiSelectMode = false;
    public boolean isMultiSelectMode() {
        return isMultiSelectMode;
    }
    public final Set<Integer> selectedPositions = new HashSet<>();
    private Integer rangeStartPosition = null;
    public void restoreSelection(Set<Integer> positions) {
        if (positions != null && !positions.isEmpty()) {
            Set<Integer> valid = sanitizeSelectionPositions(positions, values.length);
            selectedPositions.clear();
            selectedPositions.addAll(valid);
            isMultiSelectMode = !valid.isEmpty();
            notifyDataSetChanged();
        }
    }

    /** Filters restored or recorded selection indices to rows that exist in this listing. */
    static Set<Integer> sanitizeSelectionPositions(Collection<Integer> positions, int valuesLength) {
        Set<Integer> valid = new TreeSet<>();
        if (positions == null || valuesLength <= 0) return valid;
        for (Integer position : positions) {
            if (position != null && position > 0 && position < valuesLength) {
                valid.add(position);
            }
        }
        return valid;
    }

    /** Immutable selection and position snapshot taken on the UI thread for menu building. */
    static final class MenuSelectionSnapshot {
        final Set<Integer> positions;
        final Set<Integer> otherPanePositions;

        MenuSelectionSnapshot(Set<Integer> positions, Set<Integer> otherPanePositions) {
            this.positions = Collections.unmodifiableSet(new TreeSet<>(positions));
            this.otherPanePositions = Collections.unmodifiableSet(new HashSet<>(otherPanePositions));
        }
    }

    private MenuSelectionSnapshot captureMenuSelection() {
        Set<Integer> other = new HashSet<>();
        try {
            RecyclerView otherView = context.paneView(!pane1);
            if (otherView != null && otherView.getAdapter() instanceof MainFilesArrayAdapter otherAdapter) {
                other.addAll(otherAdapter.selectedPositions);
            }
        } catch (RuntimeException ignored) {
        }
        return new MenuSelectionSnapshot(sanitizeSelectionPositions(selectedPositions, values.length), other);
    }

    /** Target of the synthetic ".." row, resolved once per listing. */
    private final File upFile;
    private final File upZipFile;
    private final String upZipPath;

    public File getUpZipFile() { return upZipFile; }

    public boolean isParentDisplayedOnScreen() {
        try {
            RecyclerView otherPane = context.paneView(!pane1);
            if (otherPane == null || otherPane.getVisibility() != View.VISIBLE) return false;
            RecyclerView.Adapter<?> otherAdapter = otherPane.getAdapter();
            if (!(otherAdapter instanceof MainFilesArrayAdapter other)) return false;

            if (isInZip) {
                if (upZipFile == null) return false;
                if (upZipPath == null) {
                    if (!other.isInZip) {
                        File otherFolder = context.paneFolder(!pane1);
                        return otherFolder != null && otherFolder.equals(upZipFile.getParentFile());
                    }
                } else {
                    if (other.isInZip && Objects.equals(other.upZipFile, upZipFile)) {
                        String otherPath = other.currentZipPath != null ? other.currentZipPath : "";
                        String targetPath = upZipPath != null ? upZipPath : "";
                        return Objects.equals(otherPath, targetPath);
                    }
                }
            } else {
                File current = context.paneFolder(pane1);
                File target = upFile;
                if (BootInspectManager.isBootInspectFolder(current)) {
                    File resolved = BootInspectManager.getParentOrImageOrigin(current);
                    if (resolved != null) target = resolved;
                }
                if (target == null) return false;
                if (!other.isInZip) {
                    File otherFolder = context.paneFolder(!pane1);
                    return otherFolder != null && otherFolder.equals(target);
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    public boolean goUp() {
        return goUp(false);
    }

    public boolean goUpOnBack() {
        return goUp(!isParentDisplayedOnScreen());
    }

    /** Parent folder / parent archive location the ".." row navigates to. */
    public boolean goUp(boolean blink) {
        context.clearGreen(pane1);
        context.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
        if (isSearchResultsMode) {
            Haptics.perform(context.getWindow().getDecorView(), Haptics.Event.NAVIGATION);
            context.clearSearchResults(pane1);
            return true;
        }
        if (isInZip) {
            if (upZipFile == null) return false;
            Haptics.perform(context.getWindow().getDecorView(), Haptics.Event.NAVIGATION);
            if (upZipPath == null) {
                final String exitedName = upZipFile.getName();
                LeaveArchiveOps.leaveArchive(context, upZipFile, pane1, blink ? exitedName : null);
            } else {
                String currentPath = currentZipPath != null ? currentZipPath : "";
                String clean = currentPath.endsWith("/") ? currentPath.substring(0, currentPath.length() - 1) : currentPath;
                int slash = clean.lastIndexOf('/');
                final String exitedName = slash >= 0 ? clean.substring(slash + 1) : clean;
                context.loadZipFolderInPane(upZipFile, upZipPath, pane1, true);
                if (blink && !exitedName.isEmpty()) context.locateDiffOps.focusAndBlinkItem(pane1, exitedName);
            }
            return true;
        }
        File current = context.paneFolder(pane1);
        File target = upFile;
        boolean virtualOriginResolved = false;
        if (BootInspectManager.isBootInspectFolder(current)) {
            BootInspectManager.checkAndRepackIfNeeded(context, current, pane1);
            if (BootInspectManager.navigateExitIfRoot(context, current, pane1)) return true;
            File resolved = BootInspectManager.getParentOrImageOrigin(current);
            if (resolved != null) { target = resolved; virtualOriginResolved = true; }
        } else if (SystemImageMountManager.isMountedFolder(current)) {
            if (SystemImageMountManager.navigateExitIfRoot(context, current, pane1)) return true;
            File resolved = SystemImageMountManager.getParentOrImageOrigin(current);
            if (resolved != null && !resolved.equals(current.getParentFile())) {
                target = resolved;
                virtualOriginResolved = true;
                SystemImageMountManager.checkUnmountOnExit(context, current);
            }
        }
        if (target == null && current != null) {
            target = current.getParentFile();
        }
        if (target == null || target.equals(current)) {
            return false;
        }
        if (!virtualOriginResolved && !(current instanceof SafFile)) {
            PrivilegeManager.Backend backend = PrivilegeManager.Files.fileBackend(context);
            boolean rootBrowse = backend == PrivilegeManager.Backend.ROOT;
            String targetPath = target.getAbsolutePath();
            // Android/data, Android/obb and Android/media are traverse-only
            // under scoped storage: File.canRead() is always false for them,
            // yet the folder loader lists them fine (Shizuku/top-level path).
            // Treating them as unreadable here silently killed Back navigation
            // out of <pkg>/cache and friends. The loader's own eligibility
            // check (isTopLevel) is the source of truth instead of canRead.
            boolean loaderListable = backend != PrivilegeManager.Backend.NONE
                    && PrivilegeManager.Shizuku.isTopLevel(targetPath);
            boolean shizukuAllowed = backend == PrivilegeManager.Backend.SHIZUKU
                    && PathGuards.isShizukuUpTarget(targetPath, PrivilegeManager.Shizuku.isAllowed(targetPath));
            // canRead() is a FUSE stat on privileged backends and its result
            // is ignored by canStepUpTo exactly when rootBrowse, loaderListable,
            // or (shizukuAllowed && target != "/storage") — skip the call there
            // ("/storage" is the one target where the guard does consult it).
            boolean targetCanRead = false;
            if (rootBrowse || loaderListable
                    || (shizukuAllowed && !"/storage".equals(PathGuards.normalizePath(targetPath)))) {
                targetCanRead = true;
            } else {
                try { targetCanRead = target.canRead(); } catch (Exception ignored) {}
            }
            String currentPath = current != null ? current.getAbsolutePath() : null;
            if (!PathGuards.canStepUpTo(currentPath, targetPath,
                    rootBrowse, targetCanRead || loaderListable, shizukuAllowed)) {
                return false;
            }
        }
        Haptics.perform(context.getWindow().getDecorView(), Haptics.Event.NAVIGATION);
        final String exitedName = current != null ? current.getName() : null;
        context.loadFolderInPaneAsync(target, pane1, true, () -> {
            if (blink && exitedName != null) {
                context.locateDiffOps.focusAndBlinkItem(pane1, exitedName);
            }
        });
        return true;
    }

    /** True when the row at {@code position} is the synthetic parent entry. */
    public boolean isUpRow(int position) {
        return position == 0;
    }

    private static final int GREEN_NAME = 0xFF7ED957;

    public int findPositionByName(String name) {
        if (name == null) return -1;
        for (int i = 0; i < values.length; i++) {
            if (isUpRow(i)) continue;
            Object o = values[i];
            String n = null;
            if (o instanceof File) n = ((File) o).getName();
            else if (o instanceof ZipEntryInfo) n = ((ZipEntryInfo) o).getName();
            if (name.equals(n)) return i;
        }
        return -1;
    }

    private static Object[] getNewValues(Object[] values, File parentFile) {
        Object[] letUpDir = new File[values.length + 1];
        letUpDir[0] = parentFile;
        System.arraycopy(values, 0, letUpDir, 1, values.length);
        return letUpDir;
    }

    private File[] getOldValues() {
        int newLength = values.length - 1;
        File[] oldValues = new File[newLength];
        System.arraycopy(values, 1, oldValues, 0, newLength);
        return oldValues;
    }

    /** Entries currently shown (including the up-dir at index 0), for callers that must not re-list. */
    public File[] getShownFiles() {
        if (!(values instanceof File[])) return null;
        return (File[]) values;
    }

    /**
     * Directory test that also works for root-only paths. A plain
     * {@link File} wrapping e.g. {@code /data/data/...} reports neither
     * directory nor file (the app uid cannot stat it), which previously made
     * the ".." entry fall into the open-as-file branch and fail in
     * {@code PrivilegeManager.Root.streamFromRoot}. Ask the elevated backend instead.
     */
    private boolean isDir(File f) {
        if (f instanceof RootFile rf) return rf.isDirectory();
        try {
            return f != null && f.isDirectory();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Symlink detection for the row badge. Shizuku listings carry the flag
     * from ls; plain listings compare the canonical path (java File follows
     * links for isDirectory/isFile, so this is display-only there).
     */
    static boolean isSymlink(File f) {
        if (f == null) return false;
        if (f instanceof ShizukuFile sf) return sf.isLink();
        if (f instanceof RootFile rf) return rf.isLink();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                return Files.isSymbolicLink(f.toPath());
            }
            File parent = f.getParentFile();
            String parentCanonical = parent != null ? parent.getCanonicalPath() : "";
            File inCanonicalParent = new File(parentCanonical, f.getName());
            return !inCanonicalParent.getCanonicalPath().equals(inCanonicalParent.getAbsolutePath());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Last resort for a path the app cannot stat (RootFile/ShizukuFile carry the
     * type from their listing, so this is rarely needed). Only the active
     * backend is consulted, and only when the row is actually opened - doing it
     * during bind spawned a shell per row on listings the app cannot stat.
     */
    private boolean resolveDirViaBackend(File f) {
        if (f == null) return false;
        // Provider documents carry their real type; a shell stat on their
        // synthetic path would answer for a file that does not exist.
        if (f instanceof SafFile) return f.isDirectory();
        try {
            String path = f.getAbsolutePath();
            PrivilegeManager.Backend backend = PrivilegeManager.Files.fileBackend(context);
            if (backend == PrivilegeManager.Backend.ROOT) {
                return PrivilegeManager.Files.isDirectory(context, path);
            }
            if (backend == PrivilegeManager.Backend.SHIZUKU) {
                return PrivilegeManager.Shizuku.isDirectory(context, path);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * Opens a row: navigate when it is a folder, open it otherwise. Restricted
     * paths are classified off the UI thread so a tap never blocks on a shell.
     */
    private void handleRowClick(final File f, final String fileName) {
        if (f == null) return;
        if (isDirCached(f)) {
            Haptics.perform(context.getWindow().getDecorView(), Haptics.Event.NAVIGATION);
            context.clearGreen(pane1);
            context.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
            context.loadFolderInPaneAsync(f, pane1);
            return;
        }
        if (f.isFile()) {
            context.clearGreen(pane1);
            context.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
            if (!isSearchResultsMode) {
                context.paneStateOps.setCurrentFolder(f.getParentFile(), getOldValues());
            }
            fileOpener.handleFileClick(f, fileName);
            return;
        }
        String path = f.getAbsolutePath();
        if ("/".equals(path)) {
            context.clearGreen(pane1);
            context.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
            context.loadFolderInPaneAsync(f, pane1);
            return;
        }
        if ((f instanceof RootFile rf && rf.hasRootStat())
                || (f instanceof ShizukuFile sf && sf.hasStat())) {
            // Listing already resolved directory/file/symlink target status; avoid a second backend fork.
            context.clearGreen(pane1);
            context.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
            context.loadFolderInPaneAsync(f, pane1);
            return;
        }
        AppExecutors.io().execute(() -> {
            final boolean dir = resolveDirViaBackend(f);
            context.handler.post(() -> {
                try {
                    context.clearGreen(pane1);
                    context.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
                    if (dir) {
                        context.loadFolderInPaneAsync(f, pane1);
                    } else if (f.isFile() || PrivilegeManager.Files.isFile(context, path)) {
                        if (!isSearchResultsMode) {
                            context.paneStateOps.setCurrentFolder(f.getParentFile(), getOldValues());
                        }
                        fileOpener.handleFileClick(f, fileName);
                    } else {
                        // Neither confirmed file nor confirmed dir; retry as folder navigation
                        context.loadFolderInPaneAsync(f, pane1);
                    }
                } catch (Exception ignored) {
                }
            });
        });
    }

    public MainFilesArrayAdapter(MainActivity context, Object[] values, Object parent, boolean pane1, boolean isInZip,
            String currentZipPath) {
        this(context, values, parent, pane1, isInZip, currentZipPath, false);
    }

    public MainFilesArrayAdapter(MainActivity context, Object[] values, Object parent, boolean pane1, boolean isInZip,
            String currentZipPath, boolean archiveMutable) {
        pinnedFolders = folderPins().load();
        final File[] prefetchChildren;
        if (!isInZip) {
            File[] sorted = Arrays.copyOf(values, values.length, File[].class);
            folderPins().sort(sorted, pinnedFolders);
            this.values = getNewValues(sorted, (File) parent);
            prefetchChildren = sorted;
        } else {
            this.values = values;
            prefetchChildren = null;
        }
        this.context = context;
        this.pane1 = pane1;
        this.isInZip = isInZip;
        this.currentZipPath = currentZipPath;
        // Row 0 is the synthetic ".." entry. Remember where it goes instead of
        // re-deriving it from the row value on every click, so navigating up can
        // never depend on the row's File/ZipEntryInfo type.
        if (isInZip) {
            ZipEntryInfo up = (parent instanceof ZipEntryInfo ze) ? ze : null;
            this.upZipPath = up != null ? up.getFullPath() : null;
            this.upZipFile = up != null ? up.getZipFile() : null;
            this.upFile = null;
            this.archiveMutable = archiveMutable;
        } else {
            this.upFile = (File) parent;
            this.upZipFile = null;
            this.upZipPath = null;
            this.archiveMutable = false;
        }
        this.rowStyle = new FileRowStyle(context);
        dialogUtil = context.dialogUtil;
        uiHelper = context.uiHelper;
        iconLoader = new FileIconLoader(context, isInZip);
        if (prefetchChildren != null) {
            iconLoader.prefetchListingSizes(prefetchChildren);
        }
        manifestEditor = new ApkManifestEditor(context, dialogUtil, uiHelper);
        listPrefs = UiPortsPrefs.listPrefs();
        checksumDialogs = new ChecksumDialogs(context, dialogUtil);
        archiveIntegrityDialog = new ArchiveIntegrityDialog(context, dialogUtil);
        propertiesDialog = new FilePropertiesDialog(context, dialogUtil, checksumDialogs);
        fileOps = new FileOperationsHelper(context, dialogUtil, this);
        apkTools = new ApkToolsHandler(context, dialogUtil, uiHelper, pane1, manifestEditor);
        commandHelper = new CommandHelper(context);
        batchImages = new BatchImageTools(context, dialogUtil,
                new BatchImageTools.Selection() {
                    @Override
                    public List<File> selectedImages() {
                        List<File> out = new ArrayList<>();
                        for (int p : selectedPositions) {
                             Object o = MainFilesArrayAdapter.this.values[p];
                            if (o instanceof File f) {
                                if (f.isFile() && FileUtils.isImageFile(f.getName())) out.add(f);
                            }
                        }
                        return out;
                    }

                    @Override
                    public List<File> selectedJpegs() {
                        List<File> out = new ArrayList<>();
                        for (File f : selectedImages()) {
                            if (BatchImageTools.isJpegPath(f.getName())) out.add(f);
                        }
                        return out;
                    }
                },
                doneText -> {
                    clearSelection();
                    context.loadFolderInPane(context.paneFolder(pane1), pane1);
                    feedback( doneText);
                });
        fileOpener = new FileOpener(context, dialogUtil, pane1, apkTools, checksumDialogs, fileOps);
        entryDialogs = new EntryDialogs(context, dialogUtil, pane1, fileOps,
                new EntryDialogs.State() {
                    @Override
                    public Object[] values() {
                        // Use the adapter field, not the constructor parameter
                        return MainFilesArrayAdapter.this.values;
                    }

                    @Override
                    public Set<Integer> selectedPositions() {
                        return selectedPositions;
                    }

                    @Override
                    public boolean isInZip() {
                        return isInZip;
                    }

                    @Override
                    public String currentZipPath() {
                        return currentZipPath;
                    }

                    @Override
                    public void clearSelection() {
                        MainFilesArrayAdapter.this.clearSelection();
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

    /** Reloads cached row metrics, date format, and permission display after Settings changes. */
    public void reloadDisplayPrefs() {
        rowStyle.reload();
        iconLoader.reloadDisplayPrefs();
        notifyDataSetChanged();
    }

    /** Cancels pending icon/size loads; MainActivity calls this on navigation. */
    public void cancelIconLoader() {
        if (iconLoader != null) {
            iconLoader.cancel();
        }
    }

    /** Local directory test, memoized per listing. Never shells out. */
    private boolean isDirCached(File f) {
        if (f == null) return false;
        String key;
        try {
            key = f.getAbsolutePath();
        } catch (Exception ignored) {
            return isDir(f);
        }
        Boolean cached = dirMemo.get(key);
        if (cached != null) return cached;
        boolean result = isDir(f);
        try {
            dirMemo.put(key, result);
        } catch (Exception ignored) {
        }
        return result;
    }

    public void openWithForFile(File file, String fileName) {
        fileOpener.openWithForFile(file, fileName);
    }

    /** Zip-aware variant so editors launched from an archive know the entry's source. */
    public void openWithForFile(File file, String fileName, File zipFile, String zipEntryPath) {
        fileOpener.openWithForFile(file, fileName, zipFile, zipEntryPath);
    }

    @Override
    public int getItemCount() { return values.length; }

    public Object getItem(int position) { return values[position]; }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView fileNameView, fileDateView;
        final ImageView fileIconView, appBadgeView, pinView;
        final int defaultNameColor;
        // Avoid invalidating the background on every bind.
        int appliedBackgroundColor = -2;
        View.OnClickListener boundClickListener;
        View.OnLongClickListener boundLongClickListener;
        SwipeTouchListener touchListener;
        /**
         * Position of the last completed bind. {@link ViewHolder#getBindingAdapterPosition()}
         * answers NO_POSITION while a row is momentarily detached, which silently
         * dropped swipes on the first render of a freshly opened folder.
         */
        int lastBoundPosition = RecyclerView.NO_POSITION;

        ViewHolder(View v) {
            super(v);
            fileNameView = v.findViewById(R.id.fileName);
            fileIconView = v.findViewById(R.id.fileIcon);
            appBadgeView = v.findViewById(R.id.appBadge);
            pinView = v.findViewById(R.id.rowFolderPin);
            fileDateView = v.findViewById(R.id.fileDate);
            int color;
            try {
                color = fileNameView.getCurrentTextColor();
            } catch (Exception e) {
                color = 0xFFFFFFFF;
            }
            defaultNameColor = color;
        }
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ViewHolder holder = new ViewHolder(
                LayoutInflater.from(context).inflate(R.layout.list_file, parent, false));
        // One gesture detector per row view instead of per bind: building one
        // allocated a GestureDetector and two interpolators on every bind.
        holder.touchListener = new SwipeTouchListener(
                context,
                v -> {
                    View.OnClickListener l = holder.boundClickListener;
                    if (l != null) l.onClick(v);
                },
                v -> {
                    View.OnLongClickListener l = holder.boundLongClickListener;
                    return l != null && l.onLongClick(v);
                },
                () -> {
                    int live = holder.getBindingAdapterPosition();
                    return live != RecyclerView.NO_POSITION ? live : holder.lastBoundPosition;
                },
                MainFilesArrayAdapter.this,
                pane1 ? 1 : 2);
        holder.itemView.setOnTouchListener(holder.touchListener);
        return holder;
    }

    /**
     * Shared runner for external (out-of-process) file actions, used by the
     * file menu (legacy actions and filemenu.extra hooks alike) and by the
     * ELF options dialog (dialog.elf.extra hooks). Grants are intent-only:
     * READ flags on the request plus the data/ClipData URIs; Android manages
     * the one-shot grant lifetime and no persistent package grant is made, so
     * no raw path ever crosses the boundary. Dispatch always goes through
     * {@link ExternalActions#intent} so hook entries carry their own public
     * action plus plugin/hook/contract and theme extras, and an optional
     * theme request in the result is surfaced by the parent handler.
     */
    public static void runExternalFileAction(MainActivity context,
                                             ExternalActions.Entry entry,
                                             List<File> files, List<Uri> uris,
                                             Runnable onResultCleanup) {
        Runnable cleanup = () -> {
            if (onResultCleanup != null) {
                try { onResultCleanup.run(); } catch (Exception ignored) {}
            }
        };
        try {
            if (context == null || context.isFinishing() || context.isDestroyed()
                    || entry == null || entry.plugin == null
                    || files == null || files.isEmpty() || files.size() > 64
                    || uris == null || uris.size() != files.size()) {
                cleanup.run();
                return;
            }
            Intent intent = ExternalActions.intent(context, entry,
                    PluginContracts.ACTION_FILE_MENU);
            ArrayList<String> names = new ArrayList<>();
            for (File f : files) names.add(f.getName());
            intent.putStringArrayListExtra(PluginContracts.EXTRA_FILE_NAMES, names);
            String mime = context.getContentResolver().getType(uris.get(0));
            if (mime == null) mime = "application/octet-stream";
            intent.setDataAndType(uris.get(0), mime);
            intent.putExtra(PluginContracts.EXTRA_MIME, mime);
            ClipData clip = ClipData.newRawUri("files", uris.get(0));
            for (int i = 1; i < uris.size(); i++) clip.addItem(new ClipData.Item(uris.get(i)));
            intent.setClipData(clip);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            PluginTrust.ensureTrusted(context, entry.plugin, () ->
                    context.externalLaunchOps.launchExternalFile(intent, result -> {
                        try {
                            Intent data = result == null ? null : result.getData();
                            if (result != null && result.getResultCode() == Activity.RESULT_OK) {
                                PluginThemeRequests.handle(context, entry, data);
                            }
                            String msg = data == null ? null : data.getStringExtra(
                                    PluginContracts.EXTRA_MESSAGE);
                            if (msg == null || msg.isEmpty()) {
                                msg = result != null
                                        && result.getResultCode() == Activity.RESULT_OK
                                        ? "Done" : "Cancelled";
                            }
                            if (!context.isFinishing() && !context.isDestroyed()) {
                                MpFeedback.show(context, ApkInfoFormatRules.defaultInstance.boundedPluginMessage(msg),
                                        context.findViewById(R.id.bottomBar));
                            }
                        } catch (Exception ignored) {
                        } finally {
                            cleanup.run();
                        }
                    }), cleanup);
        } catch (Exception ignored) {
            cleanup.run();
        }
    }

    /** Four-arg convenience for callers without result cleanup. */
    public static void runExternalFileAction(MainActivity context,
                                             ExternalActions.Entry entry,
                                             List<File> files, List<Uri> uris) {
        runExternalFileAction(context, entry, files, uris, null);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        final View convertView = holder.itemView;
        // Point the row's gesture detector at this adapter before anything can
        // dispatch, so a recycled row never drives the adapter it was created for.
        if (holder.touchListener != null) holder.touchListener.rebind(this, pane1 ? 1 : 2);
        position = holder.getBindingAdapterPosition();
        if (position < 0 || position >= values.length) return;
        holder.lastBoundPosition = position;
        Object item = values[position];
        File file;
        ZipEntryInfo entry;
        String fileName;

        holder.fileNameView.setText("");
        holder.fileDateView.setText("");
        holder.fileIconView.setImageDrawable(null);
        if (holder.appBadgeView != null) {
            holder.appBadgeView.setImageDrawable(null);
            holder.appBadgeView.setVisibility(View.GONE);
            holder.appBadgeView.setTag(null);
        }

        rowStyle.apply(convertView, holder.fileNameView, holder.fileIconView);

        if (isInZip) {
            entry = (ZipEntryInfo) item;
            iconLoader.setupZipEntryView(entry, holder.fileIconView, holder.fileDateView);
            file = null;
            FileNameTextView.setFileName(holder.fileNameView, fileName = entry.getName(), entry.isDirectory());
            if (holder.appBadgeView != null) holder.appBadgeView.setVisibility(View.GONE);
        } else {
            entry = null;
            file = (File) item;
            FileNameTextView.setFileName(
                    holder.fileNameView,
                    fileName = (position == 0 ? ".." : file.getName()),
                    position == 0 || isDirCached(file));
            if (position == 0) {
                iconLoader.setupUpView(holder.fileIconView, holder.fileDateView);
                if (holder.appBadgeView != null) holder.appBadgeView.setVisibility(View.GONE);
            } else {
                iconLoader.setupFileView(file, holder.fileIconView, holder.fileDateView);
                if (isSearchResultsMode) {
                    holder.fileDateView.setVisibility(View.VISIBLE);
                    // getParent() of a SafFile is the percent-encoded synthetic path;
                    // show the decoded document location instead.
                    File parentFile = file.getParentFile();
                    holder.fileDateView.setText(parentFile != null ? SafFile.displayPathOf(parentFile) : "");
                    if (holder.appBadgeView != null) {
                        holder.appBadgeView.setImageResource(R.drawable.ic_link_24);
                        holder.appBadgeView.setVisibility(View.VISIBLE);
                    }
                } else if (holder.appBadgeView != null) {
                    if (isSymlink(file)) {
                        holder.appBadgeView.setImageResource(R.drawable.ic_link_24);
                        holder.appBadgeView.setVisibility(View.VISIBLE);
                    } else if (file.getParent() != null) {
                        iconLoader.requestRowBadge(file, holder.appBadgeView, file.getParent());
                    } else {
                        holder.appBadgeView.setVisibility(View.GONE);
                    }
                }
            }
        }

        boolean selected = selectedPositions.contains(position);
        // colorSecondaryContainer is the Material 3 selected-row color: a soft
        // tint that keeps the row's normal text readable in every theme,
        // unlike the previous Color.DKGRAY which swallowed dark text in the
        // light theme.
        int background = selected ? MaterialColors.getColor(convertView,
                com.google.android.material.R.attr.colorSecondaryContainer, Color.TRANSPARENT)
                : Color.TRANSPARENT;
        if (holder.appliedBackgroundColor != background) {
            convertView.setBackgroundColor(background);
            holder.appliedBackgroundColor = background;
        }
        try {
            Integer diffColor = context.locateDiffOps.getDiffColor(pane1, fileName);
            if (diffColor != null) {
                holder.fileNameView.setTextColor(diffColor);
            } else if (context.locateDiffOps.isGreen(pane1, fileName)) {
                holder.fileNameView.setTextColor(GREEN_NAME);
            } else {
                holder.fileNameView.setTextColor(holder.defaultNameColor);
            }
        } catch (Exception ignored) {}
        boolean isHidden = false;
        if (position > 0) {
            if (file != null) {
                // Name check covers File/RootFile/ShizukuFile isHidden() (all
                // name-based); SafFile.isHidden() is always false. Dropping
                // the call avoids a redundant per-row check.
                isHidden = file.getName().startsWith(".") || listPrefs.manuallyHidden().contains(file.getPath());
            } else if (entry != null) {
                isHidden = entry.getName().startsWith(".") || listPrefs.manuallyHidden().contains(entry.getFullPath());
            }
        }
        if (isHidden) {
            holder.fileNameView.setAlpha(0.55f);
            holder.fileIconView.setAlpha(0.55f);
        } else {
            holder.fileNameView.setAlpha(1.0f);
            holder.fileIconView.setAlpha(1.0f);
        }
        final int finalPosition = position;
        final File finalFile = file;
        final ZipEntryInfo finalEntry = entry;
        final String finalFileName = fileName;
        final Object finalItem = item;
        holder.pinView.setVisibility(position > 0 && file != null && isDirCached(file)
                && pinnedFolders.contains(folderPins().key(file)) ? View.VISIBLE : View.GONE);

final View.OnClickListener originalClickListener;
        if (finalPosition == 0) {
            // Parent row: never routed through the value at index 0, whose type
            // differs between plain folders (File) and archives (ZipEntryInfo).
            // Multi-select taps are intercepted by the touch listener before this
            // listener runs, so no mode check is needed here.
            originalClickListener = v -> goUp();
        } else {
            originalClickListener = isMultiSelectMode ? v -> {
                context.clearGreen(pane1);
                context.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
                handleMultiSelect(finalPosition);
            } : !isInZip && finalFile != null ?
                v -> handleRowClick(finalFile, finalFileName) : (View.OnClickListener) v -> {
                    context.clearGreen(pane1);
                    context.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
                    if (isInZip)
                        fileOps.handleZipEntryClick(finalEntry);
                    else
                        context.loadFolderInPaneAsync(finalFile, pane1);
                };
        }

        holder.boundClickListener = originalClickListener;
        if (finalPosition == 0) {
            holder.boundLongClickListener = v -> true;
        } else {
            holder.boundLongClickListener = v -> {
                showRowMenu(holder.getBindingAdapterPosition(), finalFile, finalEntry, finalFileName, finalItem);
                return true;
            };
        }
    }

    /**
     * True when every targeted entry is a directory, so file-only actions
     * (Share, Open with) cannot do anything meaningful and are disabled.
     */
    /** True when the menu targets provider documents (single row or any selected row). */
    boolean isSafTarget(boolean multi, File file, Set<Integer> selection) {
        if (file instanceof SafFile) return true;
        if (!multi) return false;
        for (int bp : selection) {
            if (bp > 0 && bp < values.length && values[bp] instanceof SafFile) return true;
        }
        return false;
    }

    boolean isTargetOnlyFolder(boolean multi, boolean isInZip, File file, ZipEntryInfo entry,
                                       Set<Integer> selection) {
        if (multi) {
            boolean allFolders = !selection.isEmpty();
            for (int bp : selection) {
                if (bp < 0 || bp >= values.length) {
                    allFolders = false;
                    break;
                }
                Object obj = values[bp];
                if (obj instanceof File f) {
                    if (!f.isDirectory()) {
                        allFolders = false;
                        break;
                    }
                } else if (obj instanceof ZipEntryInfo ze) {
                    if (!ze.isDirectory()) {
                        allFolders = false;
                        break;
                    }
                } else {
                    allFolders = false;
                    break;
                }
            }
            return allFolders;
        }
        if (isInZip) return entry != null && entry.isDirectory();
        return file != null && file.isDirectory();
    }

    static final class RowMenuState {
        final int finalPosition;
        final File file;
        final ZipEntryInfo entry;
        final String fileName;
        final Object item;
        final boolean multi;
        final List<FileMenuOrder.MenuItem> visibleMenu;
        final Set<String> disabledIds;
        final Set<String> longPressIds;
        final List<String> targetPaths;
        final boolean finalAllAlreadyHidden;
        final List<File> foldersToPin;
        final boolean removePin;
        final List<File> pluginFiles;
        final List<ExternalActions.Entry> externalFileEntries;
        final List<Uri> externalFileUris;
        final Object finalCompareFile1;
        final Object finalCompareFile2;
        final List<Object> finalDexCompare1;
        final List<Object> finalDexCompare2;
        final ProjectStructureReport finalWebPreviewReport;
        final String decompiledApkBuildType;
        final Set<Integer> selectionPositions;
        final List<Object> targetItems;

        RowMenuState(int finalPosition, File file, ZipEntryInfo entry, String fileName, Object item,
                     boolean multi, List<FileMenuOrder.MenuItem> visibleMenu, Set<String> disabledIds,
                     Set<String> longPressIds,
                     List<String> targetPaths, boolean finalAllAlreadyHidden,
                     List<File> foldersToPin, boolean removePin,
                     List<File> pluginFiles, List<ExternalActions.Entry> externalFileEntries,
                     List<Uri> externalFileUris, Object finalCompareFile1, Object finalCompareFile2,
                     List<Object> finalDexCompare1, List<Object> finalDexCompare2,
                     ProjectStructureReport finalWebPreviewReport,
                     String decompiledApkBuildType, Set<Integer> selectionPositions,
                     List<Object> targetItems) {
            this.finalPosition = finalPosition;
            this.file = file;
            this.entry = entry;
            this.fileName = fileName;
            this.item = item;
            this.multi = multi;
            this.visibleMenu = visibleMenu;
            this.disabledIds = disabledIds;
            this.longPressIds = longPressIds;
            this.targetPaths = targetPaths;
            this.finalAllAlreadyHidden = finalAllAlreadyHidden;
            this.foldersToPin = foldersToPin;
            this.removePin = removePin;
            this.pluginFiles = pluginFiles;
            this.externalFileEntries = externalFileEntries;
            this.externalFileUris = externalFileUris;
            this.finalCompareFile1 = finalCompareFile1;
            this.finalCompareFile2 = finalCompareFile2;
            this.finalDexCompare1 = finalDexCompare1;
            this.finalDexCompare2 = finalDexCompare2;
            this.finalWebPreviewReport = finalWebPreviewReport;
            this.decompiledApkBuildType = decompiledApkBuildType;
            this.selectionPositions = Collections.unmodifiableSet(new HashSet<>(selectionPositions));
            this.targetItems = Collections.unmodifiableList(new ArrayList<>(targetItems));
        }
    }

    /**
     * Builds the long-press row menu model for the adapter.
     * Previously extracted to keep the adapter within its line-count budget.
     */
    private RowMenuState buildRowMenuState(int finalPosition, File file, ZipEntryInfo entry,
                                           String fileName, Object item,
                                           MenuSelectionSnapshot snapshot) {
        Set<Integer> selection = snapshot.positions;
        List<Object> targetItems = new ArrayList<>(selection.size());
        for (int pos : selection) {
            if (pos >= 0 && pos < values.length && values[pos] != null) targetItems.add(values[pos]);
        }
        boolean multi = !selection.isEmpty();
        String direction = pane1 ? "->" : "<-";
        boolean canMutate = !isInZip || archiveMutable;
        List<FileMenuOrder.MenuItem> visibleMenu = new ArrayList<>();
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.COPY, FileMenuOrder.labelFor(context, FileMenuOrder.COPY, direction)));
        if (isSearchResultsMode && !isInZip && !multi && file != null) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.LOCATE_OTHER_PANE,
                    FileMenuOrder.labelFor(context, FileMenuOrder.LOCATE_OTHER_PANE, direction)));
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.LOCATE,
                    FileMenuOrder.labelFor(context, FileMenuOrder.LOCATE, direction)));
        }
        if (canMutate) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.MOVE, FileMenuOrder.labelFor(context, FileMenuOrder.MOVE, direction)));
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.DELETE, FileMenuOrder.labelFor(context, FileMenuOrder.DELETE, direction)));
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.RENAME, FileMenuOrder.labelFor(context, FileMenuOrder.RENAME, direction)));
            if (!isInZip) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.TOOLS,
                        FileMenuOrder.labelFor(context, FileMenuOrder.TOOLS, direction)));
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
        boolean isTargetFolder = isTargetOnlyFolder(multi, isInZip, file, entry, selection);
        List<File> foldersToPin = new ArrayList<>();
        if (!isInZip && isTargetFolder) {
            if (multi) {
                for (Object target : targetItems)
                    if (target instanceof File folder) foldersToPin.add(folder);
            } else if (file != null) foldersToPin.add(file);
        }
        boolean unpin = !foldersToPin.isEmpty();
        for (File folder : foldersToPin) unpin &= pinnedFolders.contains(MainFilesArrayAdapter.folderPins().key(folder));
        final boolean removePin = unpin;
        if (!foldersToPin.isEmpty()) visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.PIN_FOLDER,
                context.getString(removePin ? R.string.unpin_folder : R.string.pin_folder)));
        if (!isInZip && (multi || file != null)) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_CHMOD,
                    FileMenuOrder.labelFor(context, FileMenuOrder.BATCH_CHMOD, direction)));
        }
        if (isTargetFolder || (multi && selectedTextFiles(selection).size() < 2)) {
            disabledIds.add(FileMenuOrder.OPEN_WITH);
        }
        if (!isInZip && isSafTarget(multi, file, selection)) {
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

        Set<String> manualHidden = listPrefs.manuallyHidden();
        boolean allAlreadyHidden = !targetPaths.isEmpty();
        for (String tp : targetPaths) {
            if (!manualHidden.contains(tp)) {
                allAlreadyHidden = false;
                break;
            }
        }
        String hideLabel = allAlreadyHidden ? context.getString(R.string.unhide) : context.getString(R.string.hide);
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.HIDE, hideLabel));

        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.COMPRESS, FileMenuOrder.labelFor(context, FileMenuOrder.COMPRESS, direction)));
        if (!multi && !isInZip && file != null && !(file instanceof SafFile) && file.isDirectory()) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.PACK_IMG,
                    FileMenuOrder.labelFor(context, FileMenuOrder.PACK_IMG, direction)));
        }
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.PROPERTIES, FileMenuOrder.labelFor(context, FileMenuOrder.PROPERTIES, direction)));
        String shareLabel = isTargetFolder ? context.getString(R.string.share_zip) : FileMenuOrder.labelFor(context, FileMenuOrder.SHARE, direction);
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.SHARE, shareLabel));
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.OPEN_WITH, FileMenuOrder.labelFor(context, FileMenuOrder.OPEN_WITH, direction)));
        if (!isInZip && !multi && file != null && file.isDirectory()) {
            DatabaseFormat.Kind kind = DatabaseFormat.detect(file).kind;
            if (kind == DatabaseFormat.Kind.REALM
                    || kind == DatabaseFormat.Kind.LEVELDB
                    || kind == DatabaseFormat.Kind.ROCKSDB) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.OPEN_DATABASE,
                        FileMenuOrder.labelFor(context, FileMenuOrder.OPEN_DATABASE, direction)));
            }
        }
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BOOKMARK, FileMenuOrder.labelFor(context, FileMenuOrder.BOOKMARK, direction)));
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMD, FileMenuOrder.labelFor(context, FileMenuOrder.CMD, direction)));
        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CHECK, FileMenuOrder.labelFor(context, FileMenuOrder.CHECK, direction)));
        if (!isInZip && !multi && file != null && !(file instanceof SafFile) && !(file instanceof ShizukuFile)
                && file.isFile() && ArchiveBrowseUtil.isBrowsable(file)) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.VERIFY_ARCHIVE,
                    FileMenuOrder.labelFor(context, FileMenuOrder.VERIFY_ARCHIVE, direction)));
        }

        if (!isInZip) {
            boolean canRestore = false;
            if (multi) {
                canRestore = !selection.isEmpty();
                for (int bp : selection) {
                    if (bp < 0 || bp >= values.length || !(values[bp] instanceof File f)
                            || !BackupOpenPolicy.isBackupName(f.getName())) {
                        canRestore = false;
                        break;
                    }
                }
            } else if (file != null && BackupOpenPolicy.isBackupName(file.getName())) {
                canRestore = true;
            }
            if (canRestore) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.RESTORE, FileMenuOrder.labelFor(context, FileMenuOrder.RESTORE, direction)));
            }
            if (!multi && file != null
                    && FilePropertiesDialog.canCreateSymlinkForTarget(context, file, pane1, false, false)) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.SYMLINK,
                        FileMenuOrder.labelFor(context, FileMenuOrder.SYMLINK, direction)));
            }
            if (!multi && file != null && FileTypes.isPlainLocal(file)
                    && ((file.isFile() && file.length() > 0) || file.isDirectory())) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.SPLIT,
                        FileMenuOrder.labelFor(context, FileMenuOrder.SPLIT, direction)));
            }
            if (multi && selection.size() >= 2) {
                List<File> mergeCandidates = new ArrayList<>(selection.size());
                boolean allLocalRegular = true;
                for (int bp : selection) {
                    if (bp < 0 || bp >= values.length || !(values[bp] instanceof File candidate)
                            || !candidate.isFile() || !FileTypes.isPlainLocal(candidate)) {
                        allLocalRegular = false;
                        break;
                    }
                    mergeCandidates.add(candidate);
                }
                if (allLocalRegular && SplitArchiveUtil.areMergeableParts(mergeCandidates)) {
                    visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.MERGE_SPLIT,
                            FileMenuOrder.labelFor(context, FileMenuOrder.MERGE_SPLIT, direction)));
                }
            }
        }

        if (multi && !isInZip) {
            boolean allApks = true;
            for (int bp : selection) {
                if (bp < 0 || bp >= values.length) {
                    allApks = false;
                    break;
                }
                Object selected = values[bp];
                if (!(selected instanceof File) || !((File) selected).getName().toLowerCase(Locale.ENGLISH).endsWith(".apk")) {
                    allApks = false;
                    break;
                }
            }
            if (allApks) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_SIGN, FileMenuOrder.labelFor(context, FileMenuOrder.BATCH_SIGN, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_OPT, FileMenuOrder.labelFor(context, FileMenuOrder.BATCH_OPT, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_INSTALL, FileMenuOrder.labelFor(context, FileMenuOrder.BATCH_INSTALL, direction)));
            }
            boolean hasImage = false;
            for (int bp : selection) {
                if (bp < 0 || bp >= values.length) {
                    continue;
                }
                Object selected = values[bp];
                if (selected instanceof File && FileUtils.isImageFile(((File) selected).getName())) {
                    hasImage = true;
                    break;
                }
            }
            if (hasImage) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_CROP, FileMenuOrder.labelFor(context, FileMenuOrder.BATCH_CROP, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_EXIF, FileMenuOrder.labelFor(context, FileMenuOrder.BATCH_EXIF, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.BATCH_STRIP_META, FileMenuOrder.labelFor(context, FileMenuOrder.BATCH_STRIP_META, direction)));
            }
        }

        if (!multi && !isInZip && file != null && !file.isDirectory() && (ArchiveUtil.isSupportedArchive(fileName) || ArchiveBrowseUtil.isBrowsable(file) || ArchiveUtil.isMiuiOrAndroidBackup(file))) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.EXTRACT, FileMenuOrder.labelFor(context, FileMenuOrder.EXTRACT, direction)));
        }
        if (!multi && !isInZip && file != null && !file.isDirectory() && MainFilesArrayAdapter.isSignableFile(fileName)) {
            visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.SIGN_FILE, FileMenuOrder.labelFor(context, FileMenuOrder.SIGN_FILE, direction)));
        }

        RecyclerView.Adapter a = ((RecyclerView) context.paneView(!pane1)).getAdapter();
        Object compareFile1 = null;
        Object compareFile2 = null;
        List<Object> dexCompareItems1 = null;
        List<Object> dexCompareItems2 = null;
        Object[] pair = null;

        if (selection.size() == 2) {
            Iterator<Integer> it = selection.iterator();
            int i1 = it.next();
            int i2 = it.next();
            if (i1 >= 0 && i1 < values.length && i2 >= 0 && i2 < values.length) {
                Object o1 = values[i1];
                Object o2 = values[i2];
                if (isComparableEntry(o1) && isComparableEntry(o2)) {
                    compareFile1 = o1;
                    compareFile2 = o2;
                    pair = new Object[]{o1, o2};
                    List<Object> sameDex1 = singleDexItemList(o1);
                    List<Object> sameDex2 = singleDexItemList(o2);
                    if (sameDex1 != null && sameDex2 != null) {
                        dexCompareItems1 = sameDex1;
                        dexCompareItems2 = sameDex2;
                        visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_DEX, FileMenuOrder.labelFor(context, FileMenuOrder.CMP_DEX, direction)));
                    }
                }
            }
        } else if (a instanceof MainFilesArrayAdapter otherPaneAdapter) {
            Set<Integer> otherSelection = MainFilesArrayAdapter.sanitizeSelectionPositions(
                    snapshot.otherPanePositions, otherPaneAdapter.values.length);
            dexCompareItems1 = collectDexCompareItems(selection);
            dexCompareItems2 = otherPaneAdapter.collectDexCompareItems(otherSelection);
            if (dexCompareItems1 != null && dexCompareItems2 != null) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_DEX, FileMenuOrder.labelFor(context, FileMenuOrder.CMP_DEX, direction)));
            }
            if (selection.size() == 1 && otherSelection.size() == 1) {
                int i1 = selection.iterator().next();
                int i2 = otherSelection.iterator().next();
                if (i1 >= 0 && i1 < values.length && i2 >= 0 && i2 < otherPaneAdapter.values.length) {
                    Object o1 = values[i1];
                    Object o2 = otherPaneAdapter.values[i2];
                    if (isComparableEntry(o1) && isComparableEntry(o2)) {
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
            if (isZip1 && isZip2) visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_ZIP, FileMenuOrder.labelFor(context, FileMenuOrder.CMP_ZIP, direction)));
            if (isArsc1 && isArsc2) visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_ARSC, FileMenuOrder.labelFor(context, FileMenuOrder.CMP_ARSC, direction)));
            if (MainFilesArrayAdapter.isAxmlComparable(name1, ext1) && MainFilesArrayAdapter.isAxmlComparable(name2, ext2))
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_AXML, FileMenuOrder.labelFor(context, FileMenuOrder.CMP_AXML, direction)));
            if (!isZip1 && !isZip2 && !ext1.equals("arsc") && !ext2.equals("arsc")) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_TEXT, FileMenuOrder.labelFor(context, FileMenuOrder.CMP_TEXT, direction)));
                if (o1 instanceof File && o2 instanceof File
                        && !((File) o1).isDirectory() && !((File) o2).isDirectory())
                    visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_HASH, FileMenuOrder.labelFor(context, FileMenuOrder.CMP_HASH, direction)));
            }
            boolean hexFile1 = o1 instanceof File
                    ? ((File) o1).isFile()
                    : !((ZipEntryInfo) o1).isDirectory();
            boolean hexFile2 = o2 instanceof File
                    ? ((File) o2).isFile()
                    : !((ZipEntryInfo) o2).isDirectory();
            if (hexFile1 && hexFile2)
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_HEX, FileMenuOrder.labelFor(context, FileMenuOrder.CMP_HEX, direction)));
            if (ext1.equals("apk") && ext2.equals("apk")
                    && o1 instanceof File && o2 instanceof File)
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.CMP_APK, FileMenuOrder.labelFor(context, FileMenuOrder.CMP_APK, direction)));
        }

        final List<File> pluginFiles = new ArrayList<>();
        if (!isInZip) {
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
        if (!isInZip && !pluginFiles.isEmpty()) {
            List<Uri> staged = ExternalActions.stageUris(context, pluginFiles);
            if (staged != null && staged.size() == pluginFiles.size()) {
                for (ExternalActions.Entry e : ExternalActions.fileEntries(context, pluginFiles)) {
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
        if (!multi && !isInZip && file != null && file.canRead() && WebProjectDetector.isQuickCandidate(file)) {
            webPreviewReport = WebProjectDetector.detectSync(file);
            if (webPreviewReport != null && webPreviewReport.isPreviewable()) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.WEB_PREVIEW_OPEN,
                        FileMenuOrder.labelFor(context, FileMenuOrder.WEB_PREVIEW_OPEN, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.WEB_PREVIEW_PROJECT,
                        FileMenuOrder.labelFor(context, FileMenuOrder.WEB_PREVIEW_PROJECT, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.WEB_PREVIEW_ADD_LIBRARY,
                        FileMenuOrder.labelFor(context, FileMenuOrder.WEB_PREVIEW_ADD_LIBRARY, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.WEB_PREVIEW_INSPECT,
                        FileMenuOrder.labelFor(context, FileMenuOrder.WEB_PREVIEW_INSPECT, direction)));
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.WEB_PREVIEW_REFRESH,
                        FileMenuOrder.labelFor(context, FileMenuOrder.WEB_PREVIEW_REFRESH, direction)));
            }
        }

        String decompiledApkBuildType = null;
        if (!multi && !isInZip && file != null && !(file instanceof SafFile) && file.isDirectory() && file.canRead()) {
            decompiledApkBuildType = MainActivity.detectDecompiledApkBuildType(file);
            if (decompiledApkBuildType != null) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.COMPILE,
                        FileMenuOrder.labelFor(context, FileMenuOrder.COMPILE, direction)));
            } else if (FolderCompiler.isResourceFolder(file)) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.COMPILE_RES,
                        FileMenuOrder.labelFor(context, FileMenuOrder.COMPILE_RES, direction)));
            } else if (FolderCompiler.isSmaliFolder(file)) {
                visibleMenu.add(new FileMenuOrder.MenuItem(FileMenuOrder.COMPILE_SMALI,
                        FileMenuOrder.labelFor(context, FileMenuOrder.COMPILE_SMALI, direction)));
            }
        }

        Set<String> longPressIds = new HashSet<>();
        if (!isInZip && !pluginFiles.isEmpty()) {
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

    void dispatchRowMenuAction(RowMenuState s, String actionId) {
        final int finalPosition = s.finalPosition;
        final File file = s.file;
        final ZipEntryInfo entry = s.entry;
        final String fileName = s.fileName;
        final Object item = s.item;
        final boolean multi = s.multi;
        try {
            FileMenuAction pluginAction = ExtensionRegistry.findFileMenu(actionId);
            if (pluginAction != null) {
                pluginAction.run(context, s.pluginFiles);
                return;
            }
            ExternalActions.Entry externalFile =
                    ExternalActions.findById(s.externalFileEntries, actionId);
            if (externalFile != null) {
                runExternalFileAction(context, externalFile, s.pluginFiles, s.externalFileUris);
                return;
            }
            switch (actionId) {
                case FileMenuOrder.CMP_DEX:
                    if (s.finalDexCompare1 != null && s.finalDexCompare2 != null) {
                        if (allRealFiles(s.finalDexCompare1) && allRealFiles(s.finalDexCompare2)) {
                            new CompareDexOptionsDialog(context, toFileList(s.finalDexCompare1), toFileList(s.finalDexCompare2)).show();
                        } else {
                            AppExecutors.io().execute(() -> {
                                try {
                                    List<File> f1 = resolveCompareFileList(s.finalDexCompare1);
                                    List<File> f2 = resolveCompareFileList(s.finalDexCompare2);
                                    if (!f1.isEmpty() && !f2.isEmpty()) {
                                        AppExecutors.runOnUiIfAlive(context, () -> new CompareDexOptionsDialog(context, f1, f2).show());
                                    }
                                } catch (Exception e) {
                                    if (!io.github.abdurazaaqmohammed.util.io.TransferCancelledException.isCancellation(e)) {
                                        AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(e));
                                    }
                                }
                            });
                        }
                    }
                    return;
                case FileMenuOrder.CMP_TEXT:
                    context.startActivity(new Intent(context, CompareTextActivity.class)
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
                            File f1 = resolveCompareFile(hexFile1);
                            File f2 = resolveCompareFile(hexFile2);
                            if (f1 != null && f2 != null) {
                                AppExecutors.runOnUiIfAlive(context, () ->
                                        context.startActivity(new Intent(context, CompareHexActivity.class)
                                                .putExtra("file1", f1.getAbsolutePath())
                                                .putExtra("file2", f2.getAbsolutePath())
                                                .putExtra("name1", hexName1)
                                                .putExtra("name2", hexName2)));
                            }
                        } catch (Exception e) {
                            if (!io.github.abdurazaaqmohammed.util.io.TransferCancelledException.isCancellation(e)) {
                                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(e));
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
                        new CompareZipDialog(context, f1, f2, label1, label2).show();
                        return;
                    }
                    ProgressManager zipStageProgress = new ProgressManager(context, true)
                            .setCancellable(true)
                            .setOperation(context.getString(R.string.loading))
                            .show();
                    zipStageProgress.setText(context.getString(R.string.loading));
                    Future<?> stageFuture = AppExecutors.io().submit(() -> {
                        try {
                            File f1 = resolveCompareFile(zipObj1);
                            if (zipStageProgress.isCancelling() || Thread.currentThread().isInterrupted()) return;
                            File f2 = resolveCompareFile(zipObj2);
                            if (zipStageProgress.isCancelling() || Thread.currentThread().isInterrupted()) return;
                            AppExecutors.runOnUiIfAlive(context, () -> {
                                if (!zipStageProgress.isCancelling() && f1 != null && f2 != null) {
                                    new CompareZipDialog(context, f1, f2, label1, label2).show();
                                }
                            });
                        } catch (Exception e) {
                            if (io.github.abdurazaaqmohammed.util.io.TransferCancelledException.isCancellation(e)
                                    || zipStageProgress.isCancelling()
                                    || Thread.currentThread().isInterrupted()) {
                                return;
                            }
                            AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(e));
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
                            File f1 = resolveCompareFile(arscObj1);
                            File f2 = resolveCompareFile(arscObj2);
                            if (f1 != null && f2 != null) {
                                AppExecutors.runOnUiIfAlive(context, () ->
                                        new CompareArscDialog(context, f1.getAbsolutePath(), f2.getAbsolutePath(), label1, label2).show());
                            }
                        } catch (Exception e) {
                            if (!io.github.abdurazaaqmohammed.util.io.TransferCancelledException.isCancellation(e)) {
                                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(e));
                            }
                        }
                    });
                    return;
                }
                case FileMenuOrder.CMP_HASH:
                    checksumDialogs.showCompareHashesDialog((File) s.finalCompareFile1, (File) s.finalCompareFile2);
                    return;
                case FileMenuOrder.CMP_AXML: {
                    Object axml1 = s.finalCompareFile1;
                    Object axml2 = s.finalCompareFile2;
                    if (needsAxmlStaging(axml1) || needsAxmlStaging(axml2)) {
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
                                File f1 = resolveAxmlCompareFile(axml1);
                                File f2 = resolveAxmlCompareFile(axml2);
                                if (f1 != null && f2 != null) {
                                    AppExecutors.runOnUiIfAlive(context, () ->
                                            context.startActivity(new Intent(context, CompareAxmlActivity.class)
                                                    .putExtra("file1", f1.getAbsolutePath())
                                                    .putExtra("file2", f2.getAbsolutePath())
                                                    .putExtra("label1", label1)
                                                    .putExtra("label2", label2)));
                                }
                            } catch (Exception e) {
                                if (!io.github.abdurazaaqmohammed.util.io.TransferCancelledException.isCancellation(e)) {
                                    AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(e));
                                }
                            }
                        });
                        return;
                    }
                    context.startActivity(new Intent(context, CompareAxmlActivity.class)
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
                            && file.isFile() && !isInZip) {
                        archiveIntegrityDialog.show(file);
                    }
                    return;
                case FileMenuOrder.CHECK:
                    if (isInZip) {
                        if (multi) {
                            feedback( R.string.checksums_for_multiple_zip_entries_not_supported);
                        } else {
                            ZipEntryInfo zipEntry = (ZipEntryInfo) item;
                            if (!zipEntry.isDirectory()) {
                                checksumDialogs.showZipEntryChecksumsDialog(zipEntry);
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
                        feedback( R.string.no_files_found);
                        return;
                    }
                    checksumDialogs.showChecksumsDialog(checksumFiles);
                    return;
                case FileMenuOrder.CMP_APK:
                    apkTools.showCompareApksDialog((File) s.finalCompareFile1, (File) s.finalCompareFile2);
                    return;
                case FileMenuOrder.BATCH_SIGN: {
                    List<File> apks = new ArrayList<>();
                    if (multi) {
                        for (Object target : s.targetItems) if (target instanceof File f) apks.add(f);
                    } else if (file != null) {
                        apks.add(file);
                    }
                    apkTools.batchSignApks(apks);
                    return;
                }
                case FileMenuOrder.BATCH_OPT: {
                    List<File> apks = new ArrayList<>();
                    if (multi) {
                        for (Object target : s.targetItems) if (target instanceof File f) apks.add(f);
                    } else if (file != null) {
                        apks.add(file);
                    }
                    apkTools.batchOptimizeApks(apks);
                    return;
                }
                case FileMenuOrder.BATCH_INSTALL: {
                    List<File> apksToInstall = new ArrayList<>();
                    if (multi) {
                        for (Object target : s.targetItems) {
                            if (target instanceof File apkFile) {
                                apksToInstall.add(apkFile);
                            }
                        }
                    } else if (file != null) {
                        apksToInstall.add(file);
                    }
                    InstallUtil.installBatchApksWithDialog(context, apksToInstall);
                    return;
                }
                case FileMenuOrder.BATCH_CROP: {
                    batchImages.batchCrop();
                    return;
                }
                case FileMenuOrder.BATCH_EXIF: {
                    batchImages.batchExif();
                    return;
                }
                case FileMenuOrder.BATCH_STRIP_META: {
                    batchImages.batchStrip();
                    return;
                }
                case FileMenuOrder.CMD:
                    if (isInZip) {
                        feedback( R.string.command_helper_not_supported_for_zip_entries);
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
                    commandHelper.showCommandHelperDialog(cmdFilePaths);
                    return;
                case FileMenuOrder.EXTRACT:
                    if (isInZip || multi) return;
                    fileOps.extractArchive(file);
                    return;
                case FileMenuOrder.SIGN_FILE:
                    if (isInZip || multi || file == null || file.isDirectory() || file instanceof SafFile) return;
                    String lowerSignName = file.getName().toLowerCase(Locale.ROOT);
                    boolean isSplitArchive = lowerSignName.endsWith(".xapk")
                            || lowerSignName.endsWith(".apks")
                            || lowerSignName.endsWith(".apkm")
                            || lowerSignName.endsWith(".aspk");
                    SignatureKeyDialog.show(context, file, isSplitArchive);
                    return;
                case FileMenuOrder.SPLIT:
                    if (isInZip || multi || file == null || !FileTypes.isPlainLocal(file)) return;
                    SplitDialog.showSplit(context, file);
                    return;
                case FileMenuOrder.MERGE_SPLIT:
                    if (isInZip || !multi || s.targetItems.size() < 2) return;
                    {
                        List<File> partsToMerge = new ArrayList<>(s.targetItems.size());
                        for (Object target : s.targetItems) {
                            if (target instanceof File f && f.isFile()) {
                                partsToMerge.add(f);
                            }
                        }
                        if (partsToMerge.size() >= 2) {
                            SplitDialog.showMerge(context, partsToMerge);
                        }
                    }
                    return;
                case FileMenuOrder.WEB_PREVIEW_OPEN:
                    if (file != null) {
                        WebPreviewActionHandler.openWithWebPreview(
                                context, file, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, null);
                    }
                    return;
                case FileMenuOrder.WEB_PREVIEW_PROJECT:
                    if (file != null) {
                        WebPreviewActionHandler.openWithWebPreview(
                                context, file, WebPreviewManager.ToolTarget.LIVE_RELOAD, null);
                    }
                    return;
                case FileMenuOrder.WEB_PREVIEW_ADD_LIBRARY:
                    if (file != null) {
                        WebPreviewActionHandler.addToLibrary(context, file);
                    }
                    return;
                case FileMenuOrder.WEB_PREVIEW_INSPECT:
                    if (file != null && s.finalWebPreviewReport != null) {
                        WebPreviewActionHandler.inspectStructure(context, file, s.finalWebPreviewReport);
                    }
                    return;
                case FileMenuOrder.WEB_PREVIEW_REFRESH:
                    if (file != null) {
                        WebPreviewActionHandler.refreshDetection(context, file, refreshed -> {
                            if (finalPosition >= 0) notifyItemChanged(finalPosition);
                            else context.reloadCurrentFolder();
                        });
                    }
                    return;
                case FileMenuOrder.COMPILE:
                    if (file != null && s.decompiledApkBuildType != null) {
                        context.setupOps.showBuildApkDialog(file, s.decompiledApkBuildType, true);
                    }
                    return;
                case FileMenuOrder.COMPILE_RES:
                    if (file != null) context.setupOps.compileResourceFolder(file);
                    return;
                case FileMenuOrder.COMPILE_SMALI:
                    if (file != null) context.setupOps.compileSmaliFolder(file);
                    return;
                default:
                    switch (actionId) {
                        case FileMenuOrder.COPY:
                            if (multi) {
                                List<Object> itemsToCopy = new ArrayList<>(s.targetItems);
                                fileOps.copyItemsAsync(itemsToCopy);
                            } else fileOps.copyAsync(item);
                            break;
                        case FileMenuOrder.MOVE:
                            if (context.paneStateOps.arePanesInSameFolder()) {
                                feedback(
                                        context.getString(R.string.move) + ": "
                                                + context.getString(R.string.same_pane_move_hint));
                                break;
                            }
                            entryDialogs.showMoveDialog(finalPosition, file, entry, multi);
                            break;
                        case FileMenuOrder.RENAME:
                            entryDialogs.showRenameDialog(finalPosition, file, entry, fileName, multi);
                            break;
                        case FileMenuOrder.TOOLS:
                            showFileTools(s);
                            break;
                        case FileMenuOrder.DELETE:
                            entryDialogs.showDeleteDialog(finalPosition, file, entry, multi);
                            break;
                        case FileMenuOrder.HIDE:
                            if (s.finalAllAlreadyHidden) {
                                for (String tp : s.targetPaths) listPrefs.unhide(tp);
                            } else {
                                for (String tp : s.targetPaths) listPrefs.hide(tp);
                            }
                            if (multi) clearSelection();
                            AppExecutors.runOnUiIfAlive(context, () -> context.reloadCurrentFolder());
                            break;
                        case FileMenuOrder.COMPRESS:
                            entryDialogs.showCompressDialog(file, fileName, multi);
                            break;
                        case FileMenuOrder.PACK_IMG:
                            PackImageDialog.showForFolder(context, file);
                            break;
                        case FileMenuOrder.RESTORE:
                            entryDialogs.showRestoreDialog(finalPosition, file, multi);
                            break;
                        case FileMenuOrder.PROPERTIES:
                            String displayNames = finalPosition >= 0
                                    ? entryDialogs.getFilesToDisplay(multi, finalPosition).toString()
                                    : fileName;
                            propertiesDialog.show(multi, values, new HashSet<>(s.selectionPositions), isInZip, file, entry, fileName, displayNames);
                            break;
                        case FileMenuOrder.SHARE:
                            if (isInZip && multi) {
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
                                    fileOpener.shareZipFolderAsZip(shareEntries.get(0));
                                } else {
                                    List<ZipEntryInfo> plainEntries = new ArrayList<>();
                                    for (ZipEntryInfo ze : shareEntries) {
                                        if (!ze.isDirectory()) plainEntries.add(ze);
                                    }
                                    if (plainEntries.size() == 1) fileOpener.shareZipEntry(plainEntries.get(0), plainEntries.get(0).getName());
                                    else if (plainEntries.size() > 1) fileOpener.shareZipEntries(plainEntries);
                                }
                            } else if (isInZip) {
                                if (entry != null && entry.isDirectory()) {
                                    fileOpener.shareZipFolderAsZip(entry);
                                } else {
                                    fileOpener.shareZipEntry(item, fileName);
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
                                    if (folders.size() == 1) fileOpener.shareFolderAsZip(folders.get(0));
                                    else fileOpener.shareFoldersAsZip(folders);
                                } else if (folders.isEmpty() && !plainFiles.isEmpty()) {
                                    if (plainFiles.size() == 1) {
                                        File only = plainFiles.get(0);
                                        fileOpener.withReadableCopy(only, readable -> {
                                            Uri uri = FileProvider.getUriForFile(context, "io.github.abdurazaaqmohammed.MPManager.provider", readable);
                                            String shareMime = MimeUtil.getMimeTypeForAction(context, readable);
                                            context.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                                                    .setType(shareMime != null ? shareMime : "application/octet-stream")
                                                    .putExtra(Intent.EXTRA_STREAM, uri)
                                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share " + only.getName()));
                                        });
                                    } else if (plainFiles.size() > 1) {
                                        List<Uri> uris = Collections.synchronizedList(new ArrayList<>());
                                        AtomicInteger pending = new AtomicInteger(plainFiles.size());
                                        for (File sf : plainFiles) {
                                            fileOpener.withReadableCopy(sf, readable -> {
                                                try {
                                                    Uri uri = FileProvider.getUriForFile(context, "io.github.abdurazaaqmohammed.MPManager.provider", readable);
                                                    uris.add(uri);
                                                } catch (Exception ignored) {
                                                }
                                                if (pending.decrementAndGet() == 0) {
                                                    Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
                                                    intent.setType("*/*");
                                                    intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(uris));
                                                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                                    context.startActivity(Intent.createChooser(intent, "Share " + uris.size() + " files"));
                                                }
                                            });
                                        }
                                    }
                                } else if (!folders.isEmpty() && !plainFiles.isEmpty()) {
                                    fileOpener.shareMixedFilesAndFolders(folders, plainFiles);
                                }
                            } else if (file != null && file.isDirectory()) {
                                fileOpener.shareFolderAsZip(file);
                            } else fileOpener.withReadableCopy(file, readable -> {
                                Uri uri = FileProvider.getUriForFile(context, "io.github.abdurazaaqmohammed.MPManager.provider", readable);
                                String shareMime = MimeUtil.getMimeTypeForAction(context, readable);
                                context.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType(shareMime != null ? shareMime : "application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share " + fileName));
                            });
                            break;
                        case FileMenuOrder.OPEN_WITH:
                            if (isInZip) {
                                fileOpener.openWithZipEntry(item, fileName);
                            } else if (multi && openSelectedTextEditors()) {
                                // Multiple text files selected: open them all as
                                // editor tabs instead of a single-file chooser.
                            } else fileOpener.showOpenWithDialog(file, fileName);
                            break;
                        case FileMenuOrder.OPEN_DATABASE:
                            if (!isInZip && file != null && file.isDirectory()) {
                                DatabaseOpen.openDirectory(context, file);
                            }
                            break;
                        case FileMenuOrder.BOOKMARK:
                            if (!isInZip) context.addBookmark(file);
                            break;
                        case FileMenuOrder.LOCATE:
                            if (!isInZip && file != null) context.locateDiffOps.locateFileInPane(file, pane1, true);
                            break;
                        case FileMenuOrder.LOCATE_OTHER_PANE:
                            if (!isInZip && file != null) context.locateDiffOps.locateFileInPane(file, !pane1, false);
                            break;
                        case FileMenuOrder.PIN_FOLDER:
                            folderPins().set(s.foldersToPin, !s.removePin);
                            clearSelection();
                            context.reloadPane(pane1, true);
                            Haptics.perform(context.getWindow().getDecorView(), Haptics.Event.ACTION);
                            break;
                        case FileMenuOrder.SYMLINK:
                            if (FilePropertiesDialog.canCreateSymlinkForTarget(context, file, pane1, multi, isInZip)) {
                                propertiesDialog.showCreateSymlinkDialog(file, pane1);
                            }
                            break;
                        case FileMenuOrder.BATCH_CHMOD: {
                            List<String> permPaths = new ArrayList<>();
                            for (File selectedFile : s.pluginFiles) {
                                permPaths.add(selectedFile.getAbsolutePath());
                            }
                            BatchPermissionsDialog.showBatchChmodChownDialog(context, permPaths, () -> {
                                clearSelection();
                                context.reloadCurrentFolder();
                            });
                            break;
                        }
                    }
                    break;
            }
        } catch (Exception e) {
            new ErrorUtil(context).showError(e);
        }
    }

    /** MT Tools sheet for the current row/multi-selection. */
    private void showFileTools(RowMenuState s) {
        if (isInZip) return;
        List<File> files = s.pluginFiles;
        File one = files.size() == 1 ? files.get(0) : null;
        boolean allRegular = !files.isEmpty();
        for (File candidate : files) {
            if (!candidate.isFile() || !FileTypes.isPlainLocal(candidate)) {
                allRegular = false;
                break;
            }
        }
        boolean splittable = one != null && FileTypes.isPlainLocal(one)
                && ((one.isFile() && one.length() > 0) || one.isDirectory());
        // Merge streams two or more same-type split archive parts from the same series.
        boolean mergeable = allRegular && files.size() >= 2 && SplitArchiveUtil.areMergeableParts(files);
        boolean allEncrypted = allRegular;
        if (allEncrypted) {
            for (File candidate : files) {
                if (!FileEncryptionTool.looksEncrypted(candidate)) {
                    allEncrypted = false;
                    break;
                }
            }
        }
        boolean twoSiblings = files.size() == 2 && allRegular && sameParent(files.get(0), files.get(1));
        File folder = context.paneFolder(pane1);
        boolean archiveExportable = (isInZip && currentZipPath != null && new File(currentZipPath).isFile())
                || (one != null && one.isFile() && FileTypes.isPlainLocal(one)
                    && (ArchiveUtil.isSupportedArchive(one.getName()) || ArchiveBrowseUtil.isBrowsable(one)));
        boolean exportable = archiveExportable
                || (folder != null && folder.isDirectory()
                    && FileTypes.isPlainLocal(folder) && values.length > 1);
        boolean extractable = one != null && !one.isDirectory()
                && (ArchiveUtil.isSupportedArchive(one.getName())
                    || ArchiveBrowseUtil.isBrowsable(one)
                    || ArchiveUtil.isMiuiOrAndroidBackup(one));
        boolean symlinkable = one != null
                && FilePropertiesDialog.canCreateSymlinkForTarget(context, one, pane1, s.multi, false);

        List<FileToolsDialog.Tool> tools = new ArrayList<>();
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.SPLIT,
                context.getString(R.string.split_file), R.drawable.call_split_24px, splittable));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.MERGE,
                context.getString(R.string.merge_split_files), R.drawable.baseline_compress_24, mergeable));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.ENCRYPT,
                context.getString(R.string.encrypt_file), R.drawable.lock_24px, allRegular));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.DECRYPT,
                context.getString(R.string.decrypt_file), R.drawable.lock_open_24px, allEncrypted));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.SWAP_NAMES,
                context.getString(R.string.swap_file_names), R.drawable.baseline_swap_horiz_24, twoSiblings));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.SYMLINK,
                context.getString(R.string.symlink), R.drawable.ic_link_24, symlinkable));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.SHORTCUT,
                context.getString(R.string.create_file_shortcut), R.drawable.add_24px, one != null));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.EXPORT_LIST,
                context.getString(R.string.export_file_list), R.drawable.baseline_insert_drive_file_24, exportable));

        tools.add(FileToolsDialog.Tool.section(context.getString(R.string.file_tools_more)));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.CHECKSUMS,
                context.getString(R.string.file_tools_checksums), R.drawable.tag_24px, allRegular));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.COMPARE_TEXT,
                context.getString(R.string.file_tools_compare), R.drawable.baseline_swap_horiz_24, twoSiblings));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.EXTRACT,
                context.getString(R.string.file_tools_extract), R.drawable.baseline_compress_24, extractable));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.PROPERTIES,
                context.getString(R.string.properties), R.drawable.baseline_info_24, true));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.BOOKMARK,
                context.getString(R.string.bookmark), R.drawable.baseline_bookmark_24, one != null));

        FileToolsDialog.show(context, tools, toolId -> dispatchToolAction(s, toolId));
    }

    void dispatchToolAction(RowMenuState s, String toolId) {
        List<File> files = s.pluginFiles;
        if (toolId == null || files.isEmpty()) return;
        switch (toolId) {
            case FileToolsDialog.SPLIT:
                if (files.size() == 1) SplitDialog.showSplit(context, files.get(0));
                break;
            case FileToolsDialog.MERGE:
                if (files.size() >= 2) SplitDialog.showMerge(context, files);
                break;
            case FileToolsDialog.ENCRYPT:
                FileEncryptionDialog.showEncrypt(context, files, this::reloadAfterToolChange);
                break;
            case FileToolsDialog.DECRYPT:
                FileEncryptionDialog.showDecrypt(context, files, this::reloadAfterToolChange);
                break;
            case FileToolsDialog.SWAP_NAMES: {
                if (files.size() != 2) return;
                File first = files.get(0);
                File second = files.get(1);
                AppExecutors.io().execute(() -> {
                    try {
                        FileToolsActions.swapFileNames(first, second);
                        AppExecutors.runOnUiIfAlive(context, () -> {
                            clearSelection();
                            reloadAfterToolChange();
                            feedback( R.string.swap_names_done);
                        });
                    } catch (Exception e) {
                        AppExecutors.runOnUiIfAlive(context, () -> feedback(
                                context.getString(R.string.swap_names_failed,
                                        Exceptions.briefMessage(e))));
                    }
                });
                break;
            }
            case FileToolsDialog.SYMLINK:
                if (files.size() == 1) propertiesDialog.showCreateSymlinkDialog(files.get(0), pane1);
                break;
            case FileToolsDialog.SHORTCUT:
                if (files.size() == 1) {
                    new BookmarkShortcutDialog(context, files.get(0), files.get(0).getName()).show();
                }
                break;
            case FileToolsDialog.EXPORT_LIST: {
                final File archiveTarget;
                if (isInZip && currentZipPath != null && new File(currentZipPath).isFile()) {
                    archiveTarget = new File(currentZipPath);
                } else if (files.size() == 1 && files.get(0).isFile()
                        && FileTypes.isPlainLocal(files.get(0))
                        && (ArchiveUtil.isSupportedArchive(files.get(0).getName())
                            || ArchiveBrowseUtil.isBrowsable(files.get(0)))) {
                    archiveTarget = files.get(0);
                } else {
                    archiveTarget = null;
                }
                final File folder = context.paneFolder(pane1);
                final List<File> entries = new ArrayList<>();
                for (int i = 1; i < values.length; i++) {
                    if (values[i] instanceof File entry) entries.add(entry);
                }
                String[] formats = new String[]{
                        context.getString(R.string.export_list_format_table),
                        context.getString(R.string.export_list_format_tree)
                };
                AlertDialog formatDialog = DialogUtil.showHorizontal(BaseDialog.builder(context)
                        .setTitle(R.string.export_list_format_title)
                        .setItems(formats, (d, which) -> {
                            FileToolsActions.ExportFormat fmt = which == 1
                                    ? FileToolsActions.ExportFormat.TREE
                                    : FileToolsActions.ExportFormat.TABLE;
                            AppExecutors.io().execute(() -> {
                                try {
                                    File written = archiveTarget != null
                                            ? FileToolsActions.exportArchiveFileList(archiveTarget, archiveTarget.getParentFile(), fmt)
                                            : FileToolsActions.exportFileList(folder, entries, fmt);
                                    AppExecutors.runOnUiIfAlive(context, () -> {
                                        reloadAfterToolChange();
                                        feedback(context.getString(R.string.export_list_done, written.getName()));
                                    });
                                } catch (Exception e) {
                                    AppExecutors.runOnUiIfAlive(context, () -> feedback(
                                            context.getString(R.string.export_list_failed,
                                                    Exceptions.briefMessage(e))));
                                }
                            });
                        })
                        .setNegativeButton(android.R.string.cancel, null));
                context.dialogUtil.styleAlertDialog(formatDialog);
                break;
            }
            case FileToolsDialog.CHECKSUMS:
                dispatchRowMenuAction(s, FileMenuOrder.CHECK);
                break;
            case FileToolsDialog.COMPARE_TEXT:
                dispatchRowMenuAction(s, FileMenuOrder.CMP_TEXT);
                break;
            case FileToolsDialog.EXTRACT:
                // The Tools sheet can open with one archive selected while the
                // adapter is still in multi-select mode; the generic row
                // dispatcher returns early on multi, so call the operation
                // directly instead of losing the tap.
                if (files.size() == 1) fileOps.extractArchive(files.get(0));
                break;
            case FileToolsDialog.PROPERTIES:
                dispatchRowMenuAction(s, FileMenuOrder.PROPERTIES);
                break;
            case FileToolsDialog.BOOKMARK:
                // s.file is the row the menu was opened on, which is not
                // necessarily the only selected row in multi-select mode.
                if (files.size() == 1) context.addBookmark(files.get(0));
                break;
            default:
                break;
        }
    }

    void reloadAfterToolChange() {
        AppExecutors.runOnUiIfAlive(context, () -> context.reloadCurrentFolder());
    }

    static boolean sameParent(File first, File second) {
        try {
            File a = first.getAbsoluteFile().getParentFile();
            File b = second.getAbsoluteFile().getParentFile();
            return a != null && b != null && a.getCanonicalFile().equals(b.getCanonicalFile());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Runs a file long-press menu action against the current selection. Used by
     * configurable bottom-bar buttons so they share the exact same dispatcher,
     * visibility rules and safety guards as the row menu. Returns true when the
     * action was scheduled (or rejected with its own message).
     */
    public boolean executeFileMenuAction(String actionId) {
        if (actionId == null || selectedPositions.isEmpty()) return false;
        // Snapshot on the UI thread before any background menu building. The
        // user can keep selecting or navigate panes while this runs, so the
        // dispatch below only proceeds if the adapter and selection are still
        // the ones this action was started for.
        final Set<Integer> selectionSnapshot =
                sanitizeSelectionPositions(selectedPositions, values.length);
        // These two row-menu entries are silently skipped inside archives;
        // surface that instead of leaving a dead bottom-bar button.
        if (isInZip && (FileMenuOrder.COMPRESS.equals(actionId)
                || FileMenuOrder.BOOKMARK.equals(actionId))) {
            AppExecutors.runOnUiIfAlive(context,
                    () -> feedback( R.string.shortcut_action_unavailable));
            return true;
        }
        int menuPosition = -1;
        for (int position : selectionSnapshot) {
            if (position > 0 && position < values.length) {
                menuPosition = position;
                break;
            }
        }
        if (menuPosition < 0) return false;

        Object selected = values[menuPosition];
        final File file;
        final ZipEntryInfo entry;
        final String fileName;
        if (selected instanceof File selectedFile) {
            file = selectedFile;
            entry = null;
            fileName = selectedFile.getName();
        } else if (selected instanceof ZipEntryInfo selectedEntry) {
            file = null;
            entry = selectedEntry;
            fileName = selectedEntry.getName();
        } else {
            return false;
        }

        final int statePosition = menuPosition;
        final Object stateItem = selected;
        final MenuSelectionSnapshot menuSnapshot = captureMenuSelection();
        AppExecutors.io().execute(() -> {
            try {
                if (!selectionSnapshot.equals(selectedPositions)) return;
                RowMenuState state = buildRowMenuState(statePosition, file, entry, fileName, stateItem,
                        menuSnapshot);
                if (!state.multi) return;
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!isCurrentPaneAdapter()
                            || !selectionSnapshot.equals(selectedPositions)
                            || !state.multi
                            || !selectedTargetPaths(selectionSnapshot)
                                    .equals(new HashSet<>(state.targetPaths))) {
                        return;
                    }
                    if (!isVisibleFileMenuAction(state, actionId)) {
                        feedback( R.string.shortcut_action_unavailable);
                        return;
                    }
                    dispatchRowMenuAction(state, actionId);
                });
            } catch (Exception e) {
                boolean stale = !selectionSnapshot.equals(selectedPositions);
                try {
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        if (!stale) new ErrorUtil(context).showError(e);
                    });
                } catch (Exception ignored) {
                }
            }
        });
        return true;
    }

    private boolean isCurrentPaneAdapter() {
        RecyclerView pane = context.getCurrentPane();
        return pane != null && pane.getAdapter() == this;
    }

    /** Paths represented by a selection, matching buildRowMenuState's list. */
    private Set<String> selectedTargetPaths(Set<Integer> positions) {
        Set<String> paths = new HashSet<>();
        if (positions == null) return paths;
        for (int position : positions) {
            if (position < 0 || position >= values.length) continue;
            Object value = values[position];
            if (value instanceof File selectedFile) paths.add(selectedFile.getPath());
            else if (value instanceof ZipEntryInfo selectedEntry) paths.add(selectedEntry.getFullPath());
        }
        return paths;
    }

    private static boolean isVisibleFileMenuAction(RowMenuState state, String actionId) {
        if (state == null || actionId == null) return false;
        if (state.disabledIds.contains(actionId)) return false;
        for (FileMenuOrder.MenuItem item : state.visibleMenu) {
            if (item != null && actionId.equals(item.id())) return true;
        }
        return false;
    }

    /**
     * Builds and shows a row's long-press menu on demand. Previously this ran
     * on a fresh thread for every bound row (menu model, URI staging, dialog
     * inflation) whether or not the user ever long-pressed it. Press-time
     * state (selection etc.) is also fresher than bind-time snapshots.
     */
    private void showRowMenu(int finalPosition, File file, ZipEntryInfo entry, String fileName, Object item) {
        if (finalPosition <= 0 || finalPosition >= values.length) return;
        context.clearGreen(pane1);
        context.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
        if (isInZip) {
            context.paneStateOps.setCurrentArchiveFolder(pane1, currentZipPath, Arrays.asList(values));
        } else if (file != null)
            context.paneStateOps.setCurrentFolder(file.getParentFile(), getOldValues());

        final MenuSelectionSnapshot menuSnapshot = captureMenuSelection();
        AppExecutors.io().execute(() -> {
            try {
                RowMenuState s = buildRowMenuState(finalPosition, file, entry, fileName, item,
                        menuSnapshot);

                // Long-press Copy/Move: copy or move the selection into the
                // SAME pane — the user navigates folders there and pastes via
                // the floating buttons. Tap keeps the classic opposite-pane flow.
                // Long-press Share opens MT's Quick transfer sheet.
                Consumer<String> longPressAction = longPressId -> {
                    if (isInZip) return;
                    if (FileMenuOrder.COPY.equals(longPressId) || FileMenuOrder.MOVE.equals(longPressId)) {
                        List<Object> selection = new ArrayList<>();
                        if (s.multi) {
                            for (Object target : s.targetItems) {
                                if (target instanceof File) selection.add(target);
                            }
                        } else if (file != null) {
                            selection.add(file);
                        }
                        if (!selection.isEmpty()) {
                            context.paneStateOps.startSamePanePaste(FileMenuOrder.MOVE.equals(longPressId), selection, pane1);
                        }
                    } else if (FileMenuOrder.SHARE.equals(longPressId)) {
                        QuickTransferDialog.show(context, s.pluginFiles);
                    }
                };
                FileMenuDialog.show(context, fileName, s.visibleMenu, isInZip, s.disabledIds,
                        actionId -> dispatchRowMenuAction(s, actionId), longPressAction, s.longPressIds);
            } catch (Exception e) {
                try {
                    new ErrorUtil(context).showError(e);
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void updateFolderCountOnMainScreen(int position) {
    }

    /**
     * Returns the selected files when the selection is exactly one APK or one or
     * more DEX files. Returns null for anything else (kept files, folders, mixed
     * types, archive entries) so the Compare DEX item only shows for valid input.
     */
    List<Object> collectDexCompareItems(Set<Integer> positions) {
        if (positions.isEmpty()) return null;
        List<Object> items = new ArrayList<>();
        boolean hasApk = false;
        for (int position : positions) {
            if (position < 0 || position >= values.length) return null;
            Object selected = values[position];
            String rawName;
            if (selected instanceof File selectedFile) {
                if (selectedFile.isDirectory()) return null;
                rawName = selectedFile.getName();
            } else if (selected instanceof ZipEntryInfo entryInfo) {
                if (entryInfo.isDirectory()) return null;
                rawName = entryInfo.getName();
            } else {
                return null;
            }
            String unwrapped = BackupOpenPolicy.originalName(rawName).toLowerCase(Locale.ROOT);
            if (selected instanceof File && unwrapped.endsWith(".apk")) {
                hasApk = true;
            } else if (!unwrapped.endsWith(".dex")) {
                return null;
            }
            items.add(selected);
        }
        if (hasApk && items.size() != 1) return null;
        return items;
    }

    /** True when both sides expose an Android binary XML document worth comparing. */
    static boolean isAxmlComparable(String name, String ext) {
        String original = BackupOpenPolicy.originalName(name);
        if ("AndroidManifest.xml".equalsIgnoreCase(original)) return true;
        if ("axml".equals(ext)) return true;
        return isArchiveExtension(ext);
    }

    private static boolean isArchiveExtension(String ext) {
        return "apk".equals(ext) || "zip".equals(ext) || "jar".equals(ext);
    }

    private static String extensionOf(String name) {
        return FilenameUtils.getExtension(BackupOpenPolicy.originalName(name))
                .toLowerCase(Locale.ROOT);
    }

    /**
     * True for a nested archive entry: it must be extracted to a file before
     * the AXML comparator opens it, unlike a manifest entry inside a zip,
     * which the comparator can read in place.
     */
    private static boolean needsAxmlStaging(Object item) {
        if (!(item instanceof ZipEntryInfo z)) return false;
        return isArchiveExtension(extensionOf(z.getName()));
    }

    private File resolveAxmlCompareFile(Object o) throws Exception {
        if (o instanceof File f) return f;
        if (o instanceof ZipEntryInfo z) {
            String ext = extensionOf(z.getName());
            // The temp suffix carries only a sanitized extension: entry paths
            // contain '/' separators that createTempFile would reject.
            String suffix = ext.matches("[a-z0-9]{1,8}") ? "." + ext : ".tmp";
            File tmp = File.createTempFile("cmp_axml_", suffix, context.getCacheDir());
            io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt.extractEntry(
                    context, z.getZipFile(), z.getFullPath(), tmp);
            return tmp;
        }
        return null;
    }

    boolean isComparableEntry(Object o) {
        if (o == null) return false;
        if (o instanceof File f) {
            try {
                String n = f.getName();
                if (n == null || n.equals("..")) return false;
                if (f.getAbsolutePath() == null) return false;
            } catch (Exception ignored) { return false; }
            return true;
        }
        if (o instanceof ZipEntryInfo z) {
            try {
                String n = z.getName();
                if (n == null || n.equals("..")) return false;
            } catch (Exception ignored) { return false; }
            return true;
        }
        return false;
    }

    private File resolveCompareFile(Object o) throws Exception {
        if (o instanceof File f) return f;
        if (o instanceof ZipEntryInfo z) {
            // Same sanitization as resolveAxmlCompareFile: entry paths contain
            // '/' separators that createTempFile would reject.
            String ext = extensionOf(z.getName());
            String suffix = ext.matches("[a-z0-9]{1,8}") ? "." + ext : ".tmp";
            File tmp = File.createTempFile("cmp_entry_", suffix, context.getCacheDir());
            io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt.extractEntry(
                    context, z.getZipFile(), z.getFullPath(), tmp);
            return tmp;
        }
        return null;
    }

    private static boolean allRealFiles(List<Object> items) {
        for (Object o : items) {
            if (!(o instanceof File)) return false;
        }
        return true;
    }

    private static List<File> toFileList(List<Object> items) {
        List<File> out = new ArrayList<>(items.size());
        for (Object o : items) out.add((File) o);
        return out;
    }

    private List<File> resolveCompareFileList(List<Object> items) throws Exception {
        List<File> out = new ArrayList<>(items.size());
        for (Object o : items) {
            File f = resolveCompareFile(o);
            if (f != null) out.add(f);
        }
        return out;
    }

    List<Object> singleDexItemList(Object o) {
        if (o == null) return null;
        try {
            String rawName;
            if (o instanceof File f) {
                if (f.isDirectory()) return null;
                rawName = f.getName();
            } else if (o instanceof ZipEntryInfo z) {
                if (z.isDirectory()) return null;
                rawName = z.getName();
            } else {
                return null;
            }
            String unwrapped = BackupOpenPolicy.originalName(rawName).toLowerCase(Locale.ROOT);
            if ((o instanceof File && unwrapped.endsWith(".apk")) || unwrapped.endsWith(".dex")) {
                List<Object> l = new ArrayList<>();
                l.add(o);
                return l;
            }
        } catch (Exception ignored) {}
        return null;
    }

    // The sign dialog handles the APK family only.
    // It renames output with an APK extension pattern.
    // Plain zip and jar signing through apksig is not verified.
    static boolean isSignableFile(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".apk")
                || lower.endsWith(".xapk")
                || lower.endsWith(".apks")
                || lower.endsWith(".apkm")
                || lower.endsWith(".aspk");
    }

    public void handleSwipe(int position) {
        if (position <= 0 || position >= values.length) return;
        Haptics.perform(context.getWindow().getDecorView(), Haptics.Event.SELECTION);
        context.paneStateOps.setCurrentPane(pane1 ? 1 : 2);
        if (isMultiSelectMode) {
            if (rangeStartPosition != null) {
                int start = Math.min(rangeStartPosition, position);
                int end = Math.max(rangeStartPosition, position);
                for (int i = start; i <= end; i++) {
                    selectedPositions.add(i);
                }
                updateFolderCountOnMainScreen(position);
                rangeStartPosition = null;
            } else {
                selectedPositions.add(position);
                rangeStartPosition = position;
                updateFolderCountOnMainScreen(position);
            }
        } else {
            isMultiSelectMode = true;
            rangeStartPosition = position;
            selectedPositions.add(position);
            updateFolderCountOnMainScreen(position);
            context.multiSelect.setMultiSelectModeUI(true);
        }
        notifyDataSetChanged();
    }

    public void handleMultiSelect(int position) {
        if (position <= 0 || position >= values.length) return;
        Haptics.perform(context.getWindow().getDecorView(), Haptics.Event.SELECTION);
        if (selectedPositions.contains(position)) {
            selectedPositions.remove(position);
            if (selectedPositions.isEmpty()) {
                isMultiSelectMode = false;
                rangeStartPosition = null;
                context.multiSelect.setMultiSelectModeUI(false);
                if (isInZip) {
                    List<Object> zipEntryInfos = Arrays.asList(values);
                    context.paneStateOps.setCurrentArchiveFolder(pane1, currentZipPath, zipEntryInfos);
                } else
                    context.paneStateOps.setCurrentFolder(context.paneFolder(pane1), (File[]) values);
            } else
                updateFolderCountOnMainScreen(position);
        } else {
            selectedPositions.add(position);
            updateFolderCountOnMainScreen(position);
            if (!isMultiSelectMode) {
                // Cold toggle (e.g. icon tap): enter selection mode like handleSwipe does.
                isMultiSelectMode = true;
                rangeStartPosition = position;
                context.multiSelect.setMultiSelectModeUI(true);
            }
        }
        notifyDataSetChanged();
    }

    /**
     * Opens every selected text file in the built-in text editor as its own
     * tab. Returns false (and does nothing) when fewer than two selected
     * entries are text files, so single-file Open With keeps its chooser.
     */

    private boolean openSelectedTextEditors() {
        List<File> textFiles = selectedTextFiles();
        if (textFiles.size() < 2) return false;
        fileOpener.openTextEditors(textFiles);
        return true;
    }
    /** Selected plain text files, in position order; used for menu enable state too. */
    private List<File> selectedTextFiles() {
        return selectedTextFiles(selectedPositions);
    }
    List<File> selectedTextFiles(Set<Integer> positions) {
        List<Integer> sorted = new ArrayList<>(positions);
        Collections.sort(sorted);
        List<File> textFiles = new ArrayList<>();
        for (int bp : sorted) {
            if (bp <= 0 || bp >= values.length) continue;
            if (values[bp] instanceof File f && f.isFile() && isTextLikeName(f.getName())) {
                textFiles.add(f);
            }
        }
        return textFiles;
    }

    private static boolean isTextLikeName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        return dot >= 0 && FileUtils.matchExt(lower.substring(dot), FileUtils.TEXT_EXTS);
    }

    public List<Object> getSelectedFiles() {
        List<Object> selectedFiles = new ArrayList<>();
        for (Integer position : selectedPositions) {
            if (position == null || position < 0 || position >= values.length) {
                continue;
            }
            selectedFiles.add(values[position]);
        }
        return selectedFiles;
    }

    public void clearSelection() {
        selectedPositions.clear();
        isMultiSelectMode = false;
        rangeStartPosition = null;
        context.multiSelect.setMultiSelectModeUI(false);
        notifyDataSetChanged();
    }

    public void exitMultiSelectMode() {
        clearSelection();
        if (isInZip) {
            context.paneStateOps.setCurrentArchiveFolder(pane1, currentZipPath, Arrays.asList(values));
        } else {
            context.paneStateOps.setCurrentFolder(context.paneFolder(pane1), (File[]) values);
        }
    }

    public void invertSelection() {
        Haptics.perform(context.getWindow().getDecorView(), Haptics.Event.SELECTION);
        isMultiSelectMode = true;
        for (int i = (isInZip ? 0 : 1); i < values.length; i++) {
            if (selectedPositions.contains(i)) selectedPositions.remove(i);
            else selectedPositions.add(i);
        }
        notifyDataSetChanged();
    }

    public void selectSameType() {
        if (selectedPositions.isEmpty() || values.length == 0) return;
        int refPos = -1;
        for (int pos : selectedPositions) {
            if (pos >= 0 && pos < values.length) {
                refPos = pos;
                break;
            }
        }
        if (refPos < 0 || values[refPos] == null) return;
        Haptics.perform(context.getWindow().getDecorView(), Haptics.Event.SELECTION);
        Object ref = values[refPos];
        boolean refIsFolder = isInZip ? ((ZipEntryInfo) ref).isDirectory() : ((File) ref).isDirectory();
        String refName = ref instanceof File ? ((File) ref).getName() : ((ZipEntryInfo) ref).getName();
        String refExt = FilenameUtils.getExtension(refName).toLowerCase(Locale.ROOT);

        isMultiSelectMode = true;
        selectedPositions.clear();
        for (int i = (isInZip ? 0 : 1); i < values.length; i++) {
            Object o = values[i];
            if (!(o instanceof File) && !(o instanceof ZipEntryInfo)) continue;
            boolean isFolder = isInZip ? ((ZipEntryInfo) o).isDirectory() : ((File) o).isDirectory();
            if (refIsFolder) {
                if (isFolder) selectedPositions.add(i);
            } else if (!isFolder) {
                String n = o instanceof File ? ((File) o).getName() : ((ZipEntryInfo) o).getName();
                if (FilenameUtils.getExtension(n).toLowerCase(Locale.ROOT).equals(refExt))
                    selectedPositions.add(i);
            }
        }
        notifyDataSetChanged();
    }

    public void selectAll() {
        Haptics.perform(context.getWindow().getDecorView(), Haptics.Event.SELECTION);
        isMultiSelectMode = true;
        for (int i = (isInZip ? 0 : 1); i < values.length; i++) selectedPositions.add(i);
        notifyDataSetChanged();
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onDetachedFromRecyclerView(recyclerView);
        iconLoader.cancel();
    }
}
