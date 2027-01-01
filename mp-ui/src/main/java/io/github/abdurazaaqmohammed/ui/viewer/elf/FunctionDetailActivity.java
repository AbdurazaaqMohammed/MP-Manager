package io.github.abdurazaaqmohammed.ui.viewer.elf;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.MenuItem;
import android.widget.ImageButton;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import android.graphics.Color;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsViewer;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmInstruction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.BranchXref;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgBlock;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgEdge;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgEdgeKind;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgSnapshot;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DartMetadata;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DecompileRequest;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DecompileResult;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DisasmLine;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfProbeInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.FunctionCode;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.HexWindow;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.re.api.CfgGraph;
import io.github.abdurazaaqmohammed.re.api.DisasmInsn;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import android.text.Spanned;
import android.widget.ProgressBar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.re.api.ElfPatchQueue;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.re.InstructionFormatRules;

/**
 * Function detail view. Opens when a function is tapped in the SO editor.
 * Shows Hex, Disassembly, Decompile and Control flow tabs. The disassembly
 * uses the same discovery model and decoder as the ARM64 Disassembler.
 */
public class FunctionDetailActivity extends BaseActivity {

    public static final String EXTRA_SO_PATH = "extra_so_path";
    public static final String EXTRA_ORIGINAL_PATH = "extra_original_path";
    public static final String EXTRA_FUNCTION_VA = "extra_function_va";
    public static final String EXTRA_FUNCTION_NAME = "extra_function_name";
    public static final String EXTRA_FUNCTION_RAW_NAME = "extra_function_raw_name";
    public static final String EXTRA_FUNCTION_DEMANGLED = "function_demangled";
    public static final String EXTRA_FUNCTION_LIBRARY = "function_library";
    public static final String EXTRA_FUNCTION_SIZE = "extra_function_size";
    public static final String EXTRA_FUNCTION_OFFSET = "extra_function_offset";
    public static final String EXTRA_FUNCTION_BIND = "extra_function_bind";
    public static final String EXTRA_FUNCTION_ARM32 = "extra_function_arm32";
    public static final String EXTRA_FUNCTION_THUMB = "extra_function_thumb";
    public static final String EXTRA_FUNCTION_HAS_SYMBOL = "extra_function_has_symbol";
    public static final String EXTRA_FUNCTION_IS_DART = "extra_function_is_dart";
    public static final String EXTRA_INITIAL_TAB = "extra_initial_tab";
    public static final String EXTRA_OPEN_XREFS = "extra_open_xrefs";

    public static final int TAB_HEX = 0;
    public static final int TAB_DISASSEMBLY = 1;
    public static final int TAB_DECOMPILE = 2;
    public static final int TAB_CONTROL_FLOW = 3;

    static final int CTX_EDIT = 0;
    static final int CTX_GRAPH = 1;

    static final int INSTRUCTION_PAGE_SIZE = 200;
    static final int MAX_HEX_BYTES = 256;

    static final int XREF_CALL = 0;
    static final int XREF_JUMP = 1;
    static final int XREF_DATA = 2;

    Toolbar toolbar;
    LinearLayout tabStrip;
    TextView subtitleView;
    ScrollView contentScroll;
    LinearLayout contentContainer;
    LinearLayout bottomBar;
    final FunctionDetailHexTab hexTab = new FunctionDetailHexTab();
    final FunctionDetailXrefsSheet xrefsSheet = new FunctionDetailXrefsSheet();
    final FunctionDetailEditDialog editDialog = new FunctionDetailEditDialog();
    final FunctionDetailDisasmTab disasmTab = new FunctionDetailDisasmTab();
    final FunctionDetailSearchOps searchOps = new FunctionDetailSearchOps();
    final FunctionDetailCfgTab cfgTab = new FunctionDetailCfgTab();
    final FunctionDetailDecompileTab decompileTab = new FunctionDetailDecompileTab();
    final FunctionDetailPatchOps patchOps = new FunctionDetailPatchOps();
    final FunctionDetailNavigationOps navOps = new FunctionDetailNavigationOps();
    final FunctionDetailDiscoveryOps discoveryOps = new FunctionDetailDiscoveryOps();
    final FunctionDetailUiBuilder uiBuilder = new FunctionDetailUiBuilder();
    final FunctionDetailUiOps uiOps = new FunctionDetailUiOps();

