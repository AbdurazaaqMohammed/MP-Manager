# SqliteViewerActivity — 603L  (sha 9c8c71b500e4)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database/SqliteViewerActivity.java` · 成员 121 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 133-133 | private | `LinearLayout dataPage(...)` |  |
| 134-134 | private | `ScrollView structurePage(...)` |  |
| 135-135 | private | `ScrollView infoPage(...)` |  |
| 136-136 | package | `LinearLayout structureBody(...)` |  |
| 137-137 | package | `LinearLayout infoBody(...)` |  |
| 138-138 | package | `String filter(...)` |  |
| 139-139 | package | `String sortColumn(...)` |  |
| 140-140 | package | `boolean sortAsc(...)` |  |
| 141-141 | package | `boolean dirty(...)` |  |
| 142-142 | package | `boolean busy(...)` |  |
| 143-143 | package | `boolean readOnly(...)` |  |
| 144-144 | package | `long loadToken(...)` |  |
| 146-146 | package | `String restoreTableName(...)` |  |
| 147-147 | package | `int restoreTab(...)` |  |
| 148-148 | package | `boolean pendingScrollRestore(...)` |  |
| 149-149 | package | `int pendingScrollX(...)` |  |
| 150-150 | package | `int pendingScrollY(...)` |  |
| 151-151 | package | `int restorePage(...)` |  |
| 152-152 | package | `String restoreFilter(...)` |  |
| 153-153 | package | `String restoreSortColumn(...)` |  |
| 154-154 | package | `boolean restoreSortAsc(...)` |  |
| 156-156 | package | `MaterialToolbar toolbar(...)` |  |
| 157-157 | package | `MaterialButton tableButton(...)` |  |
| 158-158 | private | `MaterialButton schemaButton(...)` |  |
| 159-159 | private | `MaterialButton consoleButton(...)` |  |
| 160-160 | private | `MaterialButton toolsButton(...)` |  |
| 161-161 | package | `MaterialButton addButton(...)` |  |
| 162-162 | package | `MaterialButton saveButton(...)` |  |
| 163-163 | package | `MaterialButton previousButton(...)` |  |
| 164-164 | package | `MaterialButton nextButton(...)` |  |
| 165-165 | package | `TextInputLayout searchLayout(...)` |  |
| 166-166 | package | `TextInputEditText searchInput(...)` |  |
| 167-167 | package | `TextView infoView(...)` |  |
| 168-168 | package | `TextView readonlyView(...)` |  |
| 169-169 | package | `TextView pageView(...)` |  |
| 170-170 | package | `TextView emptyView(...)` |  |
| 171-171 | private | `ProgressBar progress(...)` |  |
| 172-172 | package | `HorizontalScrollView headerScroll(...)` |  |
| 173-173 | package | `HorizontalScrollView dataScroll(...)` |  |
| 174-174 | package | `ScrollView dataVertical(...)` |  |
| 175-175 | package | `TableLayout headerTable(...)` |  |
| 176-176 | package | `TableLayout dataTable(...)` |  |
| 177-177 | private | `boolean syncingScroll(...)` |  |
| 178-178 | private | `Runnable pendingSearch(...)` |  |
| 180-180 | package | `ActivityResultLauncher<Intent> consoleLauncher(...)` |  |
| 181-181 | package | `ActivityResultLauncher<Intent> schemaLauncher(...)` |  |
| 182-182 | package | `ActivityResultLauncher<String> exportLauncher(...)` |  |
| 183-183 | package | `ActivityResultLauncher<String[]> importLauncher(...)` |  |
| 186-224 | protected | `void onCreate(...)` |  |
| 226-238 | private | `void restoreState(...)` |  |
| 241-256 | protected | `void onSaveInstanceState(...)` |  |
| 260-262 | package | `AlertDialog showDialog(...)` |  |
| 264-272 | private | `void showTab(...)` |  |
| 277-279 | package | `void renderStructure(...)` |  |
| 281-281 | private | `long infoToken(...)` |  |
| 282-282 | package | `int tableCount(...)` |  |
| 284-292 | package | `TextView emptyNote(...)` |  |
| 294-304 | package | `TextView cellHeader(...)` |  |
| 306-315 | package | `TextView cellValue(...)` |  |
| 318-342 | package | `CharSequence highlightSql(...)` |  |
| 344-347 | package | `void copySql(...)` |  |
| 349-349 | private | `final Object dependencyProgressLock(...)` |  |
| 350-350 | private | `volatile ProgressManager dependencyProgressPm(...)` |  |
| 351-351 | package | `volatile TransferControl activeCipherControl(...)` |  |
| 357-371 | private | `SqlCipherLibraries.Progress dependencyProgress(...)` | Progress sink for the SQLCipher download. Callbacks arrive on the |
| 373-388 | private | `ProgressManager ensureDependencyProgress(...)` |  |
| 390-400 | private | `void hideDependencyProgress(...)` |  |
| 402-456 | package | `void showBlobDialog(...)` |  |
| 460-463 | package | `void showRowForm(...)` |  |
| 467-472 | private | `void onSchemaResult(...)` |  |
| 476-482 | private | `void onConsoleResult(...)` |  |
| 486-489 | private | `void attemptFinish(...)` |  |
| 491-498 | package | `void updateSaveState(...)` |  |
| 500-517 | package | `void setBusy(...)` |  |
| 521-532 | private | `void scheduleSearch(...)` |  |
| 534-539 | package | `void copyToClipboard(...)` |  |
| 541-543 | package | `String safeFileName(...)` |  |
| 545-547 | package | `int color(...)` |  |
| 549-551 | package | `int dp(...)` |  |
| 553-555 | package | `void feedback(...)` |  |
| 557-559 | package | `void feedback(...)` |  |
| 561-563 | package | `int match(...)` |  |
| 565-567 | package | `int wrap(...)` |  |
| 569-571 | package | `LinearLayout.LayoutParams matchWrap(...)` |  |
| 574-574 | package | `final SqliteEditor.RowKey key(...)` |  |
| 575-575 | package | `final Cell[] cells(...)` |  |
| 576-576 | package | `final List<String> names(...)` |  |
| 578-582 | package | ` RowKeyRef(...)` |  |
| 585-602 | protected | `void onDestroy(...)` |  |
