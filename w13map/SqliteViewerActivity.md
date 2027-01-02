# SqliteViewerActivity — 2729L  (sha 32ce5e68b86a)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database/SqliteViewerActivity.java` · 成员 207 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 158-158 | package | `MaterialButton schemaButton(...)` |  |
| 159-159 | package | `MaterialButton consoleButton(...)` |  |
| 160-160 | package | `MaterialButton toolsButton(...)` |  |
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
| 171-171 | package | `ProgressBar progress(...)` |  |
| 172-172 | package | `HorizontalScrollView headerScroll(...)` |  |
| 173-173 | package | `HorizontalScrollView dataScroll(...)` |  |
| 174-174 | package | `ScrollView dataVertical(...)` |  |
| 175-175 | package | `TableLayout headerTable(...)` |  |
| 176-176 | package | `TableLayout dataTable(...)` |  |
| 177-177 | package | `boolean syncingScroll(...)` |  |
| 178-178 | private | `Runnable pendingSearch(...)` |  |
| 180-180 | package | `ActivityResultLauncher<Intent> consoleLauncher(...)` |  |
| 181-181 | package | `ActivityResultLauncher<Intent> schemaLauncher(...)` |  |
| 182-182 | package | `ActivityResultLauncher<String> exportLauncher(...)` |  |
| 183-183 | package | `ActivityResultLauncher<String[]> importLauncher(...)` |  |
| 186-224 | protected | `void onCreate(...)` |  |
| 226-238 | private | `void restoreState(...)` |  |
| 241-256 | protected | `void onSaveInstanceState(...)` |  |
| 260-534 | private | `View buildUi(...)` |  |
| 536-542 | private | `static void applyFontToTabTexts(...)` |  |
| 544-548 | package | `AlertDialog showDialog(...)` |  |
| 550-552 | package | `void applyDialogChrome(...)` |  |
| 555-563 | package | `void showTab(...)` |  |
| 565-572 | private | `ScrollView buildStructurePage(...)` |  |
| 574-581 | private | `ScrollView buildInfoPage(...)` |  |
| 585-664 | package | `void renderStructure(...)` |  |
| 666-707 | private | `void renderInfo(...)` |  |
| 709-709 | package | `long infoToken(...)` |  |
| 710-710 | package | `int tableCount(...)` |  |
| 712-733 | private | `void addInfoRow(...)` |  |
| 735-743 | package | `TextView emptyNote(...)` |  |
| 745-755 | package | `TextView cellHeader(...)` |  |
| 757-766 | package | `TextView cellValue(...)` |  |
| 769-793 | package | `CharSequence highlightSql(...)` |  |
| 795-798 | package | `void copySql(...)` |  |
| 800-804 | private | `static String shortFingerprint(...)` |  |
| 806-819 | private | `void wireScrollSync(...)` |  |
| 823-886 | private | `void openDatabase(...)` |  |
| 889-920 | private | `void promptPassphrase(...)` |  |
| 922-931 | private | `void showOpenFailure(...)` |  |
| 933-944 | private | `void showDependencyFailure(...)` |  |
| 946-953 | private | `static Throwable causeOf(...)` |  |
| 957-957 | private | `final Object dependencyProgressLock(...)` |  |
| 958-958 | private | `volatile ProgressManager dependencyProgressPm(...)` |  |
| 959-959 | package | `volatile TransferControl activeCipherControl(...)` |  |
| 965-979 | package | `SqlCipherLibraries.Progress dependencyProgress(...)` | Progress sink for the SQLCipher download. Callbacks arrive on the |
| 981-996 | private | `ProgressManager ensureDependencyProgress(...)` |  |
| 998-1008 | package | `void hideDependencyProgress(...)` |  |
| 1010-1043 | private | `File prepareWorkingCopy(...)` |  |
| 1045-1078 | private | `void stageSidecar(...)` |  |
| 1080-1086 | private | `File workDir(...)` |  |
| 1088-1101 | private | `void cleanupStaleCopies(...)` |  |
| 1103-1105 | private | `void onDatabaseReady(...)` |  |
| 1107-1167 | private | `void onDatabaseReady(...)` |  |
| 1169-1197 | private | `void loadPage(...)` |  |
| 1201-1258 | private | `void renderPage(...)` |  |
| 1260-1275 | private | `int[] columnWidths(...)` |  |
| 1277-1330 | private | `void renderHeader(...)` |  |
| 1332-1338 | private | `android.graphics.drawable.Drawable headerBackground(...)` |  |
| 1340-1351 | private | `void addIndexHeader(...)` |  |
| 1353-1428 | private | `void renderRows(...)` |  |
| 1430-1436 | private | `android.graphics.drawable.Drawable cellBackground(...)` |  |
| 1438-1448 | private | `void toggleSort(...)` |  |
| 1451-1465 | private | `static String pickInitialTable(...)` |  |
| 1467-1481 | private | `TableInfo defaultTable(...)` |  |
| 1483-1489 | private | `void updateTableButton(...)` |  |
| 1493-1512 | private | `void showTablePicker(...)` |  |
| 1514-1526 | private | `void selectTable(...)` |  |
| 1528-1602 | private | `void showCellEditor(...)` |  |
| 1604-1626 | private | `void applyCell(...)` |  |
| 1631-1631 | private | `static final int MAX_BLOB_EDIT(...)` |  |
| 1632-1632 | private | `static final int EXPORT_CSV(...)` |  |
| 1633-1633 | private | `static final int EXPORT_JSON(...)` |  |
| 1634-1634 | private | `static final int EXPORT_SQL(...)` |  |
| 1636-1657 | private | `void openBlobEditor(...)` |  |
| 1659-1713 | package | `void showBlobDialog(...)` |  |
| 1717-1735 | private | `void showTools(...)` |  |
| 1737-1766 | private | `void runIntegrityCheck(...)` |  |
| 1768-1782 | private | `void startExport(...)` |  |
| 1785-1799 | private | `void choosePageSize(...)` |  |
| 1801-1811 | private | `void chooseDelimiter(...)` |  |
| 1813-1847 | private | `void onExportUri(...)` |  |
| 1849-1860 | private | `void startImport(...)` |  |
| 1862-1899 | private | `void onImportUri(...)` |  |
| 1901-1925 | private | `void showRestorePoints(...)` |  |
| 1927-1960 | private | `void confirmRestore(...)` |  |
| 1969-1969 | package | `private final TableInfo target(...)` |  |
| 1970-1970 | package | `private final CsvCodec.CsvReader reader(...)` |  |
| 1971-1971 | package | `private final List<SqliteEditor.Column> mapped(...)` |  |
| 1972-1972 | package | `private final List<Integer> indices(...)` |  |
| 1973-1973 | package | `private boolean headerRead(...)` |  |
| 1974-1974 | package | `private int lineNumber(...)` |  |
| 1976-1979 | package | ` CsvTableRows(...)` |  |
| 1982-2000 | package | `public java.util.Iterator<Map<String, Object>> iterator(...)` |  |
| 2003-2052 | package | `private Map<String, Object> readNext(...)` |  |
| 2055-2068 | private | `Object convertImportValue(...)` |  |
| 2070-2103 | private | `void showRowMenu(...)` |  |
| 2105-2128 | private | `void duplicateRow(...)` |  |
| 2130-2137 | private | `void confirmDeleteRow(...)` |  |
| 2139-2162 | private | `void deleteRow(...)` |  |
| 2166-2267 | package | `void showRowForm(...)` |  |
| 2269-2292 | package | `void insertRow(...)` |  |
| 2294-2316 | package | `void updateRow(...)` |  |
| 2320-2327 | private | `void showSchema(...)` |  |
| 2329-2334 | private | `void onSchemaResult(...)` |  |
| 2336-2360 | private | `void openNamedTable(...)` |  |
| 2364-2372 | private | `void openConsole(...)` |  |
| 2374-2380 | private | `void onConsoleResult(...)` |  |
| 2382-2420 | private | `void reloadTables(...)` |  |
| 2424-2507 | private | `void saveDatabase(...)` |  |
| 2509-2521 | package | `void attemptFinish(...)` |  |
| 2523-2530 | package | `void updateSaveState(...)` |  |
| 2532-2549 | package | `void setBusy(...)` |  |
| 2553-2564 | package | `void scheduleSearch(...)` |  |
| 2566-2575 | package | `Field field(...)` |  |
| 2577-2593 | private | `String rowAsJson(...)` |  |
| 2595-2616 | private | `String rowAsInsert(...)` |  |
| 2618-2623 | package | `void copyToClipboard(...)` |  |
| 2625-2630 | private | `String safeName(...)` |  |
| 2632-2637 | private | `String parentPath(...)` |  |
| 2639-2641 | package | `String safeFileName(...)` |  |
| 2643-2645 | package | `int color(...)` |  |
| 2647-2649 | package | `int dp(...)` |  |
| 2651-2654 | package | `void feedback(...)` |  |
| 2656-2658 | package | `void feedback(...)` |  |
| 2660-2662 | package | `int match(...)` |  |
| 2664-2666 | package | `int wrap(...)` |  |
| 2668-2670 | package | `LinearLayout.LayoutParams matchWrap(...)` |  |
| 2672-2674 | package | `LinearLayout.LayoutParams wrapWrap(...)` |  |
| 2676-2678 | package | `FrameLayout.LayoutParams matchMatch(...)` |  |
| 2681-2681 | package | `TextInputLayout layout(...)` |  |
| 2682-2682 | package | `TextInputEditText input(...)` |  |
| 2686-2686 | package | `final SqliteEditor.Column column(...)` |  |
| 2687-2687 | package | `final Field field(...)` |  |
| 2688-2688 | package | `final MaterialCheckBox nullBox(...)` |  |
| 2689-2689 | package | `final boolean blob(...)` |  |
| 2691-2696 | package | ` FormField(...)` |  |
| 2700-2700 | package | `final SqliteEditor.RowKey key(...)` |  |
| 2701-2701 | package | `final Cell[] cells(...)` |  |
| 2702-2702 | package | `final List<String> names(...)` |  |
| 2704-2708 | package | ` RowKeyRef(...)` |  |
| 2711-2728 | protected | `void onDestroy(...)` |  |
