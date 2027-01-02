# DexEditorActivity — 5213L  (sha acd36c16d020)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexEditorActivity.java` · 成员 300 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 220-220 | package | `final long DOUBLE_PRESS_INTERVAL(...)` |  |
| 221-221 | package | `DexEditorSession session(...)` |  |
| 223-225 | public | `EditorSession obtainEditorSession(...)` |  |
| 226-226 | package | `EditorViewState retainedView(...)` |  |
| 227-227 | public | `volatile DexTreePort classTree(...)` |  |
| 228-228 | public | `boolean isChanged(...)` |  |
| 229-229 | public | `boolean isSaved(...)` |  |
| 230-230 | public | `final List<EditorTab> tabs(...)` |  |
| 232-232 | public | `SmaliMethodFieldListFragment smaliMethodsFieldsStringsFragment(...)` |  |
| 233-233 | public | `Parcelable methodRecyclerViewState(...)` |  |
| 234-234 | public | `Parcelable stringsRecyclerViewState(...)` |  |
| 235-235 | public | `boolean wasStringsVisible(...)` |  |
| 236-236 | public | `String lastSmaliFilePath(...)` |  |
| 237-237 | package | `int currentTabIndex(...)` |  |
| 238-238 | package | `List<TreeNode> historyNodes(...)` |  |
| 239-239 | package | `List<String> stringList(...)` |  |
| 240-240 | package | `int stringsVersion(...)` |  |
| 242-242 | public | `boolean translationCounterShown(...)` |  |
| 245-245 | package | `int openTabRequested(...)` | async class-tree load must not override it with the Explorer tab. */ |
| 248-248 | package | `volatile boolean stringsLoading(...)` | tab entry does not spawn a second loader / loading dialog. */ |
| 251-251 | package | `volatile Object stringsLoadToken(...)` | A cancelled worker clears the loading state only for its own token. */ |
| 253-253 | public | `String projectSubtitle(...)` |  |
| 254-254 | package | `Stack<Integer> tabNavigationHistory(...)` |  |
| 255-255 | package | `List<DexTabNavigationController.SearchOrigin> searchOrigins(...)` |  |
| 256-256 | package | `boolean preserveSearchOrigins(...)` |  |
| 257-257 | package | `boolean suppressTabHistoryPush(...)` |  |
| 258-258 | package | `CompilationOptions sessionOptions(...)` |  |
| 259-259 | package | `List<TreeNode> treeRoots(...)` |  |
| 260-260 | package | `List<TreeNode> modifiedNodes(...)` |  |
| 262-262 | public | `int dexVersion(...)` |  |
| 263-263 | public | `final List<TreeNode> searchNodes(...)` |  |
| 264-264 | public | `String pendingSearchPath(...)` |  |
| 265-265 | public | `String pendingStringSearchQuery(...)` |  |
| 266-266 | public | `Runnable pendingUsageSearch(...)` |  |
| 267-267 | public | `DexTabsAdapter tabsAdapter(...)` |  |
| 268-268 | package | `boolean needsModifiedTreeRebuild(...)` |  |
| 269-269 | package | `boolean needsExplorerRefresh(...)` |  |
| 270-270 | package | `long lastBackPressTime(...)` |  |
| 271-271 | package | `UiStorePort.Store dexPref(...)` |  |
| 272-272 | package | `Menu optionsMenu(...)` |  |
| 273-273 | package | `boolean isJavaMode(...)` |  |
| 275-275 | package | `DrawerLayout drawerLayout(...)` |  |
| 276-276 | package | `Toolbar toolbar(...)` |  |
| 277-277 | package | `Toolbar drawerToolbar(...)` |  |
| 278-278 | package | `View drawerDexHome(...)` |  |
| 279-279 | package | `View drawerArscSwitch(...)` |  |
| 280-280 | package | `ImageView drawerDexHomeIcon(...)` |  |
| 281-281 | package | `ImageView drawerArscSwitchIcon(...)` |  |
| 282-282 | package | `TextView drawerDexHomeTitle(...)` |  |
| 283-283 | package | `TextView drawerArscSwitchTitle(...)` |  |
| 284-284 | package | `ApkEditorSwitchTargets.Target arscSwitchTarget(...)` |  |
| 285-285 | package | `ActionBarDrawerToggle drawerToggle(...)` |  |
| 286-286 | package | `ToolbarTitlePopup titlePopup(...)` |  |
| 287-287 | package | `ViewPager2 viewPager(...)` |  |
| 288-288 | package | `TabAdapter tabAdapter(...)` |  |
| 289-289 | package | `FastScrollerRecyclerView tabsRecyclerView(...)` |  |
| 290-290 | package | `View classListContainer(...)` |  |
| 291-291 | package | `ViewPager2 explorerViewPager(...)` |  |
| 292-292 | package | `FloatingActionButton fabDelete(...)` |  |
| 293-293 | package | `LinearLayout fabBackground(...)` |  |
| 294-294 | package | `volatile ProgressManager coreProgressDialog(...)` |  |
| 295-295 | package | `volatile Future<?> coreTaskFuture(...)` |  |
| 296-296 | package | `volatile boolean coreLoadCancelled(...)` |  |
| 297-297 | package | `volatile ProgressManager progressDialog(...)` |  |
| 304-335 | protected | `void onCreate(...)` |  |
| 338-348 | protected | `void onThemeChanged(...)` |  |
| 351-353 | public | `void onCompanionSwitchRollback(...)` |  |
| 359-367 | public | `boolean isLightTheme(...)` | True when the applied theme is a light one. Resolved from the theme itself |
| 370-374 | public | `int onSurfaceColor(...)` |  |
| 377-381 | public | `int surfaceColor(...)` |  |
| 383-396 | package | `int themeColor(...)` |  |
| 399-403 | protected | `void onSaveInstanceState(...)` |  |
| 406-423 | protected | `void onDestroy(...)` |  |
| 425-425 | package | `void superOnDestroy(...)` |  |
| 427-427 | package | `boolean discardStateOnDestroy(...)` |  |
| 430-451 | public | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 454-454 | package | `final DexEditorSession session(...)` |  |
| 455-455 | package | `final List<EditorTab> tabs(...)` |  |
| 456-456 | package | `final List<TreeNode> history(...)` |  |
| 457-457 | package | `final int selectedTab(...)` |  |
| 458-458 | package | `final int explorerTab(...)` |  |
| 459-459 | package | `final boolean editorVisible(...)` |  |
| 460-460 | package | `final boolean changed(...)` |  |
| 461-461 | package | `final boolean saved(...)` |  |
| 463-474 | package | ` ParkedDexState(...)` |  |
| 477-481 | package | `public void discard(...)` |  |
| 484-498 | package | `void retainViewState(...)` |  |
| 501-501 | package | `final List<EditorTab> tabs(...)` |  |
| 502-502 | package | `final List<TreeNode> history(...)` |  |
| 503-503 | package | `final List<DexTabNavigationController.SearchOrigin> searchOrigins(...)` |  |
| 504-504 | package | `int selectedTab(...)` |  |
| 505-505 | package | `int explorerTab(...)` |  |
| 506-506 | package | `boolean editorVisible(...)` |  |
| 507-507 | package | `boolean changed(...)` |  |
| 508-508 | package | `boolean saved(...)` |  |
| 509-509 | package | `boolean initialized(...)` |  |
| 514-559 | public | `void onBackPressed(...)` |  |
| 561-569 | package | `void promptDoublePressExit(...)` |  |
| 572-572 | package | `String optionsEffectCacheKey(...)` |  |
| 573-573 | package | `boolean optionsEffectCacheValue(...)` |  |
| 575-581 | private | `String optionsEffectKey(...)` |  |
| 589-638 | package | `void confirmExitIfOptionsEffective(...)` | Decides whether the exit prompt is needed while compilation options are active but no |
| 645-776 | package | `void initialize(...)` |  |
| 778-838 | package | `void initializeExplorerTabs(...)` |  |
| 840-886 | package | `void initializeLogic(...)` |  |
| 888-928 | public | `void loadStrings(...)` |  |
| 932-943 | package | `void finishCancelledStringsLoad(...)` | The token check prevents hiding a newer load dialog. */ |
| 945-984 | package | `void setupTabsTouchHelper(...)` |  |
| 990-992 | package | `void updateToolbar(...)` |  |
| 994-1002 | public | `void setToolbarSubtitle(...)` |  |
| 1004-1007 | public | `void setToolbarTitle(...)` |  |
| 1009-1013 | public | `void toggleDrawer(...)` |  |
| 1016-1028 | public | `boolean onCreateOptionsMenu(...)` |  |
| 1031-1037 | public | `boolean onMenuOpened(...)` |  |
| 1045-1053 | private | `void tintMenuIcons(...)` | The editor menu icons are white resources; on a light toolbar they were |
| 1055-1065 | private | `void tintMenuItemAndSubmenu(...)` |  |
| 1068-1143 | public | `boolean onPrepareOptionsMenu(...)` |  |
| 1146-1146 | public | `boolean superOnOptionsItemSelected(...)` |  |
| 1147-1147 | public | `boolean superOnPrepareOptionsMenu(...)` |  |
| 1148-1148 | package | `void saveAndExitClicked(...)` |  |
| 1151-1321 | public | `boolean onOptionsItemSelected(...)` |  |
| 1324-1347 | public | `String getCurrentLineSmaliInstruction(...)` |  |
| 1349-1353 | public | `void syncCurrentTabReadOnly(...)` |  |
| 1355-1358 | public | `void closeCurrentTab(...)` |  |
| 1360-1426 | public | `void reloadCurrentTab(...)` |  |
| 1428-1436 | package | `String readClassSmaliFromTree(...)` |  |
| 1438-1450 | package | `String decompileClassToJava(...)` |  |
| 1452-1465 | package | `String decompileTabToJava(...)` |  |
| 1468-1504 | package | `void closeTabWithPrompt(...)` |  |
| 1506-1508 | private | `void clearPositionSaving(...)` |  |
| 1511-1549 | public | `void smali2java(...)` |  |
| 1551-1553 | private | `void exportCurrentTabAsJava(...)` |  |
| 1555-1565 | private | `void exportCurrentTab(...)` |  |
| 1568-1574 | package | `void toggleComment(...)` |  |
| 1577-1617 | package | `void showJumpToLineDialog(...)` |  |
| 1620-1659 | public | `void handleUndoRedo(...)` |  |
| 1661-1663 | public | `UnifiedEditorFragment getCurrentFragment(...)` |  |
| 1665-1672 | public | `UnifiedEditorFragment getFragmentAtIndex(...)` |  |
| 1674-1678 | package | `void showTreeView(...)` |  |
| 1680-1703 | public | `void refreshExplorerPage(...)` |  |
| 1706-1738 | public | `void locateClass(...)` |  |
| 1741-1785 | public | `void openClass(...)` |  |
| 1787-1821 | public | `void openClassInJava(...)` |  |
| 1823-1840 | public | `void openClassInSmali(...)` |  |
| 1843-1845 | public | `void openClassAtLine(...)` |  |
| 1847-1876 | public | `void openClassAtLine(...)` |  |
| 1879-1887 | public | `void openSearchResult(...)` |  |
| 1890-1898 | public | `void openSearchResultAtLine(...)` |  |
| 1901-1926 | package | `void captureSearchOrigin(...)` |  |
| 1929-1963 | package | `boolean restoreSearchOrigin(...)` |  |
| 1965-1972 | package | `int findTabIndex(...)` |  |
| 1974-1978 | private | `void retryPendingNavigation(...)` |  |
| 1981-1983 | public | `void addMethodJavaTab(...)` |  |
| 1986-1988 | public | `void addTab(...)` |  |
| 1991-1993 | public | `void addTab(...)` |  |
| 1996-2017 | private | `void addTab(...)` |  |
| 2020-2022 | public | `void showEditor(...)` |  |
| 2025-2074 | private | `void showEditorInternal(...)` |  |
| 2077-2114 | package | `void hideEditor(...)` |  |
| 2116-2118 | public | `EditorTab getTabForClassName(...)` |  |
| 2120-2125 | public | `EditorTab getTabForClassName(...)` |  |
| 2127-2148 | public | `void onContentModified(...)` |  |
| 2150-2155 | package | `void saveCurrentTab(...)` |  |
| 2160-2278 | package | `void showCompilationOptionsDialog(...)` |  |
| 2285-2298 | package | `void applyPersistedCompilationOptions(...)` | Restores the persisted compilation options (and starts the background compiler when the |
| 2301-2309 | package | `void resetSessionCompilationOptions(...)` |  |
| 2311-2320 | public | `void showSmaliNavigation(...)` |  |
| 2323-2339 | public | `void showSmaliNavigationForClass(...)` |  |
| 2341-2366 | public | `void goTo(...)` |  |
| 2368-2370 | public | `void showClassNotfound(...)` |  |
| 2372-2380 | private | `void openClassWithMethod(...)` |  |
| 2382-2397 | public | `void removeTabsForClass(...)` |  |
| 2399-2408 | package | `boolean isCompilationOptionsActive(...)` |  |
| 2410-2444 | package | `void showExitConfirmation(...)` |  |
| 2447-2465 | protected | `String getMinimizeTitle(...)` |  |
| 2467-2469 | public | `void minimizeThis(...)` |  |
| 2472-2472 | package | `final EditorTab tab(...)` |  |
| 2473-2473 | package | `final String code(...)` |  |
| 2474-2477 | package | ` TabSaveEntry(...)` |  |
| 2481-2483 | public | `void saveMultipleTabs(...)` |  |
| 2486-2491 | package | `boolean isBusinessDirtyTab(...)` |  |
| 2494-2500 | public | `List<EditorTab> businessDirtyTabs(...)` |  |
| 2502-2527 | package | `void saveMultipleTabsInternal(...)` |  |
| 2529-2567 | private | `void saveType0Sequentially(...)` |  |
| 2569-2631 | private | `void runLegacyTabSaves(...)` |  |
| 2633-2648 | private | `void applySavedTabsState(...)` |  |
| 2652-2735 | package | `void saveTab(...)` |  |
| 2742-2751 | private | `void observeSaveCompletion(...)` | Observes one session-owned save future: applies the completion rule on |
| 2754-2786 | private | `void finishSaveUi(...)` |  |
| 2788-2815 | package | `void exitActivity(...)` |  |
| 2817-2826 | package | `boolean isSelectionModeActive(...)` |  |
| 2829-2839 | package | `void cancelSelectionMode(...)` |  |
| 2841-2851 | private | `void deleteRecursive(...)` |  |
| 2854-2882 | package | `void showProcessingProgress(...)` |  |
| 2884-2893 | package | `void showMultipleFabs(...)` |  |
| 2896-2948 | package | `void initializeFab(...)` |  |
| 2950-2952 | public | `float getDip(...)` |  |
| 2954-2956 | package | `void showErrorDialog(...)` |  |
| 2958-2960 | package | `void closeTab(...)` |  |
| 2963-2977 | package | `void removeTab(...)` |  |
| 2979-2984 | package | `void removeTab(...)` |  |
| 2986-2998 | private | `void reduceDragSensitivity(...)` |  |
| 3000-3028 | private | `void setupDrawerToolbar(...)` |  |
| 3030-3032 | package | `void updateDrawerMenuState(...)` |  |
| 3035-3035 | package | `private static long idCounter(...)` |  |
| 3036-3036 | package | `public final long id(...)` |  |
| 3037-3037 | package | `public String className(...)` |  |
| 3038-3038 | package | `public String title(...)` |  |
| 3039-3039 | package | `public String subtitle(...)` |  |
| 3040-3040 | package | `public String content(...)` |  |
| 3041-3041 | package | `public String originalContent(...)` |  |
| 3042-3043 | package | `public final int type(...)` |  |
| 3044-3044 | package | `public boolean isReadOnly(...)` |  |
| 3045-3045 | package | `public String javaMethodName(...)` |  |
| 3048-3048 | package | `public int pendingLine(...)` |  |
| 3049-3049 | package | `public int pendingColumn(...)` |  |
| 3050-3050 | package | `public String pendingQuery(...)` |  |
| 3052-3062 | package | ` EditorTab(...)` |  |
| 3066-3066 | package | `FastScrollerRecyclerView rv(...)` |  |
| 3067-3067 | package | `private int position(...)` |  |
| 3068-3068 | package | `private RecyclerView.Adapter<?> currentAdapter(...)` |  |
| 3069-3069 | package | `private int lastStringsVersion(...)` |  |
| 3071-3077 | package | `public static ExplorerPageFragment newInstance(...)` |  |
| 3080-3083 | package | `public void onCreate(...)` |  |
| 3086-3103 | package | `public View onCreateView(...)` |  |
| 3106-3132 | package | `private void updateSubtitle(...)` |  |
| 3135-3151 | package | `public void locateNode(...)` |  |
| 3153-3160 | package | `private TreeNode findNodeRecursive(...)` |  |
| 3163-3368 | package | `public void updateUI(...)` |  |
| 3371-3413 | public | `void showStringEditDialog(...)` |  |
| 3416-3422 | package | `void showInvalidRegexError(...)` |  |
| 3424-3426 | public | `AlertDialog showStringFilterDialog(...)` |  |
| 3428-3479 | public | `void showStringReplaceAllDialog(...)` |  |
| 3481-3489 | public | `void applyStringChanges(...)` |  |
| 3492-3498 | public | `void updateTranslationCounter(...)` |  |
| 3501-3512 | public | `void searchStringInClasses(...)` |  |
| 3514-3523 | private | `void runUsageOnSearchTab(...)` |  |
| 3525-3534 | public | `void showSearchTab(...)` |  |
| 3537-3540 | public | `void revealSearchResultsTab(...)` |  |
| 3542-3549 | public | `void searchMethodUsages(...)` |  |
| 3551-3561 | public | `void traceMethodCallers(...)` |  |
| 3563-3634 | public | `void decompileMethodToJava(...)` |  |
| 3636-3643 | public | `void searchMethodOverrides(...)` |  |
| 3645-3652 | public | `void searchFieldUsages(...)` |  |
| 3654-3661 | public | `void searchClassUsages(...)` |  |
| 3663-3670 | public | `void searchSubclasses(...)` |  |
| 3673-3675 | package | `public ExplorerTabAdapter(...)` |  |
| 3679-3682 | package | `public Fragment createFragment(...)` |  |
| 3685-3687 | package | `public int getItemCount(...)` |  |
| 3690-3692 | package | `public long getItemId(...)` |  |
| 3695-3697 | package | `public boolean containsItem(...)` |  |
| 3701-3701 | package | `private final WeakReference<DexEditorActivity> activityRef(...)` |  |
| 3702-3704 | package | `private final Map<String, String> exactReplacements(...)` |  |
| 3705-3705 | package | `private final boolean matchCase(...)` |  |
| 3706-3706 | package | `private final Runnable onDone(...)` |  |
| 3707-3707 | package | `private final Handler mainHandler(...)` |  |
| 3708-3708 | package | `private ProgressManager progressDialog(...)` |  |
| 3709-3709 | package | `private volatile boolean isStopped(...)` |  |
| 3711-3719 | package | ` StringBatchTask(...)` |  |
| 3721-3863 | package | `void start(...)` |  |
| 3865-3874 | package | `private SmaliSearchText.ReplaceResult computeReplace(...)` |  |
| 3876-3890 | package | `private String applyRules(...)` |  |
| 3896-3974 | package | `public void run(...)` |  |
| 3976-3989 | package | `private void handleUiThreadError(...)` |  |
| 3991-4005 | package | `private void showErrorDialog(...)` |  |
| 4008-4008 | package | `final String AGGREGATE_SAVE_KEY(...)` |  |
| 4011-4017 | protected | `void onResume(...)` |  |
| 4021-4039 | package | `public void onClick(...)` |  |
| 4042-4042 | package | `volatile ProgressManager imageProgressDialog(...)` |  |
| 4044-4117 | private | `void commitImages(...)` |  |
| 4119-4119 | package | `volatile CompletableFuture<SaveResult> observingAggregate(...)` |  |
| 4121-4144 | private | `void observeAggregate(...)` |  |
| 4146-4209 | private | `void finishAggregateUi(...)` |  |
| 4211-4220 | package | `TreeAdapter currentTreeAdapter(...)` |  |
| 4222-4236 | package | `void showBatchExportDialog(...)` |  |
| 4238-4250 | private | `void openExportFolderPicker(...)` |  |
| 4252-4304 | private | `void runBatchExport(...)` |  |
| 4309-4338 | package | `public void onClick(...)` |  |
| 4341-4404 | package | `void deleteTreeTargetsWithUndo(...)` |  |
| 4406-4426 | private | `List<EditorTab> snapshotTabsForDeletion(...)` |  |
| 4428-4434 | private | `void showDeleteUndoSnackbar(...)` |  |
| 4436-4465 | private | `void undoClassDeletion(...)` |  |
| 4467-4556 | public | `void showAddClassDialog(...)` |  |
| 4558-4560 | private | `void createAndSaveNewClass(...)` |  |
| 4562-4629 | private | `void createAndSaveNewClass(...)` |  |
| 4632-4634 | public | `void showRenameDialog(...)` |  |
| 4636-4922 | package | `void executeRename(...)` |  |
| 4924-4942 | package | `void processRenameCandidate(...)` |  |
| 4945-4945 | package | `final File file(...)` |  |
| 4946-4951 | package | `final String relativePath(...)` |  |
| 4954-4998 | private | `void collectImportFiles(...)` |  |
| 5000-5102 | package | `void importSmaliFiles(...)` |  |
| 5104-5106 | package | `void updateDrawerHomeState(...)` |  |
| 5108-5134 | package | `void resolveResourceIdsInCurrentSmali(...)` |  |
| 5136-5183 | private | `void applyResourceResolutionFromFile(...)` |  |
| 5185-5187 | private | `static void collectExpandedPaths(...)` |  |
| 5189-5194 | private | `static Set<String> remapExpandedPaths(...)` |  |
| 5196-5198 | private | `static void addAncestorPaths(...)` |  |
| 5200-5202 | private | `static void restoreExpandedPaths(...)` |  |
| 5205-5212 | private | `static String readTextQuiet(...)` |  |
