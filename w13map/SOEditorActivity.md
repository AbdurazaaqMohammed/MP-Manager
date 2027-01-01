# SOEditorActivity — 472L  (sha adac134e2013)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/SOEditorActivity.java` · 成员 160 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 106-106 | public | `static final String EXTRA_SO_PATH(...)` |  |
| 107-107 | public | `static final String EXTRA_ORIGINAL_PATH(...)` |  |
| 108-108 | public | `static final String EXTRA_ZIP_PATH(...)` |  |
| 109-109 | public | `static final String EXTRA_ZIP_ENTRY(...)` |  |
| 110-110 | public | `static final String EXTRA_FUNCTION_ADDRESS(...)` |  |
| 111-111 | private | `static final String KEY_EDIT_RESULT(...)` |  |
| 112-112 | private | `static final String KEY_PENDING_FUNCTION_ADDRESS(...)` |  |
| 113-113 | package | `Intent pendingEditResult(...)` |  |
| 114-114 | package | `long pendingFunctionAddress(...)` |  |
| 116-116 | package | `final int TAB_STRUCTURE(...)` |  |
| 117-117 | package | `final int TAB_FUNCTIONS(...)` |  |
| 118-118 | package | `final int TAB_STRINGS(...)` |  |
| 119-119 | package | `final int TAB_SEARCH(...)` |  |
| 122-122 | package | `final int SORT_ADDRESS(...)` |  |
| 123-123 | package | `final int SORT_NAME(...)` |  |
| 124-124 | package | `final int SORT_SIZE(...)` |  |
| 127-127 | package | `final int FILTER_ALL(...)` |  |
| 128-128 | package | `final int FILTER_WITHOUT_PLT(...)` |  |
| 129-129 | package | `final int FILTER_WITH_SYMBOLS(...)` |  |
| 130-130 | package | `final int FILTER_WITHOUT_SYMBOLS(...)` |  |
| 131-131 | package | `final int FILTER_PLT_STUBS(...)` |  |
| 134-134 | package | `final int DFILTER_ALL(...)` |  |
| 135-135 | package | `final int DFILTER_NAMED(...)` |  |
| 136-136 | package | `final int DFILTER_UNNAMED(...)` |  |
| 137-137 | package | `final int DFILTER_ANONYMOUS(...)` |  |
| 139-139 | private | `static final int DT_INIT_ARRAY(...)` |  |
| 140-140 | private | `static final int DT_FINI_ARRAY(...)` |  |
| 142-142 | package | `Toolbar toolbar(...)` |  |
| 143-143 | package | `TabLayout tabLayout(...)` |  |
| 144-144 | package | `LinearLayout body(...)` |  |
| 145-145 | package | `ScrollView scrollView(...)` |  |
| 146-146 | package | `LinearLayout bottomBar(...)` |  |
| 147-147 | package | `ImageButton saveBtn(...)` |  |
| 148-148 | package | `LinearLayout searchBar(...)` |  |
| 149-149 | package | `TextView metadataBar(...)` |  |
| 150-150 | package | `AppCompatEditText searchInput(...)` |  |
| 151-151 | package | `LinearLayout filterToolbar(...)` |  |
| 152-152 | package | `TextView sortLabel(...)` |  |
| 153-153 | package | `TextView filterLabel(...)` |  |
| 155-155 | package | `String soPath(...)` |  |
| 156-156 | package | `String originalPath(...)` |  |
| 157-157 | package | `String zipFilePath(...)` |  |
| 158-158 | package | `String zipEntryPath(...)` |  |
| 159-159 | package | `String fileName(...)` |  |
| 161-161 | package | `ElfParser elf(...)` |  |
| 162-162 | package | `boolean loaded(...)` |  |
| 163-163 | package | `boolean loading(...)` |  |
| 165-165 | package | `boolean isDart(...)` |  |
| 168-168 | package | `List<FunctionEntry> allFunctions(...)` |  |
| 169-169 | package | `List<FunctionEntry> filteredFunctions(...)` |  |
| 172-172 | package | `SOEditorStringsTab stringsTab(...)` |  |
| 173-173 | package | `SOEditorSearchTab searchTab(...)` |  |
| 174-174 | package | `SOEditorStructureTab structureTab(...)` |  |
| 175-175 | package | `SOEditorOverlayScreens overlays(...)` |  |
| 176-176 | package | `SOEditorPatchDialogs patchDialogs(...)` |  |
| 179-179 | package | `SOEditorChrome chrome(...)` |  |
| 180-180 | package | `SOEditorElfLoad elfLoad(...)` |  |
| 181-181 | package | `SOEditorFunctionList functionList(...)` |  |
| 182-182 | package | `SOEditorFunctionNav functionNav(...)` |  |
| 184-184 | package | `void buildUi(...)` |  |
| 185-185 | package | `void loadElf(...)` |  |
| 186-186 | package | `void rebuildFunctionList(...)` |  |
| 187-187 | package | `void applySearchFilter(...)` |  |
| 188-188 | package | `void showSortMenu(...)` |  |
| 189-189 | package | `void showFilterMenu(...)` |  |
| 190-190 | package | `void updateFilterLabel(...)` |  |
| 191-191 | package | `void openFunctionDetail(...)` |  |
| 192-192 | package | `void openDisassemblyAt(...)` |  |
| 193-193 | package | `void showFunctionContextMenu(...)` |  |
| 194-194 | package | `String getFunctionMeta(...)` |  |
| 195-195 | package | `void setFunctionMeta(...)` |  |
| 198-198 | package | `int sortMode(...)` |  |
| 199-199 | package | `boolean sortReverse(...)` |  |
| 202-202 | package | `boolean isDartMode(...)` |  |
| 203-207 | package | `int filterMode(...)` |  |
| 208-208 | package | `SOEditorFunctionList.FunctionAdapter functionAdapter(...)` |  |
| 209-209 | package | `FrameLayout functionPane(...)` |  |
| 210-210 | package | `TextView emptyView(...)` |  |
| 212-212 | package | `int currentTab(...)` |  |
| 213-213 | package | `boolean tabSelectionInitialized(...)` |  |
| 216-216 | package | `public String name(...)` |  |
| 217-217 | package | `public String rawName(...)` |  |
| 218-218 | package | `public String demangledName(...)` |  |
| 219-219 | package | `public String bindName(...)` |  |
| 220-220 | package | `public long va(...)` |  |
| 221-221 | package | `public long size(...)` |  |
| 222-222 | package | `public long fileOffset(...)` |  |
| 223-223 | package | `public String library(...)` |  |
| 224-224 | package | `public boolean isPLT(...)` |  |
| 225-225 | package | `public boolean isPltStub(...)` |  |
| 226-226 | package | `public boolean hasSymbol(...)` |  |
| 227-227 | package | `public boolean isDart(...)` |  |
| 228-228 | package | `public boolean isAnonymous(...)` |  |
| 229-229 | package | `public boolean isAnonymousClosure(...)` |  |
| 230-230 | package | `public boolean isArm32(...)` |  |
| 231-231 | package | `public boolean isThumb(...)` |  |
| 235-261 | protected | `void onCreate(...)` |  |
| 264-272 | protected | `void onSaveInstanceState(...)` |  |
| 275-284 | protected | `void onResume(...)` |  |
| 288-288 | package | `void buildStringTabUi(...)` |  |
| 289-289 | package | `void extractStrings(...)` |  |
| 290-290 | package | `void rebuildStringList(...)` |  |
| 291-291 | private | `void applyStringFilterTo(...)` |  |
| 292-292 | private | `void applyStringSort(...)` |  |
| 293-293 | private | `void scheduleStringSearch(...)` |  |
| 294-294 | private | `void applyStringSearchFilter(...)` |  |
| 295-295 | private | `void renderStringList(...)` |  |
| 296-296 | private | `void updateStringFilterLabel(...)` |  |
| 297-297 | private | `void showStringSortMenu(...)` |  |
| 298-298 | private | `void showStringFilterMenu(...)` |  |
| 299-299 | private | `void showXrefsSheet(...)` |  |
| 300-300 | private | `void refreshXrefTabs(...)` |  |
| 301-302 | private | `void renderXrefRows(...)` |  |
| 303-303 | private | `void updateXrefFooter(...)` |  |
| 311-311 | package | `void buildStructureTabUi(...)` |  |
| 312-312 | package | `void renderStructureTab(...)` |  |
| 313-313 | package | `void applyStructureSearch(...)` |  |
| 314-314 | package | `void showEntryDetail(...)` |  |
| 315-315 | package | `AlertDialog showDialog(...)` |  |
| 317-319 | package | `void updateSaveButtonState(...)` |  |
| 321-321 | package | `void closeOverlayScreen(...)` |  |
| 322-322 | package | `void updateOverlaySaveButton(...)` |  |
| 323-323 | private | `boolean soEditorShowExtraPref(...)` |  |
| 324-324 | package | `boolean soEditorReadableNamesPref(...)` |  |
| 325-325 | package | `void setSoEditorReadableNamesPref(...)` |  |
| 326-326 | package | `void showOverflowMenu(...)` |  |
| 327-327 | package | `void showAddPatchDialog(...)` |  |
| 328-328 | package | `void renderChangesList(...)` |  |
| 332-338 | public | `void onBackPressed(...)` |  |
| 340-340 | package | `void confirmApplyPatches(...)` |  |
| 341-341 | package | `void showDataSheet(...)` |  |
| 344-357 | package | `void reloadFromDiskInternal(...)` |  |
| 362-362 | package | `void buildSearchTabUi(...)` |  |
| 363-363 | package | `void refreshSearchStatus(...)` |  |
| 364-364 | private | `void showSearchDialog(...)` |  |
| 365-365 | private | `void updateDialogCheckboxVisibility(...)` |  |
| 366-366 | private | `void updateDialogHelperText(...)` |  |
| 367-367 | private | `void runSearch(...)` |  |
| 368-368 | package | `void renderSearchResults(...)` |  |
| 369-369 | private | `LinearLayout makeSearchResultRow(...)` |  |
| 374-376 | package | `String formatHex(...)` |  |
| 379-382 | package | `int dp(...)` |  |
| 389-389 | package | `ElfPatchQueue patchQueue(...)` |  |
| 391-391 | package | `volatile List<DartObjectPool.DartStringEntry> cachedDartStrings(...)` |  |
| 394-394 | package | `public String text(...)` |  |
| 395-395 | package | `public String textLower(...)` |  |
| 396-396 | package | `public String subtitle(...)` |  |
| 397-397 | package | `public String addrHexLower(...)` |  |
| 398-398 | package | `public long va(...)` |  |
| 399-399 | package | `public long offset(...)` |  |
| 400-400 | package | `public int size(...)` |  |
| 401-401 | package | `public String section(...)` |  |
| 402-402 | package | `public String encoding(...)` |  |
| 403-403 | package | `public String tag(...)` |  |
| 404-404 | package | `public int score(...)` |  |
| 405-405 | package | `public int poolCount(...)` |  |
| 406-406 | package | `public int indirectCount(...)` |  |
| 407-407 | package | `public boolean hasVa(...)` |  |
| 409-443 | package | `static StringEntry ofDartEntry(...)` |  |
| 445-470 | package | `static StringEntry ofHit(...)` |  |
