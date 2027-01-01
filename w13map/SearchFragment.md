# SearchFragment — 2466L  (sha b51cbe3b474d)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment/SearchFragment.java` · 成员 157 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 167-167 | private | `static final long PROGRESS_UPDATE_INTERVAL_MS(...)` |  |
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
| 427-437 | private | `void updateSearchInfoBar(...)` |  |
| 441-448 | private | `int countTotalSnippets(...)` |  |
| 450-477 | package | `void showExcludeListDialog(...)` |  |
| 483-485 | private | `void showSearchDialog(...)` | Configures and displays the search configuration dialog. |
| 487-489 | private | `void showSearchDialog(...)` |  |
| 492-494 | private | `void showReplaceDialog(...)` |  |
| 507-523 | public | `void runStringSearch(...)` | Runs an exact "String" type search for the given text across the whole project. |
| 525-563 | public | `void runMethodUsageSearch(...)` |  |
| 565-579 | public | `void runOverrideSearch(...)` |  |
| 581-604 | public | `void runFieldUsageSearch(...)` |  |
| 606-626 | public | `void runClassUsageSearch(...)` |  |
| 628-642 | public | `void runSubclassSearch(...)` |  |
| 645-645 | package | `private DexEditorActivity editorActivity(...)` |  |
| 646-646 | package | `static final int KIND_METHOD(...)` |  |
| 647-647 | package | `static final int KIND_FIELD(...)` |  |
| 648-648 | package | `static final int KIND_CLASS(...)` |  |
| 649-649 | package | `static final int KIND_SUBCLASS(...)` |  |
| 650-650 | package | `static final int KIND_OVERRIDE(...)` |  |
| 652-652 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 653-653 | package | `private final int kind(...)` |  |
| 654-654 | package | `private final List<String> needles(...)` |  |
| 655-655 | package | `private final int fieldMode(...)` |  |
| 656-656 | package | `private final String displayQuery(...)` |  |
| 657-657 | package | `private final String highlightQuery(...)` |  |
| 658-658 | package | `private final String targetSlash(...)` |  |
| 659-659 | package | `private final String targetName(...)` |  |
| 660-660 | package | `private final String targetProto(...)` |  |
| 661-661 | package | `private final Set<String> definingTypes(...)` |  |
| 662-662 | package | `private final AtomicInteger foundCount(...)` |  |
| 663-663 | package | `private final AtomicInteger processedCount(...)` |  |
| 664-664 | package | `private final Handler mainHandler(...)` |  |
| 665-665 | package | `private final Map<String, String> openEditorsContent(...)` |  |
| 666-666 | package | `private final Set<String> pendingSmaliClasses(...)` |  |
| 667-667 | package | `private ProgressManager progressDialog(...)` |  |
| 668-668 | package | `private volatile boolean isStopped(...)` |  |
| 669-669 | package | `private final AtomicBoolean isFinalized(...)` |  |
| 671-671 | package | `private final AtomicLong lastProgressUpdateTime(...)` |  |
| 672-672 | package | `private volatile ExecutorService executor(...)` |  |
| 674-685 | package | ` UsageSearchTask(...)` |  |
| 687-790 | package | `void start(...)` |  |
| 792-858 | package | `private void runHierarchy(...)` |  |
| 860-885 | package | `private List<TreeNode> snippetsFromSmali(...)` |  |
| 887-896 | package | `private boolean fastReject(...)` |  |
| 898-917 | package | `private boolean hasMethodRef(...)` |  |
| 919-928 | package | `private boolean refProtoEquals(...)` |  |
| 930-950 | package | `private boolean hasFieldRef(...)` |  |
| 952-965 | package | `private boolean opcodeMatchesFieldMode(...)` |  |
| 967-1004 | package | `private boolean usesClass(...)` |  |
| 1006-1018 | package | `private boolean annotationsUseClass(...)` |  |
| 1020-1056 | package | `private boolean encodedValueUsesClass(...)` |  |
| 1058-1077 | package | `private boolean lineMatches(...)` |  |
| 1079-1085 | package | `private String generateSmaliSafe(...)` |  |
| 1087-1099 | package | `private int findMethodLine(...)` |  |
| 1101-1115 | package | `private void updateProgress(...)` |  |
| 1117-1131 | package | `private void finalizeResults(...)` |  |
| 1133-1156 | package | `private void onPostExecute(...)` |  |
| 1159-1159 | package | `private DexEditorActivity editorActivity(...)` |  |
| 1160-1160 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 1161-1161 | package | `private final String findQuery(...)` |  |
| 1162-1162 | package | `private final String replaceWith(...)` |  |
| 1163-1163 | package | `private final String type(...)` |  |
| 1164-1164 | package | `private final boolean matchCase(...)` |  |
| 1165-1165 | package | `private final boolean isRegex(...)` |  |
| 1166-1166 | package | `private final boolean exactlyMatch(...)` |  |
| 1167-1167 | package | `private final List<String> scopeClasses(...)` |  |
| 1168-1168 | package | `private final Pattern compiledPattern(...)` |  |
| 1169-1169 | package | `private final Pattern stringPattern(...)` |  |
| 1170-1170 | package | `private final Pattern unescapedStringPattern(...)` |  |
| 1171-1171 | package | `private final List<String> errorClasses(...)` |  |
| 1172-1172 | package | `private final AtomicInteger replacedCount(...)` |  |
| 1173-1173 | package | `private final AtomicInteger affectedClasses(...)` |  |
| 1174-1174 | package | `private final AtomicInteger processedCount(...)` |  |
| 1175-1175 | package | `private final Map<String, String> openTabsContent(...)` |  |
| 1176-1176 | package | `private final Map<String, String> replacedTabsContent(...)` |  |
| 1177-1177 | package | `private final Handler mainHandler(...)` |  |
| 1178-1178 | package | `private String firstErrorClass(...)` |  |
| 1179-1179 | package | `private int firstErrorLine(...)` |  |
| 1180-1180 | package | `private int firstErrorColumn(...)` |  |
| 1181-1181 | package | `private volatile boolean isStopped(...)` |  |
| 1182-1182 | package | `private ProgressManager progressDialog(...)` |  |
| 1184-1218 | package | ` ReplaceTask(...)` |  |
| 1225-1379 | package | `void start(...)` | Runs an exact "String" type search for the given text across the whole project. |
| 1382-1382 | package | `final String text(...)` |  |
| 1383-1383 | package | `final int count(...)` |  |
| 1385-1388 | package | ` TextChange(...)` |  |
| 1391-1456 | package | `private TextChange computeReplacement(...)` |  |
| 1458-1467 | package | `private int countOccurrences(...)` |  |
| 1469-1476 | package | `private static boolean containsIgnoreCaseStatic(...)` |  |
| 1478-1481 | package | `private String generateSmali(...)` |  |
| 1484-1529 | package | `private void onPostExecute(...)` |  |
| 1532-1558 | package | `private void showErrorDialog(...)` |  |
| 1569-1569 | package | `private DexEditorActivity editorActivity(...)` |  |
| 1571-1571 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 1572-1572 | package | `private final String query, path, type, highlightQuery(...)` |  |
| 1573-1573 | package | `private final boolean searchSubfolders, matchCase, isRegex, exactlyMatch, finalIsNumberValid(...)` |  |
| 1575-1575 | package | `private final boolean typeIsInteger, typeIsClassName(...)` |  |
| 1576-1576 | package | `private final boolean queryHasDotOrSlash, queryHasNewline, poolPrefilterEnabled(...)` |  |
| 1577-1577 | package | `private final List<String> scopeClasses, excludeList(...)` |  |
| 1579-1579 | package | `private final String[] excludeArray(...)` |  |
| 1580-1580 | package | `private final Pattern compiledPattern(...)` |  |
| 1581-1581 | package | `private final long finalTargetValue(...)` |  |
| 1582-1582 | package | `private final AtomicInteger foundCount(...)` |  |
| 1583-1583 | package | `private final Handler mainHandler(...)` |  |
| 1584-1584 | package | `private final Map<String, String> openEditorsContent(...)` |  |
| 1585-1585 | package | `private final Set<String> smaliKeywords(...)` |  |
| 1586-1586 | package | `private ProgressManager progressDialog(...)` |  |
| 1587-1587 | package | `private volatile boolean isStopped(...)` |  |
| 1588-1588 | package | `private final AtomicBoolean isFinalized(...)` |  |
| 1590-1590 | package | `private final AtomicLong lastProgressUpdateTime(...)` |  |
| 1591-1591 | package | `private volatile ExecutorService executor(...)` |  |
| 1592-1592 | package | `private Map<DexBackedDexFile, Set<String>> dexMatchedStrings(...)` |  |
| 1593-1593 | package | `private final boolean queryCouldMatchHeader(...)` |  |
| 1595-1660 | package | ` SearchTask(...)` |  |
| 1662-1673 | package | `private void initSmaliKeywords(...)` |  |
| 1675-2106 | package | `void start(...)` |  |
| 2108-2128 | package | `private void finalizeResults(...)` |  |
| 2130-2142 | package | `private void stopSearchWithLimit(...)` |  |
| 2144-2161 | package | `private void updateProgress(...)` |  |
| 2163-2178 | package | `private boolean checkMatchInRange(...)` |  |
| 2180-2191 | package | `private boolean checkMatch(...)` |  |
| 2193-2211 | package | `private boolean hasMatchingString(...)` |  |
| 2213-2218 | package | `private boolean matchingAnnotations(...)` |  |
| 2220-2229 | package | `private boolean matchingValue(...)` |  |
| 2231-2259 | package | `private Map<DexBackedDexFile, Set<String>> buildDexMatchedStrings(...)` |  |
| 2261-2282 | package | `private Set<String> scanDexMatchedStrings(...)` |  |
| 2286-2293 | package | `private String generateSmaliUnpooled(...)` |  |
| 2295-2436 | package | `private boolean isCommonSmaliWord(...)` |  |
| 2438-2455 | package | `List<TreeNode> buildSearchTreeStructure(...)` |  |
| 2457-2465 | package | `void sortSearchTreeChildren(...)` |  |
