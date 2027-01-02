package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.system.UpdateController;
import io.github.abdurazaaqmohammed.domain.files.DirSizeStore;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.apk.ApkResultHandler;
import io.github.abdurazaaqmohammed.ui.apk.frida.FridaGadgetBundleDialogs;
import io.github.abdurazaaqmohammed.ui.boot.BootInspectManager;
import io.github.abdurazaaqmohammed.ui.files.BookmarkShortcuts;
import io.github.abdurazaaqmohammed.ui.files.BookmarksAdapter;
import io.github.abdurazaaqmohammed.ui.files.BookmarksController;
import io.github.abdurazaaqmohammed.ui.files.FileSearchController;
import io.github.abdurazaaqmohammed.feature.files.FolderDiffEngine;
import io.github.abdurazaaqmohammed.ui.files.FtpController;
import io.github.abdurazaaqmohammed.ui.files.settings.MainSettingsActivity;
import io.github.abdurazaaqmohammed.ui.files.MultiSelectController;
import io.github.abdurazaaqmohammed.ui.files.NavigationHistoryEntry;
import io.github.abdurazaaqmohammed.ui.files.PaneNavigationController;
import io.github.abdurazaaqmohammed.ui.files.RightMenuController;
import io.github.abdurazaaqmohammed.ui.files.SidebarController;
import io.github.abdurazaaqmohammed.ui.files.SortFilterController;
import io.github.abdurazaaqmohammed.ui.files.network.NetworkController;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteEntry;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.ui.files.network.SftpServerService;
import io.github.abdurazaaqmohammed.feature.files.network.SmbClient;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.ui.files.FtpForegroundService;
import io.github.abdurazaaqmohammed.ui.dex.JadxDecompileDialogs;
import io.github.abdurazaaqmohammed.ui.system.CacheCleaner;
import io.github.abdurazaaqmohammed.ui.system.DeadManProtectedRulesDialog;
import io.github.abdurazaaqmohammed.ui.system.LogcatService;
import io.github.abdurazaaqmohammed.ui.system.ScreenCaptureService;
import io.github.abdurazaaqmohammed.ui.system.SystemImageMountManager;
import io.github.abdurazaaqmohammed.ui.system.ToolLauncher;
import io.github.abdurazaaqmohammed.mcp.McpServerService;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.HookRegistry;
import io.github.abdurazaaqmohammed.ui.main.ZipListingOps.ZipRead;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginEvents;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginThemeRequests;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginTrust;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuListingCache;
import io.github.abdurazaaqmohammed.re.api.SignWrapper;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.HistoryAdapter;
import io.github.abdurazaaqmohammed.ui.main.LauncherIcons;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.ArchiveLocationDisplay;
import io.github.abdurazaaqmohammed.ui.common.util.CopyUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.editor.EditorTasks;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.SettingsAutoBackupManager;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.abdurazaaqmohammed.ui.system.UpdateUtil;

import static io.github.abdurazaaqmohammed.util.io.FileUtils.doesNotHaveStoragePerm;

import android.Manifest;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.sun.security.provider.JavaKeyStoreProvider;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import androidx.appcompat.widget.Toolbar;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.GestureDetectorCompat;
import androidx.core.widget.NestedScrollView;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ApkBuilder;
import io.github.abdurazaaqmohammed.feature.apk.FolderCompiler;
import io.github.abdurazaaqmohammed.ui.apk.Aapt2DecompileDialog;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.lilincpp.github.libezftp.EZFtpFile;
import com.reandroid.apk.APKLogger;
import com.reandroid.apkeditor.compile.BuildOptions;
import com.reandroid.apkeditor.compile.Builder;

