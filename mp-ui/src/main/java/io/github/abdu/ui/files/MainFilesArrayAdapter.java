package io.github.abdu.ui.files;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.files.FolderPinsPort;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.apk.ApkManifestEditor;
import io.github.abdu.ui.apk.ApkToolsHandler;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.domain.settings.main.ListPrefsPort;
import io.github.abdu.ui.files.EntryDialogs;
import io.github.abdu.ui.media.BatchImageTools;
import io.github.abdu.domain.viewer.web.ProjectStructureReport;
import io.github.abdu.plugins.ipc.ExternalActions;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.main.FileIconLoader;
import io.github.abdu.ui.main.ArchiveIntegrityDialog;
import io.github.abdu.ui.main.CommandHelper;
import io.github.abdu.ui.main.FileOperationsHelper;
import io.github.abdu.ui.main.FilePropertiesDialog;
import io.github.abdu.ui.main.FileRowStyle;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.files.ChecksumDialogs;
import io.github.abdu.ui.files.FileMenuOrder;
import io.github.abdu.ui.main.SwipeTouchListener;
import io.github.abdu.ui.common.util.UIHelper;
import io.github.abdu.util.io.FileUtils;
import android.content.ClipData;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;









public class MainFilesArrayAdapter extends RecyclerView.Adapter<MainFilesArrayAdapter.ViewHolder> {
    /** Pane folder pins through the domain port. */
    static FolderPinsPort folderPins() {
        return MainFilesAdapterAccessOps.folderPins();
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
    public void setSearchResultsMode(boolean mode) { MainFilesAdapterSelectionOps.setSearchResultsMode(this, mode); }
    public boolean isSearchResultsMode() { return MainFilesAdapterSelectionOps.isSearchResultsMode(this); }
    public final boolean pane1; //THIS IS WHETHER THE ADAPTER IS FOR PANE 1 OR 2 NOT THE LAST CLICKED PANE
    private final DialogUtil dialogUtil;
    private final UIHelper uiHelper;
    final FileIconLoader iconLoader;
    private final ApkManifestEditor manifestEditor;
    final ChecksumDialogs checksumDialogs;
    final ArchiveIntegrityDialog archiveIntegrityDialog;
    final FilePropertiesDialog propertiesDialog;
    final FileOperationsHelper fileOps;
    public FileOperationsHelper getFileOperations() { return MainFilesAdapterAccessOps.getFileOperations(this); }
    final ApkToolsHandler apkTools;
    final CommandHelper commandHelper;
    final BatchImageTools batchImages;
    final FileOpener fileOpener;
    public FileOpener getFileOpener() { return MainFilesAdapterAccessOps.getFileOpener(this); }
    final EntryDialogs entryDialogs;
    final ListPrefsPort listPrefs;

    /** Row metrics snapshotted once: bind previously re-read prefs per row. */
    final FileRowStyle rowStyle;
    /** Memoized isDir per listing (one adapter instance == one listing). */
    final Map<String, Boolean> dirMemo = new HashMap<>();
    final Set<String> pinnedFolders;
    public void setMultiSelectMode(boolean multiSelectMode) { context.multiSelect.setMultiSelectModeUI(isMultiSelectMode = multiSelectMode); }
    boolean isMultiSelectMode = false;
    public boolean isMultiSelectMode() { return isMultiSelectMode; }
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
        return MainFilesAdapterSelectionOps.sanitizeSelectionPositions(positions, valuesLength);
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


    /** Target of the synthetic ".." row, resolved once per listing. */
    final File upFile;
    final File upZipFile;
    final String upZipPath;

    public File getUpZipFile() { return MainFilesAdapterNavOps.getUpZipFile(this); }


    public boolean goUp() { return MainFilesAdapterNavOps.goUp(this, false); }

    public boolean goUpOnBack() { return MainFilesAdapterNavOps.goUpOnBack(this); }

    /** Parent folder / parent archive location the ".." row navigates to. */
    public boolean goUp(boolean blink) {
        return MainFilesAdapterNavOps.goUp(this, blink);
    }

    /** True when the row at {@code position} is the synthetic parent entry. */
    public boolean isUpRow(int position) {
        return MainFilesAdapterNavOps.isUpRow(this, position);
    }

    static final int GREEN_NAME = 0xFF7ED957;

    public int findPositionByName(String name) { return MainFilesAdapterNavOps.findPositionByName(this, name); }

    private static Object[] getNewValues(Object[] values, File parentFile) { return MainFilesAdapterNavOps.getNewValues(values, parentFile); }


    /** Entries currently shown (including the up-dir at index 0), for callers that must not re-list. */
    public File[] getShownFiles() {
        return MainFilesAdapterRowOps.getShownFiles(this);
    }

    /**
     * Directory test that also works for root-only paths. A plain
     * {@link File} wrapping e.g. {@code /data/data/...} reports neither
     * directory nor file (the app uid cannot stat it), which previously made
     * the ".." entry fall into the open-as-file branch and fail in
     * {@code PrivilegeManager.Root.streamFromRoot}. Ask the elevated backend instead.
     */
    private boolean isDir(File f) {
        return MainFilesAdapterRowOps.isDir(this, f);
    }

    /**
     * Symlink detection for the row badge. Shizuku listings carry the flag
     * from ls; plain listings compare the canonical path (java File follows
     * links for isDirectory/isFile, so this is display-only there).
     */
    static boolean isSymlink(File f) {
        return MainFilesAdapterRowOps.isSymlink(f);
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

    void feedback(CharSequence message) { MainFilesAdapterFeedbackOps.feedback(this, message); }

    void feedback(@androidx.annotation.StringRes int resId) {
        MainFilesAdapterFeedbackOps.feedback(this, resId);
    }

    /** Reloads cached row metrics, date format, and permission display after Settings changes. */
    public void reloadDisplayPrefs() {
        MainFilesAdapterFeedbackOps.reloadDisplayPrefs(this);
    }

    /** Cancels pending icon/size loads; MainActivity calls this on navigation. */
    public void cancelIconLoader() {
        MainFilesAdapterFeedbackOps.cancelIconLoader(this);
    }


    public void openWithForFile(File file, String fileName) { MainFilesAdapterRowOps.openWithForFile(this, file, fileName); }

    /** Zip-aware variant so editors launched from an archive know the entry's source. */
    public void openWithForFile(File file, String fileName, File zipFile, String zipEntryPath) {
        MainFilesAdapterRowOps.openWithForFile(this, file, fileName, zipFile, zipEntryPath);
    }

    @Override
    public int getItemCount() { return values.length; }

    public Object getItem(int position) { return MainFilesAdapterAccessOps.getItem(this, position); }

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
        return MainFilesAdapterBindOps.onCreateViewHolder(this, parent, viewType);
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
        MainFilesAdapterBindOps.runExternalFileAction(context, entry, files, uris, onResultCleanup);
    }

    /** Four-arg convenience for callers without result cleanup. */
    public static void runExternalFileAction(MainActivity context,
                                             ExternalActions.Entry entry,
                                             List<File> files, List<Uri> uris) {
        MainFilesAdapterBindOps.runExternalFileAction(context, entry, files, uris);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        MainFilesAdapterBindOps.onBindViewHolder(this, holder, position);
    }

    /**
     * True when every targeted entry is a directory, so file-only actions
     * (Share, Open with) cannot do anything meaningful and are disabled.
     */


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







    public boolean executeFileMenuAction(String actionId) { return MainFilesFileMenuOps.executeFileMenuAction(this, actionId); }




    private void showRowMenu(int finalPosition, File file, ZipEntryInfo entry, String fileName, Object item) { MainFilesFileMenuOps.showRowMenu(this, finalPosition, file, entry, fileName, item); }

    boolean mfaMultiSelectMode() { return isMultiSelectMode; }
    void mfaMultiSelectMode(boolean v) { isMultiSelectMode = v; }
    Integer mfaRangeStartPosition() { return rangeStartPosition; }
    void mfaRangeStartPosition(Integer v) { rangeStartPosition = v; }




    private static String extensionOf(String name) { return MainFilesCompareOps.extensionOf(null, name); }










    public void handleSwipe(int position) { MainFilesMultiSelectOps.handleSwipe(this, position); }

    public void handleMultiSelect(int position) { MainFilesMultiSelectOps.handleMultiSelect(this, position); }

    private List<File> selectedTextFiles() { return MainFilesMultiSelectOps.selectedTextFiles(this); }
    List<File> selectedTextFiles(Set<Integer> positions) { return MainFilesMultiSelectOps.selectedTextFiles(this, positions); }


    public List<Object> getSelectedFiles() { return MainFilesMultiSelectOps.getSelectedFiles(this); }

    public void clearSelection() { MainFilesMultiSelectOps.clearSelection(this); }

    public void exitMultiSelectMode() { MainFilesMultiSelectOps.exitMultiSelectMode(this); }

    public void invertSelection() { MainFilesMultiSelectOps.invertSelection(this); }

    public void selectSameType() { MainFilesMultiSelectOps.selectSameType(this); }

    public void selectAll() { MainFilesMultiSelectOps.selectAll(this); }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onDetachedFromRecyclerView(recyclerView);
        iconLoader.cancel();
    }
}
