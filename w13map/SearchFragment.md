# SearchFragment — 1808L  (sha e57bf3411112)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment/SearchFragment.java` · 成员 109 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 501-501 | package | `private DexEditorActivity editorActivity(...)` |  |
| 502-502 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 503-503 | package | `private final String findQuery(...)` |  |
| 504-504 | package | `private final String replaceWith(...)` |  |
| 505-505 | package | `private final String type(...)` |  |
| 506-506 | package | `private final boolean matchCase(...)` |  |
| 507-507 | package | `private final boolean isRegex(...)` |  |
| 508-508 | package | `private final boolean exactlyMatch(...)` |  |
| 509-509 | package | `private final List<String> scopeClasses(...)` |  |
| 510-510 | package | `private final Pattern compiledPattern(...)` |  |
| 511-511 | package | `private final Pattern stringPattern(...)` |  |
| 512-512 | package | `private final Pattern unescapedStringPattern(...)` |  |
| 513-513 | package | `private final List<String> errorClasses(...)` |  |
| 514-514 | package | `private final AtomicInteger replacedCount(...)` |  |
| 515-515 | package | `private final AtomicInteger affectedClasses(...)` |  |
| 516-516 | package | `private final AtomicInteger processedCount(...)` |  |
| 517-517 | package | `private final Map<String, String> openTabsContent(...)` |  |
| 518-518 | package | `private final Map<String, String> replacedTabsContent(...)` |  |
| 519-519 | package | `private final Handler mainHandler(...)` |  |
| 520-520 | package | `private String firstErrorClass(...)` |  |
| 521-521 | package | `private int firstErrorLine(...)` |  |
| 522-522 | package | `private int firstErrorColumn(...)` |  |
| 523-523 | package | `private volatile boolean isStopped(...)` |  |
| 524-524 | package | `private ProgressManager progressDialog(...)` |  |
| 526-560 | package | ` ReplaceTask(...)` |  |
| 567-721 | package | `void start(...)` | Configures and displays the search configuration dialog. |
| 724-724 | package | `final String text(...)` |  |
| 725-725 | package | `final int count(...)` |  |
| 727-730 | package | ` TextChange(...)` |  |
| 733-798 | package | `private TextChange computeReplacement(...)` |  |
| 800-809 | package | `private int countOccurrences(...)` |  |
| 811-818 | package | `private static boolean containsIgnoreCaseStatic(...)` |  |
| 820-823 | package | `private String generateSmali(...)` |  |
| 826-871 | package | `private void onPostExecute(...)` |  |
| 874-900 | package | `private void showErrorDialog(...)` |  |
| 911-911 | package | `private DexEditorActivity editorActivity(...)` |  |
| 913-913 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 914-914 | package | `private final String query, path, type, highlightQuery(...)` |  |
| 915-915 | package | `private final boolean searchSubfolders, matchCase, isRegex, exactlyMatch, finalIsNumberValid(...)` |  |
| 917-917 | package | `private final boolean typeIsInteger, typeIsClassName(...)` |  |
| 918-918 | package | `private final boolean queryHasDotOrSlash, queryHasNewline, poolPrefilterEnabled(...)` |  |
| 919-919 | package | `private final List<String> scopeClasses, excludeList(...)` |  |
| 921-921 | package | `private final String[] excludeArray(...)` |  |
| 922-922 | package | `private final Pattern compiledPattern(...)` |  |
| 923-923 | package | `private final long finalTargetValue(...)` |  |
| 924-924 | package | `private final AtomicInteger foundCount(...)` |  |
| 925-925 | package | `private final Handler mainHandler(...)` |  |
| 926-926 | package | `private final Map<String, String> openEditorsContent(...)` |  |
| 927-927 | package | `private final Set<String> smaliKeywords(...)` |  |
| 928-928 | package | `private ProgressManager progressDialog(...)` |  |
| 929-929 | package | `private volatile boolean isStopped(...)` |  |
| 930-930 | package | `private final AtomicBoolean isFinalized(...)` |  |
| 932-932 | package | `private final AtomicLong lastProgressUpdateTime(...)` |  |
| 933-933 | package | `private volatile ExecutorService executor(...)` |  |
| 934-934 | package | `private Map<DexBackedDexFile, Set<String>> dexMatchedStrings(...)` |  |
| 935-935 | package | `private final boolean queryCouldMatchHeader(...)` |  |
| 937-1002 | package | ` SearchTask(...)` |  |
| 1004-1015 | package | `private void initSmaliKeywords(...)` |  |
| 1017-1448 | package | `void start(...)` |  |
| 1450-1470 | package | `private void finalizeResults(...)` |  |
| 1472-1484 | package | `private void stopSearchWithLimit(...)` |  |
| 1486-1503 | package | `private void updateProgress(...)` |  |
| 1505-1520 | package | `private boolean checkMatchInRange(...)` |  |
| 1522-1533 | package | `private boolean checkMatch(...)` |  |
| 1535-1553 | package | `private boolean hasMatchingString(...)` |  |
| 1555-1560 | package | `private boolean matchingAnnotations(...)` |  |
| 1562-1571 | package | `private boolean matchingValue(...)` |  |
| 1573-1601 | package | `private Map<DexBackedDexFile, Set<String>> buildDexMatchedStrings(...)` |  |
| 1603-1624 | package | `private Set<String> scanDexMatchedStrings(...)` |  |
| 1628-1635 | package | `private String generateSmaliUnpooled(...)` |  |
| 1637-1778 | package | `private boolean isCommonSmaliWord(...)` |  |
| 1780-1797 | package | `List<TreeNode> buildSearchTreeStructure(...)` |  |
| 1799-1807 | package | `void sortSearchTreeChildren(...)` |  |
