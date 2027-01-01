# FileSearchController — 1080L  (sha 122eea604cea)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/FileSearchController.java` · 成员 63 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 140-140 | package | `FileSearchCriteriaDialogs criteriaDialogs(...)` |  |
| 141-141 | package | `FileSearchDialogChrome dialogChrome(...)` |  |
| 142-142 | package | `FileSearchResultsDialogs resultsDialogs(...)` |  |
| 143-143 | package | `FileSearchZipResultsDialogs zipResultsDialogs(...)` |  |
| 144-144 | private | `final FileSearchEngines engines(...)` |  |
| 145-145 | package | `List<File> lastSearchResults(...)` |  |
| 146-146 | package | `File lastSearchStartDir(...)` |  |
| 147-147 | package | `boolean lastSearchIsPane1(...)` |  |
| 148-148 | package | `Parcelable searchResultsScrollState(...)` |  |
| 150-150 | package | `List<ZipEntryInfo> lastZipResults(...)` |  |
| 151-151 | package | `File lastZipFile(...)` |  |
| 152-152 | package | `String lastZipSubPath(...)` |  |
| 154-154 | package | `List<ContentHit> lastXmlHits(...)` |  |
| 155-155 | package | `String lastXmlQuery(...)` |  |
| 156-156 | private | `boolean lastXmlRegex(...)` |  |
| 157-157 | private | `boolean lastXmlMatchCase(...)` |  |
| 158-158 | private | `XmlSearchType lastXmlSearchType(...)` |  |
| 159-159 | private | `boolean lastXmlId2Name(...)` |  |
| 160-160 | private | `boolean lastXmlSubfolders(...)` |  |
| 162-162 | package | `SearchType lastSearchType(...)` |  |
| 164-168 | public | `boolean hasSearchResults(...)` |  |
| 170-172 | public | `File getLastSearchStartDir(...)` |  |
| 174-174 | package | `AlertDialog activeSearchDialog(...)` |  |
| 175-175 | package | `boolean shouldRestoreSearchDialogOnResume(...)` |  |
| 177-183 | public | `void onActivityResume(...)` |  |
| 185-202 | public | `void clearLastSearchResults(...)` |  |
| 204-218 | public | `void showLastSearchResultsDialog(...)` |  |
| 220-227 | package | `public FileSearchController(...)` |  |
| 229-232 | package | `void feedback(...)` |  |
| 234-236 | package | `void feedback(...)` |  |
| 239-243 | package | `String invalidRegexMessage(...)` |  |
| 246-249 | package | `void feedbackInvalidRegex(...)` |  |
| 254-272 | public | `void showSearchDialog(...)` |  |
| 275-287 | private | `List<File> selectedSearchItems(...)` |  |
| 289-598 | private | `void showSearchDialogUi(...)` |  |
| 600-609 | private | `void executeSearch(...)` |  |
| 612-614 | package | `void executeSearch(...)` |  |
| 616-693 | public | `void showFindInFilesDialog(...)` |  |
| 695-741 | private | `void runFindInFiles(...)` |  |
| 743-885 | public | `void showXmlSearchDialog(...)` |  |
| 887-959 | private | `void runXmlSearch(...)` |  |
| 962-962 | package | `final String displayName(...)` |  |
| 963-963 | package | `final String fileName(...)` |  |
| 964-964 | package | `final String directoryPath(...)` |  |
| 965-965 | package | `final List<ContentHit> hits(...)` |  |
| 967-977 | package | ` XmlFileGroup(...)` |  |
| 980-982 | private | `void showContentHitsDialog(...)` |  |
| 984-1076 | package | `void openContentHit(...)` |  |
| 1077-1079 | package | `int dp(...)` |  |
