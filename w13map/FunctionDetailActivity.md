# FunctionDetailActivity — 1871L  (sha 91932dc69845)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/FunctionDetailActivity.java` · 成员 161 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 100-100 | public | `static final String EXTRA_SO_PATH(...)` |  |
| 101-101 | public | `static final String EXTRA_ORIGINAL_PATH(...)` |  |
| 102-102 | public | `static final String EXTRA_FUNCTION_VA(...)` |  |
| 103-103 | public | `static final String EXTRA_FUNCTION_NAME(...)` |  |
| 104-104 | public | `static final String EXTRA_FUNCTION_RAW_NAME(...)` |  |
| 105-105 | public | `static final String EXTRA_FUNCTION_DEMANGLED(...)` |  |
| 106-106 | public | `static final String EXTRA_FUNCTION_LIBRARY(...)` |  |
| 107-107 | public | `static final String EXTRA_FUNCTION_SIZE(...)` |  |
| 108-108 | public | `static final String EXTRA_FUNCTION_OFFSET(...)` |  |
| 109-109 | public | `static final String EXTRA_FUNCTION_BIND(...)` |  |
| 110-110 | public | `static final String EXTRA_FUNCTION_ARM32(...)` |  |
| 111-111 | public | `static final String EXTRA_FUNCTION_THUMB(...)` |  |
| 112-112 | public | `static final String EXTRA_FUNCTION_HAS_SYMBOL(...)` |  |
| 113-113 | public | `static final String EXTRA_FUNCTION_IS_DART(...)` |  |
| 114-114 | public | `static final String EXTRA_INITIAL_TAB(...)` |  |
| 115-115 | public | `static final String EXTRA_OPEN_XREFS(...)` |  |
| 117-117 | public | `static final int TAB_HEX(...)` |  |
| 118-118 | public | `static final int TAB_DISASSEMBLY(...)` |  |
| 119-119 | public | `static final int TAB_DECOMPILE(...)` |  |
| 120-120 | public | `static final int TAB_CONTROL_FLOW(...)` |  |
| 122-122 | private | `static final int CTX_EDIT(...)` |  |
| 123-123 | private | `static final int CTX_GRAPH(...)` |  |
| 125-125 | package | `final int INSTRUCTION_PAGE_SIZE(...)` |  |
| 126-126 | package | `final int MAX_HEX_BYTES(...)` |  |
| 128-128 | package | `final int XREF_CALL(...)` |  |
| 129-129 | package | `final int XREF_JUMP(...)` |  |
| 130-130 | package | `final int XREF_DATA(...)` |  |
| 132-132 | private | `Toolbar toolbar(...)` |  |
| 133-133 | private | `LinearLayout tabStrip(...)` |  |
| 134-134 | package | `TextView subtitleView(...)` |  |
| 135-135 | package | `ScrollView contentScroll(...)` |  |
| 136-136 | package | `LinearLayout contentContainer(...)` |  |
| 137-137 | package | `LinearLayout bottomBar(...)` |  |
| 138-138 | package | `FunctionDetailHexTab hexTab(...)` |  |
| 139-139 | package | `FunctionDetailXrefsSheet xrefsSheet(...)` |  |
| 140-140 | package | `FunctionDetailEditDialog editDialog(...)` |  |
| 141-141 | package | `FunctionDetailDisasmTab disasmTab(...)` |  |
| 143-143 | package | `String soPath(...)` |  |
| 144-144 | private | `String originalPath(...)` |  |
| 145-145 | package | `long functionVa(...)` |  |
| 146-146 | private | `String functionName(...)` |  |
| 147-147 | private | `String functionRawName(...)` |  |
| 148-148 | package | `long functionSize(...)` |  |
| 149-149 | package | `long functionOffset(...)` |  |
| 150-150 | private | `String functionBind(...)` |  |
| 151-151 | package | `String functionLibrary(...)` |  |
| 152-152 | private | `boolean functionArm32(...)` |  |
| 153-153 | private | `boolean functionThumb(...)` |  |
| 154-154 | private | `boolean functionHasSymbol(...)` |  |
| 155-155 | package | `boolean functionIsDart(...)` |  |
| 156-156 | private | `boolean pendingOpenXrefs(...)` |  |
| 157-157 | package | `long selectedInstructionVa(...)` |  |
| 158-158 | private | `final Map<Long, DecompileResult> decompileCache(...)` |  |
| 159-161 | private | `static final Map<String, List<Map<Long, String>>> DART_CACHE(...)` |  |
| 162-162 | package | `volatile Map<Long, String> dartPoolNotes(...)` |  |
| 163-163 | package | `volatile Map<Long, String> dartFuncNames(...)` |  |
| 166-166 | private | `final Deque<Long> backwardHistory(...)` |  |
| 167-167 | private | `final Deque<Long> forwardHistory(...)` |  |
| 170-170 | package | `List<ArmFunction> allFunctions(...)` |  |
| 171-171 | package | `Map<Long, ArmFunction> functionByVa(...)` |  |
| 172-172 | package | `ArmFunction currentFunction(...)` |  |
| 173-173 | package | `List<ArmInstruction> instructions(...)` |  |
| 174-174 | private | `final List<DisasmLine> insnModel(...)` |  |
| 175-175 | private | `CfgSnapshot currentCfg(...)` |  |
| 177-177 | private | `CfgGraph widgetCfg(...)` |  |
| 178-178 | package | `boolean isArm64(...)` |  |
| 179-179 | package | `boolean supportedElf(...)` |  |
| 180-180 | private | `boolean analyzing(...)` |  |
| 181-181 | private | `boolean analysisFailed(...)` |  |
| 182-182 | private | `String analysisError(...)` |  |
| 183-183 | package | `boolean instructionsLoading(...)` |  |
| 184-184 | package | `String loadError(...)` |  |
| 185-185 | package | `int loadedBytes(...)` |  |
| 186-186 | private | `int loadToken(...)` |  |
| 187-187 | package | `int visibleInstructionCount(...)` |  |
| 190-190 | private | `int currentTab(...)` |  |
| 191-191 | private | `final Map<Integer, TextView> tabLabels(...)` |  |
| 192-192 | private | `final Map<Integer, View> tabUnderlines(...)` |  |
| 193-193 | package | `Map<Long, View> renderedInstructionRows(...)` |  |
| 194-194 | package | `long pendingScrollVa(...)` |  |
| 197-197 | private | `TextView backwardBtn(...)` |  |
| 198-198 | private | `TextView forwardBtn(...)` |  |
| 199-199 | private | `TextView ctxBtn(...)` |  |
| 200-200 | private | `TextView xrefsBtn(...)` |  |
| 201-201 | private | `TextView indexBtn(...)` |  |
| 202-202 | private | `ImageButton saveBtn(...)` |  |
| 203-203 | private | `ImageButton overflowBtn(...)` |  |
| 206-206 | package | `ElfPatchQueue patchQueue(...)` |  |
| 207-207 | package | `Deque<SOEditorShared.PatchUndoOp> patchUndoStack(...)` |  |
| 208-208 | package | `Deque<SOEditorShared.PatchUndoOp> patchRedoStack(...)` |  |
| 209-209 | private | `boolean savingPatches(...)` |  |
| 212-212 | private | `View overlayScreenView(...)` |  |
| 213-213 | package | `LinearLayout changesListContainer(...)` |  |
| 214-214 | private | `TextView changesEmptyView(...)` |  |
| 215-215 | private | `ImageButton overlaySaveBtn(...)` |  |
| 219-262 | protected | `void onCreate(...)` |  |
| 265-279 | protected | `void onSaveInstanceState(...)` |  |
| 281-445 | private | `void buildUi(...)` |  |
| 447-485 | private | `void addTabButton(...)` |  |
| 487-494 | private | `void switchTab(...)` |  |
| 496-516 | private | `void refreshTabStrip(...)` |  |
| 520-539 | private | `TextView bottomActionButton(...)` |  |
| 541-548 | private | `View dividerView(...)` |  |
| 550-581 | package | `void updateBottomBar(...)` |  |
| 583-591 | private | `void onContextAction(...)` |  |
| 593-601 | private | `void showCfgDialog(...)` |  |
| 603-633 | private | `void showIndexMenu(...)` |  |
| 637-650 | package | `void navigateToFunction(...)` |  |
| 652-686 | package | `void navigateToAddress(...)` |  |
| 688-706 | private | `void scrollToInstruction(...)` |  |
| 708-718 | private | `void navigateBackward(...)` |  |
| 720-730 | private | `void navigateForward(...)` |  |
| 732-747 | private | `ArmFunction popValidFunction(...)` |  |
| 749-757 | private | `void updateToolbarSubtitle(...)` |  |
| 761-763 | package | `NativeInspectPort port(...)` |  |
| 765-891 | private | `void startAnalysis(...)` |  |
| 893-903 | private | `ArmFunction buildFallbackFunction(...)` |  |
| 905-965 | private | `void loadFunctionCode(...)` |  |
| 967-1029 | package | `void loadMoreCode(...)` |  |
| 1031-1045 | private | `void applyFunction(...)` |  |
| 1048-1054 | private | `static CfgGraph toWidgetCfg(...)` |  |
| 1056-1063 | private | `ArmFunction findFunction(...)` |  |
| 1065-1071 | package | `int findInstructionIndex(...)` |  |
| 1073-1079 | package | `String getDisplayName(...)` |  |
| 1083-1117 | private | `void renderCurrentTab(...)` |  |
| 1119-1172 | private | `void renderDecompileTab(...)` |  |
| 1174-1215 | private | `void displayDecompiledResult(...)` |  |
| 1217-1239 | private | `static CharSequence highlightCode(...)` |  |
| 1241-1247 | package | `void applySpan(...)` |  |
| 1249-1258 | package | `void renderPlaceholderTab(...)` |  |
| 1260-1260 | private | `void renderHexTab(...)` |  |
| 1263-1263 | private | `void renderDisassemblyTab(...)` |  |
| 1264-1264 | package | `RowPalette currentPalette(...)` |  |
| 1265-1265 | package | `SpannableStringBuilder highlightAsmSyntax(...)` |  |
| 1270-1272 | package | `String formatDartStyleAsm(...)` |  |
| 1275-1371 | private | `void renderControlFlowList(...)` |  |
| 1374-1445 | package | `String dartSemanticAnnotation(...)` |  |
| 1447-1594 | private | `LinearLayout makeBlockCard(...)` |  |
| 1596-1600 | private | `String instMnemonic(...)` |  |
| 1604-1604 | private | `void showXrefsSheet(...)` |  |
| 1605-1605 | package | `void copyToClipboard(...)` |  |
| 1610-1610 | package | `void showEditInstructionsDialog(...)` |  |
| 1611-1611 | package | `void showEditInstructionsDialog(...)` |  |
| 1614-1624 | private | `void undoLastPatchChange(...)` |  |
| 1626-1636 | private | `void redoLastPatchChange(...)` |  |
| 1638-1640 | package | `void updateSaveButtonState(...)` |  |
| 1642-1644 | package | `void updateOverlaySaveButton(...)` |  |
| 1646-1672 | private | `void showDetailOverflowMenu(...)` |  |
| 1674-1694 | private | `void showChangesOverflowMenu(...)` |  |
| 1698-1713 | private | `LinearLayout createOverlayScaffold(...)` |  |
| 1715-1724 | private | `void closeOverlayScreen(...)` |  |
| 1726-1731 | private | `void openChangesScreen(...)` |  |
| 1733-1770 | package | `void renderChangesList(...)` |  |
| 1774-1777 | private | `void confirmApplyPatches(...)` |  |
| 1779-1826 | private | `void applyPatches(...)` |  |
| 1828-1841 | private | `static void verifyPatchesOnDisk(...)` |  |
| 1845-1851 | public | `void onBackPressed(...)` |  |
| 1853-1855 | package | `String describeInstructionSemantics(...)` |  |
| 1859-1861 | package | `String formatHex(...)` |  |
| 1864-1866 | package | `int withAlpha(...)` |  |
| 1867-1870 | package | `int dp(...)` |  |
