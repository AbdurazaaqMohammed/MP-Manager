# FunctionDetailActivity — 472L  (sha 031e08e8d450)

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
| 142-142 | package | `FunctionDetailSearchOps searchOps(...)` |  |
| 143-143 | package | `FunctionDetailCfgTab cfgTab(...)` |  |
| 144-144 | package | `FunctionDetailDecompileTab decompileTab(...)` |  |
| 145-145 | package | `FunctionDetailPatchOps patchOps(...)` |  |
| 146-146 | package | `FunctionDetailNavigationOps navOps(...)` |  |
| 147-147 | package | `FunctionDetailDiscoveryOps discoveryOps(...)` |  |
| 148-148 | package | `FunctionDetailUiBuilder uiBuilder(...)` |  |
| 149-149 | package | `FunctionDetailUiOps uiOps(...)` |  |
| 151-151 | package | `String soPath(...)` |  |
| 152-152 | package | `String originalPath(...)` |  |
| 153-153 | package | `long functionVa(...)` |  |
| 154-154 | package | `String functionName(...)` |  |
| 155-155 | package | `String functionRawName(...)` |  |
| 156-156 | package | `long functionSize(...)` |  |
| 157-157 | package | `long functionOffset(...)` |  |
| 158-158 | package | `String functionBind(...)` |  |
| 159-159 | package | `String functionLibrary(...)` |  |
| 160-160 | package | `boolean functionArm32(...)` |  |
| 161-161 | package | `boolean functionThumb(...)` |  |
| 162-162 | package | `boolean functionHasSymbol(...)` |  |
| 163-163 | package | `boolean functionIsDart(...)` |  |
| 164-164 | private | `boolean pendingOpenXrefs(...)` |  |
| 165-165 | package | `long selectedInstructionVa(...)` |  |
| 166-166 | package | `Map<Long, DecompileResult> decompileCache(...)` |  |
| 167-169 | package | `final Map<String, List<Map<Long, String>>> DART_CACHE(...)` |  |
| 170-170 | package | `volatile Map<Long, String> dartPoolNotes(...)` |  |
| 171-171 | package | `volatile Map<Long, String> dartFuncNames(...)` |  |
| 174-174 | package | `Deque<Long> backwardHistory(...)` |  |
| 175-175 | package | `Deque<Long> forwardHistory(...)` |  |
| 178-178 | package | `List<ArmFunction> allFunctions(...)` |  |
| 179-179 | package | `Map<Long, ArmFunction> functionByVa(...)` |  |
| 180-180 | package | `ArmFunction currentFunction(...)` |  |
| 181-181 | package | `List<ArmInstruction> instructions(...)` |  |
| 182-182 | package | `List<DisasmLine> insnModel(...)` |  |
| 183-183 | package | `CfgSnapshot currentCfg(...)` |  |
| 185-185 | package | `CfgGraph widgetCfg(...)` |  |
| 186-186 | package | `boolean isArm64(...)` |  |
| 187-187 | package | `boolean supportedElf(...)` |  |
| 188-188 | package | `boolean analyzing(...)` |  |
| 189-189 | package | `boolean analysisFailed(...)` |  |
| 190-190 | package | `String analysisError(...)` |  |
| 191-191 | package | `boolean instructionsLoading(...)` |  |
| 192-192 | package | `String loadError(...)` |  |
| 193-193 | package | `int loadedBytes(...)` |  |
| 194-194 | package | `int loadToken(...)` |  |
| 195-195 | package | `int visibleInstructionCount(...)` |  |
| 198-198 | package | `int currentTab(...)` |  |
| 199-199 | package | `Map<Integer, TextView> tabLabels(...)` |  |
| 200-200 | package | `Map<Integer, View> tabUnderlines(...)` |  |
| 201-201 | package | `Map<Long, View> renderedInstructionRows(...)` |  |
| 202-202 | package | `long pendingScrollVa(...)` |  |
| 205-205 | package | `TextView backwardBtn(...)` |  |
| 206-206 | package | `TextView forwardBtn(...)` |  |
| 207-207 | package | `TextView ctxBtn(...)` |  |
| 208-208 | package | `TextView xrefsBtn(...)` |  |
| 209-209 | package | `TextView indexBtn(...)` |  |
| 210-210 | package | `ImageButton saveBtn(...)` |  |
| 211-211 | package | `ImageButton overflowBtn(...)` |  |
| 214-214 | package | `ElfPatchQueue patchQueue(...)` |  |
| 215-215 | package | `Deque<SOEditorShared.PatchUndoOp> patchUndoStack(...)` |  |
| 216-216 | package | `Deque<SOEditorShared.PatchUndoOp> patchRedoStack(...)` |  |
| 217-217 | package | `boolean savingPatches(...)` |  |
| 220-220 | package | `View overlayScreenView(...)` |  |
| 221-221 | package | `LinearLayout changesListContainer(...)` |  |
| 222-222 | package | `TextView changesEmptyView(...)` |  |
| 223-223 | package | `ImageButton overlaySaveBtn(...)` |  |
| 227-270 | protected | `void onCreate(...)` |  |
| 273-287 | protected | `void onSaveInstanceState(...)` |  |
| 301-301 | package | `void navigateToFunction(...)` |  |
| 302-302 | package | `void navigateToAddress(...)` |  |
| 303-303 | package | `void scrollToInstruction(...)` |  |
| 304-304 | package | `void navigateBackward(...)` |  |
| 305-305 | package | `void navigateForward(...)` |  |
| 306-306 | package | `void updateToolbarSubtitle(...)` |  |
| 309-309 | package | `void buildUi(...)` |  |
| 310-310 | package | `void addTabButton(...)` |  |
| 311-311 | package | `void switchTab(...)` |  |
| 312-312 | package | `void refreshTabStrip(...)` |  |
| 313-313 | package | `TextView bottomActionButton(...)` |  |
| 314-314 | package | `View dividerView(...)` |  |
| 315-315 | package | `void updateBottomBar(...)` |  |
| 316-316 | package | `void onContextAction(...)` |  |
| 317-317 | package | `void showCfgDialog(...)` |  |
| 318-318 | package | `void showIndexMenu(...)` |  |
| 319-319 | package | `void startAnalysis(...)` |  |
| 320-320 | package | `void loadFunctionCode(...)` |  |
| 321-321 | package | `void loadMoreCode(...)` |  |
| 322-322 | package | `void applyFunction(...)` |  |
| 323-323 | package | `CfgGraph toWidgetCfg(...)` |  |
| 327-329 | package | `NativeInspectPort port(...)` |  |
| 332-332 | package | `ArmFunction findFunction(...)` |  |
| 333-333 | package | `int findInstructionIndex(...)` |  |
| 334-334 | package | `String getDisplayName(...)` |  |
| 338-377 | package | `void renderCurrentTab(...)` |  |
| 380-383 | protected | `void onDestroy(...)` |  |
| 386-392 | package | `void applySpan(...)` |  |
| 394-403 | package | `void renderPlaceholderTab(...)` |  |
| 405-405 | private | `void renderHexTab(...)` |  |
| 408-408 | private | `void renderDisassemblyTab(...)` |  |
| 409-409 | package | `RowPalette currentPalette(...)` |  |
| 410-410 | package | `SpannableStringBuilder highlightAsmSyntax(...)` |  |
| 411-411 | private | `void renderControlFlowList(...)` |  |
| 412-412 | private | `void renderDecompileTab(...)` |  |
| 413-413 | package | `String dartSemanticAnnotation(...)` |  |
| 418-420 | package | `String formatDartStyleAsm(...)` |  |
| 427-427 | package | `void showXrefsSheet(...)` |  |
| 428-428 | package | `void copyToClipboard(...)` |  |
| 433-433 | package | `void showEditInstructionsDialog(...)` |  |
| 434-434 | package | `void showEditInstructionsDialog(...)` |  |
| 438-438 | package | `void confirmApplyPatches(...)` |  |
| 439-439 | package | `void showDetailOverflowMenu(...)` |  |
| 440-440 | package | `void updateSaveButtonState(...)` |  |
| 441-441 | package | `void updateOverlaySaveButton(...)` |  |
| 442-442 | package | `void renderChangesList(...)` |  |
| 443-443 | private | `void closeOverlayScreen(...)` |  |
| 446-452 | public | `void onBackPressed(...)` |  |
| 454-456 | package | `String describeInstructionSemantics(...)` |  |
| 460-462 | package | `String formatHex(...)` |  |
| 465-467 | package | `int withAlpha(...)` |  |
| 468-471 | package | `int dp(...)` |  |
