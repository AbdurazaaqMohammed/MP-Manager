# MainActivity — 7142L  (sha 06b4df61f809)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java` · 成员 486 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 246-248 | package | `io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort uiPrefs(...)` |  |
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
| 2939-2941 | private | `void loadRemoteFolder(...)` |  |
| 2943-2988 | private | `void loadRemoteFolderUnchecked(...)` |  |
| 2990-2994 | public | `long beginNetworkPaneLoad(...)` |  |
| 2996-2998 | public | `boolean isNetworkPaneLoadCurrent(...)` |  |
| 3000-3016 | public | `void bindFtpFolder(...)` |  |
| 3019-3029 | package | `boolean samePlainFolderShown(...)` |  |
| 3039-3046 | private | `File[] filterNotHidden(...)` | Background-safe first half of a plain-folder load: storage listing plus |
| 3048-3052 | private | `boolean folderStillExists(...)` |  |
| 3054-3063 | package | `File findNearestExistingParent(...)` |  |
| 3065-3175 | package | `File[] listPlainFolder(...)` |  |
| 3182-3241 | private | `void bindListedFolder(...)` | Main-thread second half of a plain-folder load: everything after the |
| 3243-3246 | package | `void setPaneBuildType(...)` |  |
| 3252-3257 | private | `static boolean isPlainLocalBuildFolder(...)` | Folder-type half of the plain-local guard (see isPlainLocalPaneShown). |
| 3260-3267 | private | `boolean isPlainLocalPaneShown(...)` |  |
| 3269-3278 | private | `void ensureBuildButtonViews(...)` |  |
| 3280-3284 | package | `void updateBuildButtons(...)` |  |
| 3286-3311 | package | `void ensureArchiveSaveButtonViews(...)` |  |
| 3313-3318 | public | `void updateArchiveSaveButtons(...)` |  |
| 3320-3341 | private | `void updateArchiveSaveButton(...)` |  |
| 3343-3352 | private | `void onSaveArchiveButtonClicked(...)` |  |
| 3354-3365 | private | `void onSaveArchiveButtonLongClicked(...)` |  |
| 3371-3818 | private | `void showPendingArchiveChangesDialog(...)` | Archive dialog flow (previously {@code MainArchiveDialogsHelper}); body kept |
| 3820-3828 | package | `String formatStagedOpLabel(...)` |  |
| 3834-3853 | public | `void refreshPanesViewingArchive(...)` | Reloads whichever pane(s) are currently browsing {@code zipFile} (preserving subdir & scroll), |
| 3855-3863 | private | `void runBypassingExitGuard(...)` |  |
| 3865-3874 | private | `boolean isNestedDescendantOf(...)` |  |
| 3877-3916 | private | `File dirtyArchiveIfLeaving(...)` |  |
| 3918-3929 | public | `void guardPaneArchiveExit(...)` |  |
| 3931-3953 | private | `void showUnsavedArchiveDialog(...)` |  |
| 3955-3965 | package | `void guardAppExit(...)` |  |
| 3967-3984 | package | `void persistDirtyPaneState(...)` |  |
| 3986-4003 | private | `void updateBuildButton(...)` |  |
| 4005-4028 | private | `void onBuildButtonClicked(...)` |  |
| 4034-4068 | public | `static String detectDecompiledApkBuildType(...)` | Returns the matching {@link BuildOptions} type constant when {@code files} |
| 4074-4101 | public | `static String detectDecompiledApkBuildType(...)` | Checks whether {@code folder} is a decompiled APK root without listing |
| 4103-4119 | private | `static boolean hasDecompiledCodeDir(...)` |  |
| 4124-4328 | public | `void showBuildApkDialog(...)` | Shows the Build Options dialog for a decompiled APK folder and builds/signs the output APK. |
| 4331-4333 | public | `void compileResourceFolder(...)` |  |
| 4336-4338 | public | `void compileSmaliFolder(...)` |  |
| 4340-4374 | private | `void runFolderCompile(...)` |  |
| 4377-4387 | private | `static TextInputLayout slotDropdown(...)` |  |
| 4389-4391 | private | `static int indexOfValue(...)` |  |
| 4393-4395 | public | `void loadZipFolderInPane(...)` |  |
| 4401-4404 | public | `void loadZipFolderInPane(...)` | adapter is bound (e.g. scroll restore). Null to skip. |
| 4406-4546 | package | `void loadZipFolderInPaneUnchecked(...)` |  |
| 4549-4562 | package | `boolean sameZipFolderShown(...)` |  |
| 4569-4670 | package | `ZipRead readZipFolder(...)` | Background-safe half of an archive listing: entry scan + filter. Works |
| 4673-4711 | package | `void bindZipFolder(...)` |  |
| 4713-4723 | package | `void clearArchivePasswordNotice(...)` |  |
| 4725-4768 | private | `void maybeShowArchivePasswordNotice(...)` |  |
| 4770-4775 | package | `void updatePaneEmptyState(...)` |  |
| 4777-4779 | public | `void loadFolderInPane(...)` |  |
| 4782-4785 | package | `void invalidatePaneLoad(...)` |  |
| 4787-4792 | private | `void cancelPaneIconLoader(...)` |  |
| 4801-4803 | public | `void loadFolderInPaneAsync(...)` | Cold-start / non-interactive plain-folder load: listing, filtering and |
| 4805-4807 | public | `void loadFolderInPaneAsync(...)` |  |
| 4813-4822 | public | `void loadFolderInPaneAsync(...)` | adapter is bound (e.g. scroll restore). Null to skip. |
| 4824-4888 | package | `void loadFolderInPaneAsyncUnchecked(...)` |  |
| 4896-4920 | package | `void runWhenIdle(...)` | Runs {@code r} on the main thread once the message queue goes idle |
| 4922-4924 | package | `void runWhenIdle(...)` |  |
| 4931-4937 | private | `static boolean canWriteNormally(...)` | True when the app uid itself can write to this directory. Read-only corners such as |
| 4939-4955 | package | `void createLocalEntry(...)` |  |
| 4957-4966 | private | `boolean mkdirViaRoot(...)` |  |
| 4968-4979 | private | `boolean touchViaRoot(...)` |  |
| 4982-5011 | package | `void showShizukuGuideOnce(...)` |  |
| 5013-5021 | private | `void bindBottomLongPress(...)` |  |
| 5023-5028 | private | `void applyBottomButtonEnabled(...)` |  |
| 5030-5035 | package | `boolean showMsgOnLongPress(...)` |  |
| 5040-5040 | private | `ImageView pluginToolbarButton(...)` |  |
| 5050-5078 | package | `void setupPluginToolbarButton(...)` | Adds the native plugin-actions button to the top toolbar: metrics |
| 5086-5106 | public | `void refreshPluginToolbarButton(...)` | Visibility refresh driven off the UI thread: discovery goes through the |
| 5115-5134 | private | `void showToolbarActionsMenu(...)` | Native popup listing toolbar.actions hook entries. Order, hiding and |
| 5136-5160 | private | `void presentToolbarActionsMenu(...)` |  |
| 5163-5175 | private | `void dispatchHookEntry(...)` |  |
| 5177-5184 | public | `void reloadCurrentFolder(...)` |  |
| 5186-5189 | package | `void setupPullToRefresh(...)` |  |
| 5195-5220 | public | `void refreshPane(...)` | Refreshes the given pane and automatically refreshes the other pane so both stay in sync. |
| 5222-5222 | package | `long refreshGen1(...)` |  |
| 5223-5223 | package | `long refreshGen2(...)` |  |
| 5224-5224 | package | `boolean refreshFade1(...)` |  |
| 5225-5225 | package | `boolean refreshFade2(...)` |  |
| 5228-5236 | private | `void markRefreshLoad(...)` |  |
| 5238-5238 | package | `String shownLocation1(...)` |  |
| 5239-5239 | package | `String shownLocation2(...)` |  |
| 5240-5240 | package | `Set<String> shownEntries1(...)` |  |
| 5241-5241 | package | `Set<String> shownEntries2(...)` |  |
| 5243-5268 | private | `boolean updateShownListing(...)` |  |
| 5270-5301 | package | `void playPaneTransition(...)` |  |
| 5303-5305 | public | `void reloadPane(...)` |  |
| 5311-5314 | public | `void reloadPane(...)` | Reloads a pane and automatically reloads the other pane too, |
| 5316-5316 | package | `boolean isSyncingOpposite(...)` |  |
| 5318-5328 | package | `File unwrapLocalFolder(...)` |  |
| 5330-5353 | private | `void reloadOnePane(...)` |  |
| 5356-5369 | package | `int[] capturePaneScroll(...)` |  |
| 5371-5392 | package | `void restorePaneScroll(...)` |  |
| 5394-5410 | public | `boolean isSameLocationInPanes(...)` |  |
| 5417-5425 | public | `boolean arePanesInSameFolder(...)` | Whether both panes sit in the same folder, resolving symlinks so that |
| 5427-5427 | private | `final Map<String, int[]> folderScrollPositions1(...)` |  |
| 5428-5428 | private | `final Map<String, int[]> folderScrollPositions2(...)` |  |
| 5430-5453 | public | `void saveCurrentPaneScroll(...)` |  |
| 5455-5462 | public | `int[] getSavedScrollForLocation(...)` |  |
| 5464-5480 | public | `void highlightAndFocusItems(...)` |  |
| 5482-5484 | public | `void highlightAndFocusItem(...)` |  |
| 5486-5507 | package | `void focusFirstItem(...)` |  |
| 5509-5515 | public | `void refreshPaneAfterChange(...)` |  |
| 5517-5521 | public | `void flashPaneItem(...)` |  |
| 5524-5542 | public | `boolean locateFileInPane(...)` |  |
| 5545-5569 | public | `boolean locateZipEntryInPane(...)` |  |
| 5571-5590 | private | `void highlightLocatedItemAfterBind(...)` |  |
| 5592-5592 | package | `Set<String> greenNames1(...)` |  |
| 5593-5593 | package | `Set<String> greenNames2(...)` |  |
| 5595-5598 | public | `static final int COLOR_DIFF_ADDED(...)` |  |
| 5600-5605 | public | `void setDiffColorsPane2(...)` |  |
| 5607-5610 | public | `Integer getDiffColor(...)` |  |
| 5612-5618 | public | `void clearDiffColors(...)` |  |
| 5620-5675 | public | `void performFolderCompare(...)` |  |
| 5677-5683 | public | `void markGreen(...)` |  |
| 5685-5691 | public | `void unmarkGreen(...)` |  |
| 5693-5719 | public | `void focusAndBlinkItem(...)` |  |
| 5721-5728 | public | `boolean isGreen(...)` |  |
| 5730-5739 | public | `void clearGreen(...)` |  |
| 5741-5741 | package | `Map<String, ArchiveParent> archiveParents(...)` |  |
| 5742-5748 | public | `void noteArchiveParent(...)` |  |
| 5750-5757 | public | `ArchiveParent archiveParentOf(...)` |  |
| 5767-5769 | public | `android.content.Context context(...)` |  |
| 5772-5772 | public | `void ensureFridaBundle(...)` |  |
| 5774-5774 | public | `void ensureFridaInject(...)` |  |
| 5775-5775 | package | `public Context hostContext(...)` |  |
| 5776-5776 | package | `public void feedback(...)` |  |
| 5778-5778 | public | `void promptDecompileAction(...)` |  |
| 5779-5779 | package | `public Handler mainHandler(...)` |  |
| 5780-5780 | package | `public boolean uiAlive(...)` |  |
| 5781-5781 | package | `public Resources rss(...)` |  |
| 5782-5782 | package | `public void setImagePickCallback(...)` |  |
| 5783-5783 | package | `public void showAntisplitDialog(...)` |  |
| 5784-5784 | package | `public BookmarksAdapter createBookmarksAdapter(...)` |  |
| 5785-5785 | package | `public void showBookmarkShortcutDialog(...)` |  |
| 5786-5786 | package | `public <T extends View> T hostViewById(...)` |  |
| 5787-5787 | package | `public MaterialAlertDialogBuilder hostDialogBuilder(...)` |  |
| 5788-5788 | package | `public boolean openToolLauncher(...)` |  |
| 5789-5789 | package | `public void pinToolShortcut(...)` |  |
| 5790-5790 | package | `public void showMinimizedProcessesList(...)` |  |
| 5791-5791 | package | `public void showMenuEditTip(...)` |  |
| 5792-5792 | package | `public void showBookmarkShortcut(...)` |  |
| 5793-5793 | package | `public void showArchivePasswords(...)` |  |
| 5794-5794 | package | `public void ensurePluginTrusted(...)` |  |
| 5795-5795 | package | `public void showRecycleBinDialog(...)` |  |
| 5796-5796 | package | `public void closeRightMenuDrawer(...)` |  |
| 5797-5797 | package | `public void swapPaneFolders(...)` |  |
| 5798-5798 | package | `public void showBatchReplaceDialog(...)` |  |
| 5799-5799 | package | `public void showAxmlBulkReplaceDialog(...)` |  |
| 5800-5800 | package | `public Class<?> mainActivityClass(...)` |  |
| 5801-5801 | package | `public android.view.View.OnClickListener showSignSettingsDialog(...)` |  |
| 5802-5802 | package | `public androidx.appcompat.app.AppCompatActivity hostActivity(...)` |  |
| 5803-5803 | package | `public int lastPaneSelected(...)` |  |
| 5804-5804 | package | `public android.view.View.OnClickListener signSettingsDialogListener(...)` |  |
| 5805-5805 | package | `public File pane1Folder(...)` |  |
| 5806-5806 | package | `public File pane2Folder(...)` |  |
| 5807-5807 | package | `public void showError(...)` |  |
| 5808-5808 | package | `public io.github.abdurazaaqmohammed.ui.network.NetworkConnectionsDialog createConnectionsDialog(...)` |  |
| 5809-5809 | package | `public ActivityResultLauncher<String> registerLocalNetworkPermission(...)` |  |
| 5810-5810 | package | `public ActivityResultLauncher<String[]> registerPrivateKeyPicker(...)` |  |
| 5813-5815 | public | `boolean isDrawableXmlEntry(...)` |  |
| 5818-5820 | public | `android.content.Intent dexCompareIntentForFile(...)` |  |
| 5823-5827 | public | `android.content.Intent nativeReIntentForFile(...)` |  |
| 5830-5833 | public | `void showDrawablePreviewDialog(...)` |  |
| 5836-5838 | public | `void showFlutterToolsDialog(...)` |  |
| 5841-5844 | public | `String resolvePermissionShortComment(...)` |  |
| 5847-5849 | public | `android.os.Handler uiHandler(...)` |  |
| 5852-5854 | public | `int theme(...)` |  |
| 5857-5859 | public | `File paneFolder(...)` |  |
| 5861-5872 | package | `boolean isStagedArchive(...)` |  |
| 5874-5876 | public | `void leaveArchive(...)` |  |
| 5884-5890 | public | `void leaveArchive(...)` | Steps out of an archive that is currently open at its root. Nested archives |
| 5892-5912 | private | `void leaveArchiveUnchecked(...)` |  |
| 5914-5916 | public | `MainFilesArrayAdapter getCurrentFilesAdapter(...)` |  |
| 5918-5920 | public | `RecyclerView paneView(...)` |  |
| 5922-5926 | public | `MainFilesArrayAdapter paneFilesAdapter(...)` |  |
| 5929-5932 | public | `void startSamePanePaste(...)` |  |
| 5934-5943 | public | `void refreshAllPanes(...)` |  |
| 5951-5990 | package | `void reloadPaneAsync(...)` | onResume/programmatic refresh without main-thread I/O: plain folders |
| 5992-6032 | public | `void setCurrentFolder(...)` |  |
| 6034-6048 | private | `void updateFolderCount(...)` |  |
| 6050-6068 | private | `void navigatePathBreadcrumb(...)` |  |
| 6070-6104 | public | `void setCurrentPane(...)` |  |
| 6106-6111 | public | `void setSelectedPane(...)` |  |
| 6114-6117 | public | `void setCurrentArchiveFolder(...)` |  |
| 6119-6142 | public | `void setCurrentFolder(...)` |  |
| 6144-6175 | package | `void checkPendingEditorResult(...)` |  |
| 6178-6191 | protected | `void onNewIntent(...)` |  |
| 6194-6387 | protected | `void onResume(...)` |  |
| 6389-6399 | private | `static boolean isDirectlyReadableFile(...)` |  |
| 6401-6411 | package | `void ensurePaneNotBlank(...)` |  |
| 6413-6445 | package | `void openSharedArchiveInPane1(...)` |  |
| 6447-6491 | package | `void openBookmarkShortcut(...)` |  |
| 6500-6500 | private | `static boolean flowActive(...)` | Handles the first-run flow on fresh installs once storage permission is granted: |
| 6501-6501 | private | `static WeakReference<MainActivity> activeActivity(...)` |  |
| 6502-6502 | private | `static AlertDialog activeDialog(...)` |  |
| 6504-6518 | public | `static void maybeRun(...)` |  |
| 6520-6522 | public | `static boolean isFlowActive(...)` |  |
| 6524-6529 | public | `static void onHostDestroyed(...)` |  |
| 6531-6539 | private | `static void dismissActiveDialog(...)` |  |
| 6541-6545 | private | `static void clearState(...)` |  |
| 6547-6549 | private | `static boolean isAlive(...)` |  |
| 6551-6554 | private | `static boolean isCurrentHostAlive(...)` |  |
| 6556-6571 | private | `static void checkForBackupAndPrompt(...)` |  |
| 6573-6592 | private | `static void showRestoreDialog(...)` |  |
| 6594-6626 | private | `static void applyRestore(...)` |  |
| 6629-6672 | protected | `void onDestroy(...)` |  |
| 6674-6676 | public | `void showSearchDialog(...)` |  |
| 6684-6687 | public | `void exitApp(...)` | Fully stops the app: aborts long-running work, stops every service it |
| 6689-6792 | private | `void performExitApp(...)` |  |
| 6795-6840 | package | `void showRecycleBinDialog(...)` |  |
| 6842-6880 | private | `void showRecycleBinItemDialog(...)` |  |
| 6882-6884 | public | `void showFindInFilesDialog(...)` |  |
| 6886-6888 | public | `void showSettingsDialog(...)` |  |
| 6891-6906 | public | `void refreshVisibleFileLists(...)` |  |
| 6908-6910 | public | `void refreshBottomBar(...)` |  |
| 6912-6930 | package | `void maybePromptLegacyBottomBarReset(...)` |  |
| 6933-6938 | public | `void reloadPaneHighlight(...)` |  |
| 6940-6943 | public | `boolean isNotHidden(...)` |  |
| 6945-6947 | package | `boolean isNotHidden(...)` |  |
| 6949-6951 | public | `void showSortDialog(...)` |  |
| 6953-6955 | package | `void showEditHiddenFilesDialog(...)` |  |
| 6958-6960 | public | `void refreshRightMenuDrawer(...)` |  |
| 6963-6966 | public | `void refreshMinimizedProcessesUi(...)` |  |
| 6968-6974 | private | `void startBatteryMonitor(...)` |  |
| 6976-6980 | private | `void stopBatteryMonitor(...)` |  |
| 6982-7005 | private | `int readBatteryCurrent(...)` |  |
| 7007-7054 | private | `void updateBatteryStatus(...)` |  |
| 7056-7108 | public | `void showHiddenFilesMenu(...)` |  |
| 7110-7112 | public | `void sortFiles(...)` |  |
| 7114-7116 | package | `void sortZipEntries(...)` |  |
| 7119-7119 | package | `void onImagePicked(...)` |  |
| 7122-7122 | public | `static ImagePickCallback overlayImageCallback(...)` |  |
| 7124-7126 | public | `void showFtpServerDialog(...)` |  |
| 7128-7130 | public | `void showFtpClientDialog(...)` |  |
| 7132-7134 | public | `void fetchFtpDirAndLoad(...)` |  |
| 7136-7141 | private | `void loadFtpFolderInPane(...)` |  |
