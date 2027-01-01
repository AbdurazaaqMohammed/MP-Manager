# TextEditorActivity — 553L  (sha f8760fba246f)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java` · 成员 136 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 308-308 | public | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 311-317 | protected | `void onResume(...)` |  |
| 320-330 | protected | `void onStop(...)` |  |
| 332-334 | package | `File sessionFile(...)` |  |
| 336-338 | package | `void persistSession(...)` |  |
| 340-342 | private | `void restoreSession(...)` |  |
| 344-346 | private | `void initViews(...)` |  |
| 348-350 | private | `void initEditorFragment(...)` |  |
| 352-358 | package | `UnifiedEditorFragment getFragment(...)` |  |
| 360-363 | package | `EditorTab getCurrentTab(...)` |  |
| 365-367 | private | `void setupListeners(...)` |  |
| 369-371 | private | `String getTabMinimizeTitle(...)` |  |
| 373-376 | package | `void updateTabsList(...)` |  |
| 378-380 | private | `void updateTitleBar(...)` |  |
| 382-384 | package | `void selectTab(...)` |  |
| 386-388 | package | `void addTabAndOpen(...)` |  |
| 390-392 | package | `void maybeAutoOpenSiblings(...)` |  |
| 394-396 | private | `void handleIntent(...)` |  |
| 398-400 | package | `EditorTab findExistingTab(...)` |  |
| 402-404 | package | `EditorTab findExistingRootTab(...)` |  |
| 406-408 | package | `void loadTabContent(...)` |  |
| 419-419 | package | `final long MAX_TEXT_OPEN_BYTES(...)` |  |
| 421-423 | package | `long tabSize(...)` |  |
| 424-424 | package | `void feedback(...)` |  |
| 425-425 | package | `void feedback(...)` |  |
| 426-426 | package | `void offerLargeFileWarning(...)` |  |
| 427-427 | package | `boolean ensureReadableFile(...)` |  |
| 428-428 | package | `boolean restage(...)` |  |
| 429-429 | package | `void markLoadFailed(...)` |  |
| 430-430 | package | `void applyLoadedText(...)` |  |
| 431-431 | package | `void applyLoadedText(...)` |  |
| 432-432 | private | `void saveTabText(...)` |  |
| 433-433 | package | `void saveTabText(...)` |  |
| 434-434 | private | `boolean guardTabWrite(...)` |  |
| 435-435 | package | `void pickSaveCopyDir(...)` |  |
| 436-436 | package | `void pickSaveCopyDir(...)` |  |
| 437-437 | package | `void pickSaveCopyDir(...)` |  |
| 438-438 | package | `void pickSaveCopyDir(...)` |  |
| 439-439 | package | `void saveFile(...)` |  |
| 440-440 | package | `void saveButtonFlow(...)` |  |
| 441-441 | package | `void finishWithArchiveResult(...)` |  |
| 442-442 | package | `void saveFile(...)` |  |
| 443-443 | package | `String tabText(...)` |  |
| 444-444 | package | `void updateWebPreviewButtonVisibility(...)` |  |
| 446-448 | package | `long originalSize(...)` |  |
| 450-452 | package | `Content readTabText(...)` |  |
| 454-456 | package | `Content readTabText(...)` |  |
| 458-460 | public | `void updateUndoRedo(...)` |  |
| 463-465 | public | `void onContentModified(...)` |  |
| 468-470 | public | `void onUndoRedoChanged(...)` |  |
| 473-475 | public | `boolean isAxmlMode(...)` |  |
| 478-480 | public | `void onToggleAxmlMode(...)` |  |
| 482-484 | package | `boolean isXmlFile(...)` |  |
| 487-489 | public | `boolean supportsCharset(...)` |  |
| 492-494 | public | `void onCharsetChanged(...)` |  |
| 497-499 | public | `boolean supportsReload(...)` |  |
| 502-504 | public | `boolean supportsAxmlMode(...)` |  |
| 507-509 | public | `void onReloadWithCharset(...)` |  |
| 512-514 | public | `void onReloadRequested(...)` |  |
| 517-519 | public | `TextFileEncoding getTextFileEncoding(...)` |  |
| 521-523 | public | `void changeTextFileEncoding(...)` |  |
| 526-528 | public | `void onCloseRequested(...)` |  |
| 531-533 | public | `void onPreferencesRequested(...)` |  |
| 536-539 | protected | `void onDestroy(...)` |  |
| 543-545 | package | `boolean wasMinimizedFinishForOps(...)` |  |
| 548-551 | public | `void onBackPressed(...)` |  |
