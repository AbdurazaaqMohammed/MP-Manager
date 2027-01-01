# DexEditorActivity — 583L  (sha d998da26f33c)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexEditorActivity.java` · 成员 201 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 207-207 | package | `final long DOUBLE_PRESS_INTERVAL(...)` |  |
| 208-208 | package | `DexEditorSession session(...)` |  |
| 210-212 | public | `EditorSession obtainEditorSession(...)` |  |
| 213-213 | package | `DexParkState.EditorViewState retainedView(...)` |  |
| 214-214 | public | `volatile DexTreePort classTree(...)` |  |
| 215-215 | public | `boolean isChanged(...)` |  |
| 216-216 | public | `boolean isSaved(...)` |  |
| 217-217 | public | `final List<EditorTab> tabs(...)` |  |
| 219-219 | public | `SmaliMethodFieldListFragment smaliMethodsFieldsStringsFragment(...)` |  |
| 220-220 | public | `Parcelable methodRecyclerViewState(...)` |  |
| 221-221 | public | `Parcelable stringsRecyclerViewState(...)` |  |
| 222-222 | public | `boolean wasStringsVisible(...)` |  |
| 223-223 | public | `String lastSmaliFilePath(...)` |  |
| 224-224 | package | `int currentTabIndex(...)` |  |
| 225-225 | package | `List<TreeNode> historyNodes(...)` |  |
| 226-226 | package | `List<String> stringList(...)` |  |
| 227-227 | package | `int stringsVersion(...)` |  |
| 229-229 | public | `boolean translationCounterShown(...)` |  |
| 232-232 | package | `int openTabRequested(...)` | async class-tree load must not override it with the Explorer tab. */ |
| 235-235 | package | `volatile boolean stringsLoading(...)` | tab entry does not spawn a second loader / loading dialog. */ |
| 238-238 | package | `volatile Object stringsLoadToken(...)` | A cancelled worker clears the loading state only for its own token. */ |
| 240-240 | public | `String projectSubtitle(...)` |  |
| 241-241 | package | `Stack<Integer> tabNavigationHistory(...)` |  |
| 242-242 | package | `List<DexTabNavigationController.SearchOrigin> searchOrigins(...)` |  |
| 243-243 | package | `boolean preserveSearchOrigins(...)` |  |
| 244-244 | package | `boolean suppressTabHistoryPush(...)` |  |
| 245-245 | package | `CompilationOptions sessionOptions(...)` |  |
| 246-246 | package | `List<TreeNode> treeRoots(...)` |  |
| 247-247 | package | `List<TreeNode> modifiedNodes(...)` |  |
| 249-249 | public | `int dexVersion(...)` |  |
| 250-250 | public | `final List<TreeNode> searchNodes(...)` |  |
| 251-251 | public | `String pendingSearchPath(...)` |  |
| 252-252 | public | `String pendingStringSearchQuery(...)` |  |
| 253-253 | public | `Runnable pendingUsageSearch(...)` |  |
| 254-254 | public | `DexTabsAdapter tabsAdapter(...)` |  |
| 255-255 | package | `boolean needsModifiedTreeRebuild(...)` |  |
| 256-256 | package | `boolean needsExplorerRefresh(...)` |  |
| 257-257 | package | `long lastBackPressTime(...)` |  |
| 258-258 | package | `UiStorePort.Store dexPref(...)` |  |
| 259-259 | package | `Menu optionsMenu(...)` |  |
| 260-260 | package | `boolean isJavaMode(...)` |  |
| 262-262 | package | `DrawerLayout drawerLayout(...)` |  |
| 263-263 | package | `Toolbar toolbar(...)` |  |
| 264-264 | package | `Toolbar drawerToolbar(...)` |  |
| 265-265 | package | `View drawerDexHome(...)` |  |
| 266-266 | package | `View drawerArscSwitch(...)` |  |
| 267-267 | package | `ImageView drawerDexHomeIcon(...)` |  |
| 268-268 | package | `ImageView drawerArscSwitchIcon(...)` |  |
| 269-269 | package | `TextView drawerDexHomeTitle(...)` |  |
| 270-270 | package | `TextView drawerArscSwitchTitle(...)` |  |
| 271-271 | package | `ApkEditorSwitchTargets.Target arscSwitchTarget(...)` |  |
| 272-272 | package | `ActionBarDrawerToggle drawerToggle(...)` |  |
| 273-273 | package | `ViewPager2 viewPager(...)` |  |
| 274-274 | package | `TabAdapter tabAdapter(...)` |  |
| 275-275 | package | `FastScrollerRecyclerView tabsRecyclerView(...)` |  |
| 276-276 | package | `View classListContainer(...)` |  |
| 277-277 | package | `ViewPager2 explorerViewPager(...)` |  |
| 278-278 | package | `FloatingActionButton fabDelete(...)` |  |
| 279-279 | package | `LinearLayout fabBackground(...)` |  |
| 280-280 | package | `volatile ProgressManager coreProgressDialog(...)` |  |
| 281-281 | package | `volatile Future<?> coreTaskFuture(...)` |  |
| 282-282 | package | `volatile boolean coreLoadCancelled(...)` |  |
| 283-283 | package | `volatile ProgressManager progressDialog(...)` |  |
| 290-321 | protected | `void onCreate(...)` |  |
| 324-324 | protected | `void onThemeChanged(...)` |  |
| 326-326 | public | `void onCompanionSwitchRollback(...)` |  |
| 327-327 | public | `boolean isLightTheme(...)` |  |
| 328-328 | public | `int onSurfaceColor(...)` |  |
| 329-329 | public | `int surfaceColor(...)` |  |
| 330-330 | package | `int themeColor(...)` |  |
| 333-337 | protected | `void onSaveInstanceState(...)` |  |
| 340-340 | protected | `void onDestroy(...)` |  |
| 341-341 | package | `void superOnDestroy(...)` |  |
| 344-344 | public | `void onBackPressed(...)` |  |
| 356-360 | public | `void syncCurrentTabReadOnly(...)` |  |
| 364-364 | public | `UnifiedEditorFragment getCurrentFragment(...)` |  |
| 366-366 | public | `UnifiedEditorFragment getFragmentAtIndex(...)` |  |
| 368-368 | package | `void showTreeView(...)` |  |
| 370-370 | public | `void refreshExplorerPage(...)` |  |
| 372-372 | public | `void locateClass(...)` |  |
| 374-374 | public | `void openClass(...)` |  |
| 376-376 | package | `void openClassInSmali(...)` |  |
| 378-378 | public | `void openClassAtLine(...)` |  |
| 380-380 | public | `void openSearchResult(...)` |  |
| 382-382 | public | `void openSearchResultAtLine(...)` |  |
| 384-384 | public | `void addMethodJavaTab(...)` |  |
| 386-386 | public | `void addTab(...)` |  |
| 388-388 | public | `void showEditor(...)` |  |
| 390-390 | package | `void hideEditor(...)` |  |
| 392-392 | public | `EditorTab getTabForClassName(...)` |  |
| 394-394 | public | `EditorTab getTabForClassName(...)` |  |
| 396-396 | public | `void onContentModified(...)` |  |
| 398-398 | package | `boolean restoreSearchOrigin(...)` |  |
| 399-399 | package | `void captureSearchOrigin(...)` |  |
| 401-401 | package | `int findTabIndex(...)` |  |
| 403-403 | public | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 404-404 | package | `void retainViewState(...)` |  |
| 405-405 | package | `boolean discardStateOnDestroy(...)` |  |
| 406-406 | package | `void promptDoublePressExit(...)` |  |
| 407-407 | package | `void confirmExitIfOptionsEffective(...)` |  |
| 408-408 | package | `void showExitConfirmation(...)` |  |
| 409-409 | protected | `String getMinimizeTitle(...)` |  |
| 410-410 | public | `void minimizeThis(...)` |  |
| 411-411 | package | `void exitActivity(...)` |  |
| 412-412 | package | `void initialize(...)` |  |
| 413-413 | package | `void initializeExplorerTabs(...)` |  |
| 414-414 | package | `void initializeLogic(...)` |  |
| 415-415 | public | `void loadStrings(...)` |  |
| 416-416 | package | `void finishCancelledStringsLoad(...)` |  |
| 417-417 | package | `void setupTabsTouchHelper(...)` |  |
| 418-418 | package | `boolean isSelectionModeActive(...)` |  |
| 419-419 | package | `void cancelSelectionMode(...)` |  |
| 420-420 | package | `void showProcessingProgress(...)` |  |
| 421-421 | package | `void showMultipleFabs(...)` |  |
| 422-422 | package | `void initializeFab(...)` |  |
| 423-423 | public | `float getDip(...)` |  |
| 424-424 | package | `void removeTab(...)` |  |
| 425-425 | package | `void removeTab(...)` |  |
| 426-426 | package | `void updateDrawerMenuState(...)` |  |
| 427-427 | package | `void updateToolbar(...)` |  |
| 428-428 | public | `void setToolbarSubtitle(...)` |  |
| 429-429 | public | `void setToolbarTitle(...)` |  |
| 430-430 | public | `void toggleDrawer(...)` |  |
| 431-431 | public | `boolean onCreateOptionsMenu(...)` |  |
| 432-432 | public | `boolean onPrepareOptionsMenu(...)` |  |
| 433-433 | public | `boolean onOptionsItemSelected(...)` |  |
| 434-434 | public | `void handleUndoRedo(...)` |  |
| 435-435 | public | `String getCurrentLineSmaliInstruction(...)` |  |
| 436-436 | package | `String readClassSmaliFromTree(...)` |  |
| 437-437 | package | `String decompileClassToJava(...)` |  |
| 438-438 | package | `String decompileTabToJava(...)` |  |
| 439-439 | public | `void closeCurrentTab(...)` |  |
| 440-440 | public | `void reloadCurrentTab(...)` |  |
| 441-441 | package | `void closeTabWithPrompt(...)` |  |
| 442-442 | public | `void smali2java(...)` |  |
| 443-443 | package | `void toggleComment(...)` |  |
| 444-444 | package | `void showJumpToLineDialog(...)` |  |
| 445-445 | public | `void showSmaliNavigation(...)` |  |
| 446-446 | public | `void showSmaliNavigationForClass(...)` |  |
| 447-447 | public | `void goTo(...)` |  |
| 448-448 | public | `void removeTabsForClass(...)` |  |
| 449-449 | package | `void saveCurrentTab(...)` |  |
| 450-450 | package | `void showCompilationOptionsDialog(...)` |  |
| 451-451 | package | `void applyPersistedCompilationOptions(...)` |  |
| 452-452 | package | `void resetSessionCompilationOptions(...)` |  |
| 453-453 | package | `boolean isCompilationOptionsActive(...)` |  |
| 454-454 | public | `void saveMultipleTabs(...)` |  |
| 455-455 | public | `List<EditorTab> businessDirtyTabs(...)` |  |
| 456-456 | protected | `void onResume(...)` |  |
| 457-457 | public | `boolean superOnOptionsItemSelected(...)` |  |
| 458-458 | public | `boolean superOnPrepareOptionsMenu(...)` |  |
| 459-459 | package | `void saveAndExitClicked(...)` |  |
| 460-460 | package | `void saveMultipleTabsInternal(...)` |  |
| 461-461 | package | `void saveTab(...)` |  |
| 462-462 | package | `boolean isBusinessDirtyTab(...)` |  |
| 464-466 | package | `void showErrorDialog(...)` |  |
| 467-469 | package | `void closeTab(...)` |  |
| 471-471 | package | `private static long idCounter(...)` |  |
| 472-472 | package | `public final long id(...)` |  |
| 473-473 | package | `public String className(...)` |  |
| 474-474 | package | `public String title(...)` |  |
| 475-475 | package | `public String subtitle(...)` |  |
| 476-476 | package | `public String content(...)` |  |
| 477-477 | package | `public String originalContent(...)` |  |
| 478-479 | package | `public final int type(...)` |  |
| 480-480 | package | `public boolean isReadOnly(...)` |  |
| 481-481 | package | `public String javaMethodName(...)` |  |
| 484-484 | package | `public int pendingLine(...)` |  |
| 485-485 | package | `public int pendingColumn(...)` |  |
| 486-486 | package | `public String pendingQuery(...)` |  |
| 488-498 | package | ` EditorTab(...)` |  |
| 501-503 | public | `void showStringEditDialog(...)` |  |
| 506-506 | package | `void showInvalidRegexError(...)` |  |
| 508-510 | public | `AlertDialog showStringFilterDialog(...)` |  |
| 511-511 | public | `void showStringReplaceAllDialog(...)` |  |
| 513-513 | public | `void applyStringChanges(...)` |  |
| 515-515 | public | `void updateTranslationCounter(...)` |  |
| 516-516 | public | `void searchStringInClasses(...)` |  |
| 518-518 | public | `void revealSearchResultsTab(...)` |  |
| 520-520 | public | `void searchMethodUsages(...)` |  |
| 522-522 | public | `void traceMethodCallers(...)` |  |
| 524-524 | public | `void decompileMethodToJava(...)` |  |
| 526-526 | public | `void searchMethodOverrides(...)` |  |
| 528-528 | public | `void searchFieldUsages(...)` |  |
| 530-530 | public | `void searchClassUsages(...)` |  |
| 532-532 | public | `void searchSubclasses(...)` |  |
| 534-534 | package | `final String AGGREGATE_SAVE_KEY(...)` |  |
| 535-535 | package | `volatile ProgressManager imageProgressDialog(...)` |  |
| 536-536 | package | `volatile CompletableFuture<SaveResult> observingAggregate(...)` |  |
| 537-537 | package | `String optionsEffectCacheKey(...)` |  |
| 538-538 | package | `boolean optionsEffectCacheValue(...)` |  |
| 540-540 | package | `TreeAdapter currentTreeAdapter(...)` |  |
| 542-542 | package | `void showBatchExportDialog(...)` |  |
| 544-544 | package | `void deleteTreeTargetsWithUndo(...)` |  |
| 546-546 | public | `void showAddClassDialog(...)` |  |
| 549-551 | public | `void showRenameDialog(...)` |  |
| 553-553 | package | `void executeRename(...)` |  |
| 555-573 | package | `void processRenameCandidate(...)` |  |
| 575-575 | package | `void importSmaliFiles(...)` |  |
| 577-579 | package | `void updateDrawerHomeState(...)` |  |
| 581-581 | package | `void resolveResourceIdsInCurrentSmali(...)` |  |
