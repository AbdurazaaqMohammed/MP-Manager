# SqliteViewerActivity — 587L  (sha aac8ce11fd7d)

来源: `mp-ui/src/main/java/io/github/abdu/ui/database/SqliteViewerActivity.java` · 成员 199 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 64-64 | public | `static final String EXTRA_DB_PATH(...)` |  |
| 65-65 | public | `static final String EXTRA_ORIGINAL_PATH(...)` |  |
| 67-67 | public | `static final String EXTRA_ENCRYPTED(...)` |  |
| 69-69 | package | `final String STATE_WORKING(...)` |  |
| 70-70 | package | `final String STATE_DIRTY(...)` |  |
| 71-71 | package | `final String STATE_TABLE(...)` |  |
| 72-72 | package | `final String STATE_PAGE(...)` |  |
| 73-73 | package | `final String STATE_FILTER(...)` |  |
| 74-74 | package | `final String STATE_SORT_COLUMN(...)` |  |
| 75-75 | package | `final String STATE_SORT_ASC(...)` |  |
| 76-76 | package | `final String STATE_TAB(...)` |  |
| 77-77 | package | `final String STATE_HSCROLL(...)` |  |
| 78-78 | package | `final String STATE_VSCROLL(...)` |  |
| 79-79 | package | `final String STATE_FINGERPRINT(...)` |  |
| 80-80 | package | `final String WORK_DIR(...)` |  |
| 81-81 | package | `final long STALE_COPY_MS(...)` |  |
| 83-83 | package | `String dbPath(...)` |  |
| 84-84 | package | `String originalPath(...)` |  |
| 85-85 | package | `File workingFile(...)` |  |
| 86-86 | package | `String originalFingerprint(...)` |  |
| 87-87 | package | `char delimiter(...)` |  |
| 88-88 | package | `int pendingExport(...)` |  |
| 89-89 | package | `volatile SqliteEditor editor(...)` |  |
| 90-90 | package | `String passphrase(...)` |  |
| 91-91 | package | `boolean hintedEncrypted(...)` |  |
| 92-92 | package | `List<TableInfo> tables(...)` |  |
| 93-93 | package | `TableInfo table(...)` |  |
| 94-94 | package | `Page page(...)` |  |
| 95-95 | package | `int pageIndex(...)` |  |
| 96-96 | package | `int pageSize(...)` |  |
| 97-97 | package | `int activeTab(...)` |  |
| 98-98 | package | `TabLayout tabLayout(...)` |  |
| 99-99 | package | `LinearLayout dataPage(...)` |  |
| 100-100 | package | `ScrollView structurePage(...)` |  |
| 101-101 | package | `ScrollView infoPage(...)` |  |
| 102-102 | package | `LinearLayout structureBody(...)` |  |
| 103-103 | package | `LinearLayout infoBody(...)` |  |
| 104-104 | package | `String filter(...)` |  |
| 105-105 | package | `String sortColumn(...)` |  |
| 106-106 | package | `boolean sortAsc(...)` |  |
| 107-107 | package | `boolean dirty(...)` |  |
| 108-108 | package | `boolean busy(...)` |  |
| 109-109 | package | `boolean readOnly(...)` |  |
| 110-110 | package | `long loadToken(...)` |  |
| 112-112 | package | `String restoreTableName(...)` |  |
| 113-113 | package | `int restoreTab(...)` |  |
| 114-114 | package | `boolean pendingScrollRestore(...)` |  |
| 115-115 | package | `int pendingScrollX(...)` |  |
| 116-116 | package | `int pendingScrollY(...)` |  |
| 117-117 | package | `int restorePage(...)` |  |
| 118-118 | package | `String restoreFilter(...)` |  |
| 119-119 | package | `String restoreSortColumn(...)` |  |
| 120-120 | package | `boolean restoreSortAsc(...)` |  |
| 122-122 | package | `MaterialToolbar toolbar(...)` |  |
| 123-123 | package | `MaterialButton tableButton(...)` |  |
| 124-124 | package | `MaterialButton schemaButton(...)` |  |
| 125-125 | package | `MaterialButton consoleButton(...)` |  |
| 126-126 | package | `MaterialButton toolsButton(...)` |  |
| 127-127 | package | `MaterialButton addButton(...)` |  |
| 128-128 | package | `MaterialButton saveButton(...)` |  |
| 129-129 | package | `MaterialButton previousButton(...)` |  |
| 130-130 | package | `MaterialButton nextButton(...)` |  |
| 131-131 | package | `TextInputLayout searchLayout(...)` |  |
| 132-132 | package | `TextInputEditText searchInput(...)` |  |
| 133-133 | package | `TextView infoView(...)` |  |
| 134-134 | package | `TextView readonlyView(...)` |  |
| 135-135 | package | `TextView pageView(...)` |  |
| 136-136 | package | `TextView emptyView(...)` |  |
| 137-137 | package | `ProgressBar progress(...)` |  |
| 138-138 | package | `HorizontalScrollView headerScroll(...)` |  |
| 139-139 | package | `HorizontalScrollView dataScroll(...)` |  |
| 140-140 | package | `ScrollView dataVertical(...)` |  |
| 141-141 | package | `TableLayout headerTable(...)` |  |
| 142-142 | package | `TableLayout dataTable(...)` |  |
| 143-143 | package | `boolean syncingScroll(...)` |  |
| 144-144 | package | `Runnable pendingSearch(...)` |  |
| 146-146 | package | `ActivityResultLauncher<Intent> consoleLauncher(...)` |  |
| 147-147 | package | `ActivityResultLauncher<Intent> schemaLauncher(...)` |  |
| 148-148 | package | `ActivityResultLauncher<String> exportLauncher(...)` |  |
| 149-149 | package | `ActivityResultLauncher<String[]> importLauncher(...)` |  |
| 152-163 | protected | `void onCreate(...)` |  |
| 165-165 | private | `void restoreState(...)` |  |
| 168-183 | protected | `void onSaveInstanceState(...)` |  |
| 187-187 | private | `View buildUi(...)` |  |
| 189-189 | private | `static void applyFontToTabTexts(...)` |  |
| 191-191 | package | `AlertDialog showDialog(...)` |  |
| 193-193 | package | `void applyDialogChrome(...)` |  |
| 196-198 | package | `void showTab(...)` |  |
| 200-200 | private | `ScrollView buildStructurePage(...)` |  |
| 202-202 | private | `ScrollView buildInfoPage(...)` |  |
| 206-206 | package | `void renderStructure(...)` |  |
| 208-208 | private | `void renderInfo(...)` |  |
| 210-210 | package | `long infoToken(...)` |  |
| 211-211 | package | `int tableCount(...)` |  |
| 213-213 | private | `void addInfoRow(...)` |  |
| 215-215 | package | `TextView emptyNote(...)` |  |
| 220-220 | package | `void copySql(...)` |  |
| 222-222 | private | `static String shortFingerprint(...)` |  |
| 224-224 | private | `void wireScrollSync(...)` |  |
| 228-228 | private | `void openDatabase(...)` |  |
| 231-233 | private | `void promptPassphrase(...)` |  |
| 235-235 | private | `void showOpenFailure(...)` |  |
| 237-237 | private | `void showDependencyFailure(...)` |  |
| 239-239 | private | `static Throwable causeOf(...)` |  |
| 243-243 | package | `Object dependencyProgressLock(...)` |  |
| 244-244 | package | `volatile ProgressManager dependencyProgressPm(...)` |  |
| 245-245 | package | `volatile TransferControl activeCipherControl(...)` |  |
| 251-265 | package | `SqlCipherLibraries.Progress dependencyProgress(...)` | Progress sink for the SQLCipher download. Callbacks arrive on the |
| 267-267 | private | `ProgressManager ensureDependencyProgress(...)` |  |
| 269-269 | package | `void hideDependencyProgress(...)` |  |
| 271-271 | private | `File prepareWorkingCopy(...)` |  |
| 276-276 | private | `void onDatabaseReady(...)` |  |
| 278-281 | private | `void onDatabaseReady(...)` |  |
| 283-283 | package | `void loadPage(...)` |  |
| 287-287 | private | `void renderPage(...)` |  |
| 289-289 | private | `int[] columnWidths(...)` |  |
| 291-291 | private | `void renderHeader(...)` |  |
| 293-293 | private | `android.graphics.drawable.Drawable headerBackground(...)` |  |
| 295-295 | private | `void addIndexHeader(...)` |  |
| 297-297 | private | `void renderRows(...)` |  |
| 299-299 | private | `android.graphics.drawable.Drawable cellBackground(...)` |  |
| 301-301 | private | `void toggleSort(...)` |  |
| 304-306 | private | `static String pickInitialTable(...)` |  |
| 308-308 | private | `TableInfo defaultTable(...)` |  |
| 310-310 | private | `void updateTableButton(...)` |  |
| 314-314 | private | `void showTablePicker(...)` |  |
| 316-316 | private | `void selectTable(...)` |  |
| 318-318 | private | `void showCellEditor(...)` |  |
| 320-320 | private | `void applyCell(...)` |  |
| 325-325 | package | `final int MAX_BLOB_EDIT(...)` |  |
| 326-326 | private | `static final int EXPORT_CSV(...)` |  |
| 328-328 | private | `void openBlobEditor(...)` |  |
| 330-333 | package | `void showBlobDialog(...)` |  |
| 337-337 | private | `void showTools(...)` |  |
| 339-339 | private | `void runIntegrityCheck(...)` |  |
| 341-341 | private | `void startExport(...)` |  |
| 344-346 | private | `void choosePageSize(...)` |  |
| 348-348 | private | `void chooseDelimiter(...)` |  |
| 350-350 | private | `void onExportUri(...)` |  |
| 352-352 | package | `void startImport(...)` |  |
| 354-354 | package | `void onImportUri(...)` |  |
| 356-356 | package | `void showRestorePoints(...)` |  |
| 358-358 | private | `void confirmRestore(...)` |  |
| 367-367 | package | `private final TableInfo target(...)` |  |
| 368-368 | package | `private final CsvCodec.CsvReader reader(...)` |  |
| 369-369 | package | `private final List<SqliteEditor.Column> mapped(...)` |  |
| 370-370 | package | `private final List<Integer> indices(...)` |  |
| 371-371 | package | `private boolean headerRead(...)` |  |
| 372-372 | package | `private int lineNumber(...)` |  |
| 374-377 | package | ` CsvTableRows(...)` |  |
| 380-398 | package | `public java.util.Iterator<Map<String, Object>> iterator(...)` |  |
| 401-450 | package | `private Map<String, Object> readNext(...)` |  |
| 453-453 | private | `Object convertImportValue(...)` |  |
| 455-455 | package | `void showRowMenu(...)` |  |
| 457-457 | private | `void duplicateRow(...)` |  |
| 459-459 | private | `void confirmDeleteRow(...)` |  |
| 461-461 | private | `void deleteRow(...)` |  |
| 465-468 | package | `void showRowForm(...)` |  |
| 470-470 | package | `void insertRow(...)` |  |
| 472-472 | package | `void updateRow(...)` |  |
| 476-476 | package | `void showSchema(...)` |  |
| 478-478 | package | `void onSchemaResult(...)` |  |
| 481-481 | private | `void openNamedTable(...)` |  |
| 485-485 | package | `void openConsole(...)` |  |
| 487-487 | package | `void onConsoleResult(...)` |  |
| 490-490 | private | `void reloadTables(...)` |  |
| 494-494 | package | `void saveDatabase(...)` |  |
| 496-496 | package | `void attemptFinish(...)` |  |
| 498-498 | package | `void updateSaveState(...)` |  |
| 500-500 | package | `void setBusy(...)` |  |
| 504-504 | package | `void scheduleSearch(...)` |  |
| 506-506 | package | `Field field(...)` |  |
| 508-508 | private | `String rowAsJson(...)` |  |
| 510-510 | private | `String rowAsInsert(...)` |  |
| 512-512 | package | `void copyToClipboard(...)` |  |
| 514-514 | package | `String safeName(...)` |  |
| 516-516 | package | `String parentPath(...)` |  |
| 518-518 | package | `String safeFileName(...)` |  |
| 520-520 | package | `int color(...)` |  |
| 522-522 | package | `int dp(...)` |  |
| 524-524 | package | `void feedback(...)` |  |
| 526-526 | package | `void feedback(...)` |  |
| 528-528 | package | `int match(...)` |  |
| 530-530 | package | `int wrap(...)` |  |
| 532-532 | package | `LinearLayout.LayoutParams matchWrap(...)` |  |
| 534-534 | package | `LinearLayout.LayoutParams wrapWrap(...)` |  |
| 536-536 | package | `FrameLayout.LayoutParams matchMatch(...)` |  |
| 539-539 | package | `TextInputLayout layout(...)` |  |
| 540-540 | package | `TextInputEditText input(...)` |  |
| 544-544 | package | `final SqliteEditor.Column column(...)` |  |
| 545-545 | package | `final Field field(...)` |  |
| 546-546 | package | `final MaterialCheckBox nullBox(...)` |  |
| 547-547 | package | `final boolean blob(...)` |  |
| 549-554 | package | ` FormField(...)` |  |
| 558-558 | package | `final SqliteEditor.RowKey key(...)` |  |
| 559-559 | package | `final Cell[] cells(...)` |  |
| 560-560 | package | `final List<String> names(...)` |  |
| 562-566 | package | ` RowKeyRef(...)` |  |
| 569-586 | protected | `void onDestroy(...)` |  |
