# FunctionDetailActivity — 2589L  (sha 5e1f9e553eb2)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/FunctionDetailActivity.java` · 成员 175 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 125-125 | private | `static final int INSTRUCTION_PAGE_SIZE(...)` |  |
| 126-126 | package | `final int MAX_HEX_BYTES(...)` |  |
| 128-128 | package | `final int XREF_CALL(...)` |  |
| 129-129 | package | `final int XREF_JUMP(...)` |  |
| 130-130 | package | `final int XREF_DATA(...)` |  |
| 132-132 | private | `Toolbar toolbar(...)` |  |
| 133-133 | private | `LinearLayout tabStrip(...)` |  |
| 134-134 | private | `TextView subtitleView(...)` |  |
| 135-135 | private | `ScrollView contentScroll(...)` |  |
| 136-136 | package | `LinearLayout contentContainer(...)` |  |
| 137-137 | package | `LinearLayout bottomBar(...)` |  |
| 138-138 | package | `FunctionDetailHexTab hexTab(...)` |  |
| 139-139 | package | `FunctionDetailXrefsSheet xrefsSheet(...)` |  |
| 141-141 | package | `String soPath(...)` |  |
| 142-142 | private | `String originalPath(...)` |  |
| 143-143 | package | `long functionVa(...)` |  |
| 144-144 | private | `String functionName(...)` |  |
| 145-145 | private | `String functionRawName(...)` |  |
| 146-146 | package | `long functionSize(...)` |  |
| 147-147 | package | `long functionOffset(...)` |  |
| 148-148 | private | `String functionBind(...)` |  |
| 149-149 | private | `String functionLibrary(...)` |  |
| 150-150 | private | `boolean functionArm32(...)` |  |
| 151-151 | private | `boolean functionThumb(...)` |  |
| 152-152 | private | `boolean functionHasSymbol(...)` |  |
| 153-153 | private | `boolean functionIsDart(...)` |  |
| 154-154 | private | `boolean pendingOpenXrefs(...)` |  |
| 155-155 | private | `long selectedInstructionVa(...)` |  |
| 156-156 | private | `final Map<Long, DecompileResult> decompileCache(...)` |  |
| 157-159 | private | `static final Map<String, List<Map<Long, String>>> DART_CACHE(...)` |  |
| 160-160 | private | `volatile Map<Long, String> dartPoolNotes(...)` |  |
| 161-161 | private | `volatile Map<Long, String> dartFuncNames(...)` |  |
| 164-164 | private | `final Deque<Long> backwardHistory(...)` |  |
| 165-165 | private | `final Deque<Long> forwardHistory(...)` |  |
| 168-168 | private | `final List<ArmFunction> allFunctions(...)` |  |
| 169-169 | package | `Map<Long, ArmFunction> functionByVa(...)` |  |
| 170-170 | package | `ArmFunction currentFunction(...)` |  |
| 171-171 | package | `List<ArmInstruction> instructions(...)` |  |
| 172-172 | private | `final List<DisasmLine> insnModel(...)` |  |
| 173-173 | private | `CfgSnapshot currentCfg(...)` |  |
| 175-175 | private | `CfgGraph widgetCfg(...)` |  |
| 176-176 | package | `boolean isArm64(...)` |  |
| 177-177 | private | `boolean supportedElf(...)` |  |
| 178-178 | private | `boolean analyzing(...)` |  |
| 179-179 | private | `boolean analysisFailed(...)` |  |
| 180-180 | private | `String analysisError(...)` |  |
| 181-181 | private | `boolean instructionsLoading(...)` |  |
| 182-182 | private | `String loadError(...)` |  |
| 183-183 | private | `int loadedBytes(...)` |  |
| 184-184 | private | `int loadToken(...)` |  |
| 185-185 | private | `int visibleInstructionCount(...)` |  |
| 188-188 | private | `int currentTab(...)` |  |
| 189-189 | private | `final Map<Integer, TextView> tabLabels(...)` |  |
| 190-190 | private | `final Map<Integer, View> tabUnderlines(...)` |  |
| 191-191 | private | `final Map<Long, View> renderedInstructionRows(...)` |  |
| 192-192 | private | `long pendingScrollVa(...)` |  |
| 195-195 | private | `TextView backwardBtn(...)` |  |
| 196-196 | private | `TextView forwardBtn(...)` |  |
| 197-197 | private | `TextView ctxBtn(...)` |  |
| 198-198 | private | `TextView xrefsBtn(...)` |  |
| 199-199 | private | `TextView indexBtn(...)` |  |
| 200-200 | private | `ImageButton saveBtn(...)` |  |
| 201-201 | private | `ImageButton overflowBtn(...)` |  |
| 204-204 | private | `final ElfPatchQueue patchQueue(...)` |  |
| 205-205 | private | `final Deque<SOEditorShared.PatchUndoOp> patchUndoStack(...)` |  |
| 206-206 | private | `final Deque<SOEditorShared.PatchUndoOp> patchRedoStack(...)` |  |
| 207-207 | private | `boolean savingPatches(...)` |  |
| 210-210 | private | `View overlayScreenView(...)` |  |
| 211-211 | private | `LinearLayout changesListContainer(...)` |  |
| 212-212 | private | `TextView changesEmptyView(...)` |  |
| 213-213 | private | `ImageButton overlaySaveBtn(...)` |  |
| 216-216 | package | `int addr(...)` |  |
| 217-217 | package | `int branch(...)` |  |
| 218-218 | package | `int ret(...)` |  |
| 219-219 | package | `int load(...)` |  |
| 220-220 | package | `int normal(...)` |  |
| 221-221 | package | `int hex(...)` |  |
| 225-268 | protected | `void onCreate(...)` |  |
| 271-285 | protected | `void onSaveInstanceState(...)` |  |
| 287-451 | private | `void buildUi(...)` |  |
| 453-491 | private | `void addTabButton(...)` |  |
| 493-500 | private | `void switchTab(...)` |  |
| 502-522 | private | `void refreshTabStrip(...)` |  |
| 526-545 | private | `TextView bottomActionButton(...)` |  |
| 547-554 | private | `View dividerView(...)` |  |
| 556-587 | private | `void updateBottomBar(...)` |  |
| 589-597 | private | `void onContextAction(...)` |  |
| 599-607 | private | `void showCfgDialog(...)` |  |
| 609-639 | private | `void showIndexMenu(...)` |  |
| 643-656 | private | `void navigateToFunction(...)` |  |
| 658-692 | package | `void navigateToAddress(...)` |  |
| 694-712 | private | `void scrollToInstruction(...)` |  |
| 714-724 | private | `void navigateBackward(...)` |  |
| 726-736 | private | `void navigateForward(...)` |  |
| 738-753 | private | `ArmFunction popValidFunction(...)` |  |
| 755-763 | private | `void updateToolbarSubtitle(...)` |  |
| 767-769 | package | `NativeInspectPort port(...)` |  |
| 771-897 | private | `void startAnalysis(...)` |  |
| 899-909 | private | `ArmFunction buildFallbackFunction(...)` |  |
| 911-971 | private | `void loadFunctionCode(...)` |  |
| 973-1035 | private | `void loadMoreCode(...)` |  |
| 1037-1051 | private | `void applyFunction(...)` |  |
| 1054-1060 | private | `static CfgGraph toWidgetCfg(...)` |  |
| 1062-1069 | private | `ArmFunction findFunction(...)` |  |
| 1071-1077 | private | `int findInstructionIndex(...)` |  |
| 1079-1085 | package | `String getDisplayName(...)` |  |
| 1089-1123 | private | `void renderCurrentTab(...)` |  |
| 1125-1178 | private | `void renderDecompileTab(...)` |  |
| 1180-1221 | private | `void displayDecompiledResult(...)` |  |
| 1223-1245 | private | `static CharSequence highlightCode(...)` |  |
| 1247-1253 | private | `static void applySpan(...)` |  |
| 1255-1264 | package | `void renderPlaceholderTab(...)` |  |
| 1266-1266 | private | `void renderHexTab(...)` |  |
| 1269-1278 | private | `RowPalette currentPalette(...)` |  |
| 1280-1311 | private | `ArmFunction findNeighborFunction(...)` |  |
| 1313-1317 | private | `void addFunctionHeaderDivider(...)` |  |
| 1319-1379 | private | `void addBoundaryHeaderRow(...)` |  |
| 1381-1516 | private | `void renderDisassemblyTab(...)` |  |
| 1518-1525 | private | `void appendInstructionRows(...)` |  |
| 1527-1558 | private | `void addDisassemblyFooter(...)` |  |
| 1560-1713 | private | `LinearLayout makeInsnRow(...)` |  |
| 1715-1721 | private | `void applyInsnRowSelectionBg(...)` |  |
| 1724-1726 | private | `static String formatDartStyleAsm(...)` |  |
| 1728-1752 | private | `SpannableStringBuilder highlightAsmSyntax(...)` |  |
| 1754-1850 | private | `void renderControlFlowList(...)` |  |
| 1853-1924 | private | `String dartSemanticAnnotation(...)` |  |
| 1926-2073 | private | `LinearLayout makeBlockCard(...)` |  |
| 2075-2079 | private | `String instMnemonic(...)` |  |
| 2083-2083 | private | `void showXrefsSheet(...)` |  |
| 2084-2084 | private | `void copyToClipboard(...)` |  |
| 2089-2099 | package | `void showEditInstructionsDialog(...)` |  |
| 2101-2253 | private | `void showEditInstructionsDialog(...)` |  |
| 2255-2270 | private | `static String formatDataFallbackInitial(...)` |  |
| 2277-2281 | private | `static byte[] assembleEditBytes(...)` | Assembles ARM64 instructions, or parses .word/.inst/raw hex bytes for |
| 2283-2328 | private | `void queueInstructionPatch(...)` |  |
| 2332-2342 | private | `void undoLastPatchChange(...)` |  |
| 2344-2354 | private | `void redoLastPatchChange(...)` |  |
| 2356-2358 | private | `void updateSaveButtonState(...)` |  |
| 2360-2362 | private | `void updateOverlaySaveButton(...)` |  |
| 2364-2390 | private | `void showDetailOverflowMenu(...)` |  |
| 2392-2412 | private | `void showChangesOverflowMenu(...)` |  |
| 2416-2431 | private | `LinearLayout createOverlayScaffold(...)` |  |
| 2433-2442 | private | `void closeOverlayScreen(...)` |  |
| 2444-2449 | private | `void openChangesScreen(...)` |  |
| 2451-2488 | private | `void renderChangesList(...)` |  |
| 2492-2495 | private | `void confirmApplyPatches(...)` |  |
| 2497-2544 | private | `void applyPatches(...)` |  |
| 2546-2559 | private | `static void verifyPatchesOnDisk(...)` |  |
| 2563-2569 | public | `void onBackPressed(...)` |  |
| 2571-2573 | private | `static String describeInstructionSemantics(...)` |  |
| 2577-2579 | package | `String formatHex(...)` |  |
| 2582-2584 | package | `int withAlpha(...)` |  |
| 2585-2588 | package | `int dp(...)` |  |
