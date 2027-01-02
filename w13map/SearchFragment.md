# SearchFragment — 3113L  (sha 26e8f7f4f5ca)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment/SearchFragment.java` · 成员 172 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 146-146 | package | `final long PROGRESS_UPDATE_INTERVAL_MS(...)` |  |
| 148-148 | private | `LinearLayout layoutSearchInfo(...)` |  |
| 149-149 | private | `View btnSearchInResults, btnReplaceInResults, btnClearResults(...)` |  |
| 150-150 | private | `TextView tvSearchInfo(...)` |  |
| 151-151 | package | `List<TreeNode> searchResults(...)` |  |
| 152-152 | package | `TreeAdapter adapter(...)` |  |
| 153-153 | package | `String currentQuery(...)` |  |
| 155-155 | package | `String lastSearchQuery(...)` |  |
| 156-156 | package | `boolean lastSearchSubfolders(...)` |  |
| 158-162 | private | `void feedback(...)` |  |
| 164-168 | package | `void feedback(...)` |  |
| 171-179 | package | `void showInvalidRegexError(...)` |  |
| 183-258 | public | `View onCreateView(...)` |  |
| 261-282 | public | `void onResume(...)` |  |
| 284-290 | public | `void refreshUI(...)` |  |
| 292-294 | public | `void showSearchDialogWithPath(...)` |  |
| 297-297 | package | `private final View view(...)` |  |
| 298-300 | package | `public HeaderViewAdapter(...)` |  |
| 302-302 | package | `return new ViewHolder(...)` |  |
| 306-306 | package | `return 1(...)` |  |
| 309-311 | package | ` ViewHolder(...)` |  |
| 319-344 | private | `void checkUnsavedAndShowWarning(...)` | Checks if there are any unsaved changes in open tabs before performing a search. |
| 346-354 | package | `void updateUIState(...)` |  |
| 356-368 | private | `void removeNodeFromSearchResults(...)` |  |
| 370-377 | private | `void clearResults(...)` |  |
| 379-405 | private | `void showTreeOptionsMenu(...)` |  |
| 407-415 | private | `void copyClassNames(...)` |  |
| 417-422 | package | `void collectClassFullNames(...)` |  |
| 425-435 | package | `void updateSearchInfoBar(...)` |  |
| 439-446 | private | `int countTotalSnippets(...)` |  |
| 448-478 | package | `void showExcludeListDialog(...)` |  |
| 484-486 | private | `void showSearchDialog(...)` | Configures and displays the search configuration dialog. |
| 494-657 | private | `void showSearchDialog(...)` | Holds the search and replace configuration dialogs of |
| 660-769 | private | `void showReplaceDialog(...)` |  |
| 782-798 | public | `void runStringSearch(...)` | Runs an exact "String" type search for the given text across the whole project. |
| 800-838 | public | `void runMethodUsageSearch(...)` |  |
| 840-854 | public | `void runOverrideSearch(...)` |  |
| 856-879 | public | `void runFieldUsageSearch(...)` |  |
| 881-901 | public | `void runClassUsageSearch(...)` |  |
| 903-917 | public | `void runSubclassSearch(...)` |  |
| 920-920 | package | `private DexEditorActivity editorActivity(...)` |  |
| 921-921 | package | `static final int KIND_METHOD(...)` |  |
| 922-922 | package | `static final int KIND_FIELD(...)` |  |
| 923-923 | package | `static final int KIND_CLASS(...)` |  |
| 924-924 | package | `static final int KIND_SUBCLASS(...)` |  |
| 925-925 | package | `static final int KIND_OVERRIDE(...)` |  |
| 927-927 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 928-928 | package | `private final int kind(...)` |  |
| 929-929 | package | `private final List<String> needles(...)` |  |
| 930-930 | package | `private final int fieldMode(...)` |  |
| 931-931 | package | `private final String displayQuery(...)` |  |
| 932-932 | package | `private final String highlightQuery(...)` |  |
| 933-933 | package | `private final String targetSlash(...)` |  |
| 934-934 | package | `private final String targetName(...)` |  |
| 935-935 | package | `private final String targetProto(...)` |  |
| 936-936 | package | `private final Set<String> definingTypes(...)` |  |
| 937-937 | package | `private final AtomicInteger foundCount(...)` |  |
| 938-938 | package | `private final AtomicInteger processedCount(...)` |  |
| 939-939 | package | `private final Handler mainHandler(...)` |  |
| 940-940 | package | `private final Map<String, String> openEditorsContent(...)` |  |
| 941-941 | package | `private final Set<String> pendingSmaliClasses(...)` |  |
| 942-942 | package | `private ProgressManager progressDialog(...)` |  |
| 943-943 | package | `private volatile boolean isStopped(...)` |  |
| 944-944 | package | `private final AtomicBoolean isFinalized(...)` |  |
| 946-946 | package | `private final AtomicLong lastProgressUpdateTime(...)` |  |
| 947-947 | package | `private volatile ExecutorService executor(...)` |  |
| 949-960 | package | ` UsageSearchTask(...)` |  |
| 962-1065 | package | `void start(...)` |  |
| 1067-1133 | package | `private void runHierarchy(...)` |  |
| 1135-1160 | package | `private List<TreeNode> snippetsFromSmali(...)` |  |
| 1162-1171 | package | `private boolean fastReject(...)` |  |
| 1173-1192 | package | `private boolean hasMethodRef(...)` |  |
| 1194-1203 | package | `private boolean refProtoEquals(...)` |  |
| 1205-1225 | package | `private boolean hasFieldRef(...)` |  |
| 1227-1240 | package | `private boolean opcodeMatchesFieldMode(...)` |  |
| 1242-1279 | package | `private boolean usesClass(...)` |  |
| 1281-1293 | package | `private boolean annotationsUseClass(...)` |  |
| 1295-1331 | package | `private boolean encodedValueUsesClass(...)` |  |
| 1333-1352 | package | `private boolean lineMatches(...)` |  |
| 1354-1360 | package | `private String generateSmaliSafe(...)` |  |
| 1362-1374 | package | `private int findMethodLine(...)` |  |
| 1376-1390 | package | `private void updateProgress(...)` |  |
| 1392-1406 | package | `private void finalizeResults(...)` |  |
| 1408-1431 | package | `private void onPostExecute(...)` |  |
| 1434-1434 | package | `private DexEditorActivity editorActivity(...)` |  |
| 1435-1435 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 1436-1436 | package | `private final String findQuery(...)` |  |
| 1437-1437 | package | `private final String replaceWith(...)` |  |
| 1438-1438 | package | `private final String type(...)` |  |
| 1439-1439 | package | `private final boolean matchCase(...)` |  |
| 1440-1440 | package | `private final boolean isRegex(...)` |  |
| 1441-1441 | package | `private final boolean exactlyMatch(...)` |  |
| 1442-1442 | package | `private final List<String> scopeClasses(...)` |  |
| 1443-1443 | package | `private final Pattern compiledPattern(...)` |  |
| 1444-1444 | package | `private final Pattern stringPattern(...)` |  |
| 1445-1445 | package | `private final Pattern unescapedStringPattern(...)` |  |
| 1446-1446 | package | `private final List<String> errorClasses(...)` |  |
| 1447-1447 | package | `private final AtomicInteger replacedCount(...)` |  |
| 1448-1448 | package | `private final AtomicInteger affectedClasses(...)` |  |
| 1449-1449 | package | `private final AtomicInteger processedCount(...)` |  |
| 1450-1450 | package | `private final Map<String, String> openTabsContent(...)` |  |
| 1451-1451 | package | `private final Map<String, String> replacedTabsContent(...)` |  |
| 1452-1452 | package | `private final Handler mainHandler(...)` |  |
| 1453-1453 | package | `private String firstErrorClass(...)` |  |
| 1454-1454 | package | `private int firstErrorLine(...)` |  |
| 1455-1455 | package | `private int firstErrorColumn(...)` |  |
| 1456-1456 | package | `private volatile boolean isStopped(...)` |  |
| 1457-1457 | package | `private ProgressManager progressDialog(...)` |  |
| 1459-1493 | package | ` ReplaceTask(...)` |  |
| 1500-1654 | package | `void start(...)` | Runs an exact "String" type search for the given text across the whole project. |
| 1657-1657 | package | `final String text(...)` |  |
| 1658-1658 | package | `final int count(...)` |  |
| 1660-1663 | package | ` TextChange(...)` |  |
| 1666-1731 | package | `private TextChange computeReplacement(...)` |  |
| 1733-1742 | package | `private int countOccurrences(...)` |  |
| 1744-1751 | package | `private static boolean containsIgnoreCaseStatic(...)` |  |
| 1753-1756 | package | `private String generateSmali(...)` |  |
| 1759-1804 | package | `private void onPostExecute(...)` |  |
| 1807-1833 | package | `private void showErrorDialog(...)` |  |
| 1844-1844 | package | `private DexEditorActivity editorActivity(...)` |  |
| 1845-1845 | package | `private static final Object POOL_MATCH_CACHE_LOCK(...)` |  |
| 1847-1847 | package | `private static final Map<DexBackedDexFile, char[]> POOL_TEXT_CACHE(...)` |  |
| 1849-1849 | package | `private static final Map<DexBackedDexFile, DexPoolFingerprint> POOL_FILTER_CACHE(...)` |  |
| 1850-1850 | package | `private static final Map<DexBackedDexFile, ConcurrentHashMap<String, Boolean>> POOL_MATCH_CACHE(...)` |  |
| 1852-1852 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 1853-1853 | package | `private final String query, path, type, highlightQuery(...)` |  |
| 1854-1854 | package | `private final boolean searchSubfolders, matchCase, isRegex, exactlyMatch, finalIsNumberValid(...)` |  |
| 1856-1856 | package | `private final boolean typeIsInteger, typeIsClassName(...)` |  |
| 1857-1857 | package | `private final boolean queryHasDotOrSlash, queryHasNewline, poolPrefilterEnabled(...)` |  |
| 1858-1858 | package | `private final List<String> scopeClasses, excludeList(...)` |  |
| 1860-1860 | package | `private final String[] excludeArray(...)` |  |
| 1861-1861 | package | `private final Pattern compiledPattern(...)` |  |
| 1862-1862 | package | `private final long finalTargetValue(...)` |  |
| 1863-1863 | package | `private final AtomicInteger foundCount(...)` |  |
| 1864-1864 | package | `private final Handler mainHandler(...)` |  |
| 1865-1865 | package | `private final Map<String, String> openEditorsContent(...)` |  |
| 1866-1866 | package | `private final Set<String> smaliKeywords(...)` |  |
| 1867-1867 | package | `private ProgressManager progressDialog(...)` |  |
| 1868-1868 | package | `private volatile boolean isStopped(...)` |  |
| 1869-1869 | package | `private final AtomicBoolean isFinalized(...)` |  |
| 1871-1871 | package | `private final AtomicLong lastProgressUpdateTime(...)` |  |
| 1872-1872 | package | `private static final Set<String> SKIP_REF_FILTER(...)` |  |
| 1873-1873 | package | `private volatile ExecutorService executor(...)` |  |
| 1874-1874 | package | `private Map<DexBackedDexFile, Set<String>> dexMatchedStrings(...)` |  |
| 1875-1875 | package | `private final boolean queryCouldMatchHeader(...)` |  |
| 1877-1942 | package | ` SearchTask(...)` |  |
| 1944-1955 | package | `private void initSmaliKeywords(...)` |  |
| 1957-2388 | package | `void start(...)` |  |
| 2390-2410 | package | `private void finalizeResults(...)` |  |
| 2412-2424 | package | `private void stopSearchWithLimit(...)` |  |
| 2426-2443 | package | `private void updateProgress(...)` |  |
| 2445-2460 | package | `private boolean checkMatchInRange(...)` |  |
| 2462-2473 | package | `private boolean checkMatch(...)` |  |
| 2475-2493 | package | `private boolean hasMatchingString(...)` |  |
| 2495-2500 | package | `private boolean matchingAnnotations(...)` |  |
| 2502-2511 | package | `private boolean matchingValue(...)` |  |
| 2513-2513 | package | `private static final String SMALI_SYNTAX_CORPUS(...)` |  |
| 2514-2514 | package | `private static final Pattern REGISTER_PATTERN(...)` |  |
| 2515-2515 | package | `private static final Pattern NUMERIC_PATTERN(...)` |  |
| 2517-2545 | package | `private static String buildSmaliSyntaxCorpus(...)` |  |
| 2547-2552 | package | `private static boolean isPotentialSmaliSyntaxToken(...)` |  |
| 2554-2582 | package | `private Map<DexBackedDexFile, Set<String>> buildDexMatchedStrings(...)` |  |
| 2584-2605 | package | `private Set<String> scanDexMatchedStrings(...)` |  |
| 2607-2671 | package | `private boolean classReferencesAnyString(...)` |  |
| 2673-2683 | package | `private static boolean annotationsContainAny(...)` |  |
| 2685-2709 | package | `private static boolean encodedValueContainsAny(...)` |  |
| 2711-2739 | package | `private static boolean referenceContainsAny(...)` |  |
| 2741-2746 | package | `private static boolean hasWhitespace(...)` |  |
| 2748-2755 | package | `private String generateSmaliUnpooled(...)` |  |
| 2757-3079 | package | `private boolean isCommonSmaliWord(...)` |  |
| 3081-3102 | package | `List<TreeNode> buildSearchTreeStructure(...)` |  |
| 3104-3112 | package | `void sortSearchTreeChildren(...)` |  |
