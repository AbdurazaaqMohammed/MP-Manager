# TextEditorActivity — 611L  (sha 94bdc5b0117b)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java` · 成员 141 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 121-121 | private | `static final AtomicLong NEXT_TAB_ID(...)` |  |
| 124-124 | package | `final long id(...)` |  |
| 125-125 | package | `String title(...)` |  |
| 126-126 | package | `Uri fileUri(...)` |  |
| 127-127 | package | `File file(...)` |  |
| 128-128 | package | `String pendingSearch(...)` |  |
| 129-129 | package | `boolean pendingSearchRegex(...)` |  |
| 130-130 | package | `boolean pendingSearchMatchCase(...)` |  |
| 131-131 | package | `String rootOriginalPath(...)` |  |
| 132-132 | package | `String zipFilePath(...)` |  |
| 133-133 | package | `String zipEntryPath(...)` |  |
| 134-134 | package | `boolean axml(...)` |  |
| 135-135 | package | `boolean abx(...)` |  |
| 136-136 | package | `String charset(...)` |  |
| 137-137 | package | `List<ResEntry> resEntries(...)` |  |
| 138-138 | package | `StringPoolChunk.Encoding poolEncoding(...)` |  |
| 139-139 | package | `String pendingDecoded(...)` |  |
| 140-140 | package | `String content(...)` |  |
| 141-141 | package | `Content document(...)` |  |
| 142-142 | package | `volatile TextFileEncoding textEncoding(...)` |  |
| 143-143 | package | `volatile TextFileEncoding readEncoding(...)` |  |
| 144-144 | package | `boolean allowLargeText(...)` |  |
| 145-145 | package | `boolean readOnly(...)` |  |
| 146-146 | package | `boolean preserveReadOnlyOnRestore(...)` |  |
| 147-147 | package | `boolean lightweight(...)` |  |
| 148-148 | package | `boolean hasLongLine(...)` |  |
| 149-149 | package | `long fileSize(...)` |  |
| 151-151 | package | `volatile boolean loaded(...)` |  |
| 152-152 | package | `volatile boolean loading(...)` |  |
| 153-153 | package | `volatile boolean loadFailed(...)` |  |
| 154-154 | package | `volatile boolean tailLoading(...)` |  |
| 155-155 | package | `volatile boolean tailIncomplete(...)` |  |
| 156-156 | package | `boolean modified(...)` |  |
| 158-158 | package | `volatile boolean dirtyHold(...)` |  |
| 159-159 | package | `boolean pendingArchiveUpdate(...)` |  |
| 160-160 | package | `String exportedCopyPath(...)` |  |
| 166-166 | package | `volatile int loadToken(...)` | Bumped whenever a load is started or superseded. A background read from |
| 169-169 | package | `DrawerLayout drawerLayout(...)` |  |
| 170-170 | package | `FastScrollerRecyclerView tabsRecyclerView(...)` |  |
| 171-171 | package | `TextTabAdapter tabAdapter(...)` |  |
| 172-172 | package | `ImageButton btnUndo, btnRedo, btnSave, btnWebPreview, btnEdit, btnFile(...)` |  |
| 173-173 | package | `int previewCheckToken(...)` |  |
| 175-175 | package | `Uri currentFileUri(...)` |  |
| 176-176 | package | `File currentFile(...)` |  |
| 177-177 | package | `boolean axml(...)` |  |
| 178-178 | package | `boolean abx(...)` |  |
| 179-179 | package | `boolean manualFinish(...)` |  |
| 180-180 | package | `List<ResEntry> resEntries(...)` |  |
| 182-182 | package | `List<EditorTab> tabs(...)` |  |
| 183-183 | package | `int currentIndex(...)` |  |
| 185-187 | public | `boolean isCurrentTabTailPending(...)` |  |
| 189-191 | public | `boolean isCurrentTabTailIncomplete(...)` |  |
| 193-195 | package | `void syncCurrentBinaryFlags(...)` |  |
| 197-199 | package | `String annotateManifestXml(...)` |  |
| 202-204 | public | `File getCurrentTabFile(...)` |  |
| 207-209 | public | `String getCurrentTabRootOriginalPath(...)` |  |
| 212-212 | package | `Set<String> siblingScannedFolders(...)` |  |
| 213-213 | package | `final int MAX_AUTO_SIBLINGS(...)` |  |
| 215-215 | package | `UnifiedEditorFragment editorFragment(...)` |  |
| 216-216 | package | `TextSessionController.TextSessionsHolder textSessionsHolder(...)` |  |
| 218-220 | package | `TextSessionController.TextSessionsHolder textSessions(...)` |  |
| 222-224 | package | `EditorSession sessionFor(...)` |  |
| 226-228 | package | `void alignSessionText(...)` |  |
| 230-232 | private | `EditorSession existingSessionFor(...)` |  |
| 234-236 | package | `void syncTabDirty(...)` |  |
| 238-240 | private | `void syncAllTabDirty(...)` |  |
| 243-275 | protected | `void onCreate(...)` |  |
| 278-291 | protected | `void onNewIntent(...)` |  |
| 294-300 | protected | `void onThemeChanged(...)` |  |
| 303-305 | protected | `String getMinimizeTitle(...)` |  |
| 308-345 | public | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 348-348 | package | `final List<EditorTab> tabs(...)` |  |
| 349-349 | package | `final int currentIndex(...)` |  |
| 350-350 | package | `final File sessionFile(...)` |  |
| 352-356 | package | ` ParkedTextState(...)` |  |
| 359-365 | package | `public void discard(...)` |  |
| 369-375 | protected | `void onResume(...)` |  |
| 378-388 | protected | `void onStop(...)` |  |
| 390-392 | package | `File sessionFile(...)` |  |
| 394-396 | package | `void persistSession(...)` |  |
| 398-400 | private | `void restoreSession(...)` |  |
| 402-404 | private | `void initViews(...)` |  |
| 406-408 | private | `void initEditorFragment(...)` |  |
| 410-416 | package | `UnifiedEditorFragment getFragment(...)` |  |
| 418-421 | package | `EditorTab getCurrentTab(...)` |  |
| 423-425 | private | `void setupListeners(...)` |  |
| 427-429 | private | `String getTabMinimizeTitle(...)` |  |
| 431-434 | package | `void updateTabsList(...)` |  |
| 436-438 | private | `void updateTitleBar(...)` |  |
| 440-442 | package | `void selectTab(...)` |  |
| 444-446 | package | `void addTabAndOpen(...)` |  |
| 448-450 | package | `void maybeAutoOpenSiblings(...)` |  |
| 452-454 | private | `void handleIntent(...)` |  |
| 456-458 | package | `EditorTab findExistingTab(...)` |  |
| 460-462 | package | `EditorTab findExistingRootTab(...)` |  |
| 464-466 | package | `void loadTabContent(...)` |  |
| 477-477 | package | `final long MAX_TEXT_OPEN_BYTES(...)` |  |
| 479-481 | package | `long tabSize(...)` |  |
| 482-482 | package | `void feedback(...)` |  |
| 483-483 | package | `void feedback(...)` |  |
| 484-484 | package | `void offerLargeFileWarning(...)` |  |
| 485-485 | package | `boolean ensureReadableFile(...)` |  |
| 486-486 | package | `boolean restage(...)` |  |
| 487-487 | package | `void markLoadFailed(...)` |  |
| 488-488 | package | `void applyLoadedText(...)` |  |
| 489-489 | package | `void applyLoadedText(...)` |  |
| 490-490 | private | `void saveTabText(...)` |  |
| 491-491 | package | `void saveTabText(...)` |  |
| 492-492 | private | `boolean guardTabWrite(...)` |  |
| 493-493 | package | `void pickSaveCopyDir(...)` |  |
| 494-494 | package | `void pickSaveCopyDir(...)` |  |
| 495-495 | package | `void pickSaveCopyDir(...)` |  |
| 496-496 | package | `void pickSaveCopyDir(...)` |  |
| 497-497 | package | `void saveFile(...)` |  |
| 498-498 | package | `void saveButtonFlow(...)` |  |
| 499-499 | package | `void finishWithArchiveResult(...)` |  |
| 500-500 | package | `void saveFile(...)` |  |
| 501-501 | package | `String tabText(...)` |  |
| 502-502 | package | `void updateWebPreviewButtonVisibility(...)` |  |
| 504-506 | package | `long originalSize(...)` |  |
| 508-510 | package | `Content readTabText(...)` |  |
| 512-514 | package | `Content readTabText(...)` |  |
| 516-518 | public | `void updateUndoRedo(...)` |  |
| 521-523 | public | `void onContentModified(...)` |  |
| 526-528 | public | `void onUndoRedoChanged(...)` |  |
| 531-533 | public | `boolean isAxmlMode(...)` |  |
| 536-538 | public | `void onToggleAxmlMode(...)` |  |
| 540-542 | package | `boolean isXmlFile(...)` |  |
| 545-547 | public | `boolean supportsCharset(...)` |  |
| 550-552 | public | `void onCharsetChanged(...)` |  |
| 555-557 | public | `boolean supportsReload(...)` |  |
| 560-562 | public | `boolean supportsAxmlMode(...)` |  |
| 565-567 | public | `void onReloadWithCharset(...)` |  |
| 570-572 | public | `void onReloadRequested(...)` |  |
| 575-577 | public | `TextFileEncoding getTextFileEncoding(...)` |  |
| 579-581 | public | `void changeTextFileEncoding(...)` |  |
| 584-586 | public | `void onCloseRequested(...)` |  |
| 589-591 | public | `void onPreferencesRequested(...)` |  |
| 594-597 | protected | `void onDestroy(...)` |  |
| 601-603 | package | `boolean wasMinimizedFinishForOps(...)` |  |
| 606-609 | public | `void onBackPressed(...)` |  |
