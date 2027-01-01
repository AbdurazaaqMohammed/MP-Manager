# FileSearchController — 321L  (sha e14db85efe52)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/FileSearchController.java` · 成员 45 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 126-126 | package | `MainActivity activity(...)` |  |
| 127-127 | package | `FileSearchCriteriaDialogs criteriaDialogs(...)` |  |
| 128-128 | package | `FileSearchDialogChrome dialogChrome(...)` |  |
| 129-129 | package | `FileSearchResultsDialogs resultsDialogs(...)` |  |
| 130-130 | package | `FileSearchZipResultsDialogs zipResultsDialogs(...)` |  |
| 131-131 | private | `final FileSearchEngines engines(...)` |  |
| 132-132 | private | `final FileSearchFindInFilesDialogs findInFiles(...)` |  |
| 133-133 | private | `final XmlSearchDialogs xmlDialogs(...)` |  |
| 134-134 | private | `final FileSearchDialogUi dialogUi(...)` |  |
| 135-135 | package | `List<File> lastSearchResults(...)` |  |
| 136-136 | package | `File lastSearchStartDir(...)` |  |
| 137-137 | package | `boolean lastSearchIsPane1(...)` |  |
| 138-138 | package | `Parcelable searchResultsScrollState(...)` |  |
| 140-140 | package | `List<ZipEntryInfo> lastZipResults(...)` |  |
| 141-141 | package | `File lastZipFile(...)` |  |
| 142-142 | package | `String lastZipSubPath(...)` |  |
| 144-144 | package | `List<ContentHit> lastXmlHits(...)` |  |
| 145-145 | package | `String lastXmlQuery(...)` |  |
| 146-146 | package | `boolean lastXmlRegex(...)` |  |
| 147-147 | package | `boolean lastXmlMatchCase(...)` |  |
| 148-148 | package | `XmlSearchType lastXmlSearchType(...)` |  |
| 149-149 | package | `boolean lastXmlId2Name(...)` |  |
| 150-150 | package | `boolean lastXmlSubfolders(...)` |  |
| 152-152 | package | `SearchType lastSearchType(...)` |  |
| 154-158 | public | `boolean hasSearchResults(...)` |  |
| 160-162 | public | `File getLastSearchStartDir(...)` |  |
| 164-164 | package | `AlertDialog activeSearchDialog(...)` |  |
| 165-165 | package | `boolean shouldRestoreSearchDialogOnResume(...)` |  |
| 167-173 | public | `void onActivityResume(...)` |  |
| 175-192 | public | `void clearLastSearchResults(...)` |  |
| 194-208 | public | `void showLastSearchResultsDialog(...)` |  |
| 210-220 | package | `public FileSearchController(...)` |  |
| 222-225 | package | `void feedback(...)` |  |
| 227-229 | package | `void feedback(...)` |  |
| 232-236 | package | `String invalidRegexMessage(...)` |  |
| 239-242 | package | `void feedbackInvalidRegex(...)` |  |
| 247-265 | public | `void showSearchDialog(...)` |  |
| 268-280 | private | `List<File> selectedSearchItems(...)` |  |
| 283-292 | private | `void executeSearch(...)` |  |
| 295-297 | package | `void executeSearch(...)` |  |
| 299-301 | public | `void showFindInFilesDialog(...)` |  |
| 306-308 | package | `void showContentHitsDialog(...)` |  |
| 310-312 | public | `void showXmlSearchDialog(...)` |  |
| 314-316 | package | `void openContentHit(...)` |  |
| 318-320 | package | `int dp(...)` |  |
