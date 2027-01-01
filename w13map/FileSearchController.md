# FileSearchController — 959L  (sha 87fa75af1bde)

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
| 145-145 | private | `final FileSearchFindInFilesDialogs findInFiles(...)` |  |
| 146-146 | package | `List<File> lastSearchResults(...)` |  |
| 147-147 | package | `File lastSearchStartDir(...)` |  |
| 148-148 | package | `boolean lastSearchIsPane1(...)` |  |
| 149-149 | package | `Parcelable searchResultsScrollState(...)` |  |
| 151-151 | package | `List<ZipEntryInfo> lastZipResults(...)` |  |
| 152-152 | package | `File lastZipFile(...)` |  |
| 153-153 | package | `String lastZipSubPath(...)` |  |
| 155-155 | package | `List<ContentHit> lastXmlHits(...)` |  |
| 156-156 | package | `String lastXmlQuery(...)` |  |
| 157-157 | private | `boolean lastXmlRegex(...)` |  |
| 158-158 | private | `boolean lastXmlMatchCase(...)` |  |
| 159-159 | private | `XmlSearchType lastXmlSearchType(...)` |  |
| 160-160 | private | `boolean lastXmlId2Name(...)` |  |
| 161-161 | private | `boolean lastXmlSubfolders(...)` |  |
| 163-163 | package | `SearchType lastSearchType(...)` |  |
| 165-169 | public | `boolean hasSearchResults(...)` |  |
| 171-173 | public | `File getLastSearchStartDir(...)` |  |
| 175-175 | package | `AlertDialog activeSearchDialog(...)` |  |
| 176-176 | package | `boolean shouldRestoreSearchDialogOnResume(...)` |  |
| 178-184 | public | `void onActivityResume(...)` |  |
| 186-203 | public | `void clearLastSearchResults(...)` |  |
| 205-219 | public | `void showLastSearchResultsDialog(...)` |  |
| 221-229 | package | `public FileSearchController(...)` |  |
| 231-234 | package | `void feedback(...)` |  |
| 236-238 | package | `void feedback(...)` |  |
| 241-245 | package | `String invalidRegexMessage(...)` |  |
| 248-251 | package | `void feedbackInvalidRegex(...)` |  |
| 256-274 | public | `void showSearchDialog(...)` |  |
| 277-289 | private | `List<File> selectedSearchItems(...)` |  |
| 291-600 | private | `void showSearchDialogUi(...)` |  |
| 602-611 | private | `void executeSearch(...)` |  |
| 614-616 | package | `void executeSearch(...)` |  |
| 618-620 | public | `void showFindInFilesDialog(...)` |  |
| 622-764 | public | `void showXmlSearchDialog(...)` |  |
| 766-838 | private | `void runXmlSearch(...)` |  |
| 841-841 | package | `final String displayName(...)` |  |
| 842-842 | package | `final String fileName(...)` |  |
| 843-843 | package | `final String directoryPath(...)` |  |
| 844-844 | package | `final List<ContentHit> hits(...)` |  |
| 846-856 | package | ` XmlFileGroup(...)` |  |
| 859-861 | package | `void showContentHitsDialog(...)` |  |
| 863-955 | package | `void openContentHit(...)` |  |
| 956-958 | package | `int dp(...)` |  |
