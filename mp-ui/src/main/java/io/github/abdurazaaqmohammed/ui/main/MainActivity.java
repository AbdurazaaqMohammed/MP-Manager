package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.ui.viewer.elf.CfgDialog;
import io.github.abdurazaaqmohammed.re.api.CfgGraph;
import io.github.abdurazaaqmohammed.ui.media.BatchImageTools;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.system.UpdateController;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.files.DirSizeStore;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.apk.ApkResultHandler;
import io.github.abdurazaaqmohammed.ui.apk.BuildApkDialogHelper;
import io.github.abdurazaaqmohammed.ui.files.BookmarksController;
import io.github.abdurazaaqmohammed.ui.files.BookmarksAdapter;
import io.github.abdurazaaqmohammed.ui.files.FileSearchController;
import io.github.abdurazaaqmohammed.ui.files.FtpController;
import io.github.abdurazaaqmohammed.ui.files.settings.MainSettingsActivity;
import io.github.abdurazaaqmohammed.ui.files.MultiSelectController;
import io.github.abdurazaaqmohammed.ui.files.NavigationHistoryEntry;
import io.github.abdurazaaqmohammed.ui.files.PaneNavigationController;
import io.github.abdurazaaqmohammed.ui.files.RightMenuController;
import io.github.abdurazaaqmohammed.ui.files.SidebarController;
import io.github.abdurazaaqmohammed.ui.files.SortFilterController;
import io.github.abdurazaaqmohammed.ui.files.network.NetworkController;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.ui.system.DeadManProtectedRulesDialog;
import io.github.abdurazaaqmohammed.ui.system.ToolLauncher;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginTrust;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.HistoryAdapter;
import io.github.abdurazaaqmohammed.ui.main.LauncherIcons;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import io.github.abdurazaaqmohammed.ui.main.ZipListingOps.ZipRead;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import androidx.core.view.GestureDetectorCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.abdurazaaqmohammed.ui.apk.Aapt2DecompileDialog;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

import io.github.codehasan.colorpicker.services.ColorPickerService;
import io.github.ratul.topactivity.ui.UiAnalysisFlow;
import io.github.abdurazaaqmohammed.ui.player.media.MiniPlayerDialog;
import io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalysis;
import io.github.abdurazaaqmohammed.ui.apk.frida.FridaGadgetBundleDialogs;
import io.github.abdurazaaqmohammed.ui.dex.JadxDecompileDialogs;