    String soPath;
    String originalPath;
    long functionVa;
    String functionName;
    String functionRawName;
    long functionSize;
    long functionOffset = -1;
    String functionBind;
    String functionLibrary;
    boolean functionArm32;
    boolean functionThumb;
    boolean functionHasSymbol;
    boolean functionIsDart;
    private boolean pendingOpenXrefs;
    long selectedInstructionVa = -1L;
    final Map<Long, DecompileResult> decompileCache = new HashMap<>();
    static final Map<String, List<Map<Long, String>>> DART_CACHE = Collections.synchronizedMap(
            new java.util.LinkedHashMap<String, List<Map<Long, String>>>(8, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, List<Map<Long, String>>> e) { return size() > 4; } });
    volatile Map<Long, String> dartPoolNotes = Collections.emptyMap();
    volatile Map<Long, String> dartFuncNames = Collections.emptyMap();

    // Navigation history stores selected function start addresses.
    final Deque<Long> backwardHistory = new ArrayDeque<>(16);
    final Deque<Long> forwardHistory = new ArrayDeque<>(16);

    // Shared discovery and decode state.
    final List<ArmFunction> allFunctions = new ArrayList<>();
    final Map<Long, ArmFunction> functionByVa = new HashMap<>();
    ArmFunction currentFunction;
    final List<ArmInstruction> instructions = new ArrayList<>();
    final List<DisasmLine> insnModel = new ArrayList<>();
    CfgSnapshot currentCfg;
    // Legacy CFG model kept only for CfgDialog.show / CfgView.setGraph boundaries.
    CfgGraph widgetCfg;
    boolean isArm64 = true;
    boolean supportedElf = true;
    boolean analyzing;
    boolean analysisFailed;
    String analysisError;
    boolean instructionsLoading;
    String loadError;
    int loadedBytes;
    int loadToken;
    int visibleInstructionCount;

    // UI state
    int currentTab = TAB_DISASSEMBLY;
    final Map<Integer, TextView> tabLabels = new HashMap<>();
    final Map<Integer, View> tabUnderlines = new HashMap<>();
    final Map<Long, View> renderedInstructionRows = new HashMap<>();
    long pendingScrollVa = -1;

    // Views updated per tab
    TextView backwardBtn;
    TextView forwardBtn;
    TextView ctxBtn;
    TextView xrefsBtn;
    TextView indexBtn;
    ImageButton saveBtn;
    ImageButton overflowBtn;

    // Pending byte patches for this .so file.
    final ElfPatchQueue patchQueue = new ElfPatchQueue();
    final Deque<SOEditorShared.PatchUndoOp> patchUndoStack = new ArrayDeque<>();
    final Deque<SOEditorShared.PatchUndoOp> patchRedoStack = new ArrayDeque<>();
    boolean savingPatches;

    // Changes overlay screen state.
    View overlayScreenView;
    LinearLayout changesListContainer;
    TextView changesEmptyView;
    ImageButton overlaySaveBtn;


    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        soPath = getIntent().getStringExtra(EXTRA_SO_PATH);
        originalPath = getIntent().getStringExtra(EXTRA_ORIGINAL_PATH);
        functionVa = getIntent().getLongExtra(EXTRA_FUNCTION_VA, 0);
        functionName = getIntent().getStringExtra(EXTRA_FUNCTION_NAME);
        functionRawName = getIntent().getStringExtra(EXTRA_FUNCTION_RAW_NAME);
        functionSize = getIntent().getLongExtra(EXTRA_FUNCTION_SIZE, 0);
        functionOffset = getIntent().getLongExtra(EXTRA_FUNCTION_OFFSET, -1);
        functionBind = getIntent().getStringExtra(EXTRA_FUNCTION_BIND);
        functionLibrary = getIntent().getStringExtra(EXTRA_FUNCTION_LIBRARY);
        functionArm32 = getIntent().getBooleanExtra(EXTRA_FUNCTION_ARM32, false);
        functionThumb = getIntent().getBooleanExtra(EXTRA_FUNCTION_THUMB, false);
        functionHasSymbol = getIntent().getBooleanExtra(EXTRA_FUNCTION_HAS_SYMBOL, false);
        functionIsDart = getIntent().getBooleanExtra(EXTRA_FUNCTION_IS_DART, false)
                || "iso".equals(functionBind) || "vm".equals(functionBind);
        int initTab = getIntent().getIntExtra(EXTRA_INITIAL_TAB, TAB_DISASSEMBLY);
        if (initTab >= TAB_HEX && initTab <= TAB_CONTROL_FLOW) currentTab = initTab;
        pendingOpenXrefs = getIntent().getBooleanExtra(EXTRA_OPEN_XREFS, false);
        if (savedInstanceState != null) {
            soPath = savedInstanceState.getString("so_path", soPath);
            originalPath = savedInstanceState.getString("original_path", originalPath);
            functionVa = savedInstanceState.getLong("func_va", functionVa);
            functionName = savedInstanceState.getString("func_name", functionName);
            functionRawName = savedInstanceState.getString("func_raw_name", functionRawName);
            functionSize = savedInstanceState.getLong("func_size", functionSize);
            functionOffset = savedInstanceState.getLong("func_offset", functionOffset);
            functionBind = savedInstanceState.getString("func_bind", functionBind);
            functionArm32 = savedInstanceState.getBoolean("func_arm32", functionArm32);
            functionThumb = savedInstanceState.getBoolean("func_thumb", functionThumb);
            functionHasSymbol = savedInstanceState.getBoolean("func_has_symbol", functionHasSymbol);
            currentTab = savedInstanceState.getInt("cur_tab", currentTab);
        }
        if (functionName == null) functionName = "";
        if (functionRawName == null || functionRawName.isEmpty()) functionRawName = functionName;

        buildUi();
        if (soPath != null && !soPath.isEmpty()) {
            startAnalysis();
        } else {
            renderCurrentTab();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("so_path", soPath);
        outState.putString("original_path", originalPath);
        outState.putLong("func_va", functionVa);
        outState.putString("func_name", functionName);
        outState.putString("func_raw_name", functionRawName);
        outState.putLong("func_size", functionSize);
        outState.putLong("func_offset", functionOffset);
        outState.putString("func_bind", functionBind);
        outState.putBoolean("func_arm32", functionArm32);
        outState.putBoolean("func_thumb", functionThumb);
        outState.putBoolean("func_has_symbol", functionHasSymbol);
        outState.putInt("cur_tab", currentTab);
    }












    // ---- Navigation ops (moved to FunctionDetailNavigationOps) ----
    void navigateToFunction(ArmFunction target) { navOps.navigateToFunction(this, target); }
    void navigateToAddress(long rawVa) { navOps.navigateToAddress(this, rawVa); }
    void scrollToInstruction(long targetVa) { navOps.scrollToInstruction(this, targetVa); }
    void navigateBackward() { navOps.navigateBackward(this); }
    void navigateForward() { navOps.navigateForward(this); }
    void updateToolbarSubtitle() { navOps.updateToolbarSubtitle(this); }

    // ---- UI builder / UI ops / analysis / code ops (moved to satellites) ----
    void buildUi() { uiBuilder.buildUi(this); }
    void addTabButton(int tabId, int titleRes, boolean selected) { uiOps.addTabButton(this, tabId, titleRes, selected); }
    void switchTab(int tabId) { uiOps.switchTab(this, tabId); }
    void refreshTabStrip() { uiOps.refreshTabStrip(this); }
    TextView bottomActionButton(String label, boolean enabled, View.OnClickListener click, int color) { return uiOps.bottomActionButton(this, label, enabled, click, color); }
    View dividerView(int color) { return uiOps.dividerView(this, color); }
    void updateBottomBar() { uiOps.updateBottomBar(this); }
    void onContextAction() { uiOps.onContextAction(this); }
    void showCfgDialog() { uiOps.showCfgDialog(this); }
    void showIndexMenu() { uiOps.showIndexMenu(this); }
    void startAnalysis() { discoveryOps.startAnalysis(this); }
    void loadFunctionCode(ArmFunction target) { discoveryOps.loadFunctionCode(this, target); }
    void loadMoreCode() { discoveryOps.loadMoreCode(this); }
    void applyFunction(ArmFunction f) { discoveryOps.applyFunction(this, f); }
    static CfgGraph toWidgetCfg(long baseAddress, List<DisasmLine> model) { return FunctionDetailDiscoveryOps.toWidgetCfg(baseAddress, model); }

    // ---- Shared discovery and decode ----

    static NativeInspectPort port() {
        return UiPortsViewer.viewerReNativeInspectPort();
    }

    // ---- Discovery ops (moved to FunctionDetailDiscoveryOps) ----
    ArmFunction findFunction(long va) { return discoveryOps.findFunction(this, va); }
    int findInstructionIndex(long va) { return discoveryOps.findInstructionIndex(this, va); }
    String getDisplayName() { return discoveryOps.getDisplayName(this); }

    // ---- Tab rendering ----

    void renderCurrentTab() {
        contentContainer.removeAllViews();
        renderedInstructionRows.clear();
        searchOps.onRenderStart();
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        searchOps.updateSearchBarVisibility(this);

        if (analyzing) {
            renderPlaceholderTab(getString(R.string.so_editor_tab_hex_loading), onSurfaceVariant);
            return;
        }
        if (analysisFailed && currentFunction == null) {
            renderPlaceholderTab(getString(R.string.so_editor_error_parse) + ": "
                    + (analysisError == null ? "" : analysisError), onSurfaceVariant);
            return;
        }
        if (currentFunction == null) {
            renderPlaceholderTab(getString(R.string.so_editor_no_functions), onSurfaceVariant);
            return;
        }

        switch (currentTab) {
            case TAB_HEX:
                renderHexTab(onSurface, onSurfaceVariant);
                break;
            case TAB_DISASSEMBLY:
                renderDisassemblyTab(onSurface, onSurfaceVariant);
                break;
            case TAB_DECOMPILE:
                renderDecompileTab(onSurface, onSurfaceVariant);
                break;
            case TAB_CONTROL_FLOW:
                renderControlFlowList(onSurface, onSurfaceVariant);
                break;
        }
        if (currentTab == TAB_HEX || currentTab == TAB_DISASSEMBLY) {
            searchOps.performSearch(this, false);
        }
    }

    @Override
    protected void onDestroy() {
        searchOps.destroy();
        super.onDestroy();
    }


    static void applySpan(SpannableStringBuilder ssb, Pattern p, int color) {
        Matcher m = p.matcher(ssb);
        while (m.find()) {
            ssb.setSpan(new ForegroundColorSpan(color), m.start(), m.end(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    void renderPlaceholderTab(String message, int color) {
        TextView tv = new TextView(this);
        tv.setText(message);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTextColor(color);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(64), 0, dp(64));
        AppFont.applyTo(tv);
        contentContainer.addView(tv);
    }

    private void renderHexTab(int onSurface, int onSurfaceVariant) { hexTab.renderHexTab(this, onSurface, onSurfaceVariant); }

    // W-13 P2: disassembly tab moved to FunctionDetailDisasmTab.
    private void renderDisassemblyTab(int onSurface, int onSurfaceVariant) { disasmTab.renderDisassemblyTab(this, onSurface, onSurfaceVariant); }
    RowPalette currentPalette() { return disasmTab.currentPalette(this); }
    SpannableStringBuilder highlightAsmSyntax(String text) { return disasmTab.highlightAsmSyntax(this, text); }
    private void renderControlFlowList(int onSurface, int onSurfaceVariant) { cfgTab.renderControlFlowList(this, onSurface, onSurfaceVariant); }
    private void renderDecompileTab(int onSurface, int onSurfaceVariant) { decompileTab.renderDecompileTab(this, onSurface, onSurfaceVariant); }
    String dartSemanticAnnotation(String rawText) { return cfgTab.dartSemanticAnnotation(this, rawText); }



    /** Formats ARM64 disassembly to lowercase MT-style syntax with Dart ABI register aliases. */
    static String formatDartStyleAsm(String raw, boolean dartMode) {
        return InstructionFormatRules.defaultInstance.formatDartStyleAsm(raw, dartMode);
    }




    // ---- Xrefs bottom sheet ----
    // W-13 P1: xrefs sheet moved to FunctionDetailXrefsSheet.
    void showXrefsSheet() { xrefsSheet.showXrefsSheet(this); }
    void copyToClipboard(String text, String label) { FunctionDetailXrefsSheet.copyToClipboard(this, text, label); }



    // W-13 P1: edit instructions dialog moved to FunctionDetailEditDialog.
    void showEditInstructionsDialog() { editDialog.showEditInstructionsDialog(this); }
    void showEditInstructionsDialog(ArmInstruction inst) { editDialog.showEditInstructionsDialog(this, inst); }

    // ---- Pending patch queue ops (moved to FunctionDetailPatchOps) ----

    void confirmApplyPatches() { patchOps.confirmApplyPatches(this); }
    void showDetailOverflowMenu(View anchor) { patchOps.showDetailOverflowMenu(this, anchor); }
    void updateSaveButtonState() { patchOps.updateSaveButtonState(this); }
    void updateOverlaySaveButton() { patchOps.updateOverlaySaveButton(this); }
    void renderChangesList() { patchOps.renderChangesList(this); }
    private void closeOverlayScreen() { patchOps.closeOverlayScreen(this); }
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (overlayScreenView != null) {
            closeOverlayScreen();
            return;
        }
        super.onBackPressed();
    }

    static String describeInstructionSemantics(String asm) {
        return InstructionSemanticsText.describe(InstructionFormatRules.defaultInstance.explainInstruction(asm));
    }

    // ---- Helpers ----

    String formatHex(long v) {
        return InstructionFormatRules.defaultInstance.formatHex(v);
    }


    static int withAlpha(int color, int alpha) {
        return (color & 0xFFFFFF) | (alpha << 24);
    }
    int dp(int d) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, d, getResources().getDisplayMetrics()));
    }
}
