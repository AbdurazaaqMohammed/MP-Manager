# SqliteViewerActivity — 1410L  (sha 41fc3c9747ee)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database/SqliteViewerActivity.java` · 成员 155 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 114-114 | private | `static final String WORK_DIR(...)` |  |
| 115-115 | private | `static final long STALE_COPY_MS(...)` |  |
| 117-117 | private | `String dbPath(...)` |  |
| 118-118 | package | `String originalPath(...)` |  |
| 119-119 | package | `File workingFile(...)` |  |
| 120-120 | package | `String originalFingerprint(...)` |  |
| 121-121 | package | `char delimiter(...)` |  |
| 122-122 | package | `int pendingExport(...)` |  |
| 123-123 | package | `volatile SqliteEditor editor(...)` |  |
| 124-124 | package | `String passphrase(...)` |  |
| 125-125 | private | `boolean hintedEncrypted(...)` |  |
| 126-126 | package | `List<TableInfo> tables(...)` |  |
| 127-127 | package | `TableInfo table(...)` |  |
| 128-128 | package | `Page page(...)` |  |
| 129-129 | package | `int pageIndex(...)` |  |
| 130-130 | package | `int pageSize(...)` |  |
| 131-131 | package | `int activeTab(...)` |  |
| 132-132 | private | `TabLayout tabLayout(...)` |  |
| 133-133 | private | `LinearLayout dataPage(...)` |  |
| 134-134 | private | `ScrollView structurePage(...)` |  |
| 135-135 | private | `ScrollView infoPage(...)` |  |
| 136-136 | package | `LinearLayout structureBody(...)` |  |
| 137-137 | private | `LinearLayout infoBody(...)` |  |
| 138-138 | package | `String filter(...)` |  |
| 139-139 | package | `String sortColumn(...)` |  |
| 140-140 | package | `boolean sortAsc(...)` |  |
| 141-141 | package | `boolean dirty(...)` |  |
| 142-142 | package | `boolean busy(...)` |  |
| 143-143 | package | `boolean readOnly(...)` |  |
| 144-144 | private | `long loadToken(...)` |  |
| 146-146 | private | `String restoreTableName(...)` |  |
| 147-147 | private | `int restoreTab(...)` |  |
| 148-148 | package | `boolean pendingScrollRestore(...)` |  |
| 149-149 | package | `int pendingScrollX(...)` |  |
| 150-150 | package | `int pendingScrollY(...)` |  |
| 151-151 | private | `int restorePage(...)` |  |
| 152-152 | private | `String restoreFilter(...)` |  |
| 153-153 | private | `String restoreSortColumn(...)` |  |
| 154-154 | private | `boolean restoreSortAsc(...)` |  |
| 156-156 | private | `MaterialToolbar toolbar(...)` |  |
| 157-157 | package | `MaterialButton tableButton(...)` |  |
| 158-158 | private | `MaterialButton schemaButton(...)` |  |
| 159-159 | private | `MaterialButton consoleButton(...)` |  |
| 160-160 | private | `MaterialButton toolsButton(...)` |  |
| 161-161 | package | `MaterialButton addButton(...)` |  |
| 162-162 | private | `MaterialButton saveButton(...)` |  |
| 163-163 | private | `MaterialButton previousButton(...)` |  |
| 164-164 | private | `MaterialButton nextButton(...)` |  |
| 165-165 | private | `TextInputLayout searchLayout(...)` |  |
| 166-166 | package | `TextInputEditText searchInput(...)` |  |
| 167-167 | package | `TextView infoView(...)` |  |
| 168-168 | private | `TextView readonlyView(...)` |  |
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
| 260-534 | private | `View buildUi(...)` |  |
| 536-542 | private | `static void applyFontToTabTexts(...)` |  |
| 544-546 | package | `AlertDialog showDialog(...)` |  |
| 549-557 | private | `void showTab(...)` |  |
| 559-566 | private | `ScrollView buildStructurePage(...)` |  |
| 568-575 | private | `ScrollView buildInfoPage(...)` |  |
| 579-581 | package | `void renderStructure(...)` |  |
| 583-624 | package | `void renderInfo(...)` |  |
| 626-626 | private | `long infoToken(...)` |  |
| 627-627 | package | `int tableCount(...)` |  |
| 629-650 | private | `void addInfoRow(...)` |  |
| 652-660 | package | `TextView emptyNote(...)` |  |
| 662-672 | package | `TextView cellHeader(...)` |  |
| 674-683 | package | `TextView cellValue(...)` |  |
| 686-710 | package | `CharSequence highlightSql(...)` |  |
| 712-715 | package | `void copySql(...)` |  |
| 717-721 | private | `static String shortFingerprint(...)` |  |
| 723-736 | private | `void wireScrollSync(...)` |  |
| 740-803 | package | `void openDatabase(...)` |  |
| 806-837 | private | `void promptPassphrase(...)` |  |
| 839-848 | private | `void showOpenFailure(...)` |  |
| 850-861 | private | `void showDependencyFailure(...)` |  |
| 863-870 | private | `static Throwable causeOf(...)` |  |
| 874-874 | private | `final Object dependencyProgressLock(...)` |  |
| 875-875 | private | `volatile ProgressManager dependencyProgressPm(...)` |  |
| 876-876 | private | `volatile TransferControl activeCipherControl(...)` |  |
| 882-896 | private | `SqlCipherLibraries.Progress dependencyProgress(...)` | Progress sink for the SQLCipher download. Callbacks arrive on the |
| 898-913 | private | `ProgressManager ensureDependencyProgress(...)` |  |
| 915-925 | private | `void hideDependencyProgress(...)` |  |
| 927-960 | private | `File prepareWorkingCopy(...)` |  |
| 962-995 | private | `void stageSidecar(...)` |  |
| 997-1003 | private | `File workDir(...)` |  |
| 1005-1018 | private | `void cleanupStaleCopies(...)` |  |
| 1020-1022 | package | `void onDatabaseReady(...)` |  |
| 1024-1084 | package | `void onDatabaseReady(...)` |  |
| 1086-1114 | package | `void loadPage(...)` |  |
| 1116-1170 | package | `void showBlobDialog(...)` |  |
| 1174-1177 | package | `void showRowForm(...)` |  |
| 1181-1186 | private | `void onSchemaResult(...)` |  |
| 1190-1196 | private | `void onConsoleResult(...)` |  |
| 1200-1203 | private | `void attemptFinish(...)` |  |
| 1205-1212 | package | `void updateSaveState(...)` |  |
| 1214-1231 | package | `void setBusy(...)` |  |
| 1235-1246 | private | `void scheduleSearch(...)` |  |
| 1248-1257 | package | `Field field(...)` |  |
| 1259-1275 | package | `String rowAsJson(...)` |  |
| 1277-1298 | package | `String rowAsInsert(...)` |  |
| 1300-1305 | package | `void copyToClipboard(...)` |  |
| 1307-1312 | package | `String safeName(...)` |  |
| 1314-1319 | private | `String parentPath(...)` |  |
| 1321-1323 | private | `static String safeFileName(...)` |  |
| 1325-1327 | package | `int color(...)` |  |
| 1329-1331 | package | `int dp(...)` |  |
| 1333-1335 | package | `void feedback(...)` |  |
| 1337-1339 | package | `void feedback(...)` |  |
| 1341-1343 | package | `int match(...)` |  |
| 1345-1347 | package | `int wrap(...)` |  |
| 1349-1351 | package | `LinearLayout.LayoutParams matchWrap(...)` |  |
| 1353-1355 | private | `LinearLayout.LayoutParams wrapWrap(...)` |  |
| 1357-1359 | private | `FrameLayout.LayoutParams matchMatch(...)` |  |
| 1362-1362 | package | `TextInputLayout layout(...)` |  |
| 1363-1363 | package | `TextInputEditText input(...)` |  |
| 1367-1367 | package | `final SqliteEditor.Column column(...)` |  |
| 1368-1368 | package | `final Field field(...)` |  |
| 1369-1369 | package | `final MaterialCheckBox nullBox(...)` |  |
| 1370-1370 | package | `final boolean blob(...)` |  |
| 1372-1377 | package | ` FormField(...)` |  |
| 1381-1381 | package | `final SqliteEditor.RowKey key(...)` |  |
| 1382-1382 | package | `final Cell[] cells(...)` |  |
| 1383-1383 | package | `final List<String> names(...)` |  |
| 1385-1389 | package | ` RowKeyRef(...)` |  |
| 1392-1409 | protected | `void onDestroy(...)` |  |