public class MainActivity extends BaseActivity implements PaneNavigationController.Host,
        io.github.abdurazaaqmohammed.re.api.ReHost, io.github.abdurazaaqmohammed.ui.media.BatchImageTools.Host,
        io.github.abdurazaaqmohammed.ui.files.FileOpener.Host, io.github.abdurazaaqmohammed.ui.apk.ApkOverlayTools.Host,
        io.github.abdurazaaqmohammed.ui.files.BookmarksController.Host,
        io.github.abdurazaaqmohammed.ui.files.SidebarController.Host,
        io.github.abdurazaaqmohammed.ui.files.RightMenuHost,
        io.github.abdurazaaqmohammed.feature.files.SettingsHost,
        io.github.abdurazaaqmohammed.ui.apk.MergeUtilHost,
        io.github.abdurazaaqmohammed.ui.apk.ApkResultHandlerHost,
        io.github.abdurazaaqmohammed.ui.files.network.NetworkController.Host {
    /** Row metric and folder behavior prefs through the domain port. */
    static io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort uiPrefs() {
        return UiPortsPrefs.uiPrefs();
    }
    /** Folder-size cache through the domain port. */
    static DirSizeStore store() {
        return UiPortsFiles.dirSizeStore();
    }

    static {
        // One-time host wiring: ui.common stays free of feature/ui.main imports; the shell
        // injects host actions before BaseActivity.onCreate reaches ThemeRegistry.applySaved.
        ThemeRegistry.setLauncherIconApplier(LauncherIcons::sync);
        UIHelper.setSignSettingsOpener(SignatureKeyDialog::show);
        UIHelper.setSettingsOpener(activity -> {
            if (activity instanceof MainActivity main) main.showSettingsDialog();
        });
        DeadManWarningDialog.setRuleDialogOpener(DeadManProtectedRulesDialog::show);
    }

    static WeakReference<MainActivity> CURRENT = new WeakReference<>(null);

    public static MainActivity current() {
        return CURRENT.get();
    }

    boolean logEnabled;
    File homeDir1;
    File homeDir2;
    MediaProjectionManager mediaProjectionManager;
    public File pane1Folder;
    public File pane2Folder;
    public int lastPaneSelected = 1;
    public DialogUtil dialogUtil;
    public UIHelper uiHelper;
    final PaneNavigationController navigation = new PaneNavigationController(this);

    public PaneNavigationController getNavigation() {
        return navigation;
    }
    HistoryAdapter historyAdapter;
    public DrawerLayout drawerLayout;
    int touchedPane;
    float paneTouchDownX;
    float paneTouchDownY;
    boolean paneSelectedOnGesture;
    BottomSheetBehavior<LinearLayout> bottomSheetBehavior;
    public boolean isSidebarDrawerOpen;
    public boolean isBookmarksDrawerOpen;
    boolean isRightDrawerOpen;
    TextView batteryMonitorText;
    Runnable batteryTicker;

    public Handler handler;
    @Override public Handler mainHandler() { return handler; }
    @Override public boolean uiAlive() { return !isFinishing() && !isDestroyed(); }
    @Override public void feedback(CharSequence message) { MpFeedback.show(this, message, findViewById(R.id.bottomBar)); }
    @Override public Context hostContext() { return this; }
    @Override public Resources rss() { return rss; }
    @Override public void setImagePickCallback(java.util.function.Consumer<android.net.Uri> callback) { overlayImageCallback = callback == null ? null : callback::accept; }
    @Override public void showAntisplitDialog(File file) { io.github.abdurazaaqmohammed.ui.apk.MergeUtil.showAntisplitDialog(file, this); }
    @Override public BookmarksAdapter createBookmarksAdapter(ArrayList<File> values, BookmarksAdapter.Callbacks callbacks) { return new BookmarksAdapter(this, values, callbacks); }
    @Override public void showBookmarkShortcutDialog(File file, String label) { new io.github.abdurazaaqmohammed.ui.files.BookmarkShortcutDialog(this, file, label).show(); }
    @Override public <T extends View> T hostViewById(int id) { return findViewById(id); }
    @Override public MaterialAlertDialogBuilder hostDialogBuilder() { return dialogUtil.getDialogBuilder(); }
    @Override public boolean openToolLauncher(String id) { return io.github.abdurazaaqmohammed.ui.system.ToolLauncher.open(this, id); }
    @Override public void pinToolShortcut(io.github.abdurazaaqmohammed.feature.system.ToolRegistry.ToolItem tool) { io.github.abdurazaaqmohammed.ui.system.ToolShortcuts.pin(this, tool); }
    @Override public void showMinimizedProcessesList() { io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors.showListDialog(this); }
    @Override public void showMenuEditTip() { io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog.show(this, io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog.SURFACE_SIDEBAR); }
    @Override public void showBookmarkShortcut(File file, String label) { new io.github.abdurazaaqmohammed.ui.files.BookmarkShortcutDialog(this, file, label).show(); }
    @Override public void showArchivePasswords() { io.github.abdurazaaqmohammed.ui.common.ArchivePasswordsDialog.show(this); }
    @Override public void ensurePluginTrusted(io.github.abdurazaaqmohammed.plugins.ipc.PluginHost.ExternalPlugin plugin, Runnable onTrusted) { PluginTrust.ensureTrusted(this, plugin, onTrusted); }
    @Override public void showRecycleBinDialog(Consumer<String> onJump, Runnable onChanged) { io.github.abdurazaaqmohammed.ui.files.RecycleBinDialog.show(this, onJump, onChanged); }
    @Override public void closeRightMenuDrawer() { drawerLayout.closeDrawer(GravityCompat.END); }
    @Override public void swapPaneFolders() { File temp = pane1Folder; pane1Folder = pane2Folder; pane2Folder = temp; }
    @Override public void showBatchReplaceDialog() { io.github.abdurazaaqmohammed.ui.files.BatchTextReplaceDialog.show(this); }
    @Override public void showAxmlBulkReplaceDialog() { io.github.abdurazaaqmohammed.ui.files.AxmlBulkReplaceDialog.show(this); }
    @Override public Class<?> mainActivityClass() { return MainActivity.class; }
    @Override public android.view.View.OnClickListener showSignSettingsDialog() { return uiHelper.showSignSettingsDialog(); }
    @Override public androidx.appcompat.app.AppCompatActivity hostActivity() { return this; }
    @Override public int lastPaneSelected() { return lastPaneSelected; }
    @Override public android.view.View.OnClickListener signSettingsDialogListener() { return uiHelper.showSignSettingsDialog(); }
    @Override public File pane1Folder() { return pane1Folder; }
    @Override public File pane2Folder() { return pane2Folder; }
    @Override public void showError(Exception error) { new ErrorUtil(this).showError(error); }
    @Override public io.github.abdurazaaqmohammed.ui.network.NetworkConnectionsDialog createConnectionsDialog(NetworkController controller) { return new io.github.abdurazaaqmohammed.ui.network.NetworkConnectionsDialog(this, controller); }
    @Override public ActivityResultLauncher<String> registerLocalNetworkPermission(java.util.function.Consumer<Boolean> onResult) { return registerForActivityResult(new ActivityResultContracts.RequestPermission(), onResult::accept); }
    @Override public ActivityResultLauncher<String[]> registerPrivateKeyPicker(java.util.function.Consumer<android.net.Uri> onResult) { return registerForActivityResult(new ActivityResultContracts.OpenDocument(), onResult::accept); }

    boolean systemTheme;
    public int theme;
    boolean checkForUpdates;
    File[] currentPane1Files;
    File[] currentPane2Files;
    List<ZipEntryInfo> currentPane1ZipEntries;
    List<ZipEntryInfo> currentPane2ZipEntries;
    final SortFilterController sortFilter = new SortFilterController(this);
    // In-memory set of absolute paths hidden from listings during a timed undo window; never
    // persisted: a process death simply shows the files again.
    final Set<String> pendingDeletes = ConcurrentHashMap.newKeySet();

    public void addPendingDeletes(java.util.Collection<String> paths) {
        if (paths != null) pendingDeletes.addAll(paths);
    }
    final MainLifecycleOps lifecycleOps = new MainLifecycleOps(this);
    final MainExitFlowOps exitFlowOps = new MainExitFlowOps(this);
    final MainZipBindOps zipBindOps = new MainZipBindOps(this);
    final MainPaneStateOps paneStateOps = new MainPaneStateOps(this);
    final MainPaneRefreshOps paneRefreshOps = new MainPaneRefreshOps(this);
    final MainCompareOps compareOps = new MainCompareOps(this);
    final MainSetupOps setupOps = new MainSetupOps(this);
    final MainArchiveParentOps archiveParentOps = new MainArchiveParentOps(this);
    final MainNavTouchOps navTouchOps = new MainNavTouchOps(this);
    final MainExternalLaunchOps externalLaunchOps = new MainExternalLaunchOps(this);
    final MainLocateDiffOps locateDiffOps = new MainLocateDiffOps(this);

    public void removePendingDeletes(java.util.Collection<String> paths) {
        if (paths != null) pendingDeletes.removeAll(paths);
    }

    boolean isPendingDelete(File f) {
        return f != null && pendingDeletes.contains(f.getAbsolutePath());
    }

    boolean isPendingDeleteOrDescendant(File f) { return paneStateOps.isPendingDeleteOrDescendant(f); }

    final FileSearchController fileSearch = new FileSearchController(this);
    /** Right (more-options) drawer content; see RightMenuController. */
    final RightMenuController rightMenu = new RightMenuController(this, fileSearch, sortFilter);
    final SidebarController sidebar = new SidebarController(this);
    boolean lastCanGoBack;
    boolean lastCanGoForward;
    boolean trackingDrawerLaunch;
    boolean drawerLaunchedActivity;
    int pendingBackgroundDrawerClose;

    public RightMenuController getRightMenu() { return rightMenu; }
    public SidebarController getSidebar() { return sidebar; }
    /** Same-pane copy/move: long-press Copy/Move in the file menu, navigate, paste. */
    final SamePanePasteController samePanePaste = new SamePanePasteController(this);
    final BookmarksController bookmarksUI = new BookmarksController(this);
    final MultiSelectController multiSelect = new MultiSelectController(this);
    final FtpController ftp = new FtpController(this);
    final NetworkController network = new NetworkController(this);
    public NetworkController getNetwork() { return network; }
    public FtpController getFtp() {
        return ftp;
    }
    final ApkResultHandler apkResults = new ApkResultHandler(this);
    final UpdateController updates = new UpdateController(this);
    final PaneHighlightController paneHighlight = new PaneHighlightController(this);
    Snackbar activeArchivePasswordSnackbar;
    androidx.appcompat.app.AlertDialog legacyResetDialog;
    String pane1PasswordNoticeArchive;
    String pane2PasswordNoticeArchive;

    /**
     * Cold-start listing worker: listFiles/filter/sort run here so first paint
     * never waits on storage I/O. Shared io pool: the per-pane generation
     * guards drop stale results, so concurrent loads stay safe.
     */
    final ExecutorService listingExecutor = AppExecutors.io();
    final ExecutorService statsExecutor = AppExecutors.io();
    public static final String EXTRA_BACK_EXITS_SHARE = "back_exits_share";
    boolean backExitsShare;
    /** Generation per pane: a stale background listing never overwrites a newer pane. */
    volatile long paneLoadGen1;
    volatile long paneLoadGen2;
    /** Cached decompiled-APK build type per pane, computed during listing (see load paths). */
    volatile String pane1BuildType;
    volatile String pane2BuildType;
    /** Per-pane compile FABs, resolved once in setupNavigationButtons(). */
    View buildPane1Button;
    View buildPane2Button;
    /** Per-pane compact deferred archive Save FABs + count badges. */
    View saveArchiveContainerPane1;
    View saveArchiveContainerPane2;
    View saveArchivePane1Button;
    View saveArchivePane2Button;
    TextView saveArchiveBadgePane1;
    TextView saveArchiveBadgePane2;
    boolean bypassArchiveExitGuard = false;
    boolean initialPane1Loaded = false;
    boolean initialPane2Loaded = false;
    void markInitialPaneLoaded(boolean pane1) {
        if (pane1) initialPane1Loaded = true;
        else initialPane2Loaded = true;
    }
    /** Folder counts can finish after a newer pane or archive has been selected. */
    final java.util.concurrent.atomic.AtomicLong folderHeaderGeneration =
            new java.util.concurrent.atomic.AtomicLong();
    String pendingDirToLoad;
    String pendingHighlightName;
    public ActivityResultLauncher<String> permissionLauncher() {
        return requestPermissionLauncher;
    }
    public void setSystemTheme(boolean systemTheme) {
        this.systemTheme = systemTheme;
    }
    public boolean isLogEnabled() {
        return logEnabled;
    }
    public void setLogEnabled(boolean logEnabled) { paneStateOps.setLogEnabled(logEnabled); }
    public boolean isCheckForUpdates() {
        return checkForUpdates;
    }
    public void setCheckForUpdates(boolean checkForUpdates) {
        this.checkForUpdates = checkForUpdates;
    }
    public File getHomeDir1() {
        return homeDir1;
    }
    public void setHomeDir1(File homeDir1) {
        this.homeDir1 = homeDir1;
    }
    public File getHomeDir2() {
        return homeDir2;
    }
    public void setHomeDir2(File homeDir2) {
        this.homeDir2 = homeDir2;
    }
    public View.OnTouchListener bottomBarTouchListener() {
        return bottomBarTouchListener;
    }
    boolean bottomBarCanScrollHorizontally(int direction) {
        View scroll = findViewById(R.id.bottomBarScroll);
        return scroll instanceof android.widget.HorizontalScrollView hsv
                && hsv.canScrollHorizontally(direction);
    }
    public File[] paneFiles(boolean pane1) {
        return pane1 ? currentPane1Files : currentPane2Files;
    }
    public List<ZipEntryInfo> paneZipEntries(boolean pane1) {
        return pane1 ? currentPane1ZipEntries : currentPane2ZipEntries;
    }
    MiniPlayerDialog miniPlayerDialog;
    boolean isBackPressedToExit;
    boolean needsRefreshOnResume;
    final Runnable resetExitPrompt = () -> isBackPressedToExit = false;
    GestureDetectorCompat bottomBarGestureDetector;
    View.OnTouchListener bottomBarTouchListener;
    BottomBarViewBinder bottomBarBinder;
    ListView historyList;
    public ArrayList<File> getBookmarks() {
        return bookmarksUI.getBookmarks();
    }
    public void addBookmark(File toBookmark) { MediaLaunchOps.addBookmark(this, toBookmark); }
    public void openImageViewer(String filePath) { MediaLaunchOps.openImageViewer(this, filePath); }
    public void openImageViewer(String filePath, File zipFile, String zipEntryPath) { MediaLaunchOps.openImageViewer(this, filePath, zipFile, zipEntryPath); }
    private static String fileExtension(String name) { return MediaLaunchOps.fileExtension(name); }
    public void playMediaFile(String filePath) { MediaLaunchOps.playMediaFile(this, filePath); }
    public void showMiniPlayer() { MediaLaunchOps.showMiniPlayer(this); }
    PaneSplitController paneSplitController;

    void setupPaneDivider(@Nullable Bundle savedInstanceState) {
        if (paneSplitController == null) paneSplitController = new PaneSplitController(this);
        paneSplitController.setupPaneDivider(savedInstanceState);
    }

    public void setPaneResizeMode(boolean enabled) {
        if (paneSplitController == null) paneSplitController = new PaneSplitController(this);
        paneSplitController.setPaneResizeMode(enabled);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) { lifecycleOps.onSaveInstanceState(outState); super.onSaveInstanceState(outState); }
    @Override
    protected void onPause() { super.onPause(); lifecycleOps.onPause(); }
    @Override
    protected void onStop() { super.onStop(); lifecycleOps.onStop(); }
    @Override
    public void startActivityForResult(Intent intent, int requestCode, @Nullable Bundle options) { lifecycleOps.startActivityForResult(intent, requestCode, options); super.startActivityForResult(intent, requestCode, options); }
    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) { lifecycleOps.onRequestPermissionsResult(requestCode, permissions, grantResults); super.onRequestPermissionsResult(requestCode, permissions, grantResults); }
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) { super.onActivityResult(requestCode, resultCode, data); lifecycleOps.onActivityResult(requestCode, resultCode, data); }
    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) { super.onConfigurationChanged(newConfig); lifecycleOps.onConfigurationChanged(newConfig); }

    public void runFromDrawer(int drawerGravity, Runnable action) { DrawerFlowOps.runFromDrawer(this, drawerGravity, action); }
    public void openSidebarDrawer() { DrawerFlowOps.openSidebarDrawer(this); }
    public void closeSidebarDrawer() { DrawerFlowOps.closeSidebarDrawer(this); }
    void checkStoragePerm() { DrawerFlowOps.checkStoragePerm(this); }

    /** True for files staged under the app's own cache/files dirs for editing. */
    boolean isStagedEditPath(File file) { return paneStateOps.isStagedEditPath(file); }

    /** True when the selected pane is browsing a zip-family archive. */
    boolean paneFolderIsEditableArchive(boolean pane1) { return paneStateOps.paneFolderIsEditableArchive(pane1); }

    public void handleModifiedFileResult(Uri uri) {
        apkResults.handleModifiedFileResult(uri);
    }

    public void handleModifiedFileResult(Uri uri, String entryPath, String zipFileExtra) {
        apkResults.handleModifiedFileResult(uri, entryPath, zipFileExtra);
    }

    public void offerOuterUpdate(File zipFile, boolean pane1) {
        try {
            apkResults.offerOuterUpdate(zipFile, pane1);
        } catch (Exception ignored) {
        }
    }

    public File outermostArchive(File staged) { return compareOps.outermostArchive(staged); }

    /** First-drawer-open path: bookmarks views + async sidebar data, exactly once. */
    boolean sidebarReady;

    /** Builds the history list + bookmarks pager on first use, never on cold start. */
    boolean bookmarksReady;

    public void openBookmarksDrawer() { BookmarksLazyInitOps.openBookmarksDrawer(this); }
    public void ensureBookmarksReady() { BookmarksLazyInitOps.ensureBookmarksReady(this); }
    public void closeBookmarksDrawer() { BookmarksLazyInitOps.closeBookmarksDrawer(this); }
    public void setBookmarksDrawerDraggable(boolean draggable) { BookmarksLazyInitOps.setBookmarksDrawerDraggable(this, draggable); }

    public void clearPaneSelection(boolean pane1) {
        multiSelect.clearPaneSelection(pane1);
    }

    public void setMultiSelectModeUI(boolean enabled) {
        multiSelect.setMultiSelectModeUI(enabled);
    }

    public void onPaneTouched(int pane) {
        multiSelect.onPaneTouched(pane);
    }

    public boolean isSelectionModeActive() {
        return multiSelect != null && multiSelect.isActive();
    }

    public MultiSelectController getMultiSelectController() {
        return multiSelect;
    }

    void setupSidebar() {
        sidebar.setupSidebar();
    }

    public List<String> getSidebarSectionOrder() {
        return sidebar.getSidebarSectionOrder();
    }

    public void refreshSidebar(List<String> sectionOrder) {
        sidebar.refreshSidebar(sectionOrder);
    }

    /** Surprise-arrival sidebar refresh (resume, root probe): I/O off-main. */
    public void refreshSidebarAsync(List<String> sectionOrder) {
        try {
            sidebar.refreshSidebarAsync(sectionOrder != null ? sectionOrder : getSidebarSectionOrder());
        } catch (Exception ignored) {
        }
    }

    public boolean openBuiltInSidebarTool(String id) {
        return sidebar.openBuiltInTool(id);
    }

    UiAnalysisFlow uiAnalysisFlow;

    public void openColorPickerTool() { SystemToolsFlowOps.openColorPickerTool(this); }
    public void openLayoutInspectorTool() { SystemToolsFlowOps.openLayoutInspectorTool(this); }

    /** Bookmarks state, forwarded to BookmarksController (used by SidebarController). */
    public List<String> bookmarkGroups() {
        return bookmarksUI.bookmarkGroups();
    }

    public Map<String, String> bookmarkLabels() {
        return bookmarksUI.bookmarkLabels();
    }

    public ArrayList<File> groupBookmarks(String group) {
        return bookmarksUI.groupBookmarks(group);
    }

    public int findBookmarkIndex(String key, String path) {
        return bookmarksUI.findBookmarkIndex(key, path);
    }

    public void showBookmarkMenu(String key, int index, View anchor) {
        bookmarksUI.showBookmarkMenu(key, index, anchor);
    }

    public void moveBookmark(String key, String fromPath, String toPath) {
        bookmarksUI.moveBookmark(key, fromPath, toPath);
    }

    public void saveBookmarkOrder(String key, List<File> ordered) {
        bookmarksUI.saveBookmarkOrder(key, ordered);
    }

    public RecyclerView getCurrentPane() {
        return findViewById(lastPaneSelected == 1 ? R.id.listViewPane1 : R.id.listViewPane2);
    }

    public Resources rss;

    ActivityResultLauncher<String> requestPermissionLauncher;
    Runnable notificationPermissionContinuation;
    final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                Runnable continuation = notificationPermissionContinuation;
                notificationPermissionContinuation = null;
                if (continuation != null) continuation.run();
            });
    final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            isServiceBound = true;
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            // Keep the binding flag until unbindService runs.
        }
    };
    boolean isServiceBound = false;
    Consumer<ActivityResult> pendingExternalFile;
    Consumer<ActivityResult> pendingExternalSetting;
    final ActivityResultLauncher<Intent> externalFileLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        Consumer<ActivityResult> cb = pendingExternalFile;
        pendingExternalFile = null;
        if (cb != null) {
            try {
                cb.accept(result);
            } catch (Exception ignored) {
            }
        }
    });
    final ActivityResultLauncher<Intent> externalSettingLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        Consumer<ActivityResult> cb = pendingExternalSetting;
        pendingExternalSetting = null;
        if (cb != null) {
            try {
                cb.accept(result);
            } catch (Exception ignored) {
            }
        }
    });

    /** Launches an external file-plugin activity; result goes to cb (may be null). */
    public void launchExternalFile(Intent intent, Consumer<ActivityResult> cb) { externalLaunchOps.launchExternalFile(intent, cb); }

    Consumer<ActivityResult> pendingExternalApk;
    final ActivityResultLauncher<Intent> externalApkLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        Consumer<ActivityResult> cb = pendingExternalApk;
        pendingExternalApk = null;
        if (cb != null) {
            try {
                cb.accept(result);
            } catch (Exception ignored) {
            }
        }
    });

    /** Launches an external APK-plugin activity; result goes to cb (may be null). */
    public void launchExternalApk(Intent intent, Consumer<ActivityResult> cb) { externalLaunchOps.launchExternalApk(intent, cb); }

    /** Launches an external setting config activity; result goes to cb (may be null). */
    public void launchExternalSetting(Intent intent, Consumer<ActivityResult> cb) { externalLaunchOps.launchExternalSetting(intent, cb); }

    final ActivityResultLauncher<Intent> colorPickerLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        if (result.getResultCode() == RESULT_OK) {
            Intent serviceIntent = new Intent(this, ColorPickerService.class)
            .putExtra(ColorPickerService.EXTRA_RESULT_CODE, result.getResultCode())
            .putExtra(ColorPickerService.EXTRA_RESULT_DATA, result.getData());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent);
            else startService(serviceIntent);
        } else {
            MpFeedback.show(this, rss.getString(R.string.screen_capture_permission_needed_for_color_picker), findViewById(R.id.bottomBar));
        }});

    void setupSystemBars() {
        // Global insets are applied in BaseActivity; status/navigation bar tinting and
        // light-icon appearance come from the shared ThemeRegistry
        // implementation so every activity renders bars identically.
        ThemeRegistry.applySystemBars(this);
    }

    /**
     * One-time upgrade from legacy theme storage (boolean "systemTheme" +
     * int style-res "theme") to ThemeRegistry's string id. Runs before
     * BaseActivity applies the theme so first launch after update is correct.
     */
    void upgradeThemePrefsIfNeeded() { ThemeUpgradeOps.upgradeThemePrefsIfNeeded(this); }
    @Override
    protected void onCreate(Bundle savedInstanceState) { upgradeThemePrefsIfNeeded(); super.onCreate(savedInstanceState); setupOps.onCreate(savedInstanceState); }

    void setupNavigationButtons() { navTouchOps.setupNavigationButtons(); }

    String resolveNewEntryName(File parent, String inputStr, boolean isFolder) { return NewEntryNameOps.resolveNewEntryName(parent, inputStr, isFolder); }

    public void openRightMenuDrawer() { BottomBarGestureOps.openRightMenuDrawer(this); }

    private static boolean isDescendantOf(View view, View ancestor) { return BottomBarGestureOps.isDescendantOf(view, ancestor); }

    /**
     * Installs responsive horizontal (drawers) and vertical (bookmarks) swipe detection across the
     * bottom bar, its scroll wrapper (via {@link BottomBarGestureScrollView}), and the optional
     * second overflow row without blocking scrolling when extra buttons overflow the viewport.
     */
    void setupBottomBarGestures() { BottomBarGestureOps.setupBottomBarGestures(this); }

    void toggleRightMenuDrawer() { BottomBarGestureOps.toggleRightMenuDrawer(this); }

    @Override public boolean dispatchKeyEvent(KeyEvent event) { return navTouchOps.dispatchKeyEvent(event); }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) { return navTouchOps.dispatchTouchEvent(ev); }
    public boolean superDispatchKeyEvent(KeyEvent event) { return super.dispatchKeyEvent(event); }
    public boolean superDispatchTouchEvent(MotionEvent ev) { return super.dispatchTouchEvent(ev); }

    @Override
    public void onBackPressed() { exitFlowOps.onBackPressed(); }
    void superOnBackPressed() { super.onBackPressed(); }

    private void exitShareSession() {
        exitFlowOps.exitShareSession();
    }

    private void handleBackToExit() {
        exitFlowOps.handleBackToExit();
    }

    public boolean navigateBack(boolean pane1) {
        return navigation.navigateBack(pane1);
    }

    public void navigateForward(boolean pane1) {
        navigation.navigateForward(pane1);
    }

    public void clearSearchResults(boolean pane1) { navTouchOps.clearSearchResults(pane1); }

    void updateNavigationButtons() { navTouchOps.updateNavigationButtons(); }

    void pushNavigationHistory(boolean pane1, NavigationHistoryEntry entry) {
        navigation.push(pane1, entry);
    }

    public void recordOpenedFileHistory(boolean pane1, File file) { navTouchOps.recordOpenedFileHistory(pane1, file); }

    // PaneNavigationController.Host: view/loading access for the controller.

    @Override
    public void loadFolder(File folder, boolean pane1, boolean addToHistory) {
        // Back/forward/history taps: listing I/O off the main thread.
        loadFolderInPaneAsync(folder, pane1, addToHistory);
    }

    @Override
    public void loadZip(File zipFile, String path, boolean pane1, boolean addToHistory) {
        loadZipFolderInPane(zipFile, path, pane1, addToHistory);
    }

    @Override public void openFile(File file, boolean pane1) { navTouchOps.openFile(file, pane1); }

    @Override public void applyNavButtons(boolean canGoBack, boolean canGoForward) { navTouchOps.applyNavButtons(canGoBack, canGoForward); }

    @Override public void showHistory(List<NavigationHistoryEntry> history) { navTouchOps.showHistory(history); }

    @Override
    public String shownPath() {
        return UIHelper.fullTextOf(this.<TextView>findViewById(R.id.currentFolderPath));
    }

    @Override
    public int shownPane() {
        return lastPaneSelected;
    }

    @Override
    public void guardPaneExit(boolean pane1, File destArchiveOrNull, Runnable proceed) {
        guardPaneArchiveExit(pane1, destArchiveOrNull, proceed);
    }

    private final PaneLoadOps paneLoadOps = new PaneLoadOps(this);

    public void loadFolderInPane(File folder, boolean pane1, boolean addToHistory) { paneLoadOps.loadFolderInPane(folder, pane1, addToHistory); }
    public void loadFolderInPane(File folder, boolean pane1) { paneLoadOps.loadFolderInPane(folder, pane1); }
    public void loadFolderInPaneAsync(File folder, boolean pane1, boolean addToHistory) { paneLoadOps.loadFolderInPaneAsync(folder, pane1, addToHistory); }
    public void loadFolderInPaneAsync(File folder, boolean pane1) { paneLoadOps.loadFolderInPaneAsync(folder, pane1); }
    public void loadFolderInPaneAsync(File folder, boolean pane1, boolean addToHistory, Runnable afterBind) { paneLoadOps.loadFolderInPaneAsync(folder, pane1, addToHistory, afterBind); }
    void loadFolderInPaneAsyncUnchecked(File folder, boolean pane1, boolean addToHistory, Runnable afterBind) { paneLoadOps.loadFolderInPaneAsyncUnchecked(folder, pane1, addToHistory, afterBind); }
    public long beginNetworkPaneLoad(boolean pane1) { return paneLoadOps.beginNetworkPaneLoad(pane1); }
    public void openSafTree(String treeUri) { paneLoadOps.openSafTree(treeUri); }
    public void loadSafFolderInPane(File folder, boolean pane1, boolean addToHistory) { paneLoadOps.loadSafFolderInPane(folder, pane1, addToHistory); }
    public void bindFtpFolder(FTPFileWrapper folder, FTPFileWrapper[] files, boolean pane1, boolean addToHistory) { paneLoadOps.bindFtpFolder(folder, files, pane1, addToHistory); }
    public boolean isNetworkPaneLoadCurrent(boolean pane1, long generation) { return paneLoadOps.isNetworkPaneLoadCurrent(pane1, generation); }
    void invalidatePaneLoad(boolean pane1) { paneLoadOps.invalidatePaneLoad(pane1); }
    boolean isDirectLocalPath(File folder, String path) { return paneLoadOps.isDirectLocalPath(folder, path); }

    /** True when the pane currently lists this exact plain folder. */
    boolean samePlainFolderShown(File folder, boolean pane1) { return PaneListingOps.samePlainFolderShown(this, folder, pane1); }

    /**
     * Background-safe first half of a plain-folder load: storage listing plus
     * the elevated-backend fallbacks. Any dialog/toast is re-posted to the UI
     * thread so this may run on {@link #listingExecutor}.
     *
     * @return the unsorted listing, or null when the folder cannot be listed
     *         (the user has already been notified in that case).
     */
    private File[] filterNotHidden(File[] raw) { return PaneListingOps.filterNotHidden(this, raw); }

    private boolean folderStillExists(File f) { return PaneListingOps.folderStillExists(this, f); }

    File findNearestExistingParent(File start) { return PaneListingOps.findNearestExistingParent(this, start); }

    File[] listPlainFolder(File folder, boolean pane1, long generation) { return PaneListingOps.listPlainFolder(this, folder, pane1, generation); }

    /**
     * Main-thread second half of a plain-folder load: everything after the
     * (already sorted) File[] is ready. Split out so cold start can list/sort
     * on {@link #listingExecutor} and only bind here.
     */

    void setPaneBuildType(boolean pane1, String buildType) { BuildSaveFabOps.setPaneBuildType(this, pane1, buildType); }

    void updateBuildButtons() { BuildSaveFabOps.updateBuildButtons(this); }

    void ensureArchiveSaveButtonViews() { BuildSaveFabOps.ensureArchiveSaveButtonViews(this); }

    public void updateArchiveSaveButtons() { BuildSaveFabOps.updateArchiveSaveButtons(this); }

    String formatStagedOpLabel(ArchiveStagingSession.StagedOp op) { return BuildSaveFabOps.formatStagedOpLabel(this, op); }

    void persistDirtyPaneState() { ArchiveExitGuardOps.persistDirtyPaneState(this); }

    void guardAppExit(Runnable proceedExit) { ArchiveExitGuardOps.guardAppExit(this, proceedExit); }

    public void refreshPanesViewingArchive(@Nullable File zipFile) { ArchiveExitGuardOps.refreshPanesViewingArchive(this, zipFile); }

    public void guardPaneArchiveExit(boolean pane1, @Nullable File destArchiveOrNull, Runnable proceed) { ArchiveExitGuardOps.guardPaneArchiveExit(this, pane1, destArchiveOrNull, proceed); }

    /**
     * Shows the Build Options dialog for a decompiled APK folder and builds/signs the output APK.
     */
    public void showBuildApkDialog(File folder, String buildType, boolean saveNextToFolder) {
        BuildApkDialogHelper.showBuildApkDialog(this, folder, buildType, saveNextToFolder,
                uiHelper.showSignSettingsDialog(), this::reloadCurrentFolder);
    }

    /** Compiles a res/resources folder to resources.arsc beside it (AAPT2). */
    public void compileResourceFolder(File folder) {
        Aapt2DecompileDialog.ensureBinaryThen(this, () ->
                BuildApkDialogHelper.runFolderCompile(this, folder, true, this::reloadCurrentFolder));
    }

    /** Assembles a smali folder to classes.dex beside it. */
    public void compileSmaliFolder(File folder) {
        BuildApkDialogHelper.runFolderCompile(this, folder, false, this::reloadCurrentFolder);
    }

    private final ZipPaneLoadOps zipPaneLoadOps = new ZipPaneLoadOps(this);
    public void loadZipFolderInPane(File zipFile, String path, boolean pane1, boolean addToHistory) { zipPaneLoadOps.loadZipFolderInPane(zipFile, path, pane1, addToHistory); }
    public void loadZipFolderInPane(File zipFile, String path, boolean pane1, boolean addToHistory, Runnable afterBind) { zipPaneLoadOps.loadZipFolderInPane(zipFile, path, pane1, addToHistory, afterBind); }
    void loadZipFolderInPaneUnchecked(File zipFile, String path, boolean pane1, boolean addToHistory, Runnable afterBind) { zipPaneLoadOps.loadZipFolderInPaneUnchecked(zipFile, path, pane1, addToHistory, afterBind); }

    /** True when the pane currently lists this exact archive location. */
    boolean sameZipFolderShown(File zipFile, String path, boolean pane1) { return ZipListingOps.sameZipFolderShown(this, zipFile, path, pane1); }

    /**
     * Background-safe half of an archive listing: entry scan + filter. Works
     * for every browsable archive format — zip via the central directory, the
     * other formats through {@link ArchiveBrowseUtil}.
     */
    ZipRead readZipFolder(File zipFile, String path, char[] password) throws IOException { return ZipListingOps.readZipFolder(this, zipFile, path, password); }

    /** Main-thread half of a zip listing: state, header, adapter bind. */
    void bindZipFolder(ZipRead read, File zipFile, String path, boolean pane1, boolean addToHistory) {
        zipBindOps.bindZipFolder(read, zipFile, path, pane1, addToHistory);
    }

    void clearArchivePasswordNotice(boolean pane1) {
        zipBindOps.clearArchivePasswordNotice(pane1);
    }

    private void maybeShowArchivePasswordNotice(ZipRead read, File zipFile, boolean pane1) {
        zipBindOps.maybeShowArchivePasswordNotice(read, zipFile, pane1);
    }

    void updatePaneEmptyState(boolean pane1, boolean empty) {
        zipBindOps.updatePaneEmptyState(pane1, empty);
    }

    /**
     * Runs {@code r} on the main thread once the message queue goes idle
     * (first paint done), with a time-based fallback so it still runs on busy
     * devices. Use for everything not visible at open: backend warm-ups, root
     * probe, update check.
     */
    void runWhenIdle(Runnable r, long fallbackMs) { IdleOps.runWhenIdle(this, r, fallbackMs); }

    void runWhenIdle(Runnable r) { IdleOps.runWhenIdle(this, r); }

    private boolean canListViaRoot(File folder) { return ShizukuGuideOps.canListViaRoot(this, folder); }

    /**
     * True when the app uid itself can write to this directory. Read-only corners such as
     * /storage/emulated or /system report false here, which is the signal that an empty
     * listing means "hidden by the OS" and deserves an elevated/Shizuku retry.
     */
    static boolean canWriteNormally(File folder) { return EntryCreateOps.canWriteNormally(folder); }

    void createLocalEntry(File parent, String name, boolean directory, boolean pane1) { EntryCreateOps.createLocalEntry(this, parent, name, directory, pane1); }

    private boolean mkdirViaRoot(File parent, String name) { return EntryCreateOps.mkdirViaRoot(this, parent, name); }

    private boolean touchViaRoot(File parent, String name) { return EntryCreateOps.touchViaRoot(this, parent, name); }

    /** Nudge to install/start/grant Shizuku when the user hits an Android/data folder without it. */
    void showShizukuGuideOnce(File folder, boolean pane1) { ShizukuGuideOps.showShizukuGuideOnce(this, folder, pane1); }

    // ---------- native toolbar.actions hook surface ----------

    /** Programmatic top-bar button hosting the generic toolbar.actions hook. */
    private ImageView pluginToolbarButton;

    void setupPluginToolbarButton() {
        pluginToolbarButton = PluginToolbarHelper.setupPluginToolbarButton(this, pluginToolbarButton, this::launchExternalFile);
    }

    public void refreshPluginToolbarButton() {
        PluginToolbarHelper.refreshPluginToolbarButton(this, () -> pluginToolbarButton, b -> pluginToolbarButton = b, this::launchExternalFile);
    }

    private void presentToolbarActionsMenu(View anchor, List<ExternalActions.Entry> entries) {
        PluginToolbarHelper.presentToolbarActionsMenu(this, anchor, entries, (i, c) -> launchExternalFile(i, c));
    }

    public void reloadCurrentFolder() {
        paneRefreshOps.reloadCurrentFolder();
    }

    void setupPullToRefresh() {
        ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshPane1)).setOnRefreshListener(() -> refreshPane(true));
        ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshPane2)).setOnRefreshListener(() -> refreshPane(false));
    }

    /**
     * Refreshes the given pane and automatically refreshes the other pane so both stay in sync.
     * This is user-initiated (pull-to-refresh), so scroll is reset to the top.
     */
    public void refreshPane(boolean pane1) {
        paneRefreshOps.refreshPane(pane1);
    }

    long refreshGen1 = -1;
    long refreshGen2 = -1;
    boolean refreshFade1;
    boolean refreshFade2;

    // The load generation ties the fade to this refresh, not to a later navigation.
    private void markRefreshLoad(boolean pane1, boolean fadeRows) {
        paneRefreshOps.markRefreshLoad(pane1, fadeRows);
    }

    String shownLocation1;
    String shownLocation2;
    Set<String> shownEntries1;
    Set<String> shownEntries2;

    private boolean updateShownListing(RecyclerView pane, boolean pane1) {
        return paneRefreshOps.updateShownListing(pane, pane1);
    }

    void playPaneTransition(RecyclerView pane, boolean pane1) {
        paneRefreshOps.playPaneTransition(pane, pane1);
    }

    public void reloadPane(boolean pane1) {
        reloadPane(pane1, false);
    }

    /**
     * Reloads a pane and automatically reloads the other pane too,
     * optionally preserving the current scroll position.
     */
    public void reloadPane(boolean pane1, boolean preserveScroll) {
        paneRefreshOps.reloadPane(pane1, preserveScroll);
    }

    boolean isSyncingOpposite = false;

    private void syncOppositePaneIfSame(boolean sourcePane1, File folder, boolean isZip, String zipPath) {
        paneRefreshOps.syncOppositePaneIfSame(sourcePane1, folder, isZip, zipPath);
    }

    File unwrapLocalFolder(File folder) { return paneStateOps.unwrapLocalFolder(folder); }

    private void reloadOnePane(boolean pane1, boolean preserveScroll) {
        paneRefreshOps.reloadOnePane(pane1, preserveScroll);
    }

    /** Captures first-visible position + offset so a refresh can restore it. */
    int[] capturePaneScroll(boolean pane1) { return paneStateOps.capturePaneScroll(pane1); }

    void restorePaneScroll(boolean pane1, int[] saved) { paneStateOps.restorePaneScroll(pane1, saved); }

    public boolean isSameLocationInPanes() { return paneStateOps.isSameLocationInPanes(); }

    /**
     * Whether both panes sit in the same folder, resolving symlinks so that
     * paths like /sdcard and /storage/emulated/0 count as the same place.
     * Calls into the filesystem; keep it off the UI thread where possible.
     */
    public boolean arePanesInSameFolder() { return paneStateOps.arePanesInSameFolder(); }

    final Map<String, int[]> folderScrollPositions1 = new HashMap<>();
    final Map<String, int[]> folderScrollPositions2 = new HashMap<>();

    public void saveCurrentPaneScroll(boolean pane1) {
        try {
            RecyclerView pane = paneView(pane1);
            if (pane == null || pane.getAdapter() == null) return;
            RecyclerView.Adapter<?> a = pane.getAdapter();
            String key = null;
            if (a instanceof MainFilesArrayAdapter mfa) {
                if (mfa.isInZip) {
                    File zip = paneFolder(pane1);
                    if (zip != null) key = "zip:" + zip.getAbsolutePath() + "!" + (mfa.currentZipPath == null ? "" : mfa.currentZipPath);
                } else {
                    File shown = paneFolder(pane1);
                    if (shown != null) key = "file:" + shown.getAbsolutePath();
                }
            }
            if (key != null) {
                int[] scroll = capturePaneScroll(pane1);
                if (scroll != null) {
                    (pane1 ? folderScrollPositions1 : folderScrollPositions2).put(key, scroll);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public int[] getSavedScrollForLocation(boolean pane1, String key) { return paneStateOps.getSavedScrollForLocation(pane1, key); }

    public void highlightAndFocusItems(boolean pane1, Collection<String> names) {
        locateDiffOps.highlightAndFocusItems(pane1, names);
    }

    public void highlightAndFocusItem(boolean pane1, String name) {
        if (name != null) highlightAndFocusItems(pane1, Collections.singletonList(name));
    }

    void focusFirstItem(boolean pane1, Collection<String> names) {
        locateDiffOps.focusFirstItem(pane1, names);
    }

    public void refreshPaneAfterChange(boolean pane1, String followName) {
        paneRefreshOps.refreshPaneAfterChange(pane1, followName);
    }

    public void flashPaneItem(boolean pane1, String name) {
        locateDiffOps.flashPaneItem(pane1, name);
    }

    /** Opens {@code target}'s parent folder in {@code targetPane1} and highlights it cleanly. */
    public boolean locateFileInPane(File target, boolean targetPane1, boolean selectTargetPane) {
        return locateDiffOps.locateFileInPane(target, targetPane1, selectTargetPane);
    }

    /** Opens an archive entry's parent folder in {@code targetPane1} and highlights it cleanly. */
    public boolean locateZipEntryInPane(File zipFile, String entryFullPath,
                                        boolean targetPane1, boolean selectTargetPane) {
        return locateDiffOps.locateZipEntryInPane(zipFile, entryFullPath, targetPane1, selectTargetPane);
    }

    private void highlightLocatedItemAfterBind(boolean pane1, String name) {
        locateDiffOps.highlightLocatedItemAfterBind(pane1, name);
    }

    final Set<String> greenNames1 = new HashSet<>();
    final Set<String> greenNames2 = new HashSet<>();

    public static final int COLOR_DIFF_ADDED = 0xFF4CAF50;    // Green
    public static final int COLOR_DIFF_MODIFIED = 0xFFFFB300; // Amber / Yellow
    public static final int COLOR_DIFF_MISSING = 0xFFF44336;  // Red

    final Map<String, Integer> diffColors2 = new ConcurrentHashMap<>();

    public void setDiffColorsPane2(Map<String, Integer> colors) {
        diffColors2.clear();
        if (colors != null) diffColors2.putAll(colors);
        RecyclerView pane2 = findViewById(R.id.listViewPane2);
        if (pane2 != null && pane2.getAdapter() != null) pane2.getAdapter().notifyDataSetChanged();
    }

    public Integer getDiffColor(boolean pane1, String name) {
        return locateDiffOps.getDiffColor(pane1, name);
    }

    public void clearDiffColors() {
        locateDiffOps.clearDiffColors();
    }

    public void performFolderCompare() { compareOps.performFolderCompare(); }

    public void markGreen(boolean pane1, String name) {
        locateDiffOps.markGreen(pane1, name);
    }

    public void unmarkGreen(boolean pane1, String name) {
        locateDiffOps.unmarkGreen(pane1, name);
    }

    public void focusAndBlinkItem(boolean pane1, String name) {
        locateDiffOps.focusAndBlinkItem(pane1, name);
    }

    public boolean isGreen(boolean pane1, String name) {
        return locateDiffOps.isGreen(pane1, name);
    }

    public void clearGreen(boolean pane1) {
        locateDiffOps.clearGreen(pane1);
    }

    final Map<String, ArchiveParent> archiveParents = new HashMap<>();
    public void noteArchiveParent(File staged, File outer, String entryPath) {
        if (staged == null || outer == null || entryPath == null) return;
        try {
            archiveParents.put(staged.getCanonicalPath(), new ArchiveParent(outer, entryPath));
        } catch (Exception ignored) {
        }
    }

    public ArchiveParent archiveParentOf(String stagedPath) { return archiveParentOps.archiveParentOf(stagedPath); }

    // ReHost implementation (io.github.abdurazaaqmohammed.re.api.ReHost).
    // The reverse-engineering domain drives these instead of importing
    // MainActivity directly; every method forwards to the existing public
    // member, so behavior is unchanged.

    @Override
    public android.content.Context context() {
        return this;
    }

    @Override
    public boolean isDrawableXmlEntry(java.io.File zipFile, String entryPath) {
        return io.github.abdurazaaqmohammed.ui.viewer.ApkDrawableRenderer.isDrawableXmlEntry(zipFile, entryPath);
    }

    @Override
    public android.content.Intent dexCompareIntentForFile(java.io.File diffFile) {
        return io.github.abdurazaaqmohammed.ui.viewer.compare.CompareDexActivity.intentForDiffFile(this, diffFile);
    }

    @Override
    public android.content.Intent nativeReIntentForFile(java.io.File file, java.io.File originalFile,
                                                       java.io.File archive, String entry) {
        return io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReActivity.intent( this, file, originalFile, archive, entry);
    }

    @Override
    public void showDrawablePreviewDialog(java.io.File zipFile, String entryPath, Runnable onOpenInEditor) {
        io.github.abdurazaaqmohammed.ui.viewer.image.DrawablePreviewDialog.show( this, zipFile, entryPath, onOpenInEditor);
    }

    @Override
    public void showFlutterToolsDialog(android.app.Activity activity, java.io.File libFile, String fileName) {
        io.github.abdurazaaqmohammed.ui.apk.flutter.FlutterToolsDialog.showForLibrary(activity, libFile, fileName);
    }

    @Override
    public String resolvePermissionShortComment(String permission) {
        if (permission == null) return null;
        return ApkPermissionAnalysis.resolveShortComment(this, permission);
    }

    @Override
    public void showNativeCfgDialog(android.app.Activity activity, String title, CfgGraph cfg) {
        CfgDialog.show(activity, title, cfg);
    }

    @Override
    public android.content.Intent soEditorIntentForFile(java.io.File soFile, java.io.File originalFile,
                                                        java.io.File archive, String entry,
                                                        long functionAddress) { return archiveParentOps.soEditorIntentForFile(soFile, originalFile, archive, entry, functionAddress); }

    @Override
    public android.content.Intent arscEditorIntentForFile(android.content.Context context, String mode,
                                                          java.io.File arscFile, java.io.File apkFile,
                                                          String entryPath, String sourceFilePath) { return archiveParentOps.arscEditorIntentForFile(context, mode, arscFile, apkFile, entryPath, sourceFilePath); }

    @Override
    public void promptDecompileAction(java.util.List<java.io.File> dexFiles, @Nullable java.io.File zipFile, String baseName, Runnable onBrowseJava) {
        JadxDecompileDialogs.promptDecompileAction( this, dexFiles, zipFile, baseName, onBrowseJava);
    }

    @Override
    public void ensureFridaBundle(Runnable onReady) {
        FridaGadgetBundleDialogs.ensureBundle(this, onReady);
    }

    @Override
    public void ensureFridaInject(Runnable onReady) {
        FridaGadgetBundleDialogs.ensureInject(this, onReady);
    }

    @Override
    public android.os.Handler uiHandler() {
        return handler;
    }

    @Override
    public int theme() {
        return theme;
    }

    @Override
    public File paneFolder(boolean pane1) {
        return pane1 ? pane1Folder : pane2Folder;
    }

    boolean isStagedArchive(File f) { return LeaveArchiveOps.isStagedArchive(this, f); }

    public void leaveArchive(File zipFile, boolean pane1) { LeaveArchiveOps.leaveArchive(this, zipFile, pane1); }

    /**
     * Steps out of an archive that is currently open at its root. Nested archives
     * return directly to the parent archive's exact subfolder recorded in
     * {@link ArchiveParent}; other staged archives fall back to pane history,
     * and plain archives return to their containing directory.
     */
    public void leaveArchive(File zipFile, boolean pane1, @Nullable String blinkName) { LeaveArchiveOps.leaveArchive(this, zipFile, pane1, blinkName); }

    private void leaveArchiveUnchecked(File zipFile, boolean pane1, @Nullable String blinkName) { LeaveArchiveOps.leaveArchiveUnchecked(this, zipFile, pane1, blinkName); }

    public MainFilesArrayAdapter getCurrentFilesAdapter() {
        return paneFilesAdapter(lastPaneSelected == 1);
    }

    public RecyclerView paneView(boolean pane1) {
        return findViewById(pane1 ? R.id.listViewPane1 : R.id.listViewPane2);
    }

    public MainFilesArrayAdapter paneFilesAdapter(boolean pane1) {
        return paneStateOps.paneFilesAdapter(pane1);
    }

    /** Enters the same-pane copy/move mode (long-press Copy/Move in the file menu). */
    public void startSamePanePaste(boolean move, List<Object> items, boolean pane1) {
        paneStateOps.startSamePanePaste(move, items, pane1);
    }

    /** True when both panes list the same folder and the same location inside an archive. */
    public boolean panesShowSameFolder() {
        return paneStateOps.panesShowSameFolder();
    }

    public void refreshAllPanes() {
        paneStateOps.refreshAllPanes();
    }

    /**
     * onResume/programmatic refresh without main-thread I/O: plain folders
     * re-list on {@link #listingExecutor} with scroll preserved; archives and
     * FTP keep the synchronous path. Pull-to-refresh keeps sync
     * {@link #reloadPane} for immediate spinner semantics.
     */
    void reloadPaneAsync(boolean pane1, boolean preserveScroll) {
        paneRefreshOps.reloadPaneAsync(pane1, preserveScroll);
    }

    public void setCurrentFolder(File curr, File[] files) {
        paneStateOps.setCurrentFolder(curr, files);
    }

    private void updateFolderCount(int foldersCount, int totalCount, File curr, long headerGeneration) {
        paneStateOps.updateFolderCount(foldersCount, totalCount, curr, headerGeneration);
    }

    public void setCurrentPane(int pane) {
        paneStateOps.setCurrentPane(pane);
    }

    public void setSelectedPane(int pane) {
        paneStateOps.setSelectedPane(pane);
    }

    /** Shows an archive location in the pane header in the one canonical form. */
    public void setCurrentArchiveFolder(boolean pane1, String inner, List<?> files) {
        paneStateOps.setCurrentArchiveFolder(pane1, inner, files);
    }

    public void setCurrentFolder(String path, List<?> files) {
        paneStateOps.setCurrentFolder(path, files);
    }

    public void setCurrentFolderFromSelected(File curr, Set<File> files) {
        paneStateOps.setCurrentFolderFromSelected(curr, files);
    }

    void checkPendingEditorResult(Intent intent) { externalLaunchOps.checkPendingEditorResult(intent); }

    @Override
    protected void onNewIntent(Intent intent) { super.onNewIntent(intent); lifecycleOps.onNewIntent(intent); }

    @Override
    protected void onResume() { super.onResume(); lifecycleOps.onResume(); }

    private static boolean isDirectlyReadableFile(File f) { return ExternalEntryOpenOps.isDirectlyReadableFile(f); }

    void ensurePaneNotBlank(boolean pane1) { ExternalEntryOpenOps.ensurePaneNotBlank(this, pane1); }

    void openSharedArchiveInPane1(String openArchive) { ExternalEntryOpenOps.openSharedArchiveInPane1(this, openArchive); }

    void openBookmarkShortcut() { ExternalEntryOpenOps.openBookmarkShortcut(this); }
    @Override
    protected void onDestroy() { lifecycleOps.onDestroy(); super.onDestroy(); }

    public void showSearchDialog() {
        fileSearch.showSearchDialog();
    }

    /**
     * Fully stops the app: aborts long-running work, stops every service it
     * owns, clears its notifications, closes all of its activities and finally
     * ends the process. Ending the process is what guarantees that no orphaned
     * worker thread, root/Shizuku shell, socket or plugin component survives.
     */
    public void exitApp() {
        exitFlowOps.exitApp();
    }

    private void performExitApp() {
        exitFlowOps.performExitApp();
    }

    void showRecycleBinDialog() { io.github.abdurazaaqmohammed.ui.files.RecycleBinDialogHelper.showRecycleBinDialog(this, handler, rss, pane1Folder, pane2Folder, (b, s) -> refreshPaneAfterChange(b, s)); }

    public void showFindInFilesDialog() {
        fileSearch.showFindInFilesDialog();
    }

    public void showSettingsDialog() {
        startActivity(new Intent(this, MainSettingsActivity.class));
    }

    /** Rebuilds the configurable bottom bar (normal or selection mode) from preferences. */
    public void refreshVisibleFileLists() { paneStateOps.refreshVisibleFileLists(); }

    public void refreshBottomBar() {
        if (bottomBarBinder != null) bottomBarBinder.bind();
    }

    void maybePromptLegacyBottomBarReset() {
        exitFlowOps.maybePromptLegacyBottomBarReset();
    }
    /** Re-applies the active-pane highlight style after it changes in Settings. */
    public void reloadPaneHighlight() {
        try {
            paneHighlight.reload();
        } catch (Exception ignored) {
        }
    }
    public boolean isNotHidden(File f) {
        if (isPendingDelete(f)) return false;
        return sortFilter.isNotHidden(f);
    }
    boolean isNotHidden(ZipEntryInfo e) {
        return sortFilter.isNotHidden(e);
    }
    public void showSortDialog() {
        sortFilter.showSortDialog();
    }
    void showEditHiddenFilesDialog() {
        sortFilter.showEditHiddenFilesDialog();
    }
    /** Right (more-options) drawer; rows are built by RightMenuController. */
    public void refreshRightMenuDrawer() {
        rightMenu.build();
    }
    /** Refreshes minimized process entry placement/display across both drawers. */
    public void refreshMinimizedProcessesUi() {
        refreshRightMenuDrawer();
        sidebar.updateMinimizedProcessesVisibility();
    }
    public void showHiddenFilesMenu(View anchor) {
        zipBindOps.showHiddenFilesMenu(anchor);
    }
    public void sortFiles(File[] files, String folderPath) {
        sortFilter.sortFiles(files, folderPath);
    }
    void sortZipEntries(List<ZipEntryInfo> entries, String folderPath) {
        sortFilter.sortZipEntries(entries, folderPath);
    }
    public interface ImagePickCallback {
        void onImagePicked(Uri uri);
    }
    public static ImagePickCallback overlayImageCallback;
    public void showFtpServerDialog() {
        ftp.showFtpServerDialog();
    }
    public void showFtpClientDialog() {
        ftp.showFtpClientDialog();
    }
    public void fetchFtpDirAndLoad(String path, boolean pane1) {
        ftp.fetchFtpDirAndLoad(path, pane1);
    }
    private void loadFtpFolderInPane(FTPFileWrapper folder, boolean pane1) {
        guardPaneArchiveExit(pane1, null, () -> {
            invalidatePaneLoad(pane1);
            ftp.loadFtpFolderInPane(folder, pane1);
        });
    }
}
