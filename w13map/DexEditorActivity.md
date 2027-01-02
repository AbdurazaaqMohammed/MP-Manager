# DexEditorActivity — 4877L  (sha 5b49d9424c21)

来源: `mp-ui/src/main/java/io/github/abdu/ui/editor/dex/activity/DexEditorActivity.java` · 成员 288 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 201-201 | package | `final long DOUBLE_PRESS_INTERVAL(...)` |  |
| 202-202 | package | `DexEditorSession session(...)` |  |
| 204-206 | public | `EditorSession obtainEditorSession(...)` |  |
| 207-207 | package | `EditorViewState retainedView(...)` |  |
| 208-208 | public | `volatile DexTreePort classTree(...)` |  |
| 209-209 | public | `boolean isChanged(...)` |  |
| 210-210 | public | `boolean isSaved(...)` |  |
| 211-211 | public | `final List<EditorTab> tabs(...)` |  |
| 213-213 | public | `SmaliMethodFieldListFragment smaliMethodsFieldsStringsFragment(...)` |  |
| 214-214 | public | `Parcelable methodRecyclerViewState(...)` |  |
| 215-215 | public | `Parcelable stringsRecyclerViewState(...)` |  |
| 216-216 | public | `boolean wasStringsVisible(...)` |  |
| 217-217 | public | `String lastSmaliFilePath(...)` |  |
| 218-218 | package | `int currentTabIndex(...)` |  |
| 219-219 | package | `List<TreeNode> historyNodes(...)` |  |
| 220-220 | package | `List<String> stringList(...)` |  |
| 221-221 | package | `int stringsVersion(...)` |  |
| 223-223 | public | `boolean translationCounterShown(...)` |  |
| 226-226 | package | `int openTabRequested(...)` | async class-tree load must not override it with the Explorer tab. */ |
| 229-229 | package | `volatile boolean stringsLoading(...)` | tab entry does not spawn a second loader / loading dialog. */ |
| 232-232 | package | `volatile Object stringsLoadToken(...)` | A cancelled worker clears the loading state only for its own token. */ |
| 234-234 | public | `String projectSubtitle(...)` |  |
| 235-235 | package | `Stack<Integer> tabNavigationHistory(...)` |  |
| 236-236 | package | `List<DexTabNavigationController.SearchOrigin> searchOrigins(...)` |  |
| 237-237 | package | `boolean preserveSearchOrigins(...)` |  |
| 238-238 | package | `boolean suppressTabHistoryPush(...)` |  |
| 239-239 | package | `CompilationOptions sessionOptions(...)` |  |
| 240-240 | package | `List<TreeNode> treeRoots(...)` |  |
| 241-241 | package | `List<TreeNode> modifiedNodes(...)` |  |
| 243-243 | public | `int dexVersion(...)` |  |
| 244-244 | public | `final List<TreeNode> searchNodes(...)` |  |
| 245-245 | public | `String pendingSearchPath(...)` |  |
| 246-246 | public | `String pendingStringSearchQuery(...)` |  |
| 247-247 | public | `Runnable pendingUsageSearch(...)` |  |
| 248-248 | public | `DexTabsAdapter tabsAdapter(...)` |  |
| 249-249 | package | `boolean needsModifiedTreeRebuild(...)` |  |
| 250-250 | package | `boolean needsExplorerRefresh(...)` |  |
| 251-251 | package | `long lastBackPressTime(...)` |  |
| 252-252 | package | `UiStorePort.Store dexPref(...)` |  |
| 253-253 | package | `Menu optionsMenu(...)` |  |
| 254-254 | package | `boolean isJavaMode(...)` |  |
| 256-256 | package | `DrawerLayout drawerLayout(...)` |  |
| 257-257 | package | `Toolbar toolbar(...)` |  |
| 258-258 | package | `Toolbar drawerToolbar(...)` |  |
| 259-259 | package | `View drawerDexHome(...)` |  |
| 260-260 | package | `View drawerArscSwitch(...)` |  |
| 261-261 | package | `ImageView drawerDexHomeIcon(...)` |  |
| 262-262 | package | `ImageView drawerArscSwitchIcon(...)` |  |
| 263-263 | package | `TextView drawerDexHomeTitle(...)` |  |
| 264-264 | package | `TextView drawerArscSwitchTitle(...)` |  |
| 265-265 | package | `ApkEditorSwitchTargets.Target arscSwitchTarget(...)` |  |
| 266-266 | package | `ActionBarDrawerToggle drawerToggle(...)` |  |
| 267-267 | package | `ToolbarTitlePopup titlePopup(...)` |  |
| 268-268 | package | `ViewPager2 viewPager(...)` |  |
| 269-269 | package | `TabAdapter tabAdapter(...)` |  |
| 270-270 | package | `FastScrollerRecyclerView tabsRecyclerView(...)` |  |
| 271-271 | package | `View classListContainer(...)` |  |
| 272-272 | package | `ViewPager2 explorerViewPager(...)` |  |
| 273-273 | package | `FloatingActionButton fabDelete(...)` |  |
| 274-274 | package | `LinearLayout fabBackground(...)` |  |
| 275-275 | package | `volatile ProgressManager coreProgressDialog(...)` |  |
| 276-276 | package | `volatile Future<?> coreTaskFuture(...)` |  |
| 277-277 | package | `volatile boolean coreLoadCancelled(...)` |  |
| 278-278 | package | `volatile ProgressManager progressDialog(...)` |  |
| 285-316 | protected | `void onCreate(...)` |  |
| 319-329 | protected | `void onThemeChanged(...)` |  |
| 332-334 | public | `void onCompanionSwitchRollback(...)` |  |
| 340-348 | public | `boolean isLightTheme(...)` | True when the applied theme is a light one. Resolved from the theme itself |
| 351-355 | public | `int onSurfaceColor(...)` |  |
| 358-362 | public | `int surfaceColor(...)` |  |
| 364-377 | package | `int themeColor(...)` |  |
| 380-384 | protected | `void onSaveInstanceState(...)` |  |
| 387-404 | protected | `void onDestroy(...)` |  |
| 406-406 | package | `void superOnDestroy(...)` |  |
| 408-408 | package | `boolean discardStateOnDestroy(...)` |  |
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
| 465-479 | package | `void retainViewState(...)` |  |
| 482-482 | package | `final List<EditorTab> tabs(...)` |  |
| 483-483 | package | `final List<TreeNode> history(...)` |  |
| 484-484 | package | `final List<DexTabNavigationController.SearchOrigin> searchOrigins(...)` |  |
| 485-485 | package | `int selectedTab(...)` |  |
| 486-486 | package | `int explorerTab(...)` |  |
| 487-487 | package | `boolean editorVisible(...)` |  |
| 488-488 | package | `boolean changed(...)` |  |
| 489-489 | package | `boolean saved(...)` |  |
| 490-490 | package | `boolean initialized(...)` |  |
| 495-540 | public | `void onBackPressed(...)` |  |
| 542-550 | package | `void promptDoublePressExit(...)` |  |
| 553-553 | package | `String optionsEffectCacheKey(...)` |  |
| 554-554 | package | `boolean optionsEffectCacheValue(...)` |  |
| 556-562 | private | `String optionsEffectKey(...)` |  |
| 570-619 | package | `void confirmExitIfOptionsEffective(...)` | Decides whether the exit prompt is needed while compilation options are active but no |
| 626-757 | package | `void initialize(...)` |  |
| 759-819 | package | `void initializeExplorerTabs(...)` |  |
| 821-867 | package | `void initializeLogic(...)` |  |
| 869-909 | public | `void loadStrings(...)` |  |
| 913-924 | package | `void finishCancelledStringsLoad(...)` | The token check prevents hiding a newer load dialog. */ |
| 926-965 | package | `void setupTabsTouchHelper(...)` |  |
| 971-973 | package | `void updateToolbar(...)` |  |
| 975-983 | public | `void setToolbarSubtitle(...)` |  |
| 985-988 | public | `void setToolbarTitle(...)` |  |
| 990-994 | public | `void toggleDrawer(...)` |  |
| 997-1009 | public | `boolean onCreateOptionsMenu(...)` |  |
| 1012-1018 | public | `boolean onMenuOpened(...)` |  |
| 1026-1034 | private | `void tintMenuIcons(...)` | The editor menu icons are white resources; on a light toolbar they were |
| 1036-1046 | private | `void tintMenuItemAndSubmenu(...)` |  |
| 1049-1124 | public | `boolean onPrepareOptionsMenu(...)` |  |
| 1127-1127 | public | `boolean superOnOptionsItemSelected(...)` |  |
| 1128-1128 | public | `boolean superOnPrepareOptionsMenu(...)` |  |
| 1129-1129 | package | `void saveAndExitClicked(...)` |  |
| 1132-1302 | public | `boolean onOptionsItemSelected(...)` |  |
| 1305-1328 | public | `String getCurrentLineSmaliInstruction(...)` |  |
| 1330-1334 | public | `void syncCurrentTabReadOnly(...)` |  |
| 1336-1339 | public | `void closeCurrentTab(...)` |  |
| 1341-1407 | public | `void reloadCurrentTab(...)` |  |
| 1409-1417 | package | `String readClassSmaliFromTree(...)` |  |
| 1419-1431 | package | `String decompileClassToJava(...)` |  |
| 1433-1446 | package | `String decompileTabToJava(...)` |  |
| 1449-1485 | package | `void closeTabWithPrompt(...)` |  |
| 1487-1489 | private | `void clearPositionSaving(...)` |  |
| 1492-1530 | public | `void smali2java(...)` |  |
| 1532-1534 | private | `void exportCurrentTabAsJava(...)` |  |
| 1536-1546 | private | `void exportCurrentTab(...)` |  |
| 1549-1555 | package | `void toggleComment(...)` |  |
| 1558-1598 | package | `void showJumpToLineDialog(...)` |  |
| 1601-1640 | public | `void handleUndoRedo(...)` |  |
| 1642-1644 | public | `UnifiedEditorFragment getCurrentFragment(...)` |  |
| 1646-1653 | public | `UnifiedEditorFragment getFragmentAtIndex(...)` |  |
| 1655-1659 | package | `void showTreeView(...)` |  |
| 1661-1684 | public | `void refreshExplorerPage(...)` |  |
| 1687-1719 | public | `void locateClass(...)` |  |
| 1722-1766 | public | `void openClass(...)` |  |
| 1768-1802 | public | `void openClassInJava(...)` |  |
| 1804-1821 | public | `void openClassInSmali(...)` |  |
| 1824-1826 | public | `void openClassAtLine(...)` |  |
| 1828-1857 | public | `void openClassAtLine(...)` |  |
| 1860-1868 | public | `void openSearchResult(...)` |  |
| 1871-1879 | public | `void openSearchResultAtLine(...)` |  |
| 1882-1907 | package | `void captureSearchOrigin(...)` |  |
| 1910-1944 | package | `boolean restoreSearchOrigin(...)` |  |
| 1946-1953 | package | `int findTabIndex(...)` |  |
| 1955-1959 | private | `void retryPendingNavigation(...)` |  |
| 1962-1964 | public | `void addMethodJavaTab(...)` |  |
| 1967-1969 | public | `void addTab(...)` |  |
| 1972-1974 | public | `void addTab(...)` |  |
| 1977-1998 | private | `void addTab(...)` |  |
| 2001-2003 | public | `void showEditor(...)` |  |
| 2006-2055 | private | `void showEditorInternal(...)` |  |
| 2058-2095 | package | `void hideEditor(...)` |  |
| 2097-2099 | public | `EditorTab getTabForClassName(...)` |  |
| 2101-2106 | public | `EditorTab getTabForClassName(...)` |  |
| 2108-2129 | public | `void onContentModified(...)` |  |
| 2131-2136 | package | `void saveCurrentTab(...)` |  |
| 2141-2259 | package | `void showCompilationOptionsDialog(...)` |  |
| 2266-2279 | package | `void applyPersistedCompilationOptions(...)` | Restores the persisted compilation options (and starts the background compiler when the |
| 2282-2290 | package | `void resetSessionCompilationOptions(...)` |  |
| 2292-2301 | public | `void showSmaliNavigation(...)` |  |
| 2304-2320 | public | `void showSmaliNavigationForClass(...)` |  |
| 2322-2347 | public | `void goTo(...)` |  |
| 2349-2351 | public | `void showClassNotfound(...)` |  |
| 2353-2361 | private | `void openClassWithMethod(...)` |  |
| 2363-2378 | public | `void removeTabsForClass(...)` |  |
| 2380-2389 | package | `boolean isCompilationOptionsActive(...)` |  |
| 2391-2425 | package | `void showExitConfirmation(...)` |  |
| 2428-2446 | protected | `String getMinimizeTitle(...)` |  |
| 2448-2450 | public | `void minimizeThis(...)` |  |
| 2453-2453 | package | `final EditorTab tab(...)` |  |
| 2454-2454 | package | `final String code(...)` |  |
| 2455-2458 | package | ` TabSaveEntry(...)` |  |
| 2462-2464 | public | `void saveMultipleTabs(...)` |  |
| 2467-2472 | package | `boolean isBusinessDirtyTab(...)` |  |
| 2475-2481 | public | `List<EditorTab> businessDirtyTabs(...)` |  |
| 2483-2508 | package | `void saveMultipleTabsInternal(...)` |  |
| 2510-2548 | private | `void saveType0Sequentially(...)` |  |
| 2550-2612 | private | `void runLegacyTabSaves(...)` |  |
| 2614-2629 | private | `void applySavedTabsState(...)` |  |
| 2633-2716 | package | `void saveTab(...)` |  |
| 2723-2732 | private | `void observeSaveCompletion(...)` | Observes one session-owned save future: applies the completion rule on |
| 2735-2767 | private | `void finishSaveUi(...)` |  |
| 2769-2796 | package | `void exitActivity(...)` |  |
| 2798-2807 | package | `boolean isSelectionModeActive(...)` |  |
| 2810-2820 | package | `void cancelSelectionMode(...)` |  |
| 2824-2852 | package | `void showProcessingProgress(...)` |  |
| 2854-2863 | package | `void showMultipleFabs(...)` |  |
| 2866-2918 | package | `void initializeFab(...)` |  |
| 2920-2922 | public | `float getDip(...)` |  |
| 2924-2926 | package | `void showErrorDialog(...)` |  |
| 2928-2930 | package | `void closeTab(...)` |  |
| 2933-2947 | package | `void removeTab(...)` |  |
| 2949-2954 | package | `void removeTab(...)` |  |
| 2956-2968 | private | `void reduceDragSensitivity(...)` |  |
| 2970-2998 | private | `void setupDrawerToolbar(...)` |  |
| 3000-3002 | package | `void updateDrawerMenuState(...)` |  |
| 3005-3005 | package | `private static long idCounter(...)` |  |
| 3006-3006 | package | `public final long id(...)` |  |
| 3007-3007 | package | `public String className(...)` |  |
| 3008-3008 | package | `public String title(...)` |  |
| 3009-3009 | package | `public String subtitle(...)` |  |
| 3010-3010 | package | `public String content(...)` |  |
| 3011-3011 | package | `public String originalContent(...)` |  |
| 3012-3013 | package | `public final int type(...)` |  |
| 3014-3014 | package | `public boolean isReadOnly(...)` |  |
| 3015-3015 | package | `public String javaMethodName(...)` |  |
| 3018-3018 | package | `public int pendingLine(...)` |  |
| 3019-3019 | package | `public int pendingColumn(...)` |  |
| 3020-3020 | package | `public String pendingQuery(...)` |  |
| 3022-3032 | package | ` EditorTab(...)` |  |
| 3035-3077 | public | `void showStringEditDialog(...)` |  |
| 3080-3086 | package | `void showInvalidRegexError(...)` |  |
| 3088-3090 | public | `AlertDialog showStringFilterDialog(...)` |  |
| 3092-3143 | public | `void showStringReplaceAllDialog(...)` |  |
| 3145-3153 | public | `void applyStringChanges(...)` |  |
| 3156-3162 | public | `void updateTranslationCounter(...)` |  |
| 3165-3176 | public | `void searchStringInClasses(...)` |  |
| 3178-3187 | private | `void runUsageOnSearchTab(...)` |  |
| 3189-3198 | public | `void showSearchTab(...)` |  |
| 3201-3204 | public | `void revealSearchResultsTab(...)` |  |
| 3206-3213 | public | `void searchMethodUsages(...)` |  |
| 3215-3225 | public | `void traceMethodCallers(...)` |  |
| 3227-3298 | public | `void decompileMethodToJava(...)` |  |
| 3300-3307 | public | `void searchMethodOverrides(...)` |  |
| 3309-3316 | public | `void searchFieldUsages(...)` |  |
| 3318-3325 | public | `void searchClassUsages(...)` |  |
| 3327-3334 | public | `void searchSubclasses(...)` |  |
| 3337-3339 | package | `public ExplorerTabAdapter(...)` |  |
| 3343-3346 | package | `public Fragment createFragment(...)` |  |
| 3349-3351 | package | `public int getItemCount(...)` |  |
| 3354-3356 | package | `public long getItemId(...)` |  |
| 3359-3361 | package | `public boolean containsItem(...)` |  |
| 3365-3365 | package | `private final WeakReference<DexEditorActivity> activityRef(...)` |  |
| 3366-3368 | package | `private final Map<String, String> exactReplacements(...)` |  |
| 3369-3369 | package | `private final boolean matchCase(...)` |  |
| 3370-3370 | package | `private final Runnable onDone(...)` |  |
| 3371-3371 | package | `private final Handler mainHandler(...)` |  |
| 3372-3372 | package | `private ProgressManager progressDialog(...)` |  |
| 3373-3373 | package | `private volatile boolean isStopped(...)` |  |
| 3375-3383 | package | ` StringBatchTask(...)` |  |
| 3385-3527 | package | `void start(...)` |  |
| 3529-3538 | package | `private SmaliSearchText.ReplaceResult computeReplace(...)` |  |
| 3540-3554 | package | `private String applyRules(...)` |  |
| 3560-3638 | package | `public void run(...)` |  |
| 3640-3653 | package | `private void handleUiThreadError(...)` |  |
| 3655-3669 | package | `private void showErrorDialog(...)` |  |
| 3672-3672 | package | `final String AGGREGATE_SAVE_KEY(...)` |  |
| 3675-3681 | protected | `void onResume(...)` |  |
| 3685-3703 | package | `public void onClick(...)` |  |
| 3706-3706 | package | `volatile ProgressManager imageProgressDialog(...)` |  |
| 3708-3781 | private | `void commitImages(...)` |  |
| 3783-3783 | package | `volatile CompletableFuture<SaveResult> observingAggregate(...)` |  |
| 3785-3808 | private | `void observeAggregate(...)` |  |
| 3810-3873 | private | `void finishAggregateUi(...)` |  |
| 3875-3884 | package | `TreeAdapter currentTreeAdapter(...)` |  |
| 3886-3900 | package | `void showBatchExportDialog(...)` |  |
| 3902-3914 | private | `void openExportFolderPicker(...)` |  |
| 3916-3968 | private | `void runBatchExport(...)` |  |
| 3973-4002 | package | `public void onClick(...)` |  |
| 4005-4068 | package | `void deleteTreeTargetsWithUndo(...)` |  |
| 4070-4090 | private | `List<EditorTab> snapshotTabsForDeletion(...)` |  |
| 4092-4098 | private | `void showDeleteUndoSnackbar(...)` |  |
| 4100-4129 | private | `void undoClassDeletion(...)` |  |
| 4131-4220 | public | `void showAddClassDialog(...)` |  |
| 4222-4224 | private | `void createAndSaveNewClass(...)` |  |
| 4226-4293 | private | `void createAndSaveNewClass(...)` |  |
| 4296-4298 | public | `void showRenameDialog(...)` |  |
| 4300-4586 | package | `void executeRename(...)` |  |
| 4588-4606 | package | `void processRenameCandidate(...)` |  |
| 4609-4609 | package | `final File file(...)` |  |
| 4610-4615 | package | `final String relativePath(...)` |  |
| 4618-4662 | private | `void collectImportFiles(...)` |  |
| 4664-4766 | package | `void importSmaliFiles(...)` |  |
| 4768-4770 | package | `void updateDrawerHomeState(...)` |  |
| 4772-4798 | package | `void resolveResourceIdsInCurrentSmali(...)` |  |
| 4800-4847 | private | `void applyResourceResolutionFromFile(...)` |  |
| 4849-4851 | private | `static void collectExpandedPaths(...)` |  |
| 4853-4858 | private | `static Set<String> remapExpandedPaths(...)` |  |
| 4860-4862 | private | `static void addAncestorPaths(...)` |  |
| 4864-4866 | private | `static void restoreExpandedPaths(...)` |  |
| 4869-4876 | private | `static String readTextQuiet(...)` |  |
