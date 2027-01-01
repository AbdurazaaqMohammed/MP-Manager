package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.ui.system.BatteryMonitorHelper;
import io.github.abdurazaaqmohammed.ui.system.LogcatService;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.ui.common.util.CopyUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.editor.EditorTasks;

import static io.github.abdurazaaqmohammed.util.io.FileUtils.doesNotHaveStoragePerm;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.sun.security.provider.JavaKeyStoreProvider;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import androidx.annotation.Nullable;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.bottomsheet.BottomSheetBehavior;

import io.github.abdurazaaqmohammed.ui.apk.Aapt2DecompileDialog;
import io.github.abdurazaaqmohammed.ui.apk.BuildApkDialogHelper;

import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.io.File;
import java.security.Security;

import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;

public final class MainSetupOps {
    private final MainActivity main;

    MainSetupOps(MainActivity activity) {
        this.main = activity;
    }

    void onCreate(Bundle savedInstanceState) {
        main.backExitsShare = main.getIntent() != null
                && main.getIntent().getBooleanExtra(main.EXTRA_BACK_EXITS_SHARE, false);
        io.github.abdurazaaqmohammed.ui.system.ToolShortcuts.syncPinnedShortcutsWithTheme( main, ThemeRegistry.currentEpoch());
        // BaseActivity applied the ThemeRegistry plugin; sync legacy fields for
        // status-bar tinting, icon colors and intent extras during transition.
        main.theme = ThemeRegistry.currentStyleRes(main);
        main.systemTheme = BuiltInThemes.SYSTEM_DEFAULT_ID.equals(ThemeRegistry.appliedBaseId(main));
        io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort settings = UiPortsPrefs.appSettingsPrefs();
        PrivilegeManager.Shizuku.init(main);
        io.github.abdurazaaqmohammed.re.api.ReHostHolder.bind(main);
        main.store().preload();
        // Logcat capture is opt-in at app start; opening the Logcat screen
        // always starts it regardless of this preference.
        if (UiPortsPrefs.appSettingsPrefs()
                .getBoolean(LogcatService.PREF_AUTO_START, false)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && !doesNotHaveStoragePerm(main)
                    && !UiPortsPrefs.appSettingsPrefs()
                            .getBoolean(LogcatService.PREF_NOTIF_PROMPTED, false)
                    && ContextCompat.checkSelfPermission(main, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                // Prompt once only. Do not ask again on every cold start.
                UiPortsPrefs.appSettingsPrefs()
                        .putBoolean(LogcatService.PREF_NOTIF_PROMPTED, true);
                SystemToolsFlowOps.requestNotificationPermission(main, () -> {
                    if (LogcatService.canPostNotifications(main)) {
                        LogcatService.refreshNotification();
                    }
                });
            }
            LogcatService.start(main);
        }
        if (main.uiPrefs().folderSizeMode() != io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort.FOLDER_SIZE_NONE) {
            main.store().preload();
        }
        // Point REAndroid at private framework storage before any decode/build
        // can read the default location.
        main.uiPrefs().frameworkDir();
        // PrivilegeManager.shizuku().warmUp() does binder IPC: deferred to runWhenIdle below,
        // never on the cold-start critical path.
        //WindowCompat.setDecorFitsSystemWindows(getWindow(), true);

        main.setContentView(R.layout.activity_main);
        setupPaneDivider(savedInstanceState);
        setupSystemBars();
        main.paneHighlight.attach();
        main.checkStoragePerm();
        io.github.abdurazaaqmohammed.mcp.McpAutoStart.startIfEnabled(main);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) main.mediaProjectionManager = (MediaProjectionManager) main.getSystemService(main.MEDIA_PROJECTION_SERVICE);
        // App language is applied by AppCompatDelegate per-app locales
        // (see SettingsController.setupLanguageSettings + res/xml/locales_config.xml).
        // Translated strings come from the active downloadable language pack.
        main.rss = main.getResources();
        AppExecutors.io().execute(() -> {
            Security.addProvider(new BouncyCastleProvider());
            Security.addProvider(new JavaKeyStoreProvider());
        });

