# FileSearchController — 3024L  (sha 1669244df1f5)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/FileSearchController.java` · 成员 100 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 129-129 | private | `static final String PREF_SEARCH_MODE(...)` |  |
| 130-130 | private | `static final String PREF_SEARCH_SUBFOLDERS(...)` |  |
| 131-131 | private | `static final String PREF_SEARCH_ADVANCED(...)` |  |
| 132-132 | private | `static final String PREF_SEARCH_SIZE_PRESET(...)` |  |
| 133-133 | private | `static final String PREF_SEARCH_SIZE_MIN(...)` |  |
| 134-134 | private | `static final String PREF_SEARCH_SIZE_MAX(...)` |  |
| 135-135 | private | `static final String PREF_SEARCH_SIZE_EXCL(...)` |  |
| 136-136 | private | `static final String PREF_SEARCH_TIME_PRESET(...)` |  |
| 137-137 | private | `static final String PREF_SEARCH_TIME_MIN(...)` |  |
| 138-138 | private | `static final String PREF_SEARCH_TIME_MAX(...)` |  |
| 139-139 | private | `static final String PREF_SEARCH_CONTENT(...)` |  |
| 140-140 | private | `static final String PREF_SEARCH_MATCH_CASE(...)` |  |
| 141-141 | private | `static final String PREF_SEARCH_CONTENT_REGEX(...)` |  |
| 143-143 | package | `MainActivity activity(...)` |  |
| 144-144 | package | `FileSearchDialogChrome dialogChrome(...)` |  |
| 145-145 | package | `List<File> lastSearchResults(...)` |  |
| 146-146 | package | `File lastSearchStartDir(...)` |  |
| 147-147 | package | `boolean lastSearchIsPane1(...)` |  |
| 148-148 | package | `Parcelable searchResultsScrollState(...)` |  |
| 150-150 | package | `List<ZipEntryInfo> lastZipResults(...)` |  |
| 151-151 | package | `File lastZipFile(...)` |  |
| 152-152 | package | `String lastZipSubPath(...)` |  |
| 154-154 | package | `List<ContentHit> lastXmlHits(...)` |  |
| 155-155 | package | `String lastXmlQuery(...)` |  |
| 156-156 | package | `boolean lastXmlRegex(...)` |  |
| 157-157 | package | `boolean lastXmlMatchCase(...)` |  |
| 158-158 | package | `XmlSearchType lastXmlSearchType(...)` |  |
| 159-159 | package | `boolean lastXmlId2Name(...)` |  |
| 160-160 | package | `boolean lastXmlSubfolders(...)` |  |
| 162-162 | package | `SearchType lastSearchType(...)` |  |
| 164-168 | public | `boolean hasSearchResults(...)` |  |
| 170-172 | public | `File getLastSearchStartDir(...)` |  |
| 174-174 | package | `AlertDialog activeSearchDialog(...)` |  |
| 175-175 | package | `boolean shouldRestoreSearchDialogOnResume(...)` |  |
| 177-183 | public | `void onActivityResume(...)` |  |
| 185-202 | public | `void clearLastSearchResults(...)` |  |
| 204-218 | public | `void showLastSearchResultsDialog(...)` |  |
| 220-223 | package | `public FileSearchController(...)` |  |
| 225-228 | package | `void feedback(...)` |  |
| 230-232 | package | `void feedback(...)` |  |
| 235-239 | package | `String invalidRegexMessage(...)` |  |
| 242-245 | package | `void feedbackInvalidRegex(...)` |  |
| 250-269 | public | `void showSearchDialog(...)` |  |
| 272-284 | private | `List<File> selectedSearchItems(...)` |  |
| 286-292 | private | `static Set<String> selectedPaths(...)` |  |
| 294-603 | package | `void showSearchDialogUi(...)` |  |
| 606-606 | package | `void onSelected(...)` |  |
| 610-610 | package | `void onSelected(...)` |  |
| 613-623 | private | `static int nameModeHeaderRes(...)` |  |
| 625-647 | private | `void showNameModeSelector(...)` |  |
| 649-656 | private | `String formatSizeSummary(...)` |  |
| 658-688 | private | `void showSizeFilterSelector(...)` |  |
| 690-776 | private | `void showCustomSizeDialog(...)` |  |
| 778-794 | private | `LinearLayout buildSizeBoundRow(...)` |  |
| 796-799 | private | `static String formatForUnit(...)` |  |
| 801-803 | private | `static long parseUnitSize(...)` |  |
| 805-818 | private | `String formatTimeSummary(...)` |  |
| 820-826 | private | `String formatCustomTimeRange(...)` |  |
| 828-856 | private | `void showTimeFilterSelector(...)` |  |
| 858-911 | private | `void showCustomTimeDialog(...)` |  |
| 913-947 | private | `void addTimeBoundRow(...)` |  |
| 949-970 | private | `void pickDateTime(...)` |  |
| 973-976 | package | `String formatAdvancedToggleLabel(...)` |  |
| 978-1004 | private | `static void bindCompactInputRow(...)` |  |
| 1006-1021 | private | `void trimSearchDialogVerticalInsets(...)` |  |
| 1023-1028 | private | `void applySearchDialogWidth(...)` |  |
| 1030-1039 | private | `void executeSearch(...)` |  |
| 1042-1042 | package | `final TextView folderView(...)` |  |
| 1043-1043 | package | `final TextView checkingView(...)` |  |
| 1044-1044 | package | `final TextView countView(...)` |  |
| 1045-1045 | package | `final TextView previewView(...)` |  |
| 1047-1052 | package | ` ProgressUi(...)` |  |
| 1055-1107 | private | `ProgressUi buildSearchProgressView(...)` |  |
| 1109-1114 | private | `static String formatElapsedMs(...)` |  |
| 1116-1368 | private | `void executeSearch(...)` |  |
| 1370-1374 | private | `String formatNativeStatus(...)` |  |
| 1376-1388 | private | `void publishSearchHit(...)` |  |
| 1390-1639 | public | `void showSearchResultsDialog(...)` |  |
| 1641-1671 | private | `void showSearchResultRowActions(...)` |  |
| 1673-1695 | private | `void showLocateResultMenu(...)` |  |
| 1697-1705 | private | `void copyTextToClipboard(...)` |  |
| 1713-1904 | private | `void showRefineResultsDialog(...)` | Secondary search scoped to the current result list: file content, name or |
| 1906-1914 | private | `static TextView smallLabel(...)` |  |
| 1916-1928 | private | `void applyRefinement(...)` |  |
| 1930-1940 | public | `void openSearchResultsInPane(...)` |  |
| 1942-2083 | private | `void executeZipSearch(...)` |  |
| 2085-2314 | public | `void showZipSearchResultsDialog(...)` |  |
| 2316-2345 | private | `void showZipResultRowActions(...)` |  |
| 2347-2424 | public | `void showFindInFilesDialog(...)` |  |
| 2426-2472 | private | `void runFindInFiles(...)` |  |
| 2474-2622 | public | `void showXmlSearchDialog(...)` |  |
| 2624-2696 | private | `void runXmlSearch(...)` |  |
| 2699-2699 | package | `final String displayName(...)` |  |
| 2700-2700 | package | `final String fileName(...)` |  |
| 2701-2701 | package | `final String directoryPath(...)` |  |
| 2702-2702 | package | `final List<ContentHit> hits(...)` |  |
| 2704-2714 | package | ` XmlFileGroup(...)` |  |
| 2717-2920 | package | `void showContentHitsDialog(...)` |  |
| 2922-3020 | package | `void openContentHit(...)` |  |
| 3021-3023 | package | `int dp(...)` |  |
