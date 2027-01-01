# FunctionDetailActivity — 789L  (sha d3e650f96042)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/FunctionDetailActivity.java` · 成员 152 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 142-142 | package | `FunctionDetailCfgTab cfgTab(...)` |  |
| 143-143 | package | `FunctionDetailDecompileTab decompileTab(...)` |  |
| 144-144 | package | `FunctionDetailPatchOps patchOps(...)` |  |
| 145-145 | package | `FunctionDetailNavigationOps navOps(...)` |  |
| 146-146 | package | `FunctionDetailDiscoveryOps discoveryOps(...)` |  |
| 148-148 | package | `String soPath(...)` |  |
| 149-149 | package | `String originalPath(...)` |  |
| 150-150 | package | `long functionVa(...)` |  |
| 151-151 | package | `String functionName(...)` |  |
| 152-152 | package | `String functionRawName(...)` |  |
| 153-153 | package | `long functionSize(...)` |  |
| 154-154 | package | `long functionOffset(...)` |  |
| 155-155 | package | `String functionBind(...)` |  |
| 156-156 | package | `String functionLibrary(...)` |  |
| 157-157 | package | `boolean functionArm32(...)` |  |
| 158-158 | package | `boolean functionThumb(...)` |  |
| 159-159 | package | `boolean functionHasSymbol(...)` |  |
| 160-160 | package | `boolean functionIsDart(...)` |  |
| 161-161 | private | `boolean pendingOpenXrefs(...)` |  |
| 162-162 | package | `long selectedInstructionVa(...)` |  |
| 163-163 | package | `Map<Long, DecompileResult> decompileCache(...)` |  |
| 164-166 | package | `final Map<String, List<Map<Long, String>>> DART_CACHE(...)` |  |
| 167-167 | package | `volatile Map<Long, String> dartPoolNotes(...)` |  |
| 168-168 | package | `volatile Map<Long, String> dartFuncNames(...)` |  |
| 171-171 | package | `Deque<Long> backwardHistory(...)` |  |
| 172-172 | package | `Deque<Long> forwardHistory(...)` |  |
| 175-175 | package | `List<ArmFunction> allFunctions(...)` |  |
| 176-176 | package | `Map<Long, ArmFunction> functionByVa(...)` |  |
| 177-177 | package | `ArmFunction currentFunction(...)` |  |
| 178-178 | package | `List<ArmInstruction> instructions(...)` |  |
| 179-179 | package | `List<DisasmLine> insnModel(...)` |  |
| 180-180 | package | `CfgSnapshot currentCfg(...)` |  |
| 182-182 | package | `CfgGraph widgetCfg(...)` |  |
| 183-183 | package | `boolean isArm64(...)` |  |
| 184-184 | package | `boolean supportedElf(...)` |  |
| 185-185 | package | `boolean analyzing(...)` |  |
| 186-186 | package | `boolean analysisFailed(...)` |  |
| 187-187 | package | `String analysisError(...)` |  |
| 188-188 | package | `boolean instructionsLoading(...)` |  |
| 189-189 | package | `String loadError(...)` |  |
| 190-190 | package | `int loadedBytes(...)` |  |
| 191-191 | package | `int loadToken(...)` |  |
| 192-192 | package | `int visibleInstructionCount(...)` |  |
| 195-195 | package | `int currentTab(...)` |  |
| 196-196 | private | `final Map<Integer, TextView> tabLabels(...)` |  |
| 197-197 | private | `final Map<Integer, View> tabUnderlines(...)` |  |
| 198-198 | package | `Map<Long, View> renderedInstructionRows(...)` |  |
| 199-199 | package | `long pendingScrollVa(...)` |  |
| 202-202 | private | `TextView backwardBtn(...)` |  |
| 203-203 | private | `TextView forwardBtn(...)` |  |
| 204-204 | private | `TextView ctxBtn(...)` |  |
| 205-205 | private | `TextView xrefsBtn(...)` |  |
| 206-206 | private | `TextView indexBtn(...)` |  |
| 207-207 | package | `ImageButton saveBtn(...)` |  |
| 208-208 | private | `ImageButton overflowBtn(...)` |  |
| 211-211 | package | `ElfPatchQueue patchQueue(...)` |  |
| 212-212 | package | `Deque<SOEditorShared.PatchUndoOp> patchUndoStack(...)` |  |
| 213-213 | package | `Deque<SOEditorShared.PatchUndoOp> patchRedoStack(...)` |  |
| 214-214 | package | `boolean savingPatches(...)` |  |
| 217-217 | package | `View overlayScreenView(...)` |  |
| 218-218 | package | `LinearLayout changesListContainer(...)` |  |
| 219-219 | package | `TextView changesEmptyView(...)` |  |
| 220-220 | package | `ImageButton overlaySaveBtn(...)` |  |
| 224-267 | protected | `void onCreate(...)` |  |
| 270-284 | protected | `void onSaveInstanceState(...)` |  |
| 286-450 | private | `void buildUi(...)` |  |
| 452-490 | private | `void addTabButton(...)` |  |
| 492-499 | private | `void switchTab(...)` |  |
| 501-521 | package | `void refreshTabStrip(...)` |  |
| 525-544 | private | `TextView bottomActionButton(...)` |  |
| 546-553 | private | `View dividerView(...)` |  |
| 555-586 | package | `void updateBottomBar(...)` |  |
| 588-596 | private | `void onContextAction(...)` |  |
| 598-606 | package | `void showCfgDialog(...)` |  |
| 608-638 | private | `void showIndexMenu(...)` |  |
| 642-642 | package | `void navigateToFunction(...)` |  |
| 643-643 | package | `void navigateToAddress(...)` |  |
| 644-644 | package | `void scrollToInstruction(...)` |  |
| 645-645 | private | `void navigateBackward(...)` |  |
| 646-646 | private | `void navigateForward(...)` |  |
| 647-647 | package | `void updateToolbarSubtitle(...)` |  |
| 651-653 | package | `NativeInspectPort port(...)` |  |
| 656-656 | package | `void startAnalysis(...)` |  |
| 657-657 | package | `void loadFunctionCode(...)` |  |
| 658-658 | package | `void loadMoreCode(...)` |  |
| 659-659 | package | `void applyFunction(...)` |  |
| 660-660 | package | `ArmFunction findFunction(...)` |  |
| 661-661 | package | `int findInstructionIndex(...)` |  |
| 662-662 | package | `String getDisplayName(...)` |  |
| 666-700 | package | `void renderCurrentTab(...)` |  |
| 703-709 | package | `void applySpan(...)` |  |
| 711-720 | package | `void renderPlaceholderTab(...)` |  |
| 722-722 | private | `void renderHexTab(...)` |  |
| 725-725 | private | `void renderDisassemblyTab(...)` |  |
| 726-726 | package | `RowPalette currentPalette(...)` |  |
| 727-727 | package | `SpannableStringBuilder highlightAsmSyntax(...)` |  |
| 728-728 | private | `void renderControlFlowList(...)` |  |
| 729-729 | private | `void renderDecompileTab(...)` |  |
| 730-730 | package | `String dartSemanticAnnotation(...)` |  |
| 735-737 | package | `String formatDartStyleAsm(...)` |  |
| 744-744 | private | `void showXrefsSheet(...)` |  |
| 745-745 | package | `void copyToClipboard(...)` |  |
| 750-750 | package | `void showEditInstructionsDialog(...)` |  |
| 751-751 | package | `void showEditInstructionsDialog(...)` |  |
| 755-755 | private | `void confirmApplyPatches(...)` |  |
| 756-756 | package | `void showDetailOverflowMenu(...)` |  |
| 757-757 | package | `void updateSaveButtonState(...)` |  |
| 758-758 | package | `void updateOverlaySaveButton(...)` |  |
| 759-759 | package | `void renderChangesList(...)` |  |
| 760-760 | private | `void closeOverlayScreen(...)` |  |
| 763-769 | public | `void onBackPressed(...)` |  |
| 771-773 | package | `String describeInstructionSemantics(...)` |  |
| 777-779 | package | `String formatHex(...)` |  |
| 782-784 | package | `int withAlpha(...)` |  |
| 785-788 | package | `int dp(...)` |  |
