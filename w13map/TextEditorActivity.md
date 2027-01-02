# TextEditorActivity — 2863L  (sha 630d4b1859cd)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java` · 成员 188 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 128-128 | private | `static final AtomicLong NEXT_TAB_ID(...)` |  |
| 131-131 | package | `final long id(...)` |  |
| 132-132 | package | `String title(...)` |  |
| 133-133 | package | `Uri fileUri(...)` |  |
| 134-134 | package | `File file(...)` |  |
| 135-135 | package | `String pendingSearch(...)` |  |
| 136-136 | package | `boolean pendingSearchRegex(...)` |  |
| 137-137 | package | `boolean pendingSearchMatchCase(...)` |  |
| 138-138 | package | `String rootOriginalPath(...)` |  |
| 139-139 | package | `String zipFilePath(...)` |  |
| 140-140 | package | `String zipEntryPath(...)` |  |
| 141-141 | package | `boolean axml(...)` |  |
| 142-142 | package | `boolean abx(...)` |  |
| 143-143 | package | `String charset(...)` |  |
| 144-144 | package | `List<ResEntry> resEntries(...)` |  |
| 145-145 | package | `StringPoolChunk.Encoding poolEncoding(...)` |  |
| 146-146 | package | `String pendingDecoded(...)` |  |
| 147-147 | package | `String content(...)` |  |
| 148-148 | package | `Content document(...)` |  |
| 149-149 | package | `volatile TextFileEncoding textEncoding(...)` |  |
| 150-150 | package | `volatile TextFileEncoding readEncoding(...)` |  |
| 151-151 | package | `boolean allowLargeText(...)` |  |
| 152-152 | package | `boolean readOnly(...)` |  |
| 153-153 | package | `boolean preserveReadOnlyOnRestore(...)` |  |
| 154-154 | package | `boolean lightweight(...)` |  |
| 155-155 | package | `boolean hasLongLine(...)` |  |
| 156-156 | package | `long fileSize(...)` |  |
| 158-158 | package | `volatile boolean loaded(...)` |  |
| 159-159 | package | `volatile boolean loading(...)` |  |
| 160-160 | package | `volatile boolean loadFailed(...)` |  |
| 161-161 | package | `volatile boolean tailLoading(...)` |  |
| 162-162 | package | `volatile boolean tailIncomplete(...)` |  |
| 163-163 | package | `boolean modified(...)` |  |
| 165-165 | package | `volatile boolean dirtyHold(...)` |  |
| 166-166 | package | `boolean pendingArchiveUpdate(...)` |  |
| 167-167 | package | `String exportedCopyPath(...)` |  |
| 173-173 | package | `volatile int loadToken(...)` | Bumped whenever a load is started or superseded. A background read from |
| 176-176 | package | `DrawerLayout drawerLayout(...)` |  |
| 177-177 | package | `FastScrollerRecyclerView tabsRecyclerView(...)` |  |
| 178-178 | package | `TextTabAdapter tabAdapter(...)` |  |
| 179-179 | package | `ImageButton btnUndo, btnRedo, btnSave, btnWebPreview, btnEdit, btnFile(...)` |  |
| 180-180 | package | `int previewCheckToken(...)` |  |
| 182-182 | package | `Uri currentFileUri(...)` |  |
| 183-183 | package | `File currentFile(...)` |  |
| 184-184 | package | `boolean axml(...)` |  |
| 185-185 | package | `boolean abx(...)` |  |
| 186-186 | package | `boolean manualFinish(...)` |  |
| 187-187 | package | `List<ResEntry> resEntries(...)` |  |
| 189-189 | package | `List<EditorTab> tabs(...)` |  |
| 190-190 | package | `int currentIndex(...)` |  |
| 192-195 | public | `boolean isCurrentTabTailPending(...)` |  |
| 197-200 | public | `boolean isCurrentTabTailIncomplete(...)` |  |
| 202-207 | package | `void syncCurrentBinaryFlags(...)` |  |
| 209-211 | package | `String annotateManifestXml(...)` |  |
| 214-219 | public | `File getCurrentTabFile(...)` |  |
| 222-227 | public | `String getCurrentTabRootOriginalPath(...)` |  |
| 230-230 | package | `Set<String> siblingScannedFolders(...)` |  |
| 231-231 | package | `final int MAX_AUTO_SIBLINGS(...)` |  |
| 233-233 | package | `UnifiedEditorFragment editorFragment(...)` |  |
| 235-235 | private | `final ExecutorService sessionWriter(...)` |  |
| 236-236 | package | `TextSessionController.TextSessionsHolder textSessionsHolder(...)` |  |
| 238-244 | package | `TextSessionController.TextSessionsHolder textSessions(...)` |  |
| 246-248 | package | `boolean wasMinimizedFinishForOps(...)` |  |
| 250-262 | package | `EditorSession sessionFor(...)` |  |
| 264-275 | package | `void alignSessionText(...)` |  |
| 277-283 | private | `EditorSession existingSessionFor(...)` |  |
| 285-290 | package | `void syncTabDirty(...)` |  |
| 292-294 | private | `void syncAllTabDirty(...)` |  |
| 297-325 | protected | `void onCreate(...)` |  |
| 328-342 | protected | `void onNewIntent(...)` |  |
| 346-352 | protected | `void onThemeChanged(...)` |  |
| 355-357 | protected | `String getMinimizeTitle(...)` |  |
| 360-400 | public | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 403-409 | protected | `void onResume(...)` |  |
| 412-422 | protected | `void onStop(...)` |  |
| 424-430 | private | `String sessionSource(...)` |  |
| 432-435 | private | `String sessionSourceKey(...)` |  |
| 437-441 | package | `File sessionFile(...)` |  |
| 443-445 | private | `TextSessionRepository sessionStore(...)` |  |
| 447-515 | package | `void persistSession(...)` |  |
| 517-522 | private | `static TextSessionRecord.Tab withContent(...)` |  |
| 524-536 | private | `void restoreSession(...)` |  |
| 538-576 | private | `TextSessionRecord readLegacySession(...)` |  |
| 578-621 | private | `void applySessionRecord(...)` |  |
| 623-643 | private | `void initViews(...)` |  |
| 645-656 | private | `void initEditorFragment(...)` |  |
| 658-664 | package | `UnifiedEditorFragment getFragment(...)` |  |
| 666-669 | package | `EditorTab getCurrentTab(...)` |  |
| 671-725 | private | `void setupListeners(...)` |  |
| 727-743 | private | `String getTabMinimizeTitle(...)` |  |
| 745-748 | package | `void updateTabsList(...)` |  |
| 750-752 | private | `String getTabLabel(...)` |  |
| 754-758 | private | `void updateTitleBar(...)` |  |
| 760-811 | package | `void selectTab(...)` |  |
| 813-818 | package | `void addTabAndOpen(...)` |  |
| 826-910 | package | `void maybeAutoOpenSiblings(...)` | Opens the other text files in the same folder as silent tabs in the |
| 912-1067 | private | `void handleIntent(...)` |  |
| 1069-1080 | private | `String resolveTitle(...)` |  |
| 1082-1088 | package | `EditorTab findExistingTab(...)` |  |
| 1090-1096 | package | `EditorTab findExistingRootTab(...)` |  |
| 1098-1202 | package | `void offerLargeFileWarning(...)` |  |
| 1204-1288 | package | `void loadTabContent(...)` |  |
| 1299-1299 | package | `final long MAX_TEXT_OPEN_BYTES(...)` |  |
| 1301-1316 | package | `long tabSize(...)` |  |
| 1318-1321 | package | `void feedback(...)` |  |
| 1323-1325 | package | `void feedback(...)` |  |
| 1327-1329 | package | `void applyDialogChrome(...)` |  |
| 1331-1342 | package | `boolean ensureReadableFile(...)` |  |
| 1344-1354 | package | `boolean restage(...)` |  |
| 1356-1362 | package | `long originalSize(...)` |  |
| 1369-1371 | package | `Content readTabText(...)` | never becomes an empty-but-loaded tab, which is what left the |
| 1373-1437 | package | `Content readTabText(...)` |  |
| 1439-1454 | private | `Content readStreamAsContent(...)` |  |
| 1461-1480 | package | `void markLoadFailed(...)` | Records a failed load without marking the tab loaded, so selecting it again |
| 1482-1484 | package | `void applyLoadedText(...)` |  |
| 1486-1489 | package | `void applyLoadedText(...)` |  |
| 1491-1520 | private | `void closeTab(...)` |  |
| 1522-1524 | private | `void saveTabText(...)` |  |
| 1526-1537 | package | `void saveTabText(...)` |  |
| 1539-1545 | private | `boolean guardTabWrite(...)` |  |
| 1548-1576 | private | `void saveTabTextAuthorized(...)` |  |
| 1578-1587 | private | `void writeTabText(...)` |  |
| 1589-1592 | private | `boolean requiresBackgroundWrite(...)` |  |
| 1594-1594 | private | `static final int BACKGROUND_WRITE_CHARS(...)` |  |
| 1596-1613 | private | `void runWriteAsync(...)` |  |
| 1615-1617 | private | `void doWriteTabText(...)` |  |
| 1619-1697 | private | `void doWriteTabText(...)` |  |
| 1699-1742 | private | `void runPlainRepoSave(...)` |  |
| 1744-1754 | private | `void applyPlainRepoSaveResultUi(...)` |  |
| 1756-1766 | private | `void markSessionSavedForText(...)` |  |
| 1776-1805 | private | `boolean handleSaveFailureElevated(...)` | The direct write failed (read-only grant from a sharing app, or a |
| 1813-1845 | private | `void showSaveFallbackDialog(...)` | Explains why a direct save is impossible and offers ways out: save a |
| 1848-1850 | package | `void pickSaveCopyDir(...)` |  |
| 1852-1854 | package | `void pickSaveCopyDir(...)` |  |
| 1856-1858 | package | `void pickSaveCopyDir(...)` |  |
| 1860-1951 | package | `void pickSaveCopyDir(...)` |  |
| 1953-1958 | private | `static Charset resolveTabCharset(...)` |  |
| 1960-1966 | private | `byte[] encodeTabPayload(...)` |  |
| 1968-1970 | package | `String tabText(...)` |  |
| 1972-1974 | private | `void writeTabPayload(...)` |  |
| 1976-1979 | private | `void writeTabPayload(...)` |  |
| 1981-1984 | private | `boolean canEncode(...)` |  |
| 1986-1995 | private | `boolean canEncode(...)` |  |
| 1997-1999 | private | `void saveTabTextRoot(...)` |  |
| 2001-2022 | private | `void saveTabTextRoot(...)` |  |
| 2024-2026 | private | `void saveTabTextRootInline(...)` |  |
| 2028-2087 | private | `void saveTabTextRootInline(...)` |  |
| 2089-2099 | private | `boolean originalKnownNonEmpty(...)` |  |
| 2101-2103 | private | `void doRootWriteBack(...)` |  |
| 2105-2122 | private | `void doRootWriteBack(...)` |  |
| 2124-2127 | private | `void removeTabRef(...)` |  |
| 2134-2146 | private | `void discardTabChanges(...)` | The user chose "don't save": drop the unsaved snapshot, otherwise |
| 2148-2178 | private | `void removeTab(...)` |  |
| 2180-2183 | public | `void updateUndoRedo(...)` |  |
| 2186-2200 | public | `void onContentModified(...)` |  |
| 2203-2215 | public | `void onUndoRedoChanged(...)` |  |
| 2218-2221 | public | `boolean isAxmlMode(...)` |  |
| 2224-2239 | public | `void onToggleAxmlMode(...)` |  |
| 2241-2251 | package | `boolean isXmlFile(...)` |  |
| 2253-2256 | public | `boolean supportsCharset(...)` |  |
| 2259-2262 | public | `void onCharsetChanged(...)` |  |
| 2265-2268 | public | `boolean supportsReload(...)` |  |
| 2271-2274 | public | `boolean supportsAxmlMode(...)` |  |
| 2277-2283 | private | `static TextFileEncoding findEncoding(...)` |  |
| 2286-2290 | public | `void onReloadWithCharset(...)` |  |
| 2293-2295 | public | `void onReloadRequested(...)` |  |
| 2297-2321 | private | `void reloadCurrentTab(...)` |  |
| 2323-2338 | private | `void completeSaveAndExitResult(...)` |  |
| 2341-2344 | public | `TextFileEncoding getTextFileEncoding(...)` |  |
| 2346-2373 | public | `void changeTextFileEncoding(...)` |  |
| 2375-2419 | private | `void reloadWithEncoding(...)` |  |
| 2422-2456 | public | `void onCloseRequested(...)` |  |
| 2458-2474 | private | `boolean consumePendingArchiveUpdate(...)` |  |
| 2477-2479 | public | `void onPreferencesRequested(...)` |  |
| 2482-2521 | protected | `void onDestroy(...)` |  |
| 2524-2530 | public | `void onBackPressed(...)` |  |
| 2532-2548 | private | `void backupForSave(...)` |  |
| 2550-2556 | package | `void saveFile(...)` |  |
| 2558-2572 | package | `void saveButtonFlow(...)` |  |
| 2574-2589 | package | `void finishWithArchiveResult(...)` |  |
| 2591-2614 | package | `void saveFile(...)` |  |
| 2617-2621 | private | `void savePlainDocument(...)` |  |
| 2623-2739 | private | `void savePlainDocumentAuthorized(...)` |  |
| 2741-2753 | private | `String resolveTabEffectiveName(...)` |  |
| 2755-2759 | private | `CharSequence resolveTabSample(...)` |  |
| 2761-2803 | package | `void updateWebPreviewButtonVisibility(...)` |  |
| 2805-2828 | private | `void previewCurrentHtmlTab(...)` |  |
| 2830-2862 | private | `void launchWebPreviewForTab(...)` |  |