import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.security.Security;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import io.github.codehasan.colorpicker.PreferencesDialogFragment;
import io.github.codehasan.colorpicker.ServiceState;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.codehasan.colorpicker.services.ColorPickerService;
import io.github.ratul.topactivity.extensions.ActivityExtensions;
import io.github.ratul.topactivity.manager.ServiceManager;
import io.github.ratul.topactivity.repository.DataRepository;
import io.github.ratul.topactivity.services.PackageMonitoringService;
import io.github.ratul.topactivity.ui.UiAnalysisFlow;
import io.github.ratul.topactivity.utils.PermissionUtil;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerActivity;
import io.github.abdurazaaqmohammed.ui.player.media.MiniPlayerDialog;
import io.github.abdurazaaqmohammed.ui.player.media.MusicService;
import io.github.abdurazaaqmohammed.ui.viewer.image.ImageViewerActivity;
import io.github.abdurazaaqmohammed.domain.main.ArchiveSaveRules;
import io.github.abdurazaaqmohammed.domain.main.BottomBarGestureRules;
import io.github.abdurazaaqmohammed.domain.main.FolderAnimRules;
import io.github.abdurazaaqmohammed.domain.main.StartupFolderRules;
import io.github.abdurazaaqmohammed.domain.main.TouchDispatchRules;
import io.github.abdurazaaqmohammed.domain.main.StartupRestoreRules;
import io.github.abdurazaaqmohammed.domain.settings.SettingsOptionsRules;
import io.github.abdurazaaqmohammed.domain.main.BackExitRules;
import io.github.abdurazaaqmohammed.domain.main.ExitConfirmRules;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsNetPlayer;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;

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
        // One-time host wiring: ui.common stays free of feature/ui.main
        // imports, so the shell injects the small host actions here, before
        // any BaseActivity.onCreate can reach ThemeRegistry.applySaved.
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
    Runnable batteryTicker = new Runnable() {
        @Override
        public void run() {
            if (isRightDrawerOpen && !isFinishing() && !isDestroyed()) {
                updateBatteryStatus();
                if (handler != null) {
                    handler.postDelayed(this, 1000);
                }
            }
        }
    };

    public final MainLifecycleOps lifecycleOps = new MainLifecycleOps(this);
    public final MainZipBindOps zipBindOps = new MainZipBindOps(this);
    public final MainPaneStateOps paneStateOps = new MainPaneStateOps(this);
    final MainCompareOps compareOps = new MainCompareOps(this);
    public final MainSetupOps setupOps = new MainSetupOps(this);
    public final MainExternalLaunchOps externalLaunchOps = new MainExternalLaunchOps(this);
    public final MainLocateDiffOps locateDiffOps = new MainLocateDiffOps(this);

    public Handler handler;
    boolean systemTheme;
    public int theme;
    boolean checkForUpdates;
    File[] currentPane1Files;
    File[] currentPane2Files;
    List<ZipEntryInfo> currentPane1ZipEntries;
    List<ZipEntryInfo> currentPane2ZipEntries;
    public final SortFilterController sortFilter = new SortFilterController(this);
    // In-memory set of absolute paths hidden from listings during a timed undo window.
    // Never persisted: a process death simply shows the files again (they were never deleted).
    final Set<String> pendingDeletes = ConcurrentHashMap.newKeySet();

    public void addPendingDeletes(java.util.Collection<String> paths) {
        if (paths != null) pendingDeletes.addAll(paths);
    }

    public void removePendingDeletes(java.util.Collection<String> paths) {
        if (paths != null) pendingDeletes.removeAll(paths);
    }

    boolean isPendingDelete(File f) {
        return f != null && pendingDeletes.contains(f.getAbsolutePath());
    }

    boolean isPendingDeleteOrDescendant(File f) {
        if (f == null || pendingDeletes.isEmpty()) return false;
        String target = canonicalPendingKey(f.getAbsolutePath());
        for (String pending : pendingDeletes) {
            if (pending == null || pending.isEmpty()) continue;
            String p = canonicalPendingKey(pending);
            if (target.equals(p) || target.startsWith("/".equals(p) ? "/" : p + "/")) {
                return true;
            }
        }
        return false;
    }

    private static String canonicalPendingKey(String path) {
        String p = path;
        if (p.equals("/sdcard") || p.startsWith("/sdcard/")) {
            p = "/storage/emulated/0" + p.substring("/sdcard".length());
        }
        while (p.endsWith("/") && p.length() > 1) p = p.substring(0, p.length() - 1);
        return p;
    }

    final FileSearchController fileSearch = new FileSearchController(this);
    /** Right (more-options) drawer content; see RightMenuController. */
    public final RightMenuController rightMenu = new RightMenuController(this, fileSearch, sortFilter);
    public final SidebarController sidebar = new SidebarController(this);
    boolean lastCanGoBack;
    boolean lastCanGoForward;
    boolean trackingDrawerLaunch;
    boolean drawerLaunchedActivity;
    int pendingBackgroundDrawerClose;

    /** Same-pane copy/move: long-press Copy/Move in the file menu, navigate, paste. */
    final SamePanePasteController samePanePaste = new SamePanePasteController(this);
    final BookmarksController bookmarksUI = new BookmarksController(this);
    public final MultiSelectController multiSelect = new MultiSelectController(this);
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

    public void setLogEnabled(boolean logEnabled) {
        this.logEnabled = logEnabled;
        try {
            UiPortsPrefs.appSettingsPrefs()
                    .putBoolean("logEnabled", logEnabled);
        } catch (Exception ignored) {
        }
    }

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
    PaneSplitController paneSplitController;
    BottomBarViewBinder bottomBarBinder;
    ListView historyList;

    public ArrayList<File> getBookmarks() {
        return bookmarksUI.getBookmarks();
    }

    public void addBookmark(File toBookmark) {
        try {
            // Needs group metadata; explicit user action so setup cost is fine.
            ensureBookmarksReady();
        } catch (Exception ignored) {
        }
        bookmarksUI.addBookmark(toBookmark);
    }

    public void openImageViewer(String filePath) {
        ImageViewerActivity.open(this, filePath);
    }

    public void openImageViewer(String filePath, File zipFile, String zipEntryPath) {
        ArchiveParent parent = zipFile != null ? archiveParentOf(zipFile.getAbsolutePath()) : null;
        ImageViewerActivity.open(this, filePath, zipFile, zipEntryPath,
                parent != null && parent.outerZip() != null ? parent.outerZip().getAbsolutePath() : null,
                parent != null ? parent.entryPath() : null);
    }

    private static String fileExtension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
    }

    public void playMediaFile(String filePath) {
        String lower = filePath == null ? "" : filePath.toLowerCase(Locale.ROOT);
        boolean isVideo = FileUtils.matchExt(fileExtension(lower), FileUtils.VIDEO_EXTS);
        boolean useActivity = isVideo || UiPortsPrefs.appSettingsPrefs().getBoolean("player_open_activity", false);
        if (useActivity) MediaPlayerActivity.openAndPlay(this, filePath);
        else {
            io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionPort pm = UiPortsNetPlayer.playerSession();
            try {
                File cur = new File(filePath);
                if (!PrivilegeManager.Staging.isStagingFile(this, cur)) {
                    File dir = cur.getParentFile();
                    if (dir != null && dir.isDirectory()) {
                        File[] all = dir.listFiles();
                        if (all != null) {
                            String dirPath = dir.getAbsolutePath();
                            io.github.abdurazaaqmohammed.domain.player.media.MediaQueueBuilder.QueueResult queue =
                                    io.github.abdurazaaqmohammed.domain.player.media.MediaQueueBuilder.build(
                                            cur, all,
                                            UiPortsPrefs.appSettingsPrefs().folderSortBy(dirPath),
                                            UiPortsPrefs.appSettingsPrefs().folderSortReverse(dirPath),
                                            UiPortsFiles.dirSizeStore(),
                                            UiPortsFiles.elevatedDirSizer(),
                                            pm);
                            if (!queue.isEmpty()) {
                                pm.playQueue(queue.items, queue.startIndex);
                                showMiniPlayer();
                                return;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
            pm.playItem(pm.buildItem(filePath));
            showMiniPlayer();
        }
    }

    public void showMiniPlayer() {
        if (miniPlayerDialog == null || !miniPlayerDialog.isShowing()) {
            (miniPlayerDialog = new MiniPlayerDialog(this)).show();
        }
    }

    private static final String PREF_PANE_SPLIT_RATIO = "pane_split_ratio";
    private static final String STATE_PANE_SPLIT_RATIO = "pane_split_ratio";
    private static final float DEFAULT_PANE_SPLIT_RATIO = 0.5f;
    private static final int MIN_PANE_WIDTH_DP = 112;
    private float paneSplitRatio = DEFAULT_PANE_SPLIT_RATIO;
    private float paneDividerDragStartX;
    private float paneDividerDragStartRatio;
    private boolean paneDividerDragging;
    private boolean paneResizeMode;

    void setupPaneDivider(@Nullable Bundle savedInstanceState) {
        LinearLayout panesRow = findViewById(R.id.panesRow);
        View dividerHandle = findViewById(R.id.panesDividerHandle);
        if (panesRow == null || dividerHandle == null) return;

        io.github.abdurazaaqmohammed.domain.prefs.UiStorePort.Store preferences =
                UiPortsPrefs.uiStore()
                        .open(this.getPackageName() + "_preferences");
        float storedRatio = preferences.getFloat(PREF_PANE_SPLIT_RATIO, DEFAULT_PANE_SPLIT_RATIO);
        paneSplitRatio = savedInstanceState == null
                ? storedRatio
                : savedInstanceState.getFloat(STATE_PANE_SPLIT_RATIO, storedRatio);
        dividerHandle.setContentDescription(getString(R.string.resize_panes));
        setupPaneResizeExitButton();
        setPaneResizeMode(false);
        panesRow.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> applyPaneSplitRatio());
        panesRow.post(this::applyPaneSplitRatio);
    }

    private void setupPaneResizeExitButton() {
        View main = findViewById(R.id.main);
        if (!(main instanceof RelativeLayout)) return;

        MaterialButton stopButton = UiButtons.createIcon(
                this, R.drawable.baseline_check_circle_24, R.string.done_resizing_panes);
        stopButton.setId(R.id.paneResizeExitButton);
        stopButton.setElevation(UiButtons.dp(this, 6));
        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.addRule(RelativeLayout.CENTER_HORIZONTAL);
        params.addRule(RelativeLayout.ABOVE, R.id.bottomBarContainer);
        params.bottomMargin = getResources().getDimensionPixelSize(R.dimen.mp_space_md);
        ((RelativeLayout) main).addView(stopButton, params);
        stopButton.setOnClickListener(view -> setPaneResizeMode(false));
    }

    public void setPaneResizeMode(boolean enabled) {
        View dividerHandle = findViewById(R.id.panesDividerHandle);
        if (dividerHandle == null) return;

        paneResizeMode = enabled;
        // Keep the divider line visible while resize mode is off.
        dividerHandle.setVisibility(View.VISIBLE);
        ViewGroup.LayoutParams handleLp = dividerHandle.getLayoutParams();
        if (handleLp != null) {
            handleLp.width = enabled
                    ? getResources().getDimensionPixelSize(R.dimen.mp_touch_target)
                    : Math.max(1, (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1,
                            getResources().getDisplayMetrics()));
            dividerHandle.setLayoutParams(handleLp);
        }
        View dragIcon = dividerHandle.findViewById(R.id.panesDividerDragIcon);
        if (dragIcon != null) {
            dragIcon.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }
        dividerHandle.setClickable(enabled);
        dividerHandle.setFocusable(enabled);
        if (enabled) {
            dividerHandle.setOnTouchListener(this::handlePaneDividerTouch);
            dividerHandle.setOnKeyListener(this::handlePaneDividerKey);
        } else {
            dividerHandle.setOnTouchListener(null);
            dividerHandle.setOnKeyListener(null);
            paneDividerDragging = false;
            if (dividerHandle.getParent() != null) {
                dividerHandle.getParent().requestDisallowInterceptTouchEvent(false);
            }
        }

        View stopButton = findViewById(R.id.paneResizeExitButton);
        if (stopButton != null) {
            stopButton.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }

        LinearLayout panesRow = findViewById(R.id.panesRow);
        if (panesRow != null) {
            applyPaneSplitRatio();
            panesRow.post(this::applyPaneSplitRatio);
        }
    }

    private boolean handlePaneDividerTouch(View view, MotionEvent event) {
        if (!paneResizeMode) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                paneDividerDragStartX = event.getRawX();
                paneDividerDragStartRatio = paneSplitRatio;
                paneDividerDragging = true;
                if (view.getParent() != null) {
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                updatePaneSplitRatioFromTouch(event.getRawX());
                return true;
            case MotionEvent.ACTION_UP:
                updatePaneSplitRatioFromTouch(event.getRawX());
                paneDividerDragging = false;
                persistPaneSplitRatio();
                if (view.getParent() != null) {
                    view.getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                paneDividerDragging = false;
                persistPaneSplitRatio();
                if (view.getParent() != null) {
                    view.getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            default:
                return true;
        }
    }

    private boolean handlePaneDividerKey(View view, int keyCode, KeyEvent event) {
        if (!paneResizeMode) return false;
        if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) {
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_UP) {
            persistPaneSplitRatio();
            return true;
        }
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;

        LinearLayout panesRow = findViewById(R.id.panesRow);
        if (panesRow == null) return false;
        boolean isRtl = panesRow.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        float direction = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1f : -1f;
        if (isRtl) direction = -direction;
        int availableWidth = panesRow.getWidth() - paneDividerWidth(view);
        paneSplitRatio = clampPaneSplitRatio(paneSplitRatio + direction * 0.02f, availableWidth);
        applyPaneSplitRatio();
        return true;
    }

    private int paneDividerWidth(View dividerHandle) {
        if (dividerHandle.getVisibility() == View.GONE) return 0;
        ViewGroup.LayoutParams params = dividerHandle.getLayoutParams();
        if (params != null && params.width >= 0) return params.width;
        return dividerHandle.getWidth();
    }

    private void updatePaneSplitRatioFromTouch(float rawX) {
        LinearLayout panesRow = findViewById(R.id.panesRow);
        View dividerHandle = findViewById(R.id.panesDividerHandle);
        if (!paneDividerDragging || panesRow == null || dividerHandle == null) return;
        int availableWidth = panesRow.getWidth() - paneDividerWidth(dividerHandle);
        if (availableWidth <= 0) return;

        float movement = rawX - paneDividerDragStartX;
        if (panesRow.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) movement = -movement;
        paneSplitRatio = clampPaneSplitRatio(
                paneDividerDragStartRatio + movement / availableWidth, availableWidth);
        applyPaneSplitRatio();
    }

    private float clampPaneSplitRatio(float ratio, int availableWidth) {
        if (availableWidth <= 0) return DEFAULT_PANE_SPLIT_RATIO;
        if (Float.isNaN(ratio) || Float.isInfinite(ratio)) ratio = DEFAULT_PANE_SPLIT_RATIO;
        int requestedMinimum = Math.round(MIN_PANE_WIDTH_DP * getResources().getDisplayMetrics().density);
        int minimumWidth = Math.min(requestedMinimum, availableWidth / 2);
        float minimumRatio = minimumWidth / (float) availableWidth;
        return Math.max(minimumRatio, Math.min(1f - minimumRatio, ratio));
    }

    private void applyPaneSplitRatio() {
        LinearLayout panesRow = findViewById(R.id.panesRow);
        View dividerHandle = findViewById(R.id.panesDividerHandle);
        View pane1 = findViewById(R.id.swipeRefreshPane1);
        View pane2 = findViewById(R.id.swipeRefreshPane2);
        if (panesRow == null || dividerHandle == null || pane1 == null || pane2 == null) return;

        int availableWidth = panesRow.getWidth() - paneDividerWidth(dividerHandle);
        if (availableWidth <= 0) return;
        paneSplitRatio = clampPaneSplitRatio(paneSplitRatio, availableWidth);
        int requestedMinimum = Math.round(MIN_PANE_WIDTH_DP * getResources().getDisplayMetrics().density);
        int minimumWidth = Math.min(requestedMinimum, availableWidth / 2);
        int pane1Width = Math.round(availableWidth * paneSplitRatio);
        pane1Width = Math.max(minimumWidth, Math.min(availableWidth - minimumWidth, pane1Width));
        setPaneWidth(pane1, pane1Width);
        setPaneWidth(pane2, availableWidth - pane1Width);
    }

    private void setPaneWidth(View pane, int width) {
        ViewGroup.LayoutParams layoutParams = pane.getLayoutParams();
        if (!(layoutParams instanceof LinearLayout.LayoutParams)) return;
        LinearLayout.LayoutParams paneParams = (LinearLayout.LayoutParams) layoutParams;
        if (paneParams.width == width && paneParams.weight == 0f) return;
        paneParams.width = width;
        paneParams.weight = 0f;
        pane.setLayoutParams(paneParams);
    }

    private void persistPaneSplitRatio() {
        UiPortsPrefs.uiStore()
                .open(this.getPackageName() + "_preferences").edit()
                .putFloat(PREF_PANE_SPLIT_RATIO, paneSplitRatio)
                .apply();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putFloat(STATE_PANE_SPLIT_RATIO, paneSplitRatio);
        try {
            // Network sessions cannot survive process recreation; never restore their synthetic paths as local files.
            if (pane1Folder != null && !(pane1Folder instanceof RemoteFile) && !(pane1Folder instanceof FTPFileWrapper))
                outState.putString("pane1_path", pane1Folder.getAbsolutePath());
            if (pane2Folder != null && !(pane2Folder instanceof RemoteFile) && !(pane2Folder instanceof FTPFileWrapper))
                outState.putString("pane2_path", pane2Folder.getAbsolutePath());
            outState.putInt("last_pane", lastPaneSelected);
            try {
                RecyclerView p1 = findViewById(R.id.listViewPane1);
                if (p1 != null && p1.getAdapter() instanceof MainFilesArrayAdapter a1 && a1.isInZip) {
                    outState.putBoolean("pane1_in_zip", true);
                    outState.putString("pane1_zip_path", a1.currentZipPath);
                }
                RecyclerView p2 = findViewById(R.id.listViewPane2);
                if (p2 != null && p2.getAdapter() instanceof MainFilesArrayAdapter a2 && a2.isInZip) {
                    outState.putBoolean("pane2_in_zip", true);
                    outState.putString("pane2_zip_path", a2.currentZipPath);
                }
            } catch (Exception ignored) {
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopBatteryMonitor();
        if (sidebar != null) sidebar.setDrawerVisible(false);
        if (rightMenu != null) rightMenu.setDrawerVisible(false);
        if (bookmarksUI != null) bookmarksUI.setDrawerVisible(false);
        updates.unregister();
        io.github.abdurazaaqmohammed.domain.prefs.UiStorePort.Store settings =
                UiPortsPrefs.uiStore()
                        .open(this.getPackageName() + "_preferences");
        io.github.abdurazaaqmohammed.domain.prefs.UiStorePort.Store.Editor editor = settings.edit()
                .putBoolean("systemTheme", systemTheme)
                .putBoolean("checkForUpdates", checkForUpdates)
                .putInt("theme", theme);
        
        try {
            RecyclerView pane1View = findViewById(R.id.listViewPane1);
            if (pane1View != null && pane1View.getAdapter() instanceof MainFilesArrayAdapter adapter1) {
                Set<Integer> selected1 = new HashSet<>(adapter1.selectedPositions);
                editor.putStringSet("pane1_selected", selected1.stream().map(String::valueOf).collect(Collectors.toSet()));
            }
        } catch (Exception ignored) {}
        
        try {
            RecyclerView pane2View = findViewById(R.id.listViewPane2);
            if (pane2View != null && pane2View.getAdapter() instanceof MainFilesArrayAdapter adapter2) {
                Set<Integer> selected2 = new HashSet<>(adapter2.selectedPositions);
                editor.putStringSet("pane2_selected", selected2.stream().map(String::valueOf).collect(Collectors.toSet()));
            }
        } catch (Exception ignored) {}
        
        editor.apply();
        persistDirtyPaneState();
    }

    @Override
    protected void onStop() {
        super.onStop();
        needsRefreshOnResume = true;
        persistDirtyPaneState();
        if (sidebar != null) sidebar.setDrawerVisible(false);
        if (rightMenu != null) rightMenu.setDrawerVisible(false);
        if (bookmarksUI != null) bookmarksUI.setDrawerVisible(false);
        if (pendingBackgroundDrawerClose != 0) {
            int gravity = pendingBackgroundDrawerClose;
            pendingBackgroundDrawerClose = 0;
            closeDrawerByGravity(gravity, false);
        }
    }

    @Override
    public void startActivityForResult(Intent intent, int requestCode, @Nullable Bundle options) {
        if (trackingDrawerLaunch) {
            drawerLaunchedActivity = true;
        }
        super.startActivityForResult(intent, requestCode, options);
    }

    /**
     * Runs a drawer item action immediately. If it launches another Activity,
     * keeps the drawer open behind the transition and closes it silently in
     * {@link #onStop()} instead of animating or snapping the drawer in front
     * of the user before the destination opens.
     */
    public void runFromDrawer(int drawerGravity, Runnable action) {
        if (action == null) return;
        boolean wasOpen = drawerLayout != null && drawerLayout.isDrawerOpen(drawerGravity);
        if (!wasOpen) {
            action.run();
            return;
        }
        trackingDrawerLaunch = true;
        drawerLaunchedActivity = false;
        try {
            action.run();
        } finally {
            trackingDrawerLaunch = false;
        }
        if (drawerLaunchedActivity) {
            pendingBackgroundDrawerClose |= drawerGravity;
        } else {
            closeDrawerByGravity(drawerGravity, true);
        }
    }

    private void closeDrawerByGravity(int gravity, boolean animate) {
        try {
            if ((gravity & GravityCompat.START) == GravityCompat.START) {
                if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START, animate);
                }
                isSidebarDrawerOpen = false;
                if (sidebar != null) {
                    sidebar.setDrawerVisible(false);
                    sidebar.exitOrganizeModeIfActive();
                }
            }
            if ((gravity & GravityCompat.END) == GravityCompat.END) {
                if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.END)) {
                    drawerLayout.closeDrawer(GravityCompat.END, animate);
                }
                isRightDrawerOpen = false;
                stopBatteryMonitor();
                if (rightMenu != null) {
                    rightMenu.setDrawerVisible(false);
                    rightMenu.exitOrganizeModeIfActive();
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void openSidebarDrawer() {
        pendingBackgroundDrawerClose &= ~GravityCompat.START;
        ensureSidebarReady();
        try {
            drawerLayout.openDrawer(GravityCompat.START);
        } catch (Exception ignored) {
        }
        isSidebarDrawerOpen = true;
    }

    public void closeSidebarDrawer() {
        pendingBackgroundDrawerClose &= ~GravityCompat.START;
        closeDrawerByGravity(GravityCompat.START, true);
    }

    void checkStoragePerm() {
        if (doesNotHaveStoragePerm(this)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())), 0);
            } else if (Build.VERSION.SDK_INT > 22) requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 0);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 0) {
            if (doesNotHaveStoragePerm(this)) MpFeedback.show(this, getString(R.string.storage_perm_needed), findViewById(R.id.bottomBar));
            else recreate();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 9021) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null
                    && overlayImageCallback != null) {
                overlayImageCallback.onImagePicked(data.getData());
            }
            return;
        }
        if (resultCode == 0) if (doesNotHaveStoragePerm(this)) {
            MpFeedback.show(this, getString(R.string.storage_perm_needed), findViewById(R.id.bottomBar));
        } else {
            // Editor was closed without returning a modified file (back press /
            // discard in ARSC, text or dex editors). Refresh the listing in place
            // while preserving scroll; recreate() would drop the user back at
            // the home folder.
            try {
                refreshPaneAfterChange(lastPaneSelected == 1, null);
            } catch (Exception ignored) {
            }
        }
        else {
            boolean pane1 = lastPaneSelected == 1;
            if (requestCode == 11 && resultCode == RESULT_OK) {
                String dirToLoad = data.getStringExtra("dirToLoad");
                if (dirToLoad == null && data.getData() != null) {
                    dirToLoad = data.getData().toString();
                }
                if (dirToLoad != null) {
                    pendingDirToLoad = dirToLoad;
                }
                String highlight = data.getStringExtra("highlightName");
                if (highlight != null) {
                    pendingHighlightName = highlight;
                }
            } else if(requestCode == 757 || resultCode == 757) {
                if (data == null || data.getData() == null) return;
                String zipEntryPath = data.getStringExtra("zipEntryPath");
                String zipFilePath = data.getStringExtra("zipFilePath");
                if (zipFilePath != null || zipEntryPath != null) {
                    handleModifiedFileResult(data.getData(), zipEntryPath, zipFilePath);
                } else {
                    File modified = new File(data.getData().getPath());
                    // An editor that returns nothing but the staged file (the
                    // dex editor among them) still has to offer the
                    // "update the archive?" prompt. Resolve the archive from the
                    // staging directory first, so it works even when the pane is
                    // not the one the file came from; fall back to the pane.
                    File stagedArchive = io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway()
                            .archiveForStagedFile(modified.getPath());
                    if (stagedArchive != null) {
                        handleModifiedFileResult(data.getData(), null, stagedArchive.getAbsolutePath());
                    } else if (isStagedEditPath(modified) && paneFolderIsEditableArchive(pane1)) {
                        handleModifiedFileResult(data.getData(), null, null);
                    } else {
                        UiPortsEditor.dexWorkspaceRepository().finishResult(modified);
                        highlightAndFocusItem(pane1, modified.getName());
                    }
                }
            }
        }
    }

    /** True for files staged under the app's own cache/files dirs for editing. */
    boolean isStagedEditPath(File file) {
        if (file == null) return false;
        if (UiPortsEditor.dexWorkspaceRepository().workspaceFor(file) != null) return true;
        try {
            String path = file.getPath();
            return path.startsWith(getCacheDir().getPath()) || path.startsWith(getFilesDir().getPath());
        } catch (Exception e) {
            return false;
        }
    }

    /** True when the selected pane is browsing a zip-family archive. */
    boolean paneFolderIsEditableArchive(boolean pane1) {
        try {
            File folder = paneFolder(pane1);
            return folder != null && folder.isFile() && ArchiveBrowseUtil.isZipLike(folder);
        } catch (Exception e) {
            return false;
        }
    }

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

    public File outermostArchive(File staged) {
        File cur = staged;
        try {
            for (int i = 0; i < 6 && cur != null; i++) {
                ArchiveParent p = archiveParentOf(cur.getAbsolutePath());
                if (p == null || p.outerZip() == null || !p.outerZip().isFile()) break;
                cur = p.outerZip();
            }
        } catch (Exception ignored) {
        }
        return cur;
    }

    public void openBookmarksDrawer() {
        try {
            ensureBookmarksReady();
        } catch (Exception ignored) {
        }
        try {
            findViewById(R.id.bookmarks_drawer).post(() -> {
                try {
                    showHistory(navigation.historyFor(lastPaneSelected == 1));
                    if (bookmarksUI != null) bookmarksUI.refreshActivePageNestedScrolling();
                    bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                    isBookmarksDrawerOpen = true;
                    if (bookmarksUI != null) bookmarksUI.setDrawerVisible(true);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    /** First-drawer-open path: bookmarks views + async sidebar data, exactly once. */
    boolean sidebarReady;

    private void ensureSidebarReady() {
        if (sidebarReady) return;
        sidebarReady = true;
        try {
            ensureBookmarksReady();
        } catch (Exception ignored) {
        }
        try {
            sidebar.ensureSidebarData();
        } catch (Exception ignored) {
        }
    }

    /** Builds the history list + bookmarks pager on first use, never on cold start. */
    boolean bookmarksReady;

    public void ensureBookmarksReady() {
        if (bookmarksReady) return;
        bookmarksReady = true;
        try {
            ListView hl = new ListView(this);
            hl.setDivider(null);
            hl.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            hl.setNestedScrollingEnabled(true);
            int padV = Math.round(6f * getResources().getDisplayMetrics().density);
            hl.setClipToPadding(false);
            hl.setPaddingRelative(0, padV, 0, padV);
            hl.setAdapter(historyAdapter = new HistoryAdapter(this, navigation.historyFor(lastPaneSelected == 1)));
            hl.setOnItemClickListener((parent, view, position, id) -> {
                try {
                    if (bookmarksUI.handleHistoryItemClick(position)) return;
                    NavigationHistoryEntry entry = historyAdapter.getItem(position);
                    if (entry == null) return;
                    navigation.jumpTo(entry, lastPaneSelected == 1);
                    closeBookmarksDrawer();
                } catch (Exception ignored) {
                }
            });
            hl.setOnItemLongClickListener((parent, view, position, id) -> {
                try {
                    return bookmarksUI.handleHistoryItemLongClick(position, view);
                } catch (Exception ignored) {
                    return false;
                }
            });
            historyList = hl;
            bookmarksUI.setup(hl);
        } catch (Exception ignored) {
            // Stay marked: callers null-guard, so a half-built drawer still
            // opens instead of retry-janking every time.
        }
    }

    public void closeBookmarksDrawer() {
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
        isBookmarksDrawerOpen = false;
        if (bookmarksUI != null) {
            bookmarksUI.setDrawerVisible(false);
            bookmarksUI.exitOrganizeModeIfActive();
            bookmarksUI.exitHistoryBatchModeIfActive();
        }
    }

    public void setBookmarksDrawerDraggable(boolean draggable) {
        if (bottomSheetBehavior != null) {
            bottomSheetBehavior.setDraggable(draggable);
        }
    }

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

    /** Sidebar shortcut: screen color picker service. Called by SidebarController. */
    public void openColorPickerTool() {
        if (Build.VERSION.SDK_INT < 24) return;
        PreferencesDialogFragment dialogFragment = new PreferencesDialogFragment();
        dialogFragment.show(getSupportFragmentManager(), "preferences_dialog");
        handler.post(() -> {
            if (isFinishing() || isDestroyed() || !dialogFragment.isAdded()) return;
            android.app.Dialog raw = dialogFragment.getDialog();
            if (!(raw instanceof AlertDialog ad)) return;
            Toolbar topAppBar = ad.findViewById(R.id.topAppBar);
            if (topAppBar != null) {
                topAppBar.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == R.id.menu_github) {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/codehasan/ScreenColorPicker")));
                        } catch (Exception e) {
                            new ErrorUtil(this).showError(e);
                        }
                        return true;
                    }
                    return false;
                });
            }
            boolean isRunning = ServiceState.getInstance().isRunning();
            TextView button = ad.getButton(DialogInterface.BUTTON_POSITIVE);
            if (button == null) return;
            button.setText(isRunning ? getString(R.string.color_stop) : getString(R.string.color_start));
            button.setOnClickListener(v -> {
                ad.dismiss();
                if (isRunning) ServiceState.getInstance().stopColorPickerService(MainActivity.this);
                else {
                    if (!Settings.canDrawOverlays(MainActivity.this)) {
                        PermissionUtil.requestSystemOverlayPermission(MainActivity.this);
                        return;
                    }
                    if (!ActivityExtensions.isNotificationGranted(MainActivity.this)) {
                        requestNotificationPermission(() -> {
                            if (!isFinishing() && !isDestroyed()) {
                                colorPickerLauncher.launch(mediaProjectionManager.createScreenCaptureIntent());
                            }
                        });
                        return;
                    }
                    colorPickerLauncher.launch(mediaProjectionManager.createScreenCaptureIntent());
                }
            });
        });
    }

    /** Sidebar shortcut: layout inspector service. Called by SidebarController. */
    public void openLayoutInspectorTool() {
        if (Build.VERSION.SDK_INT < 20) return;
        uiAnalysisFlow().open();
    }

    UiAnalysisFlow uiAnalysisFlow;

    UiAnalysisFlow uiAnalysisFlow() {
        if (uiAnalysisFlow == null) {
            uiAnalysisFlow = new UiAnalysisFlow(this, new UiAnalysisFlow.Host() {
                @Override
                public void startUiAnalysisService() {
                    startUiAnalysisServiceInternal();
                }

                @Override
                public void stopUiAnalysisService() {
                    stopUiAnalysisServiceInternal();
                }

                @Override
                public void requestNotificationPermission() {
                    MainActivity.this.requestNotificationPermission(null);
                }

                @Override
                public void feedback(CharSequence message) {
                    if (isFinishing() || isDestroyed()) return;
                    MpFeedback.show(MainActivity.this, message, findViewById(R.id.bottomBar));
                }
            });
        }
        return uiAnalysisFlow;
    }

    private void startUiAnalysisServiceInternal() {
        boolean alreadyRunning = DataRepository.getInstance().getAppState().isRunning();
        DataRepository.getInstance().updateStatus(true);
        Intent intent = new Intent(this, PackageMonitoringService.class);
        startService(intent);
        if (!isServiceBound) {
            isServiceBound = bindService(intent, serviceConnection, BIND_AUTO_CREATE);
        }
        if (!alreadyRunning) new ServiceManager(this).show();
        DataRepository.getInstance().updateData(getPackageName(), this.getClass().getName());
    }

    private void stopUiAnalysisServiceInternal() {
        DataRepository.getInstance().updateStatus(false);
        try {
            stopService(new Intent(this, PackageMonitoringService.class));
        } catch (RuntimeException ignored) {
        }
        if (isServiceBound) {
            try {
                unbindService(serviceConnection);
            } catch (RuntimeException ignored) {
            }
            isServiceBound = false;
        }
    }

    private void requestNotificationPermission(Runnable onResult) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            if (onResult != null) onResult.run();
            return;
        }
        notificationPermissionContinuation = onResult;
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
    }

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

    public void saveBookmarkOrder(String key, List<File> ordered) {
        bookmarksUI.saveBookmarkOrder(key, ordered);
    }

    public RecyclerView getCurrentPane() {
        return findViewById(lastPaneSelected == 1 ? R.id.listViewPane1 : R.id.listViewPane2);
    }

    public Resources rss;

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // The bar cell width depends on the window width; it is not recreated
        // for orientation because MainActivity handles configuration changes.
        handler.post(() -> {
            try {
                refreshBottomBar();
            } catch (Exception ignored) {
            }
        });
        if (systemTheme) {
            int currentNightMode = newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK;
            if (currentNightMode == Configuration.UI_MODE_NIGHT_YES) {
                if (theme != R.style.Theme_MyApp_Dark) {
                    // BaseActivity re-applies the SYSTEM_DEFAULT plugin on recreate.
                    theme = R.style.Theme_MyApp_Dark;
                    recreate();
                }
            } else if (currentNightMode == Configuration.UI_MODE_NIGHT_NO) {
                if (theme != R.style.Theme_MyApp_Light) {
                    theme = R.style.Theme_MyApp_Light;
                    recreate();
                }
            }
        }
    }

    ActivityResultLauncher<String> requestPermissionLauncher;
    private Runnable notificationPermissionContinuation;
    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                Runnable continuation = notificationPermissionContinuation;
                notificationPermissionContinuation = null;
                if (continuation != null) continuation.run();
            });
    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            isServiceBound = true;
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            // Keep the binding flag until unbindService runs.
        }
    };
    private boolean isServiceBound = false;
    private Consumer<ActivityResult> pendingExternalFile;
    private Consumer<ActivityResult> pendingExternalSetting;
    private final ActivityResultLauncher<Intent> externalFileLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        Consumer<ActivityResult> cb = pendingExternalFile;
        pendingExternalFile = null;
        if (cb != null) {
            try {
                cb.accept(result);
            } catch (Exception ignored) {
            }
        }
    });
    private final ActivityResultLauncher<Intent> externalSettingLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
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
    public void launchExternalFile(Intent intent, Consumer<ActivityResult> cb) {
        if (pendingExternalFile != null) {
            if (cb != null) cb.accept(null);
            return;
        }
        try {
            pendingExternalFile = cb;
            externalFileLauncher.launch(intent);
        } catch (Exception ignored) {
            pendingExternalFile = null;
            if (cb != null) cb.accept(null);
        }
    }

    private Consumer<ActivityResult> pendingExternalApk;
    private final ActivityResultLauncher<Intent> externalApkLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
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
    public void launchExternalApk(Intent intent, Consumer<ActivityResult> cb) {
        if (pendingExternalApk != null) {
            if (cb != null) cb.accept(null);
            return;
        }
        try {
            pendingExternalApk = cb;
            externalApkLauncher.launch(intent);
        } catch (Exception ignored) {
            pendingExternalApk = null;
            if (cb != null) cb.accept(null);
        }
    }

    /** Launches an external setting config activity; result goes to cb (may be null). */
    public void launchExternalSetting(Intent intent, Consumer<ActivityResult> cb) {
        if (pendingExternalSetting != null) {
            if (cb != null) cb.accept(null);
            return;
        }
        try {
            pendingExternalSetting = cb;
            externalSettingLauncher.launch(intent);
        } catch (Exception ignored) {
            pendingExternalSetting = null;
            if (cb != null) cb.accept(null);
        }
    }

    private final ActivityResultLauncher<Intent> colorPickerLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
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
        // Global insets are applied in BaseActivity; status/navigation bar
        // tinting and light-icon appearance come from the shared ThemeRegistry
        // implementation so every activity renders bars identically.
        ThemeRegistry.applySystemBars(this);
    }

    /**
     * One-time upgrade from legacy theme storage (boolean "systemTheme" +
     * int style-res "theme") to ThemeRegistry's string id. Runs before
     * BaseActivity applies the theme so first launch after update is correct.
     */
    void upgradeThemePrefsIfNeeded() {
        try {
            io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort prefs =
                    UiPortsPrefs.appSettingsPrefs();
            if (prefs.contains(ThemeRegistry.PREF_KEY)) return;
            String id;
            if (prefs.getBoolean("systemTheme", true)) {
                id = BuiltInThemes.SYSTEM_DEFAULT_ID;
            } else {
                int legacy = prefs.getInt("theme", 0);
                if (legacy == R.style.Theme_MyApp_Light) id = BuiltInThemes.LIGHT_ID;
                else if (legacy == R.style.Theme_MyApp_Black) id = BuiltInThemes.BLACK_ID;
                else id = BuiltInThemes.DARK_ID;
            }
            ThemeRegistry.setCurrentId(this, id);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        upgradeThemePrefsIfNeeded();
        super.onCreate(savedInstanceState);
        backExitsShare = getIntent() != null
                && getIntent().getBooleanExtra(EXTRA_BACK_EXITS_SHARE, false);
        io.github.abdurazaaqmohammed.ui.system.ToolShortcuts.syncPinnedShortcutsWithTheme(
                this, ThemeRegistry.currentEpoch());
        // BaseActivity applied the ThemeRegistry plugin; sync legacy fields for
        // status-bar tinting, icon colors and intent extras during transition.
        theme = ThemeRegistry.currentStyleRes(this);
        systemTheme = BuiltInThemes.SYSTEM_DEFAULT_ID.equals(ThemeRegistry.appliedBaseId(this));
        io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort settings =
                UiPortsPrefs.appSettingsPrefs();
        PrivilegeManager.Shizuku.init(this);
        io.github.abdurazaaqmohammed.re.api.ReHostHolder.bind(this);
        store().preload();
        // Logcat capture is opt-in at app start; opening the Logcat screen
        // always starts it regardless of this preference.
        if (UiPortsPrefs.appSettingsPrefs()
                .getBoolean(LogcatService.PREF_AUTO_START, false)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && !doesNotHaveStoragePerm(this)
                    && !UiPortsPrefs.appSettingsPrefs()
                            .getBoolean(LogcatService.PREF_NOTIF_PROMPTED, false)
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                // Prompt once only. Do not ask again on every cold start.
                UiPortsPrefs.appSettingsPrefs()
                        .putBoolean(LogcatService.PREF_NOTIF_PROMPTED, true);
                requestNotificationPermission(() -> {
                    if (LogcatService.canPostNotifications(this)) {
                        LogcatService.refreshNotification();
                    }
                });
            }
            LogcatService.start(this);
        }
        if (uiPrefs().folderSizeMode() != io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort.FOLDER_SIZE_NONE) {
            store().preload();
        }
        // Point REAndroid at private framework storage before any decode/build
        // can read the default location.
        uiPrefs().frameworkDir();
        // PrivilegeManager.shizuku().warmUp() does binder IPC: deferred to runWhenIdle below,
        // never on the cold-start critical path.

        setContentView(R.layout.activity_main);
        setupPaneDivider(savedInstanceState);
        setupSystemBars();
        paneHighlight.attach();
        checkStoragePerm();
        io.github.abdurazaaqmohammed.mcp.McpAutoStart.startIfEnabled(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) mediaProjectionManager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        // App language is applied by AppCompatDelegate per-app locales
        // (see SettingsController.setupLanguageSettings + res/xml/locales_config.xml).
        // Translated strings come from the active downloadable language pack.
        rss = getResources();

        AppExecutors.io().execute(() -> {
            Security.addProvider(new BouncyCastleProvider());
            Security.addProvider(new JavaKeyStoreProvider());
        });

        requestPermissionLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> { });

        handler = AppExecutors.mainHandler();
        navigation.restore(this);
        drawerLayout = findViewById(R.id.drawer_layout);
        batteryMonitorText = findViewById(R.id.batteryMonitorText);
        View sidebarDrawer = findViewById(R.id.sidebar_drawer);

        if (sidebarDrawer.getBackground() instanceof GradientDrawable sidebarBackground) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            sidebarDrawer.setClipToOutline(true);
        }
        bottomSheetBehavior = BottomSheetBehavior.from(findViewById(R.id.bookmarks_drawer));
        bottomSheetBehavior.setPeekHeight(0, false); // animate=false, keeps it hidden
        bottomSheetBehavior.setHideable(true); // allows fully hidden state
        bottomSheetBehavior.setSkipCollapsed(true); // swipe down dismisses directly without leaving a strip
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN); // truly hidden at start

        bottomSheetBehavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull View bottomSheet, int newState) {
                if (newState == BottomSheetBehavior.STATE_COLLAPSED) {
                    bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
                    return;
                }
                isBookmarksDrawerOpen = (newState != BottomSheetBehavior.STATE_HIDDEN);
                boolean settledOpen = (newState == BottomSheetBehavior.STATE_EXPANDED
                        || newState == BottomSheetBehavior.STATE_HALF_EXPANDED);
                // Direct-drag open path: build content if it was never set up.
                if (settledOpen && !bookmarksReady) {
                    try {
                        ensureBookmarksReady();
                        showHistory(navigation.historyFor(lastPaneSelected == 1));
                    } catch (Exception ignored) {
                    }
                }
                if (bookmarksUI != null) {
                    bookmarksUI.setDrawerVisible(settledOpen);
                    if (newState == BottomSheetBehavior.STATE_HIDDEN) {
                        bookmarksUI.exitOrganizeModeIfActive();
                        bookmarksUI.exitHistoryBatchModeIfActive();
                    }
                }
            }

            @Override
            public void onSlide(@NonNull View bottomSheet, float slideOffset) {
            }
        });

        drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            @Override
            public void onDrawerStateChanged(int newState) {
                // A drawer can consume the stream without cancelling the Activity's copy.
                if (newState != DrawerLayout.STATE_IDLE) {
                    touchedPane = 0;
                    paneSelectedOnGesture = false;
                }
            }

            @Override
            public void onDrawerOpened(View drawerView) {
                touchedPane = 0;
                paneSelectedOnGesture = false;
                if (drawerView.getId() == R.id.right_menu_drawer) {
                    isRightDrawerOpen = true;
                    startBatteryMonitor();
                    refreshRightMenuDrawer();
                    if (rightMenu != null) rightMenu.setDrawerVisible(true);
                    return;
                }
                // Edge-swipe opens bypass openSidebarDrawer(): ensure data here too.
                try {
                    sidebar.updateMinimizedProcessesVisibility();
                    ensureSidebarReady();
                } catch (Exception ignored) {
                }
                // Packs load on a background thread; rebind so groups that
                // finished after the first render appear without a restart.
                try {
                    refreshSidebarAsync(getSidebarSectionOrder());
                } catch (Exception ignored) {
                }
                isSidebarDrawerOpen = true;
                sidebar.setDrawerVisible(true);
            }

            @Override
            public void onDrawerClosed(View drawerView) {
                if (drawerView.getId() == R.id.right_menu_drawer) {
                    isRightDrawerOpen = false;
                    stopBatteryMonitor();
                    if (rightMenu != null) {
                        rightMenu.setDrawerVisible(false);
                        rightMenu.exitOrganizeModeIfActive();
                    }
                } else if (drawerView.getId() == R.id.sidebar_drawer) {
                    isSidebarDrawerOpen = false;
                    if (sidebar != null) {
                        sidebar.setDrawerVisible(false);
                        sidebar.exitOrganizeModeIfActive();
                    }
                }
            }
        });

        // History list + bookmarks pager are built on first drawer open
        // (see ensureBookmarksReady): HistoryAdapter, Gson loads and the
        // ViewPager2/TabLayoutMediator wiring never run on cold start.

        View.OnClickListener toggleSidebarDrawer = v -> {
            if (drawerLayout.isDrawerOpen(GravityCompat.START))
                closeSidebarDrawer();
            else
                openSidebarDrawer();
        };

        findViewById(R.id.sidebarTitle).setOnClickListener(v -> uiHelper.showAboutDialog());
        setupSidebar();
        // Right (more) menu builds ~13 rows of views on the UI thread; prebuild it shortly
        // after startup, off the cold-start path, so the first open is instant (the left
        // sidebar follows the same deferred pattern via ensureSidebarReady()).
        handler.postDelayed(this::refreshRightMenuDrawer, 600);
        setupBottomBarGestures();

        LinearLayout bottomBar = findViewById(R.id.bottomBar);
        bottomBar.setOnTouchListener(bottomBarTouchListener);
        for (int i = 0; i < bottomBar.getChildCount(); i++) {
            bottomBar.getChildAt(i).setOnTouchListener(bottomBarTouchListener);
        }
        bottomBarBinder = new BottomBarViewBinder(this);
        bottomBarBinder.bind();
        View bottomBarExtraRow = findViewById(R.id.bottomBarExtraRow);
        if (bottomBarExtraRow != null) {
            bottomBarExtraRow.setOnTouchListener(bottomBarTouchListener);
        }
        handler.post(this::maybePromptLegacyBottomBarReset);
        // Respect the independent-window setting: when it is on, editor tasks must stay
        // visible in Recents as their own cards instead of being force-hidden.
        runWhenIdle(() -> EditorTasks.updateRecentsVisibility(this,
                EditorTasks.showEditorTasksInRecents(this)));

        findViewById(R.id.hamburgerMenu).setOnClickListener(toggleSidebarDrawer);

        dialogUtil = new DialogUtil(this);
        uiHelper = new UIHelper(this);

        logEnabled = settings.getBoolean("logEnabled", false);
        systemTheme = BuiltInThemes.SYSTEM_DEFAULT_ID.equals(ThemeRegistry.appliedBaseId(this));
        String homeDir1Path = settings.getString("home1", null);
        homeDir1 = TextUtils.isEmpty(homeDir1Path) ? Environment.getExternalStorageDirectory() : new File(homeDir1Path);
        String homeDir2Path = settings.getString("home2", null);
        homeDir2 = TextUtils.isEmpty(homeDir2Path) ? Environment.getExternalStorageDirectory() : new File(homeDir2Path);
        // signatureKeyPath intentionally NOT resolved here: getDebugKeystore()
        // does KeyStore I/O on the caller thread and nothing reads this field
        // (sign flows read the "keyPath" pref directly). Resolved lazily if ever needed.

        RecyclerView pane1 = findViewById(R.id.listViewPane1);
        RecyclerView pane2 = findViewById(R.id.listViewPane2);

        pane1.setLayoutManager(new LinearLayoutManager(this));
        pane2.setLayoutManager(new LinearLayoutManager(this));
        // Fast scroller only makes sense on long listings; short folders keep
        // the plain view (threshold check lives in FastScrollerRecyclerView).
        ((FastScrollerRecyclerView) pane1).setMinItemsForScroller(50);
        ((FastScrollerRecyclerView) pane2).setMinItemsForScroller(50);
        // Stable rows: skips a requestLayout per bind and shares the view pool
        // between panes so the second pane inflates fewer row views.
        pane1.setHasFixedSize(true);
        pane2.setHasFixedSize(true);
        pane1.setItemViewCacheSize(24);
        pane2.setItemViewCacheSize(24);
        RecyclerView.RecycledViewPool sharedPool = new RecyclerView.RecycledViewPool();
        pane1.setRecycledViewPool(sharedPool);
        pane2.setRecycledViewPool(sharedPool);
        setupPullToRefresh();

        // dispatchTouchEvent observes completed pane gestures, including those
        // intercepted by RecyclerView for scrolling or pull-to-refresh.

        // Listener wiring must run on the main thread (was a WrongThread
        // violation inside new Thread). Registration is cheap: dialog/menu
        // inflation stays inside the click callbacks.
        handler.post(() -> {
            TextView currentFolderView = findViewById(R.id.currentFolderPath);
            uiHelper.applyFolderPath(currentFolderView, TextUtils.isEmpty(homeDir1Path) ? Environment.getExternalStorageDirectory().getPath() : homeDir1Path);
            currentFolderView.setOnLongClickListener(v -> {
                Haptics.perform(v, Haptics.Event.LONG_PRESS);
                CopyUtil.copyToClipboard(this, UIHelper.fullTextOf((TextView) v));
                return true;
            });
            currentFolderView.setOnClickListener(v -> {
                File shown = lastPaneSelected == 1 ? pane1Folder : pane2Folder;
                if (shown instanceof RemoteFile || shown instanceof FTPFileWrapper) {
                    MpFeedback.show(this, getString(R.string.network_browse_hint), findViewById(R.id.bottomBar));
                    return;
                }
                AlertDialog.Builder builder = dialogUtil.getDialogBuilder();
                Context dialogCtx = builder.getContext();
                View textInputLayout = LayoutInflater.from(dialogCtx).inflate(R.layout.material_edittext, null);
                EditText input = textInputLayout.findViewById(R.id.m_et_edittext);
                // Wrap long paths across lines here without altering shared material_edittext.xml.
                input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                input.setHorizontallyScrolling(false);
                input.setMinLines(1);
                input.setMaxLines(6);
                AlertDialog[] dialogRef = new AlertDialog[1];
                input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
                input.setOnEditorActionListener((tv, actionId, event) -> {
                    boolean done = actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                            || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                                    && event.getAction() == KeyEvent.ACTION_DOWN);
                    if (done && dialogRef[0] != null) {
                        Button okBtn = dialogRef[0].getButton(DialogInterface.BUTTON_POSITIVE);
                        if (okBtn != null) okBtn.performClick();
                        return true;
                    }
                    return false;
                });
                String currentPathText = UIHelper.fullTextOf((TextView) v);
                input.setText(currentPathText);
                LinearLayout container = new LinearLayout(dialogCtx);
                container.setOrientation(LinearLayout.VERTICAL);
                container.addView(textInputLayout);
                boolean inZip = getCurrentPane() != null
                        && getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter a && a.isInZip;
                if (!inZip && currentPathText.startsWith("/")) {
                    android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(dialogCtx);
                    hsv.setHorizontalScrollBarEnabled(false);
                    hsv.setClipToPadding(false);
                    int padH = io.github.codehasan.colorpicker.extensions.Extensions.dp2px(dialogCtx, 20);
                    int padTop = io.github.codehasan.colorpicker.extensions.Extensions.dp2px(dialogCtx, 6);
                    int padBottom = io.github.codehasan.colorpicker.extensions.Extensions.dp2px(dialogCtx, 10);
                    hsv.setPadding(padH, padTop, padH, padBottom);
                    java.util.List<io.github.abdurazaaqmohammed.ui.common.views.PathBreadcrumbBar.Segment> segments =
                            new java.util.ArrayList<>();
                    String[] parts = currentPathText.split("/");
                    StringBuilder acc = new StringBuilder();
                    segments.add(new io.github.abdurazaaqmohammed.ui.common.views.PathBreadcrumbBar.Segment("/", "/"));
                    for (String part : parts) {
                        if (part.isEmpty()) continue;
                        acc.append('/').append(part);
                        segments.add(new io.github.abdurazaaqmohammed.ui.common.views.PathBreadcrumbBar.Segment(part, acc.toString()));
                    }
                    io.github.abdurazaaqmohammed.ui.common.views.PathBreadcrumbBar breadcrumbBar =
                            new io.github.abdurazaaqmohammed.ui.common.views.PathBreadcrumbBar(dialogCtx);
                    breadcrumbBar.setSegments(segments, segments.size() - 1,
                            segment -> navigatePathBreadcrumb(segment.fullPath(), input, dialogRef));
                    hsv.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                    hsv.addView(breadcrumbBar);
                    hsv.post(() -> hsv.fullScroll(View.FOCUS_RIGHT));
                    container.addView(hsv, 0);
                }
                AlertDialog ad = builder
                        .setTitle(R.string.path)
                        .setView(container)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setNeutralButton(android.R.string.paste, null) // Note: Need to set it after otherwise the dialog auto close
                        .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                            File inputPath = new File(input.getText().toString().replace("\r", "").replace("\n", "").trim());
                            boolean canOpen = inputPath.exists() && inputPath.isDirectory() || (!inputPath.exists() && inputPath.mkdirs());
                            if (!canOpen) {
                                try {
                                    String abs = inputPath.getAbsolutePath();
                                    if (PrivilegeManager.Files.exists(this, abs) && PrivilegeManager.Files.isDirectory(this, abs)) {
                                        canOpen = true;
                                    }
                                } catch (Exception ignored) {
                                }
                            }
                            if (canOpen) {
                                boolean isPane1 = lastPaneSelected == 1;
                                loadFolderInPane(inputPath, isPane1);
                            } else {
                                MpFeedback.show(MainActivity.this, getString(R.string.navigate_create_failed, inputPath), findViewById(R.id.bottomBar));
                            }
                        }).create();
                dialogRef[0] = ad;
                KeyboardUtil.focusOnShow(ad, input, true);
                dialogUtil.styleAlertDialog(ad);
                Button pasteBtn = ad.getButton(DialogInterface.BUTTON_NEUTRAL);
                if (pasteBtn != null) {
                    pasteBtn.setOnClickListener(v2 -> {
                        int selectionStart = input.getSelectionStart();
                        int selectionEnd = input.getSelectionEnd();
                        if (selectionStart != selectionEnd) {
                            input.getText().delete(selectionStart, selectionEnd);
                        }
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        CharSequence text = cm == null ? null : cm.getText();
                        if (TextUtils.isEmpty(text)) MpFeedback.show(this, rss.getString(R.string.nothing_found_to_paste), findViewById(R.id.bottomBar));
                        else input.getText().insert(selectionStart, text);
                    });
                }
            });
            View addButton = findViewById(R.id.addButton);
            bindBottomLongPress(addButton, BottomBarButtonId.ADD);
            if (addButton != null) addButton.setOnClickListener(v -> {
                if (getCurrentPane().getAdapter() instanceof FtpFilesArrayAdapter) {
                    MpFeedback.show(this, getString(R.string.network_ftp_create_unsupported), findViewById(R.id.bottomBar));
                    return;
                }
                if (multiSelect.isActive()) {
                    multiSelect.exitAll();
                    return;
                } else if(getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter adapter && adapter.isInZip) {
                    adapter.setMultiSelectMode(true);
                    return;
                }
                View textInputLayout = LayoutInflater.from(this).inflate(R.layout.enter_name, null);
                EditText input = textInputLayout.findViewById(R.id.m_et_edittext);
                AlertDialog ad = dialogUtil.getDialogBuilder()
                        .setTitle(getString(R.string.create))
                        .setView(textInputLayout)
                        .setNegativeButton(rss.getString(R.string.folder), (dialog, which) -> {
                            boolean isPane1 = lastPaneSelected == 1;
                             File ogFolder = isPane1 ? pane1Folder : pane2Folder;
                             String rawInput = input.getText().toString().trim();
                             if (ogFolder instanceof RemoteFile remote) {
                                 network.create(remote, rawInput.isEmpty() ? "Folder" : rawInput, true, isPane1);
                                 return;
                             }
                             if (getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter zipAdapter && zipAdapter.isInZip) {
                                 zipAdapter.getFileOperations().createArchiveEntry(
                                         rawInput.isEmpty() ? "Folder" : rawInput, true);
                                 return;
                             }
                             String name = resolveNewEntryName(ogFolder, rawInput, true);
                            boolean success;
                            if (SafFs.isSaf(ogFolder)) {
                                success = SafFs.createDirectory((SafFile) ogFolder, name);
                            } else {
                                createLocalEntry(ogFolder, name, true, isPane1);
                                return;
                            }
                            if (success) {
                                highlightAndFocusItem(isPane1, name);
                            }
                        })
                        .setNeutralButton(android.R.string.paste, null) // Note: Need to set it after otherwise the dialog auto close
                        .setPositiveButton(rss.getString(R.string.file), (dialog, which) -> {
                            boolean isPane1 = lastPaneSelected == 1;
                             File ogFolder = isPane1 ? pane1Folder : pane2Folder;
                             String rawInput = input.getText().toString().trim();
                             if (ogFolder instanceof RemoteFile remote) {
                                 network.create(remote, rawInput.isEmpty() ? "File" : rawInput, false, isPane1);
                                 return;
                             }
                             if (getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter zipAdapter && zipAdapter.isInZip) {
                                 zipAdapter.getFileOperations().createArchiveEntry(
                                         rawInput.isEmpty() ? "File" : rawInput, false);
                                 return;
                             }
                             String name = resolveNewEntryName(ogFolder, rawInput, false);
                            boolean success;
                            if (SafFs.isSaf(ogFolder)) {
                                success = SafFs.createFile((SafFile) ogFolder, name, null);
                            } else {
                                createLocalEntry(ogFolder, name, false, isPane1);
                                return;
                            }
                            if (success) {
                                highlightAndFocusItem(isPane1, name);
                            }
                        }).create();
                KeyboardUtil.focusOnShow(ad, input, false);
                dialogUtil.styleAlertDialog(ad);
                Button pasteBtn = ad.getButton(AlertDialog.BUTTON_NEUTRAL);
                if (pasteBtn != null) {
                    pasteBtn.setOnClickListener(v2 -> {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        CharSequence text = cm == null ? null : cm.getText();
                        if (TextUtils.isEmpty(text)) {
                            MpFeedback.show(MainActivity.this, rss.getString(R.string.nothing_found_to_paste), findViewById(R.id.bottomBar)); return;
                        }
                        int selectionStart = input.getSelectionStart();
                        int selectionEnd = input.getSelectionEnd();
                        if (selectionStart != selectionEnd) {
                            input.getText().delete(selectionStart, selectionEnd);
                            input.getText().insert(selectionStart, text);
                        } else if(selectionEnd == -1) { // Empty
                            input.setText(text);
                        }
                    });
                }
            });

            View syncPaneButton = findViewById(R.id.syncPaneButton);
            bindBottomLongPress(syncPaneButton, BottomBarButtonId.SYNC);
            if (syncPaneButton != null) syncPaneButton.setOnClickListener(v -> {
                RecyclerView.Adapter a = getCurrentPane().getAdapter();
                final boolean destPane1 = lastPaneSelected != 1;
                if (a instanceof RemoteFilesArrayAdapter remote) {
                    loadFolderInPane(remote.folder, destPane1, true);
                    return;
                }
                if (a instanceof MainFilesArrayAdapter mainFilesArrayAdapter) {
                    boolean srcPane1 = lastPaneSelected == 1;
                    int[] saved = capturePaneScroll(srcPane1);
                    boolean wasZip = mainFilesArrayAdapter.isInZip;
                    File srcZip = srcPane1 ? pane1Folder : pane2Folder;
                    File target = wasZip && srcZip != null ? srcZip.getParentFile() : srcZip;
                    String archiveName = wasZip && srcZip != null ? srcZip.getName() : null;
                    if (wasZip && srcZip != null && isStagedArchive(srcZip)) {
                        File outer = outermostArchive(srcZip);
                        if (outer != null && outer.getParentFile() != null) {
                            target = outer.getParentFile();
                            archiveName = outer.getName();
                        }
                    }
                    if (target == null) target = srcZip;
                    final File finalTarget = target;
                    if (finalTarget == null) return;
                    final String finalArchiveName = archiveName;
                    final File destZip = ArchiveUtil.isSupportedArchive(finalTarget.getName()) && !finalTarget.isDirectory()
                            ? finalTarget : null;
                    guardPaneArchiveExit(destPane1, destZip, () -> loadFolderInPaneAsyncUnchecked(finalTarget, destPane1, true, () -> {
                        restorePaneScroll(destPane1, saved);
                        if (finalArchiveName != null) flashPaneItem(destPane1, finalArchiveName);
                    }));
                }
            });

            View moreOptionsMenu = findViewById(R.id.moreOptionsMenu);
            moreOptionsMenu.setOnLongClickListener(this::showMsgOnLongPress);
            moreOptionsMenu.setOnClickListener(v -> toggleRightMenuDrawer());
            setupPluginToolbarButton();

            View upButton = findViewById(R.id.upButton);
            bindBottomLongPress(upButton, BottomBarButtonId.UP);
            if (upButton != null) upButton.setOnClickListener(v -> {
                boolean isPane1 = lastPaneSelected == 1;
                RecyclerView.Adapter a = getCurrentPane().getAdapter();
                if ((a instanceof MainFilesArrayAdapter adapter)) {
                    adapter.goUp();
                } else if (a instanceof RemoteFilesArrayAdapter remote) {
                    remote.goUp();
                } else {
                    ftp.ftpParent(isPane1);
                }
            });
        });

        final String locate = getIntent() == null ? null : getIntent().getStringExtra("locatePath");
        final Bundle startupState = savedInstanceState;
        final File startHome1 = homeDir1;
        final File startHome2 = homeDir2;
        handler.post(() -> {
            try {
                // Filter bar is created lazily on first use (menu/back press);
                // it ships GONE so building it eagerly only delayed first frame.
                setupNavigationButtons();
                refreshSidebarAsync(getSidebarSectionOrder());
                // Main UI is attached: fire the once-per-process launch event
                // (guard lives in PluginEvents) and evaluate the toolbar hook.
                try {
                    PluginEvents.appLaunched(getApplicationContext());
                } catch (Exception ignored) {
                }
                refreshPluginToolbarButton();
                boolean deferredEnabled = uiPrefs().deferredArchiveSave();
                if (deferredEnabled) {
                    ArchiveStagingStore.init(getCacheDir());
                    List<ArchiveStagingSession> restoredSessions = ArchiveStagingStore.restoreFromDisk(getCacheDir());
                    for (ArchiveStagingSession s : restoredSessions) {
                        if (s.outerArchivePath() != null && s.outerEntryPath() != null) {
                            noteArchiveParent(s.archiveFile(), new File(s.outerArchivePath()), s.outerEntryPath());
                        }
                    }
                }
                boolean restored = false;
                if (TextUtils.isEmpty(locate) && startupState != null
                        && (startupState.containsKey("pane1_path") || startupState.containsKey("pane2_path"))) {
                    restored = restorePanesFromSavedState(startupState);
                    if (restored && deferredEnabled) updateArchiveSaveButtons();
                }
                if (!restored) {
                    boolean locateMode = !TextUtils.isEmpty(locate);
                    ArchiveStagingStore.OpenPanesState dirtyPanes = deferredEnabled
                            ? ArchiveStagingStore.readOpenPanes(getCacheDir()) : null;
                    boolean restoreDirtyP1 = !locateMode && dirtyPanes != null && dirtyPanes.pane1Archive() != null
                            && ArchiveStagingStore.hasPendingChanges(dirtyPanes.pane1Archive());
                    boolean restoreDirtyP2 = dirtyPanes != null && dirtyPanes.pane2Archive() != null
                            && ArchiveStagingStore.hasPendingChanges(dirtyPanes.pane2Archive());
                    // Real listing off the main thread. Startup-folder
                    // resolution can hit the elevated backend (shell), so it
                    // runs on the worker too, then binds back on the main thread.
                    listingExecutor.execute(() -> {
                        File target1 = null;
                        File target2 = null;
                        try {
                            if (!locateMode && !restoreDirtyP1) target1 = resolveStartupFolder(true, startHome1);
                        } catch (Exception ignored) {
                        }
                        try {
                            if (!restoreDirtyP2) target2 = resolveStartupFolder(false, startHome2);
                        } catch (Exception ignored) {
                        }
                        if (target1 == null) target1 = startHome1;
                        if (target2 == null) target2 = startHome2;
                        final File f1 = target1;
                        final File f2 = target2;
                        handler.post(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            try {
                                if (restoreDirtyP1) {
                                    loadZipFolderInPaneUnchecked(
                                            dirtyPanes.pane1Archive(),
                                            dirtyPanes.pane1ZipPath() == null ? "" : dirtyPanes.pane1ZipPath(),
                                            true,
                                            true,
                                            this::updateArchiveSaveButtons);
                                } else if (!locateMode) {
                                    loadFolderInPaneAsyncUnchecked(f1, true, true, null);
                                }
                                // Locate mode: onResume loads the located folder
                                // into pane 1. This block runs after onResume,
                                // so loading home here would clobber the
                                // located folder — leave pane 1 alone.
                                if (restoreDirtyP2) {
                                    loadZipFolderInPaneUnchecked(
                                            dirtyPanes.pane2Archive(),
                                            dirtyPanes.pane2ZipPath() == null ? "" : dirtyPanes.pane2ZipPath(),
                                            false,
                                            true,
                                            this::updateArchiveSaveButtons);
                                } else {
                                    loadFolderInPaneAsyncUnchecked(f2, false, true, null);
                                }
                                if (restoreDirtyP1 || restoreDirtyP2) {
                                    setCurrentPane(dirtyPanes.activePane());
                                    File noticeZip = restoreDirtyP1 && (dirtyPanes.activePane() == 1 || !restoreDirtyP2)
                                            ? dirtyPanes.pane1Archive()
                                            : dirtyPanes.pane2Archive();
                                    int pending = ArchiveStagingStore.pendingCount(noticeZip);
                                    if (noticeZip != null && pending > 0) {
                                        MpFeedback.show(this, getString(
                                                R.string.archive_restored_session, pending, noticeZip.getName()),
                                                findViewById(R.id.bottomBar));
                                    }
                                }
                            } catch (Exception ignored) {
                            }
                        });
                    });
                }
            } catch (Exception ignored) {
            }
            // Sidebar preload: its data fills shortly after first paint so
            // the drawer is already populated on first open. Cheap metadata
            // on the main thread, heavy I/O on a worker; never blocking paint.
            runWhenIdle(() -> {
                try {
                    bookmarksUI.ensureBookmarkMeta();
                } catch (Exception ignored) {
                }
                try {
                    sidebar.ensureSidebarData();
                } catch (Exception ignored) {
                }
            }, 800);
            // Deferred until first paint: backend warm-ups, root probe and the
            // update check must never block the cold-start critical path.
            runWhenIdle(() -> {
                AppExecutors.io().execute(() -> {
                    try {
                        io.github.abdurazaaqmohammed.privilege.internal.StartupPrivileges.warmShell(MainActivity.this);
                    } catch (Exception ignored) {
                    }
                });
                AppExecutors.io().execute(() -> {
                    try {
                        PrivilegeManager.Files.warmUp(MainActivity.this);
                    } catch (Exception ignored) {
                    }
                });
                AppExecutors.io().execute(() -> {
                    try {
                        io.github.abdurazaaqmohammed.privilege.internal.StartupPrivileges.apply(MainActivity.this, handler,
                                () -> refreshSidebarAsync(getSidebarSectionOrder()));
                    } catch (Exception ignored) {
                    }
                });
                AppExecutors.io().execute(() -> {
                    try {
                        int purged = RecycleBin.purgeExpired(MainActivity.this);
                        if (purged > 0) AppExecutors.runOnUiIfAlive(MainActivity.this, () ->
                                MpFeedback.show(MainActivity.this,
                                        rss.getString(R.string.recycle_bin_purged_x, purged),
                                        findViewById(R.id.bottomBar)));
                    } catch (Exception ignored) {
                    }
                });
            });
            if ((checkForUpdates = settings.getBoolean("checkForUpdates", true))) {
                runWhenIdle(() -> {
                    try {
                        UpdateUtil.checkForUpdates(false, MainActivity.this);
                        } catch (Exception ignored) {
                    }
                }, 2500);
            }
        });
    }

    private File resolveStartupFolder(boolean pane1, File home) {
        try {
            String startupMode = uiPrefs().startupMode(pane1);
            String saved = UiPortsPrefs.appSettingsPrefs()
                    .getString(pane1 ? "last_path_1" : "last_path_2", null);
            boolean savedUsable = io.github.abdurazaaqmohammed.domain.main.StartupFolderRules.MODE_LAST
                    .equals(startupMode) && !TextUtils.isEmpty(saved)
                    && (new File(saved).isDirectory() || PrivilegeManager.Files.exists(this, saved));
            String chosen = StartupFolderRules.defaultInstance
                    .resolveStartupPath(startupMode, saved, savedUsable,
                            home != null ? home.getAbsolutePath() : null);
            return chosen != null ? new File(chosen) : home;
        } catch (Exception ignored) {
        }
        return home;
    }

    /**
     * Restores both panes after a configuration recreation (rotation, multi-window,
     * night-mode change). Returns true when at least one pane was restored, so the
     * caller can skip the default startup-folder load that would drop the user
     * back at the home directory and cancel in-progress dialogs.
     */
    private boolean restorePanesFromSavedState(Bundle saved) {
        boolean ok = false;
        try {
            int last = saved.getInt("last_pane", lastPaneSelected);
            if (StartupRestoreRules.defaultInstance.isValidLastPane(last)) lastPaneSelected = last;
        } catch (Exception ignored) {
        }
        try {
            String p1 = saved.getString("pane1_path", null);
            if (!TextUtils.isEmpty(p1)) {
                File f1 = new File(p1);
                if (saved.getBoolean("pane1_in_zip", false)) {
                    String zp = saved.getString("pane1_zip_path", "");
                    if (f1.isFile()) {
                        loadZipFolderInPane(f1, zp == null ? "" : zp, true, false);
                        ok = true;
                    } else loadFolderInPane(resolveStartupFolder(true, homeDir1), true, false);
                } else if (f1.isDirectory() || f1.getAbsolutePath().equals("/") || PrivilegeManager.Files.exists(this, p1)) {
                    loadFolderInPane(f1, true, false);
                    ok = true;
                } else loadFolderInPane(resolveStartupFolder(true, homeDir1), true, false);
            } else {
                initialPane1Loaded = true;
            }
        } catch (Exception ignored) {
            initialPane1Loaded = true;
        }
        try {
            String p2 = saved.getString("pane2_path", null);
            if (!TextUtils.isEmpty(p2)) {
                File f2 = new File(p2);
                if (saved.getBoolean("pane2_in_zip", false)) {
                    String zp = saved.getString("pane2_zip_path", "");
                    if (f2.isFile()) {
                        loadZipFolderInPane(f2, zp == null ? "" : zp, false, false);
                        ok = true;
                    } else loadFolderInPane(resolveStartupFolder(false, homeDir2), false, false);
                } else if (f2.isDirectory() || f2.getAbsolutePath().equals("/") || PrivilegeManager.Files.exists(this, p2)) {
                    loadFolderInPane(f2, false, false);
                    ok = true;
                } else loadFolderInPane(resolveStartupFolder(false, homeDir2), false, false);
            } else {
                initialPane2Loaded = true;
            }
        } catch (Exception ignored) {
            initialPane2Loaded = true;
        }
        try {
            setCurrentPane(lastPaneSelected);
        } catch (Exception ignored) {
        }
        if (!ok) {
            initialPane1Loaded = false;
            initialPane2Loaded = false;
        }
        return ok;
    }

    void setupNavigationButtons() {
        View backButton = findViewById(R.id.backButton);
        View forwardButton = findViewById(R.id.forwardButton);
        if (backButton != null) {
            bindBottomLongPress(backButton, BottomBarButtonId.BACK);
            backButton.setOnClickListener(v -> navigateBack(lastPaneSelected == 1));
        }
        if (forwardButton != null) {
            bindBottomLongPress(forwardButton, BottomBarButtonId.FORWARD);
            forwardButton.setOnClickListener(v -> navigateForward(lastPaneSelected == 1));
        }
        buildPane1Button = findViewById(R.id.buildPane1);
        buildPane2Button = findViewById(R.id.buildPane2);
        if (buildPane1Button != null) buildPane1Button.setOnClickListener(v -> onBuildButtonClicked(true));
        if (buildPane2Button != null) buildPane2Button.setOnClickListener(v -> onBuildButtonClicked(false));
        ensureArchiveSaveButtonViews();
        updateNavigationButtons();
    }

    String resolveNewEntryName(File parent, String inputStr, boolean isFolder) {
        String baseName = inputStr != null ? inputStr.trim() : "";
        String ext = "";
        if (baseName.isEmpty()) {
            baseName = isFolder ? "Folder" : "File";
        } else if (!isFolder) {
            int dot = baseName.lastIndexOf('.');
            if (dot > 0) {
                ext = baseName.substring(dot);
                baseName = baseName.substring(0, dot);
            }
        }
        File candidate = new File(parent, baseName + ext);
        if (!candidate.exists()) {
            return baseName + ext;
        }
        int counter = 1;
        while (true) {
            String candidateName = baseName + " " + counter + ext;
            if (!new File(parent, candidateName).exists()) {
                return candidateName;
            }
            counter++;
        }
    }

    public void openRightMenuDrawer() {
        if (drawerLayout == null) return;
        pendingBackgroundDrawerClose &= ~GravityCompat.END;
        // Open first, build after: drawer animation must not wait on view building.
        drawerLayout.openDrawer(GravityCompat.END);
        isRightDrawerOpen = true;
        startBatteryMonitor();
        refreshRightMenuDrawer();
    }

    private static boolean isDescendantOf(View view, View ancestor) {
        if (view == null || ancestor == null) return false;
        if (view == ancestor) return true;
        android.view.ViewParent parent = view.getParent();
        while (parent instanceof View p) {
            if (p == ancestor) return true;
            parent = p.getParent();
        }
        return false;
    }

    /**
     * Installs responsive horizontal (drawers) and vertical (bookmarks) swipe detection across the
     * bottom bar, its scroll wrapper (via {@link BottomBarGestureScrollView}), and the optional
     * second overflow row without blocking scrolling when extra buttons overflow the viewport.
     */
    void setupBottomBarGestures() {
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        final float density = getResources().getDisplayMetrics().density;
        final float horizontalThreshold = 22f * density;
        final float flingThreshold = 14f * density;
        final float verticalThreshold = 40f * density;
        final float[] downRaw = new float[2];
        final float[] scrollOriginRaw = new float[2];
        final boolean[] swipeTriggered = new boolean[1];

        final java.util.function.Consumer<Boolean> triggerDrawerSwipe = openRight -> {
            swipeTriggered[0] = true;
            if (openRight) {
                openRightMenuDrawer();
            } else {
                openSidebarDrawer();
            }
        };

        final java.util.function.Predicate<MotionEvent> tryTriggerSwipe = event -> {
            if (swipeTriggered[0]) return true;
            float rawDxFromOrigin = event.getRawX() - scrollOriginRaw[0];
            float rawDyFromDown = downRaw[1] - event.getRawY();
            if (BottomBarGestureRules.defaultInstance.isHorizontalDominant(rawDxFromOrigin, rawDyFromDown)) {
                int scrollDir = BottomBarGestureRules.defaultInstance.horizontalScrollDirection(rawDxFromOrigin);
                if (bottomBarCanScrollHorizontally(scrollDir)) {
                    // Anchor edge-swipe measurement at the moment scrolling hits its bound.
                    scrollOriginRaw[0] = event.getRawX();
                    return false;
                }
                if (BottomBarGestureRules.defaultInstance.meetsHorizontalThreshold(rawDxFromOrigin, horizontalThreshold)) {
                    boolean isRtl = getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                    triggerDrawerSwipe.accept(isRtl ? (rawDxFromOrigin > 0) : (rawDxFromOrigin < 0));
                    return true;
                }
            } else if (rawDyFromDown >= verticalThreshold
                    && rawDyFromDown > Math.abs(event.getRawX() - downRaw[0])) {
                swipeTriggered[0] = true;
                openBookmarksDrawer();
                return true;
            }
            return false;
        };

        bottomBarGestureDetector = new GestureDetectorCompat(this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(@NonNull MotionEvent e) {
                        return true;
                    }

                    @Override
                    public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2,
                                           float velocityX, float velocityY) {
                        if (swipeTriggered[0] || e1 == null) return false;
                        float dx = e2.getRawX() - scrollOriginRaw[0];
                        float dy = downRaw[1] - e2.getRawY();
                        if (Math.abs(dx) > Math.abs(dy)) {
                            int scrollDir = dx < 0 ? 1 : -1;
                            if (bottomBarCanScrollHorizontally(scrollDir)) return false;
                            if (Math.abs(dx) >= flingThreshold && Math.abs(velocityX) > 150) {
                                boolean isRtl = getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                                triggerDrawerSwipe.accept(isRtl ? (dx > 0) : (dx < 0));
                                return true;
                            }
                        } else if (dy >= verticalThreshold && velocityY < -150) {
                            swipeTriggered[0] = true;
                            openBookmarksDrawer();
                            return true;
                        }
                        return false;
                    }
                });

        final java.util.function.Predicate<MotionEvent> observeSwipeEvent = event -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downRaw[0] = event.getRawX();
                downRaw[1] = event.getRawY();
                scrollOriginRaw[0] = downRaw[0];
                scrollOriginRaw[1] = downRaw[1];
                swipeTriggered[0] = false;
            } else if (action == MotionEvent.ACTION_MOVE) {
                tryTriggerSwipe.test(event);
            }
            bottomBarGestureDetector.onTouchEvent(event);
            return swipeTriggered[0];
        };

        BottomBarGestureScrollView bottomBarScroll = findViewById(R.id.bottomBarScroll);
        if (bottomBarScroll != null) {
            bottomBarScroll.setGestureObserver(observeSwipeEvent::test);
        }

        bottomBarTouchListener = (v, event) -> {
            int action = event.getActionMasked();
            int vid = v.getId();
            boolean isButton = vid != R.id.bottomBar
                    && vid != R.id.bottomBarScroll
                    && vid != R.id.bottomBarExtraRow
                    && vid != R.id.bottomBarContainer;
            boolean insideScroll = isDescendantOf(v, bottomBarScroll);
            if (!insideScroll) {
                observeSwipeEvent.test(event);
            }
            if (action == MotionEvent.ACTION_MOVE) {
                float dx = event.getRawX() - downRaw[0];
                float dy = downRaw[1] - event.getRawY();
                if (isButton && dx * dx + dy * dy > touchSlop * touchSlop) {
                    v.cancelLongPress();
                    v.setPressed(false);
                }
                if (swipeTriggered[0] && isButton) {
                    v.cancelLongPress();
                    v.setPressed(false);
                    return true;
                }
            }
            if (swipeTriggered[0]
                    && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
                    && isButton) {
                v.cancelLongPress();
                v.setPressed(false);
                return action == MotionEvent.ACTION_UP;
            }
            return vid == R.id.bottomBar || vid == R.id.bottomBarExtraRow || vid == R.id.bottomBarContainer;
        };
    }

    void toggleRightMenuDrawer() {
        if (drawerLayout == null) return;
        if (drawerLayout.isDrawerOpen(GravityCompat.END)) {
            drawerLayout.closeDrawer(GravityCompat.END);
            isRightDrawerOpen = false;
            stopBatteryMonitor();
        } else {
            openRightMenuDrawer();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_MENU) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                toggleRightMenuDrawer();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        boolean drawersClosed = !isBookmarksDrawerOpen && drawerLayout != null
                && !drawerLayout.isDrawerVisible(GravityCompat.START)
                && !drawerLayout.isDrawerVisible(GravityCompat.END);
        if (action == MotionEvent.ACTION_DOWN) {
            touchedPane = 0;
            paneSelectedOnGesture = false;
            if (drawersClosed) {
                Rect bounds = new Rect();
                for (int pane = 1; pane <= 2; pane++) {
                    View list = findViewById(pane == 1 ? R.id.listViewPane1 : R.id.listViewPane2);
                    if (list != null && list.getGlobalVisibleRect(bounds)
                            && bounds.contains((int) ev.getX(), (int) ev.getY())) {
                        touchedPane = pane;
                        paneTouchDownX = ev.getRawX();
                        paneTouchDownY = ev.getRawY();
                        int edgeGuardPx = TouchDispatchRules.defaultInstance.edgeGuardPx(getResources().getDisplayMetrics().density);
                        int screenWidth = getResources().getDisplayMetrics().widthPixels;
                        if (TouchDispatchRules.defaultInstance.isInteriorX(paneTouchDownX, edgeGuardPx, screenWidth)) {
                            // Switch immediately on interior touches; leave edge bezel for back/drawer swipes.
                            if (TouchDispatchRules.defaultInstance.shouldSwitchPane(lastPaneSelected, pane)) setCurrentPane(pane);
                            onPaneTouched(pane);
                            paneSelectedOnGesture = true;
                        }
                        break;
                    }
                }
            }
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (TouchDispatchRules.defaultInstance.canCommitOnMove(touchedPane, paneSelectedOnGesture, drawersClosed)) {
                int touchSlop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
                float dx = Math.abs(ev.getRawX() - paneTouchDownX);
                float dy = Math.abs(ev.getRawY() - paneTouchDownY);
                if (TouchDispatchRules.defaultInstance.isVerticalSwipe(dx, dy, touchSlop)) {
                    int pane = touchedPane;
                    if (TouchDispatchRules.defaultInstance.shouldSwitchPane(lastPaneSelected, pane)) setCurrentPane(pane);
                    onPaneTouched(pane);
                    paneSelectedOnGesture = true;
                }
            }
        } else if (TouchDispatchRules.defaultInstance.isResetAction(action)) {
            touchedPane = 0;
            paneSelectedOnGesture = false;
        }
        if (isBookmarksDrawerOpen && ev.getAction() == MotionEvent.ACTION_DOWN) {
            View drawer = findViewById(R.id.bookmarks_drawer);
            if (drawer != null && drawer.getVisibility() == View.VISIBLE) {
                Rect outRect = new Rect();
                drawer.getGlobalVisibleRect(outRect);
                if (!outRect.contains((int) ev.getRawX(), (int) ev.getRawY())) {
                    closeBookmarksDrawer();
                    return true;
                }
            }
        }
        boolean handled = super.dispatchTouchEvent(ev);
        if (action == MotionEvent.ACTION_UP) {
            int pane = touchedPane;
            boolean alreadySelected = paneSelectedOnGesture;
            touchedPane = 0;
            paneSelectedOnGesture = false;
            if (TouchDispatchRules.defaultInstance.commitsPaneOnUp(pane, alreadySelected)) {
                if (TouchDispatchRules.defaultInstance.shouldSwitchPane(lastPaneSelected, pane)) setCurrentPane(pane);
                onPaneTouched(pane);
            }
        }
        return handled;
    }

    public boolean superDispatchKeyEvent(KeyEvent event) { return super.dispatchKeyEvent(event); }
    public boolean superDispatchTouchEvent(MotionEvent ev) { return super.dispatchTouchEvent(ev); }

    @Override
    public void onBackPressed() {
        // Launched on top of another screen (e.g. App Manager locating a package):
        // pop this instance normally so the caller underneath becomes visible.
        // Skips the file-list go-up / double-press-to-exit handling below.
        if (getIntent() != null && getIntent().getBooleanExtra("back_pops_to_caller", false)) {
            super.onBackPressed();
            return;
        }
        // Same-pane paste mode ends on back before any navigation happens.
        if (samePanePaste.onBackPressed()) {
            updateBuildButtons();
            return;
        }
        RecyclerView.Adapter a = getCurrentPane().getAdapter();
        boolean isMainFiles = a instanceof MainFilesArrayAdapter;
        MainFilesArrayAdapter mainAdapter = isMainFiles ? (MainFilesArrayAdapter) a : null;
        ViewGroup topBar = findViewById(R.id.topBar);
        TextInputLayout filterBox = sortFilter.filterBarIfCreated();
        EditText filterBar = filterBox == null ? null : filterBox.getEditText();
        BackExitRules.BackAction backAction = BackExitRules.defaultInstance.decide(
                drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.END),
                isSidebarDrawerOpen, isBookmarksDrawerOpen,
                filterBox != null && filterBox.getVisibility() == View.VISIBLE,
                isMainFiles, mainAdapter != null && mainAdapter.isMultiSelectMode(),
                mainAdapter != null && mainAdapter.isSearchResultsMode(), backExitsShare,
                UiPortsPrefs.appSettingsPrefs().backNavigatesFolders(),
                a instanceof RemoteFilesArrayAdapter);
        switch (backAction) {
            case CLOSE_END_DRAWER -> drawerLayout.closeDrawer(GravityCompat.END);
            case CLOSE_SIDEBAR_DRAWER -> closeSidebarDrawer();
            case CLOSE_BOOKMARKS_DRAWER -> closeBookmarksDrawer();
            case HIDE_FILTER_BAR -> {
                topBar.getChildAt(1).setVisibility(View.VISIBLE);
                filterBox.setVisibility(View.GONE);
                if (filterBar != null) filterBar.setText("");
            }
            case CLEAR_MULTI_SELECT -> mainAdapter.clearSelection();
            case CLEAR_SEARCH_RESULTS -> clearSearchResults(mainAdapter.pane1);
            case EXIT_SHARE_SESSION -> exitShareSession();
            case NAVIGATE_GO_UP -> {
                if (!mainAdapter.goUpOnBack()) handleBackToExit();
            }
            case GO_HOME_OR_EXIT -> handleBackToExit();
            case GO_UP_REMOTE -> ((RemoteFilesArrayAdapter) a).goUp();
            case GO_UP_FTP -> ftp.ftpParent(lastPaneSelected == 1);
        }
    }

    void superOnBackPressed() { super.onBackPressed(); }

    private void exitShareSession() {
        if (ArchiveStagingStore.hasAnyDirtySession()) {
            guardAppExit(this::exitShareSession);
            return;
        }
        backExitsShare = false;
        try {
            if (getIntent() != null) getIntent().removeExtra(EXTRA_BACK_EXITS_SHARE);
        } catch (Exception ignored) {
        }
        // finish() pops MainActivity cleanly off the caller's task (e.g. Telegram/exteraGram
        // can host SharedEntryActivity + MainActivity inside its own task, where
        // moveTaskToBack(true) sent Telegram itself behind the launcher) and returns to the
        // previous app cleanly when running as its own task root. Never use finishAffinity().
        finish();
    }

    private void handleBackToExit() {
        ExitConfirmRules.ExitDecision exitDecision = ExitConfirmRules.defaultInstance.decide(
                ArchiveStagingStore.hasAnyDirtySession(), isBackPressedToExit);
        switch (exitDecision) {
            case GUARD_DIRTY_EXIT -> guardAppExit(() -> {
                isBackPressedToExit = false;
                handler.removeCallbacks(resetExitPrompt);
                finishAffinity();
            });
            case CONFIRM_EXIT_NOW -> {
                handler.removeCallbacks(resetExitPrompt);
                finishAffinity();
            }
            case ARM_EXIT_PROMPT -> {
                isBackPressedToExit = true;
                MpFeedback.show(this, rss.getString(R.string.press_back_again_to_exit), findViewById(R.id.bottomBar));
                handler.postDelayed(resetExitPrompt, ExitConfirmRules.PROMPT_WINDOW_MS);
            }
        }
    }

    public boolean navigateBack(boolean pane1) {
        return navigation.navigateBack(pane1);
    }

    public void navigateForward(boolean pane1) {
        navigation.navigateForward(pane1);
    }

    public void clearSearchResults(boolean pane1) {
        File dir = fileSearch.getLastSearchStartDir();
        if (dir == null) dir = paneFolder(pane1);
        loadFolderInPaneAsync(dir, pane1);
    }

    void updateNavigationButtons() {
        navigation.refreshButtons();
        updateBuildButtons();
    }

    void pushNavigationHistory(boolean pane1, NavigationHistoryEntry entry) {
        navigation.push(pane1, entry);
    }

    public void recordOpenedFileHistory(boolean pane1, File file) {
        if (file == null || file.isDirectory()) return;
        navigation.push(pane1, NavigationHistoryEntry.openedFile(file));
    }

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

    @Override
    public void openFile(File file, boolean pane1) {
        // Restored history entries can hold a plain File with a saf: path.
        // Wrap it so exists() and byte access go to the provider.
        file = file == null ? null : SafFs.wrap(file);
        if (file == null || !file.exists()) {
            MpFeedback.show(this, getString(R.string.invalid_file_path), findViewById(R.id.bottomBar));
            return;
        }
        RecyclerView rv = paneView(pane1);
        if (rv != null && rv.getAdapter() instanceof MainFilesArrayAdapter adapter) {
            adapter.getFileOpener().handleFileClick(file, file.getName());
        }
    }

    @Override
    public void applyNavButtons(boolean canGoBack, boolean canGoForward) {
        lastCanGoBack = canGoBack;
        lastCanGoForward = canGoForward;
        applyBottomButtonEnabled(R.id.backButton, canGoBack, BottomBarButtonId.BACK);
        applyBottomButtonEnabled(R.id.forwardButton, canGoForward, BottomBarButtonId.FORWARD);
        applyBottomButtonEnabled(R.id.addButton,
                !(getCurrentPane().getAdapter() instanceof FtpFilesArrayAdapter),
                BottomBarButtonId.ADD);
    }

    @Override
    public void showHistory(List<NavigationHistoryEntry> history) {
        try {
            if (historyAdapter != null) {
                historyAdapter.setData(history);
            }
        } catch (Exception ignored) {
        }
    }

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

    public void loadFolderInPane(File folder, boolean pane1, boolean addToHistory) {
        File destZip = (folder != null
                && !(folder instanceof RemoteFile)
                && !(folder instanceof FTPFileWrapper)
                && !SafFs.isSaf(folder)
                && ArchiveUtil.isSupportedArchive(folder.getName())
                && !folder.isDirectory()) ? folder : null;
        guardPaneArchiveExit(pane1, destZip, () -> loadFolderInPaneUnchecked(folder, pane1, addToHistory));
    }

    private void loadFolderInPaneUnchecked(File folder, boolean pane1, boolean addToHistory) {
        invalidatePaneLoad(pane1);
        if (folder instanceof RemoteFile remote) {
            loadRemoteFolderUnchecked(remote, pane1, addToHistory);
            return;
        }
        if (folder instanceof FTPFileWrapper) {
            ftp.loadFtpFolderInPane((FTPFileWrapper) folder, pane1, addToHistory);
            return;
        }
        // A provider-backed location (a granted SAF tree): same pane, same
        // breadcrumb, different listing source.
        if (SafFs.isSaf(folder)) {
            loadSafFolderInPaneUnchecked(SafFs.wrap(folder), pane1, addToHistory);
            return;
        }
        if (ArchiveUtil.isSupportedArchive(folder.getName()) && !folder.isDirectory()) {
            loadZipFolderInPaneUnchecked(folder, "", pane1, addToHistory, null);
            return;
        }
        String folderPath = folder.getAbsolutePath();
        if ("/".equals(folderPath) || PathGuards.isRootOnlyPath(folderPath)
                || !folder.canRead() || PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(folder)
                || !isDirectLocalPath(folder, folderPath)) {
            loadFolderInPaneAsyncUnchecked(folder, pane1, addToHistory, null);
            return;
        }
        saveCurrentPaneScroll(pane1);
        String targetKey = folder == null ? null : "file:" + folder.getAbsolutePath();
        int[] saved = samePlainFolderShown(folder, pane1) ? capturePaneScroll(pane1) : getSavedScrollForLocation(pane1, targetKey);
        if (!samePlainFolderShown(folder, pane1)) {
            clearGreen(pane1);
            if (!pane1) clearDiffColors();
        }
        File[] files = listPlainFolder(folder, pane1, pane1 ? paneLoadGen1 : paneLoadGen2);
        if (files == null) return;
        sortFiles(files, folder.getPath());
        setPaneBuildType(pane1, isPlainLocalBuildFolder(folder)
                ? detectDecompiledApkBuildType(files) : null);
        bindListedFolder(folder, files, pane1, addToHistory);
        if (saved != null) restorePaneScroll(pane1, saved);
    }

    boolean isDirectLocalPath(File folder, String path) {
        if (path == null || path.isEmpty()) return false;
        if (PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(path)) return false;
        if (path.equals("/sdcard") || path.startsWith("/storage/emulated/") || path.startsWith("/sdcard/")) {
            return true;
        }
        if (path.startsWith("/storage/")
                && !path.equals("/storage")
                && !path.startsWith("/storage/emulated")
                && !path.startsWith("/storage/self")
                && folder != null && folder.canRead()) {
            return true;
        }
        try {
            String filesRoot = getFilesDir().getAbsolutePath();
            String cacheRoot = getCacheDir().getAbsolutePath();
            if (path.equals(filesRoot) || path.startsWith(filesRoot + "/")
                    || path.equals(cacheRoot) || path.startsWith(cacheRoot + "/")) {
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * Opens a granted SAF tree in pane 1. Used by the Documents providers
     * screen, which only collects locations — browsing happens here, in the
     * pane, like any other folder.
     */
    public void openSafTree(String treeUri) {
        SafFs.init(this);
        final Uri uri;
        try {
            uri = Uri.parse(treeUri);
        } catch (Exception e) {
            MpFeedback.show(this, rss.getString(R.string.docs_error), findViewById(R.id.bottomBar));
            return;
        }
        listingExecutor.execute(() -> {
            final SafFile root = SafFs.treeRoot(uri);
            handler.post(() -> {
                try {
                    if (isFinishing() || isDestroyed()) return;
                    if (root == null) {
                        MpFeedback.show(this, rss.getString(R.string.docs_error), findViewById(R.id.bottomBar));
                        return;
                    }
                    loadFolderInPane(root, true, true);
                } catch (Exception ignored) {
                }
            });
        });
    }

    /**
     * Lists a provider-backed folder (a granted SAF tree or an exported
     * provider) into a pane. The query runs on the listing executor; the bind
     * is main-thread and generation-guarded, so navigating away mid-query
     * cannot overwrite a newer screen.
     */
    public void loadSafFolderInPane(File folder, boolean pane1, boolean addToHistory) {
        guardPaneArchiveExit(pane1, null, () -> loadSafFolderInPaneUnchecked(folder, pane1, addToHistory));
    }

    private void loadSafFolderInPaneUnchecked(File folder, boolean pane1, boolean addToHistory) {
        SafFs.init(this);
        if (!(folder instanceof SafFile)) return;
        final SafFile dir = (SafFile) folder;
        final long gen = pane1 ? paneLoadGen1 : paneLoadGen2;
        saveCurrentPaneScroll(pane1);
        final int[] saved = getSavedScrollForLocation(pane1, "saf:" + dir.getAbsolutePath());
        listingExecutor.execute(() -> {
            final List<SafFile> children = SafFs.children(dir);
            handler.post(() -> {
                try {
                    if (isFinishing() || isDestroyed()) return;
                    if (gen != (pane1 ? paneLoadGen1 : paneLoadGen2)) return;
                    if (children == null) {
                        new ErrorUtil(this).showError(new IOException(getString(R.string.docs_error)));
                        return;
                    }
                    bindSafFolder(dir, children, pane1, addToHistory);
                } catch (Exception e) {
                    // A provider that answers with something unexpected must
                    // not take the whole file manager down with it.
                    new ErrorUtil(this).showError(e);
                }
                if (saved != null) restorePaneScroll(pane1, saved);
            });
        });
    }

    private void bindSafFolder(SafFile folder, List<SafFile> children,
                               boolean pane1, boolean addToHistory) {
        setPaneBuildType(pane1, null);
        // The SAF pane uses the regular pane adapter: identical rows, the same
        // long-press menu and the same multi-select machinery. The documents
        // are SafFiles, which answer the File API and stream bytes on demand.
        SafFile[] files = children.toArray(new SafFile[0]);

        if (pane1) {
            currentPane1Files = files;
            pane1Folder = folder;
            if (addToHistory) pushNavigationHistory(true, new NavigationHistoryEntry(folder, false, null));
        } else {
            currentPane2Files = files;
            pane2Folder = folder;
            if (addToHistory) pushNavigationHistory(false, new NavigationHistoryEntry(folder, false, null));
        }
        if (pane1 == (lastPaneSelected == 1)) setCurrentFolder(folder, files);
        RecyclerView pane = paneView(pane1);
        File parent = SafFs.parentOf(folder);
        // Without a parent the ".." row points at the folder itself, which
        // goUp recognizes as a no-op.
        pane.setAdapter(new MainFilesArrayAdapter(this, files, parent != null ? parent : folder, pane1, false, null));
        updatePaneEmptyState(pane1, files.length == 0);
        playPaneTransition(pane, pane1);
        if ((pane1 ? lastPaneSelected == 1 : lastPaneSelected == 2)) setMultiSelectModeUI(false);
        markInitialPaneLoaded(pane1);
        updateNavigationButtons();
    }

    /** Network listing is generation-guarded just like SAF: a late response cannot replace a newer pane. */
    private void loadRemoteFolder(RemoteFile folder, boolean pane1, boolean addToHistory) {
        guardPaneArchiveExit(pane1, null, () -> loadRemoteFolderUnchecked(folder, pane1, addToHistory));
    }

    private void loadRemoteFolderUnchecked(RemoteFile folder, boolean pane1, boolean addToHistory) {
        final long gen = pane1 ? paneLoadGen1 : paneLoadGen2;
        saveCurrentPaneScroll(pane1);
        final int[] saved = getSavedScrollForLocation(pane1, "file:" + folder.getAbsolutePath());
        listingExecutor.execute(() -> {
            try {
                RemoteFile listedFolder = folder;
                List<RemoteEntry> entries;
                try {
                    entries = listedFolder.connection.client.list(listedFolder.entry.path);
                } catch (Exception firstFailure) {
                    if (!(listedFolder.connection.client instanceof SmbClient)
                            || !NetworkController.isClosedSmbShareFailure(firstFailure)) throw firstFailure;
                    listedFolder = network.reconnectClosedSmbShare(listedFolder);
                    entries = listedFolder.connection.client.list(listedFolder.entry.path);
                }
                final RemoteFile connectedFolder = listedFolder;
                RemoteFile[] files = entries.stream().map(e -> new RemoteFile(connectedFolder.connection, e))
                        .filter(this::isNotHidden).toArray(RemoteFile[]::new);
                sortFiles(files, connectedFolder.displayPath());
                handler.post(() -> {
                    if (isFinishing() || isDestroyed() || gen != (pane1 ? paneLoadGen1 : paneLoadGen2)) return;
                    if (pane1) { pane1Folder = connectedFolder; currentPane1Files = files; }
                    else { pane2Folder = connectedFolder; currentPane2Files = files; }
                    setPaneBuildType(pane1, null);
                    if (addToHistory) pushNavigationHistory(pane1, new NavigationHistoryEntry(connectedFolder, false, null));
                    RecyclerView pane = paneView(pane1);
                    pane.setAdapter(new RemoteFilesArrayAdapter(this, connectedFolder, files, pane1));
                    updatePaneEmptyState(pane1, files.length == 0);
                    network.refreshSpace(connectedFolder.connection);
                    playPaneTransition(pane, pane1);
                    if (pane1 == (lastPaneSelected == 1)) {
                        setMultiSelectModeUI(false);
                        setCurrentPane(lastPaneSelected);
                    }
                    markInitialPaneLoaded(pane1);
                    updateNavigationButtons();
                    if (saved != null) restorePaneScroll(pane1, saved);
                });
            } catch (Exception e) {
                handler.post(() -> {
                    if (!isDestroyed() && gen == (pane1 ? paneLoadGen1 : paneLoadGen2)) new ErrorUtil(this).showError(e);
                });
            }
        });
    }

    public long beginNetworkPaneLoad(boolean pane1) {
        saveCurrentPaneScroll(pane1);
        invalidatePaneLoad(pane1);
        return pane1 ? paneLoadGen1 : paneLoadGen2;
    }

    public boolean isNetworkPaneLoadCurrent(boolean pane1, long generation) {
        return !isFinishing() && !isDestroyed() && generation == (pane1 ? paneLoadGen1 : paneLoadGen2);
    }

    public void bindFtpFolder(FTPFileWrapper folder, FTPFileWrapper[] files, boolean pane1, boolean addToHistory) {
        setPaneBuildType(pane1, null);
        if (pane1) { pane1Folder = folder; currentPane1Files = files; }
        else { pane2Folder = folder; currentPane2Files = files; }
        if (addToHistory) pushNavigationHistory(pane1, new NavigationHistoryEntry(folder, false, null));
        FTPFileWrapper[] rows = new FTPFileWrapper[files.length + 1];
        rows[0] = new FTPFileWrapper(folder.remotePath(), new EZFtpFile("..",
                folder.remotePath(), EZFtpFile.TYPE_DIRECTORY, 0, null), folder.client, folder.connectionAddress());
        System.arraycopy(files, 0, rows, 1, files.length);
        RecyclerView pane = paneView(pane1);
        pane.setAdapter(new FtpFilesArrayAdapter(this, rows, pane1, folder.client));
        updatePaneEmptyState(pane1, files.length == 0);
        playPaneTransition(pane, pane1);
        if (pane1 == (lastPaneSelected == 1)) { setMultiSelectModeUI(false); setCurrentFolder(folder, files); }
        markInitialPaneLoaded(pane1);
        updateNavigationButtons();
    }

    /** True when the pane currently lists this exact plain folder. */
    boolean samePlainFolderShown(File folder, boolean pane1) {
        try {
            RecyclerView pane = paneView(pane1);
            if (pane == null || !(pane.getAdapter() instanceof MainFilesArrayAdapter a) || a.isInZip) return false;
            File shown = paneFolder(pane1);
            return shown != null && folder != null
                    && shown.getAbsolutePath().equals(folder.getAbsolutePath());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Background-safe first half of a plain-folder load: storage listing plus
     * the elevated-backend fallbacks. Any dialog/toast is re-posted to the UI
     * thread so this may run on {@link #listingExecutor}.
     *
     * @return the unsorted listing, or null when the folder cannot be listed
     *         (the user has already been notified in that case).
     */
    private File[] filterNotHidden(File[] raw) {
        if (raw == null || pendingDeletes.isEmpty()) return sortFilter.filterNotHidden(raw);
        List<File> kept = new ArrayList<>(raw.length);
        for (File f : raw) {
            if (!isPendingDelete(f)) kept.add(f);
        }
        return sortFilter.filterNotHidden(kept.toArray(new File[0]));
    }

    private boolean folderStillExists(File f) {
        if (f == null || isPendingDeleteOrDescendant(f)) return false;
        return f.exists() || (PrivilegeManager.Files.fileOpsOn(this)
                && PrivilegeManager.Files.exists(this, f.getAbsolutePath()));
    }

    File findNearestExistingParent(File start) {
        File fallback = start;
        while (fallback != null && !folderStillExists(fallback)) {
            fallback = fallback.getParentFile();
        }
        if (fallback == null || !folderStillExists(fallback)) {
            fallback = Environment.getExternalStorageDirectory();
        }
        return (fallback != null && folderStillExists(fallback)) ? fallback : null;
    }

    File[] listPlainFolder(File folder, boolean pane1, long generation) {
        if (folder == null) return null;
        if (!pendingDeletes.isEmpty() && isPendingDeleteOrDescendant(folder)) {
            File validFallback = findNearestExistingParent(folder.getParentFile());
            if (validFallback != null && !validFallback.equals(folder)) {
                AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
                    if (isNetworkPaneLoadCurrent(pane1, generation)) loadFolderInPaneAsync(validFallback, pane1, false);
                });
                return null;
            }
        }
        String folderPath = folder.getAbsolutePath();
        boolean restrictedAppData = PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(folderPath);
        boolean nonLocalPath = !isDirectLocalPath(folder, folderPath);
        boolean rootListingPath = "/".equals(folderPath)
                || PathGuards.isRootOnlyPath(folderPath)
                || restrictedAppData
                || nonLocalPath;
        PrivilegeManager.Backend fileEngine = PrivilegeManager.Files.fileBackend(this);
        boolean rootAvailable = false;
        if (fileEngine == PrivilegeManager.Backend.ROOT && (rootListingPath || !folder.canRead())) {
            try {
                rootAvailable = PrivilegeManager.Root.isRootAvailable(this);
            } catch (Exception ignored) {
            }
        }

        // 1. Root (mpio serve) is used only when active backend is ROOT and root is available.
        File[] files = null;
        if (rootAvailable && (rootListingPath || !folder.canRead())) {
            files = filterNotHidden(PrivilegeManager.Root.listRootFilesWithStat(this, folderPath));
            if (files != null) {
                if (files.length == 0 && !restrictedAppData && isDirectLocalPath(folder, folderPath)) {
                    File[] local = new File(folderPath).listFiles(this::isNotHidden);
                    if (local != null && local.length > 0) return local;
                }
                return files;
            }
        }

        // 2. Use Shizuku only when its file engine is selected.
        boolean shizukuTried = false;
        boolean shizukuEligible = fileEngine == PrivilegeManager.Backend.SHIZUKU
                && (restrictedAppData || nonLocalPath || !folder.canRead());
        if (shizukuEligible) {
            shizukuTried = true;
            File[] viaShizuku = (folder instanceof io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile)
                    ? folder.listFiles()
                    : PrivilegeManager.Shizuku.tryList(this, folder);
            if (viaShizuku != null) return filterNotHidden(viaShizuku);
        }

        // 3. Direct app-uid filesystem listing (normal user storage, app-private, readable mounts).
        if (!restrictedAppData && !(folder instanceof io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile)) {
            files = folder.listFiles(this::isNotHidden);
        }

        // 4. Fallback to Shizuku if app-uid listing returned empty/null on an unreadable path and its file engine is selected.
        boolean appListingIncomplete = files == null || (files.length == 0 && !canWriteNormally(folder));
        if (fileEngine == PrivilegeManager.Backend.SHIZUKU && !shizukuTried && appListingIncomplete) {
            File[] viaShizuku = (folder instanceof io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile)
                    ? folder.listFiles()
                    : PrivilegeManager.Shizuku.tryList(this, folder);
            if (viaShizuku != null && (viaShizuku.length > 0 || files == null)) {
                files = filterNotHidden(viaShizuku);
            }
        }

        // Last-resort app listing on restricted path when neither Root nor Shizuku succeeded
        // (e.g. own app package directory inside Android/data without elevated privileges).
        if (files == null && restrictedAppData) {
            files = folder.listFiles(this::isNotHidden);
        }

        if (files == null || (files.length == 0 && !canWriteNormally(folder))) {
            if (fileEngine == PrivilegeManager.Backend.SHIZUKU && restrictedAppData && !PrivilegeManager.Shizuku.ready()) {
                AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
                    try {
                        if (isNetworkPaneLoadCurrent(pane1, generation)) showShizukuGuideOnce(folder, pane1);
                    } catch (Exception ignored) {
                    }
                });
            }
            if (files == null) {
                if (!folderStillExists(folder)) {
                    File validFallback = findNearestExistingParent(folder.getParentFile());
                    if (validFallback != null && !validFallback.equals(folder)) {
                        AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
                            if (isNetworkPaneLoadCurrent(pane1, generation)) loadFolderInPaneAsync(validFallback, pane1, false);
                        });
                        return null;
                    }
                }
                final boolean shizukuOnlyRootPath = rootListingPath
                        && PrivilegeManager.Files.fileBackend(this) == PrivilegeManager.Backend.SHIZUKU;
                AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
                    try {
                        if (isNetworkPaneLoadCurrent(pane1, generation)) {
                            MpFeedback.show(this, shizukuOnlyRootPath
                                    ? getString(R.string.shizuku_root_data_unavailable)
                                    : getString(R.string.open_folder_failed, folder.getName()),
                                    findViewById(R.id.bottomBar));
                        }
                    } catch (Exception ignored) {
                    }
                });
                return null;
            }
        }
        return files;
    }

    /**
     * Main-thread second half of a plain-folder load: everything after the
     * (already sorted) File[] is ready. Split out so cold start can list/sort
     * on {@link #listingExecutor} and only bind here.
     */
    private void bindListedFolder(File folder, File[] files, boolean pane1, boolean addToHistory) {
        clearArchivePasswordNotice(pane1);
        // Callers pass an array already ordered by sortFiles (folders first, user sort mode).
        try {
            UiPortsPrefs.appSettingsPrefs()
                    .putString(pane1 ? "last_path_1" : "last_path_2", folder.getAbsolutePath());
        } catch (Exception ignored) {
        }

        // Build and attach the replacement before publishing its path. If
        // adapter creation fails, the old listing and its path stay together.
        RecyclerView pane = paneView(pane1);
        File parent = BootInspectManager.getParentOrImageOrigin(folder);
        if (parent == null || parent.equals(folder.getParentFile())) {
            File imgParent = SystemImageMountManager.getParentOrImageOrigin(folder);
            if (imgParent != null) parent = imgParent;
        }
        if (parent == null) parent = folder;
        MainFilesArrayAdapter adapter = new MainFilesArrayAdapter(this, files, parent, pane1, false, null);
        pane.setAdapter(adapter);
        updatePaneEmptyState(pane1, files.length == 0);

        if (pane1) {
            currentPane1Files = files;
            pane1Folder = folder;
            if (addToHistory) {
                pushNavigationHistory(true, new NavigationHistoryEntry(folder, false, null));
            }
        } else {
            currentPane2Files = files;
            pane2Folder = folder;
            if (addToHistory) {
                pushNavigationHistory(false, new NavigationHistoryEntry(folder, false, null));
            }
        }
        if (pane1 == (lastPaneSelected == 1)) setCurrentFolder(folder, files);
        
        try {
            io.github.abdurazaaqmohammed.domain.prefs.UiStorePort.Store settings =
                    UiPortsPrefs.uiStore()
                            .open(this.getPackageName() + "_preferences");
            String prefKey = pane1 ? "pane1_selected" : "pane2_selected";
            Set<String> savedSelection = settings.getStringSet(prefKey, null);
            if (savedSelection != null && !savedSelection.isEmpty()) {
                Set<Integer> positions = new HashSet<>();
                for (String s : savedSelection) {
                    try {
                        positions.add(Integer.parseInt(s));
                    } catch (Exception ignored) {}
                }
                adapter.restoreSelection(positions);
                settings.edit().remove(prefKey).apply();
            }
        } catch (Exception ignored) {}
        
        playPaneTransition(pane, pane1);
        if ((pane1 ? lastPaneSelected == 1 : lastPaneSelected == 2)) setMultiSelectModeUI(false);
        markInitialPaneLoaded(pane1);
        updateNavigationButtons();
    }

    void setPaneBuildType(boolean pane1, String buildType) {
        if (pane1) pane1BuildType = buildType;
        else pane2BuildType = buildType;
    }

    /**
     * Folder-type half of the plain-local guard (see isPlainLocalPaneShown).
     * Shizuku and root folders stay plain local here.
     */
    private static boolean isPlainLocalBuildFolder(File folder) {
        return folder != null
                && !SafFs.isSaf(folder)
                && !(folder instanceof RemoteFile)
                && !(folder instanceof FTPFileWrapper);
    }

    /** Same exclusions as the former active-pane build check, per pane. */
    private boolean isPlainLocalPaneShown(boolean pane1) {
        RecyclerView pane = paneView(pane1);
        File folder = paneFolder(pane1);
        return pane != null
                && pane.getAdapter() instanceof MainFilesArrayAdapter a
                && !a.isInZip
                && isPlainLocalBuildFolder(folder);
    }

    private void ensureBuildButtonViews() {
        if (buildPane1Button == null) {
            buildPane1Button = findViewById(R.id.buildPane1);
            if (buildPane1Button != null) buildPane1Button.setOnClickListener(v -> onBuildButtonClicked(true));
        }
        if (buildPane2Button == null) {
            buildPane2Button = findViewById(R.id.buildPane2);
            if (buildPane2Button != null) buildPane2Button.setOnClickListener(v -> onBuildButtonClicked(false));
        }
    }

    void updateBuildButtons() {
        updateBuildButton(true);
        updateBuildButton(false);
        updateArchiveSaveButtons();
    }

    void ensureArchiveSaveButtonViews() {
        if (saveArchiveContainerPane1 == null) {
            saveArchiveContainerPane1 = findViewById(R.id.saveArchiveContainerPane1);
            saveArchivePane1Button = findViewById(R.id.saveArchivePane1);
            saveArchiveBadgePane1 = findViewById(R.id.saveArchiveBadgePane1);
            if (saveArchivePane1Button != null) {
                saveArchivePane1Button.setOnClickListener(v -> onSaveArchiveButtonClicked(true));
                saveArchivePane1Button.setOnLongClickListener(v -> {
                    onSaveArchiveButtonLongClicked(true);
                    return true;
                });
            }
        }
        if (saveArchiveContainerPane2 == null) {
            saveArchiveContainerPane2 = findViewById(R.id.saveArchiveContainerPane2);
            saveArchivePane2Button = findViewById(R.id.saveArchivePane2);
            saveArchiveBadgePane2 = findViewById(R.id.saveArchiveBadgePane2);
            if (saveArchivePane2Button != null) {
                saveArchivePane2Button.setOnClickListener(v -> onSaveArchiveButtonClicked(false));
                saveArchivePane2Button.setOnLongClickListener(v -> {
                    onSaveArchiveButtonLongClicked(false);
                    return true;
                });
            }
        }
    }

    public void updateArchiveSaveButtons() {
        ensureArchiveSaveButtonViews();
        updateArchiveSaveButton(true);
        updateArchiveSaveButton(false);
        persistDirtyPaneState();
    }

    private void updateArchiveSaveButton(boolean pane1) {
        View container = pane1 ? saveArchiveContainerPane1 : saveArchiveContainerPane2;
        TextView badge = pane1 ? saveArchiveBadgePane1 : saveArchiveBadgePane2;
        if (container == null) return;
        if (ArchiveSaveRules.defaultInstance.shouldSkipPrompt(uiPrefs().deferredArchiveSave(), ArchiveStagingStore.hasAnyDirtySession())) {
            container.setVisibility(View.GONE);
            return;
        }
        MainFilesArrayAdapter adapter = paneFilesAdapter(pane1);
        File zipFile = paneFolder(pane1);
        boolean inZip = adapter != null && adapter.isInZip;
        int count = (inZip && !samePanePaste.isActiveForPane(pane1))
                ? ArchiveStagingStore.pendingCount(zipFile) : 0;
        if (count <= 0) {
            container.setVisibility(View.GONE);
            return;
        }
        container.setVisibility(View.VISIBLE);
        if (badge != null) {
            badge.setText(count > 99 ? "99+" : String.valueOf(count));
        }
    }

    private void onSaveArchiveButtonClicked(boolean pane1) {
        setSelectedPane(pane1 ? 1 : 2);
        MainFilesArrayAdapter adapter = paneFilesAdapter(pane1);
        File zipFile = paneFolder(pane1);
        if (adapter == null || !adapter.isInZip || !ArchiveStagingStore.hasPendingChanges(zipFile)) {
            updateArchiveSaveButtons();
            return;
        }
        apkResults.commitStagedArchive(zipFile, pane1, null);
    }

    private void onSaveArchiveButtonLongClicked(boolean pane1) {
        setSelectedPane(pane1 ? 1 : 2);
        MainFilesArrayAdapter adapter = paneFilesAdapter(pane1);
        File zipFile = paneFolder(pane1);
        if (adapter == null || !adapter.isInZip) return;
        ArchiveStagingSession session = ArchiveStagingStore.getSession(zipFile);
        if (session == null || session.isEmpty()) {
            updateArchiveSaveButtons();
            return;
        }
        showPendingArchiveChangesDialog(session, pane1);
    }

    /**
     * Archive dialog flow (previously {@code MainArchiveDialogsHelper}); body kept
     * verbatim with host members accessed directly.
     */
    private void showPendingArchiveChangesDialog(ArchiveStagingSession session, boolean pane1) {
        List<ArchiveStagingSession.StagedOp> ops = new ArrayList<>(session.opsSnapshot());
        if (ops.isEmpty()) {
            updateArchiveSaveButtons();
            return;
        }
        File zipFile = session.archiveFile();
        MaterialAlertDialogBuilder builder = dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();
        float density = dialogContext.getResources().getDisplayMetrics().density;
        int pad16 = (int) (16 * density);
        int pad12 = (int) (12 * density);
        int pad8 = (int) (8 * density);
        TypedValue rippleAttr = new TypedValue();
        dialogContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, rippleAttr, true);

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPaddingRelative(pad16, pad12, pad8, pad8);

        LinearLayout headerTextCol = new LinearLayout(dialogContext);
        headerTextCol.setOrientation(LinearLayout.VERTICAL);
        headerTextCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView titleText = new TextView(dialogContext);
        titleText.setTextSize(18);
        titleText.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(titleText);
        titleText.setMaxLines(2);
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        titleText.setText(getString(R.string.archive_pending_changes_title, ops.size()));
        headerTextCol.addView(titleText);

        TextView archiveSub = new TextView(dialogContext);
        archiveSub.setTextSize(12);
        AppFont.applyTo(archiveSub);
        archiveSub.setSingleLine(true);
        archiveSub.setEllipsize(TextUtils.TruncateAt.END);
        archiveSub.setTextColor(MaterialColors.getColor(
                archiveSub, com.google.android.material.R.attr.colorOnSurfaceVariant, archiveSub.getCurrentTextColor()));
        archiveSub.setText(zipFile.getName());
        headerTextCol.addView(archiveSub);

        header.addView(headerTextCol);

        MaterialButton actionBtn = UiButtons.createIcon(
                dialogContext, R.drawable.close_24px, getString(R.string.close));
        header.addView(actionBtn);
        root.addView(header);

        int maxListHeight = (int) (dialogContext.getResources().getDisplayMetrics().heightPixels * 0.55f);
        RecyclerView list = new RecyclerView(dialogContext) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int cappedSpec = MeasureSpec.makeMeasureSpec(maxListHeight, MeasureSpec.AT_MOST);
                super.onMeasure(widthSpec, cappedSpec);
            }
        };
        list.setLayoutManager(new LinearLayoutManager(dialogContext));
        list.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(list);

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, false);

        MaterialButton discardBtn = UiButtons.create(
                dialogContext, R.string.archive_discard_all, R.drawable.baseline_delete_24, UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(discardBtn);
        UiButtons.applyErrorStyle(discardBtn, true);
        ColorStateList defaultOutlinedText = discardBtn.getTextColors();
        ColorStateList defaultOutlinedStroke = discardBtn.getStrokeColor();
        ColorStateList defaultOutlinedIconTint = discardBtn.getIconTint();
        bottomBar.addView(discardBtn);

        MaterialButton saveBtn = UiButtons.create(
                dialogContext, R.string.archive_save_now, R.drawable.save_24px, UiButtons.Variant.PRIMARY);
        UiButtons.configureCompactPill(saveBtn);
        ColorStateList defaultPrimaryBg = saveBtn.getBackgroundTintList();
        ColorStateList defaultPrimaryText = saveBtn.getTextColors();
        ColorStateList defaultPrimaryIconTint = saveBtn.getIconTint();
        bottomBar.addView(saveBtn);

        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog listDialog = builder.setView(root).create();
        listDialog.setCancelable(true);
        listDialog.setCanceledOnTouchOutside(true);

        final boolean[] selectionMode = {false};
        final java.util.Set<String> selectedIds = new java.util.LinkedHashSet<>();
        final RecyclerView.Adapter<?>[] adapterRef = new RecyclerView.Adapter<?>[1];
        final Runnable[] syncUiRef = new Runnable[1];

        Runnable exitSelectionMode = () -> {
            selectionMode[0] = false;
            selectedIds.clear();
            if (syncUiRef[0] != null) syncUiRef[0].run();
        };

        Runnable syncUi = () -> {
            boolean selecting = selectionMode[0];
            if (selecting) {
                titleText.setText(getString(R.string.archive_pending_selected_title, selectedIds.size(), ops.size()));
                actionBtn.setIconResource(R.drawable.baseline_more_vert_24);
                actionBtn.setContentDescription(getString(R.string.more_options));
                discardBtn.setText(android.R.string.cancel);
                discardBtn.setIcon(null);
                int onSurface = MaterialColors.getColor(
                        discardBtn, com.google.android.material.R.attr.colorOnSurface, 0xFF222222);
                int outline = MaterialColors.getColor(
                        discardBtn, com.google.android.material.R.attr.colorOutline, 0xFF888888);
                discardBtn.setTextColor(onSurface);
                discardBtn.setStrokeColor(ColorStateList.valueOf(outline));
                discardBtn.setIconTint(ColorStateList.valueOf(onSurface));

                saveBtn.setText(getString(R.string.archive_undo_selected, selectedIds.size()));
                saveBtn.setIconResource(R.drawable.undo_24px);
                int errorBg = MaterialColors.getColor(
                        saveBtn, com.google.android.material.R.attr.colorError, 0xFFD32F2F);
                int onError = MaterialColors.getColor(
                        saveBtn, com.google.android.material.R.attr.colorOnError, 0xFFFFFFFF);
                saveBtn.setBackgroundTintList(ColorStateList.valueOf(errorBg));
                saveBtn.setTextColor(onError);
                saveBtn.setIconTint(ColorStateList.valueOf(onError));
                saveBtn.setEnabled(!selectedIds.isEmpty());
            } else {
                titleText.setText(getString(R.string.archive_pending_changes_title, ops.size()));
                actionBtn.setIconResource(R.drawable.close_24px);
                actionBtn.setContentDescription(getString(R.string.close));
                discardBtn.setText(R.string.archive_discard_all);
                discardBtn.setIconResource(R.drawable.baseline_delete_24);
                discardBtn.setTextColor(defaultOutlinedText);
                discardBtn.setStrokeColor(defaultOutlinedStroke);
                discardBtn.setIconTint(defaultOutlinedIconTint);

                saveBtn.setText(R.string.archive_save_now);
                saveBtn.setIconResource(R.drawable.save_24px);
                saveBtn.setBackgroundTintList(defaultPrimaryBg);
                saveBtn.setTextColor(defaultPrimaryText);
                saveBtn.setIconTint(defaultPrimaryIconTint);
                saveBtn.setEnabled(true);
            }
            if (adapterRef[0] != null) adapterRef[0].notifyDataSetChanged();
        };
        syncUiRef[0] = syncUi;

        actionBtn.setOnClickListener(v -> {
            if (!selectionMode[0]) {
                listDialog.dismiss();
                return;
            }
            PopupMenus.show(actionBtn, menu -> {
                menu.add(0, 1, 0, R.string.menu_select_all);
                menu.add(0, 2, 1, R.string.hex_clear_selection);
                menu.add(0, 3, 2, R.string.invert_selection);
            }, item -> {
                int id = item.getItemId();
                if (id == 1) {
                    selectedIds.clear();
                    for (ArchiveStagingSession.StagedOp op : ops) {
                        if (op.id() != null) selectedIds.add(op.id());
                    }
                    selectionMode[0] = !selectedIds.isEmpty();
                    syncUi.run();
                    return true;
                }
                if (id == 2) {
                    exitSelectionMode.run();
                    return true;
                }
                if (id == 3) {
                    java.util.Set<String> inverted = new java.util.LinkedHashSet<>();
                    for (ArchiveStagingSession.StagedOp op : ops) {
                        if (op.id() != null && !selectedIds.contains(op.id())) {
                            inverted.add(op.id());
                        }
                    }
                    selectedIds.clear();
                    selectedIds.addAll(inverted);
                    selectionMode[0] = !selectedIds.isEmpty();
                    syncUi.run();
                    return true;
                }
                return false;
            });
        });

        saveBtn.setOnClickListener(v -> {
            if (!selectionMode[0]) {
                listDialog.dismiss();
                apkResults.commitStagedArchive(zipFile, pane1, null);
                return;
            }
            if (selectedIds.isEmpty()) return;
            List<String> toUndo = new ArrayList<>(selectedIds);
            AlertDialog confirmUndoBatch = dialogUtil.getDialogBuilder()
                    .setTitle(R.string.archive_undo_change)
                    .setMessage(getString(R.string.archive_undo_selected_confirm, toUndo.size(), zipFile.getName()))
                    .setPositiveButton(R.string.archive_undo_change, (d2, w2) -> {
                        try {
                            session.removeOpsByIds(toUndo);
                            if (session.isEmpty()) {
                                ArchiveStagingStore.discard(zipFile);
                            }
                        } catch (Exception e) {
                            new ErrorUtil(this).showError(e);
                            return;
                        }
                        refreshPanesViewingArchive(zipFile);
                        ops.clear();
                        ops.addAll(session.opsSnapshot());
                        selectedIds.clear();
                        selectionMode[0] = false;
                        if (ops.isEmpty()) {
                            listDialog.dismiss();
                        } else {
                            syncUi.run();
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            dialogUtil.styleAlertDialog(confirmUndoBatch);
        });

        discardBtn.setOnClickListener(v -> {
            if (selectionMode[0]) {
                exitSelectionMode.run();
                return;
            }
            AlertDialog confirmDiscard = dialogUtil.getDialogBuilder()
                    .setTitle(R.string.archive_discard_all)
                    .setMessage(getString(R.string.archive_discard_all_confirm, zipFile.getName(), ops.size()))
                    .setPositiveButton(R.string.archive_discard_all, (d2, w2) -> {
                        listDialog.dismiss();
                        ArchiveStagingStore.discard(zipFile);
                        refreshPanesViewingArchive(zipFile);
                        MpFeedback.show(this, getString(R.string.archive_changes_discarded), findViewById(R.id.bottomBar));
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            dialogUtil.styleAlertDialog(confirmDiscard);
        });

        listDialog.setOnKeyListener((d, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP && selectionMode[0]) {
                exitSelectionMode.run();
                return true;
            }
            return false;
        });

        DateFormat timeFmt = DateFormat.getTimeInstance(DateFormat.SHORT);
        int opIconSize = (int) (24 * density);
        int undoIconSize = (int) (20 * density);
        int selectedBg = MaterialColors.getColor(
                root, com.google.android.material.R.attr.colorSecondaryContainer, 0x22000000);

        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPaddingRelative(pad12, pad8, pad8, pad8);
                if (rippleAttr.resourceId != 0) {
                    row.setBackgroundResource(rippleAttr.resourceId);
                }

                ImageView opIcon = new ImageView(dialogContext);
                opIcon.setLayoutParams(new LinearLayout.LayoutParams(opIconSize, opIconSize));
                row.addView(opIcon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
                textLp.setMarginStart(pad12);
                textLp.setMarginEnd(pad8);
                textCol.setLayoutParams(textLp);

                TextView title = new TextView(dialogContext);
                title.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                title.setTextSize(14);
                title.setTypeface(null, Typeface.BOLD);
                AppFont.applyTo(title);
                title.setSingleLine(false);
                title.setMaxLines(3);
                title.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(title);

                TextView sub = new TextView(dialogContext);
                sub.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                sub.setTextSize(11);
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(sub);

                row.addView(textCol);

                ImageView undoIcon = new ImageView(dialogContext);
                undoIcon.setLayoutParams(new LinearLayout.LayoutParams(undoIconSize, undoIconSize));
                undoIcon.setImageResource(R.drawable.undo_24px);
                undoIcon.setImageTintList(ColorStateList.valueOf(MaterialColors.getColor(
                        undoIcon, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF888888)));
                undoIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                row.addView(undoIcon);

                MaterialCheckBox checkBox = new MaterialCheckBox(dialogContext);
                checkBox.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                checkBox.setClickable(false);
                checkBox.setFocusable(false);
                checkBox.setMinWidth(0);
                checkBox.setMinimumWidth(0);
                checkBox.setVisibility(View.GONE);
                row.addView(checkBox);

                return new RecyclerView.ViewHolder(row) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                ArchiveStagingSession.StagedOp op = ops.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                ImageView opIcon = (ImageView) row.getChildAt(0);
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);
                ImageView undoIcon = (ImageView) row.getChildAt(2);
                MaterialCheckBox checkBox = (MaterialCheckBox) row.getChildAt(3);

                String label = formatStagedOpLabel(op);
                title.setText(label);

                String subText = timeFmt.format(new Date(op.timestampMs()));
                if (op.type() == ArchiveStagingSession.OpType.UPSERT_FILE && op.size() >= 0) {
                    subText = subText + " \u00B7 "
                            + android.text.format.Formatter.formatShortFileSize(dialogContext, op.size());
                }
                sub.setText(subText);

                int iconRes;
                boolean isDelete = op.type() == ArchiveStagingSession.OpType.DELETE;
                if (isDelete) {
                    iconRes = R.drawable.baseline_delete_24;
                } else if (op.type() == ArchiveStagingSession.OpType.RENAME) {
                    iconRes = R.drawable.baseline_drive_file_rename_outline_24;
                } else if (op.type() == ArchiveStagingSession.OpType.MKDIR) {
                    iconRes = R.drawable.folder_24px;
                } else {
                    iconRes = op.existedInBase() ? R.drawable.edit_24px : R.drawable.add_24px;
                }
                opIcon.setImageResource(iconRes);
                int primaryColor = MaterialColors.getColor(
                        opIcon, com.google.android.material.R.attr.colorPrimary, title.getCurrentTextColor());
                int errorColor = MaterialColors.getColor(
                        opIcon, com.google.android.material.R.attr.colorError, 0xFFD32F2F);
                int variantColor = MaterialColors.getColor(
                        sub, com.google.android.material.R.attr.colorOnSurfaceVariant, sub.getCurrentTextColor());
                opIcon.setImageTintList(ColorStateList.valueOf(isDelete ? errorColor : primaryColor));
                sub.setTextColor(isDelete ? errorColor : variantColor);

                boolean selecting = selectionMode[0];
                boolean isSelected = selecting && op.id() != null && selectedIds.contains(op.id());
                undoIcon.setVisibility(selecting ? View.GONE : View.VISIBLE);
                checkBox.setVisibility(selecting ? View.VISIBLE : View.GONE);
                checkBox.setChecked(isSelected);
                if (isSelected) {
                    row.setBackgroundColor(selectedBg);
                } else if (rippleAttr.resourceId != 0) {
                    row.setBackgroundResource(rippleAttr.resourceId);
                } else {
                    row.setBackground(null);
                }

                row.setOnLongClickListener(v -> {
                    if (op.id() == null) return false;
                    Haptics.perform(v, Haptics.Event.LONG_PRESS);
                    if (!selectionMode[0]) {
                        selectionMode[0] = true;
                        selectedIds.add(op.id());
                    } else if (!selectedIds.add(op.id())) {
                        selectedIds.remove(op.id());
                        if (selectedIds.isEmpty()) selectionMode[0] = false;
                    }
                    syncUi.run();
                    return true;
                });

                row.setOnClickListener(v -> {
                    if (selectionMode[0]) {
                        if (op.id() == null) return;
                        if (!selectedIds.add(op.id())) {
                            selectedIds.remove(op.id());
                            if (selectedIds.isEmpty()) selectionMode[0] = false;
                        }
                        syncUi.run();
                        return;
                    }
                    AlertDialog confirmUndo = dialogUtil.getDialogBuilder()
                            .setTitle(R.string.archive_undo_change)
                            .setMessage(label)
                            .setPositiveButton(R.string.archive_undo_change, (d2, w2) -> {
                                try {
                                    session.removeOpById(op.id());
                                    if (session.isEmpty()) {
                                        ArchiveStagingStore.discard(zipFile);
                                    }
                                } catch (Exception e) {
                                    new ErrorUtil(MainActivity.this).showError(e);
                                    return;
                                }
                                refreshPanesViewingArchive(zipFile);
                                ops.clear();
                                ops.addAll(session.opsSnapshot());
                                if (ops.isEmpty()) {
                                    listDialog.dismiss();
                                } else {
                                    syncUi.run();
                                }
                            })
                            .setNegativeButton(android.R.string.cancel, null)
                            .create();
                    dialogUtil.styleAlertDialog(confirmUndo);
                });
            }

            @Override
            public int getItemCount() {
                return ops.size();
            }
        };
        adapterRef[0] = adapter;
        list.setAdapter(adapter);
        dialogUtil.styleAlertDialog(listDialog);
    }

    String formatStagedOpLabel(ArchiveStagingSession.StagedOp op) {
        String p = op.path() == null ? "" : op.path();
        return switch (op.type()) {
            case UPSERT_FILE -> getString(op.existedInBase() ? R.string.archive_op_modify : R.string.archive_op_add, p);
            case MKDIR -> getString(R.string.archive_op_mkdir, p);
            case DELETE -> getString(R.string.archive_op_delete, p);
            case RENAME -> getString(R.string.archive_op_rename, p, op.targetPath() == null ? "" : op.targetPath());
        };
    }

    /**
     * Reloads whichever pane(s) are currently browsing {@code zipFile} (preserving subdir & scroll),
     * bypassing the unsaved-exit guard, and refreshes both Save FABs.
     */
    public void refreshPanesViewingArchive(@Nullable File zipFile) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post(() -> refreshPanesViewingArchive(zipFile));
            return;
        }
        if (zipFile != null) {
            runBypassingExitGuard(() -> {
                for (int i = 0; i < 2; i++) {
                    boolean p1 = (i == 0);
                    MainFilesArrayAdapter adapter = paneFilesAdapter(p1);
                    File cur = p1 ? pane1Folder : pane2Folder;
                    if (adapter != null && adapter.isInZip && FileUtils.sameFile(cur, zipFile)) {
                        String inner = adapter.currentZipPath == null ? "" : adapter.currentZipPath;
                        loadZipFolderInPaneUnchecked(zipFile, inner, p1, false, null);
                    }
                }
            });
        }
        updateArchiveSaveButtons();
    }

    private void runBypassingExitGuard(Runnable action) {
        boolean prev = bypassArchiveExitGuard;
        bypassArchiveExitGuard = true;
        try {
            action.run();
        } finally {
            bypassArchiveExitGuard = prev;
        }
    }

    private boolean isNestedDescendantOf(@Nullable File candidate, @Nullable File ancestor) {
        File cur = candidate;
        for (int i = 0; i < 6 && cur != null; i++) {
            ArchiveParent p = archiveParentOf(cur.getAbsolutePath());
            if (p == null || p.outerZip() == null) return false;
            if (FileUtils.sameFile(p.outerZip(), ancestor)) return true;
            cur = p.outerZip();
        }
        return false;
    }

    @Nullable
    private File dirtyArchiveIfLeaving(boolean pane1, @Nullable File destArchiveOrNull) {
        MainFilesArrayAdapter adapter = paneFilesAdapter(pane1);
        if (adapter == null || !adapter.isInZip) return null;
        File currentZip = paneFolder(pane1);
        MainFilesArrayAdapter otherAdapter = paneFilesAdapter(!pane1);
        File otherZip = paneFolder(!pane1);
        boolean otherInZip = otherAdapter != null && otherAdapter.isInZip;

        if (ArchiveStagingStore.hasPendingChanges(currentZip)) {
            if (destArchiveOrNull != null
                    && (FileUtils.sameFile(currentZip, destArchiveOrNull)
                    || isNestedDescendantOf(destArchiveOrNull, currentZip))) {
                return null;
            }
            if (otherInZip && FileUtils.sameFile(otherZip, currentZip)) {
                return null;
            }
            return currentZip;
        }

        File cur = currentZip;
        for (int i = 0; i < 6 && cur != null; i++) {
            ArchiveParent p = archiveParentOf(cur.getAbsolutePath());
            if (p == null || p.outerZip() == null) break;
            File outer = p.outerZip();
            if (ArchiveStagingStore.hasPendingChanges(outer)) {
                if (destArchiveOrNull != null
                        && (FileUtils.sameFile(outer, destArchiveOrNull)
                        || isNestedDescendantOf(destArchiveOrNull, outer))) {
                    return null;
                }
                if (otherInZip && (FileUtils.sameFile(otherZip, outer) || isNestedDescendantOf(otherZip, outer))) {
                    return null;
                }
                return outer;
            }
            cur = outer;
        }
        return null;
    }

    public void guardPaneArchiveExit(boolean pane1, @Nullable File destArchiveOrNull, Runnable proceed) {
        if (bypassArchiveExitGuard) {
            proceed.run();
            return;
        }
        File dirtyZip = dirtyArchiveIfLeaving(pane1, destArchiveOrNull);
        if (dirtyZip == null) {
            proceed.run();
            return;
        }
        showUnsavedArchiveDialog(dirtyZip, pane1, () -> guardPaneArchiveExit(pane1, destArchiveOrNull, proceed));
    }

    private void showUnsavedArchiveDialog(File dirtyZip, boolean pane1, Runnable proceed) {
        int count = ArchiveStagingStore.pendingCount(dirtyZip);
        if (count <= 0) {
            updateArchiveSaveButtons();
            proceed.run();
            return;
        }
        AlertDialog dialog = dialogUtil.getDialogBuilder()
                .setTitle(R.string.archive_unsaved_title)
                .setMessage(getString(R.string.archive_unsaved_message, dirtyZip.getName(), count))
                .setPositiveButton(R.string.archive_exit_save, (d, w) ->
                        apkResults.commitStagedArchive(dirtyZip, pane1, proceed))
                .setNeutralButton(R.string.archive_exit_ignore, (d, w) -> {
                    ArchiveStagingStore.discard(dirtyZip);
                    updateArchiveSaveButtons();
                    MpFeedback.show(this, getString(R.string.archive_changes_discarded), findViewById(R.id.bottomBar));
                    proceed.run();
                })
                .setNegativeButton(R.string.archive_exit_stay, null)
                .create();
        dialog.setCancelable(true);
        dialogUtil.styleAlertDialog(dialog);
    }

    void guardAppExit(Runnable proceedExit) {
        List<File> dirtyArchives = ArchiveStagingStore.allDirtyArchives();
        if (dirtyArchives.isEmpty()) {
            proceedExit.run();
            return;
        }
        File dirtyZip = dirtyArchives.get(0);
        boolean pane1 = FileUtils.sameFile(pane1Folder, dirtyZip)
                || (!FileUtils.sameFile(pane2Folder, dirtyZip) && lastPaneSelected == 1);
        showUnsavedArchiveDialog(dirtyZip, pane1, () -> guardAppExit(proceedExit));
    }

    void persistDirtyPaneState() {
        if (!initialPane1Loaded || !initialPane2Loaded) return;
        if (ArchiveSaveRules.defaultInstance.shouldSkipPrompt(uiPrefs().deferredArchiveSave(), ArchiveStagingStore.hasAnyDirtySession())) return;
        try {
            MainFilesArrayAdapter a1 = paneFilesAdapter(true);
            File p1Zip = (a1 != null && a1.isInZip)
                    ? pane1Folder : null;
            String p1Sub = p1Zip != null ? (a1.currentZipPath == null ? "" : a1.currentZipPath) : null;
            MainFilesArrayAdapter a2 = paneFilesAdapter(false);
            File p2Zip = (a2 != null && a2.isInZip)
                    ? pane2Folder : null;
            String p2Sub = p2Zip != null ? (a2.currentZipPath == null ? "" : a2.currentZipPath) : null;
            File cacheDir = getCacheDir();
            int active = lastPaneSelected;
            ArchiveStagingStore.scheduleOpenPanes(cacheDir, p1Zip, p1Sub, p2Zip, p2Sub, active);
        } catch (Exception ignored) {
        }
    }

    private void updateBuildButton(boolean pane1) {
        ensureBuildButtonViews();
        View buildButton = pane1 ? buildPane1Button : buildPane2Button;
        if (buildButton == null) return;
        // The same-pane paste bar slides over this same bottom-end corner, so
        // hide this pane's compile FAB while paste mode is active in it.
        // Limitation: startSamePanePaste()/onBackPressed() refresh here, but
        // cancelling via the paste bar's own Cancel FAB runs inside
        // SamePanePasteController.cancel() with no MainActivity hook, so this
        // pane's FAB reappears on the next refresh/bind instead of at once.
        boolean pasteActiveForPane = samePanePaste.isActiveForPane(pane1);
        String buildType = pane1 ? pane1BuildType : pane2BuildType;
        File paneFolder = paneFolder(pane1);
        boolean show = (buildType != null || FolderCompiler.kindOf(paneFolder) != null)
                && !pasteActiveForPane
                && isPlainLocalPaneShown(pane1);
        buildButton.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void onBuildButtonClicked(boolean pane1) {
        File folder = paneFolder(pane1);
        // Inside a res/resources/smali folder the same FAB compiles that
        // folder alone instead of opening the whole-APK build dialog.
        FolderCompiler.Kind folderKind = FolderCompiler.kindOf(folder);
        if (folderKind != null && isPlainLocalPaneShown(pane1)) {
            if (folderKind == FolderCompiler.Kind.RESOURCES) compileResourceFolder(folder);
            else compileSmaliFolder(folder);
            return;
        }
        File[] files = pane1 ? currentPane1Files : currentPane2Files;
        String cachedBuildType = pane1 ? pane1BuildType : pane2BuildType;
        String currentBuildType = isPlainLocalPaneShown(pane1)
                ? detectDecompiledApkBuildType(files) : null;
        if (currentBuildType == null || cachedBuildType == null
                || !currentBuildType.equals(cachedBuildType)) {
            // Stale cache: sync to what the pane actually shows, refresh, bail
            // instead of opening the dialog for a wrong folder/build type.
            setPaneBuildType(pane1, currentBuildType);
            updateBuildButtons();
            return;
        }
        showBuildApkDialog(folder, currentBuildType, false);
    }

    /**
     * Returns the matching {@link BuildOptions} type constant when {@code files}
     * represents a decompiled APK root directory, or {@code null} otherwise.
     */
    public static String detectDecompiledApkBuildType(File[] files) {
        if (files == null || files.length == 0) return null;
        boolean hasXmlManifest = false;
        boolean hasBinManifest = false;
        boolean hasCode = false;
        boolean hasResourcesDir = false;
        boolean hasResDir = false;
        boolean hasUncompressedJson = false;
        boolean hasArsc = false;
        for (File f : files) {
            if (f == null) continue;
            String n = f.getName();
            if ("AndroidManifest.xml.json".equals(n)) return BuildOptions.TYPE_JSON;
            else if ("AndroidManifest.xml.bin".equals(n)) hasBinManifest = true;
            else if ("AndroidManifest.xml".equals(n)) hasXmlManifest = true;
            else if ("dex".equals(n) || "classes.dex".equals(n) || "classes".equals(n) || "smali".equals(n) || n.startsWith("smali_classes")) hasCode = true;
            else if ("resources".equals(n)) hasResourcesDir = true;
            else if ("res".equals(n)) hasResDir = true;
            else if ("uncompressed-files.json".equals(n)) hasUncompressedJson = true;
            else if ("resources.arsc".equals(n)) hasArsc = true;
        }
        boolean hasAnyRes = hasResourcesDir || hasResDir;
        if (hasBinManifest) {
            if (hasArsc) return BuildOptions.TYPE_RAW;
            if (hasAnyRes) return BuildOptions.TYPE_XML;
            if (hasUncompressedJson || hasCode) return BuildOptions.TYPE_RAW;
            return null;
        }
        if (!hasXmlManifest) return null;
        if (hasResourcesDir && hasUncompressedJson) return BuildOptions.TYPE_XML;
        if (!hasCode) return null;
        if (hasAnyRes || hasUncompressedJson) return BuildOptions.TYPE_XML;
        if (hasArsc) return BuildOptions.TYPE_RAW;
        return null;
    }

    /**
     * Checks whether {@code folder} is a decompiled APK root without listing
     * unrelated directories (returns immediately if no manifest marker is present).
     */
    public static String detectDecompiledApkBuildType(File folder) {
        if (folder == null || !folder.isDirectory() || !folder.canRead()) return null;
        if (new File(folder, "AndroidManifest.xml.json").isFile()) {
            return BuildOptions.TYPE_JSON;
        }
        boolean hasBinManifest = new File(folder, "AndroidManifest.xml.bin").isFile();
        boolean hasXmlManifest = !hasBinManifest && new File(folder, "AndroidManifest.xml").isFile();
        if (!hasBinManifest && !hasXmlManifest) return null;

        boolean hasResourcesDir = new File(folder, "resources").exists();
        boolean hasAnyRes = hasResourcesDir || new File(folder, "res").exists();
        boolean hasUncompressedJson = new File(folder, "uncompressed-files.json").exists();
        boolean hasArsc = new File(folder, "resources.arsc").exists();

        if (hasBinManifest) {
            if (hasArsc) return BuildOptions.TYPE_RAW;
            if (hasAnyRes) return BuildOptions.TYPE_XML;
            if (hasUncompressedJson || hasDecompiledCodeDir(folder)) return BuildOptions.TYPE_RAW;
            return null;
        }
        if (hasResourcesDir && hasUncompressedJson) {
            return BuildOptions.TYPE_XML;
        }
        if (!hasDecompiledCodeDir(folder)) return null;
        if (hasAnyRes || hasUncompressedJson) return BuildOptions.TYPE_XML;
        if (hasArsc) return BuildOptions.TYPE_RAW;
        return null;
    }

    private static boolean hasDecompiledCodeDir(File folder) {
        if (new File(folder, "dex").exists()
                || new File(folder, "classes.dex").exists()
                || new File(folder, "classes").exists()
                || new File(folder, "smali").exists()) {
            return true;
        }
        String[] names = folder.list();
        if (names != null) {
            for (String n : names) {
                if (n != null && n.startsWith("smali_classes")) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Shows the Build Options dialog for a decompiled APK folder and builds/signs the output APK.
     */
    public void showBuildApkDialog(File folder, String buildType, boolean saveNextToFolder) {
        BuildOptions bo = new BuildOptions();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        View content = BaseDialog.inflate(dialogContext, R.layout.dialog_build_options_content);

        io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort settings =
                UiPortsPrefs.appSettingsPrefs();

        // Flag checkboxes and the res-dir field are MpFields controls built in
        // builder context (48dp targets, app font) and slotted into the layout
        // containers. Each slot's gone placeholder only declares the preserved
        // stable ID, so it is dropped and the control takes that same ID.
        ViewGroup cbVrdSlot = content.findViewById(R.id.container_cb_vrd);
        cbVrdSlot.removeAllViews();
        MaterialCheckBox cbVrd = MpFields.checkBox(dialogContext,
                getString(R.string.validate_rss_dir_name), bo.validateResDir, null);
        cbVrd.setId(R.id.cb_vrd);
        cbVrdSlot.addView(cbVrd, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ViewGroup cbNoCacheSlot = content.findViewById(R.id.container_cb_no_cache);
        cbNoCacheSlot.removeAllViews();
        MaterialCheckBox cbNoCache = MpFields.checkBox(dialogContext,
                getString(R.string.ignore_built_cached_dex), bo.noCache, null);
        cbNoCache.setId(R.id.cb_no_cache);
        cbNoCacheSlot.addView(cbNoCache, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ViewGroup cbDexProfileSlot = content.findViewById(R.id.container_cb_dex_profile);
        cbDexProfileSlot.removeAllViews();
        MaterialCheckBox cbDexProfile = MpFields.checkBox(dialogContext,
                getString(R.string.encode_dex_profile_json), bo.dexProfile, null);
        cbDexProfile.setId(R.id.cb_dex_profile);
        cbDexProfileSlot.addView(cbDexProfile, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ViewGroup resDirSlot = content.findViewById(R.id.container_res_dir);
        resDirSlot.removeAllViews();
        TextInputLayout resDirField = MpFields.outlinedText(dialogContext,
                getString(R.string.rss_root_dir), null, false);
        TextInputEditText etResDir = (TextInputEditText) resDirField.getEditText();
        etResDir.setId(R.id.et_res_dir);
        if (bo.resDirName != null) etResDir.setText(bo.resDirName);
        resDirSlot.addView(resDirField, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String[] extractValues = {"manifest", "none", "false", "true"};
        String[] extractLabels = {getString(R.string.build_extract_default), getString(R.string.build_extract_none),
                getString(R.string.build_false), getString(R.string.build_true)};
        String[] extractHolder = {bo.extractNativeLibs != null ? bo.extractNativeLibs : "manifest"};
        slotDropdown(content, R.id.container_extract_native_libs, R.id.extract_native_libs,
                getString(R.string.set_extract_native_libs), extractLabels,
                indexOfValue(extractValues, extractHolder[0], 0),
                index -> extractHolder[0] = extractValues[index]);

        String[] dexLibValues = {BuildOptions.DEX_LIB_INTERNAL, BuildOptions.DEX_LIB_JF};
        String[] dexLibLabels = {getString(R.string.build_dex_lib_internal), getString(R.string.build_dex_lib_developer)};
        String[] dexLibHolder = {bo.dexLib != null ? bo.dexLib : BuildOptions.DEX_LIB_INTERNAL};
        TextInputLayout dexLibField = slotDropdown(content, R.id.container_dex_lib, R.id.dex_lib,
                getString(R.string.dex_library_to_use), dexLibLabels,
                indexOfValue(dexLibValues, dexLibHolder[0], 0),
                index -> dexLibHolder[0] = dexLibValues[index]);

        String[] resEngineValues = {"reandroid", "aapt2"};
        String[] resEngineLabels = {getString(R.string.build_res_engine_reandroid),
                getString(R.string.build_res_engine_aapt2)};
        String[] resEngineHolder = {settings.getString("build_res_engine", "reandroid")};
        if (!"aapt2".equals(resEngineHolder[0])) resEngineHolder[0] = "reandroid";
        TextInputLayout resEngineField = slotDropdown(content, R.id.container_res_engine, R.id.res_engine,
                getString(R.string.build_res_engine), resEngineLabels,
                indexOfValue(resEngineValues, resEngineHolder[0], 0),
                index -> {
                    resEngineHolder[0] = resEngineValues[index];
                    settings.putString("build_res_engine", resEngineHolder[0]);
                    dexLibField.setEnabled(!"aapt2".equals(resEngineHolder[0]));
                });
        dexLibField.setEnabled(!"aapt2".equals(resEngineHolder[0]));
        final boolean[] sign = new boolean[1];
        boolean autosignChecked = settings.getBoolean("autosign", true);
        ViewGroup autosignSlot = content.findViewById(R.id.container_autosign);
        autosignSlot.removeAllViews();
        MaterialCheckBox autosign = MpFields.checkBox(dialogContext,
                getString(R.string.auto_sign), autosignChecked, null);
        autosign.setId(R.id.autosign);
        autosignSlot.addView(autosign, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        autosign.setChecked(sign[0] = autosignChecked);
        autosign.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.putBoolean("autosign", sign[0] = isChecked));
        content.findViewById(R.id.sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());

        NestedScrollView scroll = KeyboardUtil.boundedScroll(dialogContext, content);

        // Material's default portrait background insets (80dp top/bottom) eat
        // most of a short window before the title/actions get any room. Use
        // the 24dp insets Material itself uses for land/small configurations.
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);

        AlertDialog buildOptionsDialog = DialogUtil.showHorizontal(builder
                .setTitle(getString(R.string.build_options))
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    SignWrapper[] wrapper = new SignWrapper[1];
                    boolean useAapt2 = "aapt2".equals(resEngineHolder[0]);
                    Runnable doBuild = () -> {
                        ProgressManager pm = new ProgressManager(this, false)
                                .setOperation(R.string.build_options)
                                .setFile(folder.getName() + ".apk")
                                .setProgress(0, 100)
                                .setCancellable(true)
                                .setHideable(true)
                                .show();
                        bo.type = buildType;
                        bo.extractNativeLibs = extractHolder[0];
                        bo.dexLib = dexLibHolder[0];
                        bo.validateResDir = cbVrd.isChecked();
                        bo.noCache = cbNoCache.isChecked();
                        bo.dexProfile = cbDexProfile.isChecked();
                        CharSequence resDirName = etResDir.getText();
                        String resDir = TextUtils.isEmpty(resDirName) ? "" : resDirName.toString().trim();
                        bo.resDirName = resDir.isEmpty() ? null : resDir;
                        File outputDir = (saveNextToFolder && folder.getParentFile() != null)
                                ? folder.getParentFile()
                                : folder;
                        bo.inputFile = folder;
                        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
                            APKLogger logger = pm.getLogger(0, sign[0] ? 80 : 100);
                            File builtApk = null;
                            try {
                                File outputApk = new File(outputDir, folder.getName() + ".apk");
                                if (outputApk.exists()) {
                                    String base = folder.getName() + "_built";
                                    outputApk = new File(outputDir, base + ".apk");
                                    int idx = 2;
                                    while (outputApk.exists()) {
                                        outputApk = new File(outputDir, base + "_" + idx++ + ".apk");
                                    }
                                }
                                bo.outputFile = outputApk;
                                builtApk = outputApk;
                                pm.control().checkpoint();
                                if (useAapt2) {
                                    Aapt2ApkBuilder.build(MainActivity.this, bo, logger, pm.control());
                                } else {
                                    new Builder(bo, logger).runCommand();
                                }
                                logger.close();
                                pm.control().checkpoint();
                                if (sign[0]) {
                                    wrapper[0].setControl(pm.control());
                                    wrapper[0].signApk(bo.outputFile, pm, 80, 100);
                                }
                                final String builtName = bo.outputFile.getName();
                                AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
                                    MpFeedback.show(MainActivity.this,
                                            getString(R.string.saved) + ": " + builtName, null);
                                    reloadCurrentFolder();
                                });
                            } catch (OutOfMemoryError oom) {
                                if (builtApk != null) //noinspection ResultOfMethodCallIgnored
                                    builtApk.delete();
                                System.gc();
                                AppExecutors.runOnUiIfAlive(MainActivity.this, () ->
                                        new ErrorUtil(MainActivity.this).showError(
                                                new OutOfMemoryError(getString(R.string.out_of_memory_operation))));
                            } catch (Exception e) {
                                try {
                                    logger.close();
                                } catch (Exception ignored) {
                                }
                                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                    if (builtApk != null) //noinspection ResultOfMethodCallIgnored
                                        builtApk.delete();
                                    AppExecutors.runOnUiIfAlive(MainActivity.this, () ->
                                            MpFeedback.show(MainActivity.this, getString(R.string.cancelled), null));
                                    return;
                                }
                                AppExecutors.runOnUiIfAlive(MainActivity.this, () ->
                                        new ErrorUtil(MainActivity.this).showError(e));
                            } finally {
                                try {
                                    logger.close();
                                } catch (Exception ignored) {
                                }
                                pm.onFinished();
                                pm.dismiss();
                            }
                        });
                        pm.bindFuture(future);
                    };
                    Runnable afterGates = () -> {
                        if (sign[0]) SignWrapper.requireAuth(this, sw -> {
                            wrapper[0] = sw;
                            doBuild.run();
                        }); else doBuild.run();
                    };
                    if (useAapt2) Aapt2DecompileDialog.ensureBinaryThen(this, afterGates);
                    else afterGates.run();
                })
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> dialog.dismiss()));
        KeyboardUtil.resizeForIme(buildOptionsDialog);
    }

    /** Compiles a res/resources folder to resources.arsc beside it (AAPT2). */
    public void compileResourceFolder(File folder) {
        Aapt2DecompileDialog.ensureBinaryThen(this, () -> runFolderCompile(folder, true));
    }

    /** Assembles a smali folder to classes.dex beside it. */
    public void compileSmaliFolder(File folder) {
        runFolderCompile(folder, false);
    }

    private void runFolderCompile(File folder, boolean resources) {
        ProgressManager pm = new ProgressManager(this, true).setControllable(true).show();
        pm.setText(getString(resources ? R.string.compile_resources : R.string.compile_smali));
        AppExecutors.io().execute(() -> {
            APKLogger logger = pm.getLogger();
            try {
                File out = resources
                        ? FolderCompiler.compileResources(this, folder, logger, pm.control())
                        : FolderCompiler.compileSmali(folder, logger);
                logger.close();
                pm.dismiss();
                final String savedName = out.getName();
                AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
                    MpFeedback.show(MainActivity.this, getString(R.string.saved) + ": " + savedName, null);
                    reloadCurrentFolder();
                });
            } catch (TransferCancelledException e) {
                try {
                    logger.close();
                } catch (Exception ignored) {
                }
                pm.dismiss();
                AppExecutors.runOnUiIfAlive(MainActivity.this, () ->
                        MpFeedback.show(MainActivity.this, getString(R.string.cancelled), null));
            } catch (Exception e) {
                try {
                    logger.close();
                } catch (Exception ignored) {
                }
                pm.dismiss();
                AppExecutors.runOnUiIfAlive(MainActivity.this, () ->
                        new ErrorUtil(MainActivity.this).showError(e));
            }
        });
    }

    /** Slots an MpFields dropdown into a build-dialog container (placeholder pattern). */
    private static TextInputLayout slotDropdown(View content, int containerId, int fieldId, String label,
                                                String[] labels, int selectedIndex,
                                                MpFields.ValueListener<Integer> onSelected) {
        ViewGroup slot = content.findViewById(containerId);
        slot.removeAllViews();
        TextInputLayout field = MpFields.exposedSelect(slot.getContext(), label, labels, selectedIndex, onSelected);
        field.setId(fieldId);
        slot.addView(field, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return field;
    }

    private static int indexOfValue(String[] values, String value, int fallback) {
        return SettingsOptionsRules.defaultInstance.indexOfValue(values, value, fallback);
    }

    public void loadZipFolderInPane(File zipFile, String path, boolean pane1, boolean addToHistory) {
        loadZipFolderInPane(zipFile, path, pane1, addToHistory, null);
    }

    /**
     * @param afterBind optional main-thread hook running right after the new
     *                  adapter is bound (e.g. scroll restore). Null to skip.
     */
    public void loadZipFolderInPane(File zipFile, String path, boolean pane1, boolean addToHistory, Runnable afterBind) {
        guardPaneArchiveExit(pane1, zipFile,
                () -> loadZipFolderInPaneUnchecked(zipFile, path, pane1, addToHistory, afterBind));
    }

    void loadZipFolderInPaneUnchecked(File zipFile, String path, boolean pane1, boolean addToHistory, Runnable afterBind) {
        invalidatePaneLoad(pane1);
        final long gen = pane1 ? paneLoadGen1 : paneLoadGen2;
        saveCurrentPaneScroll(pane1);
        String targetKey = zipFile == null ? null : "zip:" + zipFile.getAbsolutePath() + "!" + (path == null ? "" : path);
        final int[] saved = sameZipFolderShown(zipFile, path, pane1) ? capturePaneScroll(pane1) : getSavedScrollForLocation(pane1, targetKey);
        final ProgressManager[] zipPm = new ProgressManager[1];
        final Future<?>[] loadFuture = new Future<?>[1];
        final boolean[] loadFinished = new boolean[]{false};
        final Runnable dismissZipPm = () -> {
            ProgressManager pm = zipPm[0];
            zipPm[0] = null;
            if (pm != null) {
                try {
                    pm.onFinished();
                    pm.dismiss();
                } catch (Exception ignored) {
                }
            }
        };
        final Runnable showProgressRunnable = () -> {
            if (!loadFinished[0] && gen == (pane1 ? paneLoadGen1 : paneLoadGen2) && !isFinishing() && !isDestroyed()) {
                ProgressManager pm = new ProgressManager(this, true)
                        .setCancellable(true)
                        .setOperation(getString(R.string.loading))
                        .setFile(zipFile.getName());
                pm.setText(getString(R.string.loading));
                if (loadFuture[0] != null) pm.bindFuture(loadFuture[0]);
                pm.onCancel(() -> {
                    invalidatePaneLoad(pane1);
                    ensurePaneNotBlank(pane1);
                });
                zipPm[0] = pm;
                pm.show();
            }
        };
        if (zipFile != null && zipFile.length() > 20L * 1024 * 1024) {
            handler.postDelayed(showProgressRunnable, 120);
        }
        loadFuture[0] = listingExecutor.submit(() -> {
            if (zipFile == null || !zipFile.exists()
                    || (!pendingDeletes.isEmpty() && isPendingDeleteOrDescendant(zipFile))) {
                handler.post(() -> {
                    loadFinished[0] = true;
                    handler.removeCallbacks(showProgressRunnable);
                    dismissZipPm.run();
                });
                File validFallback = findNearestExistingParent(zipFile != null ? zipFile.getParentFile() : null);
                if (validFallback != null) {
                    AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
                        if (isNetworkPaneLoadCurrent(pane1, gen)) loadFolderInPaneAsync(validFallback, pane1, false);
                    });
                }
                return;
            }
            if (ArchiveBrowseUtil.detectArchiveType(zipFile) == ArchiveBrowseUtil.ArchiveType.NONE) {
                handler.post(() -> {
                    loadFinished[0] = true;
                    handler.removeCallbacks(showProgressRunnable);
                    dismissZipPm.run();
                    MpFeedback.show(this, getString(R.string.cannot_open_item) + " (" + zipFile.getName() + ")", findViewById(R.id.bottomBar));
                    ensurePaneNotBlank(pane1);
                });
                return;
            }
            final ZipRead[] readHolder = new ZipRead[1];
            try {
                ArchivePasswordPrompt.runWithPassword(
                        this, zipFile, false,
                        () -> handler.post(() -> {
                            handler.removeCallbacks(showProgressRunnable);
                            dismissZipPm.run();
                        }),
                        pw -> readHolder[0] = readZipFolder(zipFile, path, pw));
            } catch (OutOfMemoryError oom) {
                // A huge central directory can exhaust the heap; an Error is
                // not caught below and would crash instead of reporting.
                handler.post(() -> {
                    loadFinished[0] = true;
                    handler.removeCallbacks(showProgressRunnable);
                    dismissZipPm.run();
                    MpFeedback.show(this, getString(R.string.out_of_memory_operation), findViewById(R.id.bottomBar));
                    ensurePaneNotBlank(pane1);
                });
                return;
            } catch (Exception e) {
                handler.post(() -> {
                    loadFinished[0] = true;
                    handler.removeCallbacks(showProgressRunnable);
                    dismissZipPm.run();
                });
                if (TransferCancelledException.isCancellation(e)
                        || Thread.currentThread().isInterrupted()
                        || gen != (pane1 ? paneLoadGen1 : paneLoadGen2)) {
                    handler.post(() -> ensurePaneNotBlank(pane1));
                    return;
                }
                if (zipFile != null && !zipFile.exists()) {
                    File validFallback = findNearestExistingParent(zipFile.getParentFile());
                    if (validFallback != null) {
                        AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
                            if (isNetworkPaneLoadCurrent(pane1, gen)) loadFolderInPaneAsync(validFallback, pane1, false);
                        });
                    }
                    return;
                }
                handler.post(() -> {
                    try {
                        if (!isFinishing() && !isDestroyed()) new ErrorUtil(this).showError(e);
                    } catch (Exception ignored) {
                    }
                    ensurePaneNotBlank(pane1);
                });
                return;
            }
            final ZipRead read = readHolder[0];
            try {
                sortZipEntries(read.entries(), zipFile.getPath() + "!" + path);
            } catch (Exception ignored) {
            }
            handler.post(() -> {
                loadFinished[0] = true;
                handler.removeCallbacks(showProgressRunnable);
                dismissZipPm.run();
                try {
                    if (isFinishing() || isDestroyed()) return;
                    if (gen != (pane1 ? paneLoadGen1 : paneLoadGen2)) return;
                    bindZipFolder(read, zipFile, path, pane1, addToHistory);
                } catch (Exception ignored) {
                    return;
                }
                if (saved != null) restorePaneScroll(pane1, saved);
                if (afterBind != null) {
                    try {
                        afterBind.run();
                    } catch (Exception ignored) {
                    }
                }
            });
        });
    }

    /** True when the pane currently lists this exact archive location. */
    boolean sameZipFolderShown(File zipFile, String path, boolean pane1) {
        try {
            RecyclerView pane = paneView(pane1);
            if (pane == null || !(pane.getAdapter() instanceof MainFilesArrayAdapter a) || !a.isInZip) return false;
            File shown = paneFolder(pane1);
            String inner = a.currentZipPath == null ? "" : a.currentZipPath;
            String target = path == null ? "" : path;
            return shown != null && zipFile != null
                    && FileUtils.sameFile(shown, zipFile)
                    && inner.equals(target);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Background-safe half of an archive listing: entry scan + filter. Works
     * for every browsable archive format — zip via the central directory, the
     * other formats through {@link ArchiveBrowseUtil}.
     */
    ZipRead readZipFolder(File zipFile, String path, char[] password) throws IOException {
        List<ZipEntryInfo> entries = new ArrayList<>();
        ZipEntryInfo parent = null;
        boolean isZipLike = ArchiveBrowseUtil.isZipLike(zipFile);
        String[] nested = isZipLike ? ArchiveBrowseUtil.splitNestedPayloadPath(path) : null;
        if (nested != null) {
            String payloadZipPath = nested[0];
            String cacheKey = zipFile.getAbsolutePath() + "!" + payloadZipPath + ":" + zipFile.lastModified() + ":" + zipFile.length();
            io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.PayloadInfo info =
                    io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.getCached(cacheKey);
            if (info == null) {
                try (InputStream raw = ZipCompat.openEntry(zipFile, payloadZipPath, password);
                     java.io.BufferedInputStream bis = new java.io.BufferedInputStream(raw)) {
                    bis.mark(16);
                    if (io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.isPayload(bis)) {
                        bis.reset();
                        info = io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.parse(bis, zipFile);
                        io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.putCached(cacheKey, info);
                    }
                } catch (Exception ignored) {
                }
            }
            if (info != null) {
                int lastSlash = payloadZipPath.lastIndexOf('/');
                String parentFull = lastSlash != -1 ? payloadZipPath.substring(0, lastSlash + 1) : "";
                parent = new ZipEntryInfo("..", parentFull, true, 0L, 0L, zipFile);
                entries.add(parent);
                for (io.github.abdurazaaqmohammed.util.archive.payload.PayloadEntry pe : info.partitions) {
                    String pName = pe.getFileName();
                    String fullEntryPath = payloadZipPath + "/" + pName;
                    ZipEntryInfo infoEntry = new ZipEntryInfo(pName, fullEntryPath, false, pe.size, zipFile.lastModified(), zipFile);
                    if (isNotHidden(infoEntry)) entries.add(infoEntry);
                }
                return new ZipRead(entries, parent, ArchiveBrowseUtil.hasEncryptedEntries(zipFile), true);
            }
        }

        HashSet<String> seenDirs = new HashSet<>() {
        };
        {
            String parentPath = TextUtils.isEmpty(path) ? "" : path;
            if (!TextUtils.isEmpty(parentPath) && !parentPath.endsWith("/")) parentPath += "/";
            String parentFull = null;
            if (!TextUtils.isEmpty(path)) {
                String parentDir = new File(path).getParent();
                parentFull = (parentDir == null || parentDir.isEmpty())
                        ? "" : parentDir.replaceAll("/+$", "") + "/";
            }
            parent = new ZipEntryInfo("..", parentFull, true, 0L, 0L, zipFile);
            entries.add(parent);

            String prefix = parentPath;
            // Single pass: direct children are appended as they are met, and
            // child directories accumulate stats plus one synthetic entry.
            // The old code first materialized every entry of the whole
            // archive into a ZipEntryInfo list (on top of the list
            // listEntries already holds) before filtering - large archives
            // with 100k+ entries tripled their footprint here.
            Map<String, long[]> dirStats = new HashMap<>();
            Map<String, ZipEntryInfo> dirEntries = new HashMap<>();
            List<ArchiveBrowseUtil.RawEntry> rawEntries = ArchiveBrowseUtil.listEntries(zipFile, password);
            ArchiveStagingSession stagedSession = ArchiveStagingStore.getSession(zipFile);
            if (stagedSession != null && !stagedSession.isEmpty()) {
                rawEntries = ArchiveStagingStore.applyOverlay(stagedSession, rawEntries);
            }
            for (ArchiveBrowseUtil.RawEntry re : rawEntries) {
                String entryPath = re.path();
                if (!entryPath.startsWith(prefix) || entryPath.equals(prefix)) continue;
                boolean isDir = re.isDirectory();
                String rest = entryPath.substring(prefix.length());
                int nextSlash = rest.indexOf('/');
                if (nextSlash == -1) {
                    String cleaned = isDir ? entryPath.replaceAll("/+$", "") : entryPath;
                    String name = cleaned.isEmpty() ? "/" : cleaned.substring(cleaned.lastIndexOf('/') + 1);
                    ZipEntryInfo info = new ZipEntryInfo(name, entryPath, isDir, re.size(), re.lastModified(), zipFile);
                    if (isNotHidden(info)) entries.add(info);
                } else {
                    String childFullPath = prefix + rest.substring(0, nextSlash + 1);
                    long[] st = dirStats.computeIfAbsent(childFullPath, k -> new long[2]);
                    long s = re.size();
                    if (s > 0) st[0] += s;
                    long t = re.lastModified();
                    if (t > st[1]) st[1] = t;
                    if (seenDirs.add(childFullPath)) {
                        String cleaned = childFullPath.replaceAll("/+$", "");
                        ZipEntryInfo info2 = new ZipEntryInfo(
                                cleaned.isEmpty() ? "/" : cleaned.substring(cleaned.lastIndexOf('/') + 1),
                                childFullPath, true, 0L, 0L, zipFile);
                        dirEntries.put(childFullPath, info2);
                        if (isNotHidden(info2)) entries.add(info2);
                    }
                }
            }
            // Stats only settle once the scan is done; apply them to the
            // already-added directory rows.
            for (Map.Entry<String, long[]> e : dirStats.entrySet()) {
                ZipEntryInfo info2 = dirEntries.get(e.getKey());
                if (info2 != null) info2.setAggregated(e.getValue()[0], e.getValue()[1]);
            }
        }
        return new ZipRead(entries, parent, ArchiveBrowseUtil.hasEncryptedEntries(zipFile), isZipLike);
    }

    /** Main-thread half of a zip listing: state, header, adapter bind. */
    void bindZipFolder(ZipRead read, File zipFile, String path, boolean pane1, boolean addToHistory) {
        setPaneBuildType(pane1, null);
        List<ZipEntryInfo> entries = read.entries();
        ZipEntryInfo parent = read.parent();
        if (pane1) {
            currentPane1ZipEntries = entries;
            pane1Folder = zipFile;
        } else {
            currentPane2ZipEntries = entries;
            pane2Folder = zipFile;
        }
        if (addToHistory) {
            ArchiveParent ap = zipFile == null ? null : archiveParentOf(zipFile.getAbsolutePath());
            if (ap != null && ap.outerZip() != null) {
                navigation.updateCurrentZipPath(pane1, ap.outerZip(), ap.parentDir());
            }
            pushNavigationHistory(pane1, new NavigationHistoryEntry(zipFile, true, path));
        }
        if (pane1 == (lastPaneSelected == 1)) setCurrentFolder(ArchiveLocationDisplay.format(zipFile, path), entries);
        RecyclerView pane = paneView(pane1);
        if (pane != null) {
            boolean isCurrentPane = pane1 ? lastPaneSelected == 1 : lastPaneSelected == 2;
            pane.setAdapter(new MainFilesArrayAdapter(this, entries.toArray(new ZipEntryInfo[0]), parent, pane1, true, path, read.archiveMutable()));
            boolean hasRealEntry = false;
            for (ZipEntryInfo z : entries) {
                if (z != null && z.getFullPath() != null) {
                    hasRealEntry = true;
                    break;
                }
            }
            updatePaneEmptyState(pane1, !hasRealEntry);
            playPaneTransition(pane, pane1);
            // Fresh listing = no selection in this pane; sync the bottom bar if it's current.
            if (isCurrentPane) setMultiSelectModeUI(false);
            markInitialPaneLoaded(pane1);
            updateNavigationButtons();
        }
        maybeShowArchivePasswordNotice(read, zipFile, pane1);
    }

    void clearArchivePasswordNotice(boolean pane1) {
        if (pane1) pane1PasswordNoticeArchive = null;
        else pane2PasswordNoticeArchive = null;
        if (activeArchivePasswordSnackbar != null) {
            try {
                activeArchivePasswordSnackbar.dismiss();
            } catch (Exception ignored) {
            }
            activeArchivePasswordSnackbar = null;
        }
    }

    private void maybeShowArchivePasswordNotice(ZipRead read, File zipFile, boolean pane1) {
        if (zipFile == null || !read.passwordProtected()) {
            clearArchivePasswordNotice(pane1);
            return;
        }
        String archiveKey = zipFile.getAbsolutePath() + ":" + zipFile.lastModified() + ":" + zipFile.length();
        String prev = pane1 ? pane1PasswordNoticeArchive : pane2PasswordNoticeArchive;
        if (ArchiveBrowseUtil.getCachedPassword(zipFile) != null) {
            if (pane1) pane1PasswordNoticeArchive = archiveKey;
            else pane2PasswordNoticeArchive = archiveKey;
            return;
        }
        if (archiveKey.equals(prev)) return;
        if (pane1) pane1PasswordNoticeArchive = archiveKey;
        else pane2PasswordNoticeArchive = archiveKey;

        View anchorRoot = findViewById(R.id.drawer_layout);
        if (anchorRoot == null) anchorRoot = findViewById(android.R.id.content);
        if (anchorRoot == null) return;
        if (activeArchivePasswordSnackbar != null) {
            try {
                activeArchivePasswordSnackbar.dismiss();
            } catch (Exception ignored) {
            }
        }
        Snackbar sb = Snackbar.make(anchorRoot, R.string.archive_password_protected_notice, Snackbar.LENGTH_LONG);
        View bottomBar = findViewById(R.id.bottomBar);
        if (bottomBar != null) sb.setAnchorView(bottomBar);
        sb.setAction(R.string.enter, v -> AppExecutors.io().execute(() -> {
            try {
                boolean unlocked = ArchivePasswordPrompt.promptAndCache(MainActivity.this, zipFile);
                if (unlocked) {
                    AppExecutors.runOnUiIfAlive(MainActivity.this, () ->
                            MpFeedback.show(MainActivity.this, getString(R.string.password_saved_for_session), findViewById(R.id.bottomBar)));
                }
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
                    if (!isFinishing() && !isDestroyed()) new ErrorUtil(MainActivity.this).showError(e);
                });
            }
        }));
        activeArchivePasswordSnackbar = sb;
        sb.show();
    }

    void updatePaneEmptyState(boolean pane1, boolean empty) {
        View emptyView = findViewById(pane1 ? R.id.emptyPane1 : R.id.emptyPane2);
        if (emptyView != null) {
            emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
    }

    public void loadFolderInPane(File folder, boolean pane1) {
        loadFolderInPane(folder, pane1, true);
    }

    /** Bumps the generation so any in-flight async load for this pane is dropped on arrival. */
    void invalidatePaneLoad(boolean pane1) {
        if (pane1) paneLoadGen1++;
        else paneLoadGen2++;
    }

    private void cancelPaneIconLoader(boolean pane1) {
        RecyclerView rv = paneView(pane1);
        if (rv != null && rv.getAdapter() instanceof MainFilesArrayAdapter adapter) {
            adapter.cancelIconLoader();
        }
    }

    /**
     * Cold-start / non-interactive plain-folder load: listing, filtering and
     * sorting run on {@link #listingExecutor}; only the adapter bind runs on
     * the main thread. FTP and archive folders fall back to the synchronous
     * path. A generation guard keeps a slow listing from overwriting a newer
     * pane (e.g. the user navigated before it finished).
     */
    public void loadFolderInPaneAsync(File folder, boolean pane1, boolean addToHistory) {
        loadFolderInPaneAsync(folder, pane1, addToHistory, null);
    }

    public void loadFolderInPaneAsync(File folder, boolean pane1) {
        loadFolderInPaneAsync(folder, pane1, true);
    }

    /**
     * @param afterBind optional main-thread hook running right after the new
     *                  adapter is bound (e.g. scroll restore). Null to skip.
     */
    public void loadFolderInPaneAsync(File folder, boolean pane1, boolean addToHistory, Runnable afterBind) {
        File destZip = (folder != null
                && !(folder instanceof RemoteFile)
                && !(folder instanceof FTPFileWrapper)
                && !SafFs.isSaf(folder)
                && ArchiveUtil.isSupportedArchive(folder.getName())
                && !folder.isDirectory()) ? folder : null;
        guardPaneArchiveExit(pane1, destZip,
                () -> loadFolderInPaneAsyncUnchecked(folder, pane1, addToHistory, afterBind));
    }

    void loadFolderInPaneAsyncUnchecked(File folder, boolean pane1, boolean addToHistory, Runnable afterBind) {
        if (folder instanceof RemoteFile || folder instanceof FTPFileWrapper || SafFs.isSaf(folder)
                || (ArchiveUtil.isSupportedArchive(folder.getName()) && !folder.isDirectory())) {
            loadFolderInPaneUnchecked(folder, pane1, addToHistory);
            if (afterBind != null) {
                try {
                    afterBind.run();
                } catch (Exception ignored) {
                }
            }
            return;
        }
        invalidatePaneLoad(pane1);
        cancelPaneIconLoader(pane1);
        final long gen = pane1 ? paneLoadGen1 : paneLoadGen2;
        final String folderPath = folder.getAbsolutePath();
        saveCurrentPaneScroll(pane1);
        String targetKey = folder == null ? null : "file:" + folder.getAbsolutePath();
        final int[] saved = samePlainFolderShown(folder, pane1) ? capturePaneScroll(pane1) : getSavedScrollForLocation(pane1, targetKey);
        if (!samePlainFolderShown(folder, pane1)) {
            clearGreen(pane1);
            if (!pane1) clearDiffColors();
        }
        listingExecutor.execute(() -> {
            final File[] files;
            try {
                files = listPlainFolder(folder, pane1, gen);
            } catch (Exception e) {
                handler.post(() -> {
                    if (!isFinishing() && !isDestroyed() && gen == (pane1 ? paneLoadGen1 : paneLoadGen2))
                        new ErrorUtil(this).showError(e);
                });
                return;
            }
            if (files == null || gen != (pane1 ? paneLoadGen1 : paneLoadGen2)) return;
            try {
                sortFiles(files, folderPath);
            } catch (Exception ignored) {
            }
            if (gen != (pane1 ? paneLoadGen1 : paneLoadGen2)) return;
            final String detectedBuildType = isPlainLocalBuildFolder(folder)
                    ? detectDecompiledApkBuildType(files) : null;
            if (gen == (pane1 ? paneLoadGen1 : paneLoadGen2)) {
                setPaneBuildType(pane1, detectedBuildType);
            }
            handler.post(() -> {
                try {
                    if (isFinishing() || isDestroyed()) return;
                    if (gen != (pane1 ? paneLoadGen1 : paneLoadGen2)) return;
                    setPaneBuildType(pane1, detectedBuildType);
                    bindListedFolder(folder, files, pane1, addToHistory);
                } catch (Exception e) {
                    new ErrorUtil(this).showError(e);
                    return;
                }
                if (saved != null) restorePaneScroll(pane1, saved);
                if (afterBind != null) {
                    try {
                        afterBind.run();
                    } catch (Exception ignored) {
                    }
                }
            });
        });
    }

    /**
     * Runs {@code r} on the main thread once the message queue goes idle
     * (first paint done), with a time-based fallback so it still runs on busy
     * devices. Use for everything not visible at open: backend warm-ups, root
     * probe, update check.
     */
    void runWhenIdle(Runnable r, long fallbackMs) {
        if (r == null || isFinishing() || isDestroyed()) return;
        final boolean[] done = new boolean[1];
        Runnable once = () -> {
            if (done[0]) return;
            done[0] = true;
            try {
                if (!isFinishing() && !isDestroyed()) r.run();
            } catch (Exception ignored) {
            }
        };
        try {
            Looper.myQueue().addIdleHandler(() -> {
                handler.post(once);
                return false;
            });
        } catch (Exception ignored) {
            handler.post(once);
            return;
        }
        try {
            handler.postDelayed(once, fallbackMs);
        } catch (Exception ignored) {
        }
    }

    void runWhenIdle(Runnable r) {
        runWhenIdle(r, 400);
    }

    /**
     * True when the app uid itself can write to this directory. Read-only corners such as
     * /storage/emulated or /system report false here, which is the signal that an empty
     * listing means "hidden by the OS" and deserves an elevated/Shizuku retry.
     */
    private static boolean canWriteNormally(File folder) {
        try {
            return folder != null && folder.canWrite();
        } catch (Exception e) {
            return false;
        }
    }

    void createLocalEntry(File parent, String name, boolean directory, boolean pane1) {
        File target = new File(parent, name);
        io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog.confirmFileOp(this,
                io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager.OperationType.WRITE_OR_MODIFY,
                target.getAbsolutePath(), PrivilegeManager.Files.fileOpsOn(this), () -> {
                    boolean success = false;
                    if (directory) success = target.mkdir() || mkdirViaRoot(parent, name);
                    else {
                        try { success = FileUtils.createNewFile(target); } catch (IOException ignored) { }
                        if (!success) success = touchViaRoot(parent, name);
                    }
                    if (success) highlightAndFocusItem(pane1, name);
                    else Extensions.showMessage(this,
                            rss.getString(directory ? R.string.failed_to_create_folder : R.string.failed_to_create_file, name),
                            FileUtils.describeWriteProblem(this, target));
                });
    }

    private boolean mkdirViaRoot(File parent, String name) {
        try {
            if (name == null || name.isEmpty() || name.contains("/") || name.contains("\0")) return false;
            if (!PrivilegeManager.Files.fileOpsOn(this)) return false;
            PrivilegeManager.Files.mkdir(this, new File(parent, name).getAbsolutePath(), true);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean touchViaRoot(File parent, String name) {
        try {
            if (name == null || name.isEmpty() || name.contains("/") || name.contains("\0")) return false;
            if (!PrivilegeManager.Files.fileOpsOn(this)) return false;
            String target = new File(parent, name).getAbsolutePath();
            if (PrivilegeManager.Files.exists(this, target)) return false;
            PrivilegeManager.Files.touch(this, target, true);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Nudge to install/start/grant Shizuku when the user hits an Android/data folder without it. */
    void showShizukuGuideOnce(File folder, boolean pane1) {
        ShellSession session = PrivilegeManager.shizukuExplicit();
        boolean installed = session.isInstalled(this);
        String message;
        int positiveLabel;
        Runnable onPositive;
        if (!installed) {
            message = rss.getString(R.string.shizuku_needed);
            positiveLabel = R.string.shizuku_install;
            onPositive = () -> session.openShizukuApp(this);
        } else if (!session.isAvailable()) {
            message = rss.getString(R.string.shizuku_not_running_hint);
            positiveLabel = R.string.shizuku_open;
            onPositive = () -> session.openShizukuApp(this);
        } else {
            message = rss.getString(R.string.shizuku_needed);
            positiveLabel = R.string.shizuku_grant;
            onPositive = () -> session.requestPermission();
        }
        // Once the binder arrives (user started Shizuku / granted), reload this folder automatically.
        session.onBinderReceived(() -> AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
            if (session.isGranted()) loadFolderInPane(folder, pane1, false);
        }));
        AlertDialog shizukuDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.shizuku_mode)
                .setMessage(message)
                .setPositiveButton(positiveLabel, (d, w) -> onPositive.run())
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(shizukuDialog);
    }

    private void bindBottomLongPress(View view, BottomBarButtonId buttonId) {
        if (view == null) return;
        view.setOnLongClickListener(v -> {
            if (BottomBarShortcutExecutor.handleLongPress(this, v, buttonId)) {
                return true;
            }
            return showMsgOnLongPress(v);
        });
    }

    private void applyBottomButtonEnabled(int viewId, boolean normalEnabled, BottomBarButtonId buttonId) {
        View v = findViewById(viewId);
        if (v != null) {
            v.setEnabled(normalEnabled || UiPortsPrefs.bottomBarShortcuts().hasCustom(buttonId));
        }
    }

    boolean showMsgOnLongPress(View v) {
        Haptics.perform(v, Haptics.Event.LONG_PRESS);
        CharSequence contentDescription = v.getContentDescription();
        if(!TextUtils.isEmpty(contentDescription)) MpFeedback.show(this, contentDescription, findViewById(R.id.bottomBar));
        return false;
    }

    // ---------- native toolbar.actions hook surface ----------

    /** Programmatic top-bar button hosting the generic toolbar.actions hook. */
    private ImageView pluginToolbarButton;

    /**
     * Adds the native plugin-actions button to the top toolbar: metrics
     * identical to the more-options icon (44dp, 10dp padding), inserted
     * immediately before it so existing icons are never moved, restyled or
     * removed. Ships GONE; {@link #refreshPluginToolbarButton()} makes it
     * visible only when toolbar.actions hook entries exist, so hosts without
     * such plugins render the toolbar exactly as before.
     */
    void setupPluginToolbarButton() {
        try {
            LinearLayout topBar = findViewById(R.id.topBar);
            View moreOptions = findViewById(R.id.moreOptionsMenu);
            if (topBar == null || moreOptions == null || pluginToolbarButton != null) return;
            float density = getResources().getDisplayMetrics().density;
            ImageView button = new ImageView(this);
            button.setDuplicateParentStateEnabled(false);
            int pad = (int) (10 * density + 0.5f);
            button.setPadding(pad, pad, pad, pad);
            button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            TypedValue outValue = new TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
            if (outValue.resourceId != 0) button.setBackgroundResource(outValue.resourceId);
            button.setImageResource(R.drawable.tools_24px);
            button.setContentDescription(getString(R.string.plugin_hook_actions));
            button.setVisibility(View.GONE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    (int) (44 * density + 0.5f), (int) (44 * density + 0.5f));
            int index = topBar.indexOfChild(moreOptions);
            if (index < 0) index = topBar.getChildCount();
            topBar.addView(button, index, lp);
            button.setOnClickListener(v -> showToolbarActionsMenu(v));
            button.setOnLongClickListener(this::showMsgOnLongPress);
            pluginToolbarButton = button;
        } catch (Exception ignored) {
            pluginToolbarButton = null;
        }
    }

    /**
     * Visibility refresh driven off the UI thread: discovery goes through the
     * parent registry (cached, bounded, PackageManager only on a worker), then
     * the view update posts back to the main thread. Called from onResume so
     * installs/uninstalls are picked up when the host is shown again.
     */
    public void refreshPluginToolbarButton() {
        AppExecutors.io().execute(() -> {
            final boolean hasEntries;
            try {
                hasEntries = !HookRegistry.visibleEntries(this,
                        PluginContracts.HOOK_TOOLBAR_ACTIONS).isEmpty();
            } catch (Exception e) {
                return;
            }
            AppExecutors.runOnUiIfAlive(this, () -> {
                try {
                    if (pluginToolbarButton == null) setupPluginToolbarButton();
                    if (pluginToolbarButton != null) {
                        pluginToolbarButton.setVisibility(
                                hasEntries ? View.VISIBLE : View.GONE);
                    }
                } catch (Exception ignored) {
                }
            });
        });
    }

    /**
     * Native popup listing toolbar.actions hook entries. Order, hiding and
     * disabled-package filtering already come from the parent registry, so the
     * popup only dedups by stable id and dispatches via
     * {@link ExternalActions#intent} (hook's own public action plus
     * plugin/hook/contract extras — never raw paths or legacy string actions).
     */
    private void showToolbarActionsMenu(View anchor) {
        if (HookRegistry.isCacheFresh()) {
            presentToolbarActionsMenu(anchor,
                    HookRegistry.visibleEntries(this, PluginContracts.HOOK_TOOLBAR_ACTIONS));
            return;
        }
        AppExecutors.io().execute(() -> {
            List<ExternalActions.Entry> entries;
            try {
                entries = HookRegistry.visibleEntries(this, PluginContracts.HOOK_TOOLBAR_ACTIONS);
            } catch (Exception ignored) {
                return;
            }
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (anchor.isAttachedToWindow()) {
                    presentToolbarActionsMenu(anchor, entries);
                }
            });
        });
    }

    private void presentToolbarActionsMenu(View anchor, List<ExternalActions.Entry> entries) {
        try {
            if (entries == null || entries.isEmpty()) return;
            final List<ExternalActions.Entry> shown = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (ExternalActions.Entry entry : entries) {
                if (entry == null || entry.id == null || entry.plugin == null) continue;
                if (!seen.add(entry.id)) continue;
                shown.add(entry);
            }
            if (shown.isEmpty()) return;
            PopupMenus.show(anchor, menu -> {
                for (int i = 0; i < shown.size(); i++) {
                    ExternalActions.Entry entry = shown.get(i);
                    String label = entry.title == null || entry.title.isEmpty()
                            ? entry.id : entry.title;
                    menu.add(0, i, i, label);
                }
            }, item -> {
                dispatchHookEntry(shown.get(item.getItemId()));
                return true;
            });
        } catch (Exception ignored) {
        }
    }

    /** Consented launch of one hook entry; optional theme apply on its result. */
    private void dispatchHookEntry(ExternalActions.Entry entry) {
        if (entry == null || entry.plugin == null) return;
        try {
            Intent intent = ExternalActions.intent(this, entry, PluginContracts.ACTION_HOOK);
            PluginTrust.ensureTrusted(this, entry.plugin, () ->
                    launchExternalFile(intent, result -> {
                        if (result != null && result.getResultCode() == RESULT_OK) {
                            PluginThemeRequests.handle(this, entry, result.getData());
                        }
                    }));
        } catch (Exception ignored) {
        }
    }

    public void reloadCurrentFolder() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post(this::reloadCurrentFolder);
            return;
        }
        // reloadPane already cascades to the other pane when both show the same folder.
        reloadPane(lastPaneSelected == 1, true);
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
        // Refreshing a pane is an explicit intent on it: make it the active
        // pane so follow-up actions (up button, paste, back) target it.
        setSelectedPane(pane1 ? 1 : 2);
        clearGreen(true);
        clearGreen(false);
        clearDiffColors();
        try {
            ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshPane1)).setRefreshing(false);
            ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshPane2)).setRefreshing(false);
        } catch (Exception ignored) { }
        try {
            File currentFolder = paneFolder(pane1);
            if (currentFolder != null && FileIconLoader.isUserStorage(currentFolder.getAbsolutePath())) {
                store().invalidatePrefix(currentFolder);
            }
            PrivilegeManager.Root.invalidateListCache(this);
            if (currentFolder != null) {
                PrivilegeManager.Shizuku.invalidateListingTree(currentFolder.getAbsolutePath());
            }
        } catch (Exception ignored) { }
        markRefreshLoad(pane1, true);
        markRefreshLoad(!pane1, false);
        reloadOnePane(pane1, false);
        reloadOnePane(!pane1, false);
    }

    long refreshGen1 = -1;
    long refreshGen2 = -1;
    boolean refreshFade1;
    boolean refreshFade2;

    // The load generation ties the fade to this refresh, not to a later navigation.
    private void markRefreshLoad(boolean pane1, boolean fadeRows) {
        if (pane1) {
            refreshGen1 = paneLoadGen1;
            refreshFade1 = fadeRows;
        } else {
            refreshGen2 = paneLoadGen2;
            refreshFade2 = fadeRows;
        }
    }

    String shownLocation1;
    String shownLocation2;
    Set<String> shownEntries1;
    Set<String> shownEntries2;

    private boolean updateShownListing(RecyclerView pane, boolean pane1) {
        File folder = paneFolder(pane1);
        String location = folder == null ? "" : folder.getAbsolutePath();
        Set<String> entries = new HashSet<>();
        if (pane.getAdapter() instanceof MainFilesArrayAdapter adapter && adapter.isInZip) {
            location += "!" + adapter.currentZipPath;
            for (Object value : adapter.values) {
                if (value instanceof ZipEntryInfo entry) entries.add(entry.getFullPath());
            }
        } else {
            File[] files = pane1 ? currentPane1Files : currentPane2Files;
            if (files != null) {
                for (File file : files) entries.add(file.getName());
            }
        }
        boolean changed = !location.equals(pane1 ? shownLocation1 : shownLocation2)
                || !entries.equals(pane1 ? shownEntries1 : shownEntries2);
        if (pane1) {
            shownLocation1 = location;
            shownEntries1 = entries;
        } else {
            shownLocation2 = location;
            shownEntries2 = entries;
        }
        return changed;
    }

    void playPaneTransition(RecyclerView pane, boolean pane1) {
        boolean refresh = pane1 ? refreshGen1 == paneLoadGen1 : refreshGen2 == paneLoadGen2;
        boolean fadeRows = pane1 ? refreshFade1 : refreshFade2;
        if (pane1) refreshGen1 = -1;
        else refreshGen2 = -1;
        boolean changed = updateShownListing(pane, pane1);
        if (!(pane instanceof FastScrollerRecyclerView list)) {
            FolderTransitionAnimator.play(pane);
            return;
        }
        String mode = uiPrefs().folderAnim();
        switch (FolderAnimRules.defaultInstance
                .decide(refresh, mode)) {
            case CANCEL_AND_PLAY:
                list.cancelRowFadeIn();
                FolderTransitionAnimator.play(pane);
                return;
            case EARLY_RETURN:
                pane.animate().cancel();
                pane.setAlpha(1f);
                pane.setTranslationX(0f);
                pane.setTranslationY(0f);
                return;
            default:
                pane.animate().cancel();
                pane.setAlpha(1f);
                pane.setTranslationX(0f);
                pane.setTranslationY(0f);
                if (refresh ? fadeRows : changed) list.startRowFadeIn();
                return;
        }
    }

    public void reloadPane(boolean pane1) {
        reloadPane(pane1, false);
    }

    /**
     * Reloads a pane and automatically reloads the other pane too,
     * optionally preserving the current scroll position.
     */
    public void reloadPane(boolean pane1, boolean preserveScroll) {
        reloadOnePane(pane1, preserveScroll);
        reloadOnePane(!pane1, preserveScroll);
    }

    boolean isSyncingOpposite = false;

    File unwrapLocalFolder(File folder) {
        if (folder instanceof RootFile
                || folder instanceof io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile) {
            String path = folder.getAbsolutePath();
            if (isDirectLocalPath(folder, path)
                    && !PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(path)) {
                return new File(path);
            }
        }
        return folder;
    }

    private void reloadOnePane(boolean pane1, boolean preserveScroll) {
        int[] saved = preserveScroll ? capturePaneScroll(pane1) : null;
        RecyclerView pane = paneView(pane1);
        try {
            RecyclerView.Adapter<?> adapter = pane != null ? pane.getAdapter() : null;
            if (adapter instanceof MainFilesArrayAdapter filesAdapter) {
                File targetFolder = paneFolder(pane1);
                if (filesAdapter.isInZip) loadZipFolderInPane(targetFolder, filesAdapter.currentZipPath, pane1, false);
                else if (targetFolder != null) {
                    targetFolder = unwrapLocalFolder(targetFolder);
                    String targetPath = targetFolder.getAbsolutePath();
                    ShizukuListingCache.invalidatePath(targetPath);
                    PrivilegeManager.Root.invalidatePath(this, targetPath);
                    loadFolderInPaneAsync(targetFolder, pane1, false, saved != null ? () -> restorePaneScroll(pane1, saved) : null);
                }
            } else if (adapter instanceof FtpFilesArrayAdapter ftpAdapter && ftpAdapter.getItemCount() > 0)
                fetchFtpDirAndLoad(ftpAdapter.getItem(0).remoteParent(), pane1);
            else if (adapter instanceof RemoteFilesArrayAdapter remote)
                loadFolderInPane(remote.folder, pane1, false);
        } catch (Exception e) {
            new ErrorUtil(this).showError(e);
        }
        if (saved != null && pane != null && !(pane.getAdapter() instanceof MainFilesArrayAdapter)) restorePaneScroll(pane1, saved);
    }

    /** Captures first-visible position + offset so a refresh can restore it. */
    int[] capturePaneScroll(boolean pane1) {
        try {
            RecyclerView pane = paneView(pane1);
            if (pane == null || pane.getLayoutManager() == null) return null;
            if (pane.getLayoutManager() instanceof LinearLayoutManager lm) {
                int pos = lm.findFirstVisibleItemPosition();
                if (pos == RecyclerView.NO_POSITION) return null;
                View v = lm.findViewByPosition(pos);
                return new int[]{pos, v == null ? 0 : v.getTop()};
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    void restorePaneScroll(boolean pane1, int[] saved) {
        if (saved == null) return;
        try {
            RecyclerView pane = paneView(pane1);
            if (pane == null || !(pane.getLayoutManager() instanceof LinearLayoutManager lm)) return;
            // Restore before the first frame, so the fade starts at the top visible row.
            if (pane instanceof FastScrollerRecyclerView list && list.isRowFadeInRunning()
                    && saved[0] >= 0) {
                lm.scrollToPositionWithOffset(saved[0], saved[1]);
            }
            handler.post(() -> {
                try {
                    RecyclerView.Adapter<?> adapter = pane.getAdapter();
                    int count = adapter == null ? 0 : adapter.getItemCount();
                    int pos = count <= 0 ? 0 : Math.max(0, Math.min(saved[0], count - 1));
                    lm.scrollToPositionWithOffset(pos, saved[1]);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    public boolean isSameLocationInPanes() {
        if (pane1Folder == null || pane2Folder == null) return false;
        if (!pane1Folder.equals(pane2Folder)) return false;
        try {
            RecyclerView p1 = findViewById(R.id.listViewPane1);
            RecyclerView p2 = findViewById(R.id.listViewPane2);
            if (p1 != null && p2 != null
                    && p1.getAdapter() instanceof MainFilesArrayAdapter a1
                    && p2.getAdapter() instanceof MainFilesArrayAdapter a2) {
                if (a1.isInZip != a2.isInZip) return false;
                if (a1.isInZip) {
                    return Objects.equals(a1.currentZipPath, a2.currentZipPath);
                }
            }
        } catch (Exception ignored) {}
        return true;
    }

    /**
     * Whether both panes sit in the same folder, resolving symlinks so that
     * paths like /sdcard and /storage/emulated/0 count as the same place.
     * Calls into the filesystem; keep it off the UI thread where possible.
     */
    public boolean arePanesInSameFolder() {
        if (pane1Folder == null || pane2Folder == null) return false;
        if (pane1Folder.equals(pane2Folder)) return true;
        try {
            return pane1Folder.getCanonicalFile().equals(pane2Folder.getCanonicalFile());
        } catch (Exception e) {
            return false;
        }
    }

    private final Map<String, int[]> folderScrollPositions1 = new HashMap<>();
    private final Map<String, int[]> folderScrollPositions2 = new HashMap<>();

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

    public int[] getSavedScrollForLocation(boolean pane1, String key) {
        if (key == null) return null;
        try {
            return (pane1 ? folderScrollPositions1 : folderScrollPositions2).get(key);
        } catch (Exception ignored) {
            return null;
        }
    }

    public void highlightAndFocusItems(boolean pane1, Collection<String> names) {
        if (names == null || names.isEmpty()) return;
        for (String name : names) {
            if (name != null) markGreen(pane1, name);
        }
        boolean syncOther = isSameLocationInPanes();
        if (syncOther) {
            for (String name : names) {
                if (name != null) markGreen(!pane1, name);
            }
        }
        reloadPane(pane1, true);
        handler.postDelayed(() -> focusFirstItem(pane1, names), 120);
        if (syncOther) {
            handler.postDelayed(() -> focusFirstItem(!pane1, names), 120);
        }
    }

    public void highlightAndFocusItem(boolean pane1, String name) {
        if (name != null) highlightAndFocusItems(pane1, Collections.singletonList(name));
    }

    void focusFirstItem(boolean pane1, Collection<String> names) {
        try {
            RecyclerView pane = paneView(pane1);
            if (pane == null || !(pane.getLayoutManager() instanceof LinearLayoutManager lm)) return;
            RecyclerView.Adapter<?> adapter = pane.getAdapter();
            if (!(adapter instanceof MainFilesArrayAdapter filesAdapter)) return;
            int minPos = Integer.MAX_VALUE;
            for (String name : names) {
                if (name == null) continue;
                int pos = filesAdapter.findPositionByName(name);
                if (pos >= 0 && pos < minPos) {
                    minPos = pos;
                }
            }
            if (minPos != Integer.MAX_VALUE) {
                int itemHeight = pane.getChildCount() > 0 ? pane.getChildAt(0).getHeight() : (int) (pane.getResources().getDisplayMetrics().density * 56);
                int centerOffset = Math.max(0, (pane.getHeight() - itemHeight) / 2);
                lm.scrollToPositionWithOffset(minPos, centerOffset);
            }
        } catch (Exception ignored) {
        }
    }

    public void refreshPaneAfterChange(boolean pane1, String followName) {
        if (followName != null) {
            highlightAndFocusItem(pane1, followName);
        } else {
            reloadPane(pane1, true);
        }
    }

    public void flashPaneItem(boolean pane1, String name) {
        if (name != null) {
            highlightAndFocusItem(pane1, name);
        }
    }

    /** Opens {@code target}'s parent folder in {@code targetPane1} and highlights it cleanly. */
    public boolean locateFileInPane(File target, boolean targetPane1, boolean selectTargetPane) {
        if (target == null) {
            MpFeedback.show(this, getString(R.string.locate_failed), findViewById(R.id.bottomBar));
            return false;
        }
        File parent = target.getParentFile();
        if (parent == null) {
            MpFeedback.show(this, getString(R.string.locate_failed), findViewById(R.id.bottomBar));
            return false;
        }
        if (selectTargetPane) {
            clearGreen(targetPane1);
            setSelectedPane(targetPane1 ? 1 : 2);
        }
        String itemName = target.getName();
        loadFolderInPaneAsync(parent, targetPane1, true,
                () -> highlightLocatedItemAfterBind(targetPane1, itemName));
        return true;
    }

    /** Opens an archive entry's parent folder in {@code targetPane1} and highlights it cleanly. */
    public boolean locateZipEntryInPane(File zipFile, String entryFullPath,
                                        boolean targetPane1, boolean selectTargetPane) {
        if (zipFile == null || entryFullPath == null || entryFullPath.isEmpty()) {
            MpFeedback.show(this, getString(R.string.locate_failed), findViewById(R.id.bottomBar));
            return false;
        }
        String normalized = entryFullPath.replace('\\', '/');
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.isEmpty()) {
            MpFeedback.show(this, getString(R.string.locate_failed), findViewById(R.id.bottomBar));
            return false;
        }
        int slash = normalized.lastIndexOf('/');
        String parentPath = slash >= 0 ? normalized.substring(0, slash + 1) : "";
        String itemName = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        if (selectTargetPane) {
            clearGreen(targetPane1);
            setSelectedPane(targetPane1 ? 1 : 2);
        }
        loadZipFolderInPane(zipFile, parentPath, targetPane1, true,
                () -> highlightLocatedItemAfterBind(targetPane1, itemName));
        return true;
    }

    private void highlightLocatedItemAfterBind(boolean pane1, String name) {
        if (name == null || name.isEmpty() || isFinishing() || isDestroyed()) return;
        clearGreen(pane1);
        markGreen(pane1, name);
        RecyclerView pane = paneView(pane1);
        if (pane == null) return;
        pane.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (!(pane.getLayoutManager() instanceof LinearLayoutManager lm)) return;
            RecyclerView.Adapter<?> adapter = pane.getAdapter();
            if (!(adapter instanceof MainFilesArrayAdapter filesAdapter)) return;
            int pos = filesAdapter.findPositionByName(name);
            if (pos < 0) return;
            filesAdapter.notifyItemChanged(pos);
            int itemHeight = pane.getChildCount() > 0 ? pane.getChildAt(0).getHeight()
                    : (int) (pane.getResources().getDisplayMetrics().density * 56);
            int centerOffset = Math.max(0, (pane.getHeight() - itemHeight) / 2);
            lm.scrollToPositionWithOffset(pos, centerOffset);
        });
    }

    final Set<String> greenNames1 = new HashSet<>();
    final Set<String> greenNames2 = new HashSet<>();

    public static final int COLOR_DIFF_ADDED = 0xFF4CAF50;    // Green
    public static final int COLOR_DIFF_MODIFIED = 0xFFFFB300; // Amber / Yellow

    final Map<String, Integer> diffColors2 = new ConcurrentHashMap<>();

    public void setDiffColorsPane2(Map<String, Integer> colors) {
        diffColors2.clear();
        if (colors != null) diffColors2.putAll(colors);
        RecyclerView pane2 = findViewById(R.id.listViewPane2);
        if (pane2 != null && pane2.getAdapter() != null) pane2.getAdapter().notifyDataSetChanged();
    }

    public Integer getDiffColor(boolean pane1, String name) {
        if (pane1 || name == null) return null;
        return diffColors2.get(name);
    }

    public void clearDiffColors() {
        if (!diffColors2.isEmpty()) {
            diffColors2.clear();
            RecyclerView pane2 = findViewById(R.id.listViewPane2);
            if (pane2 != null && pane2.getAdapter() != null) pane2.getAdapter().notifyDataSetChanged();
        }
    }

    public void performFolderCompare() {
        File baseDir = pane1Folder;
        File targetDir = pane2Folder;
        if (baseDir == null || targetDir == null) {
            MpFeedback.show(this, getString(R.string.compare_folders_err), findViewById(R.id.bottomBar));
            return;
        }

        ProgressManager pm = new ProgressManager(this, false)
                .setCancellable(true)
                .setOperation(getString(R.string.comparing_folders));
        pm.setText(getString(R.string.comparing_folders));
        pm.setProgress(0, 1);
        pm.show();

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                FolderDiffEngine.DiffResult res =
                        FolderDiffEngine.compare(baseDir, targetDir, pm.control(), (done, total, name) -> {
                            int safeTotal = Math.max(1, total);
                            pm.setProgress(done, safeTotal);
                            pm.setItems(done, safeTotal);
                            if (name != null) pm.setFile(name);
                        });
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;

                Map<String, Integer> colorMap = new HashMap<>();
                for (Map.Entry<String, FolderDiffEngine.DiffStatus> entry : res.statusByName.entrySet()) {
                    if (entry.getValue() == FolderDiffEngine.DiffStatus.ADDED) {
                        colorMap.put(entry.getKey(), COLOR_DIFF_ADDED);
                    } else if (entry.getValue() == FolderDiffEngine.DiffStatus.MODIFIED) {
                        colorMap.put(entry.getKey(), COLOR_DIFF_MODIFIED);
                    }
                }

                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (pm.isCancelling()) return;
                    setDiffColorsPane2(colorMap);
                    String summary = getString(R.string.compare_folders_result, res.countAdded, res.countModified, res.countIdentical);
                    MpFeedback.show(MainActivity.this, summary, findViewById(R.id.bottomBar));
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)
                        || pm.isCancelling()
                        || Thread.currentThread().isInterrupted()) {
                    return;
                }
                AppExecutors.runOnUiIfAlive(this, () ->
                        new ErrorUtil(MainActivity.this).showError(e));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    public void markGreen(boolean pane1, String name) {
        if (name == null) return;
        try {
            (pane1 ? greenNames1 : greenNames2).add(name);
        } catch (Exception ignored) {
        }
    }

    public void unmarkGreen(boolean pane1, String name) {
        if (name == null) return;
        try {
            (pane1 ? greenNames1 : greenNames2).remove(name);
        } catch (Exception ignored) {
        }
    }

    public void focusAndBlinkItem(boolean pane1, String name) {
        if (name == null || name.isEmpty()) return;
        handler.postDelayed(() -> {
            try {
                RecyclerView pane = paneView(pane1);
                if (pane == null || !(pane.getLayoutManager() instanceof LinearLayoutManager lm)) return;
                RecyclerView.Adapter<?> adapter = pane.getAdapter();
                if (!(adapter instanceof MainFilesArrayAdapter filesAdapter)) return;
                int pos = filesAdapter.findPositionByName(name);
                if (pos < 0) return;
                int itemHeight = pane.getChildCount() > 0 ? pane.getChildAt(0).getHeight() : (int) (pane.getResources().getDisplayMetrics().density * 56);
                int centerOffset = Math.max(0, (pane.getHeight() - itemHeight) / 2);
                lm.scrollToPositionWithOffset(pos, centerOffset);

                // Single Green Flash: ON
                markGreen(pane1, name);
                filesAdapter.notifyItemChanged(pos);

                // Single Green Flash: OFF after 300ms
                handler.postDelayed(() -> {
                    unmarkGreen(pane1, name);
                    filesAdapter.notifyItemChanged(pos);
                }, 300);
            } catch (Exception ignored) {
            }
        }, 120);
    }

    public boolean isGreen(boolean pane1, String name) {
        if (name == null) return false;
        try {
            return (pane1 ? greenNames1 : greenNames2).contains(name);
        } catch (Exception ignored) {
            return false;
        }
    }

    public void clearGreen(boolean pane1) {
        try {
            Set<String> set = pane1 ? greenNames1 : greenNames2;
            if (set.isEmpty()) return;
            set.clear();
            RecyclerView pane = paneView(pane1);
            if (pane != null && pane.getAdapter() != null) pane.getAdapter().notifyDataSetChanged();
        } catch (Exception ignored) {
        }
    }

    final Map<String, ArchiveParent> archiveParents = new HashMap<>();
    public void noteArchiveParent(File staged, File outer, String entryPath) {
        if (staged == null || outer == null || entryPath == null) return;
        try {
            archiveParents.put(staged.getCanonicalPath(), new ArchiveParent(outer, entryPath));
        } catch (Exception ignored) {
        }
    }

    public ArchiveParent archiveParentOf(String stagedPath) {
        if (stagedPath == null) return null;
        try {
            return archiveParents.get(new File(stagedPath).getCanonicalPath());
        } catch (Exception ignored) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // ReHost implementation (io.github.abdurazaaqmohammed.re.api.ReHost).
    // The reverse-engineering domain drives these instead of importing
    // MainActivity directly; every method forwards to the existing public
    // member, so behavior is unchanged.
    // ------------------------------------------------------------------

    @Override
    public android.content.Context context() {
        return this;
    }

    @Override
    public void ensureFridaBundle(Runnable onReady) { FridaGadgetBundleDialogs.ensureBundle(this, onReady); }
    @Override
    public void ensureFridaInject(Runnable onReady) { FridaGadgetBundleDialogs.ensureInject(this, onReady); }
    @Override public Context hostContext() { return this; }
    @Override public void feedback(CharSequence message) { MpFeedback.show(this, message, findViewById(R.id.bottomBar)); }
    @Override
    public void promptDecompileAction(java.util.List<java.io.File> dexFiles, @Nullable java.io.File zipFile, String baseName, Runnable onBrowseJava) { JadxDecompileDialogs.promptDecompileAction( this, dexFiles, zipFile, baseName, onBrowseJava); }
    @Override public Handler mainHandler() { return handler; }
    @Override public boolean uiAlive() { return !isFinishing() && !isDestroyed(); }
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
        return io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReActivity.intent(
                this, file, originalFile, archive, entry);
    }

    @Override
    public void showDrawablePreviewDialog(java.io.File zipFile, String entryPath, Runnable onOpenInEditor) {
        io.github.abdurazaaqmohammed.ui.viewer.image.DrawablePreviewDialog.show(
                this, zipFile, entryPath, onOpenInEditor);
    }

    @Override
    public void showFlutterToolsDialog(android.app.Activity activity, java.io.File libFile, String fileName) {
        io.github.abdurazaaqmohammed.ui.apk.flutter.FlutterToolsDialog.showForLibrary(activity, libFile, fileName);
    }

    @Override
    public String resolvePermissionShortComment(String permission) {
        if (permission == null) return null;
        return io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalysis.resolveShortComment(this, permission);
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

    boolean isStagedArchive(File f) {
        if (f == null) return false;
        try {
            String p = f.getCanonicalPath();
            String cache = getCacheDir().getCanonicalPath();
            if (p.equals(cache) || p.startsWith(cache + File.separator)) return true;
            String codeCache = getCodeCacheDir().getCanonicalPath();
            if (p.equals(codeCache) || p.startsWith(codeCache + File.separator)) return true;
        } catch (Exception ignored) {
        }
        return false;
    }

    public void leaveArchive(File zipFile, boolean pane1) {
        leaveArchive(zipFile, pane1, null);
    }

    /**
     * Steps out of an archive that is currently open at its root. Nested archives
     * return directly to the parent archive's exact subfolder recorded in
     * {@link ArchiveParent}; other staged archives fall back to pane history,
     * and plain archives return to their containing directory.
     */
    public void leaveArchive(File zipFile, boolean pane1, @Nullable String blinkName) {
        if (zipFile == null) return;
        ArchiveParent parent = archiveParentOf(zipFile.getAbsolutePath());
        File destArchive = (parent != null && parent.outerZip() != null && parent.outerZip().exists())
                ? parent.outerZip() : null;
        guardPaneArchiveExit(pane1, destArchive, () -> leaveArchiveUnchecked(zipFile, pane1, blinkName));
    }

    private void leaveArchiveUnchecked(File zipFile, boolean pane1, @Nullable String blinkName) {
        if (zipFile == null) return;
        ArchiveParent parent = archiveParentOf(zipFile.getAbsolutePath());
        if (parent != null && parent.outerZip() != null && parent.outerZip().exists()) {
            String parentDir = parent.parentDir();
            String entryName = parent.entryName();
            String highlight = (blinkName != null && !blinkName.isEmpty())
                    ? (!entryName.isEmpty() ? entryName : blinkName)
                    : null;
            boolean synced = navigation.syncBackToArchive(pane1, zipFile, parent.outerZip(), parentDir);
            loadZipFolderInPaneUnchecked(parent.outerZip(), parentDir, pane1, !synced,
                    highlight != null ? () -> focusAndBlinkItem(pane1, highlight) : null);
            return;
        }
        if (isStagedArchive(zipFile) && navigateBack(pane1)) return;
        File outer = zipFile.getParentFile();
        if (outer != null) {
            final String targetBlink = (blinkName != null && !blinkName.isEmpty()) ? blinkName : null;
            loadFolderInPaneAsyncUnchecked(outer, pane1, true, targetBlink != null ? () -> focusAndBlinkItem(pane1, targetBlink) : null);
        }
    }

    public MainFilesArrayAdapter getCurrentFilesAdapter() {
        return paneFilesAdapter(lastPaneSelected == 1);
    }

    public RecyclerView paneView(boolean pane1) {
        return findViewById(pane1 ? R.id.listViewPane1 : R.id.listViewPane2);
    }

    public MainFilesArrayAdapter paneFilesAdapter(boolean pane1) {
        RecyclerView pane = paneView(pane1);
        if (pane != null && pane.getAdapter() instanceof MainFilesArrayAdapter adapter) return adapter;
        return null;
    }

    /** Enters the same-pane copy/move mode (long-press Copy/Move in the file menu). */
    public void startSamePanePaste(boolean move, List<Object> items, boolean pane1) {
        samePanePaste.start(move, items, pane1);
        updateBuildButtons();
    }

    public void refreshAllPanes() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post(this::refreshAllPanes);
            return;
        }
        // Programmatic refresh (onResume / returning from editors): keep scroll
        // position, but never block the main thread on storage I/O.
        try { reloadPaneAsync(true, true); } catch (Exception ignored) { }
        try { reloadPaneAsync(false, true); } catch (Exception ignored) { }
    }

    /**
     * onResume/programmatic refresh without main-thread I/O: plain folders
     * re-list on {@link #listingExecutor} with scroll preserved; archives and
     * FTP keep the synchronous path. Pull-to-refresh keeps sync
     * {@link #reloadPane} for immediate spinner semantics.
     */
    void reloadPaneAsync(boolean pane1, boolean preserveScroll) {
        final int[] saved = preserveScroll ? capturePaneScroll(pane1) : null;
        try {
            RecyclerView pane = paneView(pane1);
            if (pane == null) return;
            RecyclerView.Adapter<?> adapter = pane.getAdapter();
            // The reload below rebuilds the adapter from the raw listing; if a
            // filter is active it must be re-applied once the new adapter is
            // bound, otherwise the filter box keeps its text but nothing is
            // filtered (seen after returning to the app from another one).
            Runnable afterBind = () -> {
                if (saved != null) restorePaneScroll(pane1, saved);
                try {
                    sortFilter.applyFilterToPaneIfAny(pane1);
                } catch (Exception ignored) {
                }
            };
            if (adapter instanceof MainFilesArrayAdapter filesAdapter) {
                if (filesAdapter.isInZip) {
                    File zipFile = paneFolder(pane1);
                    if (zipFile == null) return;
                    String zipPath = StartupRestoreRules.defaultInstance.zipPathOrDefault(filesAdapter.currentZipPath);
                    loadZipFolderInPane(zipFile, zipPath, pane1, false, afterBind);
                    return;
                }
                File folder = paneFolder(pane1);
                if (folder == null) return;
                folder = unwrapLocalFolder(folder);
                loadFolderInPaneAsync(folder, pane1, false, afterBind);
            } else if (adapter instanceof RemoteFilesArrayAdapter remote) {
                loadFolderInPane(remote.folder, pane1, false);
                sortFilter.applyFilterToPaneIfAny(pane1);
            } else if (adapter instanceof FtpFilesArrayAdapter) {
                reloadPane(pane1, preserveScroll);
                sortFilter.applyFilterToPaneIfAny(pane1);
            }
            // No adapter yet (cold start): nothing to refresh.
        } catch (Exception ignored) {
        }
    }

    public void setCurrentFolder(File curr, File[] files) {
        final long headerGeneration = folderHeaderGeneration.incrementAndGet();
        if (files == null) {
            updateFolderCount(0, 0, curr, headerGeneration);
            return;
        }
        // Count from the already-listed array (root listings carry
        // isDirectory via RootFile). Re-listing with curr.listFiles()
        // returns null on root-only dirs and would show 0 folders.
        // Skip the ".." up-entry: getShownFiles() includes the parent
        // folder at index 0, which is not inside curr. A raw listing
        // from loadFolderInPane never contains curr's parent, so also
        // guard by parent equality instead of blindly skipping index 0.
        File upDir = null;
        try {
            upDir = curr == null ? null : curr.getParentFile();
        } catch (Exception ignored) {
        }
        // At filesystem root there is no parent; the adapter reuses the
        // folder itself as the ".." entry, so skip that too.
        final boolean skipFirst = files.length > 0 && (files[0] != null
                && (files[0].equals(upDir) || (upDir == null && files[0].equals(curr))));
        // One isDirectory() per entry is one stat syscall per entry. Doing that
        // on the main thread blocked the first frame of big listings such as
        // /vendor, so count in the background and post just the two numbers.
        final File folder = curr;
        statsExecutor.execute(() -> {
            int foldersCount = 0;
            for (int i = 0; i < files.length; i++) {
                File f = files[i];
                try {
                    if (f == null) continue;
                    if (i == 0 && skipFirst) continue;
                    if (f.isDirectory()) foldersCount++;
                } catch (Exception ignored) {
                }
            }
            int listed = files.length - (skipFirst ? 1 : 0);
            updateFolderCount(foldersCount, listed - foldersCount, folder, headerGeneration);
        });
    }

    private void updateFolderCount(int foldersCount, int totalCount, File curr, long headerGeneration) {
        TextView currentFolderPath = findViewById(R.id.currentFolderPath);
        final int finalFoldersCount = foldersCount;
        final int finalTotalCount = totalCount;
        final String path = curr == null ? ""
                : (curr instanceof RemoteFile remote ? remote.displayPath()
                : (curr instanceof FTPFileWrapper ftpFolder ? ftpFolder.displayPath()
                : (curr instanceof SafFile ? ((SafFile) curr).getDisplayPath() : curr.getPath())));
        handler.post(() -> {
            if (headerGeneration != folderHeaderGeneration.get()) return;
            uiHelper.applyFolderPath(currentFolderPath, path);
            this.<TextView>findViewById(R.id.folderCount)
                    .setText(rss.getString(R.string.folders_files_x, finalFoldersCount, finalTotalCount));
        });
    }

    private void navigatePathBreadcrumb(String fullPath, EditText input, AlertDialog[] dialogRef) {
        File target = new File(fullPath);
        boolean accessible = target.exists() && target.isDirectory();
        if (!accessible) {
            try {
                accessible = PrivilegeManager.Files.exists(this, fullPath)
                        && PrivilegeManager.Files.isDirectory(this, fullPath);
            } catch (Exception ignored) {
            }
        }
        if (!accessible) {
            input.setText(fullPath);
            input.setSelection(fullPath.length());
            return;
        }
        boolean isPane1 = lastPaneSelected == 1;
        if (dialogRef[0] != null) dialogRef[0].dismiss();
        loadFolderInPane(target, isPane1);
    }

    public void setCurrentPane(int pane) {
        lastPaneSelected = pane;
        paneHighlight.onPaneSelected(pane, true);
        RecyclerView.Adapter a = getCurrentPane().getAdapter();
        boolean b = a instanceof MainFilesArrayAdapter;
        applyBottomButtonEnabled(R.id.syncPaneButton,
                b || a instanceof RemoteFilesArrayAdapter,
                BottomBarButtonId.SYNC);
        if (b) {
            MainFilesArrayAdapter adapter = (MainFilesArrayAdapter) a;
            if (adapter.isInZip) {
                // Show the full archive location (zip!/inner), not just the
                // inner path: currentZipPath is "" at the archive root, which
                // would otherwise blank the header when the pane is selected.
                File zipFile = pane == 1 ? pane1Folder : pane2Folder;
                String inner = adapter.currentZipPath == null ? "" : adapter.currentZipPath;
                String display = ArchiveLocationDisplay.format(zipFile, inner);
                setCurrentFolder(display, Arrays.asList(adapter.values));
            } else {
                File curr = pane == 1 ? pane1Folder : pane2Folder;
                // ShizukuFile.listFiles() can't list; reuse the entries the adapter already shows.
                File[] shown = adapter.getShownFiles();
                if (shown == null) shown = paneFiles(pane == 1);
                // Never list here: this runs on the UI thread on every tap and
                // ShizukuFile.listFiles() spawns a shell process. The cached
                // pane array is the same data the adapter is already showing.
                setCurrentFolder(curr, shown);
            }
        } else if (a instanceof RemoteFilesArrayAdapter remote) {
            setCurrentFolder(remote.folder, remote.files);
        } else if (a instanceof FtpFilesArrayAdapter) {
            setCurrentFolder(pane == 1 ? pane1Folder : pane2Folder, paneFiles(pane == 1));
        }
        updateNavigationButtons();
    }

    public void setSelectedPane(int pane) {
        if (lastPaneSelected == pane) return;
        lastPaneSelected = pane;
        paneHighlight.onPaneSelected(pane, true);
        updateNavigationButtons();
    }

    /** Shows an archive location in the pane header in the one canonical form. */
    public void setCurrentArchiveFolder(boolean pane1, String inner, List<?> files) {
        File archive = paneFolder(pane1);
        setCurrentFolder(ArchiveLocationDisplay.format(archive, inner), files);
    }

    public void setCurrentFolder(String path, List<?> files) {
        final long headerGeneration = folderHeaderGeneration.incrementAndGet();
        AppExecutors.io().execute(() -> {
            int foldersCount = 0;
            for(Object item : files) {
                // Skip the ".." up-entry (fullPath == null): it is not inside
                // this folder and must not inflate the folder count.
                if(item instanceof ZipEntryInfo z) {
                    if (z.getFullPath() == null) continue;
                    if (z.isDirectory()) foldersCount++;
                }
                else if (item instanceof File && ((File) item).isDirectory()) foldersCount++;
            }
            int finalFoldersCount = foldersCount;
            handler.post(() -> {
                if (headerGeneration != folderHeaderGeneration.get()) return;
                TextView currentFolderPath = findViewById(R.id.currentFolderPath);
                uiHelper.applyFolderPath(currentFolderPath, path);
                this.<TextView>findViewById(R.id.folderCount).setText(
                        new StringBuilder("Folders: ").append(finalFoldersCount).append(" Files: ")
                                .append(files.size() - finalFoldersCount));
            });
        });
    }

    void checkPendingEditorResult(Intent intent) {
        if (intent != null && intent.hasExtra("pending_editor_request")) {
            int req = intent.getIntExtra("pending_editor_request", -1);
            int code = intent.getIntExtra("pending_editor_code", RESULT_CANCELED);
            Intent data = intent.getParcelableExtra("pending_editor_data");
            long seq = intent.getLongExtra("pending_editor_seq", -1L);
            intent.removeExtra("pending_editor_request");
            intent.removeExtra("pending_editor_code");
            intent.removeExtra("pending_editor_data");
            intent.removeExtra("pending_editor_seq");
            // Only dispatch the forwarded result if this call actually claimed
            // it from the queue. EditorTasks.finished may have already removed
            // and dispatched the same result via its DecorView post callback;
            // dispatching unconditionally here would deliver it twice.
            // A negative seq falls back to the oldest queued result.
            EditorTasks.Result claimed = seq >= 0
                    ? EditorTasks.getAndClearPendingResult(seq)
                    : (req >= 0 ? EditorTasks.getAndClearPendingResult() : null);
            if (claimed != null && req >= 0) {
                handler.post(() -> dispatchEditorResult(req, code, data));
            }
        }
        // Drain every queued result: independent windows can finish several
        // editors with the same requestCode before this activity resumes.
        EditorTasks.Result res;
        while ((res = EditorTasks.getAndClearPendingResult()) != null) {
            if (res.request >= 0) {
                EditorTasks.Result pending = res;
                handler.post(() -> dispatchEditorResult(pending.request, pending.code, pending.data));
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // FLAG_ACTIVITY_CLEAR_TOP from the share entry reuses this instance;
        // without this, getIntent() in onResume would keep the old extras and
        // a locate request would be silently dropped.
        try {
            setIntent(intent);
        } catch (Exception ignored) {
        }
        backExitsShare = intent != null
                && intent.getBooleanExtra(EXTRA_BACK_EXITS_SHARE, false);
        checkPendingEditorResult(intent);
        io.github.abdurazaaqmohammed.mcp.McpAutoStart.startIfEnabled(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (uiAnalysisFlow != null) uiAnalysisFlow.onResume();
        if (pendingBackgroundDrawerClose != 0) {
            int gravity = pendingBackgroundDrawerClose;
            pendingBackgroundDrawerClose = 0;
            closeDrawerByGravity(gravity, true);
        }
        checkPendingEditorResult(getIntent());
        // Bottom bar button layout may have been edited in Settings.
        try {
            refreshBottomBar();
        } catch (Exception ignored) {
        }
        isBackPressedToExit = false;
        handler.removeCallbacks(resetExitPrompt);
        // Toolbar hook entries may have changed (install/uninstall while away).
        try {
            refreshPluginToolbarButton();
        } catch (Exception ignored) {
        }
        if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.END)) {
            isRightDrawerOpen = true;
            startBatteryMonitor();
            refreshRightMenuDrawer();
            if (rightMenu != null) rightMenu.setDrawerVisible(true);
        } else {
            isRightDrawerOpen = false;
            stopBatteryMonitor();
            if (rightMenu != null) rightMenu.setDrawerVisible(false);
        }
        if (sidebar != null) {
            boolean leftOpen = drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START);
            isSidebarDrawerOpen = leftOpen;
            sidebar.setDrawerVisible(leftOpen);
        }
        if (bookmarksUI != null) {
            bookmarksUI.setDrawerVisible(isBookmarksDrawerOpen);
        }
        CURRENT = new WeakReference<>(this);
        // Pane highlight style may have changed in Settings.
        try {
            refreshVisibleFileLists();
            paneHighlight.attach();
            paneHighlight.reload();
        } catch (Exception ignored) {
        }
        try {
            applyNavButtons(lastCanGoBack, lastCanGoForward);
            RecyclerView.Adapter<?> cur = getCurrentPane().getAdapter();
            applyBottomButtonEnabled(R.id.syncPaneButton,
                    cur instanceof MainFilesArrayAdapter || cur instanceof RemoteFilesArrayAdapter,
                    BottomBarButtonId.SYNC);
            updateArchiveSaveButtons();
        } catch (Exception ignored) {
        }
        try {
            updates.register();
        } catch (Exception ignored) {
        }
        try {
            refreshSidebarAsync(getSidebarSectionOrder());
        } catch (Exception ignored) {
        }
        // Returning from editors/viewers/background may leave listings stale.
        // Invalidate elevated caches once after onStop -> onResume, then issue
        // a single async reload of both panes preserving scroll position.
        try {
            if (needsRefreshOnResume) {
                needsRefreshOnResume = false;
                for (boolean p1 : new boolean[]{true, false}) {
                    File f = paneFolder(p1);
                    if (f != null) {
                        String p = f.getAbsolutePath();
                        ShizukuListingCache.invalidatePath(p);
                        PrivilegeManager.Root.invalidatePath(this, p);
                    }
                }
            }
            refreshAllPanes();
        } catch (Exception ignored) {
        }
        // Handled AFTER refreshAllPanes: that refresh re-lists any existing
        // pane folder and bumps paneLoadGen1, which would silently cancel a
        // locate or shared-archive load started before it on warm launches.
        try {
            // Shared-entry "Archive viewer": browse the archive itself in pane 1
            // instead of locating its parent folder. locatePath was set alongside
            // it only to put startup into locate mode (pane 1 left for here).
            String openArchive = getIntent() == null ? null : getIntent().getStringExtra("openArchivePath");
            if (openArchive != null && !openArchive.isEmpty()) {
                try {
                    getIntent().removeExtra("openArchivePath");
                } catch (Exception ignored) {
                }
                try {
                    getIntent().removeExtra("locatePath");
                } catch (Exception ignored) {
                }
                openSharedArchiveInPane1(openArchive);
            }
            String locate = getIntent() == null || getIntent().hasExtra(BookmarkShortcuts.EXTRA_PATH)
                    ? null : getIntent().getStringExtra("locatePath");
            if (locate != null && !locate.isEmpty()) {
                try {
                    getIntent().removeExtra("locatePath");
                } catch (Exception ignored) {
                }
                File target = new File(locate);
                boolean isDir = PrivilegeManager.Files.isDirectory(this, target.getAbsolutePath());
                boolean isFile = !isDir && (PrivilegeManager.Files.isFile(this, target.getAbsolutePath()) || target.getParentFile() != null);
                File folder = isFile ? target.getParentFile() : target;
                boolean reachable = folder != null && (folder.exists()
                        || PrivilegeManager.Files.exists(this, folder.getAbsolutePath()));
                if (reachable) {
                    setSelectedPane(1);
                    final String itemName = isFile ? target.getName() : null;
                    final String loadedLabel = SafFile.displayPathOf(SafFs.wrap(target));
                    loadFolderInPaneAsync(folder, true, true, () -> {
                        if (itemName != null) {
                            markGreen(true, itemName);
                            boolean syncOther = isSameLocationInPanes();
                            if (syncOther) markGreen(false, itemName);
                            RecyclerView rv1 = paneView(true);
                            if (rv1 != null && rv1.getAdapter() != null) rv1.getAdapter().notifyDataSetChanged();
                            if (syncOther) {
                                RecyclerView rv2 = paneView(false);
                                if (rv2 != null && rv2.getAdapter() != null) rv2.getAdapter().notifyDataSetChanged();
                            }
                            handler.postDelayed(() -> focusFirstItem(true, Collections.singletonList(itemName)), 120);
                            if (syncOther) {
                                handler.postDelayed(() -> focusFirstItem(false, Collections.singletonList(itemName)), 120);
                            }
                        }
                        MpFeedback.show(this, rss.getString(R.string.loaded_X, loadedLabel), findViewById(R.id.bottomBar));
                    });
                } else {
                    MpFeedback.show(this, rss.getString(R.string.cannot_open_item), findViewById(R.id.bottomBar));
                    ensurePaneNotBlank(true);
                }
            }
        } catch (Exception ignored) {
        }
        try {
            if (pendingDirToLoad != null) {
                String toLoad = pendingDirToLoad;
                String toHighlight = pendingHighlightName;
                pendingDirToLoad = null;
                pendingHighlightName = null;
                boolean p1 = lastPaneSelected == 1;
                setSelectedPane(p1 ? 1 : 2);
                loadFolderInPaneAsync(new File(toLoad), p1, true, toHighlight != null ? () -> {
                    handler.postDelayed(() -> highlightAndFocusItem(p1, toHighlight), 150);
                } : null);
            }
        } catch (Exception ignored) {
        }
        // A provider location picked in the Documents providers screen. Handled
        // AFTER refreshAllPanes: that refresh re-lists the stale pane folders,
        // and because every load is generation-guarded, the last one submitted
        // wins - opening the tree first meant the plain reload silently
        // cancelled it.
        try {
            String safTree = getIntent() == null ? null : getIntent().getStringExtra("safTree");
            if (safTree != null && !safTree.isEmpty()) {
                try {
                    getIntent().removeExtra("safTree");
                } catch (Exception ignored) {
                }
                openSafTree(safTree);
            }
        } catch (Exception ignored) {
        }
        try {
            fileSearch.onActivityResume();
        } catch (Exception ignored) {
        }
        openBookmarkShortcut();
        // Keep long-press folder shortcuts in sync with bookmark edits. The
        // digest guard makes this a cheap no-op unless the folder set changed.
        io.github.abdurazaaqmohammed.ui.files.FolderShortcuts.refresh(this);
        Intent toolIntent = getIntent();
        String requestedTool = toolIntent == null ? null : toolIntent.getStringExtra(
                ToolLauncher.EXTRA_MAIN_TOOL);
        if (requestedTool != null) {
            toolIntent.removeExtra(ToolLauncher.EXTRA_MAIN_TOOL);
            handler.post(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    ToolLauncher.open(this, requestedTool);
                }
            });
        }
        maybeRun(this);
    }

    private static boolean isDirectlyReadableFile(File f) {
        if (f == null) return false;
        try {
            if (!f.isFile()) return false;
            try (InputStream in = new FileInputStream(f)) {
                return true;
            }
        } catch (Exception ignored) {
            return false;
        }
    }

    void ensurePaneNotBlank(boolean pane1) {
        try {
            RecyclerView rv = paneView(pane1);
            if (rv != null && rv.getAdapter() == null) {
                File fallback = pane1 ? homeDir1 : homeDir2;
                if (fallback == null) fallback = Environment.getExternalStorageDirectory();
                loadFolderInPaneAsync(fallback, pane1, false);
            }
        } catch (Exception ignored) {
        }
    }

    void openSharedArchiveInPane1(String openArchive) {
        File archive = new File(openArchive);
        if (isDirectlyReadableFile(archive)) {
            loadZipFolderInPane(archive, "", true, false,
                    () -> MpFeedback.show(this, rss.getString(R.string.loaded_X, archive.getName()), findViewById(R.id.bottomBar)));
            return;
        }
        if (PrivilegeManager.Files.fileOpsOn(this)) {
            AppExecutors.io().execute(() -> {
                File staged = null;
                try {
                    if (PrivilegeManager.Files.elevatedExists(this, openArchive)) {
                        staged = PrivilegeManager.Files.stageForRead(this, openArchive);
                    }
                } catch (Exception ignored) {
                }
                final File ready = staged;
                handler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (ready != null && isDirectlyReadableFile(ready)) {
                        loadZipFolderInPane(ready, "", true, false,
                                () -> MpFeedback.show(this, rss.getString(R.string.loaded_X, archive.getName()), findViewById(R.id.bottomBar)));
                    } else {
                        MpFeedback.show(this, rss.getString(R.string.cannot_open_item), findViewById(R.id.bottomBar));
                        ensurePaneNotBlank(true);
                    }
                });
            });
            return;
        }
        MpFeedback.show(this, rss.getString(R.string.cannot_open_item), findViewById(R.id.bottomBar));
        ensurePaneNotBlank(true);
    }

    void openBookmarkShortcut() {
        Intent intent = getIntent();
        if (intent == null || !BookmarkShortcuts.ACTION_OPEN.equals(intent.getAction())) return;
        String path = intent.getStringExtra(BookmarkShortcuts.EXTRA_PATH);
        if (path == null || path.isEmpty()) return;
        boolean directory = intent.getBooleanExtra(BookmarkShortcuts.EXTRA_DIRECTORY, true);
        intent.removeExtra(BookmarkShortcuts.EXTRA_PATH);
        intent.removeExtra("locatePath");
        AppExecutors.io().execute(() -> {
            File target;
            try {
                SafFs.init(this);
                target = SafFs.isSafPath(path)
                        ? SafFs.statWrap(path)
                        : io.github.abdurazaaqmohammed.util.io.PathCaseResolver.resolve(path);
                if (!SafFs.isSaf(target)
                        && !PrivilegeManager.Files.exists(this, target.getAbsolutePath())) {
                    handler.post(() -> MpFeedback.show(this, getString(R.string.cannot_open_item), findViewById(R.id.bottomBar)));
                    return;
                }
                if (!(target instanceof SafFile) && directory) {
                    target = new RootFile(path, true, true, false, 0, 0, "d");
                }
            } catch (Exception error) {
                handler.post(() -> new ErrorUtil(this).showError(error));
                return;
            }
            File resolved = target;
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                setSelectedPane(1);
                if (directory) {
                    loadFolderInPaneAsync(resolved, true, true);
                } else {
                    File parent = resolved.getParentFile();
                    if (parent == null) { MpFeedback.show(this, getString(R.string.cannot_open_item), findViewById(R.id.bottomBar)); return; }
                    loadFolderInPaneAsync(parent, true, true, () -> {
                        highlightAndFocusItem(true, resolved.getName());
                        var adapter = paneFilesAdapter(true);
                        if (adapter != null) adapter.getFileOpener().handleFileClick(resolved, resolved.getName());
                    });
                }
            });
        });
    }
    /**
     * Handles the first-run flow on fresh installs once storage permission is granted:
     * silently checks the default external MP Manager folder for an existing automatic
     * preferences backup and, only when one is found, offers to restore it. There is
     * no folder-choice prompt; when nothing is found the flow simply completes, which
     * also releases the gate that holds automatic backups during first run.
     * (Previously {@code FirstRunSetupHelper}.)
     */
    private static boolean flowActive;
    private static WeakReference<MainActivity> activeActivity;
    private static AlertDialog activeDialog;

    public static void maybeRun(MainActivity activity) {
        if (!isAlive(activity)) return;
        if (!SettingsAutoBackupManager.shouldRunFirstStartFlow(activity)) return;

        if (flowActive) {
            if (activeActivity != null && activeActivity.get() == activity) {
                return;
            }
            dismissActiveDialog();
        }

        flowActive = true;
        activeActivity = new WeakReference<>(activity);
        checkForBackupAndPrompt(activity);
    }

    public static boolean isFlowActive() {
        return flowActive;
    }

    public static void onHostDestroyed(MainActivity activity) {
        if (activeActivity != null && activeActivity.get() == activity) {
            dismissActiveDialog();
            clearState();
        }
    }

    private static void dismissActiveDialog() {
        try {
            if (activeDialog != null && activeDialog.isShowing()) {
                activeDialog.dismiss();
            }
        } catch (Exception ignored) {
        }
        activeDialog = null;
    }

    private static void clearState() {
        activeDialog = null;
        activeActivity = null;
        flowActive = false;
    }

    private static boolean isAlive(MainActivity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private static boolean isCurrentHostAlive(MainActivity activity) {
        return isAlive(activity) && flowActive
                && activeActivity != null && activeActivity.get() == activity;
    }

    private static void checkForBackupAndPrompt(MainActivity activity) {
        AppExecutors.io().execute(() -> {
            File primary = SettingsAutoBackupManager.getDefaultAutoBackupFile();
            final SettingsBackupHelper.BackupMetadata found =
                    SettingsBackupHelper.inspectBackupFile(primary);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (!isCurrentHostAlive(activity)) return;
                if (found == null) {
                    SettingsAutoBackupManager.markFirstRunHandled(activity, false);
                    clearState();
                    return;
                }
                showRestoreDialog(activity, found);
            });
        });
    }

    private static void showRestoreDialog(MainActivity activity,
                                          SettingsBackupHelper.BackupMetadata meta) {
        if (!isCurrentHostAlive(activity)) return;
        dismissActiveDialog();
        String formattedTime = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(new Date(meta.timestamp));
        String message = activity.getString(R.string.first_run_restore_message,
                meta.file.getAbsolutePath(), formattedTime);

        activeDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.first_run_restore_title)
                .setMessage(message)
                .setCancelable(false)
                .setPositiveButton(R.string.first_run_restore_action, (d, w) ->
                        applyRestore(activity, meta))
                .setNegativeButton(R.string.first_run_skip_action, (d, w) -> {
                    SettingsAutoBackupManager.markFirstRunHandled(activity, true);
                    clearState();
                }));
    }

    private static void applyRestore(MainActivity activity,
                                     SettingsBackupHelper.BackupMetadata meta) {
        AppExecutors.io().execute(() -> {
            try {
                SettingsAutoBackupManager.beginSuppress();
                final String locales;
                try {
                    locales = SettingsBackupHelper.importFromFileReturningLocales(activity, meta.file);
                    SettingsAutoBackupManager.markFirstRunHandled(activity, false);
                    SettingsAutoBackupManager.syncBaselineFromCurrent(activity);
                } finally {
                    SettingsAutoBackupManager.endSuppress();
                }
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    clearState();
                    MpFeedback.show(activity, activity.getString(R.string.settings_imported), null);
                    ThemeRegistry.reload(activity);
                    AppFont.invalidate();
                    boolean localeChanged = SettingsBackupHelper.applyAppLocalesIfNeeded(locales);
                    if (!localeChanged && isAlive(activity)) {
                        activity.recreate();
                    }
                });
            } catch (Exception e) {
                SettingsAutoBackupManager.markFirstRunHandled(activity, true);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    clearState();
                    MpFeedback.show(activity,
                            activity.getString(R.string.import_settings_failed) + ": " + e.getMessage(), null);
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        onHostDestroyed(this);
        if (legacyResetDialog != null && legacyResetDialog.isShowing()) {
            legacyResetDialog.dismiss();
        }
        legacyResetDialog = null;
        if (uiAnalysisFlow != null) uiAnalysisFlow.onDestroy();
        stopBatteryMonitor();
        // Drop any in-flight background listing so it never touches dead views.
        invalidatePaneLoad(true);
        invalidatePaneLoad(false);
        network.close();
        ftp.close();
        // Shared pools must never be shut down. The invalidatePaneLoad calls
        // above regenerate the generation tokens, so late results drop on arrival.
        try {
            File cache = getCacheDir();
            File[] kids = cache.listFiles();
            if (kids != null) {
                for (File k : kids) {
                    if (java.util.Arrays.asList("root_staging", "pack-downloads", "cortex-download").contains(k.getName())
                            || (k.getName().equals(ArchiveStagingStore.STAGING_DIR_NAME)
                                    && (ArchiveSaveRules.defaultInstance.needsAttention(uiPrefs().deferredArchiveSave(), ArchiveStagingStore.hasAnyDirtySession())))) {
                        continue;
                    }
                    FileUtils.deleteTree(k, null);
                }
            }
        } catch (Exception ignored) {
        }
        sidebar.unregister();
        // Keep PackageMonitoringService running when Android destroys this
        // Activity, so a UI Analysis session survives task removal. The
        // overlay, the notification, and the full exit path stop it.
        if (isServiceBound) {
            try {
                unbindService(serviceConnection);
            } catch (RuntimeException ignored) {
                // The connection is already gone after a relaunch.
            }
            isServiceBound = false;
        }
        super.onDestroy();
    }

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
        if (isFinishing()) return;
        guardAppExit(this::performExitApp);
    }

    private void performExitApp() {
        if (isFinishing()) return;
        // Cancel transfers and file operations first: this unwinds Java workers
        // and signals elevated shells before the process goes away.
        try {
            ProgressManager.cancelAll();
        } catch (Exception ignored) {
        }
        try {
            CacheCleaner.stopQuiet();
        } catch (Exception ignored) {
        }
        // Player: release the MediaPlayer, then drop the foreground service and
        // its media notification.
        try {
            UiPortsNetPlayer.playerSession().clearQueue();
        } catch (Exception ignored) {
        }
        try {
            stopService(new Intent(this, MusicService.class));
        } catch (Exception ignored) {
        }
        // FTP server: the service only owns the notification; the server socket
        // lives in FtpController, so both must be torn down.
        try {
            stopService(new Intent(this, FtpForegroundService.class));
            stopService(new Intent(this, SftpServerService.class));
        } catch (Exception ignored) {
        }
        try {
            if (FtpController.ftpServer != null) {
                FtpController.ftpServer.stop();
                FtpController.ftpServer = null;
            }
        } catch (Exception ignored) {
        }
        try {
            ftp.close();
        } catch (Exception ignored) {
        }
        // MCP HTTP server foreground service.
        try {
            stopService(new Intent(this, McpServerService.class));
        } catch (Exception ignored) {
        }
        // Logcat capture service (its reader can keep root/Shizuku pipes open).
        try {
            LogcatService.stop(this);
        } catch (Exception ignored) {
        }
        // Screen recording foreground service.
        try {
            startService(new Intent(this, ScreenCaptureService.class)
                    .setAction(ScreenCaptureService.ACTION_STOP));
        } catch (Exception ignored) {
        }
        // Color picker overlay + media projection.
        try {
            ServiceState.getInstance().stopColorPickerService(this);
        } catch (Exception ignored) {
        }
        // Layout inspector: stop its UsageStats polling and hide its notification.
        try {
            DataRepository.getInstance().updateStatus(false);
        } catch (Exception ignored) {
        }
        try {
            if (isServiceBound) {
                unbindService(serviceConnection);
                isServiceBound = false;
            }
        } catch (Exception ignored) {
        }
        try {
            stopService(new Intent(this, PackageMonitoringService.class));
        } catch (Exception ignored) {
        }
        // Remote/SMB/WebDAV sessions and their worker pool.
        try {
            network.close();
        } catch (Exception ignored) {
        }
        try {
            updates.unregister();
        } catch (Exception ignored) {
        }
        // Remove every notification this app posted (progress, music, FTP, MCP,
        // logcat, screen capture, color picker, inspector, ...).
        try {
            NotificationManagerCompat.from(this).cancelAll();
        } catch (Exception ignored) {
        }
        try {
            PrivilegeManager.Staging.cleanup(this, 0L);
        } catch (Exception ignored) {
        }
        finishAffinity();
        // Let onPause/onDestroy and service teardown run, then kill the process
        // so nothing can keep running in the background after "Exit".
        handler.postDelayed(() -> {
            Process.killProcess(Process.myPid());
            System.exit(0);
        }, 500);
    }

    /** Recycle bin browser: restore / permanently delete binned items. */
    void showRecycleBinDialog() {
        AppExecutors.io().execute(() -> {
            RecycleBin.purgeExpired(this);
            List<RecycleBin.Entry> entries =
                    RecycleBin.entries(this);
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (entries.isEmpty()) {
                    AlertDialog emptyDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.recycle_bin)
                            .setMessage(R.string.recycle_bin_empty)
                            .setPositiveButton(android.R.string.ok, null));
                    DialogUtil.applyAppFont(emptyDialog);
                    return;
                }
                CharSequence[] labels = new CharSequence[entries.size()];
                DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
                for (int i = 0; i < entries.size(); i++) {
                    RecycleBin.Entry e = entries.get(i);
                    String when = e.deletedAt > 0 ? df.format(new Date(e.deletedAt)) : "";
                    labels[i] = e.displayName() + (when.isEmpty() ? "" : "\n" + when)
                            + (e.originPath == null || e.originPath.isEmpty()
                            ? "" : "\n" + rss.getString(R.string.deleted_from_x, e.originPath));
                }
                AlertDialog binDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                        .setTitle(getString(R.string.recycle_bin) + " (" + entries.size() + ")")
                        .setItems(labels, (dialog, which) ->
                                showRecycleBinItemDialog(entries.get(which)))
                        .setNeutralButton(R.string.empty_recycle_bin, (dialog, which) -> {
                            AlertDialog emptyConfirm = DialogUtil.showHorizontal(BaseDialog.builder(MainActivity.this)
                                    .setTitle(R.string.empty_recycle_bin)
                                    .setMessage(R.string.empty_recycle_bin_confirm)
                                    .setPositiveButton(R.string.delete, (d, w) -> {
                                        RecycleBin.emptyBin(MainActivity.this);
                                        MpFeedback.show(MainActivity.this,
                                                getString(R.string.recycle_bin_emptied),
                                                findViewById(R.id.bottomBar));
                                    })
                                    .setNegativeButton(android.R.string.cancel, null));
                            DialogUtil.applyAppFont(emptyConfirm);
                        })
                        .setNegativeButton(android.R.string.cancel, null));
                DialogUtil.applyAppFont(binDialog);
            });
        });
    }

    private void showRecycleBinItemDialog(RecycleBin.Entry entry) {
        String[] actions = {rss.getString(R.string.restore), rss.getString(R.string.delete_forever)};
        AlertDialog itemDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(entry.displayName())
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        AppExecutors.io().execute(() -> {
                            RecycleBin.RestoreResult res = RecycleBin.restoreEntry(MainActivity.this, entry);
                            AppExecutors.runOnUiIfAlive(MainActivity.this, () -> {
                                if (res != null && res.restoredFile != null) {
                                    File restored = res.restoredFile;
                                    MpFeedback.show(MainActivity.this,
                                            rss.getString(R.string.restore_to_x, restored.getAbsolutePath()),
                                            findViewById(R.id.bottomBar));
                                    File parent = restored.getParentFile();
                                    if (parent != null
                                            && (parent.equals(pane1Folder) || parent.equals(pane2Folder))) {
                                        refreshPaneAfterChange(parent.equals(pane1Folder), restored.getName());
                                    }
                                } else {
                                    MpFeedback.show(MainActivity.this,
                                            getString(R.string.restore_failed),
                                            findViewById(R.id.bottomBar));
                                }
                            });
                        });
                    } else {
                        AppExecutors.io().execute(() -> {
                            boolean ok = RecycleBin.deleteEntry(MainActivity.this, entry);
                            if (!ok) AppExecutors.runOnUiIfAlive(MainActivity.this, () ->
                                    MpFeedback.show(MainActivity.this,
                                            getString(R.string.delete_forever_failed),
                                            findViewById(R.id.bottomBar)));
                        });
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(itemDialog);
    }

    public void showFindInFilesDialog() {
        fileSearch.showFindInFilesDialog();
    }

    public void showSettingsDialog() {
        startActivity(new Intent(this, MainSettingsActivity.class));
    }

    /** Rebuilds the configurable bottom bar (normal or selection mode) from preferences. */
    public void refreshVisibleFileLists() {
        for (int id : new int[]{R.id.listViewPane1, R.id.listViewPane2}) {
            RecyclerView pane = findViewById(id);
            if (pane == null) continue;
            RecyclerView.Adapter<?> adapter = pane.getAdapter();
            if (adapter instanceof MainFilesArrayAdapter mfa) {
                mfa.reloadDisplayPrefs();
            } else if (adapter instanceof FtpFilesArrayAdapter ftpAdapter) {
                ftpAdapter.reloadDisplayPrefs();
            } else if (adapter instanceof RemoteFilesArrayAdapter remoteAdapter) {
                remoteAdapter.reloadDisplayPrefs();
            } else if (adapter != null) {
                adapter.notifyDataSetChanged();
            }
        }
    }

    public void refreshBottomBar() {
        if (bottomBarBinder != null) bottomBarBinder.bind();
    }

    void maybePromptLegacyBottomBarReset() {
        if (isFinishing() || isDestroyed()) return;
        if (legacyResetDialog != null && legacyResetDialog.isShowing()) return;
        if (!UiPortsPrefs.bottomBarItems().needsLegacyResetPrompt()) {
            UiPortsPrefs.bottomBarItems().markLegacyResetPromptHandled();
            return;
        }
        legacyResetDialog = dialogUtil.getDialogBuilder()
                .setTitle(R.string.bottom_bar_v2_reset_title)
                .setMessage(R.string.bottom_bar_v2_reset_message)
                .setCancelable(false)
                .setPositiveButton(R.string.bottom_bar_v2_reset_btn, (d, w) -> {
                    UiPortsPrefs.bottomBarItems().resetLegacyAndMarkHandled();
                    refreshBottomBar();
                })
                .setNegativeButton(R.string.bottom_bar_v2_keep_btn, (d, w) ->
                        UiPortsPrefs.bottomBarItems().markLegacyResetPromptHandled())
                .show();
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

    private void startBatteryMonitor() {
        if (handler != null) {
            handler.removeCallbacks(batteryTicker);
            updateBatteryStatus();
            handler.postDelayed(batteryTicker, 1000);
        }
    }

    private void stopBatteryMonitor() {
        if (handler != null) {
            handler.removeCallbacks(batteryTicker);
        }
    }

    private int readBatteryCurrent(BatteryManager bm, boolean isCharging) {
        int cur = 0;
        if (bm != null) {
            cur = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        }
        if (cur == Integer.MIN_VALUE || cur == 0) {
            try (BufferedReader reader = new BufferedReader(new FileReader("/sys/class/power_supply/battery/current_now"))) {
                String line = reader.readLine();
                if (line != null) {
                    cur = Integer.parseInt(line.trim());
                }
            } catch (Exception ignored) {
                try (BufferedReader reader = new BufferedReader(new FileReader("/sys/class/power_supply/bms/current_now"))) {
                    String line = reader.readLine();
                    if (line != null) {
                        cur = Integer.parseInt(line.trim());
                    }
                } catch (Exception ignored2) {
                }
            }
        }
        int curMa = Math.abs(cur) > 10000 ? cur / 1000 : cur;
        return isCharging ? Math.abs(curMa) : -Math.abs(curMa);
    }

    private void updateBatteryStatus() {
        if (batteryMonitorText == null) return;
        try {
            Intent batteryIntent = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (batteryIntent == null) return;

            int rawTemp = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            float tempC = rawTemp / 10.0f;
            if (tempC <= 0.0f) {
                try (BufferedReader reader = new BufferedReader(new FileReader("/sys/class/power_supply/battery/temp"))) {
                    String line = reader.readLine();
                    if (line != null) {
                        int t = Integer.parseInt(line.trim());
                        tempC = t > 100 ? t / 10.0f : (float) t;
                    }
                } catch (Exception ignored) {
                }
            }

            int voltMv = batteryIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
            if (voltMv > 100000) voltMv /= 1000;
            if (voltMv <= 0) {
                try (BufferedReader reader = new BufferedReader(new FileReader("/sys/class/power_supply/battery/voltage_now"))) {
                    String line = reader.readLine();
                    if (line != null) {
                        int v = Integer.parseInt(line.trim());
                        voltMv = v > 100000 ? v / 1000 : v;
                    }
                } catch (Exception ignored) {
                }
            }

            int status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
            boolean isCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL);

            BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
            int curMa = readBatteryCurrent(bm, isCharging);

            float watts = (Math.abs(curMa) * (voltMv > 0 ? voltMv : 4000)) / 1000000.0f;

            String text = String.format(Locale.US, "%.1f\u00B0C  %d mA (%.1fW)", tempC, curMa, watts);
            batteryMonitorText.setText(text);
            if (batteryMonitorText.getVisibility() != View.VISIBLE) {
                batteryMonitorText.setVisibility(View.VISIBLE);
            }
        } catch (Exception ignored) {
        }
    }

    public void showHiddenFilesMenu(View anchor) {
        io.github.abdurazaaqmohammed.domain.prefs.UiStorePort.Store prefs =
                UiPortsPrefs.uiStore()
                        .open(this.getPackageName() + "_preferences");
        RecyclerView.Adapter a = getCurrentPane().getAdapter();
        PopupMenus.show(anchor, menu -> {
            MenuItem sysItem = menu.add(0, 1, 0, getString(R.string.menu_show_system_hidden));
            sysItem.setCheckable(true).setChecked(prefs.getBoolean("show_system_hidden", false));
            MenuItem manItem = menu.add(0, 2, 0, getString(R.string.menu_show_manual_hidden));
            manItem.setCheckable(true).setChecked(prefs.getBoolean("show_manually_hidden", false));
            if (a instanceof MainFilesArrayAdapter adapter) {
                MenuItem hideSel = menu.add(0, 3, 0, getString(R.string.menu_hide_selected));
                hideSel.setEnabled(adapter.isMultiSelectMode());
                menu.add(0, 4, 0, getString(R.string.edit_hidden_files)).setIcon(R.drawable.baseline_drive_file_rename_outline_24);
            }
        }, item -> {
            switch (item.getItemId()) {
                case 1: {
                    boolean isChecked = !item.isChecked();
                    item.setChecked(isChecked);
                    prefs.edit().putBoolean("show_system_hidden", isChecked).apply();
                    reloadCurrentFolder();
                    break;
                }
                case 2: {
                    boolean isChecked = !item.isChecked();
                    item.setChecked(isChecked);
                    prefs.edit().putBoolean("show_manually_hidden", isChecked).apply();
                    reloadCurrentFolder();
                    break;
                }
                case 3: {
                    if (a instanceof MainFilesArrayAdapter adapter) {
                        Set<String> manualHidden = new HashSet<>(prefs.getStringSet("manually_hidden_files", new HashSet<>()));
                        for (Object obj : adapter.getSelectedFiles()) {
                            if (obj instanceof File)
                                manualHidden.add(((File) obj).getPath());
                            else if (obj instanceof ZipEntryInfo)
                                manualHidden.add(((ZipEntryInfo) obj).getFullPath());
                        }
                        prefs.edit().putStringSet("manually_hidden_files", manualHidden).apply();
                        adapter.clearSelection();
                        reloadCurrentFolder();
                    }
                    break;
                }
                case 4:
                    showEditHiddenFilesDialog();
                    break;
            }
            return true;
        });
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
