# MainActivity — 7136L  (sha 1612c8808635)

来源: `mp-ui/src/main/java/io/github/abdu/ui/main/MainActivity.java` · 成员 485 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 246-248 | package | `io.github.abdu.domain.settings.main.UiPrefsPort uiPrefs(...)` |  |
| 250-252 | package | `DirSizeStore store(...)` |  |
| 266-266 | package | `WeakReference<MainActivity> CURRENT(...)` |  |
| 268-270 | public | `static MainActivity current(...)` |  |
| 272-272 | package | `boolean logEnabled(...)` |  |
| 273-273 | package | `File homeDir1(...)` |  |
| 274-274 | package | `File homeDir2(...)` |  |
| 275-275 | package | `MediaProjectionManager mediaProjectionManager(...)` |  |
| 276-276 | public | `File pane1Folder(...)` |  |
| 277-277 | public | `File pane2Folder(...)` |  |
| 278-278 | public | `int lastPaneSelected(...)` |  |
| 279-279 | public | `DialogUtil dialogUtil(...)` |  |
| 280-280 | public | `UIHelper uiHelper(...)` |  |
| 281-281 | package | `PaneNavigationController navigation(...)` |  |
| 283-285 | public | `PaneNavigationController getNavigation(...)` |  |
| 286-286 | package | `HistoryAdapter historyAdapter(...)` |  |
| 287-287 | public | `DrawerLayout drawerLayout(...)` |  |
| 288-288 | package | `int touchedPane(...)` |  |
| 289-289 | package | `float paneTouchDownX(...)` |  |
| 290-290 | package | `float paneTouchDownY(...)` |  |
| 291-291 | package | `boolean paneSelectedOnGesture(...)` |  |
| 292-292 | package | `BottomSheetBehavior<LinearLayout> bottomSheetBehavior(...)` |  |
| 293-293 | public | `boolean isSidebarDrawerOpen(...)` |  |
| 294-294 | public | `boolean isBookmarksDrawerOpen(...)` |  |
| 295-295 | package | `boolean isRightDrawerOpen(...)` |  |
| 296-296 | package | `TextView batteryMonitorText(...)` |  |
| 297-307 | package | `Runnable batteryTicker(...)` |  |
| 309-309 | public | `final MainLifecycleOps lifecycleOps(...)` |  |
| 310-310 | public | `final MainZipBindOps zipBindOps(...)` |  |
| 311-311 | public | `final MainPaneStateOps paneStateOps(...)` |  |
| 312-312 | package | `MainCompareOps compareOps(...)` |  |
| 313-313 | public | `final MainSetupOps setupOps(...)` |  |
| 314-314 | public | `final MainExternalLaunchOps externalLaunchOps(...)` |  |
| 315-315 | public | `final MainLocateDiffOps locateDiffOps(...)` |  |
| 317-317 | public | `Handler handler(...)` |  |
| 318-318 | package | `boolean systemTheme(...)` |  |
| 319-319 | public | `int theme(...)` |  |
| 320-320 | package | `boolean checkForUpdates(...)` |  |
| 321-321 | package | `File[] currentPane1Files(...)` |  |
| 322-322 | package | `File[] currentPane2Files(...)` |  |
| 323-323 | package | `List<ZipEntryInfo> currentPane1ZipEntries(...)` |  |
| 324-324 | package | `List<ZipEntryInfo> currentPane2ZipEntries(...)` |  |
| 325-325 | public | `final SortFilterController sortFilter(...)` |  |
| 328-328 | package | `Set<String> pendingDeletes(...)` |  |
| 330-332 | public | `void addPendingDeletes(...)` |  |
| 334-336 | public | `void removePendingDeletes(...)` |  |
| 338-340 | package | `boolean isPendingDelete(...)` |  |
| 342-353 | package | `boolean isPendingDeleteOrDescendant(...)` |  |
| 355-362 | private | `static String canonicalPendingKey(...)` |  |
| 364-364 | package | `FileSearchController fileSearch(...)` |  |
| 366-366 | public | `final RightMenuController rightMenu(...)` |  |
| 367-367 | public | `final SidebarController sidebar(...)` |  |
| 368-368 | package | `boolean lastCanGoBack(...)` |  |
| 369-369 | package | `boolean lastCanGoForward(...)` |  |
| 370-370 | package | `boolean trackingDrawerLaunch(...)` |  |
| 371-371 | package | `boolean drawerLaunchedActivity(...)` |  |
| 372-372 | package | `int pendingBackgroundDrawerClose(...)` |  |
| 375-375 | package | `SamePanePasteController samePanePaste(...)` |  |
| 376-376 | package | `BookmarksController bookmarksUI(...)` |  |
| 377-377 | public | `final MultiSelectController multiSelect(...)` |  |
| 378-378 | package | `FtpController ftp(...)` |  |
| 379-379 | package | `NetworkController network(...)` |  |
| 381-381 | public | `NetworkController getNetwork(...)` |  |
| 383-385 | public | `FtpController getFtp(...)` |  |
| 386-386 | package | `ApkResultHandler apkResults(...)` |  |
| 387-387 | package | `UpdateController updates(...)` |  |
| 388-388 | package | `PaneHighlightController paneHighlight(...)` |  |
| 389-389 | package | `Snackbar activeArchivePasswordSnackbar(...)` |  |
| 390-390 | package | `androidx.appcompat.app.AlertDialog legacyResetDialog(...)` |  |
| 391-391 | package | `String pane1PasswordNoticeArchive(...)` |  |
| 392-392 | package | `String pane2PasswordNoticeArchive(...)` |  |
| 399-399 | package | `ExecutorService listingExecutor(...)` | Cold-start listing worker: listFiles/filter/sort run here so first paint |
| 400-400 | package | `ExecutorService statsExecutor(...)` |  |
| 401-401 | public | `static final String EXTRA_BACK_EXITS_SHARE(...)` |  |
| 402-402 | package | `boolean backExitsShare(...)` |  |
| 404-404 | package | `volatile long paneLoadGen1(...)` |  |
| 405-405 | package | `volatile long paneLoadGen2(...)` |  |
| 407-407 | package | `volatile String pane1BuildType(...)` |  |
| 408-408 | package | `volatile String pane2BuildType(...)` |  |
| 410-410 | package | `View buildPane1Button(...)` |  |
| 411-411 | package | `View buildPane2Button(...)` |  |
| 413-413 | package | `View saveArchiveContainerPane1(...)` |  |
| 414-414 | package | `View saveArchiveContainerPane2(...)` |  |
| 415-415 | package | `View saveArchivePane1Button(...)` |  |
| 416-416 | package | `View saveArchivePane2Button(...)` |  |
| 417-417 | package | `TextView saveArchiveBadgePane1(...)` |  |
| 418-418 | package | `TextView saveArchiveBadgePane2(...)` |  |
| 419-419 | package | `boolean bypassArchiveExitGuard(...)` |  |
| 420-420 | package | `boolean initialPane1Loaded(...)` |  |
| 421-421 | package | `boolean initialPane2Loaded(...)` |  |
| 423-426 | package | `void markInitialPaneLoaded(...)` |  |
| 428-429 | package | `java.util.concurrent.atomic.AtomicLong folderHeaderGeneration(...)` |  |
| 430-430 | package | `String pendingDirToLoad(...)` |  |
| 431-431 | package | `String pendingHighlightName(...)` |  |
| 433-435 | public | `ActivityResultLauncher<String> permissionLauncher(...)` |  |
| 437-439 | public | `void setSystemTheme(...)` |  |
| 441-443 | public | `boolean isLogEnabled(...)` |  |
| 445-452 | public | `void setLogEnabled(...)` |  |
| 454-456 | public | `boolean isCheckForUpdates(...)` |  |
| 458-460 | public | `void setCheckForUpdates(...)` |  |
| 462-464 | public | `File getHomeDir1(...)` |  |
| 466-468 | public | `void setHomeDir1(...)` |  |
| 470-472 | public | `File getHomeDir2(...)` |  |
| 474-476 | public | `void setHomeDir2(...)` |  |
| 478-480 | public | `View.OnTouchListener bottomBarTouchListener(...)` |  |
| 482-486 | package | `boolean bottomBarCanScrollHorizontally(...)` |  |
| 488-490 | public | `File[] paneFiles(...)` |  |
| 492-494 | public | `List<ZipEntryInfo> paneZipEntries(...)` |  |
| 496-496 | package | `MiniPlayerDialog miniPlayerDialog(...)` |  |
| 498-498 | package | `boolean isBackPressedToExit(...)` |  |
| 499-499 | package | `boolean needsRefreshOnResume(...)` |  |
| 500-500 | package | `Runnable resetExitPrompt(...)` |  |
| 502-502 | package | `GestureDetectorCompat bottomBarGestureDetector(...)` |  |
| 503-503 | package | `View.OnTouchListener bottomBarTouchListener(...)` |  |
| 504-504 | package | `PaneSplitController paneSplitController(...)` |  |
| 505-505 | package | `BottomBarViewBinder bottomBarBinder(...)` |  |
| 506-506 | package | `ListView historyList(...)` |  |
| 508-510 | public | `ArrayList<File> getBookmarks(...)` |  |
| 512-519 | public | `void addBookmark(...)` |  |
| 521-523 | public | `void openImageViewer(...)` |  |
| 525-530 | public | `void openImageViewer(...)` |  |
| 532-536 | private | `static String fileExtension(...)` |  |
| 538-573 | public | `void playMediaFile(...)` |  |
| 575-579 | public | `void showMiniPlayer(...)` |  |
| 581-581 | private | `static final String PREF_PANE_SPLIT_RATIO(...)` |  |
| 582-582 | private | `static final String STATE_PANE_SPLIT_RATIO(...)` |  |
| 583-583 | private | `static final float DEFAULT_PANE_SPLIT_RATIO(...)` |  |
| 584-584 | private | `static final int MIN_PANE_WIDTH_DP(...)` |  |
| 585-585 | private | `float paneSplitRatio(...)` |  |
| 586-586 | private | `float paneDividerDragStartX(...)` |  |
| 587-587 | private | `float paneDividerDragStartRatio(...)` |  |
| 588-588 | private | `boolean paneDividerDragging(...)` |  |
| 589-589 | private | `boolean paneResizeMode(...)` |  |
| 591-609 | package | `void setupPaneDivider(...)` |  |
| 611-626 | private | `void setupPaneResizeExitButton(...)` |  |
| 628-671 | public | `void setPaneResizeMode(...)` |  |
| 673-705 | private | `boolean handlePaneDividerTouch(...)` |  |
| 707-727 | private | `boolean handlePaneDividerKey(...)` |  |
| 729-734 | private | `int paneDividerWidth(...)` |  |
| 736-748 | private | `void updatePaneSplitRatioFromTouch(...)` |  |
| 750-757 | private | `float clampPaneSplitRatio(...)` |  |
| 759-775 | private | `void applyPaneSplitRatio(...)` |  |
| 777-785 | private | `void setPaneWidth(...)` |  |
| 787-792 | private | `void persistPaneSplitRatio(...)` |  |
| 795-820 | protected | `void onSaveInstanceState(...)` |  |
| 823-856 | protected | `void onPause(...)` |  |
| 859-871 | protected | `void onStop(...)` |  |
| 874-879 | public | `void startActivityForResult(...)` |  |
| 887-906 | public | `void runFromDrawer(...)` | Runs a drawer item action immediately. If it launches another Activity, |
| 908-933 | private | `void closeDrawerByGravity(...)` |  |
| 935-943 | public | `void openSidebarDrawer(...)` |  |
| 945-948 | public | `void closeSidebarDrawer(...)` |  |
| 950-957 | package | `void checkStoragePerm(...)` |  |
| 960-966 | public | `void onRequestPermissionsResult(...)` |  |
| 969-1030 | protected | `void onActivityResult(...)` |  |
| 1033-1042 | package | `boolean isStagedEditPath(...)` |  |
| 1045-1052 | package | `boolean paneFolderIsEditableArchive(...)` |  |
| 1054-1056 | public | `void handleModifiedFileResult(...)` |  |
| 1058-1060 | public | `void handleModifiedFileResult(...)` |  |
| 1062-1067 | public | `void offerOuterUpdate(...)` |  |
| 1069-1080 | public | `File outermostArchive(...)` |  |
| 1082-1100 | public | `void openBookmarksDrawer(...)` |  |
| 1103-1103 | package | `boolean sidebarReady(...)` |  |
| 1105-1116 | private | `void ensureSidebarReady(...)` |  |
| 1119-1119 | package | `boolean bookmarksReady(...)` |  |
| 1121-1156 | public | `void ensureBookmarksReady(...)` |  |
| 1158-1166 | public | `void closeBookmarksDrawer(...)` |  |
| 1168-1172 | public | `void setBookmarksDrawerDraggable(...)` |  |
| 1174-1176 | public | `void clearPaneSelection(...)` |  |
| 1178-1180 | public | `void setMultiSelectModeUI(...)` |  |
| 1182-1184 | public | `void onPaneTouched(...)` |  |
| 1186-1188 | public | `boolean isSelectionModeActive(...)` |  |
| 1190-1192 | package | `void setupSidebar(...)` |  |
| 1194-1196 | public | `List<String> getSidebarSectionOrder(...)` |  |
| 1198-1200 | public | `void refreshSidebar(...)` |  |
| 1203-1208 | public | `void refreshSidebarAsync(...)` |  |
| 1211-1257 | public | `void openColorPickerTool(...)` |  |
| 1260-1263 | public | `void openLayoutInspectorTool(...)` |  |
| 1265-1265 | package | `UiAnalysisFlow uiAnalysisFlow(...)` |  |
| 1267-1293 | package | `UiAnalysisFlow uiAnalysisFlow(...)` |  |
| 1295-1305 | private | `void startUiAnalysisServiceInternal(...)` |  |
| 1307-1320 | private | `void stopUiAnalysisServiceInternal(...)` |  |
| 1322-1329 | private | `void requestNotificationPermission(...)` |  |
| 1332-1334 | public | `List<String> bookmarkGroups(...)` |  |
| 1336-1338 | public | `Map<String, String> bookmarkLabels(...)` |  |
| 1340-1342 | public | `ArrayList<File> groupBookmarks(...)` |  |
| 1344-1346 | public | `int findBookmarkIndex(...)` |  |
| 1348-1350 | public | `void showBookmarkMenu(...)` |  |
| 1352-1354 | public | `void saveBookmarkOrder(...)` |  |
| 1356-1358 | public | `RecyclerView getCurrentPane(...)` |  |
| 1360-1360 | public | `Resources rss(...)` |  |
| 1363-1388 | public | `void onConfigurationChanged(...)` |  |
| 1390-1390 | package | `ActivityResultLauncher<String> requestPermissionLauncher(...)` |  |
| 1391-1391 | private | `Runnable notificationPermissionContinuation(...)` |  |
| 1392-1397 | private | `final ActivityResultLauncher<String> notificationPermissionLauncher(...)` |  |
| 1398-1408 | private | `final ServiceConnection serviceConnection(...)` |  |
| 1409-1409 | private | `boolean isServiceBound(...)` |  |
| 1410-1410 | private | `Consumer<ActivityResult> pendingExternalFile(...)` |  |
| 1411-1411 | private | `Consumer<ActivityResult> pendingExternalSetting(...)` |  |
| 1412-1421 | private | `final ActivityResultLauncher<Intent> externalFileLauncher(...)` |  |
| 1422-1431 | private | `final ActivityResultLauncher<Intent> externalSettingLauncher(...)` |  |
| 1434-1446 | public | `void launchExternalFile(...)` |  |
| 1448-1448 | private | `Consumer<ActivityResult> pendingExternalApk(...)` |  |
| 1449-1458 | private | `final ActivityResultLauncher<Intent> externalApkLauncher(...)` |  |
| 1461-1473 | public | `void launchExternalApk(...)` |  |
| 1476-1488 | public | `void launchExternalSetting(...)` |  |
| 1490-1499 | private | `final ActivityResultLauncher<Intent> colorPickerLauncher(...)` |  |
| 1501-1506 | package | `void setupSystemBars(...)` |  |
| 1513-1530 | package | `void upgradeThemePrefsIfNeeded(...)` | One-time upgrade from legacy theme storage (boolean "systemTheme" + |
| 1533-2202 | protected | `void onCreate(...)` |  |
| 2204-2219 | private | `File resolveStartupFolder(...)` |  |
| 2227-2283 | private | `boolean restorePanesFromSavedState(...)` | Restores both panes after a configuration recreation (rotation, multi-window, |
| 2285-2302 | package | `void setupNavigationButtons(...)` |  |
| 2304-2328 | package | `String resolveNewEntryName(...)` |  |
| 2330-2338 | public | `void openRightMenuDrawer(...)` |  |
| 2340-2349 | private | `static boolean isDescendantOf(...)` |  |
| 2356-2483 | package | `void setupBottomBarGestures(...)` | Installs responsive horizontal (drawers) and vertical (bookmarks) swipe detection across the |
| 2485-2494 | package | `void toggleRightMenuDrawer(...)` |  |
| 2497-2505 | public | `boolean dispatchKeyEvent(...)` |  |
| 2508-2576 | public | `boolean dispatchTouchEvent(...)` |  |
| 2578-2578 | public | `boolean superDispatchKeyEvent(...)` |  |
| 2579-2579 | public | `boolean superDispatchTouchEvent(...)` |  |
| 2582-2628 | public | `void onBackPressed(...)` |  |
| 2630-2630 | package | `void superOnBackPressed(...)` |  |
| 2632-2647 | private | `void exitShareSession(...)` |  |
| 2649-2668 | private | `void handleBackToExit(...)` |  |
| 2670-2672 | public | `boolean navigateBack(...)` |  |
| 2674-2676 | public | `void navigateForward(...)` |  |
| 2678-2682 | public | `void clearSearchResults(...)` |  |
| 2684-2687 | package | `void updateNavigationButtons(...)` |  |
| 2689-2691 | package | `void pushNavigationHistory(...)` |  |
| 2693-2696 | public | `void recordOpenedFileHistory(...)` |  |
| 2701-2704 | public | `void loadFolder(...)` |  |
| 2707-2709 | public | `void loadZip(...)` |  |
| 2712-2724 | public | `void openFile(...)` |  |
| 2727-2735 | public | `void applyNavButtons(...)` |  |
| 2738-2745 | public | `void showHistory(...)` |  |
| 2748-2750 | public | `String shownPath(...)` |  |
| 2753-2755 | public | `int shownPane(...)` |  |
| 2758-2760 | public | `void guardPaneExit(...)` |  |
| 2762-2770 | public | `void loadFolderInPane(...)` |  |
| 2772-2813 | private | `void loadFolderInPaneUnchecked(...)` |  |
| 2815-2838 | package | `boolean isDirectLocalPath(...)` |  |
| 2845-2868 | public | `void openSafTree(...)` | Opens a granted SAF tree in pane 1. Used by the Documents providers |
| 2876-2878 | public | `void loadSafFolderInPane(...)` | Lists a provider-backed folder (a granted SAF tree or an exported |
| 2880-2906 | private | `void loadSafFolderInPaneUnchecked(...)` |  |
| 2908-2936 | private | `void bindSafFolder(...)` |  |
| 2938-2983 | private | `void loadRemoteFolderUnchecked(...)` |  |
| 2985-2989 | public | `long beginNetworkPaneLoad(...)` |  |
| 2991-2993 | public | `boolean isNetworkPaneLoadCurrent(...)` |  |
| 2995-3011 | public | `void bindFtpFolder(...)` |  |
| 3014-3024 | package | `boolean samePlainFolderShown(...)` |  |
| 3034-3041 | private | `File[] filterNotHidden(...)` | Background-safe first half of a plain-folder load: storage listing plus |
| 3043-3047 | private | `boolean folderStillExists(...)` |  |
| 3049-3058 | package | `File findNearestExistingParent(...)` |  |
| 3060-3170 | package | `File[] listPlainFolder(...)` |  |
| 3177-3236 | private | `void bindListedFolder(...)` | Main-thread second half of a plain-folder load: everything after the |
| 3238-3241 | package | `void setPaneBuildType(...)` |  |
| 3247-3252 | private | `static boolean isPlainLocalBuildFolder(...)` | Folder-type half of the plain-local guard (see isPlainLocalPaneShown). |
| 3255-3262 | private | `boolean isPlainLocalPaneShown(...)` |  |
| 3264-3273 | private | `void ensureBuildButtonViews(...)` |  |
| 3275-3279 | package | `void updateBuildButtons(...)` |  |
| 3281-3306 | package | `void ensureArchiveSaveButtonViews(...)` |  |
| 3308-3313 | public | `void updateArchiveSaveButtons(...)` |  |
| 3315-3336 | private | `void updateArchiveSaveButton(...)` |  |
| 3338-3347 | private | `void onSaveArchiveButtonClicked(...)` |  |
| 3349-3360 | private | `void onSaveArchiveButtonLongClicked(...)` |  |
| 3366-3813 | private | `void showPendingArchiveChangesDialog(...)` | Archive dialog flow; body kept |
| 3815-3823 | package | `String formatStagedOpLabel(...)` |  |
| 3829-3848 | public | `void refreshPanesViewingArchive(...)` | Reloads whichever pane(s) are currently browsing {@code zipFile} (preserving subdir & scroll), |
| 3850-3858 | private | `void runBypassingExitGuard(...)` |  |
| 3860-3869 | private | `boolean isNestedDescendantOf(...)` |  |
| 3872-3911 | private | `File dirtyArchiveIfLeaving(...)` |  |
| 3913-3924 | public | `void guardPaneArchiveExit(...)` |  |
| 3926-3948 | private | `void showUnsavedArchiveDialog(...)` |  |
| 3950-3960 | package | `void guardAppExit(...)` |  |
| 3962-3979 | package | `void persistDirtyPaneState(...)` |  |
| 3981-3998 | private | `void updateBuildButton(...)` |  |
| 4000-4023 | private | `void onBuildButtonClicked(...)` |  |
| 4029-4063 | public | `static String detectDecompiledApkBuildType(...)` | Returns the matching {@link BuildOptions} type constant when {@code files} |
| 4069-4096 | public | `static String detectDecompiledApkBuildType(...)` | Checks whether {@code folder} is a decompiled APK root without listing |
| 4098-4114 | private | `static boolean hasDecompiledCodeDir(...)` |  |
| 4119-4323 | public | `void showBuildApkDialog(...)` | Shows the Build Options dialog for a decompiled APK folder and builds/signs the output APK. |
| 4326-4328 | public | `void compileResourceFolder(...)` |  |
| 4331-4333 | public | `void compileSmaliFolder(...)` |  |
| 4335-4369 | private | `void runFolderCompile(...)` |  |
| 4372-4382 | private | `static TextInputLayout slotDropdown(...)` |  |
| 4384-4386 | private | `static int indexOfValue(...)` |  |
| 4388-4390 | public | `void loadZipFolderInPane(...)` |  |
| 4396-4399 | public | `void loadZipFolderInPane(...)` | adapter is bound (e.g. scroll restore). Null to skip. |
| 4401-4541 | package | `void loadZipFolderInPaneUnchecked(...)` |  |
| 4544-4557 | package | `boolean sameZipFolderShown(...)` |  |
| 4564-4665 | package | `ZipRead readZipFolder(...)` | Background-safe half of an archive listing: entry scan + filter. Works |
| 4668-4706 | package | `void bindZipFolder(...)` |  |
| 4708-4718 | package | `void clearArchivePasswordNotice(...)` |  |
| 4720-4763 | private | `void maybeShowArchivePasswordNotice(...)` |  |
| 4765-4770 | package | `void updatePaneEmptyState(...)` |  |
| 4772-4774 | public | `void loadFolderInPane(...)` |  |
| 4777-4780 | package | `void invalidatePaneLoad(...)` |  |
| 4782-4787 | private | `void cancelPaneIconLoader(...)` |  |
| 4796-4798 | public | `void loadFolderInPaneAsync(...)` | Cold-start / non-interactive plain-folder load: listing, filtering and |
| 4800-4802 | public | `void loadFolderInPaneAsync(...)` |  |
| 4808-4817 | public | `void loadFolderInPaneAsync(...)` | adapter is bound (e.g. scroll restore). Null to skip. |
| 4819-4883 | package | `void loadFolderInPaneAsyncUnchecked(...)` |  |
| 4891-4915 | package | `void runWhenIdle(...)` | Runs {@code r} on the main thread once the message queue goes idle |
| 4917-4919 | package | `void runWhenIdle(...)` |  |
| 4926-4932 | private | `static boolean canWriteNormally(...)` | True when the app uid itself can write to this directory. Read-only corners such as |
| 4934-4950 | package | `void createLocalEntry(...)` |  |
| 4952-4961 | private | `boolean mkdirViaRoot(...)` |  |
| 4963-4974 | private | `boolean touchViaRoot(...)` |  |
| 4977-5006 | package | `void showShizukuGuideOnce(...)` |  |
| 5008-5016 | private | `void bindBottomLongPress(...)` |  |
| 5018-5023 | private | `void applyBottomButtonEnabled(...)` |  |
| 5025-5030 | package | `boolean showMsgOnLongPress(...)` |  |
| 5035-5035 | private | `ImageView pluginToolbarButton(...)` |  |
| 5045-5073 | package | `void setupPluginToolbarButton(...)` | Adds the native plugin-actions button to the top toolbar: metrics |
| 5081-5101 | public | `void refreshPluginToolbarButton(...)` | Visibility refresh driven off the UI thread: discovery goes through the |
| 5110-5129 | private | `void showToolbarActionsMenu(...)` | Native popup listing toolbar.actions hook entries. Order, hiding and |
| 5131-5155 | private | `void presentToolbarActionsMenu(...)` |  |
| 5158-5170 | private | `void dispatchHookEntry(...)` |  |
| 5172-5179 | public | `void reloadCurrentFolder(...)` |  |
| 5181-5184 | package | `void setupPullToRefresh(...)` |  |
| 5190-5215 | public | `void refreshPane(...)` | Refreshes the given pane and automatically refreshes the other pane so both stay in sync. |
| 5217-5217 | package | `long refreshGen1(...)` |  |
| 5218-5218 | package | `long refreshGen2(...)` |  |
| 5219-5219 | package | `boolean refreshFade1(...)` |  |
| 5220-5220 | package | `boolean refreshFade2(...)` |  |
| 5223-5231 | private | `void markRefreshLoad(...)` |  |
| 5233-5233 | package | `String shownLocation1(...)` |  |
| 5234-5234 | package | `String shownLocation2(...)` |  |
| 5235-5235 | package | `Set<String> shownEntries1(...)` |  |
| 5236-5236 | package | `Set<String> shownEntries2(...)` |  |
| 5238-5263 | private | `boolean updateShownListing(...)` |  |
| 5265-5296 | package | `void playPaneTransition(...)` |  |
| 5298-5300 | public | `void reloadPane(...)` |  |
| 5306-5309 | public | `void reloadPane(...)` | Reloads a pane and automatically reloads the other pane too, |
| 5311-5311 | package | `boolean isSyncingOpposite(...)` |  |
| 5313-5323 | package | `File unwrapLocalFolder(...)` |  |
| 5325-5348 | private | `void reloadOnePane(...)` |  |
| 5351-5364 | package | `int[] capturePaneScroll(...)` |  |
| 5366-5387 | package | `void restorePaneScroll(...)` |  |
| 5389-5405 | public | `boolean isSameLocationInPanes(...)` |  |
| 5412-5420 | public | `boolean arePanesInSameFolder(...)` | Whether both panes sit in the same folder, resolving symlinks so that |
| 5422-5422 | private | `final Map<String, int[]> folderScrollPositions1(...)` |  |
| 5423-5423 | private | `final Map<String, int[]> folderScrollPositions2(...)` |  |
| 5425-5448 | public | `void saveCurrentPaneScroll(...)` |  |
| 5450-5457 | public | `int[] getSavedScrollForLocation(...)` |  |
| 5459-5475 | public | `void highlightAndFocusItems(...)` |  |
| 5477-5479 | public | `void highlightAndFocusItem(...)` |  |
| 5481-5502 | package | `void focusFirstItem(...)` |  |
| 5504-5510 | public | `void refreshPaneAfterChange(...)` |  |
| 5512-5516 | public | `void flashPaneItem(...)` |  |
| 5519-5537 | public | `boolean locateFileInPane(...)` |  |
| 5540-5564 | public | `boolean locateZipEntryInPane(...)` |  |
| 5566-5585 | private | `void highlightLocatedItemAfterBind(...)` |  |
| 5587-5587 | package | `Set<String> greenNames1(...)` |  |
| 5588-5588 | package | `Set<String> greenNames2(...)` |  |
| 5590-5593 | public | `static final int COLOR_DIFF_ADDED(...)` |  |
| 5595-5600 | public | `void setDiffColorsPane2(...)` |  |
| 5602-5605 | public | `Integer getDiffColor(...)` |  |
| 5607-5613 | public | `void clearDiffColors(...)` |  |
| 5615-5670 | public | `void performFolderCompare(...)` |  |
| 5672-5678 | public | `void markGreen(...)` |  |
| 5680-5686 | public | `void unmarkGreen(...)` |  |
| 5688-5714 | public | `void focusAndBlinkItem(...)` |  |
| 5716-5723 | public | `boolean isGreen(...)` |  |
| 5725-5734 | public | `void clearGreen(...)` |  |
| 5736-5736 | package | `Map<String, ArchiveParent> archiveParents(...)` |  |
| 5737-5743 | public | `void noteArchiveParent(...)` |  |
| 5745-5752 | public | `ArchiveParent archiveParentOf(...)` |  |
| 5762-5764 | public | `android.content.Context context(...)` |  |
| 5767-5767 | public | `void ensureFridaBundle(...)` |  |
| 5769-5769 | public | `void ensureFridaInject(...)` |  |
| 5770-5770 | package | `public Context hostContext(...)` |  |
| 5771-5771 | package | `public void feedback(...)` |  |
| 5773-5773 | public | `void promptDecompileAction(...)` |  |
| 5774-5774 | package | `public Handler mainHandler(...)` |  |
| 5775-5775 | package | `public boolean uiAlive(...)` |  |
| 5776-5776 | package | `public Resources rss(...)` |  |
| 5777-5777 | package | `public void setImagePickCallback(...)` |  |
| 5778-5778 | package | `public void showAntisplitDialog(...)` |  |
| 5779-5779 | package | `public BookmarksAdapter createBookmarksAdapter(...)` |  |
| 5780-5780 | package | `public void showBookmarkShortcutDialog(...)` |  |
| 5781-5781 | package | `public <T extends View> T hostViewById(...)` |  |
| 5782-5782 | package | `public MaterialAlertDialogBuilder hostDialogBuilder(...)` |  |
| 5783-5783 | package | `public boolean openToolLauncher(...)` |  |
| 5784-5784 | package | `public void pinToolShortcut(...)` |  |
| 5785-5785 | package | `public void showMinimizedProcessesList(...)` |  |
| 5786-5786 | package | `public void showMenuEditTip(...)` |  |
| 5787-5787 | package | `public void showBookmarkShortcut(...)` |  |
| 5788-5788 | package | `public void showArchivePasswords(...)` |  |
| 5789-5789 | package | `public void ensurePluginTrusted(...)` |  |
| 5790-5790 | package | `public void showRecycleBinDialog(...)` |  |
| 5791-5791 | package | `public void closeRightMenuDrawer(...)` |  |
| 5792-5792 | package | `public void swapPaneFolders(...)` |  |
| 5793-5793 | package | `public void showBatchReplaceDialog(...)` |  |
| 5794-5794 | package | `public void showAxmlBulkReplaceDialog(...)` |  |
| 5795-5795 | package | `public Class<?> mainActivityClass(...)` |  |
| 5796-5796 | package | `public android.view.View.OnClickListener showSignSettingsDialog(...)` |  |
| 5797-5797 | package | `public androidx.appcompat.app.AppCompatActivity hostActivity(...)` |  |
| 5798-5798 | package | `public int lastPaneSelected(...)` |  |
| 5799-5799 | package | `public android.view.View.OnClickListener signSettingsDialogListener(...)` |  |
| 5800-5800 | package | `public File pane1Folder(...)` |  |
| 5801-5801 | package | `public File pane2Folder(...)` |  |
| 5802-5802 | package | `public void showError(...)` |  |
| 5803-5803 | package | `public io.github.abdu.ui.network.NetworkConnectionsDialog createConnectionsDialog(...)` |  |
| 5804-5804 | package | `public ActivityResultLauncher<String> registerLocalNetworkPermission(...)` |  |
| 5805-5805 | package | `public ActivityResultLauncher<String[]> registerPrivateKeyPicker(...)` |  |
| 5808-5810 | public | `boolean isDrawableXmlEntry(...)` |  |
| 5813-5815 | public | `android.content.Intent dexCompareIntentForFile(...)` |  |
| 5818-5822 | public | `android.content.Intent nativeReIntentForFile(...)` |  |
| 5825-5828 | public | `void showDrawablePreviewDialog(...)` |  |
| 5831-5833 | public | `void showFlutterToolsDialog(...)` |  |
| 5836-5839 | public | `String resolvePermissionShortComment(...)` |  |
| 5842-5844 | public | `android.os.Handler uiHandler(...)` |  |
| 5847-5849 | public | `int theme(...)` |  |
| 5852-5854 | public | `File paneFolder(...)` |  |
| 5856-5867 | package | `boolean isStagedArchive(...)` |  |
| 5869-5871 | public | `void leaveArchive(...)` |  |
| 5879-5885 | public | `void leaveArchive(...)` | Steps out of an archive that is currently open at its root. Nested archives |
| 5887-5907 | private | `void leaveArchiveUnchecked(...)` |  |
| 5909-5911 | public | `MainFilesArrayAdapter getCurrentFilesAdapter(...)` |  |
| 5913-5915 | public | `RecyclerView paneView(...)` |  |
| 5917-5921 | public | `MainFilesArrayAdapter paneFilesAdapter(...)` |  |
| 5924-5927 | public | `void startSamePanePaste(...)` |  |
| 5929-5938 | public | `void refreshAllPanes(...)` |  |
| 5946-5985 | package | `void reloadPaneAsync(...)` | onResume/programmatic refresh without main-thread I/O: plain folders |
| 5987-6027 | public | `void setCurrentFolder(...)` |  |
| 6029-6043 | private | `void updateFolderCount(...)` |  |
| 6045-6063 | private | `void navigatePathBreadcrumb(...)` |  |
| 6065-6099 | public | `void setCurrentPane(...)` |  |
| 6101-6106 | public | `void setSelectedPane(...)` |  |
| 6109-6112 | public | `void setCurrentArchiveFolder(...)` |  |
| 6114-6137 | public | `void setCurrentFolder(...)` |  |
| 6139-6170 | package | `void checkPendingEditorResult(...)` |  |
| 6173-6186 | protected | `void onNewIntent(...)` |  |
| 6189-6382 | protected | `void onResume(...)` |  |
| 6384-6394 | private | `static boolean isDirectlyReadableFile(...)` |  |
| 6396-6406 | package | `void ensurePaneNotBlank(...)` |  |
| 6408-6440 | package | `void openSharedArchiveInPane1(...)` |  |
| 6442-6486 | package | `void openBookmarkShortcut(...)` |  |
| 6494-6494 | private | `static boolean flowActive(...)` | Handles the first-run flow on fresh installs once storage permission is granted: |
| 6495-6495 | private | `static WeakReference<MainActivity> activeActivity(...)` |  |
| 6496-6496 | private | `static AlertDialog activeDialog(...)` |  |
| 6498-6512 | public | `static void maybeRun(...)` |  |
| 6514-6516 | public | `static boolean isFlowActive(...)` |  |
| 6518-6523 | public | `static void onHostDestroyed(...)` |  |
| 6525-6533 | private | `static void dismissActiveDialog(...)` |  |
| 6535-6539 | private | `static void clearState(...)` |  |
| 6541-6543 | private | `static boolean isAlive(...)` |  |
| 6545-6548 | private | `static boolean isCurrentHostAlive(...)` |  |
| 6550-6565 | private | `static void checkForBackupAndPrompt(...)` |  |
| 6567-6586 | private | `static void showRestoreDialog(...)` |  |
| 6588-6620 | private | `static void applyRestore(...)` |  |
| 6623-6666 | protected | `void onDestroy(...)` |  |
| 6668-6670 | public | `void showSearchDialog(...)` |  |
| 6678-6681 | public | `void exitApp(...)` | Fully stops the app: aborts long-running work, stops every service it |
| 6683-6786 | private | `void performExitApp(...)` |  |
| 6789-6834 | package | `void showRecycleBinDialog(...)` |  |
| 6836-6874 | private | `void showRecycleBinItemDialog(...)` |  |
| 6876-6878 | public | `void showFindInFilesDialog(...)` |  |
| 6880-6882 | public | `void showSettingsDialog(...)` |  |
| 6885-6900 | public | `void refreshVisibleFileLists(...)` |  |
| 6902-6904 | public | `void refreshBottomBar(...)` |  |
| 6906-6924 | package | `void maybePromptLegacyBottomBarReset(...)` |  |
| 6927-6932 | public | `void reloadPaneHighlight(...)` |  |
| 6934-6937 | public | `boolean isNotHidden(...)` |  |
| 6939-6941 | package | `boolean isNotHidden(...)` |  |
| 6943-6945 | public | `void showSortDialog(...)` |  |
| 6947-6949 | package | `void showEditHiddenFilesDialog(...)` |  |
| 6952-6954 | public | `void refreshRightMenuDrawer(...)` |  |
| 6957-6960 | public | `void refreshMinimizedProcessesUi(...)` |  |
| 6962-6968 | private | `void startBatteryMonitor(...)` |  |
| 6970-6974 | private | `void stopBatteryMonitor(...)` |  |
| 6976-6999 | private | `int readBatteryCurrent(...)` |  |
| 7001-7048 | private | `void updateBatteryStatus(...)` |  |
| 7050-7102 | public | `void showHiddenFilesMenu(...)` |  |
| 7104-7106 | public | `void sortFiles(...)` |  |
| 7108-7110 | package | `void sortZipEntries(...)` |  |
| 7113-7113 | package | `void onImagePicked(...)` |  |
| 7116-7116 | public | `static ImagePickCallback overlayImageCallback(...)` |  |
| 7118-7120 | public | `void showFtpServerDialog(...)` |  |
| 7122-7124 | public | `void showFtpClientDialog(...)` |  |
| 7126-7128 | public | `void fetchFtpDirAndLoad(...)` |  |
| 7130-7135 | private | `void loadFtpFolderInPane(...)` |  |
