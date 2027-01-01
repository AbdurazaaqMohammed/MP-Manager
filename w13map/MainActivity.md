# MainActivity — 3762L  (sha 29a21d9dcb5d)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java` · 成员 422 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 235-237 | package | `io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort uiPrefs(...)` |  |
| 239-241 | private | `static DirSizeStore store(...)` |  |
| 254-254 | private | `static WeakReference<MainActivity> CURRENT(...)` |  |
| 256-258 | public | `static MainActivity current(...)` |  |
| 260-260 | package | `boolean logEnabled(...)` |  |
| 261-261 | package | `File homeDir1(...)` |  |
| 262-262 | package | `File homeDir2(...)` |  |
| 263-263 | package | `MediaProjectionManager mediaProjectionManager(...)` |  |
| 264-264 | public | `File pane1Folder(...)` |  |
| 265-265 | public | `File pane2Folder(...)` |  |
| 266-266 | public | `int lastPaneSelected(...)` |  |
| 267-267 | public | `DialogUtil dialogUtil(...)` |  |
| 268-268 | public | `UIHelper uiHelper(...)` |  |
| 269-269 | package | `PaneNavigationController navigation(...)` |  |
| 271-273 | public | `PaneNavigationController getNavigation(...)` |  |
| 274-274 | package | `HistoryAdapter historyAdapter(...)` |  |
| 275-275 | public | `DrawerLayout drawerLayout(...)` |  |
| 276-276 | package | `int touchedPane(...)` |  |
| 277-277 | private | `float paneTouchDownX(...)` |  |
| 278-278 | private | `float paneTouchDownY(...)` |  |
| 279-279 | package | `boolean paneSelectedOnGesture(...)` |  |
| 280-280 | package | `BottomSheetBehavior<LinearLayout> bottomSheetBehavior(...)` |  |
| 281-281 | public | `boolean isSidebarDrawerOpen(...)` |  |
| 282-282 | public | `boolean isBookmarksDrawerOpen(...)` |  |
| 283-283 | package | `boolean isRightDrawerOpen(...)` |  |
| 284-284 | package | `TextView batteryMonitorText(...)` |  |
| 285-285 | package | `Runnable batteryTicker(...)` |  |
| 287-287 | public | `Handler handler(...)` |  |
| 288-288 | package | `public Handler mainHandler(...)` |  |
| 289-289 | package | `public boolean uiAlive(...)` |  |
| 290-290 | package | `public void feedback(...)` |  |
| 291-291 | package | `public Context hostContext(...)` |  |
| 292-292 | package | `public Resources rss(...)` |  |
| 293-293 | package | `public void setImagePickCallback(...)` |  |
| 294-294 | package | `public void showAntisplitDialog(...)` |  |
| 295-295 | package | `public BookmarksAdapter createBookmarksAdapter(...)` |  |
| 296-296 | package | `public void showBookmarkShortcutDialog(...)` |  |
| 297-297 | package | `public <T extends View> T hostViewById(...)` |  |
| 298-298 | package | `public MaterialAlertDialogBuilder hostDialogBuilder(...)` |  |
| 299-299 | package | `public boolean openToolLauncher(...)` |  |
| 300-300 | package | `public void pinToolShortcut(...)` |  |
| 301-301 | package | `public void showMinimizedProcessesList(...)` |  |
| 302-302 | package | `public void showMenuEditTip(...)` |  |
| 303-303 | package | `public void showBookmarkShortcut(...)` |  |
| 304-304 | package | `public void showArchivePasswords(...)` |  |
| 305-305 | package | `public void ensurePluginTrusted(...)` |  |
| 306-306 | package | `public void showRecycleBinDialog(...)` |  |
| 307-307 | package | `public void closeRightMenuDrawer(...)` |  |
| 308-308 | package | `public void swapPaneFolders(...)` |  |
| 309-309 | package | `public void showBatchReplaceDialog(...)` |  |
| 310-310 | package | `public void showAxmlBulkReplaceDialog(...)` |  |
| 311-311 | package | `public Class<?> mainActivityClass(...)` |  |
| 312-312 | package | `public android.view.View.OnClickListener showSignSettingsDialog(...)` |  |
| 313-313 | package | `public androidx.appcompat.app.AppCompatActivity hostActivity(...)` |  |
| 314-314 | package | `public int lastPaneSelected(...)` |  |
| 315-315 | package | `public android.view.View.OnClickListener signSettingsDialogListener(...)` |  |
| 316-316 | package | `public File pane1Folder(...)` |  |
| 317-317 | package | `public File pane2Folder(...)` |  |
| 318-318 | package | `public void showError(...)` |  |
| 319-319 | package | `public io.github.abdurazaaqmohammed.ui.network.NetworkConnectionsDialog createConnectionsDialog(...)` |  |
| 320-320 | package | `public ActivityResultLauncher<String> registerLocalNetworkPermission(...)` |  |
| 321-321 | package | `public ActivityResultLauncher<String[]> registerPrivateKeyPicker(...)` |  |
| 324-324 | private | `boolean systemTheme(...)` |  |
| 325-325 | public | `int theme(...)` |  |
| 326-326 | package | `boolean checkForUpdates(...)` |  |
| 327-327 | package | `File[] currentPane1Files(...)` |  |
| 328-328 | package | `File[] currentPane2Files(...)` |  |
| 329-329 | private | `List<ZipEntryInfo> currentPane1ZipEntries(...)` |  |
| 330-330 | private | `List<ZipEntryInfo> currentPane2ZipEntries(...)` |  |
| 331-331 | package | `SortFilterController sortFilter(...)` |  |
| 334-334 | package | `Set<String> pendingDeletes(...)` |  |
| 336-338 | public | `void addPendingDeletes(...)` |  |
| 340-342 | public | `void removePendingDeletes(...)` |  |
| 344-346 | package | `boolean isPendingDelete(...)` |  |
| 348-359 | package | `boolean isPendingDeleteOrDescendant(...)` |  |
| 361-368 | private | `static String canonicalPendingKey(...)` |  |
| 370-370 | private | `final FileSearchController fileSearch(...)` |  |
| 372-372 | package | `RightMenuController rightMenu(...)` |  |
| 373-373 | package | `SidebarController sidebar(...)` |  |
| 374-374 | private | `boolean lastCanGoBack(...)` |  |
| 375-375 | private | `boolean lastCanGoForward(...)` |  |
| 376-376 | package | `boolean trackingDrawerLaunch(...)` |  |
| 377-377 | package | `boolean drawerLaunchedActivity(...)` |  |
| 378-378 | package | `int pendingBackgroundDrawerClose(...)` |  |
| 380-380 | public | `RightMenuController getRightMenu(...)` |  |
| 381-381 | public | `SidebarController getSidebar(...)` |  |
| 383-383 | package | `SamePanePasteController samePanePaste(...)` |  |
| 384-384 | package | `BookmarksController bookmarksUI(...)` |  |
| 385-385 | package | `MultiSelectController multiSelect(...)` |  |
| 386-386 | package | `FtpController ftp(...)` |  |
| 387-387 | package | `NetworkController network(...)` |  |
| 388-388 | public | `NetworkController getNetwork(...)` |  |
| 389-391 | public | `FtpController getFtp(...)` |  |
| 392-392 | package | `ApkResultHandler apkResults(...)` |  |
| 393-393 | private | `final UpdateController updates(...)` |  |
| 394-394 | private | `final PaneHighlightController paneHighlight(...)` |  |
| 395-395 | private | `Snackbar activeArchivePasswordSnackbar(...)` |  |
| 396-396 | private | `androidx.appcompat.app.AlertDialog legacyResetDialog(...)` |  |
| 397-397 | private | `String pane1PasswordNoticeArchive(...)` |  |
| 398-398 | private | `String pane2PasswordNoticeArchive(...)` |  |
| 405-405 | package | `ExecutorService listingExecutor(...)` | Cold-start listing worker: listFiles/filter/sort run here so first paint |
| 406-406 | private | `final ExecutorService statsExecutor(...)` |  |
| 407-407 | public | `static final String EXTRA_BACK_EXITS_SHARE(...)` |  |
| 408-408 | private | `boolean backExitsShare(...)` |  |
| 410-410 | private | `volatile long paneLoadGen1(...)` |  |
| 411-411 | private | `volatile long paneLoadGen2(...)` |  |
| 413-413 | package | `volatile String pane1BuildType(...)` |  |
| 414-414 | package | `volatile String pane2BuildType(...)` |  |
| 416-416 | package | `View buildPane1Button(...)` |  |
| 417-417 | package | `View buildPane2Button(...)` |  |
| 419-419 | package | `View saveArchiveContainerPane1(...)` |  |
| 420-420 | package | `View saveArchiveContainerPane2(...)` |  |
| 421-421 | package | `View saveArchivePane1Button(...)` |  |
| 422-422 | package | `View saveArchivePane2Button(...)` |  |
| 423-423 | package | `TextView saveArchiveBadgePane1(...)` |  |
| 424-424 | package | `TextView saveArchiveBadgePane2(...)` |  |
| 425-425 | package | `boolean bypassArchiveExitGuard(...)` |  |
| 426-426 | package | `boolean initialPane1Loaded(...)` |  |
| 427-427 | package | `boolean initialPane2Loaded(...)` |  |
| 428-431 | private | `void markInitialPaneLoaded(...)` |  |
| 433-434 | private | `final java.util.concurrent.atomic.AtomicLong folderHeaderGeneration(...)` |  |
| 435-435 | private | `String pendingDirToLoad(...)` |  |
| 436-436 | private | `String pendingHighlightName(...)` |  |
| 437-439 | public | `ActivityResultLauncher<String> permissionLauncher(...)` |  |
| 440-442 | public | `boolean isSystemTheme(...)` |  |
| 443-445 | public | `void setSystemTheme(...)` |  |
| 446-448 | public | `boolean isLogEnabled(...)` |  |
| 449-456 | public | `void setLogEnabled(...)` |  |
| 457-459 | public | `boolean isCheckForUpdates(...)` |  |
| 460-462 | public | `void setCheckForUpdates(...)` |  |
| 463-465 | public | `File getHomeDir1(...)` |  |
| 466-468 | public | `void setHomeDir1(...)` |  |
| 469-471 | public | `File getHomeDir2(...)` |  |
| 472-474 | public | `void setHomeDir2(...)` |  |
| 475-477 | public | `View.OnTouchListener bottomBarTouchListener(...)` |  |
| 478-482 | package | `boolean bottomBarCanScrollHorizontally(...)` |  |
| 483-485 | public | `File[] paneFiles(...)` |  |
| 486-488 | public | `List<ZipEntryInfo> paneZipEntries(...)` |  |
| 489-489 | package | `MiniPlayerDialog miniPlayerDialog(...)` |  |
| 490-490 | private | `boolean isBackPressedToExit(...)` |  |
| 491-491 | private | `boolean needsRefreshOnResume(...)` |  |
| 492-492 | private | `final Runnable resetExitPrompt(...)` |  |
| 493-493 | package | `GestureDetectorCompat bottomBarGestureDetector(...)` |  |
| 494-494 | package | `View.OnTouchListener bottomBarTouchListener(...)` |  |
| 495-495 | private | `BottomBarViewBinder bottomBarBinder(...)` |  |
| 496-496 | package | `ListView historyList(...)` |  |
| 497-499 | public | `ArrayList<File> getBookmarks(...)` |  |
| 500-500 | public | `void addBookmark(...)` |  |
| 501-501 | public | `void openImageViewer(...)` |  |
| 502-502 | public | `void openImageViewer(...)` |  |
| 503-503 | private | `static String fileExtension(...)` |  |
| 504-504 | public | `void playMediaFile(...)` |  |
| 505-505 | public | `void showMiniPlayer(...)` |  |
| 506-506 | private | `PaneSplitController paneSplitController(...)` |  |
| 508-511 | private | `void setupPaneDivider(...)` |  |
| 513-516 | public | `void setPaneResizeMode(...)` |  |
| 519-545 | protected | `void onSaveInstanceState(...)` |  |
| 548-579 | protected | `void onPause(...)` |  |
| 582-594 | protected | `void onStop(...)` |  |
| 597-602 | public | `void startActivityForResult(...)` |  |
| 604-604 | public | `void runFromDrawer(...)` |  |
| 605-605 | public | `void openSidebarDrawer(...)` |  |
| 606-606 | public | `void closeSidebarDrawer(...)` |  |
| 607-607 | private | `void checkStoragePerm(...)` |  |
| 610-616 | public | `void onRequestPermissionsResult(...)` |  |
| 619-676 | protected | `void onActivityResult(...)` |  |
| 679-688 | private | `boolean isStagedEditPath(...)` |  |
| 691-698 | private | `boolean paneFolderIsEditableArchive(...)` |  |
| 700-702 | public | `void handleModifiedFileResult(...)` |  |
| 704-706 | public | `void handleModifiedFileResult(...)` |  |
| 708-713 | public | `void offerOuterUpdate(...)` |  |
| 715-726 | public | `File outermostArchive(...)` |  |
| 729-729 | package | `boolean sidebarReady(...)` |  |
| 733-733 | package | `boolean bookmarksReady(...)` |  |
| 735-735 | public | `void openBookmarksDrawer(...)` |  |
| 736-736 | public | `void ensureBookmarksReady(...)` |  |
| 737-737 | public | `void closeBookmarksDrawer(...)` |  |
| 738-738 | public | `void setBookmarksDrawerDraggable(...)` |  |
| 740-742 | public | `void clearPaneSelection(...)` |  |
| 744-746 | public | `void setMultiSelectModeUI(...)` |  |
| 748-750 | public | `void onPaneTouched(...)` |  |
| 752-754 | public | `boolean isSelectionModeActive(...)` |  |
| 756-758 | public | `MultiSelectController getMultiSelectController(...)` |  |
| 760-762 | private | `void setupSidebar(...)` |  |
| 764-766 | public | `List<String> getSidebarSectionOrder(...)` |  |
| 768-770 | public | `void refreshSidebar(...)` |  |
| 773-778 | public | `void refreshSidebarAsync(...)` |  |
| 780-782 | public | `boolean openBuiltInSidebarTool(...)` |  |
| 785-785 | package | `UiAnalysisFlow uiAnalysisFlow(...)` |  |
| 787-787 | public | `void openColorPickerTool(...)` |  |
| 788-788 | public | `void openLayoutInspectorTool(...)` |  |
| 791-793 | public | `List<String> bookmarkGroups(...)` |  |
| 795-797 | public | `Map<String, String> bookmarkLabels(...)` |  |
| 799-801 | public | `ArrayList<File> groupBookmarks(...)` |  |
| 803-805 | public | `int findBookmarkIndex(...)` |  |
| 807-809 | public | `void showBookmarkMenu(...)` |  |
| 811-813 | public | `void moveBookmark(...)` |  |
| 815-817 | public | `void saveBookmarkOrder(...)` |  |
| 819-821 | public | `RecyclerView getCurrentPane(...)` |  |
| 823-823 | public | `Resources rss(...)` |  |
| 826-850 | public | `void onConfigurationChanged(...)` |  |
| 852-852 | private | `ActivityResultLauncher<String> requestPermissionLauncher(...)` |  |
| 853-853 | package | `Runnable notificationPermissionContinuation(...)` |  |
| 854-859 | package | `ActivityResultLauncher<String> notificationPermissionLauncher(...)` |  |
| 860-870 | package | `ServiceConnection serviceConnection(...)` |  |
| 871-871 | package | `boolean isServiceBound(...)` |  |
| 872-872 | private | `Consumer<ActivityResult> pendingExternalFile(...)` |  |
| 873-873 | private | `Consumer<ActivityResult> pendingExternalSetting(...)` |  |
| 874-883 | private | `final ActivityResultLauncher<Intent> externalFileLauncher(...)` |  |
| 884-893 | private | `final ActivityResultLauncher<Intent> externalSettingLauncher(...)` |  |
| 896-908 | public | `void launchExternalFile(...)` |  |
| 910-910 | private | `Consumer<ActivityResult> pendingExternalApk(...)` |  |
| 911-920 | private | `final ActivityResultLauncher<Intent> externalApkLauncher(...)` |  |
| 923-935 | public | `void launchExternalApk(...)` |  |
| 938-950 | public | `void launchExternalSetting(...)` |  |
| 952-961 | package | `ActivityResultLauncher<Intent> colorPickerLauncher(...)` |  |
| 963-968 | private | `void setupSystemBars(...)` |  |
| 975-975 | private | `void upgradeThemePrefsIfNeeded(...)` | One-time upgrade from legacy theme storage (boolean "systemTheme" + |
| 977-1161 | protected | `void onCreate(...)` |  |
| 1164-1181 | package | `void setupNavigationButtons(...)` |  |
| 1183-1183 | package | `String resolveNewEntryName(...)` |  |
| 1185-1185 | public | `void openRightMenuDrawer(...)` |  |
| 1187-1187 | private | `static boolean isDescendantOf(...)` |  |
| 1194-1194 | private | `void setupBottomBarGestures(...)` | Installs responsive horizontal (drawers) and vertical (bookmarks) swipe detection across the |
| 1196-1196 | package | `void toggleRightMenuDrawer(...)` |  |
| 1199-1207 | public | `boolean dispatchKeyEvent(...)` |  |
| 1210-1278 | public | `boolean dispatchTouchEvent(...)` |  |
| 1281-1326 | public | `void onBackPressed(...)` |  |
| 1328-1343 | private | `void exitShareSession(...)` |  |
| 1345-1364 | private | `void handleBackToExit(...)` |  |
| 1366-1368 | public | `boolean navigateBack(...)` |  |
| 1370-1372 | public | `void navigateForward(...)` |  |
| 1374-1378 | public | `void clearSearchResults(...)` |  |
| 1380-1383 | private | `void updateNavigationButtons(...)` |  |
| 1385-1387 | private | `void pushNavigationHistory(...)` |  |
| 1389-1392 | public | `void recordOpenedFileHistory(...)` |  |
| 1394-1396 | private | `void refreshHistoryTab(...)` |  |
| 1401-1404 | public | `void loadFolder(...)` |  |
| 1407-1409 | public | `void loadZip(...)` |  |
| 1412-1424 | public | `void openFile(...)` |  |
| 1427-1435 | public | `void applyNavButtons(...)` |  |
| 1438-1445 | public | `void showHistory(...)` |  |
| 1448-1450 | public | `String shownPath(...)` |  |
| 1453-1455 | public | `int shownPane(...)` |  |
| 1458-1460 | public | `void guardPaneExit(...)` |  |
| 1462-1470 | public | `void loadFolderInPane(...)` |  |
| 1472-1513 | private | `void loadFolderInPaneUnchecked(...)` |  |
| 1515-1538 | package | `boolean isDirectLocalPath(...)` |  |
| 1545-1568 | public | `void openSafTree(...)` | Opens a granted SAF tree in pane 1. Used by the Documents providers |
| 1576-1578 | public | `void loadSafFolderInPane(...)` | Lists a provider-backed folder (a granted SAF tree or an exported |
| 1580-1606 | private | `void loadSafFolderInPaneUnchecked(...)` |  |
| 1608-1636 | private | `void bindSafFolder(...)` |  |
| 1639-1641 | private | `void loadRemoteFolder(...)` |  |
| 1643-1688 | private | `void loadRemoteFolderUnchecked(...)` |  |
| 1690-1694 | public | `long beginNetworkPaneLoad(...)` |  |
| 1696-1698 | public | `boolean isNetworkPaneLoadCurrent(...)` |  |
| 1700-1716 | public | `void bindFtpFolder(...)` |  |
| 1719-1719 | private | `boolean samePlainFolderShown(...)` |  |
| 1729-1729 | private | `File[] filterNotHidden(...)` | Background-safe first half of a plain-folder load: storage listing plus |
| 1731-1731 | private | `boolean folderStillExists(...)` |  |
| 1733-1733 | private | `File findNearestExistingParent(...)` |  |
| 1735-1735 | private | `File[] listPlainFolder(...)` |  |
| 1742-1799 | private | `void bindListedFolder(...)` | Main-thread second half of a plain-folder load: everything after the |
| 1801-1801 | package | `void setPaneBuildType(...)` |  |
| 1803-1803 | package | `void updateBuildButtons(...)` |  |
| 1805-1805 | package | `void ensureArchiveSaveButtonViews(...)` |  |
| 1807-1807 | public | `void updateArchiveSaveButtons(...)` |  |
| 1809-1809 | package | `String formatStagedOpLabel(...)` |  |
| 1811-1811 | package | `void persistDirtyPaneState(...)` |  |
| 1813-1813 | private | `void guardAppExit(...)` |  |
| 1815-1815 | public | `void refreshPanesViewingArchive(...)` |  |
| 1817-1817 | public | `void guardPaneArchiveExit(...)` |  |
| 1822-1825 | public | `void showBuildApkDialog(...)` | Shows the Build Options dialog for a decompiled APK folder and builds/signs the output APK. |
| 1828-1831 | public | `void compileResourceFolder(...)` |  |
| 1834-1836 | public | `void compileSmaliFolder(...)` |  |
| 1838-1840 | public | `void loadZipFolderInPane(...)` |  |
| 1846-1849 | public | `void loadZipFolderInPane(...)` | adapter is bound (e.g. scroll restore). Null to skip. |
| 1851-1991 | package | `void loadZipFolderInPaneUnchecked(...)` |  |
| 1994-1994 | private | `boolean sameZipFolderShown(...)` |  |
| 2001-2001 | private | `ZipRead readZipFolder(...)` | Background-safe half of an archive listing: entry scan + filter. Works |
| 2005-2043 | private | `void bindZipFolder(...)` |  |
| 2045-2055 | private | `void clearArchivePasswordNotice(...)` |  |
| 2057-2100 | private | `void maybeShowArchivePasswordNotice(...)` |  |
| 2102-2107 | private | `void updatePaneEmptyState(...)` |  |
| 2109-2111 | public | `void loadFolderInPane(...)` |  |
| 2114-2117 | private | `void invalidatePaneLoad(...)` |  |
| 2119-2124 | private | `void cancelPaneIconLoader(...)` |  |
| 2133-2135 | public | `void loadFolderInPaneAsync(...)` | Cold-start / non-interactive plain-folder load: listing, filtering and |
| 2137-2139 | public | `void loadFolderInPaneAsync(...)` |  |
| 2145-2154 | public | `void loadFolderInPaneAsync(...)` | adapter is bound (e.g. scroll restore). Null to skip. |
| 2156-2220 | package | `void loadFolderInPaneAsyncUnchecked(...)` |  |
| 2228-2228 | package | `void runWhenIdle(...)` | Runs {@code r} on the main thread once the message queue goes idle |
| 2230-2230 | package | `void runWhenIdle(...)` |  |
| 2232-2232 | private | `boolean canListViaRoot(...)` |  |
| 2239-2239 | package | `boolean canWriteNormally(...)` | True when the app uid itself can write to this directory. Read-only corners such as |
| 2241-2241 | package | `void createLocalEntry(...)` |  |
| 2243-2243 | private | `boolean mkdirViaRoot(...)` |  |
| 2245-2245 | private | `boolean touchViaRoot(...)` |  |
| 2248-2248 | package | `void showShizukuGuideOnce(...)` |  |
| 2253-2253 | private | `ImageView pluginToolbarButton(...)` |  |
| 2255-2257 | private | `void setupPluginToolbarButton(...)` |  |
| 2259-2261 | public | `void refreshPluginToolbarButton(...)` |  |
| 2263-2265 | private | `void presentToolbarActionsMenu(...)` |  |
| 2268-2275 | public | `void reloadCurrentFolder(...)` |  |
| 2277-2280 | private | `void setupPullToRefresh(...)` |  |
| 2286-2311 | public | `void refreshPane(...)` | Refreshes the given pane and automatically refreshes the other pane so both stay in sync. |
| 2313-2313 | private | `long refreshGen1(...)` |  |
| 2314-2314 | private | `long refreshGen2(...)` |  |
| 2315-2315 | private | `boolean refreshFade1(...)` |  |
| 2316-2316 | private | `boolean refreshFade2(...)` |  |
| 2319-2327 | private | `void markRefreshLoad(...)` |  |
| 2329-2329 | private | `String shownLocation1(...)` |  |
| 2330-2330 | private | `String shownLocation2(...)` |  |
| 2331-2331 | private | `Set<String> shownEntries1(...)` |  |
| 2332-2332 | private | `Set<String> shownEntries2(...)` |  |
| 2334-2359 | private | `boolean updateShownListing(...)` |  |
| 2361-2392 | private | `void playPaneTransition(...)` |  |
| 2394-2396 | public | `void reloadPane(...)` |  |
| 2402-2405 | public | `void reloadPane(...)` | Reloads a pane and automatically reloads the other pane too, |
| 2407-2407 | private | `boolean isSyncingOpposite(...)` |  |
| 2409-2426 | private | `void syncOppositePaneIfSame(...)` |  |
| 2428-2438 | private | `File unwrapLocalFolder(...)` |  |
| 2440-2463 | private | `void reloadOnePane(...)` |  |
| 2466-2479 | package | `int[] capturePaneScroll(...)` |  |
| 2481-2502 | package | `void restorePaneScroll(...)` |  |
| 2504-2520 | public | `boolean isSameLocationInPanes(...)` |  |
| 2527-2535 | public | `boolean arePanesInSameFolder(...)` | Whether both panes sit in the same folder, resolving symlinks so that |
| 2537-2537 | private | `final Map<String, int[]> folderScrollPositions1(...)` |  |
| 2538-2538 | private | `final Map<String, int[]> folderScrollPositions2(...)` |  |
| 2540-2563 | public | `void saveCurrentPaneScroll(...)` |  |
| 2565-2572 | public | `int[] getSavedScrollForLocation(...)` |  |
| 2574-2590 | public | `void highlightAndFocusItems(...)` |  |
| 2592-2594 | public | `void highlightAndFocusItem(...)` |  |
| 2596-2617 | private | `void focusFirstItem(...)` |  |
| 2619-2625 | public | `void refreshPaneAfterChange(...)` |  |
| 2627-2631 | public | `void flashPaneItem(...)` |  |
| 2634-2652 | public | `boolean locateFileInPane(...)` |  |
| 2655-2679 | public | `boolean locateZipEntryInPane(...)` |  |
| 2681-2700 | private | `void highlightLocatedItemAfterBind(...)` |  |
| 2702-2702 | private | `final Set<String> greenNames1(...)` |  |
| 2703-2703 | private | `final Set<String> greenNames2(...)` |  |
| 2705-2709 | public | `static final int COLOR_DIFF_ADDED(...)` |  |
| 2711-2716 | public | `void setDiffColorsPane2(...)` |  |
| 2718-2721 | public | `Integer getDiffColor(...)` |  |
| 2723-2729 | public | `void clearDiffColors(...)` |  |
| 2731-2785 | public | `void performFolderCompare(...)` |  |
| 2787-2793 | public | `void markGreen(...)` |  |
| 2795-2801 | public | `void unmarkGreen(...)` |  |
| 2803-2829 | public | `void focusAndBlinkItem(...)` |  |
| 2831-2833 | public | `void focusAndBlinkItemTwice(...)` |  |
| 2835-2842 | public | `boolean isGreen(...)` |  |
| 2844-2853 | public | `void clearGreen(...)` |  |
| 2855-2855 | private | `final Map<String, ArchiveParent> archiveParents(...)` |  |
| 2856-2862 | public | `void noteArchiveParent(...)` |  |
| 2864-2871 | public | `ArchiveParent archiveParentOf(...)` |  |
| 2879-2881 | public | `android.content.Context context(...)` |  |
| 2884-2886 | public | `boolean isDrawableXmlEntry(...)` |  |
| 2889-2891 | public | `android.content.Intent dexCompareIntentForFile(...)` |  |
| 2894-2897 | public | `android.content.Intent nativeReIntentForFile(...)` |  |
| 2900-2902 | public | `void showDrawablePreviewDialog(...)` |  |
| 2905-2907 | public | `void showFlutterToolsDialog(...)` |  |
| 2910-2913 | public | `String resolvePermissionShortComment(...)` |  |
| 2916-2918 | public | `void showNativeCfgDialog(...)` |  |
| 2921-2936 | public | `android.content.Intent soEditorIntentForFile(...)` |  |
| 2939-2957 | public | `android.content.Intent arscEditorIntentForFile(...)` |  |
| 2960-2962 | public | `void promptDecompileAction(...)` |  |
| 2965-2967 | public | `void ensureFridaBundle(...)` |  |
| 2970-2972 | public | `void ensureFridaInject(...)` |  |
| 2975-2977 | public | `android.os.Handler uiHandler(...)` |  |
| 2980-2982 | public | `int theme(...)` |  |
| 2985-2987 | public | `File paneFolder(...)` |  |
| 2989-2989 | package | `boolean isStagedArchive(...)` |  |
| 2991-2991 | public | `void leaveArchive(...)` |  |
| 2999-2999 | public | `void leaveArchive(...)` | Steps out of an archive that is currently open at its root. Nested archives |
| 3001-3001 | private | `void leaveArchiveUnchecked(...)` |  |
| 3003-3005 | public | `MainFilesArrayAdapter getCurrentFilesAdapter(...)` |  |
| 3007-3009 | public | `RecyclerView paneView(...)` |  |
| 3011-3015 | public | `MainFilesArrayAdapter paneFilesAdapter(...)` |  |
| 3018-3021 | public | `void startSamePanePaste(...)` |  |
| 3024-3033 | public | `boolean panesShowSameFolder(...)` |  |
| 3035-3044 | public | `void refreshAllPanes(...)` |  |
| 3052-3091 | private | `void reloadPaneAsync(...)` | onResume/programmatic refresh without main-thread I/O: plain folders |
| 3093-3133 | public | `void setCurrentFolder(...)` |  |
| 3135-3149 | private | `void updateFolderCount(...)` |  |
| 3152-3186 | public | `void setCurrentPane(...)` |  |
| 3188-3193 | public | `void setSelectedPane(...)` |  |
| 3196-3199 | public | `void setCurrentArchiveFolder(...)` |  |
| 3201-3224 | public | `void setCurrentFolder(...)` |  |
| 3226-3237 | public | `void setCurrentFolderFromSelected(...)` |  |
| 3239-3270 | private | `void checkPendingEditorResult(...)` |  |
| 3273-3286 | protected | `void onNewIntent(...)` |  |
| 3289-3482 | protected | `void onResume(...)` |  |
| 3484-3484 | private | `static boolean isDirectlyReadableFile(...)` |  |
| 3486-3486 | package | `void ensurePaneNotBlank(...)` |  |
| 3488-3488 | private | `void openSharedArchiveInPane1(...)` |  |
| 3490-3490 | private | `void openBookmarkShortcut(...)` |  |
| 3492-3536 | protected | `void onDestroy(...)` |  |
| 3538-3540 | public | `void showSearchDialog(...)` |  |
| 3548-3551 | public | `void exitApp(...)` | Fully stops the app: aborts long-running work, stops every service it |
| 3553-3603 | private | `void performExitApp(...)` |  |
| 3605-3605 | private | `void showRecycleBinDialog(...)` |  |
| 3607-3609 | public | `void showFindInFilesDialog(...)` |  |
| 3611-3613 | public | `void showSettingsDialog(...)` |  |
| 3616-3631 | public | `void refreshVisibleFileLists(...)` |  |
| 3633-3635 | public | `void refreshBottomBar(...)` |  |
| 3637-3655 | private | `void maybePromptLegacyBottomBarReset(...)` |  |
| 3657-3662 | public | `void reloadPaneHighlight(...)` |  |
| 3663-3666 | public | `boolean isNotHidden(...)` |  |
| 3667-3669 | package | `boolean isNotHidden(...)` |  |
| 3670-3672 | public | `void showSortDialog(...)` |  |
| 3673-3675 | private | `void showEditHiddenFilesDialog(...)` |  |
| 3677-3679 | public | `void refreshRightMenuDrawer(...)` |  |
| 3681-3684 | public | `void refreshMinimizedProcessesUi(...)` |  |
| 3685-3736 | public | `void showHiddenFilesMenu(...)` |  |
| 3737-3739 | public | `void sortFiles(...)` |  |
| 3740-3742 | private | `void sortZipEntries(...)` |  |
| 3744-3744 | package | `void onImagePicked(...)` |  |
| 3746-3746 | public | `static ImagePickCallback overlayImageCallback(...)` |  |
| 3747-3749 | public | `void showFtpServerDialog(...)` |  |
| 3750-3752 | public | `void showFtpClientDialog(...)` |  |
| 3753-3755 | public | `void fetchFtpDirAndLoad(...)` |  |
| 3756-3761 | private | `void loadFtpFolderInPane(...)` |  |
