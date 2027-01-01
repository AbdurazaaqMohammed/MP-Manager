# DexEditorActivity — 745L  (sha 76204276534c)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexEditorActivity.java` · 成员 195 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 207-207 | private | `static final long DOUBLE_PRESS_INTERVAL(...)` |  |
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
| 235-235 | private | `volatile boolean stringsLoading(...)` | tab entry does not spawn a second loader / loading dialog. */ |
| 238-238 | private | `volatile Object stringsLoadToken(...)` | A cancelled worker clears the loading state only for its own token. */ |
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
| 257-257 | private | `long lastBackPressTime(...)` |  |
| 258-258 | package | `UiStorePort.Store dexPref(...)` |  |
| 259-259 | private | `Menu optionsMenu(...)` |  |
| 260-260 | package | `boolean isJavaMode(...)` |  |
| 262-262 | package | `DrawerLayout drawerLayout(...)` |  |
| 263-263 | private | `Toolbar toolbar(...)` |  |
| 264-264 | package | `Toolbar drawerToolbar(...)` |  |
| 265-265 | package | `View drawerDexHome(...)` |  |
| 266-266 | package | `View drawerArscSwitch(...)` |  |
| 267-267 | package | `ImageView drawerDexHomeIcon(...)` |  |
| 268-268 | package | `ImageView drawerArscSwitchIcon(...)` |  |
| 269-269 | package | `TextView drawerDexHomeTitle(...)` |  |
| 270-270 | package | `TextView drawerArscSwitchTitle(...)` |  |
| 271-271 | private | `ApkEditorSwitchTargets.Target arscSwitchTarget(...)` |  |
| 272-272 | private | `ActionBarDrawerToggle drawerToggle(...)` |  |
| 273-273 | package | `ViewPager2 viewPager(...)` |  |
| 274-274 | package | `TabAdapter tabAdapter(...)` |  |
| 275-275 | private | `FastScrollerRecyclerView tabsRecyclerView(...)` |  |
| 276-276 | package | `View classListContainer(...)` |  |
| 277-277 | package | `ViewPager2 explorerViewPager(...)` |  |
| 278-278 | package | `FloatingActionButton fabDelete(...)` |  |
| 279-279 | private | `LinearLayout fabBackground(...)` |  |
| 280-280 | private | `volatile ProgressManager coreProgressDialog(...)` |  |
| 281-281 | private | `volatile Future<?> coreTaskFuture(...)` |  |
| 282-282 | package | `volatile boolean coreLoadCancelled(...)` |  |
| 283-283 | package | `volatile ProgressManager progressDialog(...)` |  |
| 290-321 | protected | `void onCreate(...)` |  |
| 324-333 | protected | `void onThemeChanged(...)` |  |
| 336-338 | public | `void onCompanionSwitchRollback(...)` |  |
| 344-352 | public | `boolean isLightTheme(...)` | True when the applied theme is a light one. Resolved from the theme itself |
| 355-359 | public | `int onSurfaceColor(...)` |  |
| 362-366 | public | `int surfaceColor(...)` |  |
| 368-381 | package | `int themeColor(...)` |  |
| 384-388 | protected | `void onSaveInstanceState(...)` |  |
| 391-408 | protected | `void onDestroy(...)` |  |
| 411-456 | public | `void onBackPressed(...)` |  |
| 471-475 | public | `void syncCurrentTabReadOnly(...)` |  |
| 483-483 | public | `UnifiedEditorFragment getCurrentFragment(...)` |  |
| 485-485 | public | `UnifiedEditorFragment getFragmentAtIndex(...)` |  |
| 487-487 | package | `void showTreeView(...)` |  |
| 489-489 | public | `void refreshExplorerPage(...)` |  |
| 491-491 | public | `void locateClass(...)` |  |
| 493-493 | public | `void openClass(...)` |  |
| 495-495 | private | `void openClassInSmali(...)` |  |
| 497-497 | public | `void openClassAtLine(...)` |  |
| 499-499 | public | `void openSearchResult(...)` |  |
| 501-501 | public | `void openSearchResultAtLine(...)` |  |
| 503-503 | public | `void addMethodJavaTab(...)` |  |
| 505-505 | public | `void addTab(...)` |  |
| 507-507 | public | `void showEditor(...)` |  |
| 509-509 | package | `void hideEditor(...)` |  |
| 511-511 | public | `EditorTab getTabForClassName(...)` |  |
| 513-513 | public | `EditorTab getTabForClassName(...)` |  |
| 515-515 | public | `void onContentModified(...)` |  |
| 517-517 | private | `boolean restoreSearchOrigin(...)` |  |
| 518-518 | package | `void captureSearchOrigin(...)` |  |
| 521-521 | private | `int findTabIndex(...)` |  |
| 525-525 | public | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 526-526 | package | `void retainViewState(...)` |  |
| 527-527 | package | `void promptDoublePressExit(...)` |  |
| 528-528 | package | `void confirmExitIfOptionsEffective(...)` |  |
| 529-529 | package | `void showExitConfirmation(...)` |  |
| 530-530 | protected | `String getMinimizeTitle(...)` |  |
| 531-531 | public | `void minimizeThis(...)` |  |
| 532-532 | package | `void exitActivity(...)` |  |
| 533-533 | package | `void initialize(...)` |  |
| 534-534 | package | `void initializeExplorerTabs(...)` |  |
| 535-535 | package | `void initializeLogic(...)` |  |
| 536-536 | public | `void loadStrings(...)` |  |
| 537-537 | package | `void finishCancelledStringsLoad(...)` |  |
| 538-538 | package | `void setupTabsTouchHelper(...)` |  |
| 539-539 | package | `boolean isSelectionModeActive(...)` |  |
| 540-540 | package | `void cancelSelectionMode(...)` |  |
| 541-541 | package | `void showProcessingProgress(...)` |  |
| 542-542 | package | `void showMultipleFabs(...)` |  |
| 543-543 | package | `void initializeFab(...)` |  |
| 544-544 | public | `float getDip(...)` |  |
| 545-545 | package | `void removeTab(...)` |  |
| 546-546 | package | `void removeTab(...)` |  |
| 547-547 | package | `void updateDrawerMenuState(...)` |  |
| 548-548 | package | `void updateToolbar(...)` |  |
| 549-549 | public | `void setToolbarSubtitle(...)` |  |
| 550-550 | public | `void setToolbarTitle(...)` |  |
| 551-551 | public | `void toggleDrawer(...)` |  |
| 552-552 | public | `boolean onCreateOptionsMenu(...)` |  |
| 553-553 | public | `boolean onPrepareOptionsMenu(...)` |  |
| 554-554 | public | `boolean onOptionsItemSelected(...)` |  |
| 555-555 | public | `void handleUndoRedo(...)` |  |
| 556-556 | public | `String getCurrentLineSmaliInstruction(...)` |  |
| 557-557 | package | `String readClassSmaliFromTree(...)` |  |
| 558-558 | package | `String decompileClassToJava(...)` |  |
| 559-559 | package | `String decompileTabToJava(...)` |  |
| 560-560 | public | `void closeCurrentTab(...)` |  |
| 561-561 | public | `void reloadCurrentTab(...)` |  |
| 562-562 | package | `void closeTabWithPrompt(...)` |  |
| 563-563 | public | `void smali2java(...)` |  |
| 564-564 | package | `void toggleComment(...)` |  |
| 565-565 | package | `void showJumpToLineDialog(...)` |  |
| 566-566 | public | `void showSmaliNavigation(...)` |  |
| 567-567 | public | `void showSmaliNavigationForClass(...)` |  |
| 568-568 | public | `void goTo(...)` |  |
| 569-569 | public | `void removeTabsForClass(...)` |  |
| 570-570 | package | `void saveCurrentTab(...)` |  |
| 571-571 | package | `void showCompilationOptionsDialog(...)` |  |
| 572-572 | package | `void applyPersistedCompilationOptions(...)` |  |
| 573-573 | package | `void resetSessionCompilationOptions(...)` |  |
| 574-574 | package | `boolean isCompilationOptionsActive(...)` |  |
| 575-575 | public | `void saveMultipleTabs(...)` |  |
| 576-576 | public | `List<EditorTab> businessDirtyTabs(...)` |  |
| 577-577 | protected | `void onResume(...)` |  |
| 578-578 | public | `boolean superOnOptionsItemSelected(...)` |  |
| 579-579 | public | `boolean superOnPrepareOptionsMenu(...)` |  |
| 580-580 | package | `void saveAndExitClicked(...)` |  |
| 582-582 | package | `private static long idCounter(...)` |  |
| 583-583 | package | `public final long id(...)` |  |
| 584-584 | package | `public String className(...)` |  |
| 585-585 | package | `public String title(...)` |  |
| 586-586 | package | `public String subtitle(...)` |  |
| 587-587 | package | `public String content(...)` |  |
| 588-588 | package | `public String originalContent(...)` |  |
| 589-590 | package | `public final int type(...)` |  |
| 591-591 | package | `public boolean isReadOnly(...)` |  |
| 592-592 | package | `public String javaMethodName(...)` |  |
| 595-595 | package | `public int pendingLine(...)` |  |
| 596-596 | package | `public int pendingColumn(...)` |  |
| 597-597 | package | `public String pendingQuery(...)` |  |
| 599-609 | package | ` EditorTab(...)` |  |
| 612-614 | public | `void showStringEditDialog(...)` |  |
| 617-623 | package | `void showInvalidRegexError(...)` |  |
| 625-627 | public | `AlertDialog showStringFilterDialog(...)` |  |
| 628-628 | public | `void showStringReplaceAllDialog(...)` |  |
| 630-630 | public | `void applyStringChanges(...)` |  |
| 633-639 | public | `void updateTranslationCounter(...)` |  |
| 640-640 | public | `void searchStringInClasses(...)` |  |
| 642-642 | public | `void revealSearchResultsTab(...)` |  |
| 644-644 | public | `void searchMethodUsages(...)` |  |
| 646-646 | public | `void traceMethodCallers(...)` |  |
| 648-648 | public | `void decompileMethodToJava(...)` |  |
| 650-650 | public | `void searchMethodOverrides(...)` |  |
| 652-652 | public | `void searchFieldUsages(...)` |  |
| 654-654 | public | `void searchClassUsages(...)` |  |
| 656-656 | public | `void searchSubclasses(...)` |  |
| 661-661 | private | `static final String AGGREGATE_SAVE_KEY(...)` |  |
| 664-664 | package | `TreeAdapter currentTreeAdapter(...)` |  |
| 666-666 | private | `void showBatchExportDialog(...)` |  |
| 668-668 | package | `void deleteTreeTargetsWithUndo(...)` |  |
| 671-671 | public | `void showAddClassDialog(...)` |  |
| 676-678 | public | `void showRenameDialog(...)` |  |
| 680-680 | package | `void executeRename(...)` |  |
| 682-700 | package | `void processRenameCandidate(...)` |  |
| 702-702 | package | `void importSmaliFiles(...)` |  |
| 706-708 | package | `public TabAdapter(...)` |  |
| 712-718 | package | `public Fragment createFragment(...)` |  |
| 721-723 | package | `public int getItemCount(...)` |  |
| 726-728 | package | `public long getItemId(...)` |  |
| 731-736 | package | `public boolean containsItem(...)` |  |
| 739-741 | package | `void updateDrawerHomeState(...)` |  |
| 743-743 | private | `void resolveResourceIdsInCurrentSmali(...)` |  |
