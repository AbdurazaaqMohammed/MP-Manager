# FileSearchController — 2674L  (sha a636589c8b1b)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/FileSearchController.java` · 成员 103 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 125-125 | private | `static final String PREF_SEARCH_MODE(...)` |  |
| 126-126 | private | `static final String PREF_SEARCH_SUBFOLDERS(...)` |  |
| 127-127 | private | `static final String PREF_SEARCH_ADVANCED(...)` |  |
| 128-128 | private | `static final String PREF_SEARCH_SIZE_PRESET(...)` |  |
| 129-129 | private | `static final String PREF_SEARCH_SIZE_MIN(...)` |  |
| 130-130 | private | `static final String PREF_SEARCH_SIZE_MAX(...)` |  |
| 131-131 | private | `static final String PREF_SEARCH_SIZE_EXCL(...)` |  |
| 132-132 | private | `static final String PREF_SEARCH_TIME_PRESET(...)` |  |
| 133-133 | private | `static final String PREF_SEARCH_TIME_MIN(...)` |  |
| 134-134 | private | `static final String PREF_SEARCH_TIME_MAX(...)` |  |
| 135-135 | private | `static final String PREF_SEARCH_CONTENT(...)` |  |
| 136-136 | private | `static final String PREF_SEARCH_MATCH_CASE(...)` |  |
| 137-137 | private | `static final String PREF_SEARCH_CONTENT_REGEX(...)` |  |
| 139-139 | package | `MainActivity activity(...)` |  |
| 140-140 | private | `List<File> lastSearchResults(...)` |  |
| 141-141 | private | `File lastSearchStartDir(...)` |  |
| 142-142 | private | `boolean lastSearchIsPane1(...)` |  |
| 143-143 | private | `Parcelable searchResultsScrollState(...)` |  |
| 145-145 | private | `List<ZipEntryInfo> lastZipResults(...)` |  |
| 146-146 | private | `File lastZipFile(...)` |  |
| 147-147 | private | `String lastZipSubPath(...)` |  |
| 149-149 | package | `List<ContentHit> lastXmlHits(...)` |  |
| 150-150 | package | `String lastXmlQuery(...)` |  |
| 151-151 | private | `boolean lastXmlRegex(...)` |  |
| 152-152 | private | `boolean lastXmlMatchCase(...)` |  |
| 153-153 | private | `XmlSearchType lastXmlSearchType(...)` |  |
| 154-154 | private | `boolean lastXmlId2Name(...)` |  |
| 155-155 | private | `boolean lastXmlSubfolders(...)` |  |
| 157-157 | private | `SearchType lastSearchType(...)` |  |
| 159-163 | public | `boolean hasSearchResults(...)` |  |
| 165-167 | public | `File getLastSearchStartDir(...)` |  |
| 169-169 | package | `AlertDialog activeSearchDialog(...)` |  |
| 170-170 | package | `boolean shouldRestoreSearchDialogOnResume(...)` |  |
| 172-178 | public | `void onActivityResume(...)` |  |
| 180-197 | public | `void clearLastSearchResults(...)` |  |
| 199-213 | public | `void showLastSearchResultsDialog(...)` |  |
| 215-217 | package | `public FileSearchController(...)` |  |
| 219-222 | private | `void feedback(...)` |  |
| 224-226 | private | `void feedback(...)` |  |
| 229-233 | private | `static String invalidRegexMessage(...)` |  |
| 236-239 | private | `void feedbackInvalidRegex(...)` |  |
| 244-262 | public | `void showSearchDialog(...)` |  |
| 265-277 | private | `List<File> selectedSearchItems(...)` |  |
| 279-285 | private | `static Set<String> selectedPaths(...)` |  |
| 287-596 | private | `void showSearchDialogUi(...)` |  |
| 599-599 | package | `void onSelected(...)` |  |
| 603-603 | package | `void onSelected(...)` |  |
| 606-616 | private | `static int nameModeHeaderRes(...)` |  |
| 618-639 | private | `void showNameModeSelector(...)` |  |
| 641-648 | private | `String formatSizeSummary(...)` |  |
| 650-679 | private | `void showSizeFilterSelector(...)` |  |
| 681-753 | private | `void showCustomSizeDialog(...)` |  |
| 755-771 | private | `LinearLayout buildSizeBoundRow(...)` |  |
| 773-776 | private | `static String formatForUnit(...)` |  |
| 778-780 | private | `static long parseUnitSize(...)` |  |
| 782-795 | private | `String formatTimeSummary(...)` |  |
| 797-803 | private | `String formatCustomTimeRange(...)` |  |
| 805-832 | private | `void showTimeFilterSelector(...)` |  |
| 834-886 | private | `void showCustomTimeDialog(...)` |  |
| 888-922 | private | `void addTimeBoundRow(...)` |  |
| 924-945 | private | `void pickDateTime(...)` |  |
| 948-951 | package | `String formatAdvancedToggleLabel(...)` |  |
| 953-979 | private | `static void bindCompactInputRow(...)` |  |
| 981-996 | private | `void trimSearchDialogVerticalInsets(...)` |  |
| 998-1003 | private | `void applySearchDialogWidth(...)` |  |
| 1005-1014 | private | `void executeSearch(...)` |  |
| 1017-1017 | package | `final TextView folderView(...)` |  |
| 1018-1018 | package | `final TextView checkingView(...)` |  |
| 1019-1019 | package | `final TextView countView(...)` |  |
| 1020-1020 | package | `final TextView previewView(...)` |  |
| 1022-1027 | package | ` ProgressUi(...)` |  |
| 1030-1082 | private | `ProgressUi buildSearchProgressView(...)` |  |
| 1084-1089 | private | `static String formatElapsedMs(...)` |  |
| 1091-1340 | private | `void executeSearch(...)` |  |
| 1342-1346 | private | `String formatNativeStatus(...)` |  |
| 1348-1360 | private | `void publishSearchHit(...)` |  |
| 1362-1466 | public | `void showSearchResultsDialog(...)` |  |
| 1469-1472 | private | `record ResultsDialogChrome(...)` |  |
| 1478-1573 | private | `ResultsDialogChrome buildResultsDialogChrome(...)` | Builds the shared results dialog chrome: header, filter field, result |
| 1579-1626 | private | `LinearLayout createResultsRowView(...)` | Builds one result row: icon plus two text lines. Zip rows use a plain |
| 1633-1652 | private | `<T> void addResultsFilterWatcher(...)` | Adds the shared name filter to the results dialog. The base supplier |
| 1655-1663 | private | `void restoreResultsListScrollState(...)` |  |
| 1665-1695 | private | `void showSearchResultRowActions(...)` |  |
| 1697-1718 | private | `void showLocateResultMenu(...)` |  |
| 1720-1728 | private | `void copyTextToClipboard(...)` |  |
| 1736-1927 | private | `void showRefineResultsDialog(...)` | Secondary search scoped to the current result list: file content, name or |
| 1930-1942 | private | `void applyRefinement(...)` |  |
| 1944-1954 | public | `void openSearchResultsInPane(...)` |  |
| 1956-2094 | private | `void executeZipSearch(...)` |  |
| 2096-2177 | public | `void showZipSearchResultsDialog(...)` |  |
| 2179-2208 | private | `void showZipResultRowActions(...)` |  |
| 2210-2287 | public | `void showFindInFilesDialog(...)` |  |
| 2289-2335 | private | `void runFindInFiles(...)` |  |
| 2337-2479 | public | `void showXmlSearchDialog(...)` |  |
| 2481-2553 | private | `void runXmlSearch(...)` |  |
| 2556-2556 | package | `final String displayName(...)` |  |
| 2557-2557 | package | `final String fileName(...)` |  |
| 2558-2558 | package | `final String directoryPath(...)` |  |
| 2559-2559 | package | `final List<ContentHit> hits(...)` |  |
| 2561-2571 | package | ` XmlFileGroup(...)` |  |
| 2574-2576 | private | `void showContentHitsDialog(...)` |  |
| 2578-2670 | package | `void openContentHit(...)` |  |
| 2671-2673 | package | `int dp(...)` |  |
