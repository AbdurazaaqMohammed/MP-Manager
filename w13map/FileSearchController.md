# FileSearchController — 1574L  (sha 9cfbae94b36a)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/FileSearchController.java` · 成员 73 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 140-140 | private | `final FileSearchCriteriaDialogs criteriaDialogs(...)` |  |
| 141-141 | private | `final FileSearchDialogChrome dialogChrome(...)` |  |
| 142-142 | private | `final FileSearchResultsDialogs resultsDialogs(...)` |  |
| 143-143 | private | `final FileSearchZipResultsDialogs zipResultsDialogs(...)` |  |
| 144-144 | package | `List<File> lastSearchResults(...)` |  |
| 145-145 | package | `File lastSearchStartDir(...)` |  |
| 146-146 | package | `boolean lastSearchIsPane1(...)` |  |
| 147-147 | package | `Parcelable searchResultsScrollState(...)` |  |
| 149-149 | package | `List<ZipEntryInfo> lastZipResults(...)` |  |
| 150-150 | package | `File lastZipFile(...)` |  |
| 151-151 | package | `String lastZipSubPath(...)` |  |
| 153-153 | package | `List<ContentHit> lastXmlHits(...)` |  |
| 154-154 | package | `String lastXmlQuery(...)` |  |
| 155-155 | private | `boolean lastXmlRegex(...)` |  |
| 156-156 | private | `boolean lastXmlMatchCase(...)` |  |
| 157-157 | private | `XmlSearchType lastXmlSearchType(...)` |  |
| 158-158 | private | `boolean lastXmlId2Name(...)` |  |
| 159-159 | private | `boolean lastXmlSubfolders(...)` |  |
| 161-161 | package | `SearchType lastSearchType(...)` |  |
| 163-167 | public | `boolean hasSearchResults(...)` |  |
| 169-171 | public | `File getLastSearchStartDir(...)` |  |
| 173-173 | package | `AlertDialog activeSearchDialog(...)` |  |
| 174-174 | package | `boolean shouldRestoreSearchDialogOnResume(...)` |  |
| 176-182 | public | `void onActivityResume(...)` |  |
| 184-201 | public | `void clearLastSearchResults(...)` |  |
| 203-217 | public | `void showLastSearchResultsDialog(...)` |  |
| 219-225 | package | `public FileSearchController(...)` |  |
| 227-230 | package | `void feedback(...)` |  |
| 232-234 | package | `void feedback(...)` |  |
| 237-241 | package | `String invalidRegexMessage(...)` |  |
| 244-247 | private | `void feedbackInvalidRegex(...)` |  |
| 252-270 | public | `void showSearchDialog(...)` |  |
| 273-285 | private | `List<File> selectedSearchItems(...)` |  |
| 287-293 | private | `static Set<String> selectedPaths(...)` |  |
| 295-604 | private | `void showSearchDialogUi(...)` |  |
| 606-615 | private | `void executeSearch(...)` |  |
| 618-618 | package | `final TextView folderView(...)` |  |
| 619-619 | package | `final TextView checkingView(...)` |  |
| 620-620 | package | `final TextView countView(...)` |  |
| 621-621 | package | `final TextView previewView(...)` |  |
| 623-628 | package | ` ProgressUi(...)` |  |
| 631-683 | private | `ProgressUi buildSearchProgressView(...)` |  |
| 685-690 | private | `static String formatElapsedMs(...)` |  |
| 692-941 | private | `void executeSearch(...)` |  |
| 943-947 | private | `String formatNativeStatus(...)` |  |
| 949-961 | private | `void publishSearchHit(...)` |  |
| 969-1107 | private | `void executeZipSearch(...)` |  |
| 1110-1187 | public | `void showFindInFilesDialog(...)` |  |
| 1189-1235 | private | `void runFindInFiles(...)` |  |
| 1237-1379 | public | `void showXmlSearchDialog(...)` |  |
| 1381-1453 | private | `void runXmlSearch(...)` |  |
| 1456-1456 | package | `final String displayName(...)` |  |
| 1457-1457 | package | `final String fileName(...)` |  |
| 1458-1458 | package | `final String directoryPath(...)` |  |
| 1459-1459 | package | `final List<ContentHit> hits(...)` |  |
| 1461-1471 | package | ` XmlFileGroup(...)` |  |
| 1474-1476 | private | `void showContentHitsDialog(...)` |  |
| 1478-1570 | package | `void openContentHit(...)` |  |
| 1571-1573 | package | `int dp(...)` |  |
