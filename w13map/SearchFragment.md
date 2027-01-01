# SearchFragment — 1406L  (sha 649a130946d5)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment/SearchFragment.java` · 成员 74 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 167-167 | package | `final long PROGRESS_UPDATE_INTERVAL_MS(...)` |  |
| 169-169 | private | `LinearLayout layoutSearchInfo(...)` |  |
| 170-170 | private | `View btnSearchInResults, btnReplaceInResults, btnClearResults(...)` |  |
| 171-171 | private | `TextView tvSearchInfo(...)` |  |
| 172-172 | package | `List<TreeNode> searchResults(...)` |  |
| 173-173 | package | `TreeAdapter adapter(...)` |  |
| 174-174 | package | `String currentQuery(...)` |  |
| 176-176 | package | `String lastSearchQuery(...)` |  |
| 177-177 | package | `boolean lastSearchSubfolders(...)` |  |
| 179-183 | private | `void feedback(...)` |  |
| 185-189 | package | `void feedback(...)` |  |
| 192-200 | package | `void showInvalidRegexError(...)` |  |
| 204-271 | public | `View onCreateView(...)` |  |
| 274-288 | public | `void onResume(...)` |  |
| 290-296 | public | `void refreshUI(...)` |  |
| 298-300 | public | `void showSearchDialogWithPath(...)` |  |
| 303-303 | package | `private final View view(...)` |  |
| 304-306 | package | `public HeaderViewAdapter(...)` |  |
| 308-308 | package | `return new ViewHolder(...)` |  |
| 312-312 | package | `return 1(...)` |  |
| 315-317 | package | ` ViewHolder(...)` |  |
| 325-348 | private | `void checkUnsavedAndShowWarning(...)` | Checks if there are any unsaved changes in open tabs before performing a search. |
| 351-356 | package | `void updateUIState(...)` |  |
| 358-370 | private | `void removeNodeFromSearchResults(...)` |  |
| 372-379 | private | `void clearResults(...)` |  |
| 381-407 | private | `void showTreeOptionsMenu(...)` |  |
| 409-417 | private | `void copyClassNames(...)` |  |
| 419-424 | package | `void collectClassFullNames(...)` |  |
| 427-437 | package | `void updateSearchInfoBar(...)` |  |
| 441-448 | private | `int countTotalSnippets(...)` |  |
| 450-477 | package | `void showExcludeListDialog(...)` |  |
| 483-485 | private | `void showSearchDialog(...)` | Configures and displays the search configuration dialog. |
| 487-489 | private | `void showSearchDialog(...)` |  |
| 492-494 | private | `void showReplaceDialog(...)` |  |
| 497-497 | private | `final SearchUsageEntries searchUsageEntries(...)` |  |
| 499-499 | public | `void runStringSearch(...)` |  |
| 509-509 | package | `private DexEditorActivity editorActivity(...)` |  |
| 511-511 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 512-512 | package | `private final String query, path, type, highlightQuery(...)` |  |
| 513-513 | package | `private final boolean searchSubfolders, matchCase, isRegex, exactlyMatch, finalIsNumberValid(...)` |  |
| 515-515 | package | `private final boolean typeIsInteger, typeIsClassName(...)` |  |
| 516-516 | package | `private final boolean queryHasDotOrSlash, queryHasNewline, poolPrefilterEnabled(...)` |  |
| 517-517 | package | `private final List<String> scopeClasses, excludeList(...)` |  |
| 519-519 | package | `private final String[] excludeArray(...)` |  |
| 520-520 | package | `private final Pattern compiledPattern(...)` |  |
| 521-521 | package | `private final long finalTargetValue(...)` |  |
| 522-522 | package | `private final AtomicInteger foundCount(...)` |  |
| 523-523 | package | `private final Handler mainHandler(...)` |  |
| 524-524 | package | `private final Map<String, String> openEditorsContent(...)` |  |
| 525-525 | package | `private final Set<String> smaliKeywords(...)` |  |
| 526-526 | package | `private ProgressManager progressDialog(...)` |  |
| 527-527 | package | `private volatile boolean isStopped(...)` |  |
| 528-528 | package | `private final AtomicBoolean isFinalized(...)` |  |
| 530-530 | package | `private final AtomicLong lastProgressUpdateTime(...)` |  |
| 531-531 | package | `private volatile ExecutorService executor(...)` |  |
| 532-532 | package | `private Map<DexBackedDexFile, Set<String>> dexMatchedStrings(...)` |  |
| 533-533 | package | `private final boolean queryCouldMatchHeader(...)` |  |
| 535-600 | package | ` SearchTask(...)` |  |
| 602-613 | package | `private void initSmaliKeywords(...)` |  |
| 615-1046 | package | `void start(...)` |  |
| 1048-1068 | package | `private void finalizeResults(...)` |  |
| 1070-1082 | package | `private void stopSearchWithLimit(...)` |  |
| 1084-1101 | package | `private void updateProgress(...)` |  |
| 1103-1118 | package | `private boolean checkMatchInRange(...)` |  |
| 1120-1131 | package | `private boolean checkMatch(...)` |  |
| 1133-1151 | package | `private boolean hasMatchingString(...)` |  |
| 1153-1158 | package | `private boolean matchingAnnotations(...)` |  |
| 1160-1169 | package | `private boolean matchingValue(...)` |  |
| 1171-1199 | package | `private Map<DexBackedDexFile, Set<String>> buildDexMatchedStrings(...)` |  |
| 1201-1222 | package | `private Set<String> scanDexMatchedStrings(...)` |  |
| 1226-1233 | package | `private String generateSmaliUnpooled(...)` |  |
| 1235-1376 | package | `private boolean isCommonSmaliWord(...)` |  |
| 1378-1395 | package | `List<TreeNode> buildSearchTreeStructure(...)` |  |
| 1397-1405 | package | `void sortSearchTreeChildren(...)` |  |
