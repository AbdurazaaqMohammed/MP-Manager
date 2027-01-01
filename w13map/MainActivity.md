# MainActivity — 2393L  (sha 17bb743a523f)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java` · 成员 409 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 235-237 | package | `io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort uiPrefs(...)` |  |
| 239-241 | package | `DirSizeStore store(...)` |  |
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
| 323-323 | package | `boolean systemTheme(...)` |  |
| 324-324 | public | `int theme(...)` |  |
| 325-325 | package | `boolean checkForUpdates(...)` |  |
| 326-326 | package | `File[] currentPane1Files(...)` |  |
| 327-327 | package | `File[] currentPane2Files(...)` |  |
| 328-328 | package | `List<ZipEntryInfo> currentPane1ZipEntries(...)` |  |
| 329-329 | package | `List<ZipEntryInfo> currentPane2ZipEntries(...)` |  |
| 330-330 | package | `SortFilterController sortFilter(...)` |  |
| 333-333 | package | `Set<String> pendingDeletes(...)` |  |
| 335-337 | public | `void addPendingDeletes(...)` |  |
| 339-339 | package | `MainLifecycleOps lifecycleOps(...)` |  |
| 340-340 | package | `MainExitFlowOps exitFlowOps(...)` |  |
| 341-341 | package | `MainZipBindOps zipBindOps(...)` |  |
| 342-342 | package | `MainPaneStateOps paneStateOps(...)` |  |
| 343-343 | package | `MainPaneRefreshOps paneRefreshOps(...)` |  |
| 345-347 | public | `void removePendingDeletes(...)` |  |
| 349-351 | package | `boolean isPendingDelete(...)` |  |
| 353-364 | package | `boolean isPendingDeleteOrDescendant(...)` |  |
| 366-373 | private | `static String canonicalPendingKey(...)` |  |
| 375-375 | private | `final FileSearchController fileSearch(...)` |  |
| 377-377 | package | `RightMenuController rightMenu(...)` |  |
| 378-378 | package | `SidebarController sidebar(...)` |  |
| 379-379 | private | `boolean lastCanGoBack(...)` |  |
| 380-380 | private | `boolean lastCanGoForward(...)` |  |
| 381-381 | package | `boolean trackingDrawerLaunch(...)` |  |
| 382-382 | package | `boolean drawerLaunchedActivity(...)` |  |
| 383-383 | package | `int pendingBackgroundDrawerClose(...)` |  |
| 385-385 | public | `RightMenuController getRightMenu(...)` |  |
| 386-386 | public | `SidebarController getSidebar(...)` |  |
| 388-388 | package | `SamePanePasteController samePanePaste(...)` |  |
| 389-389 | package | `BookmarksController bookmarksUI(...)` |  |
| 390-390 | package | `MultiSelectController multiSelect(...)` |  |
| 391-391 | package | `FtpController ftp(...)` |  |
| 392-392 | package | `NetworkController network(...)` |  |
| 393-393 | public | `NetworkController getNetwork(...)` |  |
| 394-396 | public | `FtpController getFtp(...)` |  |
| 397-397 | package | `ApkResultHandler apkResults(...)` |  |
| 398-398 | package | `UpdateController updates(...)` |  |
| 399-399 | package | `PaneHighlightController paneHighlight(...)` |  |
| 400-400 | package | `Snackbar activeArchivePasswordSnackbar(...)` |  |
| 401-401 | package | `androidx.appcompat.app.AlertDialog legacyResetDialog(...)` |  |
| 402-402 | package | `String pane1PasswordNoticeArchive(...)` |  |
| 403-403 | package | `String pane2PasswordNoticeArchive(...)` |  |
| 410-410 | package | `ExecutorService listingExecutor(...)` | Cold-start listing worker: listFiles/filter/sort run here so first paint |
| 411-411 | package | `ExecutorService statsExecutor(...)` |  |
| 412-412 | public | `static final String EXTRA_BACK_EXITS_SHARE(...)` |  |
| 413-413 | package | `boolean backExitsShare(...)` |  |
| 415-415 | package | `volatile long paneLoadGen1(...)` |  |
| 416-416 | package | `volatile long paneLoadGen2(...)` |  |
| 418-418 | package | `volatile String pane1BuildType(...)` |  |
| 419-419 | package | `volatile String pane2BuildType(...)` |  |
| 421-421 | package | `View buildPane1Button(...)` |  |
| 422-422 | package | `View buildPane2Button(...)` |  |
| 424-424 | package | `View saveArchiveContainerPane1(...)` |  |
| 425-425 | package | `View saveArchiveContainerPane2(...)` |  |
| 426-426 | package | `View saveArchivePane1Button(...)` |  |
| 427-427 | package | `View saveArchivePane2Button(...)` |  |
| 428-428 | package | `TextView saveArchiveBadgePane1(...)` |  |
| 429-429 | package | `TextView saveArchiveBadgePane2(...)` |  |
| 430-430 | package | `boolean bypassArchiveExitGuard(...)` |  |
| 431-431 | package | `boolean initialPane1Loaded(...)` |  |
| 432-432 | package | `boolean initialPane2Loaded(...)` |  |
| 433-436 | package | `void markInitialPaneLoaded(...)` |  |
| 438-439 | package | `java.util.concurrent.atomic.AtomicLong folderHeaderGeneration(...)` |  |
| 440-440 | package | `String pendingDirToLoad(...)` |  |
| 441-441 | package | `String pendingHighlightName(...)` |  |
| 442-444 | public | `ActivityResultLauncher<String> permissionLauncher(...)` |  |
| 445-447 | public | `boolean isSystemTheme(...)` |  |
| 448-450 | public | `void setSystemTheme(...)` |  |
| 451-453 | public | `boolean isLogEnabled(...)` |  |
| 454-461 | public | `void setLogEnabled(...)` |  |
| 462-464 | public | `boolean isCheckForUpdates(...)` |  |
| 465-467 | public | `void setCheckForUpdates(...)` |  |
| 468-470 | public | `File getHomeDir1(...)` |  |
| 471-473 | public | `void setHomeDir1(...)` |  |
| 474-476 | public | `File getHomeDir2(...)` |  |
| 477-479 | public | `void setHomeDir2(...)` |  |
| 480-482 | public | `View.OnTouchListener bottomBarTouchListener(...)` |  |
| 483-487 | package | `boolean bottomBarCanScrollHorizontally(...)` |  |
| 488-490 | public | `File[] paneFiles(...)` |  |
| 491-493 | public | `List<ZipEntryInfo> paneZipEntries(...)` |  |
| 494-494 | package | `MiniPlayerDialog miniPlayerDialog(...)` |  |
| 495-495 | package | `boolean isBackPressedToExit(...)` |  |
| 496-496 | package | `boolean needsRefreshOnResume(...)` |  |
| 497-497 | package | `Runnable resetExitPrompt(...)` |  |
| 498-498 | package | `GestureDetectorCompat bottomBarGestureDetector(...)` |  |
| 499-499 | package | `View.OnTouchListener bottomBarTouchListener(...)` |  |
| 500-500 | private | `BottomBarViewBinder bottomBarBinder(...)` |  |
| 501-501 | package | `ListView historyList(...)` |  |
| 502-504 | public | `ArrayList<File> getBookmarks(...)` |  |
| 505-505 | public | `void addBookmark(...)` |  |
| 506-506 | public | `void openImageViewer(...)` |  |
| 507-507 | public | `void openImageViewer(...)` |  |
| 508-508 | private | `static String fileExtension(...)` |  |
| 509-509 | public | `void playMediaFile(...)` |  |
| 510-510 | public | `void showMiniPlayer(...)` |  |
| 511-511 | package | `PaneSplitController paneSplitController(...)` |  |
| 513-516 | private | `void setupPaneDivider(...)` |  |
| 518-521 | public | `void setPaneResizeMode(...)` |  |
| 525-525 | protected | `void onSaveInstanceState(...)` |  |
| 527-527 | protected | `void onPause(...)` |  |
| 529-529 | protected | `void onStop(...)` |  |
| 531-531 | public | `void startActivityForResult(...)` |  |
| 533-533 | public | `void onRequestPermissionsResult(...)` |  |
| 535-535 | protected | `void onActivityResult(...)` |  |
| 537-537 | public | `void onConfigurationChanged(...)` |  |
| 545-545 | public | `void runFromDrawer(...)` |  |
| 546-546 | public | `void openSidebarDrawer(...)` |  |
| 547-547 | public | `void closeSidebarDrawer(...)` |  |
| 548-548 | private | `void checkStoragePerm(...)` |  |
| 555-564 | package | `boolean isStagedEditPath(...)` |  |
| 567-574 | package | `boolean paneFolderIsEditableArchive(...)` |  |
| 576-578 | public | `void handleModifiedFileResult(...)` |  |
| 580-582 | public | `void handleModifiedFileResult(...)` |  |
| 584-589 | public | `void offerOuterUpdate(...)` |  |
| 591-602 | public | `File outermostArchive(...)` |  |
| 605-605 | package | `boolean sidebarReady(...)` |  |
| 608-608 | package | `boolean bookmarksReady(...)` |  |
| 610-610 | public | `void openBookmarksDrawer(...)` |  |
| 611-611 | public | `void ensureBookmarksReady(...)` |  |
| 612-612 | public | `void closeBookmarksDrawer(...)` |  |
| 613-613 | public | `void setBookmarksDrawerDraggable(...)` |  |
| 615-617 | public | `void clearPaneSelection(...)` |  |
| 619-621 | public | `void setMultiSelectModeUI(...)` |  |
| 623-625 | public | `void onPaneTouched(...)` |  |
| 627-629 | public | `boolean isSelectionModeActive(...)` |  |
| 631-633 | public | `MultiSelectController getMultiSelectController(...)` |  |
| 635-637 | private | `void setupSidebar(...)` |  |
| 639-641 | public | `List<String> getSidebarSectionOrder(...)` |  |
| 643-645 | public | `void refreshSidebar(...)` |  |
| 648-653 | public | `void refreshSidebarAsync(...)` |  |
| 655-657 | public | `boolean openBuiltInSidebarTool(...)` |  |
| 659-659 | package | `UiAnalysisFlow uiAnalysisFlow(...)` |  |
| 661-661 | public | `void openColorPickerTool(...)` |  |
| 662-662 | public | `void openLayoutInspectorTool(...)` |  |
| 665-667 | public | `List<String> bookmarkGroups(...)` |  |
| 669-671 | public | `Map<String, String> bookmarkLabels(...)` |  |
| 673-675 | public | `ArrayList<File> groupBookmarks(...)` |  |
| 677-679 | public | `int findBookmarkIndex(...)` |  |
| 681-683 | public | `void showBookmarkMenu(...)` |  |
| 685-687 | public | `void moveBookmark(...)` |  |
| 689-691 | public | `void saveBookmarkOrder(...)` |  |
| 693-695 | public | `RecyclerView getCurrentPane(...)` |  |
| 697-697 | public | `Resources rss(...)` |  |
| 701-701 | private | `ActivityResultLauncher<String> requestPermissionLauncher(...)` |  |
| 702-702 | package | `Runnable notificationPermissionContinuation(...)` |  |
| 703-708 | package | `ActivityResultLauncher<String> notificationPermissionLauncher(...)` |  |
| 709-719 | package | `ServiceConnection serviceConnection(...)` |  |
| 720-720 | package | `boolean isServiceBound(...)` |  |
| 721-721 | private | `Consumer<ActivityResult> pendingExternalFile(...)` |  |
| 722-722 | private | `Consumer<ActivityResult> pendingExternalSetting(...)` |  |
| 723-732 | private | `final ActivityResultLauncher<Intent> externalFileLauncher(...)` |  |
| 733-742 | private | `final ActivityResultLauncher<Intent> externalSettingLauncher(...)` |  |
| 745-757 | public | `void launchExternalFile(...)` |  |
| 759-759 | private | `Consumer<ActivityResult> pendingExternalApk(...)` |  |
| 760-769 | private | `final ActivityResultLauncher<Intent> externalApkLauncher(...)` |  |
| 772-784 | public | `void launchExternalApk(...)` |  |
| 787-799 | public | `void launchExternalSetting(...)` |  |
| 801-810 | package | `ActivityResultLauncher<Intent> colorPickerLauncher(...)` |  |
| 812-817 | private | `void setupSystemBars(...)` |  |
| 824-824 | private | `void upgradeThemePrefsIfNeeded(...)` | One-time upgrade from legacy theme storage (boolean "systemTheme" + |
| 826-1010 | protected | `void onCreate(...)` |  |
| 1012-1029 | package | `void setupNavigationButtons(...)` |  |
| 1031-1031 | package | `String resolveNewEntryName(...)` |  |
| 1033-1033 | public | `void openRightMenuDrawer(...)` |  |
| 1035-1035 | private | `static boolean isDescendantOf(...)` |  |
| 1042-1042 | private | `void setupBottomBarGestures(...)` | Installs responsive horizontal (drawers) and vertical (bookmarks) swipe detection across the |
| 1044-1044 | package | `void toggleRightMenuDrawer(...)` |  |
| 1047-1055 | public | `boolean dispatchKeyEvent(...)` |  |
| 1058-1126 | public | `boolean dispatchTouchEvent(...)` |  |
| 1130-1132 | public | `boolean navigateBack(...)` |  |
| 1134-1136 | public | `void navigateForward(...)` |  |
| 1138-1142 | public | `void clearSearchResults(...)` |  |
| 1144-1147 | package | `void updateNavigationButtons(...)` |  |
| 1149-1151 | package | `void pushNavigationHistory(...)` |  |
| 1153-1156 | public | `void recordOpenedFileHistory(...)` |  |
| 1158-1160 | private | `void refreshHistoryTab(...)` |  |
| 1165-1168 | public | `void loadFolder(...)` |  |
| 1171-1173 | public | `void loadZip(...)` |  |
| 1176-1188 | public | `void openFile(...)` |  |
| 1191-1199 | public | `void applyNavButtons(...)` |  |
| 1202-1209 | public | `void showHistory(...)` |  |
| 1212-1214 | public | `String shownPath(...)` |  |
| 1217-1219 | public | `int shownPane(...)` |  |
| 1222-1224 | public | `void guardPaneExit(...)` |  |
| 1226-1226 | private | `final PaneLoadOps paneLoadOps(...)` |  |
| 1228-1228 | public | `void loadFolderInPane(...)` |  |
| 1229-1229 | public | `void loadFolderInPane(...)` |  |
| 1230-1230 | public | `void loadFolderInPaneAsync(...)` |  |
| 1231-1231 | public | `void loadFolderInPaneAsync(...)` |  |
| 1232-1232 | public | `void loadFolderInPaneAsync(...)` |  |
| 1233-1233 | package | `void loadFolderInPaneAsyncUnchecked(...)` |  |
| 1234-1234 | public | `long beginNetworkPaneLoad(...)` |  |
| 1235-1235 | public | `void openSafTree(...)` |  |
| 1236-1236 | public | `void loadSafFolderInPane(...)` |  |
| 1237-1237 | public | `void bindFtpFolder(...)` |  |
| 1238-1238 | public | `boolean isNetworkPaneLoadCurrent(...)` |  |
| 1239-1239 | package | `void invalidatePaneLoad(...)` |  |
| 1240-1240 | package | `boolean isDirectLocalPath(...)` |  |
| 1243-1243 | package | `boolean samePlainFolderShown(...)` |  |
| 1253-1253 | private | `File[] filterNotHidden(...)` | Background-safe first half of a plain-folder load: storage listing plus |
| 1255-1255 | private | `boolean folderStillExists(...)` |  |
| 1257-1257 | package | `File findNearestExistingParent(...)` |  |
| 1259-1259 | package | `File[] listPlainFolder(...)` |  |
| 1267-1267 | package | `void setPaneBuildType(...)` | Main-thread second half of a plain-folder load: everything after the |
| 1269-1269 | package | `void updateBuildButtons(...)` |  |
| 1271-1271 | package | `void ensureArchiveSaveButtonViews(...)` |  |
| 1273-1273 | public | `void updateArchiveSaveButtons(...)` |  |
| 1275-1275 | package | `String formatStagedOpLabel(...)` |  |
| 1277-1277 | package | `void persistDirtyPaneState(...)` |  |
| 1279-1279 | package | `void guardAppExit(...)` |  |
| 1281-1281 | public | `void refreshPanesViewingArchive(...)` |  |
| 1283-1283 | public | `void guardPaneArchiveExit(...)` |  |
| 1288-1291 | public | `void showBuildApkDialog(...)` | Shows the Build Options dialog for a decompiled APK folder and builds/signs the output APK. |
| 1294-1300 | public | `void compileResourceFolder(...)` |  |
| 1303-1305 | public | `void compileSmaliFolder(...)` |  |
| 1307-1307 | private | `final ZipPaneLoadOps zipPaneLoadOps(...)` |  |
| 1308-1308 | public | `void loadZipFolderInPane(...)` |  |
| 1309-1309 | public | `void loadZipFolderInPane(...)` |  |
| 1310-1310 | package | `void loadZipFolderInPaneUnchecked(...)` |  |
| 1313-1313 | package | `boolean sameZipFolderShown(...)` |  |
| 1320-1320 | package | `ZipRead readZipFolder(...)` | Background-safe half of an archive listing: entry scan + filter. Works |
| 1330-1330 | package | `void runWhenIdle(...)` | Runs {@code r} on the main thread once the message queue goes idle |
| 1332-1332 | package | `void runWhenIdle(...)` |  |
| 1334-1334 | private | `boolean canListViaRoot(...)` |  |
| 1340-1340 | private | `void exitShareSession(...)` |  |
| 1342-1342 | package | `boolean canWriteNormally(...)` | True when the app uid itself can write to this directory. Read-only corners such as |
| 1344-1344 | package | `void createLocalEntry(...)` |  |
| 1346-1346 | private | `boolean mkdirViaRoot(...)` |  |
| 1348-1348 | private | `boolean touchViaRoot(...)` |  |
| 1351-1351 | package | `void showShizukuGuideOnce(...)` |  |
| 1356-1356 | private | `ImageView pluginToolbarButton(...)` |  |
| 1358-1358 | private | `void handleBackToExit(...)` |  |
| 1359-1361 | private | `void setupPluginToolbarButton(...)` |  |
| 1363-1365 | public | `void refreshPluginToolbarButton(...)` |  |
| 1367-1369 | private | `void presentToolbarActionsMenu(...)` |  |
| 1371-1374 | private | `void setupPullToRefresh(...)` |  |
| 1381-1381 | package | `long refreshGen1(...)` | Refreshes the given pane and automatically refreshes the other pane so both stay in sync. |
| 1382-1382 | package | `long refreshGen2(...)` |  |
| 1383-1383 | package | `boolean refreshFade1(...)` |  |
| 1384-1384 | package | `boolean refreshFade2(...)` |  |
| 1388-1388 | package | `String shownLocation1(...)` |  |
| 1389-1389 | package | `String shownLocation2(...)` |  |
| 1390-1390 | package | `Set<String> shownEntries1(...)` |  |
| 1391-1391 | package | `Set<String> shownEntries2(...)` |  |
| 1393-1395 | public | `void reloadPane(...)` |  |
| 1402-1402 | package | `boolean isSyncingOpposite(...)` | Reloads a pane and automatically reloads the other pane too, |
| 1404-1414 | package | `File unwrapLocalFolder(...)` |  |
| 1417-1430 | package | `int[] capturePaneScroll(...)` |  |
| 1432-1453 | package | `void restorePaneScroll(...)` |  |
| 1455-1471 | public | `boolean isSameLocationInPanes(...)` |  |
| 1478-1486 | public | `boolean arePanesInSameFolder(...)` | Whether both panes sit in the same folder, resolving symlinks so that |
| 1488-1488 | private | `final Map<String, int[]> folderScrollPositions1(...)` |  |
| 1489-1489 | private | `final Map<String, int[]> folderScrollPositions2(...)` |  |
| 1491-1514 | public | `void saveCurrentPaneScroll(...)` |  |
| 1516-1523 | public | `int[] getSavedScrollForLocation(...)` |  |
| 1525-1541 | public | `void highlightAndFocusItems(...)` |  |
| 1543-1545 | public | `void highlightAndFocusItem(...)` |  |
| 1547-1569 | private | `void focusFirstItem(...)` |  |
| 1571-1575 | public | `void flashPaneItem(...)` |  |
| 1578-1596 | public | `boolean locateFileInPane(...)` |  |
| 1599-1625 | public | `boolean locateZipEntryInPane(...)` |  |
| 1627-1646 | private | `void highlightLocatedItemAfterBind(...)` |  |
| 1648-1648 | private | `final Set<String> greenNames1(...)` |  |
| 1649-1649 | private | `final Set<String> greenNames2(...)` |  |
| 1651-1655 | public | `static final int COLOR_DIFF_ADDED(...)` |  |
| 1657-1662 | public | `void setDiffColorsPane2(...)` |  |
| 1664-1664 | package | `void updatePaneEmptyState(...)` |  |
| 1665-1668 | public | `Integer getDiffColor(...)` |  |
| 1670-1676 | public | `void clearDiffColors(...)` |  |
| 1678-1733 | public | `void performFolderCompare(...)` |  |
| 1735-1742 | public | `void markGreen(...)` |  |
| 1744-1750 | public | `void unmarkGreen(...)` |  |
| 1752-1779 | public | `void focusAndBlinkItem(...)` |  |
| 1781-1783 | public | `void focusAndBlinkItemTwice(...)` |  |
| 1785-1793 | public | `boolean isGreen(...)` |  |
| 1795-1804 | public | `void clearGreen(...)` |  |
| 1806-1806 | private | `final Map<String, ArchiveParent> archiveParents(...)` |  |
| 1807-1813 | public | `void noteArchiveParent(...)` |  |
| 1815-1823 | public | `ArchiveParent archiveParentOf(...)` |  |
| 1831-1833 | public | `android.content.Context context(...)` |  |
| 1836-1838 | public | `boolean isDrawableXmlEntry(...)` |  |
| 1841-1843 | public | `android.content.Intent dexCompareIntentForFile(...)` |  |
| 1846-1849 | public | `android.content.Intent nativeReIntentForFile(...)` |  |
| 1852-1854 | public | `void showDrawablePreviewDialog(...)` |  |
| 1857-1860 | public | `void showFlutterToolsDialog(...)` |  |
| 1863-1867 | public | `String resolvePermissionShortComment(...)` |  |
| 1870-1872 | public | `void showNativeCfgDialog(...)` |  |
| 1875-1890 | public | `android.content.Intent soEditorIntentForFile(...)` |  |
| 1893-1912 | public | `android.content.Intent arscEditorIntentForFile(...)` |  |
| 1915-1917 | public | `void promptDecompileAction(...)` |  |
| 1920-1922 | public | `void ensureFridaBundle(...)` |  |
| 1925-1927 | public | `void ensureFridaInject(...)` |  |
| 1930-1932 | public | `android.os.Handler uiHandler(...)` |  |
| 1935-1937 | public | `int theme(...)` |  |
| 1940-1942 | public | `File paneFolder(...)` |  |
| 1944-1944 | package | `boolean isStagedArchive(...)` |  |
| 1946-1946 | public | `void leaveArchive(...)` |  |
| 1954-1954 | public | `void leaveArchive(...)` | Steps out of an archive that is currently open at its root. Nested archives |
| 1956-1956 | private | `void leaveArchiveUnchecked(...)` |  |
| 1958-1960 | public | `MainFilesArrayAdapter getCurrentFilesAdapter(...)` |  |
| 1962-1964 | public | `RecyclerView paneView(...)` |  |
| 1979-2010 | private | `void checkPendingEditorResult(...)` |  |
| 2013-2026 | protected | `void onNewIntent(...)` |  |
| 2029-2223 | protected | `void onResume(...)` |  |
| 2225-2225 | private | `static boolean isDirectlyReadableFile(...)` |  |
| 2227-2227 | package | `void ensurePaneNotBlank(...)` |  |
| 2229-2229 | private | `void openSharedArchiveInPane1(...)` |  |
| 2231-2231 | private | `void openBookmarkShortcut(...)` |  |
| 2233-2277 | protected | `void onDestroy(...)` |  |
| 2279-2281 | public | `void showSearchDialog(...)` |  |
| 2290-2290 | private | `void showRecycleBinDialog(...)` | Fully stops the app: aborts long-running work, stops every service it |
| 2292-2294 | public | `void showFindInFilesDialog(...)` |  |
| 2296-2298 | public | `void showSettingsDialog(...)` |  |
| 2301-2316 | public | `void refreshVisibleFileLists(...)` |  |
| 2318-2320 | public | `void refreshBottomBar(...)` |  |
| 2323-2328 | public | `void reloadPaneHighlight(...)` |  |
| 2329-2332 | public | `boolean isNotHidden(...)` |  |
| 2333-2335 | package | `boolean isNotHidden(...)` |  |
| 2336-2338 | public | `void showSortDialog(...)` |  |
| 2339-2341 | package | `void showEditHiddenFilesDialog(...)` |  |
| 2343-2345 | public | `void refreshRightMenuDrawer(...)` |  |
| 2347-2350 | public | `void refreshMinimizedProcessesUi(...)` |  |
| 2351-2353 | public | `void sortFiles(...)` |  |
| 2354-2356 | package | `void sortZipEntries(...)` |  |
| 2358-2358 | package | `void onImagePicked(...)` |  |
| 2360-2360 | public | `static ImagePickCallback overlayImageCallback(...)` |  |
| 2361-2363 | public | `void showFtpServerDialog(...)` |  |
| 2364-2366 | public | `void showFtpClientDialog(...)` |  |
| 2367-2369 | public | `void fetchFtpDirAndLoad(...)` |  |
| 2370-2375 | private | `void loadFtpFolderInPane(...)` |  |
| 2378-2378 | public | `void showHiddenFilesMenu(...)` |  |
| 2379-2379 | private | `void maybePromptLegacyBottomBarReset(...)` |  |
| 2380-2380 | private | `void performExitApp(...)` |  |
| 2381-2381 | public | `void exitApp(...)` |  |
| 2382-2382 | public | `void setCurrentFolderFromSelected(...)` |  |
| 2383-2383 | public | `void setCurrentFolder(...)` |  |
| 2384-2384 | public | `void setCurrentArchiveFolder(...)` |  |
| 2385-2385 | public | `void setSelectedPane(...)` |  |
| 2386-2386 | public | `void setCurrentPane(...)` |  |
| 2387-2387 | private | `void updateFolderCount(...)` |  |
| 2388-2388 | public | `void setCurrentFolder(...)` |  |
| 2389-2389 | package | `void reloadPaneAsync(...)` |  |
| 2390-2390 | public | `void refreshAllPanes(...)` |  |
| 2391-2391 | public | `boolean panesShowSameFolder(...)` |  |
| 2392-2392 | public | `void startSamePanePaste(...)` |  |
| 2393-2393 | public | `MainFilesArrayAdapter paneFilesAdapter(...)` |  |
