# FunctionDetailActivity — 1207L  (sha 091f7fac11b8)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/FunctionDetailActivity.java` · 成员 151 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 146-146 | package | `String soPath(...)` |  |
| 147-147 | package | `String originalPath(...)` |  |
| 148-148 | package | `long functionVa(...)` |  |
| 149-149 | private | `String functionName(...)` |  |
| 150-150 | package | `String functionRawName(...)` |  |
| 151-151 | package | `long functionSize(...)` |  |
| 152-152 | package | `long functionOffset(...)` |  |
| 153-153 | private | `String functionBind(...)` |  |
| 154-154 | package | `String functionLibrary(...)` |  |
| 155-155 | private | `boolean functionArm32(...)` |  |
| 156-156 | package | `boolean functionThumb(...)` |  |
| 157-157 | private | `boolean functionHasSymbol(...)` |  |
| 158-158 | package | `boolean functionIsDart(...)` |  |
| 159-159 | private | `boolean pendingOpenXrefs(...)` |  |
| 160-160 | package | `long selectedInstructionVa(...)` |  |
| 161-161 | package | `Map<Long, DecompileResult> decompileCache(...)` |  |
| 162-164 | private | `static final Map<String, List<Map<Long, String>>> DART_CACHE(...)` |  |
| 165-165 | package | `volatile Map<Long, String> dartPoolNotes(...)` |  |
| 166-166 | package | `volatile Map<Long, String> dartFuncNames(...)` |  |
| 169-169 | private | `final Deque<Long> backwardHistory(...)` |  |
| 170-170 | private | `final Deque<Long> forwardHistory(...)` |  |
| 173-173 | package | `List<ArmFunction> allFunctions(...)` |  |
| 174-174 | package | `Map<Long, ArmFunction> functionByVa(...)` |  |
| 175-175 | package | `ArmFunction currentFunction(...)` |  |
| 176-176 | package | `List<ArmInstruction> instructions(...)` |  |
| 177-177 | package | `List<DisasmLine> insnModel(...)` |  |
| 178-178 | package | `CfgSnapshot currentCfg(...)` |  |
| 180-180 | package | `CfgGraph widgetCfg(...)` |  |
| 181-181 | package | `boolean isArm64(...)` |  |
| 182-182 | package | `boolean supportedElf(...)` |  |
| 183-183 | private | `boolean analyzing(...)` |  |
| 184-184 | private | `boolean analysisFailed(...)` |  |
| 185-185 | private | `String analysisError(...)` |  |
| 186-186 | package | `boolean instructionsLoading(...)` |  |
| 187-187 | package | `String loadError(...)` |  |
| 188-188 | package | `int loadedBytes(...)` |  |
| 189-189 | private | `int loadToken(...)` |  |
| 190-190 | package | `int visibleInstructionCount(...)` |  |
| 193-193 | package | `int currentTab(...)` |  |
| 194-194 | private | `final Map<Integer, TextView> tabLabels(...)` |  |
| 195-195 | private | `final Map<Integer, View> tabUnderlines(...)` |  |
| 196-196 | package | `Map<Long, View> renderedInstructionRows(...)` |  |
| 197-197 | package | `long pendingScrollVa(...)` |  |
| 200-200 | private | `TextView backwardBtn(...)` |  |
| 201-201 | private | `TextView forwardBtn(...)` |  |
| 202-202 | private | `TextView ctxBtn(...)` |  |
| 203-203 | private | `TextView xrefsBtn(...)` |  |
| 204-204 | private | `TextView indexBtn(...)` |  |
| 205-205 | package | `ImageButton saveBtn(...)` |  |
| 206-206 | private | `ImageButton overflowBtn(...)` |  |
| 209-209 | package | `ElfPatchQueue patchQueue(...)` |  |
| 210-210 | package | `Deque<SOEditorShared.PatchUndoOp> patchUndoStack(...)` |  |
| 211-211 | package | `Deque<SOEditorShared.PatchUndoOp> patchRedoStack(...)` |  |
| 212-212 | package | `boolean savingPatches(...)` |  |
| 215-215 | package | `View overlayScreenView(...)` |  |
| 216-216 | package | `LinearLayout changesListContainer(...)` |  |
| 217-217 | package | `TextView changesEmptyView(...)` |  |
| 218-218 | package | `ImageButton overlaySaveBtn(...)` |  |
| 222-265 | protected | `void onCreate(...)` |  |
| 268-282 | protected | `void onSaveInstanceState(...)` |  |
| 284-448 | private | `void buildUi(...)` |  |
| 450-488 | private | `void addTabButton(...)` |  |
| 490-497 | private | `void switchTab(...)` |  |
| 499-519 | private | `void refreshTabStrip(...)` |  |
| 523-542 | private | `TextView bottomActionButton(...)` |  |
| 544-551 | private | `View dividerView(...)` |  |
| 553-584 | package | `void updateBottomBar(...)` |  |
| 586-594 | private | `void onContextAction(...)` |  |
| 596-604 | package | `void showCfgDialog(...)` |  |
| 606-636 | private | `void showIndexMenu(...)` |  |
| 640-653 | package | `void navigateToFunction(...)` |  |
| 655-689 | package | `void navigateToAddress(...)` |  |
| 691-709 | package | `void scrollToInstruction(...)` |  |
| 711-721 | private | `void navigateBackward(...)` |  |
| 723-733 | private | `void navigateForward(...)` |  |
| 735-750 | private | `ArmFunction popValidFunction(...)` |  |
| 752-760 | private | `void updateToolbarSubtitle(...)` |  |
| 764-766 | package | `NativeInspectPort port(...)` |  |
| 768-894 | package | `void startAnalysis(...)` |  |
| 896-906 | private | `ArmFunction buildFallbackFunction(...)` |  |
| 908-968 | package | `void loadFunctionCode(...)` |  |
| 970-1032 | package | `void loadMoreCode(...)` |  |
| 1034-1048 | private | `void applyFunction(...)` |  |
| 1051-1057 | private | `static CfgGraph toWidgetCfg(...)` |  |
| 1059-1066 | private | `ArmFunction findFunction(...)` |  |
| 1068-1074 | package | `int findInstructionIndex(...)` |  |
| 1076-1082 | package | `String getDisplayName(...)` |  |
| 1086-1120 | private | `void renderCurrentTab(...)` |  |
| 1123-1129 | package | `void applySpan(...)` |  |
| 1131-1140 | package | `void renderPlaceholderTab(...)` |  |
| 1142-1142 | private | `void renderHexTab(...)` |  |
| 1145-1145 | private | `void renderDisassemblyTab(...)` |  |
| 1146-1146 | package | `RowPalette currentPalette(...)` |  |
| 1147-1147 | package | `SpannableStringBuilder highlightAsmSyntax(...)` |  |
| 1148-1148 | private | `void renderControlFlowList(...)` |  |
| 1149-1149 | private | `void renderDecompileTab(...)` |  |
| 1150-1150 | package | `String dartSemanticAnnotation(...)` |  |
| 1155-1157 | package | `String formatDartStyleAsm(...)` |  |
| 1164-1164 | private | `void showXrefsSheet(...)` |  |
| 1165-1165 | package | `void copyToClipboard(...)` |  |
| 1170-1170 | package | `void showEditInstructionsDialog(...)` |  |
| 1171-1171 | package | `void showEditInstructionsDialog(...)` |  |
| 1175-1175 | private | `void confirmApplyPatches(...)` |  |
| 1176-1176 | package | `void showDetailOverflowMenu(...)` |  |
| 1177-1177 | package | `void updateSaveButtonState(...)` |  |
| 1178-1178 | private | `void closeOverlayScreen(...)` |  |
| 1181-1187 | public | `void onBackPressed(...)` |  |
| 1189-1191 | package | `String describeInstructionSemantics(...)` |  |
| 1195-1197 | package | `String formatHex(...)` |  |
| 1200-1202 | package | `int withAlpha(...)` |  |
| 1203-1206 | package | `int dp(...)` |  |
