# SOEditorActivity — 1871L  (sha 3fa46d319c98)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/SOEditorActivity.java` · 成员 195 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 114-114 | private | `long pendingFunctionAddress(...)` |  |
| 116-116 | package | `final int TAB_STRUCTURE(...)` |  |
| 117-117 | package | `final int TAB_FUNCTIONS(...)` |  |
| 118-118 | package | `final int TAB_STRINGS(...)` |  |
| 119-119 | package | `final int TAB_SEARCH(...)` |  |
| 122-122 | private | `static final int SORT_ADDRESS(...)` |  |
| 123-123 | private | `static final int SORT_NAME(...)` |  |
| 124-124 | private | `static final int SORT_SIZE(...)` |  |
| 127-127 | private | `static final int FILTER_ALL(...)` |  |
| 128-128 | private | `static final int FILTER_WITHOUT_PLT(...)` |  |
| 129-129 | private | `static final int FILTER_WITH_SYMBOLS(...)` |  |
| 130-130 | private | `static final int FILTER_WITHOUT_SYMBOLS(...)` |  |
| 131-131 | private | `static final int FILTER_PLT_STUBS(...)` |  |
| 134-134 | private | `static final int DFILTER_ALL(...)` |  |
| 135-135 | private | `static final int DFILTER_NAMED(...)` |  |
| 136-136 | private | `static final int DFILTER_UNNAMED(...)` |  |
| 137-137 | private | `static final int DFILTER_ANONYMOUS(...)` |  |
| 139-139 | private | `static final int DT_INIT_ARRAY(...)` |  |
| 140-140 | private | `static final int DT_FINI_ARRAY(...)` |  |
| 142-142 | private | `Toolbar toolbar(...)` |  |
| 143-143 | private | `TabLayout tabLayout(...)` |  |
| 144-144 | package | `LinearLayout body(...)` |  |
| 145-145 | private | `ScrollView scrollView(...)` |  |
| 146-146 | package | `LinearLayout bottomBar(...)` |  |
| 147-147 | private | `ImageButton saveBtn(...)` |  |
| 148-148 | private | `LinearLayout searchBar(...)` |  |
| 149-149 | private | `TextView metadataBar(...)` |  |
| 150-150 | private | `AppCompatEditText searchInput(...)` |  |
| 151-151 | private | `LinearLayout filterToolbar(...)` |  |
| 152-152 | private | `TextView sortLabel(...)` |  |
| 153-153 | private | `TextView filterLabel(...)` |  |
| 155-155 | package | `String soPath(...)` |  |
| 156-156 | package | `String originalPath(...)` |  |
| 157-157 | package | `String zipFilePath(...)` |  |
| 158-158 | package | `String zipEntryPath(...)` |  |
| 159-159 | package | `String fileName(...)` |  |
| 161-161 | package | `ElfParser elf(...)` |  |
| 162-162 | private | `boolean loaded(...)` |  |
| 163-163 | private | `boolean loading(...)` |  |
| 165-165 | package | `boolean isDart(...)` |  |
| 168-168 | package | `List<FunctionEntry> allFunctions(...)` |  |
| 169-169 | private | `List<FunctionEntry> filteredFunctions(...)` |  |
| 172-172 | package | `SOEditorStringsTab stringsTab(...)` |  |
| 173-173 | package | `SOEditorSearchTab searchTab(...)` |  |
| 174-174 | package | `SOEditorStructureTab structureTab(...)` |  |
| 175-175 | package | `SOEditorOverlayScreens overlays(...)` |  |
| 176-176 | package | `SOEditorPatchDialogs patchDialogs(...)` |  |
| 179-179 | private | `int sortMode(...)` |  |
| 180-180 | private | `boolean sortReverse(...)` |  |
| 183-183 | private | `boolean isDartMode(...)` |  |
| 184-188 | private | `int filterMode(...)` |  |
| 189-189 | package | `FunctionAdapter functionAdapter(...)` |  |
| 190-190 | package | `FrameLayout functionPane(...)` |  |
| 191-191 | private | `TextView emptyView(...)` |  |
| 193-193 | package | `int currentTab(...)` |  |
| 194-194 | private | `boolean tabSelectionInitialized(...)` |  |
| 197-197 | package | `public String name(...)` |  |
| 198-198 | package | `public String rawName(...)` |  |
| 199-199 | package | `public String demangledName(...)` |  |
| 200-200 | package | `public String bindName(...)` |  |
| 201-201 | package | `public long va(...)` |  |
| 202-202 | package | `public long size(...)` |  |
| 203-203 | package | `public long fileOffset(...)` |  |
| 204-204 | package | `public String library(...)` |  |
| 205-205 | package | `public boolean isPLT(...)` |  |
| 206-206 | package | `public boolean isPltStub(...)` |  |
| 207-207 | package | `public boolean hasSymbol(...)` |  |
| 208-208 | package | `public boolean isDart(...)` |  |
| 209-209 | package | `public boolean isAnonymous(...)` |  |
| 210-210 | package | `public boolean isAnonymousClosure(...)` |  |
| 211-211 | package | `public boolean isArm32(...)` |  |
| 212-212 | package | `public boolean isThumb(...)` |  |
| 216-242 | protected | `void onCreate(...)` |  |
| 245-253 | protected | `void onSaveInstanceState(...)` |  |
| 256-265 | protected | `void onResume(...)` |  |
| 267-656 | private | `void buildUi(...)` |  |
| 658-662 | private | `void refreshTabTextColors(...)` |  |
| 664-774 | private | `void onTabChanged(...)` |  |
| 776-781 | private | `void topDividerVisible(...)` |  |
| 783-786 | private | `void bottomDividerVisible(...)` |  |
| 788-794 | private | `View getDividerAt(...)` |  |
| 796-799 | private | `void showPlaceholderTab(...)` |  |
| 802-802 | private | `void buildStringTabUi(...)` |  |
| 803-803 | private | `void extractStrings(...)` |  |
| 804-804 | private | `void rebuildStringList(...)` |  |
| 805-805 | private | `void applyStringFilterTo(...)` |  |
| 806-806 | private | `void applyStringSort(...)` |  |
| 807-807 | private | `void scheduleStringSearch(...)` |  |
| 808-808 | private | `void applyStringSearchFilter(...)` |  |
| 809-809 | private | `void renderStringList(...)` |  |
| 810-810 | private | `void updateStringFilterLabel(...)` |  |
| 811-811 | private | `void showStringSortMenu(...)` |  |
| 812-812 | private | `void showStringFilterMenu(...)` |  |
| 813-813 | private | `void showXrefsSheet(...)` |  |
| 814-814 | private | `void refreshXrefTabs(...)` |  |
| 815-816 | private | `void renderXrefRows(...)` |  |
| 817-817 | private | `void updateXrefFooter(...)` |  |
| 825-825 | private | `void buildStructureTabUi(...)` |  |
| 826-826 | package | `void renderStructureTab(...)` |  |
| 827-827 | private | `void applyStructureSearch(...)` |  |
| 828-828 | package | `void showEntryDetail(...)` |  |
| 829-829 | package | `AlertDialog showDialog(...)` |  |
| 831-833 | package | `void updateSaveButtonState(...)` |  |
| 835-835 | package | `void closeOverlayScreen(...)` |  |
| 836-836 | package | `void updateOverlaySaveButton(...)` |  |
| 837-837 | private | `boolean soEditorShowExtraPref(...)` |  |
| 838-838 | private | `boolean soEditorReadableNamesPref(...)` |  |
| 839-839 | private | `void setSoEditorReadableNamesPref(...)` |  |
| 840-840 | private | `void showOverflowMenu(...)` |  |
| 841-841 | package | `void showAddPatchDialog(...)` |  |
| 842-842 | package | `void renderChangesList(...)` |  |
| 846-852 | public | `void onBackPressed(...)` |  |
| 854-854 | package | `void confirmApplyPatches(...)` |  |
| 855-855 | private | `void showDataSheet(...)` |  |
| 858-871 | package | `void reloadFromDiskInternal(...)` |  |
| 876-876 | private | `void buildSearchTabUi(...)` |  |
| 877-877 | private | `void refreshSearchStatus(...)` |  |
| 878-878 | private | `void showSearchDialog(...)` |  |
| 879-879 | private | `void updateDialogCheckboxVisibility(...)` |  |
| 880-880 | private | `void updateDialogHelperText(...)` |  |
| 881-881 | private | `void runSearch(...)` |  |
| 882-882 | private | `void renderSearchResults(...)` |  |
| 883-883 | private | `LinearLayout makeSearchResultRow(...)` |  |
| 887-918 | private | `void loadElf(...)` |  |
| 920-994 | private | `void parseElf(...)` |  |
| 996-1012 | private | `boolean detectDart(...)` |  |
| 1014-1037 | private | `void onElfLoaded(...)` |  |
| 1040-1055 | private | `FunctionEntry findFunctionByAddress(...)` |  |
| 1057-1080 | private | `void buildMetadataBar(...)` |  |
| 1084-1098 | private | `void rebuildFunctionList(...)` |  |
| 1100-1137 | private | `void applyFilterTo(...)` |  |
| 1139-1157 | private | `void applySort(...)` |  |
| 1159-1170 | private | `void applySearchFilter(...)` |  |
| 1172-1187 | private | `List<FunctionEntry> findMatchingFunctions(...)` |  |
| 1189-1206 | private | `void submitFunctionList(...)` |  |
| 1209-1209 | package | `private List<FunctionEntry> items(...)` |  |
| 1211-1214 | package | `void submit(...)` |  |
| 1218-1267 | package | `public ViewHolder onCreateViewHolder(...)` |  |
| 1270-1300 | package | `public void onBindViewHolder(...)` |  |
| 1303-1305 | package | `public int getItemCount(...)` |  |
| 1308-1308 | package | `final ImageView icon(...)` |  |
| 1309-1309 | package | `final TextView nameView(...)` |  |
| 1310-1310 | package | `final TextView subView(...)` |  |
| 1312-1317 | package | ` ViewHolder(...)` |  |
| 1324-1324 | package | `final String label(...)` |  |
| 1325-1325 | package | `final int count(...)` |  |
| 1326-1326 | package | `final boolean dividerAfter(...)` |  |
| 1327-1327 | package | `final Runnable action(...)` |  |
| 1328-1328 | package | `boolean selected(...)` |  |
| 1330-1336 | package | ` PanelRow(...)` |  |
| 1339-1385 | private | `void showSortMenu(...)` |  |
| 1387-1458 | private | `void showFilterMenu(...)` |  |
| 1460-1515 | private | `View makeRadioPanelRow(...)` |  |
| 1517-1552 | private | `void appendCheckPanelRow(...)` |  |
| 1554-1579 | private | `void showAnchoredPanel(...)` |  |
| 1581-1588 | private | `void applyFunctionNames(...)` |  |
| 1590-1596 | private | `boolean hasDemangledFunctionNames(...)` |  |
| 1598-1607 | private | `void updateSortLabel(...)` |  |
| 1609-1630 | private | `void updateFilterLabel(...)` |  |
| 1634-1678 | private | `void showFunctionContextMenu(...)` |  |
| 1680-1698 | private | `void showFunctionMetaInputDialog(...)` |  |
| 1700-1704 | package | `String getFunctionMeta(...)` |  |
| 1706-1714 | package | `void setFunctionMeta(...)` |  |
| 1716-1722 | private | `void copyTextToClipboard(...)` |  |
| 1724-1726 | private | `void openDisassemblyAt(...)` |  |
| 1728-1756 | package | `void openFunctionDetail(...)` |  |
| 1758-1769 | private | `void putWritebackMetadata(...)` |  |
| 1773-1775 | package | `String formatHex(...)` |  |
| 1778-1781 | package | `int dp(...)` |  |
| 1788-1788 | package | `ElfPatchQueue patchQueue(...)` |  |
| 1790-1790 | package | `volatile List<DartObjectPool.DartStringEntry> cachedDartStrings(...)` |  |
| 1793-1793 | package | `public String text(...)` |  |
| 1794-1794 | package | `public String textLower(...)` |  |
| 1795-1795 | package | `public String subtitle(...)` |  |
| 1796-1796 | package | `public String addrHexLower(...)` |  |
| 1797-1797 | package | `public long va(...)` |  |
| 1798-1798 | package | `public long offset(...)` |  |
| 1799-1799 | package | `public int size(...)` |  |
| 1800-1800 | package | `public String section(...)` |  |
| 1801-1801 | package | `public String encoding(...)` |  |
| 1802-1802 | package | `public String tag(...)` |  |
| 1803-1803 | package | `public int score(...)` |  |
| 1804-1804 | package | `public int poolCount(...)` |  |
| 1805-1805 | package | `public int indirectCount(...)` |  |
| 1806-1806 | package | `public boolean hasVa(...)` |  |
| 1808-1842 | package | `static StringEntry ofDartEntry(...)` |  |
| 1844-1869 | package | `static StringEntry ofHit(...)` |  |
