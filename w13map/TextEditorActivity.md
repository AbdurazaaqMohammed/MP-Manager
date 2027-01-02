# TextEditorActivity — 576L  (sha 0462251d296b)

来源: `mp-ui/src/main/java/io/github/abdu/ui/editor/text/TextEditorActivity.java` · 成员 123 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 57-57 | private | `static final AtomicLong NEXT_TAB_ID(...)` |  |
| 60-60 | package | `final long id(...)` |  |
| 61-61 | package | `String title(...)` |  |
| 62-62 | package | `Uri fileUri(...)` |  |
| 63-63 | package | `File file(...)` |  |
| 64-64 | package | `String pendingSearch(...)` |  |
| 65-65 | package | `boolean pendingSearchRegex(...)` |  |
| 66-66 | package | `boolean pendingSearchMatchCase(...)` |  |
| 67-67 | package | `String rootOriginalPath(...)` |  |
| 68-68 | package | `String zipFilePath(...)` |  |
| 69-69 | package | `String zipEntryPath(...)` |  |
| 70-70 | package | `boolean axml(...)` |  |
| 71-71 | package | `boolean abx(...)` |  |
| 72-72 | package | `String charset(...)` |  |
| 73-73 | package | `List<ResEntry> resEntries(...)` |  |
| 74-74 | package | `StringPoolChunk.Encoding poolEncoding(...)` |  |
| 75-75 | package | `String pendingDecoded(...)` |  |
| 76-76 | package | `String content(...)` |  |
| 77-77 | package | `Content document(...)` |  |
| 78-78 | package | `volatile TextFileEncoding textEncoding(...)` |  |
| 79-79 | package | `volatile TextFileEncoding readEncoding(...)` |  |
| 80-80 | package | `boolean allowLargeText(...)` |  |
| 81-81 | package | `boolean readOnly(...)` |  |
| 82-82 | package | `boolean preserveReadOnlyOnRestore(...)` |  |
| 83-83 | package | `boolean lightweight(...)` |  |
| 84-84 | package | `boolean hasLongLine(...)` |  |
| 85-85 | package | `long fileSize(...)` |  |
| 87-87 | package | `volatile boolean loaded(...)` |  |
| 88-88 | package | `volatile boolean loading(...)` |  |
| 89-89 | package | `volatile boolean loadFailed(...)` |  |
| 90-90 | package | `volatile boolean tailLoading(...)` |  |
| 91-91 | package | `volatile boolean tailIncomplete(...)` |  |
| 92-92 | package | `boolean modified(...)` |  |
| 94-94 | package | `volatile boolean dirtyHold(...)` |  |
| 95-95 | package | `boolean pendingArchiveUpdate(...)` |  |
| 96-96 | package | `String exportedCopyPath(...)` |  |
| 102-102 | package | `volatile int loadToken(...)` | Bumped whenever a load is started or superseded. A background read from |
| 105-105 | package | `DrawerLayout drawerLayout(...)` |  |
| 106-106 | package | `FastScrollerRecyclerView tabsRecyclerView(...)` |  |
| 107-107 | package | `TextTabAdapter tabAdapter(...)` |  |
| 108-108 | package | `ImageButton btnUndo, btnRedo, btnSave, btnWebPreview, btnEdit, btnFile(...)` |  |
| 109-109 | package | `int previewCheckToken(...)` |  |
| 111-111 | package | `Uri currentFileUri(...)` |  |
| 112-112 | package | `File currentFile(...)` |  |
| 113-113 | package | `boolean axml(...)` |  |
| 114-114 | package | `boolean abx(...)` |  |
| 115-115 | package | `boolean manualFinish(...)` |  |
| 116-116 | package | `List<ResEntry> resEntries(...)` |  |
| 118-118 | package | `List<EditorTab> tabs(...)` |  |
| 119-119 | package | `int currentIndex(...)` |  |
| 121-124 | public | `boolean isCurrentTabTailPending(...)` |  |
| 126-129 | public | `boolean isCurrentTabTailIncomplete(...)` |  |
| 131-136 | package | `void syncCurrentBinaryFlags(...)` |  |
| 138-140 | package | `String annotateManifestXml(...)` |  |
| 143-148 | public | `File getCurrentTabFile(...)` |  |
| 151-156 | public | `String getCurrentTabRootOriginalPath(...)` |  |
| 159-159 | package | `Set<String> siblingScannedFolders(...)` |  |
| 160-160 | package | `final int MAX_AUTO_SIBLINGS(...)` |  |
| 162-162 | package | `UnifiedEditorFragment editorFragment(...)` |  |
| 164-164 | package | `ExecutorService sessionWriter(...)` |  |
| 165-165 | package | `TextSessionController.TextSessionsHolder textSessionsHolder(...)` |  |
| 167-173 | package | `TextSessionController.TextSessionsHolder textSessions(...)` |  |
| 175-177 | package | `boolean wasMinimizedFinishForOps(...)` |  |
| 179-191 | package | `EditorSession sessionFor(...)` |  |
| 193-204 | package | `void alignSessionText(...)` |  |
| 206-212 | package | `EditorSession existingSessionFor(...)` |  |
| 214-219 | package | `void syncTabDirty(...)` |  |
| 221-223 | package | `void syncAllTabDirty(...)` |  |
| 226-254 | protected | `void onCreate(...)` |  |
| 257-271 | protected | `void onNewIntent(...)` |  |
| 275-281 | protected | `void onThemeChanged(...)` |  |
| 284-286 | protected | `String getMinimizeTitle(...)` |  |
| 289-291 | public | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 294-300 | protected | `void onResume(...)` |  |
| 303-313 | protected | `void onStop(...)` |  |
| 315-317 | package | `File sessionFile(...)` |  |
| 319-321 | package | `void persistSession(...)` |  |
| 323-325 | private | `void restoreSession(...)` |  |
| 327-329 | private | `void initViews(...)` |  |
| 331-333 | private | `void initEditorFragment(...)` |  |
| 335-341 | package | `UnifiedEditorFragment getFragment(...)` |  |
| 343-346 | package | `EditorTab getCurrentTab(...)` |  |
| 348-350 | private | `void setupListeners(...)` |  |
| 352-354 | private | `String getTabMinimizeTitle(...)` |  |
| 356-359 | package | `void updateTabsList(...)` |  |
| 361-363 | package | `void updateTitleBar(...)` |  |
| 365-367 | package | `void selectTab(...)` |  |
| 369-371 | private | `void handleIntent(...)` |  |
| 373-375 | package | `void loadTabContent(...)` |  |
| 377-380 | package | `void feedback(...)` |  |
| 382-384 | package | `void feedback(...)` |  |
| 386-388 | package | `void applyDialogChrome(...)` |  |
| 395-397 | package | `Content readTabText(...)` | never becomes an empty-but-loaded tab, which is what left the |
| 399-401 | package | `void saveTabText(...)` |  |
| 403-405 | package | `void pickSaveCopyDir(...)` |  |
| 407-409 | package | `void pickSaveCopyDir(...)` |  |
| 411-413 | package | `void pickSaveCopyDir(...)` |  |
| 415-417 | package | `String tabText(...)` |  |
| 419-422 | public | `void updateUndoRedo(...)` |  |
| 425-439 | public | `void onContentModified(...)` |  |
| 442-454 | public | `void onUndoRedoChanged(...)` |  |
| 457-460 | public | `boolean isAxmlMode(...)` |  |
| 463-465 | public | `void onToggleAxmlMode(...)` |  |
| 467-469 | package | `boolean isXmlFile(...)` |  |
| 471-474 | public | `boolean supportsCharset(...)` |  |
| 477-480 | public | `void onCharsetChanged(...)` |  |
| 483-486 | public | `boolean supportsReload(...)` |  |
| 489-492 | public | `boolean supportsAxmlMode(...)` |  |
| 495-501 | private | `static TextFileEncoding findEncoding(...)` |  |
| 504-508 | public | `void onReloadWithCharset(...)` |  |
| 511-513 | public | `void onReloadRequested(...)` |  |
| 515-517 | private | `void reloadCurrentTab(...)` |  |
| 520-522 | public | `TextFileEncoding getTextFileEncoding(...)` |  |
| 524-526 | public | `void changeTextFileEncoding(...)` |  |
| 529-531 | public | `void onCloseRequested(...)` |  |
| 534-536 | public | `void onPreferencesRequested(...)` |  |
| 539-542 | protected | `void onDestroy(...)` |  |
| 545-551 | public | `void onBackPressed(...)` |  |
| 553-559 | package | `void saveFile(...)` |  |
| 561-563 | package | `void saveButtonFlow(...)` |  |
| 565-567 | package | `void finishWithArchiveResult(...)` |  |
| 569-571 | package | `void saveFile(...)` |  |
| 573-575 | package | `void updateWebPreviewButtonVisibility(...)` |  |
