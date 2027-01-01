# FunctionDetailActivity — 462L  (sha e7c36be9bffe)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/FunctionDetailActivity.java` · 成员 157 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 149-149 | package | `FunctionDetailAnalysisOps analysisOps(...)` |  |
| 150-150 | package | `FunctionDetailCodeOps codeOps(...)` |  |
| 152-152 | package | `String soPath(...)` |  |
| 153-153 | package | `String originalPath(...)` |  |
| 154-154 | package | `long functionVa(...)` |  |
| 155-155 | package | `String functionName(...)` |  |
| 156-156 | package | `String functionRawName(...)` |  |
| 157-157 | package | `long functionSize(...)` |  |
| 158-158 | package | `long functionOffset(...)` |  |
| 159-159 | package | `String functionBind(...)` |  |
| 160-160 | package | `String functionLibrary(...)` |  |
| 161-161 | package | `boolean functionArm32(...)` |  |
| 162-162 | package | `boolean functionThumb(...)` |  |
| 163-163 | package | `boolean functionHasSymbol(...)` |  |
| 164-164 | package | `boolean functionIsDart(...)` |  |
| 165-165 | private | `boolean pendingOpenXrefs(...)` |  |
| 166-166 | package | `long selectedInstructionVa(...)` |  |
| 167-167 | package | `Map<Long, DecompileResult> decompileCache(...)` |  |
| 168-170 | package | `final Map<String, List<Map<Long, String>>> DART_CACHE(...)` |  |
| 171-171 | package | `volatile Map<Long, String> dartPoolNotes(...)` |  |
| 172-172 | package | `volatile Map<Long, String> dartFuncNames(...)` |  |
| 175-175 | package | `Deque<Long> backwardHistory(...)` |  |
| 176-176 | package | `Deque<Long> forwardHistory(...)` |  |
| 179-179 | package | `List<ArmFunction> allFunctions(...)` |  |
| 180-180 | package | `Map<Long, ArmFunction> functionByVa(...)` |  |
| 181-181 | package | `ArmFunction currentFunction(...)` |  |
| 182-182 | package | `List<ArmInstruction> instructions(...)` |  |
| 183-183 | package | `List<DisasmLine> insnModel(...)` |  |
| 184-184 | package | `CfgSnapshot currentCfg(...)` |  |
| 186-186 | package | `CfgGraph widgetCfg(...)` |  |
| 187-187 | package | `boolean isArm64(...)` |  |
| 188-188 | package | `boolean supportedElf(...)` |  |
| 189-189 | package | `boolean analyzing(...)` |  |
| 190-190 | package | `boolean analysisFailed(...)` |  |
| 191-191 | package | `String analysisError(...)` |  |
| 192-192 | package | `boolean instructionsLoading(...)` |  |
| 193-193 | package | `String loadError(...)` |  |
| 194-194 | package | `int loadedBytes(...)` |  |
| 195-195 | package | `int loadToken(...)` |  |
| 196-196 | package | `int visibleInstructionCount(...)` |  |
| 199-199 | package | `int currentTab(...)` |  |
| 200-200 | package | `Map<Integer, TextView> tabLabels(...)` |  |
| 201-201 | package | `Map<Integer, View> tabUnderlines(...)` |  |
| 202-202 | package | `Map<Long, View> renderedInstructionRows(...)` |  |
| 203-203 | package | `long pendingScrollVa(...)` |  |
| 206-206 | package | `TextView backwardBtn(...)` |  |
| 207-207 | package | `TextView forwardBtn(...)` |  |
| 208-208 | package | `TextView ctxBtn(...)` |  |
| 209-209 | package | `TextView xrefsBtn(...)` |  |
| 210-210 | package | `TextView indexBtn(...)` |  |
| 211-211 | package | `ImageButton saveBtn(...)` |  |
| 212-212 | package | `ImageButton overflowBtn(...)` |  |
| 215-215 | package | `ElfPatchQueue patchQueue(...)` |  |
| 216-216 | package | `Deque<SOEditorShared.PatchUndoOp> patchUndoStack(...)` |  |
| 217-217 | package | `Deque<SOEditorShared.PatchUndoOp> patchRedoStack(...)` |  |
| 218-218 | package | `boolean savingPatches(...)` |  |
| 221-221 | package | `View overlayScreenView(...)` |  |
| 222-222 | package | `LinearLayout changesListContainer(...)` |  |
| 223-223 | package | `TextView changesEmptyView(...)` |  |
| 224-224 | package | `ImageButton overlaySaveBtn(...)` |  |
| 228-271 | protected | `void onCreate(...)` |  |
| 274-288 | protected | `void onSaveInstanceState(...)` |  |
| 302-302 | package | `void navigateToFunction(...)` |  |
| 303-303 | package | `void navigateToAddress(...)` |  |
| 304-304 | package | `void scrollToInstruction(...)` |  |
| 305-305 | package | `void navigateBackward(...)` |  |
| 306-306 | package | `void navigateForward(...)` |  |
| 307-307 | package | `void updateToolbarSubtitle(...)` |  |
| 310-310 | package | `void buildUi(...)` |  |
| 311-311 | package | `void addTabButton(...)` |  |
| 312-312 | package | `void switchTab(...)` |  |
| 313-313 | package | `void refreshTabStrip(...)` |  |
| 314-314 | package | `TextView bottomActionButton(...)` |  |
| 315-315 | package | `View dividerView(...)` |  |
| 316-316 | package | `void updateBottomBar(...)` |  |
| 317-317 | package | `void onContextAction(...)` |  |
| 318-318 | package | `void showCfgDialog(...)` |  |
| 319-319 | package | `void showIndexMenu(...)` |  |
| 320-320 | package | `void startAnalysis(...)` |  |
| 321-321 | package | `void loadFunctionCode(...)` |  |
| 322-322 | package | `void loadMoreCode(...)` |  |
| 323-323 | package | `void applyFunction(...)` |  |
| 324-324 | package | `CfgGraph toWidgetCfg(...)` |  |
| 328-330 | package | `NativeInspectPort port(...)` |  |
| 333-333 | package | `ArmFunction findFunction(...)` |  |
| 334-334 | package | `int findInstructionIndex(...)` |  |
| 335-335 | package | `String getDisplayName(...)` |  |
| 339-373 | package | `void renderCurrentTab(...)` |  |
| 376-382 | package | `void applySpan(...)` |  |
| 384-393 | package | `void renderPlaceholderTab(...)` |  |
| 395-395 | private | `void renderHexTab(...)` |  |
| 398-398 | private | `void renderDisassemblyTab(...)` |  |
| 399-399 | package | `RowPalette currentPalette(...)` |  |
| 400-400 | package | `SpannableStringBuilder highlightAsmSyntax(...)` |  |
| 401-401 | private | `void renderControlFlowList(...)` |  |
| 402-402 | private | `void renderDecompileTab(...)` |  |
| 403-403 | package | `String dartSemanticAnnotation(...)` |  |
| 408-410 | package | `String formatDartStyleAsm(...)` |  |
| 417-417 | package | `void showXrefsSheet(...)` |  |
| 418-418 | package | `void copyToClipboard(...)` |  |
| 423-423 | package | `void showEditInstructionsDialog(...)` |  |
| 424-424 | package | `void showEditInstructionsDialog(...)` |  |
| 428-428 | package | `void confirmApplyPatches(...)` |  |
| 429-429 | package | `void showDetailOverflowMenu(...)` |  |
| 430-430 | package | `void updateSaveButtonState(...)` |  |
| 431-431 | package | `void updateOverlaySaveButton(...)` |  |
| 432-432 | package | `void renderChangesList(...)` |  |
| 433-433 | private | `void closeOverlayScreen(...)` |  |
| 436-442 | public | `void onBackPressed(...)` |  |
| 444-446 | package | `String describeInstructionSemantics(...)` |  |
| 450-452 | package | `String formatHex(...)` |  |
| 455-457 | package | `int withAlpha(...)` |  |
| 458-461 | package | `int dp(...)` |  |
