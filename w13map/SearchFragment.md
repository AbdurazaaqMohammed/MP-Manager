# SearchFragment — 3112L  (sha 8b8fe19be166)

来源: `mp-ui/src/main/java/io/github/abdu/ui/editor/dex/fragment/SearchFragment.java` · 成员 172 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 145-145 | package | `final long PROGRESS_UPDATE_INTERVAL_MS(...)` |  |
| 147-147 | private | `LinearLayout layoutSearchInfo(...)` |  |
| 148-148 | private | `View btnSearchInResults, btnReplaceInResults, btnClearResults(...)` |  |
| 149-149 | private | `TextView tvSearchInfo(...)` |  |
| 150-150 | package | `List<TreeNode> searchResults(...)` |  |
| 151-151 | package | `TreeAdapter adapter(...)` |  |
| 152-152 | package | `String currentQuery(...)` |  |
| 154-154 | package | `String lastSearchQuery(...)` |  |
| 155-155 | package | `boolean lastSearchSubfolders(...)` |  |
| 157-161 | private | `void feedback(...)` |  |
| 163-167 | package | `void feedback(...)` |  |
| 170-178 | package | `void showInvalidRegexError(...)` |  |
| 182-257 | public | `View onCreateView(...)` |  |
| 260-281 | public | `void onResume(...)` |  |
| 283-289 | public | `void refreshUI(...)` |  |
| 291-293 | public | `void showSearchDialogWithPath(...)` |  |
| 296-296 | package | `private final View view(...)` |  |
| 297-299 | package | `public HeaderViewAdapter(...)` |  |
| 301-301 | package | `return new ViewHolder(...)` |  |
| 305-305 | package | `return 1(...)` |  |
| 308-310 | package | ` ViewHolder(...)` |  |
| 318-343 | private | `void checkUnsavedAndShowWarning(...)` | Checks if there are any unsaved changes in open tabs before performing a search. |
| 345-353 | package | `void updateUIState(...)` |  |
| 355-367 | private | `void removeNodeFromSearchResults(...)` |  |
| 369-376 | private | `void clearResults(...)` |  |
| 378-404 | private | `void showTreeOptionsMenu(...)` |  |
| 406-414 | private | `void copyClassNames(...)` |  |
| 416-421 | package | `void collectClassFullNames(...)` |  |
| 424-434 | package | `void updateSearchInfoBar(...)` |  |
| 438-445 | private | `int countTotalSnippets(...)` |  |
| 447-477 | package | `void showExcludeListDialog(...)` |  |
| 483-485 | private | `void showSearchDialog(...)` | Configures and displays the search configuration dialog. |
| 493-656 | private | `void showSearchDialog(...)` | Holds the search and replace configuration dialogs of |
| 659-768 | private | `void showReplaceDialog(...)` |  |
| 781-797 | public | `void runStringSearch(...)` | Runs an exact "String" type search for the given text across the whole project. |
| 799-837 | public | `void runMethodUsageSearch(...)` |  |
| 839-853 | public | `void runOverrideSearch(...)` |  |
| 855-878 | public | `void runFieldUsageSearch(...)` |  |
| 880-900 | public | `void runClassUsageSearch(...)` |  |
| 902-916 | public | `void runSubclassSearch(...)` |  |
| 919-919 | package | `private DexEditorActivity editorActivity(...)` |  |
| 920-920 | package | `static final int KIND_METHOD(...)` |  |
| 921-921 | package | `static final int KIND_FIELD(...)` |  |
| 922-922 | package | `static final int KIND_CLASS(...)` |  |
| 923-923 | package | `static final int KIND_SUBCLASS(...)` |  |
| 924-924 | package | `static final int KIND_OVERRIDE(...)` |  |
| 926-926 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 927-927 | package | `private final int kind(...)` |  |
| 928-928 | package | `private final List<String> needles(...)` |  |
| 929-929 | package | `private final int fieldMode(...)` |  |
| 930-930 | package | `private final String displayQuery(...)` |  |
| 931-931 | package | `private final String highlightQuery(...)` |  |
| 932-932 | package | `private final String targetSlash(...)` |  |
| 933-933 | package | `private final String targetName(...)` |  |
| 934-934 | package | `private final String targetProto(...)` |  |
| 935-935 | package | `private final Set<String> definingTypes(...)` |  |
| 936-936 | package | `private final AtomicInteger foundCount(...)` |  |
| 937-937 | package | `private final AtomicInteger processedCount(...)` |  |
| 938-938 | package | `private final Handler mainHandler(...)` |  |
| 939-939 | package | `private final Map<String, String> openEditorsContent(...)` |  |
| 940-940 | package | `private final Set<String> pendingSmaliClasses(...)` |  |
| 941-941 | package | `private ProgressManager progressDialog(...)` |  |
| 942-942 | package | `private volatile boolean isStopped(...)` |  |
| 943-943 | package | `private final AtomicBoolean isFinalized(...)` |  |
| 945-945 | package | `private final AtomicLong lastProgressUpdateTime(...)` |  |
| 946-946 | package | `private volatile ExecutorService executor(...)` |  |
| 948-959 | package | ` UsageSearchTask(...)` |  |
| 961-1064 | package | `void start(...)` |  |
| 1066-1132 | package | `private void runHierarchy(...)` |  |
| 1134-1159 | package | `private List<TreeNode> snippetsFromSmali(...)` |  |
| 1161-1170 | package | `private boolean fastReject(...)` |  |
| 1172-1191 | package | `private boolean hasMethodRef(...)` |  |
| 1193-1202 | package | `private boolean refProtoEquals(...)` |  |
| 1204-1224 | package | `private boolean hasFieldRef(...)` |  |
| 1226-1239 | package | `private boolean opcodeMatchesFieldMode(...)` |  |
| 1241-1278 | package | `private boolean usesClass(...)` |  |
| 1280-1292 | package | `private boolean annotationsUseClass(...)` |  |
| 1294-1330 | package | `private boolean encodedValueUsesClass(...)` |  |
| 1332-1351 | package | `private boolean lineMatches(...)` |  |
| 1353-1359 | package | `private String generateSmaliSafe(...)` |  |
| 1361-1373 | package | `private int findMethodLine(...)` |  |
| 1375-1389 | package | `private void updateProgress(...)` |  |
| 1391-1405 | package | `private void finalizeResults(...)` |  |
| 1407-1430 | package | `private void onPostExecute(...)` |  |
| 1433-1433 | package | `private DexEditorActivity editorActivity(...)` |  |
| 1434-1434 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 1435-1435 | package | `private final String findQuery(...)` |  |
| 1436-1436 | package | `private final String replaceWith(...)` |  |
| 1437-1437 | package | `private final String type(...)` |  |
| 1438-1438 | package | `private final boolean matchCase(...)` |  |
| 1439-1439 | package | `private final boolean isRegex(...)` |  |
| 1440-1440 | package | `private final boolean exactlyMatch(...)` |  |
| 1441-1441 | package | `private final List<String> scopeClasses(...)` |  |
| 1442-1442 | package | `private final Pattern compiledPattern(...)` |  |
| 1443-1443 | package | `private final Pattern stringPattern(...)` |  |
| 1444-1444 | package | `private final Pattern unescapedStringPattern(...)` |  |
| 1445-1445 | package | `private final List<String> errorClasses(...)` |  |
| 1446-1446 | package | `private final AtomicInteger replacedCount(...)` |  |
| 1447-1447 | package | `private final AtomicInteger affectedClasses(...)` |  |
| 1448-1448 | package | `private final AtomicInteger processedCount(...)` |  |
| 1449-1449 | package | `private final Map<String, String> openTabsContent(...)` |  |
| 1450-1450 | package | `private final Map<String, String> replacedTabsContent(...)` |  |
| 1451-1451 | package | `private final Handler mainHandler(...)` |  |
| 1452-1452 | package | `private String firstErrorClass(...)` |  |
| 1453-1453 | package | `private int firstErrorLine(...)` |  |
| 1454-1454 | package | `private int firstErrorColumn(...)` |  |
| 1455-1455 | package | `private volatile boolean isStopped(...)` |  |
| 1456-1456 | package | `private ProgressManager progressDialog(...)` |  |
| 1458-1492 | package | ` ReplaceTask(...)` |  |
| 1499-1653 | package | `void start(...)` | Runs an exact "String" type search for the given text across the whole project. |
| 1656-1656 | package | `final String text(...)` |  |
| 1657-1657 | package | `final int count(...)` |  |
| 1659-1662 | package | ` TextChange(...)` |  |
| 1665-1730 | package | `private TextChange computeReplacement(...)` |  |
| 1732-1741 | package | `private int countOccurrences(...)` |  |
| 1743-1750 | package | `private static boolean containsIgnoreCaseStatic(...)` |  |
| 1752-1755 | package | `private String generateSmali(...)` |  |
| 1758-1803 | package | `private void onPostExecute(...)` |  |
| 1806-1832 | package | `private void showErrorDialog(...)` |  |
| 1843-1843 | package | `private DexEditorActivity editorActivity(...)` |  |
| 1844-1844 | package | `private static final Object POOL_MATCH_CACHE_LOCK(...)` |  |
| 1846-1846 | package | `private static final Map<DexBackedDexFile, char[]> POOL_TEXT_CACHE(...)` |  |
| 1848-1848 | package | `private static final Map<DexBackedDexFile, DexPoolFingerprint> POOL_FILTER_CACHE(...)` |  |
| 1849-1849 | package | `private static final Map<DexBackedDexFile, ConcurrentHashMap<String, Boolean>> POOL_MATCH_CACHE(...)` |  |
| 1851-1851 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 1852-1852 | package | `private final String query, path, type, highlightQuery(...)` |  |
| 1853-1853 | package | `private final boolean searchSubfolders, matchCase, isRegex, exactlyMatch, finalIsNumberValid(...)` |  |
| 1855-1855 | package | `private final boolean typeIsInteger, typeIsClassName(...)` |  |
| 1856-1856 | package | `private final boolean queryHasDotOrSlash, queryHasNewline, poolPrefilterEnabled(...)` |  |
| 1857-1857 | package | `private final List<String> scopeClasses, excludeList(...)` |  |
| 1859-1859 | package | `private final String[] excludeArray(...)` |  |
| 1860-1860 | package | `private final Pattern compiledPattern(...)` |  |
| 1861-1861 | package | `private final long finalTargetValue(...)` |  |
| 1862-1862 | package | `private final AtomicInteger foundCount(...)` |  |
| 1863-1863 | package | `private final Handler mainHandler(...)` |  |
| 1864-1864 | package | `private final Map<String, String> openEditorsContent(...)` |  |
| 1865-1865 | package | `private final Set<String> smaliKeywords(...)` |  |
| 1866-1866 | package | `private ProgressManager progressDialog(...)` |  |
| 1867-1867 | package | `private volatile boolean isStopped(...)` |  |
| 1868-1868 | package | `private final AtomicBoolean isFinalized(...)` |  |
| 1870-1870 | package | `private final AtomicLong lastProgressUpdateTime(...)` |  |
| 1871-1871 | package | `private static final Set<String> SKIP_REF_FILTER(...)` |  |
| 1872-1872 | package | `private volatile ExecutorService executor(...)` |  |
| 1873-1873 | package | `private Map<DexBackedDexFile, Set<String>> dexMatchedStrings(...)` |  |
| 1874-1874 | package | `private final boolean queryCouldMatchHeader(...)` |  |
| 1876-1941 | package | ` SearchTask(...)` |  |
| 1943-1954 | package | `private void initSmaliKeywords(...)` |  |
| 1956-2387 | package | `void start(...)` |  |
| 2389-2409 | package | `private void finalizeResults(...)` |  |
| 2411-2423 | package | `private void stopSearchWithLimit(...)` |  |
| 2425-2442 | package | `private void updateProgress(...)` |  |
| 2444-2459 | package | `private boolean checkMatchInRange(...)` |  |
| 2461-2472 | package | `private boolean checkMatch(...)` |  |
| 2474-2492 | package | `private boolean hasMatchingString(...)` |  |
| 2494-2499 | package | `private boolean matchingAnnotations(...)` |  |
| 2501-2510 | package | `private boolean matchingValue(...)` |  |
| 2512-2512 | package | `private static final String SMALI_SYNTAX_CORPUS(...)` |  |
| 2513-2513 | package | `private static final Pattern REGISTER_PATTERN(...)` |  |
| 2514-2514 | package | `private static final Pattern NUMERIC_PATTERN(...)` |  |
| 2516-2544 | package | `private static String buildSmaliSyntaxCorpus(...)` |  |
| 2546-2551 | package | `private static boolean isPotentialSmaliSyntaxToken(...)` |  |
| 2553-2581 | package | `private Map<DexBackedDexFile, Set<String>> buildDexMatchedStrings(...)` |  |
| 2583-2604 | package | `private Set<String> scanDexMatchedStrings(...)` |  |
| 2606-2670 | package | `private boolean classReferencesAnyString(...)` |  |
| 2672-2682 | package | `private static boolean annotationsContainAny(...)` |  |
| 2684-2708 | package | `private static boolean encodedValueContainsAny(...)` |  |
| 2710-2738 | package | `private static boolean referenceContainsAny(...)` |  |
| 2740-2745 | package | `private static boolean hasWhitespace(...)` |  |
| 2747-2754 | package | `private String generateSmaliUnpooled(...)` |  |
| 2756-3078 | package | `private boolean isCommonSmaliWord(...)` |  |
| 3080-3101 | package | `List<TreeNode> buildSearchTreeStructure(...)` |  |
| 3103-3111 | package | `void sortSearchTreeChildren(...)` |  |
