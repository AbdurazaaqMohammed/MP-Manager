# FunctionDetailActivity — 460L  (sha 90dc85381e0f)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/FunctionDetailActivity.java` · 成员 155 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 122-122 | package | `final int CTX_EDIT(...)` |  |
| 123-123 | package | `final int CTX_GRAPH(...)` |  |
| 125-125 | package | `final int INSTRUCTION_PAGE_SIZE(...)` |  |
| 126-126 | package | `final int MAX_HEX_BYTES(...)` |  |
| 128-128 | package | `final int XREF_CALL(...)` |  |
| 129-129 | package | `final int XREF_JUMP(...)` |  |
| 130-130 | package | `final int XREF_DATA(...)` |  |
| 132-132 | package | `Toolbar toolbar(...)` |  |
| 133-133 | package | `LinearLayout tabStrip(...)` |  |
| 134-134 | package | `TextView subtitleView(...)` |  |
| 135-135 | package | `ScrollView contentScroll(...)` |  |
| 136-136 | package | `LinearLayout contentContainer(...)` |  |
| 137-137 | package | `LinearLayout bottomBar(...)` |  |
| 138-138 | package | `FunctionDetailHexTab hexTab(...)` |  |
| 139-139 | package | `FunctionDetailXrefsSheet xrefsSheet(...)` |  |
| 140-140 | package | `FunctionDetailEditDialog editDialog(...)` |  |
| 141-141 | package | `FunctionDetailDisasmTab disasmTab(...)` |  |
| 142-142 | package | `FunctionDetailCfgTab cfgTab(...)` |  |
| 143-143 | package | `FunctionDetailDecompileTab decompileTab(...)` |  |
| 144-144 | package | `FunctionDetailPatchOps patchOps(...)` |  |
| 145-145 | package | `FunctionDetailNavigationOps navOps(...)` |  |
| 146-146 | package | `FunctionDetailDiscoveryOps discoveryOps(...)` |  |
| 147-147 | package | `FunctionDetailUiBuilder uiBuilder(...)` |  |
| 148-148 | package | `FunctionDetailUiOps uiOps(...)` |  |
| 150-150 | package | `String soPath(...)` |  |
| 151-151 | package | `String originalPath(...)` |  |
| 152-152 | package | `long functionVa(...)` |  |
| 153-153 | package | `String functionName(...)` |  |
| 154-154 | package | `String functionRawName(...)` |  |
| 155-155 | package | `long functionSize(...)` |  |
| 156-156 | package | `long functionOffset(...)` |  |
| 157-157 | package | `String functionBind(...)` |  |
| 158-158 | package | `String functionLibrary(...)` |  |
| 159-159 | package | `boolean functionArm32(...)` |  |
| 160-160 | package | `boolean functionThumb(...)` |  |
| 161-161 | package | `boolean functionHasSymbol(...)` |  |
| 162-162 | package | `boolean functionIsDart(...)` |  |
| 163-163 | private | `boolean pendingOpenXrefs(...)` |  |
| 164-164 | package | `long selectedInstructionVa(...)` |  |
| 165-165 | package | `Map<Long, DecompileResult> decompileCache(...)` |  |
| 166-168 | package | `final Map<String, List<Map<Long, String>>> DART_CACHE(...)` |  |
| 169-169 | package | `volatile Map<Long, String> dartPoolNotes(...)` |  |
| 170-170 | package | `volatile Map<Long, String> dartFuncNames(...)` |  |
| 173-173 | package | `Deque<Long> backwardHistory(...)` |  |
| 174-174 | package | `Deque<Long> forwardHistory(...)` |  |
| 177-177 | package | `List<ArmFunction> allFunctions(...)` |  |
| 178-178 | package | `Map<Long, ArmFunction> functionByVa(...)` |  |
| 179-179 | package | `ArmFunction currentFunction(...)` |  |
| 180-180 | package | `List<ArmInstruction> instructions(...)` |  |
| 181-181 | package | `List<DisasmLine> insnModel(...)` |  |
| 182-182 | package | `CfgSnapshot currentCfg(...)` |  |
| 184-184 | package | `CfgGraph widgetCfg(...)` |  |
| 185-185 | package | `boolean isArm64(...)` |  |
| 186-186 | package | `boolean supportedElf(...)` |  |
| 187-187 | package | `boolean analyzing(...)` |  |
| 188-188 | package | `boolean analysisFailed(...)` |  |
| 189-189 | package | `String analysisError(...)` |  |
| 190-190 | package | `boolean instructionsLoading(...)` |  |
| 191-191 | package | `String loadError(...)` |  |
| 192-192 | package | `int loadedBytes(...)` |  |
| 193-193 | package | `int loadToken(...)` |  |
| 194-194 | package | `int visibleInstructionCount(...)` |  |
| 197-197 | package | `int currentTab(...)` |  |
| 198-198 | package | `Map<Integer, TextView> tabLabels(...)` |  |
| 199-199 | package | `Map<Integer, View> tabUnderlines(...)` |  |
| 200-200 | package | `Map<Long, View> renderedInstructionRows(...)` |  |
| 201-201 | package | `long pendingScrollVa(...)` |  |
| 204-204 | package | `TextView backwardBtn(...)` |  |
| 205-205 | package | `TextView forwardBtn(...)` |  |
| 206-206 | package | `TextView ctxBtn(...)` |  |
| 207-207 | package | `TextView xrefsBtn(...)` |  |
| 208-208 | package | `TextView indexBtn(...)` |  |
| 209-209 | package | `ImageButton saveBtn(...)` |  |
| 210-210 | package | `ImageButton overflowBtn(...)` |  |
| 213-213 | package | `ElfPatchQueue patchQueue(...)` |  |
| 214-214 | package | `Deque<SOEditorShared.PatchUndoOp> patchUndoStack(...)` |  |
| 215-215 | package | `Deque<SOEditorShared.PatchUndoOp> patchRedoStack(...)` |  |
| 216-216 | package | `boolean savingPatches(...)` |  |
| 219-219 | package | `View overlayScreenView(...)` |  |
| 220-220 | package | `LinearLayout changesListContainer(...)` |  |
| 221-221 | package | `TextView changesEmptyView(...)` |  |
| 222-222 | package | `ImageButton overlaySaveBtn(...)` |  |
| 226-269 | protected | `void onCreate(...)` |  |
| 272-286 | protected | `void onSaveInstanceState(...)` |  |
| 300-300 | package | `void navigateToFunction(...)` |  |
| 301-301 | package | `void navigateToAddress(...)` |  |
| 302-302 | package | `void scrollToInstruction(...)` |  |
| 303-303 | package | `void navigateBackward(...)` |  |
| 304-304 | package | `void navigateForward(...)` |  |
| 305-305 | package | `void updateToolbarSubtitle(...)` |  |
| 308-308 | package | `void buildUi(...)` |  |
| 309-309 | package | `void addTabButton(...)` |  |
| 310-310 | package | `void switchTab(...)` |  |
| 311-311 | package | `void refreshTabStrip(...)` |  |
| 312-312 | package | `TextView bottomActionButton(...)` |  |
| 313-313 | package | `View dividerView(...)` |  |
| 314-314 | package | `void updateBottomBar(...)` |  |
| 315-315 | package | `void onContextAction(...)` |  |
| 316-316 | package | `void showCfgDialog(...)` |  |
| 317-317 | package | `void showIndexMenu(...)` |  |
| 318-318 | package | `void startAnalysis(...)` |  |
| 319-319 | package | `void loadFunctionCode(...)` |  |
| 320-320 | package | `void loadMoreCode(...)` |  |
| 321-321 | package | `void applyFunction(...)` |  |
| 322-322 | package | `CfgGraph toWidgetCfg(...)` |  |
| 326-328 | package | `NativeInspectPort port(...)` |  |
| 331-331 | package | `ArmFunction findFunction(...)` |  |
| 332-332 | package | `int findInstructionIndex(...)` |  |
| 333-333 | package | `String getDisplayName(...)` |  |
| 337-371 | package | `void renderCurrentTab(...)` |  |
| 374-380 | package | `void applySpan(...)` |  |
| 382-391 | package | `void renderPlaceholderTab(...)` |  |
| 393-393 | private | `void renderHexTab(...)` |  |
| 396-396 | private | `void renderDisassemblyTab(...)` |  |
| 397-397 | package | `RowPalette currentPalette(...)` |  |
| 398-398 | package | `SpannableStringBuilder highlightAsmSyntax(...)` |  |
| 399-399 | private | `void renderControlFlowList(...)` |  |
| 400-400 | private | `void renderDecompileTab(...)` |  |
| 401-401 | package | `String dartSemanticAnnotation(...)` |  |
| 406-408 | package | `String formatDartStyleAsm(...)` |  |
| 415-415 | package | `void showXrefsSheet(...)` |  |
| 416-416 | package | `void copyToClipboard(...)` |  |
| 421-421 | package | `void showEditInstructionsDialog(...)` |  |
| 422-422 | package | `void showEditInstructionsDialog(...)` |  |
| 426-426 | package | `void confirmApplyPatches(...)` |  |
| 427-427 | package | `void showDetailOverflowMenu(...)` |  |
| 428-428 | package | `void updateSaveButtonState(...)` |  |
| 429-429 | package | `void updateOverlaySaveButton(...)` |  |
| 430-430 | package | `void renderChangesList(...)` |  |
| 431-431 | private | `void closeOverlayScreen(...)` |  |
| 434-440 | public | `void onBackPressed(...)` |  |
| 442-444 | package | `String describeInstructionSemantics(...)` |  |
| 448-450 | package | `String formatHex(...)` |  |
| 453-455 | package | `int withAlpha(...)` |  |
| 456-459 | package | `int dp(...)` |  |