        main.requestPermissionLauncher = main.registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> { });

        main.handler = AppExecutors.mainHandler();
        main.navigation.restore(main);
        main.drawerLayout = main.findViewById(R.id.drawer_layout);
        main.batteryMonitorText = main.findViewById(R.id.batteryMonitorText);
        main.batteryTicker = BatteryMonitorHelper.createBatteryTicker(main, main.handler, main.batteryMonitorText,
                () -> main.isRightDrawerOpen && main.uiAlive());
        View sidebarDrawer = main.findViewById(R.id.sidebar_drawer);

        if (sidebarDrawer.getBackground() instanceof GradientDrawable sidebarBackground) {
//            sidebarBackground.setColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.BLACK));
//            sidebarDrawer.setBackground(sidebarBackground);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            sidebarDrawer.setClipToOutline(true);
        }
        main.bottomSheetBehavior = BottomSheetBehavior.from(main.findViewById(R.id.bookmarks_drawer));
        main.bottomSheetBehavior.setPeekHeight(0, false); // animate=false, keeps it hidden
        main.bottomSheetBehavior.setHideable(true); // allows fully hidden state
        main.bottomSheetBehavior.setSkipCollapsed(true); // swipe down dismisses directly without leaving a strip
        main.bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN); // truly hidden at start
        DrawerStateOps.bindBookmarksSheet(main);
        DrawerStateOps.bindDrawerListener(main);

        // History list + bookmarks pager are built on first drawer open
        // (see ensureBookmarksReady): HistoryAdapter, Gson loads and the
        // ViewPager2/TabLayoutMediator wiring never run on cold start.

        View.OnClickListener toggleSidebarDrawer = v -> {
            if (main.drawerLayout.isDrawerOpen(GravityCompat.START))
                DrawerFlowOps.closeSidebarDrawer(main);
            else
                main.openSidebarDrawer();
        };

        main.findViewById(R.id.sidebarTitle).setOnClickListener(v -> main.uiHelper.showAboutDialog());
        main.setupSidebar();
        // Right (more) menu builds ~13 rows of views on the UI thread; prebuild it shortly
        // after startup, off the cold-start path, so the first open is instant (the left
        // sidebar follows the same deferred pattern via ensureSidebarReady()).
        main.handler.postDelayed(main::refreshRightMenuDrawer, 600);
        main.setupBottomBarGestures();
        LinearLayout bottomBar = main.findViewById(R.id.bottomBar);
        bottomBar.setOnTouchListener(main.bottomBarTouchListener);
        for (int i = 0; i < bottomBar.getChildCount(); i++) {
            bottomBar.getChildAt(i).setOnTouchListener(main.bottomBarTouchListener);
        }
        main.bottomBarBinder = new BottomBarViewBinder(main);
        main.bottomBarBinder.bind();
        View bottomBarExtraRow = main.findViewById(R.id.bottomBarExtraRow);
        if (bottomBarExtraRow != null) {
            bottomBarExtraRow.setOnTouchListener(main.bottomBarTouchListener);
        }
        main.handler.post(main::maybePromptLegacyBottomBarReset);
        // Respect the independent-window setting: when it is on, editor tasks must stay
        // visible in Recents as their own cards instead of being force-hidden.
        main.runWhenIdle(() -> EditorTasks.updateRecentsVisibility(main,
                EditorTasks.showEditorTasksInRecents(main)));

        main.findViewById(R.id.hamburgerMenu).setOnClickListener(toggleSidebarDrawer);

        main.dialogUtil = new DialogUtil(main);
        main.uiHelper = new UIHelper(main);

        main.logEnabled = settings.getBoolean("logEnabled", false);
        main.systemTheme = BuiltInThemes.SYSTEM_DEFAULT_ID.equals(ThemeRegistry.appliedBaseId(main));
        String homeDir1Path = settings.getString("home1", null);
        main.homeDir1 = TextUtils.isEmpty(homeDir1Path) ? Environment.getExternalStorageDirectory() : new File(homeDir1Path);
        String homeDir2Path = settings.getString("home2", null);
        main.homeDir2 = TextUtils.isEmpty(homeDir2Path) ? Environment.getExternalStorageDirectory() : new File(homeDir2Path);
        // signatureKeyPath intentionally NOT resolved here: getDebugKeystore()
        // does KeyStore I/O on the caller thread and nothing reads this field
        // (sign flows read the "keyPath" pref directly). Resolved lazily if ever needed.
        RecyclerView pane1 = main.findViewById(R.id.listViewPane1);
        RecyclerView pane2 = main.findViewById(R.id.listViewPane2);

        pane1.setLayoutManager(new LinearLayoutManager(main));
        pane2.setLayoutManager(new LinearLayoutManager(main));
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
        main.handler.post(() -> {
            TextView currentFolderView = main.findViewById(R.id.currentFolderPath);
            main.uiHelper.applyFolderPath(currentFolderView, TextUtils.isEmpty(homeDir1Path) ? Environment.getExternalStorageDirectory().getPath() : homeDir1Path);
            currentFolderView.setOnLongClickListener(v -> {
                Haptics.perform(v, Haptics.Event.LONG_PRESS);
                CopyUtil.copyToClipboard(main, UIHelper.fullTextOf((TextView) v));
                return true;
            });
            BottomBarEntryDialogsOps.bindPathEntryDialog(main, currentFolderView);
            BottomBarEntryDialogsOps.bindAddButton(main);
            BottomBarEntryDialogsOps.bindSyncPaneButton(main);

            BottomBarEntryDialogsOps.bindMoreOptionsMenu(main);
            main.setupPluginToolbarButton();

            BottomBarEntryDialogsOps.bindUpButton(main);
        });

        final String locate = main.getIntent() == null ? null : main.getIntent().getStringExtra("locatePath");
        final Bundle startupState = savedInstanceState;
        final File startHome1 = main.homeDir1;
        final File startHome2 = main.homeDir2;
        StartupLoadOps.runStartupLoads(main, locate, startupState, startHome1, startHome2, settings);
    }

    void setupPaneDivider(@Nullable Bundle savedInstanceState) {
        if (main.paneSplitController == null) main.paneSplitController = new PaneSplitController(main);
        main.paneSplitController.setupPaneDivider(savedInstanceState);
    }

    public void setPaneResizeMode(boolean enabled) {
        if (main.paneSplitController == null) main.paneSplitController = new PaneSplitController(main);
        main.paneSplitController.setPaneResizeMode(enabled);
    }

    void setupSystemBars() {
        // Global insets are applied in BaseActivity; status/navigation bar tinting and
        // light-icon appearance come from the shared ThemeRegistry
        // implementation so every activity renders bars identically.
        ThemeRegistry.applySystemBars(main);
    }

    void setupPullToRefresh() {
        ((SwipeRefreshLayout) main.findViewById(R.id.swipeRefreshPane1)).setOnRefreshListener(() -> main.refreshPane(true));
        ((SwipeRefreshLayout) main.findViewById(R.id.swipeRefreshPane2)).setOnRefreshListener(() -> main.refreshPane(false));
    }

    public void showBuildApkDialog(File folder, String buildType, boolean saveNextToFolder) {
        BuildApkDialogHelper.showBuildApkDialog(main, folder, buildType, saveNextToFolder,
                main.uiHelper.showSignSettingsDialog(), main::reloadCurrentFolder);
    }

    public void compileResourceFolder(File folder) {
        Aapt2DecompileDialog.ensureBinaryThen(main, () ->
                BuildApkDialogHelper.runFolderCompile(main, folder, true, main::reloadCurrentFolder));
    }

    public void compileSmaliFolder(File folder) {
        BuildApkDialogHelper.runFolderCompile(main, folder, false, main::reloadCurrentFolder);
    }
}
