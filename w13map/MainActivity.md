# MainActivity — 3352L  (sha c0ec4e529aa1)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java` · 成员 416 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 410-410 | package | `volatile long paneLoadGen1(...)` |  |
| 411-411 | package | `volatile long paneLoadGen2(...)` |  |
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
| 428-431 | package | `void markInitialPaneLoaded(...)` |  |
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
| 1380-1383 | package | `void updateNavigationButtons(...)` |  |
| 1385-1387 | package | `void pushNavigationHistory(...)` |  |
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
| 1462-1462 | private | `final PaneLoadOps paneLoadOps(...)` |  |
| 1464-1464 | public | `void loadFolderInPane(...)` |  |
| 1465-1465 | public | `void loadFolderInPane(...)` |  |
| 1466-1466 | public | `void loadFolderInPaneAsync(...)` |  |
| 1467-1467 | public | `void loadFolderInPaneAsync(...)` |  |
| 1468-1468 | public | `void loadFolderInPaneAsync(...)` |  |
| 1469-1469 | package | `void loadFolderInPaneAsyncUnchecked(...)` |  |
| 1470-1470 | public | `long beginNetworkPaneLoad(...)` |  |
| 1471-1471 | public | `void openSafTree(...)` |  |
| 1472-1472 | public | `void loadSafFolderInPane(...)` |  |
| 1473-1473 | public | `void bindFtpFolder(...)` |  |
| 1474-1474 | public | `boolean isNetworkPaneLoadCurrent(...)` |  |
| 1475-1475 | package | `void invalidatePaneLoad(...)` |  |
| 1476-1476 | package | `boolean isDirectLocalPath(...)` |  |
| 1479-1479 | package | `boolean samePlainFolderShown(...)` |  |
| 1489-1489 | private | `File[] filterNotHidden(...)` | Background-safe first half of a plain-folder load: storage listing plus |
| 1491-1491 | private | `boolean folderStillExists(...)` |  |
| 1493-1493 | private | `File findNearestExistingParent(...)` |  |
| 1495-1495 | package | `File[] listPlainFolder(...)` |  |
| 1503-1503 | package | `void setPaneBuildType(...)` | Main-thread second half of a plain-folder load: everything after the |
| 1505-1505 | package | `void updateBuildButtons(...)` |  |
| 1507-1507 | package | `void ensureArchiveSaveButtonViews(...)` |  |
| 1509-1509 | public | `void updateArchiveSaveButtons(...)` |  |
| 1511-1511 | package | `String formatStagedOpLabel(...)` |  |
| 1513-1513 | package | `void persistDirtyPaneState(...)` |  |
| 1515-1515 | private | `void guardAppExit(...)` |  |
| 1517-1517 | public | `void refreshPanesViewingArchive(...)` |  |
| 1519-1519 | public | `void guardPaneArchiveExit(...)` |  |
| 1524-1527 | public | `void showBuildApkDialog(...)` | Shows the Build Options dialog for a decompiled APK folder and builds/signs the output APK. |
| 1530-1533 | public | `void compileResourceFolder(...)` |  |
| 1536-1538 | public | `void compileSmaliFolder(...)` |  |
| 1540-1542 | public | `void loadZipFolderInPane(...)` |  |
| 1548-1551 | public | `void loadZipFolderInPane(...)` | adapter is bound (e.g. scroll restore). Null to skip. |
| 1553-1693 | package | `void loadZipFolderInPaneUnchecked(...)` |  |
| 1696-1696 | private | `boolean sameZipFolderShown(...)` |  |
| 1703-1703 | private | `ZipRead readZipFolder(...)` | Background-safe half of an archive listing: entry scan + filter. Works |
| 1707-1745 | private | `void bindZipFolder(...)` |  |
| 1747-1757 | package | `void clearArchivePasswordNotice(...)` |  |
| 1759-1802 | private | `void maybeShowArchivePasswordNotice(...)` |  |
| 1804-1809 | package | `void updatePaneEmptyState(...)` |  |
| 1818-1818 | package | `void runWhenIdle(...)` | Runs {@code r} on the main thread once the message queue goes idle |
| 1820-1820 | package | `void runWhenIdle(...)` |  |
| 1822-1822 | private | `boolean canListViaRoot(...)` |  |
| 1829-1829 | package | `boolean canWriteNormally(...)` | True when the app uid itself can write to this directory. Read-only corners such as |
| 1831-1831 | package | `void createLocalEntry(...)` |  |
| 1833-1833 | private | `boolean mkdirViaRoot(...)` |  |
| 1835-1835 | private | `boolean touchViaRoot(...)` |  |
| 1838-1838 | package | `void showShizukuGuideOnce(...)` |  |
| 1843-1843 | private | `ImageView pluginToolbarButton(...)` |  |
| 1845-1847 | private | `void setupPluginToolbarButton(...)` |  |
| 1849-1851 | public | `void refreshPluginToolbarButton(...)` |  |
| 1853-1855 | private | `void presentToolbarActionsMenu(...)` |  |
| 1858-1865 | public | `void reloadCurrentFolder(...)` |  |
| 1867-1870 | private | `void setupPullToRefresh(...)` |  |
| 1876-1901 | public | `void refreshPane(...)` | Refreshes the given pane and automatically refreshes the other pane so both stay in sync. |
| 1903-1903 | private | `long refreshGen1(...)` |  |
| 1904-1904 | private | `long refreshGen2(...)` |  |
| 1905-1905 | private | `boolean refreshFade1(...)` |  |
| 1906-1906 | private | `boolean refreshFade2(...)` |  |
| 1909-1917 | private | `void markRefreshLoad(...)` |  |
| 1919-1919 | private | `String shownLocation1(...)` |  |
| 1920-1920 | private | `String shownLocation2(...)` |  |
| 1921-1921 | private | `Set<String> shownEntries1(...)` |  |
| 1922-1922 | private | `Set<String> shownEntries2(...)` |  |
| 1924-1949 | private | `boolean updateShownListing(...)` |  |
| 1951-1982 | package | `void playPaneTransition(...)` |  |
| 1984-1986 | public | `void reloadPane(...)` |  |
| 1992-1995 | public | `void reloadPane(...)` | Reloads a pane and automatically reloads the other pane too, |
| 1997-1997 | private | `boolean isSyncingOpposite(...)` |  |
| 1999-2016 | private | `void syncOppositePaneIfSame(...)` |  |
| 2018-2028 | private | `File unwrapLocalFolder(...)` |  |
| 2030-2053 | private | `void reloadOnePane(...)` |  |
| 2056-2069 | package | `int[] capturePaneScroll(...)` |  |
| 2071-2092 | package | `void restorePaneScroll(...)` |  |
| 2094-2110 | public | `boolean isSameLocationInPanes(...)` |  |
| 2117-2125 | public | `boolean arePanesInSameFolder(...)` | Whether both panes sit in the same folder, resolving symlinks so that |
| 2127-2127 | private | `final Map<String, int[]> folderScrollPositions1(...)` |  |
| 2128-2128 | private | `final Map<String, int[]> folderScrollPositions2(...)` |  |
| 2130-2153 | public | `void saveCurrentPaneScroll(...)` |  |
| 2155-2162 | public | `int[] getSavedScrollForLocation(...)` |  |
| 2164-2180 | public | `void highlightAndFocusItems(...)` |  |
| 2182-2184 | public | `void highlightAndFocusItem(...)` |  |
| 2186-2207 | private | `void focusFirstItem(...)` |  |
| 2209-2215 | public | `void refreshPaneAfterChange(...)` |  |
| 2217-2221 | public | `void flashPaneItem(...)` |  |
| 2224-2242 | public | `boolean locateFileInPane(...)` |  |
| 2245-2269 | public | `boolean locateZipEntryInPane(...)` |  |
| 2271-2290 | private | `void highlightLocatedItemAfterBind(...)` |  |
| 2292-2292 | private | `final Set<String> greenNames1(...)` |  |
| 2293-2293 | private | `final Set<String> greenNames2(...)` |  |
| 2295-2299 | public | `static final int COLOR_DIFF_ADDED(...)` |  |
| 2301-2306 | public | `void setDiffColorsPane2(...)` |  |
| 2308-2311 | public | `Integer getDiffColor(...)` |  |
| 2313-2319 | public | `void clearDiffColors(...)` |  |
| 2321-2375 | public | `void performFolderCompare(...)` |  |
| 2377-2383 | public | `void markGreen(...)` |  |
| 2385-2391 | public | `void unmarkGreen(...)` |  |
| 2393-2419 | public | `void focusAndBlinkItem(...)` |  |
| 2421-2423 | public | `void focusAndBlinkItemTwice(...)` |  |
| 2425-2432 | public | `boolean isGreen(...)` |  |
| 2434-2443 | public | `void clearGreen(...)` |  |
| 2445-2445 | private | `final Map<String, ArchiveParent> archiveParents(...)` |  |
| 2446-2452 | public | `void noteArchiveParent(...)` |  |
| 2454-2461 | public | `ArchiveParent archiveParentOf(...)` |  |
| 2469-2471 | public | `android.content.Context context(...)` |  |
| 2474-2476 | public | `boolean isDrawableXmlEntry(...)` |  |
| 2479-2481 | public | `android.content.Intent dexCompareIntentForFile(...)` |  |
| 2484-2487 | public | `android.content.Intent nativeReIntentForFile(...)` |  |
| 2490-2492 | public | `void showDrawablePreviewDialog(...)` |  |
| 2495-2497 | public | `void showFlutterToolsDialog(...)` |  |
| 2500-2503 | public | `String resolvePermissionShortComment(...)` |  |
| 2506-2508 | public | `void showNativeCfgDialog(...)` |  |
| 2511-2526 | public | `android.content.Intent soEditorIntentForFile(...)` |  |
| 2529-2547 | public | `android.content.Intent arscEditorIntentForFile(...)` |  |
| 2550-2552 | public | `void promptDecompileAction(...)` |  |
| 2555-2557 | public | `void ensureFridaBundle(...)` |  |
| 2560-2562 | public | `void ensureFridaInject(...)` |  |
| 2565-2567 | public | `android.os.Handler uiHandler(...)` |  |
| 2570-2572 | public | `int theme(...)` |  |
| 2575-2577 | public | `File paneFolder(...)` |  |
| 2579-2579 | package | `boolean isStagedArchive(...)` |  |
| 2581-2581 | public | `void leaveArchive(...)` |  |
| 2589-2589 | public | `void leaveArchive(...)` | Steps out of an archive that is currently open at its root. Nested archives |
| 2591-2591 | private | `void leaveArchiveUnchecked(...)` |  |
| 2593-2595 | public | `MainFilesArrayAdapter getCurrentFilesAdapter(...)` |  |
| 2597-2599 | public | `RecyclerView paneView(...)` |  |
| 2601-2605 | public | `MainFilesArrayAdapter paneFilesAdapter(...)` |  |
| 2608-2611 | public | `void startSamePanePaste(...)` |  |
| 2614-2623 | public | `boolean panesShowSameFolder(...)` |  |
| 2625-2634 | public | `void refreshAllPanes(...)` |  |
| 2642-2681 | private | `void reloadPaneAsync(...)` | onResume/programmatic refresh without main-thread I/O: plain folders |
| 2683-2723 | public | `void setCurrentFolder(...)` |  |
| 2725-2739 | private | `void updateFolderCount(...)` |  |
| 2742-2776 | public | `void setCurrentPane(...)` |  |
| 2778-2783 | public | `void setSelectedPane(...)` |  |
| 2786-2789 | public | `void setCurrentArchiveFolder(...)` |  |
| 2791-2814 | public | `void setCurrentFolder(...)` |  |
| 2816-2827 | public | `void setCurrentFolderFromSelected(...)` |  |
| 2829-2860 | private | `void checkPendingEditorResult(...)` |  |
| 2863-2876 | protected | `void onNewIntent(...)` |  |
| 2879-3072 | protected | `void onResume(...)` |  |
| 3074-3074 | private | `static boolean isDirectlyReadableFile(...)` |  |
| 3076-3076 | package | `void ensurePaneNotBlank(...)` |  |
| 3078-3078 | private | `void openSharedArchiveInPane1(...)` |  |
| 3080-3080 | private | `void openBookmarkShortcut(...)` |  |
| 3082-3126 | protected | `void onDestroy(...)` |  |
| 3128-3130 | public | `void showSearchDialog(...)` |  |
| 3138-3141 | public | `void exitApp(...)` | Fully stops the app: aborts long-running work, stops every service it |
| 3143-3193 | private | `void performExitApp(...)` |  |
| 3195-3195 | private | `void showRecycleBinDialog(...)` |  |
| 3197-3199 | public | `void showFindInFilesDialog(...)` |  |
| 3201-3203 | public | `void showSettingsDialog(...)` |  |
| 3206-3221 | public | `void refreshVisibleFileLists(...)` |  |
| 3223-3225 | public | `void refreshBottomBar(...)` |  |
| 3227-3245 | private | `void maybePromptLegacyBottomBarReset(...)` |  |
| 3247-3252 | public | `void reloadPaneHighlight(...)` |  |
| 3253-3256 | public | `boolean isNotHidden(...)` |  |
| 3257-3259 | package | `boolean isNotHidden(...)` |  |
| 3260-3262 | public | `void showSortDialog(...)` |  |
| 3263-3265 | private | `void showEditHiddenFilesDialog(...)` |  |
| 3267-3269 | public | `void refreshRightMenuDrawer(...)` |  |
| 3271-3274 | public | `void refreshMinimizedProcessesUi(...)` |  |
| 3275-3326 | public | `void showHiddenFilesMenu(...)` |  |
| 3327-3329 | public | `void sortFiles(...)` |  |
| 3330-3332 | private | `void sortZipEntries(...)` |  |
| 3334-3334 | package | `void onImagePicked(...)` |  |
| 3336-3336 | public | `static ImagePickCallback overlayImageCallback(...)` |  |
| 3337-3339 | public | `void showFtpServerDialog(...)` |  |
| 3340-3342 | public | `void showFtpClientDialog(...)` |  |
| 3343-3345 | public | `void fetchFtpDirAndLoad(...)` |  |
| 3346-3351 | private | `void loadFtpFolderInPane(...)` |  |
