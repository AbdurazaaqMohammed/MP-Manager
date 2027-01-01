# DexEditorActivity — 5197L  (sha 56b04f4f58d6)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexEditorActivity.java` · 成员 314 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 207-207 | private | `static final long DOUBLE_PRESS_INTERVAL(...)` |  |
| 208-208 | private | `DexEditorSession session(...)` |  |
| 210-212 | public | `EditorSession obtainEditorSession(...)` |  |
| 213-213 | private | `EditorViewState retainedView(...)` |  |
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
| 225-225 | private | `final List<TreeNode> historyNodes(...)` |  |
| 226-226 | private | `final List<String> stringList(...)` |  |
| 227-227 | private | `int stringsVersion(...)` |  |
| 229-229 | public | `boolean translationCounterShown(...)` |  |
| 232-232 | private | `int openTabRequested(...)` | async class-tree load must not override it with the Explorer tab. */ |
| 235-235 | private | `volatile boolean stringsLoading(...)` | tab entry does not spawn a second loader / loading dialog. */ |
| 238-238 | private | `volatile Object stringsLoadToken(...)` | A cancelled worker clears the loading state only for its own token. */ |
| 240-240 | public | `String projectSubtitle(...)` |  |
| 241-241 | private | `final Stack<Integer> tabNavigationHistory(...)` |  |
| 242-242 | private | `final List<SearchOrigin> searchOrigins(...)` |  |
| 243-243 | private | `boolean preserveSearchOrigins(...)` |  |
| 244-244 | private | `boolean suppressTabHistoryPush(...)` |  |
| 245-245 | package | `CompilationOptions sessionOptions(...)` |  |
| 246-246 | private | `final List<TreeNode> treeRoots(...)` |  |
| 247-247 | private | `final List<TreeNode> modifiedNodes(...)` |  |
| 249-249 | public | `int dexVersion(...)` |  |
| 250-250 | public | `final List<TreeNode> searchNodes(...)` |  |
| 251-251 | public | `String pendingSearchPath(...)` |  |
| 252-252 | public | `String pendingStringSearchQuery(...)` |  |
| 253-253 | public | `Runnable pendingUsageSearch(...)` |  |
| 254-254 | public | `TabsAdapter tabsAdapter(...)` |  |
| 255-255 | private | `boolean needsModifiedTreeRebuild(...)` |  |
| 256-256 | private | `boolean needsExplorerRefresh(...)` |  |
| 257-257 | private | `long lastBackPressTime(...)` |  |
| 258-258 | package | `UiStorePort.Store dexPref(...)` |  |
| 259-259 | private | `Menu optionsMenu(...)` |  |
| 260-260 | private | `boolean isJavaMode(...)` |  |
| 262-262 | private | `DrawerLayout drawerLayout(...)` |  |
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
| 274-274 | private | `TabAdapter tabAdapter(...)` |  |
| 275-275 | private | `FastScrollerRecyclerView tabsRecyclerView(...)` |  |
| 276-276 | private | `View classListContainer(...)` |  |
| 277-277 | private | `ViewPager2 explorerViewPager(...)` |  |
| 278-278 | private | `FloatingActionButton fabDelete(...)` |  |
| 279-279 | private | `LinearLayout fabBackground(...)` |  |
| 280-280 | private | `volatile ProgressManager coreProgressDialog(...)` |  |
| 281-281 | private | `volatile Future<?> coreTaskFuture(...)` |  |
| 282-282 | private | `volatile boolean coreLoadCancelled(...)` |  |
| 283-283 | private | `volatile ProgressManager progressDialog(...)` |  |
| 290-321 | protected | `void onCreate(...)` |  |
| 324-333 | protected | `void onThemeChanged(...)` |  |
| 336-338 | public | `void onCompanionSwitchRollback(...)` |  |
| 344-352 | public | `boolean isLightTheme(...)` | True when the applied theme is a light one. Resolved from the theme itself |
| 355-359 | public | `int onSurfaceColor(...)` |  |
| 362-366 | public | `int surfaceColor(...)` |  |
| 368-381 | package | `int themeColor(...)` |  |
| 384-388 | protected | `void onSaveInstanceState(...)` |  |
| 391-408 | protected | `void onDestroy(...)` |  |
| 411-432 | public | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 435-435 | package | `final DexEditorSession session(...)` |  |
| 436-436 | package | `final List<EditorTab> tabs(...)` |  |
| 437-437 | package | `final List<TreeNode> history(...)` |  |
| 438-438 | package | `final int selectedTab(...)` |  |
| 439-439 | package | `final int explorerTab(...)` |  |
| 440-440 | package | `final boolean editorVisible(...)` |  |
| 441-441 | package | `final boolean changed(...)` |  |
| 442-442 | package | `final boolean saved(...)` |  |
| 444-455 | package | ` ParkedDexState(...)` |  |
| 458-462 | package | `public void discard(...)` |  |
| 465-479 | private | `void retainViewState(...)` |  |
| 482-482 | package | `final List<EditorTab> tabs(...)` |  |
| 483-483 | package | `final List<TreeNode> history(...)` |  |
| 484-484 | package | `final List<SearchOrigin> searchOrigins(...)` |  |
| 485-485 | package | `int selectedTab(...)` |  |
| 486-486 | package | `int explorerTab(...)` |  |
| 487-487 | package | `boolean editorVisible(...)` |  |
| 488-488 | package | `boolean changed(...)` |  |
| 489-489 | package | `boolean saved(...)` |  |
| 490-490 | package | `boolean initialized(...)` |  |
| 495-540 | public | `void onBackPressed(...)` |  |
| 542-550 | private | `void promptDoublePressExit(...)` |  |
| 553-553 | private | `String optionsEffectCacheKey(...)` |  |
| 554-554 | private | `boolean optionsEffectCacheValue(...)` |  |
| 556-562 | private | `String optionsEffectKey(...)` |  |
| 570-619 | private | `void confirmExitIfOptionsEffective(...)` | Decides whether the exit prompt is needed while compilation options are active but no |
| 625-755 | private | `void initialize(...)` |  |
| 757-818 | private | `void initializeExplorerTabs(...)` |  |
| 820-866 | private | `void initializeLogic(...)` |  |
| 868-908 | public | `void loadStrings(...)` |  |
| 912-923 | private | `void finishCancelledStringsLoad(...)` | The token check prevents hiding a newer load dialog. */ |
| 925-964 | private | `void setupTabsTouchHelper(...)` |  |
| 970-989 | private | `void updateToolbar(...)` |  |
| 991-999 | public | `void setToolbarSubtitle(...)` |  |
| 1001-1004 | public | `void setToolbarTitle(...)` |  |
| 1006-1010 | public | `void toggleDrawer(...)` |  |
| 1013-1021 | public | `boolean onCreateOptionsMenu(...)` |  |
| 1029-1037 | private | `void tintMenuIcons(...)` | The editor menu icons are white resources; on a light toolbar they were |
| 1039-1049 | private | `void tintMenuItemAndSubmenu(...)` |  |
| 1052-1121 | public | `boolean onPrepareOptionsMenu(...)` |  |
| 1125-1292 | public | `boolean onOptionsItemSelected(...)` |  |
| 1295-1318 | public | `String getCurrentLineSmaliInstruction(...)` |  |
| 1320-1324 | public | `void syncCurrentTabReadOnly(...)` |  |
| 1326-1329 | public | `void closeCurrentTab(...)` |  |
| 1331-1397 | public | `void reloadCurrentTab(...)` |  |
| 1399-1407 | private | `String readClassSmaliFromTree(...)` |  |
| 1409-1421 | private | `String decompileClassToJava(...)` |  |
| 1423-1436 | private | `String decompileTabToJava(...)` |  |
| 1439-1475 | private | `void closeTabWithPrompt(...)` |  |
| 1477-1479 | private | `void clearPositionSaving(...)` |  |
| 1482-1520 | public | `void smali2java(...)` |  |
| 1523-1529 | private | `void toggleComment(...)` |  |
| 1532-1553 | private | `void showJumpToLineDialog(...)` |  |
| 1556-1595 | public | `void handleUndoRedo(...)` |  |
| 1597-1599 | public | `UnifiedEditorFragment getCurrentFragment(...)` |  |
| 1601-1608 | public | `UnifiedEditorFragment getFragmentAtIndex(...)` |  |
| 1610-1614 | private | `void showTreeView(...)` |  |
| 1616-1639 | public | `void refreshExplorerPage(...)` |  |
| 1642-1674 | public | `void locateClass(...)` |  |
| 1677-1716 | public | `void openClass(...)` |  |
| 1718-1752 | public | `void openClassInJava(...)` |  |
| 1754-1763 | public | `void openClassInSmali(...)` |  |
| 1765-1776 | private | `void openSmaliTab(...)` |  |
| 1779-1781 | public | `void openClassAtLine(...)` |  |
| 1783-1812 | public | `void openClassAtLine(...)` |  |
| 1815-1823 | public | `void openSearchResult(...)` |  |
| 1826-1834 | public | `void openSearchResultAtLine(...)` |  |
| 1837-1862 | private | `void captureSearchOrigin(...)` |  |
| 1865-1899 | private | `boolean restoreSearchOrigin(...)` |  |
| 1901-1908 | private | `int findTabIndex(...)` |  |
| 1910-1914 | private | `void retryPendingNavigation(...)` |  |
| 1917-1919 | public | `void addMethodJavaTab(...)` |  |
| 1922-1924 | public | `void addTab(...)` |  |
| 1927-1929 | public | `void addTab(...)` |  |
| 1932-1953 | private | `void addTab(...)` |  |
| 1956-1958 | public | `void showEditor(...)` |  |
| 1961-2010 | private | `void showEditorInternal(...)` |  |
| 2013-2050 | private | `void hideEditor(...)` |  |
| 2052-2054 | public | `EditorTab getTabForClassName(...)` |  |
| 2056-2061 | public | `EditorTab getTabForClassName(...)` |  |
| 2063-2084 | public | `void onContentModified(...)` |  |
| 2086-2091 | private | `void saveCurrentTab(...)` |  |
| 2096-2098 | private | `void showCompilationOptionsDialog(...)` |  |
| 2105-2118 | private | `void applyPersistedCompilationOptions(...)` | Restores the persisted compilation options (and starts the background compiler when the |
| 2121-2129 | package | `void resetSessionCompilationOptions(...)` |  |
| 2131-2140 | public | `void showSmaliNavigation(...)` |  |
| 2143-2159 | public | `void showSmaliNavigationForClass(...)` |  |
| 2161-2186 | public | `void goTo(...)` |  |
| 2188-2190 | public | `void showClassNotfound(...)` |  |
| 2192-2200 | private | `void openClassWithMethod(...)` |  |
| 2202-2217 | public | `void removeTabsForClass(...)` |  |
| 2219-2228 | private | `boolean isCompilationOptionsActive(...)` |  |
| 2230-2264 | private | `void showExitConfirmation(...)` |  |
| 2267-2285 | protected | `String getMinimizeTitle(...)` |  |
| 2287-2289 | public | `void minimizeThis(...)` |  |
| 2292-2292 | package | `final EditorTab tab(...)` |  |
| 2293-2293 | package | `final String code(...)` |  |
| 2294-2297 | package | ` TabSaveEntry(...)` |  |
| 2301-2303 | public | `void saveMultipleTabs(...)` |  |
| 2306-2311 | private | `boolean isBusinessDirtyTab(...)` |  |
| 2314-2320 | public | `List<EditorTab> businessDirtyTabs(...)` |  |
| 2322-2347 | private | `void saveMultipleTabsInternal(...)` |  |
| 2349-2387 | private | `void saveType0Sequentially(...)` |  |
| 2389-2451 | private | `void runLegacyTabSaves(...)` |  |
| 2453-2468 | private | `void applySavedTabsState(...)` |  |
| 2472-2555 | private | `void saveTab(...)` |  |
| 2562-2571 | private | `void observeSaveCompletion(...)` | Observes one session-owned save future: applies the completion rule on |
| 2574-2606 | private | `void finishSaveUi(...)` |  |
| 2608-2635 | private | `void exitActivity(...)` |  |
| 2637-2646 | private | `boolean isSelectionModeActive(...)` |  |
| 2649-2659 | private | `void cancelSelectionMode(...)` |  |
| 2661-2671 | private | `void deleteRecursive(...)` |  |
| 2674-2702 | private | `void showProcessingProgress(...)` |  |
| 2704-2713 | private | `void showMultipleFabs(...)` |  |
| 2716-2768 | private | `void initializeFab(...)` |  |
| 2770-2772 | public | `float getDip(...)` |  |
| 2774-2776 | private | `void showErrorDialog(...)` |  |
| 2778-2780 | private | `void closeTab(...)` |  |
| 2783-2797 | private | `void removeTab(...)` |  |
| 2799-2804 | private | `void removeTab(...)` |  |
| 2806-2818 | private | `void reduceDragSensitivity(...)` |  |
| 2820-2848 | private | `void setupDrawerToolbar(...)` |  |
| 2850-2852 | private | `void updateDrawerMenuState(...)` |  |
| 2856-2856 | package | `final String className(...)` |  |
| 2857-2857 | package | `final int type(...)` |  |
| 2858-2858 | package | `final int line(...)` |  |
| 2859-2859 | package | `final int column(...)` |  |
| 2861-2866 | package | ` SearchOrigin(...)` |  |
| 2870-2870 | package | `private static long idCounter(...)` |  |
| 2871-2871 | package | `public final long id(...)` |  |
| 2872-2872 | package | `public String className(...)` |  |
| 2873-2873 | package | `public String title(...)` |  |
| 2874-2874 | package | `public String subtitle(...)` |  |
| 2875-2875 | package | `public String content(...)` |  |
| 2876-2876 | package | `public String originalContent(...)` |  |
| 2877-2878 | package | `public final int type(...)` |  |
| 2879-2879 | package | `public boolean isReadOnly(...)` |  |
| 2880-2880 | package | `public String javaMethodName(...)` |  |
| 2883-2883 | package | `public int pendingLine(...)` |  |
| 2884-2884 | package | `public int pendingColumn(...)` |  |
| 2885-2885 | package | `public String pendingQuery(...)` |  |
| 2887-2897 | package | ` EditorTab(...)` |  |
| 2901-2901 | package | `FastScrollerRecyclerView rv(...)` |  |
| 2902-2902 | package | `private int position(...)` |  |
| 2903-2903 | package | `private RecyclerView.Adapter<?> currentAdapter(...)` |  |
| 2904-2904 | package | `private int lastStringsVersion(...)` |  |
| 2906-2912 | package | `public static ExplorerPageFragment newInstance(...)` |  |
| 2915-2918 | package | `public void onCreate(...)` |  |
| 2921-2938 | package | `public View onCreateView(...)` |  |
| 2941-2967 | package | `private void updateSubtitle(...)` |  |
| 2970-2986 | package | `public void locateNode(...)` |  |
| 2988-2995 | package | `private TreeNode findNodeRecursive(...)` |  |
| 2998-3203 | package | `public void updateUI(...)` |  |
| 3206-3208 | public | `void showStringEditDialog(...)` |  |
| 3211-3217 | package | `void showInvalidRegexError(...)` |  |
| 3219-3221 | public | `AlertDialog showStringFilterDialog(...)` |  |
| 3223-3274 | public | `void showStringReplaceAllDialog(...)` |  |
| 3276-3284 | public | `void applyStringChanges(...)` |  |
| 3287-3293 | public | `void updateTranslationCounter(...)` |  |
| 3296-3307 | public | `void searchStringInClasses(...)` |  |
| 3309-3318 | private | `void runUsageOnSearchTab(...)` |  |
| 3320-3329 | public | `void showSearchTab(...)` |  |
| 3332-3335 | public | `void revealSearchResultsTab(...)` |  |
| 3337-3344 | public | `void searchMethodUsages(...)` |  |
| 3346-3356 | public | `void traceMethodCallers(...)` |  |
| 3358-3429 | public | `void decompileMethodToJava(...)` |  |
| 3431-3438 | public | `void searchMethodOverrides(...)` |  |
| 3440-3447 | public | `void searchFieldUsages(...)` |  |
| 3449-3456 | public | `void searchClassUsages(...)` |  |
| 3458-3465 | public | `void searchSubclasses(...)` |  |
| 3468-3470 | package | `public ExplorerTabAdapter(...)` |  |
| 3474-3477 | package | `public Fragment createFragment(...)` |  |
| 3480-3482 | package | `public int getItemCount(...)` |  |
| 3485-3487 | package | `public long getItemId(...)` |  |
| 3490-3492 | package | `public boolean containsItem(...)` |  |
| 3496-3496 | package | `private final WeakReference<DexEditorActivity> activityRef(...)` |  |
| 3497-3499 | package | `private final Map<String, String> exactReplacements(...)` |  |
| 3500-3500 | package | `private final boolean matchCase(...)` |  |
| 3501-3501 | package | `private final Runnable onDone(...)` |  |
| 3502-3502 | package | `private final Handler mainHandler(...)` |  |
| 3503-3503 | package | `private ProgressManager progressDialog(...)` |  |
| 3504-3504 | package | `private volatile boolean isStopped(...)` |  |
| 3506-3514 | package | ` StringBatchTask(...)` |  |
| 3516-3658 | package | `void start(...)` |  |
| 3660-3669 | package | `private SmaliSearchText.ReplaceResult computeReplace(...)` |  |
| 3671-3685 | package | `private String applyRules(...)` |  |
| 3691-3769 | package | `public void run(...)` |  |
| 3771-3784 | package | `private void handleUiThreadError(...)` |  |
| 3786-3800 | package | `private void showErrorDialog(...)` |  |
| 3803-3803 | private | `static final String AGGREGATE_SAVE_KEY(...)` |  |
| 3806-3812 | protected | `void onResume(...)` |  |
| 3816-3834 | package | `public void onClick(...)` |  |
| 3837-3837 | private | `volatile ProgressManager imageProgressDialog(...)` |  |
| 3839-3912 | private | `void commitImages(...)` |  |
| 3914-3914 | private | `volatile CompletableFuture<SaveResult> observingAggregate(...)` |  |
| 3916-3939 | private | `void observeAggregate(...)` |  |
| 3941-4004 | private | `void finishAggregateUi(...)` |  |
| 4006-4015 | private | `TreeAdapter currentTreeAdapter(...)` |  |
| 4017-4031 | private | `void showBatchExportDialog(...)` |  |
| 4033-4045 | private | `void openExportFolderPicker(...)` |  |
| 4047-4099 | private | `void runBatchExport(...)` |  |
| 4104-4133 | package | `public void onClick(...)` |  |
| 4136-4199 | private | `void deleteTreeTargetsWithUndo(...)` |  |
| 4201-4221 | private | `List<EditorTab> snapshotTabsForDeletion(...)` |  |
| 4223-4229 | private | `void showDeleteUndoSnackbar(...)` |  |
| 4231-4260 | private | `void undoClassDeletion(...)` |  |
| 4262-4351 | public | `void showAddClassDialog(...)` |  |
| 4353-4355 | private | `void createAndSaveNewClass(...)` |  |
| 4357-4424 | private | `void createAndSaveNewClass(...)` |  |
| 4427-4429 | public | `void showRenameDialog(...)` |  |
| 4431-4717 | package | `void executeRename(...)` |  |
| 4719-4737 | private | `void processRenameCandidate(...)` |  |
| 4740-4740 | package | `final File file(...)` |  |
| 4741-4746 | package | `final String relativePath(...)` |  |
| 4749-4789 | private | `void collectImportFiles(...)` |  |
| 4791-4893 | private | `void importSmaliFiles(...)` |  |
| 4896-4898 | package | `public TabAdapter(...)` |  |
| 4902-4908 | package | `public Fragment createFragment(...)` |  |
| 4911-4913 | package | `public int getItemCount(...)` |  |
| 4916-4918 | package | `public long getItemId(...)` |  |
| 4921-4926 | package | `public boolean containsItem(...)` |  |
| 4929-4931 | private | `void updateDrawerHomeState(...)` |  |
| 4934-4934 | package | `private int swipedPosition(...)` |  |
| 4938-4941 | package | `public ViewHolder onCreateViewHolder(...)` |  |
| 4945-5055 | package | `public void onBindViewHolder(...)` |  |
| 5057-5064 | package | `public void closeOtherTabs(...)` |  |
| 5066-5071 | package | `public void closeAllTabs(...)` |  |
| 5073-5080 | package | `public void closeUnmodifiedTabs(...)` |  |
| 5082-5087 | package | `public void closeTabsAbove(...)` |  |
| 5089-5094 | package | `public void closeTabsBelow(...)` |  |
| 5097-5099 | package | `public int getItemCount(...)` |  |
| 5102-5102 | package | `final TextView title(...)` |  |
| 5103-5103 | package | `final TextView path(...)` |  |
| 5104-5104 | package | `final ImageView icon(...)` |  |
| 5105-5105 | package | `final View mainView(...)` |  |
| 5106-5106 | package | `final View menuView(...)` |  |
| 5107-5107 | package | `final ImageView menuClose(...)` |  |
| 5108-5108 | package | `final ImageView menuLocate(...)` |  |
| 5110-5119 | package | `public ViewHolder(...)` |  |
| 5123-5149 | private | `void resolveResourceIdsInCurrentSmali(...)` |  |
| 5151-5196 | private | `void applyResourceResolutionFromFile(...)` |  |
