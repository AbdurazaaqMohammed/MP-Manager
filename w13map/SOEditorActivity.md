# SOEditorActivity — 507L  (sha 2e5549b89fea)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/SOEditorActivity.java` · 成员 159 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 107-107 | public | `static final String EXTRA_SO_PATH(...)` |  |
| 108-108 | public | `static final String EXTRA_ORIGINAL_PATH(...)` |  |
| 109-109 | public | `static final String EXTRA_ZIP_PATH(...)` |  |
| 110-110 | public | `static final String EXTRA_ZIP_ENTRY(...)` |  |
| 111-111 | public | `static final String EXTRA_FUNCTION_ADDRESS(...)` |  |
| 112-112 | private | `static final String KEY_EDIT_RESULT(...)` |  |
| 113-113 | private | `static final String KEY_PENDING_FUNCTION_ADDRESS(...)` |  |
| 114-114 | package | `Intent pendingEditResult(...)` |  |
| 115-115 | package | `long pendingFunctionAddress(...)` |  |
| 117-117 | package | `final int TAB_STRUCTURE(...)` |  |
| 118-118 | package | `final int TAB_FUNCTIONS(...)` |  |
| 119-119 | package | `final int TAB_STRINGS(...)` |  |
| 120-120 | package | `final int TAB_SEARCH(...)` |  |
| 123-123 | package | `final int SORT_ADDRESS(...)` |  |
| 124-124 | package | `final int SORT_NAME(...)` |  |
| 125-125 | package | `final int SORT_SIZE(...)` |  |
| 128-128 | package | `final int FILTER_ALL(...)` |  |
| 129-129 | package | `final int FILTER_WITHOUT_PLT(...)` |  |
| 130-130 | package | `final int FILTER_WITH_SYMBOLS(...)` |  |
| 131-131 | package | `final int FILTER_WITHOUT_SYMBOLS(...)` |  |
| 132-132 | package | `final int FILTER_PLT_STUBS(...)` |  |
| 135-135 | package | `final int DFILTER_ALL(...)` |  |
| 136-136 | package | `final int DFILTER_NAMED(...)` |  |
| 137-137 | package | `final int DFILTER_UNNAMED(...)` |  |
| 138-138 | package | `final int DFILTER_ANONYMOUS(...)` |  |
| 141-141 | package | `Toolbar toolbar(...)` |  |
| 142-142 | package | `TabLayout tabLayout(...)` |  |
| 143-143 | package | `LinearLayout body(...)` |  |
| 144-144 | package | `ScrollView scrollView(...)` |  |
| 145-145 | package | `LinearLayout bottomBar(...)` |  |
| 146-146 | package | `ImageButton saveBtn(...)` |  |
| 147-147 | package | `LinearLayout searchBar(...)` |  |
| 148-148 | package | `TextView metadataBar(...)` |  |
| 149-149 | package | `AppCompatEditText searchInput(...)` |  |
| 150-150 | package | `LinearLayout filterToolbar(...)` |  |
| 151-151 | package | `TextView sortLabel(...)` |  |
| 152-152 | package | `TextView filterLabel(...)` |  |
| 154-154 | package | `String soPath(...)` |  |
| 155-155 | package | `String originalPath(...)` |  |
| 156-156 | package | `String zipFilePath(...)` |  |
| 157-157 | package | `String zipEntryPath(...)` |  |
| 158-158 | package | `String fileName(...)` |  |
| 160-160 | package | `ElfParser elf(...)` |  |
| 161-161 | package | `boolean loaded(...)` |  |
| 162-162 | package | `boolean loading(...)` |  |
| 164-164 | package | `boolean isDart(...)` |  |
| 167-167 | package | `List<FunctionEntry> allFunctions(...)` |  |
| 168-168 | package | `List<FunctionEntry> filteredFunctions(...)` |  |
| 171-171 | package | `SOEditorStringsTab stringsTab(...)` |  |
| 172-172 | package | `SOEditorSearchTab searchTab(...)` |  |
| 173-173 | package | `SOEditorStructureTab structureTab(...)` |  |
| 174-174 | package | `SOEditorOverlayScreens overlays(...)` |  |
| 175-175 | package | `SOEditorPatchDialogs patchDialogs(...)` |  |
| 178-178 | package | `SOEditorChrome chrome(...)` |  |
| 179-179 | package | `SOEditorElfLoad elfLoad(...)` |  |
| 180-180 | package | `SOEditorFunctionList functionList(...)` |  |
| 181-181 | package | `SOEditorFunctionNav functionNav(...)` |  |
| 183-183 | package | `void buildUi(...)` |  |
| 184-184 | package | `void loadElf(...)` |  |
| 185-185 | package | `void rebuildFunctionList(...)` |  |
| 186-186 | package | `void applySearchFilter(...)` |  |
| 187-187 | package | `void showSortMenu(...)` |  |
| 188-188 | package | `void showFilterMenu(...)` |  |
| 189-189 | package | `void updateFilterLabel(...)` |  |
| 190-190 | package | `void openFunctionDetail(...)` |  |
| 191-191 | package | `void openDisassemblyAt(...)` |  |
| 192-192 | package | `void showFunctionContextMenu(...)` |  |
| 193-193 | package | `String getFunctionMeta(...)` |  |
| 194-194 | package | `void setFunctionMeta(...)` |  |
| 197-197 | package | `int sortMode(...)` |  |
| 198-198 | package | `boolean sortReverse(...)` |  |
| 201-201 | package | `boolean isDartMode(...)` |  |
| 202-206 | package | `int filterMode(...)` |  |
| 207-207 | package | `SOEditorFunctionList.FunctionAdapter functionAdapter(...)` |  |
| 208-208 | package | `FrameLayout functionPane(...)` |  |
| 209-209 | package | `TextView emptyView(...)` |  |
| 211-211 | package | `int currentTab(...)` |  |
| 212-212 | package | `boolean tabSelectionInitialized(...)` |  |
| 215-215 | package | `public String name(...)` |  |
| 216-216 | package | `public String rawName(...)` |  |
| 217-217 | package | `public String demangledName(...)` |  |
| 218-218 | package | `public String bindName(...)` |  |
| 219-219 | package | `public long va(...)` |  |
| 220-220 | package | `public long size(...)` |  |
| 221-221 | package | `public long fileOffset(...)` |  |
| 222-222 | package | `public String library(...)` |  |
| 223-223 | package | `public boolean isPLT(...)` |  |
| 224-224 | package | `public boolean isPltStub(...)` |  |
| 225-225 | package | `public boolean hasSymbol(...)` |  |
| 226-226 | package | `public boolean isDart(...)` |  |
| 227-227 | package | `public boolean isAnonymous(...)` |  |
| 228-228 | package | `public boolean isAnonymousClosure(...)` |  |
| 229-229 | package | `public boolean isArm32(...)` |  |
| 230-230 | package | `public boolean isThumb(...)` |  |
| 234-260 | protected | `void onCreate(...)` |  |
| 263-271 | protected | `void onSaveInstanceState(...)` |  |
| 274-283 | protected | `void onResume(...)` |  |
| 287-287 | package | `void buildStringTabUi(...)` |  |
| 288-288 | package | `void extractStrings(...)` |  |
| 289-289 | package | `void rebuildStringList(...)` |  |
| 290-290 | private | `void applyStringFilterTo(...)` |  |
| 291-291 | private | `void applyStringSort(...)` |  |
| 292-292 | private | `void scheduleStringSearch(...)` |  |
| 293-293 | private | `void applyStringSearchFilter(...)` |  |
| 294-294 | private | `void renderStringList(...)` |  |
| 295-295 | private | `void updateStringFilterLabel(...)` |  |
| 296-296 | private | `void showStringSortMenu(...)` |  |
| 297-297 | private | `void showStringFilterMenu(...)` |  |
| 298-298 | private | `void showXrefsSheet(...)` |  |
| 299-299 | private | `void refreshXrefTabs(...)` |  |
| 300-301 | private | `void renderXrefRows(...)` |  |
| 302-302 | private | `void updateXrefFooter(...)` |  |
| 310-310 | package | `void buildStructureTabUi(...)` |  |
| 311-311 | package | `void renderStructureTab(...)` |  |
| 312-312 | package | `void applyStructureSearch(...)` |  |
| 313-313 | package | `void showEntryDetail(...)` |  |
| 314-314 | package | `AlertDialog showDialog(...)` |  |
| 316-318 | package | `void updateSaveButtonState(...)` |  |
| 320-320 | package | `void closeOverlayScreen(...)` |  |
| 321-321 | package | `void updateOverlaySaveButton(...)` |  |
| 322-322 | private | `boolean soEditorShowExtraPref(...)` |  |
| 323-323 | package | `boolean soEditorReadableNamesPref(...)` |  |
| 324-324 | package | `void setSoEditorReadableNamesPref(...)` |  |
| 325-325 | package | `void showOverflowMenu(...)` |  |
| 326-326 | package | `void showAddPatchDialog(...)` |  |
| 327-327 | package | `void renderChangesList(...)` |  |
| 331-337 | public | `void onBackPressed(...)` |  |
| 339-339 | package | `void confirmApplyPatches(...)` |  |
| 340-340 | package | `void showDataSheet(...)` |  |
| 343-356 | package | `void reloadFromDiskInternal(...)` |  |
| 359-392 | package | `boolean queueDynamicPatch(...)` |  |
| 397-397 | package | `void buildSearchTabUi(...)` |  |
| 398-398 | package | `void refreshSearchStatus(...)` |  |
| 399-399 | private | `void showSearchDialog(...)` |  |
| 400-400 | private | `void updateDialogCheckboxVisibility(...)` |  |
| 401-401 | private | `void updateDialogHelperText(...)` |  |
| 402-402 | private | `void runSearch(...)` |  |
| 403-403 | package | `void renderSearchResults(...)` |  |
| 404-404 | private | `LinearLayout makeSearchResultRow(...)` |  |
| 409-411 | package | `String formatHex(...)` |  |
| 414-417 | package | `int dp(...)` |  |
| 424-424 | package | `ElfPatchQueue patchQueue(...)` |  |
| 426-426 | package | `volatile List<DartObjectPool.DartStringEntry> cachedDartStrings(...)` |  |
| 429-429 | package | `public String text(...)` |  |
| 430-430 | package | `public String textLower(...)` |  |
| 431-431 | package | `public String subtitle(...)` |  |
| 432-432 | package | `public String addrHexLower(...)` |  |
| 433-433 | package | `public long va(...)` |  |
| 434-434 | package | `public long offset(...)` |  |
| 435-435 | package | `public int size(...)` |  |
| 436-436 | package | `public String section(...)` |  |
| 437-437 | package | `public String encoding(...)` |  |
| 438-438 | package | `public String tag(...)` |  |
| 439-439 | package | `public int score(...)` |  |
| 440-440 | package | `public int poolCount(...)` |  |
| 441-441 | package | `public int indirectCount(...)` |  |
| 442-442 | package | `public boolean hasVa(...)` |  |
| 444-478 | package | `static StringEntry ofDartEntry(...)` |  |
| 480-505 | package | `static StringEntry ofHit(...)` |  |
