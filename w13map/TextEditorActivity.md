# TextEditorActivity — 695L  (sha 275625cbc567)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java` · 成员 141 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 122-122 | private | `static final AtomicLong NEXT_TAB_ID(...)` |  |
| 125-125 | package | `final long id(...)` |  |
| 126-126 | package | `String title(...)` |  |
| 127-127 | package | `Uri fileUri(...)` |  |
| 128-128 | package | `File file(...)` |  |
| 129-129 | package | `String pendingSearch(...)` |  |
| 130-130 | package | `boolean pendingSearchRegex(...)` |  |
| 131-131 | package | `boolean pendingSearchMatchCase(...)` |  |
| 132-132 | package | `String rootOriginalPath(...)` |  |
| 133-133 | package | `String zipFilePath(...)` |  |
| 134-134 | package | `String zipEntryPath(...)` |  |
| 135-135 | package | `boolean axml(...)` |  |
| 136-136 | package | `boolean abx(...)` |  |
| 137-137 | package | `String charset(...)` |  |
| 138-138 | package | `List<ResEntry> resEntries(...)` |  |
| 139-139 | package | `StringPoolChunk.Encoding poolEncoding(...)` |  |
| 140-140 | package | `String pendingDecoded(...)` |  |
| 141-141 | package | `String content(...)` |  |
| 142-142 | package | `Content document(...)` |  |
| 143-143 | package | `volatile TextFileEncoding textEncoding(...)` |  |
| 144-144 | package | `volatile TextFileEncoding readEncoding(...)` |  |
| 145-145 | package | `boolean allowLargeText(...)` |  |
| 146-146 | package | `boolean readOnly(...)` |  |
| 147-147 | package | `boolean preserveReadOnlyOnRestore(...)` |  |
| 148-148 | package | `boolean lightweight(...)` |  |
| 149-149 | package | `boolean hasLongLine(...)` |  |
| 150-150 | package | `long fileSize(...)` |  |
| 152-152 | package | `volatile boolean loaded(...)` |  |
| 153-153 | package | `volatile boolean loading(...)` |  |
| 154-154 | package | `volatile boolean loadFailed(...)` |  |
| 155-155 | package | `volatile boolean tailLoading(...)` |  |
| 156-156 | package | `volatile boolean tailIncomplete(...)` |  |
| 157-157 | package | `boolean modified(...)` |  |
| 159-159 | package | `volatile boolean dirtyHold(...)` |  |
| 160-160 | package | `boolean pendingArchiveUpdate(...)` |  |
| 161-161 | package | `String exportedCopyPath(...)` |  |
| 167-167 | package | `volatile int loadToken(...)` | Bumped whenever a load is started or superseded. A background read from |
| 170-170 | package | `DrawerLayout drawerLayout(...)` |  |
| 171-171 | package | `FastScrollerRecyclerView tabsRecyclerView(...)` |  |
| 172-172 | package | `TextTabAdapter tabAdapter(...)` |  |
| 173-173 | package | `ImageButton btnUndo, btnRedo, btnSave, btnWebPreview, btnEdit, btnFile(...)` |  |
| 174-174 | package | `int previewCheckToken(...)` |  |
| 176-176 | package | `Uri currentFileUri(...)` |  |
| 177-177 | package | `File currentFile(...)` |  |
| 178-178 | package | `boolean axml(...)` |  |
| 179-179 | package | `boolean abx(...)` |  |
| 180-180 | package | `boolean manualFinish(...)` |  |
| 181-181 | package | `List<ResEntry> resEntries(...)` |  |
| 183-183 | package | `List<EditorTab> tabs(...)` |  |
| 184-184 | package | `int currentIndex(...)` |  |
| 186-188 | public | `boolean isCurrentTabTailPending(...)` |  |
| 190-192 | public | `boolean isCurrentTabTailIncomplete(...)` |  |
| 194-196 | package | `void syncCurrentBinaryFlags(...)` |  |
| 198-200 | package | `String annotateManifestXml(...)` |  |
| 203-205 | public | `File getCurrentTabFile(...)` |  |
| 208-210 | public | `String getCurrentTabRootOriginalPath(...)` |  |
| 213-213 | package | `Set<String> siblingScannedFolders(...)` |  |
| 214-214 | package | `final int MAX_AUTO_SIBLINGS(...)` |  |
| 216-216 | package | `UnifiedEditorFragment editorFragment(...)` |  |
| 217-217 | package | `TextSessionController.TextSessionsHolder textSessionsHolder(...)` |  |
| 219-221 | package | `TextSessionController.TextSessionsHolder textSessions(...)` |  |
| 223-225 | package | `EditorSession sessionFor(...)` |  |
| 227-229 | package | `void alignSessionText(...)` |  |
| 231-233 | private | `EditorSession existingSessionFor(...)` |  |
| 235-237 | package | `void syncTabDirty(...)` |  |
| 239-241 | private | `void syncAllTabDirty(...)` |  |
| 245-277 | protected | `void onCreate(...)` |  |
| 280-293 | protected | `void onNewIntent(...)` |  |
| 297-303 | protected | `void onThemeChanged(...)` |  |
| 306-308 | protected | `String getMinimizeTitle(...)` |  |
| 311-348 | public | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 351-351 | package | `final List<EditorTab> tabs(...)` |  |
| 352-352 | package | `final int currentIndex(...)` |  |
| 353-353 | package | `final File sessionFile(...)` |  |
| 355-359 | package | ` ParkedTextState(...)` |  |
| 362-368 | package | `public void discard(...)` |  |
| 372-378 | protected | `void onResume(...)` |  |
| 381-391 | protected | `void onStop(...)` |  |
| 393-395 | package | `File sessionFile(...)` |  |
| 397-399 | package | `void persistSession(...)` |  |
| 401-403 | private | `void restoreSession(...)` |  |
| 406-408 | private | `void initViews(...)` |  |
| 410-412 | private | `void initEditorFragment(...)` |  |
| 414-420 | package | `UnifiedEditorFragment getFragment(...)` |  |
| 422-425 | package | `EditorTab getCurrentTab(...)` |  |
| 427-429 | private | `void setupListeners(...)` |  |
| 431-433 | private | `String getTabMinimizeTitle(...)` |  |
| 436-439 | package | `void updateTabsList(...)` |  |
| 442-444 | private | `void updateTitleBar(...)` |  |
| 446-448 | package | `void selectTab(...)` |  |
| 450-452 | package | `void addTabAndOpen(...)` |  |
| 454-456 | package | `void maybeAutoOpenSiblings(...)` |  |
| 458-460 | private | `void handleIntent(...)` |  |
| 462-464 | package | `EditorTab findExistingTab(...)` |  |
| 466-468 | package | `EditorTab findExistingRootTab(...)` |  |
| 471-473 | package | `void loadTabContent(...)` |  |
| 484-484 | package | `final long MAX_TEXT_OPEN_BYTES(...)` |  |
| 486-488 | package | `long tabSize(...)` |  |
| 490-493 | package | `void feedback(...)` |  |
| 495-497 | package | `void feedback(...)` |  |
| 499-501 | package | `void offerLargeFileWarning(...)` |  |
| 503-505 | package | `boolean ensureReadableFile(...)` |  |
| 507-509 | package | `boolean restage(...)` |  |
| 511-513 | package | `long originalSize(...)` |  |
| 515-517 | package | `Content readTabText(...)` |  |
| 519-521 | package | `Content readTabText(...)` |  |
| 523-525 | package | `void markLoadFailed(...)` |  |
| 527-529 | package | `void applyLoadedText(...)` |  |
| 531-534 | package | `void applyLoadedText(...)` |  |
| 537-539 | private | `void saveTabText(...)` |  |
| 541-543 | package | `void saveTabText(...)` |  |
| 545-547 | private | `boolean guardTabWrite(...)` |  |
| 553-555 | package | `void pickSaveCopyDir(...)` |  |
| 557-559 | package | `void pickSaveCopyDir(...)` |  |
| 561-563 | package | `void pickSaveCopyDir(...)` |  |
| 565-568 | package | `void pickSaveCopyDir(...)` |  |
| 573-575 | public | `void updateUndoRedo(...)` |  |
| 578-580 | public | `void onContentModified(...)` |  |
| 583-585 | public | `void onUndoRedoChanged(...)` |  |
| 588-590 | public | `boolean isAxmlMode(...)` |  |
| 593-595 | public | `void onToggleAxmlMode(...)` |  |
| 597-599 | package | `boolean isXmlFile(...)` |  |
| 602-604 | public | `boolean supportsCharset(...)` |  |
| 607-609 | public | `void onCharsetChanged(...)` |  |
| 612-614 | public | `boolean supportsReload(...)` |  |
| 617-619 | public | `boolean supportsAxmlMode(...)` |  |
| 622-624 | public | `void onReloadWithCharset(...)` |  |
| 627-629 | public | `void onReloadRequested(...)` |  |
| 632-634 | public | `TextFileEncoding getTextFileEncoding(...)` |  |
| 636-638 | public | `void changeTextFileEncoding(...)` |  |
| 641-643 | public | `void onCloseRequested(...)` |  |
| 647-649 | public | `void onPreferencesRequested(...)` |  |
| 652-655 | protected | `void onDestroy(...)` |  |
| 659-661 | package | `boolean wasMinimizedFinishForOps(...)` |  |
| 664-667 | public | `void onBackPressed(...)` |  |
| 669-671 | package | `void saveFile(...)` |  |
| 673-675 | package | `void saveButtonFlow(...)` |  |
| 677-679 | package | `void finishWithArchiveResult(...)` |  |
| 681-683 | package | `void saveFile(...)` |  |
| 685-687 | package | `String tabText(...)` |  |
| 690-692 | package | `void updateWebPreviewButtonVisibility(...)` |  |
