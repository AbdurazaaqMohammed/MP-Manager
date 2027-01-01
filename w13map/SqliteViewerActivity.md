# SqliteViewerActivity — 651L  (sha e9a6e9cf93ca)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database/SqliteViewerActivity.java` · 成员 132 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 146-146 | private | `String restoreTableName(...)` |  |
| 147-147 | private | `int restoreTab(...)` |  |
| 148-148 | package | `boolean pendingScrollRestore(...)` |  |
| 149-149 | package | `int pendingScrollX(...)` |  |
| 150-150 | package | `int pendingScrollY(...)` |  |
| 151-151 | private | `int restorePage(...)` |  |
| 152-152 | private | `String restoreFilter(...)` |  |
| 153-153 | private | `String restoreSortColumn(...)` |  |
| 154-154 | private | `boolean restoreSortAsc(...)` |  |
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
| 260-268 | private | `void showTab(...)` |  |
| 273-275 | package | `void renderStructure(...)` |  |
| 277-277 | private | `long infoToken(...)` |  |
| 278-278 | package | `int tableCount(...)` |  |
| 280-288 | package | `TextView emptyNote(...)` |  |
| 290-300 | package | `TextView cellHeader(...)` |  |
| 302-311 | package | `TextView cellValue(...)` |  |
| 314-338 | package | `CharSequence highlightSql(...)` |  |
| 340-343 | package | `void copySql(...)` |  |
| 345-345 | private | `final Object dependencyProgressLock(...)` |  |
| 346-346 | private | `volatile ProgressManager dependencyProgressPm(...)` |  |
| 347-347 | package | `volatile TransferControl activeCipherControl(...)` |  |
| 353-367 | private | `SqlCipherLibraries.Progress dependencyProgress(...)` | Progress sink for the SQLCipher download. Callbacks arrive on the |
| 369-384 | private | `ProgressManager ensureDependencyProgress(...)` |  |
| 386-396 | private | `void hideDependencyProgress(...)` |  |
| 398-452 | package | `void showBlobDialog(...)` |  |
| 456-459 | package | `void showRowForm(...)` |  |
| 463-468 | private | `void onSchemaResult(...)` |  |
| 472-478 | private | `void onConsoleResult(...)` |  |
| 482-485 | private | `void attemptFinish(...)` |  |
| 487-494 | package | `void updateSaveState(...)` |  |
| 496-513 | package | `void setBusy(...)` |  |
| 517-528 | private | `void scheduleSearch(...)` |  |
| 530-539 | package | `Field field(...)` |  |
| 541-546 | package | `void copyToClipboard(...)` |  |
| 548-553 | package | `String safeName(...)` |  |
| 555-560 | package | `String parentPath(...)` |  |
| 562-564 | package | `String safeFileName(...)` |  |
| 566-568 | package | `int color(...)` |  |
| 570-572 | package | `int dp(...)` |  |
| 574-576 | package | `void feedback(...)` |  |
| 578-580 | package | `void feedback(...)` |  |
| 582-584 | package | `int match(...)` |  |
| 586-588 | package | `int wrap(...)` |  |
| 590-592 | package | `LinearLayout.LayoutParams matchWrap(...)` |  |
| 594-596 | private | `LinearLayout.LayoutParams wrapWrap(...)` |  |
| 598-600 | private | `FrameLayout.LayoutParams matchMatch(...)` |  |
| 603-603 | package | `TextInputLayout layout(...)` |  |
| 604-604 | package | `TextInputEditText input(...)` |  |
| 608-608 | package | `final SqliteEditor.Column column(...)` |  |
| 609-609 | package | `final Field field(...)` |  |
| 610-610 | package | `final MaterialCheckBox nullBox(...)` |  |
| 611-611 | package | `final boolean blob(...)` |  |
| 613-618 | package | ` FormField(...)` |  |
| 622-622 | package | `final SqliteEditor.RowKey key(...)` |  |
| 623-623 | package | `final Cell[] cells(...)` |  |
| 624-624 | package | `final List<String> names(...)` |  |
| 626-630 | package | ` RowKeyRef(...)` |  |
| 633-650 | protected | `void onDestroy(...)` |  |
