# FileSearchController — 177L  (sha b62af66b80a3)

来源: `mp-ui/src/main/java/io/github/abdu/ui/files/FileSearchController.java` · 成员 39 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 30-30 | package | `MainActivity activity(...)` |  |
| 31-31 | package | `FileSearchDialogChrome dialogChrome(...)` |  |
| 32-32 | package | `FileSearchResultsDialogs resultsDialogs(...)` |  |
| 33-33 | package | `List<File> lastSearchResults(...)` |  |
| 34-34 | package | `File lastSearchStartDir(...)` |  |
| 35-35 | package | `boolean lastSearchIsPane1(...)` |  |
| 36-36 | package | `Parcelable searchResultsScrollState(...)` |  |
| 38-38 | package | `List<ZipEntryInfo> lastZipResults(...)` |  |
| 39-39 | package | `File lastZipFile(...)` |  |
| 40-40 | package | `String lastZipSubPath(...)` |  |
| 42-42 | package | `List<ContentHit> lastXmlHits(...)` |  |
| 43-43 | package | `String lastXmlQuery(...)` |  |
| 44-44 | package | `boolean lastXmlRegex(...)` |  |
| 45-45 | package | `boolean lastXmlMatchCase(...)` |  |
| 46-46 | package | `XmlSearchType lastXmlSearchType(...)` |  |
| 47-47 | package | `boolean lastXmlId2Name(...)` |  |
| 48-48 | package | `boolean lastXmlSubfolders(...)` |  |
| 50-50 | package | `SearchType lastSearchType(...)` |  |
| 52-56 | public | `boolean hasSearchResults(...)` |  |
| 58-60 | public | `File getLastSearchStartDir(...)` |  |
| 62-62 | package | `AlertDialog activeSearchDialog(...)` |  |
| 63-63 | package | `boolean shouldRestoreSearchDialogOnResume(...)` |  |
| 65-71 | public | `void onActivityResume(...)` |  |
| 73-90 | public | `void clearLastSearchResults(...)` |  |
| 92-106 | public | `void showLastSearchResultsDialog(...)` |  |
| 108-112 | package | `public FileSearchController(...)` |  |
| 114-117 | package | `void feedback(...)` |  |
| 119-121 | package | `void feedback(...)` |  |
| 124-128 | package | `String invalidRegexMessage(...)` |  |
| 131-134 | package | `void feedbackInvalidRegex(...)` |  |
| 141-141 | public | `void showSearchDialog(...)` |  |
| 143-145 | public | `void showSearchResultsDialog(...)` |  |
| 147-149 | public | `void openSearchResultsInPane(...)` |  |
| 151-154 | public | `void showZipSearchResultsDialog(...)` |  |
| 156-156 | public | `void showFindInFilesDialog(...)` |  |
| 158-158 | public | `void showXmlSearchDialog(...)` |  |
| 160-162 | package | `void showContentHitsDialog(...)` |  |
| 164-172 | private | `void executeSearch(...)` |  |
| 174-176 | package | `int dp(...)` |  |
