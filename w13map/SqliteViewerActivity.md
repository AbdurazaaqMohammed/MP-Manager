# SqliteViewerActivity — 599L  (sha cd6b4ec586a5)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database/SqliteViewerActivity.java` · 成员 123 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 98-98 | public | `static final String EXTRA_DB_PATH(...)` |  |
| 99-99 | public | `static final String EXTRA_ORIGINAL_PATH(...)` |  |
| 101-101 | public | `static final String EXTRA_ENCRYPTED(...)` |  |
| 103-103 | private | `static final String STATE_WORKING(...)` |  |
| 104-104 | private | `static final String STATE_DIRTY(...)` |  |
| 105-105 | private | `static final String STATE_TABLE(...)` |  |
| 106-106 | private | `static final String STATE_PAGE(...)` |  |
| 107-107 | private | `static final String STATE_FILTER(...)` |  |
| 108-108 | private | `static final String STATE_SORT_COLUMN(...)` |  |
| 109-109 | private | `static final String STATE_SORT_ASC(...)` |  |
| 110-110 | private | `static final String STATE_TAB(...)` |  |
| 111-111 | private | `static final String STATE_HSCROLL(...)` |  |
| 112-112 | private | `static final String STATE_VSCROLL(...)` |  |
| 113-113 | private | `static final String STATE_FINGERPRINT(...)` |  |
| 114-114 | package | `final String WORK_DIR(...)` |  |
| 115-115 | package | `final long STALE_COPY_MS(...)` |  |
| 117-117 | package | `String dbPath(...)` |  |
| 118-118 | package | `String originalPath(...)` |  |
| 119-119 | package | `File workingFile(...)` |  |
| 120-120 | package | `String originalFingerprint(...)` |  |
| 121-121 | package | `char delimiter(...)` |  |
| 122-122 | package | `int pendingExport(...)` |  |
| 123-123 | package | `volatile SqliteEditor editor(...)` |  |
| 124-124 | package | `String passphrase(...)` |  |
| 125-125 | package | `boolean hintedEncrypted(...)` |  |
| 126-126 | package | `List<TableInfo> tables(...)` |  |
| 127-127 | package | `TableInfo table(...)` |  |
| 128-128 | package | `Page page(...)` |  |
| 129-129 | package | `int pageIndex(...)` |  |
| 130-130 | package | `int pageSize(...)` |  |
| 131-131 | package | `int activeTab(...)` |  |
| 132-132 | package | `TabLayout tabLayout(...)` |  |
| 133-133 | package | `LinearLayout dataPage(...)` |  |
| 134-134 | package | `ScrollView structurePage(...)` |  |
| 135-135 | package | `ScrollView infoPage(...)` |  |
| 136-136 | package | `LinearLayout structureBody(...)` |  |
| 137-137 | package | `LinearLayout infoBody(...)` |  |
| 138-138 | package | `String filter(...)` |  |
| 139-139 | package | `String sortColumn(...)` |  |
| 140-140 | package | `boolean sortAsc(...)` |  |
| 141-141 | package | `boolean dirty(...)` |  |
| 142-142 | package | `boolean busy(...)` |  |
| 143-143 | package | `boolean readOnly(...)` |  |
| 144-144 | package | `long loadToken(...)` |  |
| 145-145 | package | `String restoreTableName(...)` |  |
| 146-146 | package | `int restoreTab(...)` |  |
| 147-147 | package | `boolean pendingScrollRestore(...)` |  |
| 148-148 | package | `int pendingScrollX(...)` |  |
| 149-149 | package | `int pendingScrollY(...)` |  |
| 150-150 | package | `int restorePage(...)` |  |
| 151-151 | package | `String restoreFilter(...)` |  |
| 152-152 | package | `String restoreSortColumn(...)` |  |
| 153-153 | package | `boolean restoreSortAsc(...)` |  |
| 154-154 | package | `MaterialToolbar toolbar(...)` |  |
| 155-155 | package | `MaterialButton tableButton(...)` |  |
| 156-156 | package | `MaterialButton schemaButton(...)` |  |
| 157-157 | package | `MaterialButton consoleButton(...)` |  |
| 158-158 | package | `MaterialButton toolsButton(...)` |  |
| 159-159 | package | `MaterialButton addButton(...)` |  |
| 160-160 | package | `MaterialButton saveButton(...)` |  |
| 161-161 | package | `MaterialButton previousButton(...)` |  |
| 162-162 | package | `MaterialButton nextButton(...)` |  |
| 163-163 | package | `TextInputLayout searchLayout(...)` |  |
| 164-164 | package | `TextInputEditText searchInput(...)` |  |
| 165-165 | package | `TextView infoView(...)` |  |
| 166-166 | package | `TextView readonlyView(...)` |  |
| 167-167 | package | `TextView pageView(...)` |  |
| 168-168 | package | `TextView emptyView(...)` |  |
| 169-169 | package | `ProgressBar progress(...)` |  |
| 170-170 | package | `HorizontalScrollView headerScroll(...)` |  |
| 171-171 | package | `HorizontalScrollView dataScroll(...)` |  |
| 172-172 | package | `ScrollView dataVertical(...)` |  |
| 173-173 | package | `TableLayout headerTable(...)` |  |
| 174-174 | package | `TableLayout dataTable(...)` |  |
| 175-175 | package | `boolean syncingScroll(...)` |  |
| 176-176 | private | `Runnable pendingSearch(...)` |  |
| 178-178 | package | `ActivityResultLauncher<Intent> consoleLauncher(...)` |  |
| 179-179 | package | `ActivityResultLauncher<Intent> schemaLauncher(...)` |  |
| 180-180 | package | `ActivityResultLauncher<String> exportLauncher(...)` |  |
| 181-181 | package | `ActivityResultLauncher<String[]> importLauncher(...)` |  |
| 184-222 | protected | `void onCreate(...)` |  |
| 224-236 | private | `void restoreState(...)` |  |
| 239-254 | protected | `void onSaveInstanceState(...)` |  |
| 258-260 | package | `AlertDialog showDialog(...)` |  |
| 262-270 | package | `void showTab(...)` |  |
| 275-277 | package | `void renderStructure(...)` |  |
| 279-279 | package | `long infoToken(...)` |  |
| 280-280 | package | `int tableCount(...)` |  |
| 282-290 | package | `TextView emptyNote(...)` |  |
| 292-302 | package | `TextView cellHeader(...)` |  |
| 304-313 | package | `TextView cellValue(...)` |  |
| 316-340 | package | `CharSequence highlightSql(...)` |  |
| 342-345 | package | `void copySql(...)` |  |
| 347-347 | private | `final Object dependencyProgressLock(...)` |  |
| 348-348 | private | `volatile ProgressManager dependencyProgressPm(...)` |  |
| 349-349 | package | `volatile TransferControl activeCipherControl(...)` |  |
| 355-369 | package | `SqlCipherLibraries.Progress dependencyProgress(...)` | Progress sink for the SQLCipher download. Callbacks arrive on the |
| 371-386 | private | `ProgressManager ensureDependencyProgress(...)` |  |
| 388-398 | package | `void hideDependencyProgress(...)` |  |
| 400-454 | package | `void showBlobDialog(...)` |  |
| 458-461 | package | `void showRowForm(...)` |  |
| 465-470 | private | `void onSchemaResult(...)` |  |
| 474-480 | private | `void onConsoleResult(...)` |  |
| 484-487 | package | `void attemptFinish(...)` |  |
| 489-496 | package | `void updateSaveState(...)` |  |
| 498-515 | package | `void setBusy(...)` |  |
| 519-530 | package | `void scheduleSearch(...)` |  |
| 532-537 | package | `void copyToClipboard(...)` |  |
| 539-541 | package | `String safeFileName(...)` |  |
| 542-544 | package | `int color(...)` |  |
| 545-547 | package | `int dp(...)` |  |
| 548-550 | package | `void feedback(...)` |  |
| 551-553 | package | `void feedback(...)` |  |
| 554-556 | package | `int match(...)` |  |
| 557-559 | package | `int wrap(...)` |  |
| 560-562 | package | `LinearLayout.LayoutParams matchWrap(...)` |  |
| 563-565 | package | `FrameLayout.LayoutParams matchMatch(...)` |  |
| 566-568 | package | `LinearLayout.LayoutParams wrapWrap(...)` |  |
| 570-570 | package | `final SqliteEditor.RowKey key(...)` |  |
| 571-571 | package | `final Cell[] cells(...)` |  |
| 572-572 | package | `final List<String> names(...)` |  |
| 574-578 | package | ` RowKeyRef(...)` |  |
| 581-598 | protected | `void onDestroy(...)` |  |
