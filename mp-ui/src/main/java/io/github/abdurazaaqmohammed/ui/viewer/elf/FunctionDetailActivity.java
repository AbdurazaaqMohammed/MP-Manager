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

    private static final int CTX_EDIT = 0;
    private static final int CTX_GRAPH = 1;

    static final int INSTRUCTION_PAGE_SIZE = 200;
    static final int MAX_HEX_BYTES = 256;

    static final int XREF_CALL = 0;
    static final int XREF_JUMP = 1;
    static final int XREF_DATA = 2;

    private Toolbar toolbar;
    private LinearLayout tabStrip;
    TextView subtitleView;
    ScrollView contentScroll;
    LinearLayout contentContainer;
    LinearLayout bottomBar;
    final FunctionDetailHexTab hexTab = new FunctionDetailHexTab();
    final FunctionDetailXrefsSheet xrefsSheet = new FunctionDetailXrefsSheet();
    final FunctionDetailEditDialog editDialog = new FunctionDetailEditDialog();
    final FunctionDetailDisasmTab disasmTab = new FunctionDetailDisasmTab();

    String soPath;
    private String originalPath;
    long functionVa;
    private String functionName;
    private String functionRawName;
    long functionSize;
    long functionOffset = -1;
    private String functionBind;
    String functionLibrary;
    private boolean functionArm32;
    private boolean functionThumb;
    private boolean functionHasSymbol;
    boolean functionIsDart;
    private boolean pendingOpenXrefs;
    long selectedInstructionVa = -1L;
    private final Map<Long, DecompileResult> decompileCache = new HashMap<>();
    private static final Map<String, List<Map<Long, String>>> DART_CACHE = Collections.synchronizedMap(
            new java.util.LinkedHashMap<String, List<Map<Long, String>>>(8, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, List<Map<Long, String>>> e) { return size() > 4; } });
    volatile Map<Long, String> dartPoolNotes = Collections.emptyMap();
    volatile Map<Long, String> dartFuncNames = Collections.emptyMap();

    // Navigation history stores selected function start addresses.
    private final Deque<Long> backwardHistory = new ArrayDeque<>(16);
    private final Deque<Long> forwardHistory = new ArrayDeque<>(16);

    // Shared discovery and decode state.
    final List<ArmFunction> allFunctions = new ArrayList<>();
    final Map<Long, ArmFunction> functionByVa = new HashMap<>();
    ArmFunction currentFunction;
    final List<ArmInstruction> instructions = new ArrayList<>();
    private final List<DisasmLine> insnModel = new ArrayList<>();
    private CfgSnapshot currentCfg;
    // Legacy CFG model kept only for CfgDialog.show / CfgView.setGraph boundaries.
    private CfgGraph widgetCfg;
    boolean isArm64 = true;
    boolean supportedElf = true;
    private boolean analyzing;
    private boolean analysisFailed;
    private String analysisError;
    boolean instructionsLoading;
    String loadError;
    int loadedBytes;
    private int loadToken;
    int visibleInstructionCount;

    // UI state
    private int currentTab = TAB_DISASSEMBLY;
    private final Map<Integer, TextView> tabLabels = new HashMap<>();
    private final Map<Integer, View> tabUnderlines = new HashMap<>();
    final Map<Long, View> renderedInstructionRows = new HashMap<>();
    long pendingScrollVa = -1;

    // Views updated per tab
    private TextView backwardBtn;
    private TextView forwardBtn;
    private TextView ctxBtn;
    private TextView xrefsBtn;
    private TextView indexBtn;
    private ImageButton saveBtn;
    private ImageButton overflowBtn;

    // Pending byte patches for this .so file.
    final ElfPatchQueue patchQueue = new ElfPatchQueue();
    final Deque<SOEditorShared.PatchUndoOp> patchUndoStack = new ArrayDeque<>();
    final Deque<SOEditorShared.PatchUndoOp> patchRedoStack = new ArrayDeque<>();
    private boolean savingPatches;

    // Changes overlay screen state.
    private View overlayScreenView;
    LinearLayout changesListContainer;
    private TextView changesEmptyView;
    private ImageButton overlaySaveBtn;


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

    private void buildUi() {
        int surface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(surface);
        setContentView(root);

        // ---- Toolbar ----
        toolbar = new Toolbar(this);
        toolbar.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
        toolbar.setBackgroundColor(surface);

        LinearLayout toolbarRow = new LinearLayout(this);
        toolbarRow.setOrientation(LinearLayout.HORIZONTAL);
        toolbarRow.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        toolbarRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.chevron_left_24px);
        back.setContentDescription(getString(R.string.so_editor_toolbar_back));
        back.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        backLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        backLp.setMarginStart(dp(4));
        backLp.setMarginEnd(dp(4));
        back.setLayoutParams(backLp);
        DrawableCompat.setTint(back.getDrawable(), onSurface);
        back.setOnClickListener(v -> finish());

        LinearLayout titleBlock = new LinearLayout(this);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        titleBlock.setLayoutParams(titleLp);

        TextView title = new TextView(this);
        title.setText(R.string.so_editor_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        AppFont.bold(title);
        title.setTextColor(onSurface);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(title);

        subtitleView = new TextView(this);
        subtitleView.setTextColor(onSurfaceVariant);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(TextUtils.TruncateAt.START);
        subtitleView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(subtitleView);

        titleBlock.addView(title);
        titleBlock.addView(subtitleView);

        toolbarRow.addView(back);
        toolbarRow.addView(titleBlock);

        saveBtn = new ImageButton(this);
        saveBtn.setImageResource(R.drawable.save_24px);
        saveBtn.setContentDescription(getString(R.string.so_editor_save));
        saveBtn.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        saveLp.gravity = Gravity.CENTER_VERTICAL;
        saveBtn.setLayoutParams(saveLp);
        saveBtn.setOnClickListener(v -> confirmApplyPatches());
        toolbarRow.addView(saveBtn);

        overflowBtn = new ImageButton(this);
        overflowBtn.setImageResource(R.drawable.baseline_more_vert_24);
        overflowBtn.setContentDescription(getString(R.string.so_editor_toolbar_more));
        overflowBtn.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        LinearLayout.LayoutParams moreLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        moreLp.gravity = Gravity.CENTER_VERTICAL;
        moreLp.setMarginEnd(dp(4));
        overflowBtn.setLayoutParams(moreLp);
        DrawableCompat.setTint(overflowBtn.getDrawable(), onSurface);
        overflowBtn.setOnClickListener(this::showDetailOverflowMenu);
        toolbarRow.addView(overflowBtn);

        toolbar.addView(toolbarRow);

        root.addView(toolbar);

        // ---- Tab strip (4 sub-tabs) ----
        tabStrip = new LinearLayout(this);
        tabStrip.setOrientation(LinearLayout.HORIZONTAL);
        tabStrip.setBackgroundColor(surface);
        tabStrip.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        addTabButton(TAB_HEX, R.string.so_editor_detail_hex, false);
        addTabButton(TAB_DISASSEMBLY, R.string.so_editor_detail_disassembly, true);
        addTabButton(TAB_DECOMPILE, R.string.so_editor_detail_decompile, false);
        addTabButton(TAB_CONTROL_FLOW, R.string.so_editor_detail_control_flow, false);

        root.addView(tabStrip);

        // ---- Content area ----
        contentScroll = new ScrollView(this);
        contentScroll.setFillViewport(true);
        contentScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        contentContainer = new LinearLayout(this);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        contentContainer.setPadding(dp(16), dp(12), dp(16), dp(12));
        contentScroll.addView(contentContainer);
        root.addView(contentScroll);

        // ---- Bottom action bar ----
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setBackgroundColor(surface);
        bottomBar.setPadding(dp(8), dp(4), dp(8), dp(4));
        bottomBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int colorPrimary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        backwardBtn = bottomActionButton(getString(R.string.so_editor_action_backward), false,
                v -> navigateBackward(), onSurfaceVariant);
        forwardBtn = bottomActionButton(getString(R.string.so_editor_action_forward), false,
                v -> navigateForward(), onSurfaceVariant);

        View sep1 = dividerView(onSurfaceVariant);
        ctxBtn = bottomActionButton(getString(R.string.so_editor_action_edit), true,
                v -> onContextAction(), colorPrimary);

        View sep2 = dividerView(onSurfaceVariant);
        xrefsBtn = bottomActionButton(getString(R.string.so_editor_action_xrefs), true,
                v -> showXrefsSheet(), colorPrimary);

        View sep3 = dividerView(onSurfaceVariant);
        indexBtn = bottomActionButton(getString(R.string.so_editor_action_index), true,
                v -> showIndexMenu(), colorPrimary);

        bottomBar.addView(backwardBtn);
        bottomBar.addView(sep1);
        bottomBar.addView(forwardBtn);
        bottomBar.addView(sep2);
        bottomBar.addView(ctxBtn);
        bottomBar.addView(sep3);
        bottomBar.addView(xrefsBtn);
        View sep4 = dividerView(onSurfaceVariant);
        bottomBar.addView(sep4);
        bottomBar.addView(indexBtn);

        updateBottomBar();
        root.addView(bottomBar);

        updateSaveButtonState();
        refreshTabStrip();
        updateToolbarSubtitle();
        renderCurrentTab();
    }

    private void addTabButton(int tabId, int titleRes, boolean selected) {
        int colorPrimary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout tab = new LinearLayout(this);
        tab.setOrientation(LinearLayout.VERTICAL);
        tab.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        tab.setLayoutParams(lp);
        tab.setClickable(true);
        tab.setFocusable(true);
        tab.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        tab.setContentDescription(getString(titleRes));
        tab.setTag(tabId);

        TextView btn = new TextView(this);
        btn.setText(titleRes);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.setBold(btn, selected);
        btn.setTextColor(selected ? colorPrimary : onSurfaceVariant);
        btn.setGravity(Gravity.CENTER);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        AppFont.applyTo(btn);

        View underline = new View(this);
        underline.setBackgroundColor(selected ? colorPrimary
                : MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        underline.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));

        tab.addView(btn);
        tab.addView(underline);
        tab.setOnClickListener(v -> switchTab(tabId));
        tabStrip.addView(tab);
        tabLabels.put(tabId, btn);
        tabUnderlines.put(tabId, underline);
    }

    private void switchTab(int tabId) {
        if (tabId == currentTab) return;
        currentTab = tabId;
        pendingScrollVa = -1;
        refreshTabStrip();
        updateBottomBar();
        renderCurrentTab();
    }

    private void refreshTabStrip() {
        int colorPrimary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int surface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        for (int i = 0; i < tabStrip.getChildCount(); i++) {
            View child = tabStrip.getChildAt(i);
            Object tag = child.getTag();
            if (!(tag instanceof Integer)) continue;
            int id = (Integer) tag;
            TextView label = tabLabels.get(id);
            View underline = tabUnderlines.get(id);
            boolean active = id == currentTab;
            if (label != null) {
                label.setTextColor(active ? colorPrimary : onSurfaceVariant);
                AppFont.setBold(label, active);
            }
            if (underline != null) {
                underline.setBackgroundColor(active ? colorPrimary : surface);
            }
        }
    }

    // ---- Bottom action bar ----

    private TextView bottomActionButton(String label, boolean enabled,
                                        View.OnClickListener click, int color) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(btn);
        btn.setTextColor(color);
        btn.setGravity(Gravity.CENTER);
        btn.setEnabled(enabled);
        btn.setAlpha(enabled ? 1f : 0.45f);
        btn.setMinHeight(dp(48));
        btn.setMinimumHeight(dp(48));
        btn.setPadding(dp(8), 0, dp(8), 0);
        btn.setClickable(enabled);
        btn.setFocusable(enabled);
        btn.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        btn.setOnClickListener(click);
        AppFont.applyTo(btn);
        return btn;
    }

    private View dividerView(int color) {
        View div = new View(this);
        div.setBackgroundColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(1, dp(20));
        lp.gravity = Gravity.CENTER_VERTICAL;
        div.setLayoutParams(lp);
        return div;
    }

    void updateBottomBar() {
        int colorPrimary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        boolean canBack = !backwardHistory.isEmpty();
        boolean canFwd = !forwardHistory.isEmpty();
        boolean hasFunction = currentFunction != null;

        backwardBtn.setEnabled(canBack);
        backwardBtn.setAlpha(canBack ? 1f : 0.45f);
        forwardBtn.setEnabled(canFwd);
        forwardBtn.setAlpha(canFwd ? 1f : 0.45f);

        if (currentTab == TAB_CONTROL_FLOW) {
            ctxBtn.setText(R.string.so_editor_action_graph);
            ctxBtn.setTag(CTX_GRAPH);
        } else {
            ctxBtn.setText(R.string.so_editor_action_edit);
            ctxBtn.setTag(CTX_EDIT);
        }
        ctxBtn.setEnabled(hasFunction);
        ctxBtn.setAlpha(hasFunction ? 1f : 0.45f);
        xrefsBtn.setEnabled(hasFunction);
        xrefsBtn.setAlpha(hasFunction ? 1f : 0.45f);
        indexBtn.setEnabled(hasFunction);
        indexBtn.setAlpha(hasFunction ? 1f : 0.45f);
        xrefsBtn.setTextColor(colorPrimary);
        indexBtn.setTextColor(colorPrimary);
        ctxBtn.setTextColor(colorPrimary);
        backwardBtn.setTextColor(canBack ? colorPrimary : onSurfaceVariant);
        forwardBtn.setTextColor(canFwd ? colorPrimary : onSurfaceVariant);
    }

    private void onContextAction() {
        Integer code = (Integer) ctxBtn.getTag();
        if (code == null) return;
        if (code == CTX_EDIT) {
            showEditInstructionsDialog();
        } else if (code == CTX_GRAPH) {
            showCfgDialog();
        }
    }

    private void showCfgDialog() {
        if (currentFunction == null) return;
        if (currentCfg == null || currentCfg.isEmpty() || widgetCfg == null) {
            MpFeedback.show(this, getString(R.string.so_editor_cfg_placeholder), null);
            return;
        }
        CfgDialog.show(this, getString(R.string.so_editor_cfg_dialog_title, getDisplayName()),
                widgetCfg);
    }

    private void showIndexMenu() {
        if (currentFunction == null) return;
        if (currentCfg == null || currentCfg.isEmpty()) {
            MpFeedback.show(this, getString(R.string.so_editor_no_insns), null);
            return;
        }
        final List<CfgBlock> nodes = currentCfg.nodes;
        String[] labels = new String[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            CfgBlock node = nodes.get(i);
            labels[i] = formatHex(node.start) + " · "
                    + getString(R.string.so_editor_instruction_count, node.instructions.size());
        }
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(R.string.so_editor_action_index);
        b.setSingleChoiceItems(labels, -1, (d, which) -> {
            d.dismiss();
            scrollToInstruction(nodes.get(which).start);
        });
        b.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        AlertDialog dialog = DialogUtil.showStyled(b);
        android.widget.ListView list = dialog.getListView();
        if (list != null) {
            list.post(() -> {
                for (int i = 0; i < list.getChildCount(); i++) {
                    View child = list.getChildAt(i);
                    if (child instanceof TextView) AppFont.applyTo((TextView) child);
                }
            });
        }
    }

    // ---- Navigation history ----

    void navigateToFunction(ArmFunction target) {
        if (target == null) return;
        if (currentFunction != null && currentFunction.vaddr == target.vaddr) {
            scrollToInstruction(target.vaddr);
            return;
        }
        if (currentFunction != null) {
            backwardHistory.push(currentFunction.vaddr);
            if (backwardHistory.size() > 16) backwardHistory.removeLast();
        }
        forwardHistory.clear();
        applyFunction(target);
        loadFunctionCode(target);
    }

    void navigateToAddress(long rawVa) {
        if (rawVa <= 0) return;
        long targetVa = port().normalizeSymbolAddress(rawVa, isArm64);
        if (currentFunction != null) {
            long start = currentFunction.vaddr;
            long end = start + Math.max(1L, currentFunction.size);
            if (targetVa >= start && targetVa < end) {
                if (findInstructionIndex(targetVa) >= 0) {
                    long prevVa = selectedInstructionVa > 0 ? selectedInstructionVa : currentFunction.vaddr;
                    if (prevVa != targetVa) {
                        backwardHistory.push(prevVa);
                        if (backwardHistory.size() > 32) backwardHistory.removeLast();
                        forwardHistory.clear();
                    }
                    selectedInstructionVa = targetVa;
                    scrollToInstruction(targetVa);
                    updateBottomBar();
                } else if (supportedElf && currentFunction.size > loadedBytes) {
                    pendingScrollVa = targetVa;
                    loadMoreCode();
                } else {
                    MpFeedback.show(this,
                            getString(R.string.so_editor_function_not_found, formatHex(targetVa)), null);
                }
                return;
            }
        }
        ArmFunction target = findFunction(targetVa);
        if (target == null) {
            MpFeedback.show(this,
                    getString(R.string.so_editor_function_not_found, formatHex(targetVa)), null);
            return;
        }
        navigateToFunction(target);
    }

    private void scrollToInstruction(long targetVa) {
        if (currentFunction == null) return;
        int idx = findInstructionIndex(targetVa);
        if (idx < 0) {
            MpFeedback.show(this,
                    getString(R.string.so_editor_function_not_found, formatHex(targetVa)), null);
            return;
        }
        pendingScrollVa = targetVa;
        if (idx >= visibleInstructionCount) {
            visibleInstructionCount = Math.min(instructions.size(), idx + 1);
        }
        if (currentTab != TAB_DISASSEMBLY) {
            currentTab = TAB_DISASSEMBLY;
            refreshTabStrip();
            updateBottomBar();
        }
        renderCurrentTab();
    }

    private void navigateBackward() {
        if (backwardHistory.isEmpty()) return;
        forwardHistory.push(currentFunction != null ? currentFunction.vaddr : functionVa);
        ArmFunction target = popValidFunction(backwardHistory);
        if (target == null) {
            updateBottomBar();
            return;
        }
        applyFunction(target);
        loadFunctionCode(target);
    }

    private void navigateForward() {
        if (forwardHistory.isEmpty()) return;
        backwardHistory.push(currentFunction != null ? currentFunction.vaddr : functionVa);
        ArmFunction target = popValidFunction(forwardHistory);
        if (target == null) {
            updateBottomBar();
            return;
        }
        applyFunction(target);
        loadFunctionCode(target);
    }

    private ArmFunction popValidFunction(Deque<Long> stack) {
        while (!stack.isEmpty()) {
            long va = stack.pop();
            ArmFunction f = findFunction(va);
            if (f != null) {
                selectedInstructionVa = va;
                return f;
            }
            if (currentFunction != null && va >= currentFunction.vaddr
                    && va < currentFunction.vaddr + Math.max(1L, currentFunction.size)) {
                selectedInstructionVa = va;
                return currentFunction;
            }
        }
        return null;
    }

    private void updateToolbarSubtitle() {
        if (subtitleView == null) return;
        String name = getDisplayName();
        if (name == null || name.isEmpty()) {
            subtitleView.setText(soPath != null ? new File(soPath).getName() : "");
        } else {
            subtitleView.setText(name + " · VA " + formatHex(functionVa));
        }
    }

    // ---- Shared discovery and decode ----

    static NativeInspectPort port() {
        return UiPortsViewer.viewerReNativeInspectPort();
    }

    private void startAnalysis() {
        if (analyzing) return;
        analyzing = true;
        analysisFailed = false;
        analysisError = null;
        currentFunction = null;
        instructions.clear();
        insnModel.clear();
        currentCfg = port().emptyCfg();
        widgetCfg = null;
        renderedInstructionRows.clear();
        renderCurrentTab();

        final String path = soPath;
        final long requestedVa = functionVa;
        AppExecutors.io().execute(() -> {
            final List<ArmFunction> found = new ArrayList<>();
            final Map<Long, ArmFunction> foundByVa = new HashMap<>();
            ArmFunction selected = null;
            List<ArmInstruction> decoded = new ArrayList<>();
            List<DisasmLine> model = new ArrayList<>();
            CfgSnapshot cfg = port().emptyCfg();
            CfgGraph nextWidgetCfg = null;
            int consumedBytes = 0;
            boolean arm64 = true;
            boolean supported = true;
            String error = null;
            try {
                File sourceFile = new File(path);
                ElfProbeInfo probe = port().probeElf(sourceFile);
                arm64 = probe.arm64;
                supported = probe.supported;
                long normalized = port().normalizeSymbolAddress(requestedVa, arm64);
                // Fast path: when opening a Dart function (or any function with known offset/size),
                // skip the slow full-binary function discovery scan so disassembly opens instantly.
                if (functionIsDart && functionOffset >= 0 && functionSize > 0) {
                    selected = buildFallbackFunction(normalized, arm64);
                } else {
                    List<ArmFunction> discovered = port().discoverFunctions(sourceFile);
                    if (discovered != null) found.addAll(discovered);
                    for (ArmFunction f : found) foundByVa.put(f.vaddr, f);
                    selected = foundByVa.get(normalized);
                    if (selected == null) selected = buildFallbackFunction(normalized, arm64);
                    if (selected == null && !found.isEmpty()) {
                        selected = port().findFunctionForAddress(found, normalized);
                    }
                }
                if (selected != null) {
                    if (!foundByVa.containsKey(selected.vaddr)) {
                        found.add(selected);
                        Collections.sort(found, Comparator.comparingLong(f -> f.vaddr));
                        foundByVa.put(selected.vaddr, selected);
                    }
                    if (supported) {
                        FunctionCode code = port().decodeFunction(sourceFile, selected, arm64);
                        decoded = new ArrayList<>(code.instructions);
                        consumedBytes = code.consumedBytes;
                        model = new ArrayList<>(code.model);
                        cfg = port().buildCfg(selected.vaddr, model);
                        nextWidgetCfg = toWidgetCfg(selected.vaddr, model);
                    }
                }
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }

            if (functionIsDart && soPath != null) {
                File soFile = new File(soPath);
                String dartKey = soPath + ":" + soFile.length() + ":" + soFile.lastModified();
                List<Map<Long, String>> cached = DART_CACHE.get(dartKey);
                if (cached == null) {
                    DartMetadata dm = port().loadDartMetadata(soFile);
                    if (dm != null && dm.supported) {
                        DART_CACHE.put(dartKey, cached = Arrays.asList(
                                Collections.unmodifiableMap(new HashMap<>(dm.poolAnnotations)),
                                Collections.unmodifiableMap(new HashMap<>(dm.functionNames))));
                    }
                }
                if (cached != null) { dartPoolNotes = cached.get(0); dartFuncNames = cached.get(1); }
            }
            final List<ArmFunction> finalFound = found;
            final Map<Long, ArmFunction> finalByVa = foundByVa;
            final ArmFunction finalSelected = selected;
            final List<ArmInstruction> finalDecoded = decoded;
            final List<DisasmLine> finalModel = model;
            final CfgSnapshot finalCfg = cfg;
            final CfgGraph finalWidgetCfg = nextWidgetCfg;
            final int finalConsumed = consumedBytes;
            final boolean finalArm64 = arm64;
            final boolean finalSupported = supported;
            final String finalError = error;

            AppExecutors.runOnUiIfAlive(this, () -> {
                if (isFinishing() || isDestroyed()) return;
                analyzing = false;
                allFunctions.clear();
                allFunctions.addAll(finalFound);
                functionByVa.clear();
                functionByVa.putAll(finalByVa);
                isArm64 = finalArm64;
                supportedElf = finalSupported;
                if (finalError != null) {
                    analysisFailed = true;
                    analysisError = finalError;
                    currentFunction = null;
                    updateToolbarSubtitle();
                    updateBottomBar();
                    renderCurrentTab();
                    return;
                }
                if (finalSelected != null) {
                    applyFunction(finalSelected);
                    instructions.clear();
                    instructions.addAll(finalDecoded);
                    insnModel.clear();
                    insnModel.addAll(finalModel);
                    currentCfg = finalCfg;
                    widgetCfg = finalWidgetCfg;
                    loadedBytes = finalConsumed;
                    visibleInstructionCount = Math.min(INSTRUCTION_PAGE_SIZE, instructions.size());
                    updateToolbarSubtitle();
                }
                updateBottomBar();
                renderCurrentTab();
            });
        });
    }

    private ArmFunction buildFallbackFunction(long normalizedVa, boolean arm64) {
        if (functionOffset < 0 && functionSize <= 0) return null;
        String raw = functionRawName != null && !functionRawName.isEmpty()
                ? functionRawName : functionName;
        String name = raw != null && !raw.isEmpty() ? raw : "sub_" + Long.toHexString(normalizedVa);
        String demangled = functionName != null && !functionName.isEmpty() ? functionName : name;
        String bind = functionBind != null && !functionBind.isEmpty() ? functionBind : "LOCAL";
        return new ArmFunction(name, demangled, normalizedVa, functionOffset, functionSize,
                bind, "GLOBAL".equals(bind), !arm64 || functionArm32, functionThumb,
                functionHasSymbol, false);
    }

    private void loadFunctionCode(ArmFunction target) {
        final int token = ++loadToken;
        instructionsLoading = true;
        loadError = null;
        instructions.clear();
        insnModel.clear();
        currentCfg = port().emptyCfg();
        widgetCfg = null;
        loadedBytes = 0;
        visibleInstructionCount = 0;
        renderedInstructionRows.clear();
        renderCurrentTab();

        final String path = soPath;
        final boolean arm64 = isArm64;
        final boolean supported = supportedElf;
        AppExecutors.io().execute(() -> {
            List<ArmInstruction> decoded = new ArrayList<>();
            List<DisasmLine> model = new ArrayList<>();
            CfgSnapshot cfg = port().emptyCfg();
            CfgGraph nextWidgetCfg = null;
            int consumedBytes = 0;
            String error = null;
            if (supported && path != null) {
                try {
                    FunctionCode code = port().decodeFunction(new File(path), target, arm64);
                    decoded = new ArrayList<>(code.instructions);
                    model = new ArrayList<>(code.model);
                    consumedBytes = code.consumedBytes;
                    cfg = port().buildCfg(target.vaddr, model);
                    nextWidgetCfg = toWidgetCfg(target.vaddr, model);
                } catch (Exception e) {
                    error = Exceptions.briefMessage(e);
                }
            }
            final List<ArmInstruction> finalDecoded = decoded;
            final List<DisasmLine> finalModel = model;
            final CfgSnapshot finalCfg = cfg;
            final CfgGraph finalWidgetCfg = nextWidgetCfg;
            final int finalConsumed = consumedBytes;
            final String finalError = error;

            AppExecutors.runOnUiIfAlive(this, () -> {
                if (token != loadToken) return;
                if (isFinishing() || isDestroyed()) return;
                if (currentFunction == null || currentFunction.vaddr != target.vaddr) return;
                instructionsLoading = false;
                loadError = finalError;
                instructions.clear();
                instructions.addAll(finalDecoded);
                insnModel.clear();
                insnModel.addAll(finalModel);
                currentCfg = finalCfg;
                widgetCfg = finalWidgetCfg;
                loadedBytes = finalConsumed;
                visibleInstructionCount = Math.min(INSTRUCTION_PAGE_SIZE, instructions.size());
                updateBottomBar();
                renderCurrentTab();
            });
        });
    }

    void loadMoreCode() {
        if (currentFunction == null || instructionsLoading || !supportedElf) return;
        final ArmFunction target = currentFunction;
        long remaining = target.size - loadedBytes;
        if (remaining <= 0 || target.fileOffset < 0) return;
        final long startOffset = target.fileOffset + loadedBytes;
        final long startVaddr = target.vaddr + loadedBytes;
        final boolean thumbMode = !isArm64 && target.isThumb;
        int align = thumbMode ? 2 : 4;
        int numBytes = (int) Math.min(remaining, port().defaultMaxDisasmBytes());
        numBytes = (numBytes / align) * align;
        if (numBytes <= 0) return;
        final int finalNumBytes = numBytes;
        final boolean isLastChunk = (loadedBytes + numBytes >= target.size);
        instructionsLoading = true;
        renderCurrentTab();
        final int token = ++loadToken;
        AppExecutors.io().execute(() -> {
            List<ArmInstruction> extra = new ArrayList<>();
            List<DisasmLine> model = new ArrayList<>();
            CfgSnapshot cfg = port().emptyCfg();
            CfgGraph nextWidgetCfg = null;
            int consumedBytes = 0;
            String error = null;
            try {
                FunctionCode chunk = port().decodeChunk(new File(soPath), startOffset, startVaddr,
                        finalNumBytes, isArm64, thumbMode, isLastChunk);
                extra = new ArrayList<>(chunk.instructions);
                consumedBytes = chunk.consumedBytes;
                List<ArmInstruction> merged = new ArrayList<>(instructions);
                merged.addAll(extra);
                model = port().buildDisasmModel(merged);
                cfg = port().buildCfg(target.vaddr, model);
                nextWidgetCfg = toWidgetCfg(target.vaddr, model);
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }
            final List<ArmInstruction> finalExtra = extra;
            final List<DisasmLine> finalModel = model;
            final CfgSnapshot finalCfg = cfg;
            final CfgGraph finalWidgetCfg = nextWidgetCfg;
            final int finalConsumed = consumedBytes;
            final String finalError = error;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (token != loadToken) return;
                if (isFinishing() || isDestroyed()) return;
                if (currentFunction == null || currentFunction.vaddr != target.vaddr) return;
                instructionsLoading = false;
                loadError = finalError;
                instructions.addAll(finalExtra);
                loadedBytes += finalConsumed;
                insnModel.clear();
                insnModel.addAll(finalModel);
                currentCfg = finalCfg;
                widgetCfg = finalWidgetCfg;
                if (visibleInstructionCount == 0) {
                    visibleInstructionCount = Math.min(INSTRUCTION_PAGE_SIZE, instructions.size());
                }
                updateBottomBar();
                renderCurrentTab();
            });
        });
    }

    private void applyFunction(ArmFunction f) {
        currentFunction = f;
        functionVa = f.vaddr;
        functionName = f.getDisplayName();
        functionRawName = f.name;
        functionSize = f.size;
        functionOffset = f.fileOffset;
        functionBind = f.bindName;
        functionArm32 = f.isArm32;
        functionThumb = f.isThumb;
        functionHasSymbol = f.hasSymbol;
        visibleInstructionCount = 0;
        pendingScrollVa = -1;
        updateToolbarSubtitle();
    }

    /** Adapts domain disassembly lines for CfgDialog.show / CfgView.setGraph only. */
    private static CfgGraph toWidgetCfg(long baseAddress, List<DisasmLine> model) {
        List<DisasmInsn> legacy = new ArrayList<>(model.size());
        for (DisasmLine line : model) {
            legacy.add(new DisasmInsn(line.address, line.size, line.text));
        }
        return CfgGraph.fromInstructions(baseAddress, legacy);
    }

    private ArmFunction findFunction(long va) {
        long normalized = port().normalizeSymbolAddress(va, isArm64);
        ArmFunction exact = functionByVa.get(normalized);
        if (exact != null) return exact;
        exact = port().findExactFunction(allFunctions, normalized);
        if (exact != null) return exact;
        return port().findContainingFunction(allFunctions, normalized);
    }

    int findInstructionIndex(long va) {
        long normalized = port().normalizeSymbolAddress(va, isArm64);
        for (int i = 0; i < instructions.size(); i++) {
            if (instructions.get(i).address == normalized) return i;
        }
        return -1;
    }

    String getDisplayName() {
        if (currentFunction != null) {
            String name = currentFunction.getDisplayName();
            if (name != null && !name.isEmpty()) return name;
        }
        return functionName != null ? functionName : "";
    }

    // ---- Tab rendering ----

    private void renderCurrentTab() {
        contentContainer.removeAllViews();
        renderedInstructionRows.clear();
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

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
    }

    private void renderDecompileTab(int onSurface, int onSurfaceVariant) {
        final long targetVa = functionVa;
        DecompileResult cached = decompileCache.get(targetVa);
        if (cached != null) {
            displayDecompiledResult(cached, onSurface, onSurfaceVariant);
            return;
        }
        // Show loading indicator while decompiling asynchronously.
        LinearLayout loadingBox = new LinearLayout(this);
        loadingBox.setOrientation(LinearLayout.VERTICAL);
        loadingBox.setGravity(Gravity.CENTER);
        loadingBox.setPadding(dp(24), dp(64), dp(24), dp(64));
        ProgressBar pb = new ProgressBar(this);
        loadingBox.addView(pb);
        TextView label = new TextView(this);
        label.setText("Decompiling...");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        label.setTextColor(onSurfaceVariant);
        label.setPadding(0, dp(12), 0, 0);
        AppFont.applyTo(label);
        loadingBox.addView(label);
        contentContainer.addView(loadingBox);

        final List<DisasmLine> snapshot = new ArrayList<>(insnModel);
        final Map<Long, String> symMap = new HashMap<>();
        for (ArmFunction f : allFunctions) {
            if (f != null && f.name != null && !f.name.isEmpty()) {
                symMap.put(f.vaddr, f.name);
            }
        }
        if (functionIsDart && dartFuncNames != null && !dartFuncNames.isEmpty()) {
            symMap.putAll(dartFuncNames);
        }
        final String name = getDisplayName();
        final String raw = functionRawName != null ? functionRawName : "";
        final String lib = functionLibrary != null ? functionLibrary : "";
        final long size = functionSize;
        final String arch = isArm64 ? "AArch64" : (functionThumb ? "Thumb" : "ARM32");
        final boolean isDartFn = functionIsDart;

        AppExecutors.io().execute(() -> {
            Map<Long, String> poolNotes = (isDartFn && dartPoolNotes != null) ? dartPoolNotes : Collections.emptyMap();
            DecompileResult res = port().decompileFunction(
                    new DecompileRequest(name, raw, lib, targetVa, size,
                            arch, isDartFn, snapshot, symMap, Collections.emptyMap(), poolNotes));
            AppExecutors.runOnUiIfAlive(this, () -> {
                decompileCache.put(targetVa, res);
                if (currentTab == TAB_DECOMPILE && functionVa == targetVa) {
                    contentContainer.removeAllViews();
                    displayDecompiledResult(res, onSurface, onSurfaceVariant);
                }
            });
        });
    }

    private void displayDecompiledResult(DecompileResult res, int onSurface, int onSurfaceVariant) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(8));

        TextView meta = new TextView(this);
        meta.setText(res.language + " · " + res.instructionCount + " insns · "
                + res.blockCount + " blocks · " + res.elapsedMs + " ms");
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        meta.setTextColor(onSurfaceVariant);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        meta.setLayoutParams(mlp);
        AppFont.applyTo(meta);
        header.addView(meta);

        com.google.android.material.button.MaterialButton copyBtn =
                UiButtons.create(this, R.string.copy, UiButtons.Variant.TEXT);
        copyBtn.setOnClickListener(v -> {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Decompiled code", res.code));
                MpFeedback.show(this, "Copied", null);
            }
        });
        header.addView(copyBtn);
        contentContainer.addView(header);

        TextView codeView = new TextView(this);
        codeView.setText(res.fallback && res.instructionCount == 0
                ? getString(R.string.so_editor_decompile_placeholder)
                : highlightCode(this, res.code));
        codeView.setTextIsSelectable(true);
        codeView.setTypeface(android.graphics.Typeface.MONOSPACE);
        codeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        codeView.setTextColor(onSurface);
        codeView.setLineSpacing(dp(2), 1.1f);
        codeView.setPadding(dp(8), dp(8), dp(8), dp(24));
        contentContainer.addView(codeView);
    }

    private static CharSequence highlightCode(Context ctx, String code) {
        SpannableStringBuilder ssb = new SpannableStringBuilder(code);
        int colorComment = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF7C8B99);
        int colorKeyword = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorSecondary, 0xFF66B2FF);
        int colorAbi = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorSecondary, 0xFF4DD0E1);
        int colorNumber = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorTertiary, 0xFFFFB74D);
        int colorString = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorPrimary, 0xFF81C784);
        int colorLabel = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorTertiary, 0xFFCE93D8);

        // Strings.
        applySpan(ssb, Pattern.compile("\"[^\"\\n]*\""), colorString);
        // Numbers and hex literals.
        applySpan(ssb, Pattern.compile("\\b0x[0-9a-fA-F]+\\b|\\b\\d+\\b"), colorNumber);
        // Basic block labels.
        applySpan(ssb, Pattern.compile("(?m)^L_[0-9A-Fa-f]+:"), colorLabel);
        // Keywords.
        applySpan(ssb, Pattern.compile("\\b(dynamic|void|int64_t|int32_t|uint64_t|uint16_t|uint8_t|if|else|while|return|goto|null)\\b"), colorKeyword);
        // Dart ABI symbols.
        applySpan(ssb, Pattern.compile("\\b(PP|THR|DISPATCH_TABLE|HEAP_BASE|SP|decompress)\\b"), colorAbi);
        // Comments last so they override inner tokens.
        applySpan(ssb, Pattern.compile("(?m)//.*$"), colorComment);
        return ssb;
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



    /** Formats ARM64 disassembly to lowercase MT-style syntax with Dart ABI register aliases. */
    static String formatDartStyleAsm(String raw, boolean dartMode) {
        return InstructionFormatRules.defaultInstance.formatDartStyleAsm(raw, dartMode);
    }


    private void renderControlFlowList(int onSurface, int onSurfaceVariant) {
        if (instructionsLoading) {
            renderPlaceholderTab(getString(R.string.so_editor_tab_hex_loading), onSurfaceVariant);
            return;
        }
        if (currentCfg == null || currentCfg.isEmpty()) {
            renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        sub.setPadding(dp(4), dp(6), dp(4), dp(6));
        sub.setGravity(Gravity.CENTER_VERTICAL);

        TextView vaRange = new TextView(this);
        vaRange.setText(getString(R.string.so_editor_va_range,
                formatHex(currentFunction.vaddr),
                formatHex(currentFunction.vaddr + currentFunction.size)));
        vaRange.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(vaRange);
        vaRange.setTextColor(onSurface);
        vaRange.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(vaRange);

        TextView count = new TextView(this);
        String summaryMeta = getString(R.string.so_editor_basic_blocks_count, currentCfg.nodes.size())
                + " · " + currentCfg.edgeCount() + " edges"
                + (currentCfg.backEdgeCount > 0
                        ? " · " + currentCfg.backEdgeCount + (currentCfg.backEdgeCount == 1 ? " loop" : " loops")
                        : "");
        count.setText(summaryMeta);
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        count.setTextColor(onSurfaceVariant);
        AppFont.applyTo(count);

        sub.addView(vaRange);
        sub.addView(count);
        contentContainer.addView(sub);

        View div = new View(this);
        div.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        div.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        ((LinearLayout.LayoutParams) div.getLayoutParams()).setMargins(0, dp(4), 0, dp(8));
        contentContainer.addView(div);

        if (widgetCfg != null) {
            // Embedded vertical top-to-bottom CFG preview; tap anywhere to expand full screen.
            FrameLayout graphCard = new FrameLayout(this);
            android.graphics.drawable.GradientDrawable cardBg = new android.graphics.drawable.GradientDrawable();
            cardBg.setCornerRadius(dp(12));
            cardBg.setColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerLow, Color.TRANSPARENT));
            cardBg.setStroke(dp(1), withAlpha(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSecondary, Color.TRANSPARENT), 0x33));
            graphCard.setBackground(cardBg);
            graphCard.setClipToOutline(true);
            LinearLayout.LayoutParams gcLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(260));
            gcLp.bottomMargin = dp(10);
            graphCard.setLayoutParams(gcLp);

            CfgView preview = new CfgView(this);
            preview.setPreviewMode(true);
            preview.setGraph(widgetCfg);
            preview.setOnExpandRequested(this::showCfgDialog);
            graphCard.addView(preview, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            TextView expandBadge = new TextView(this);
            expandBadge.setText("Tap for full screen ⤢");
            expandBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            AppFont.bold(expandBadge);
            expandBadge.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT));
            android.graphics.drawable.GradientDrawable badgeBg = new android.graphics.drawable.GradientDrawable();
            badgeBg.setCornerRadius(dp(14));
            badgeBg.setColor(withAlpha(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.TRANSPARENT), 0xB8));
            expandBadge.setBackground(badgeBg);
            expandBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
            AppFont.applyTo(expandBadge);
            FrameLayout.LayoutParams ebLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.END);
            ebLp.setMargins(dp(8), dp(8), dp(8), dp(8));
            expandBadge.setOnClickListener(v -> showCfgDialog());
            graphCard.addView(expandBadge, ebLp);

            contentContainer.addView(graphCard);
        }

        for (int i = 0; i < currentCfg.nodes.size(); i++) {
            CfgBlock node = currentCfg.nodes.get(i);
            CfgBlock next = i + 1 < currentCfg.nodes.size()
                    ? currentCfg.nodes.get(i + 1) : null;
            contentContainer.addView(makeBlockCard(node, next, onSurface, onSurfaceVariant));
        }
    }

    /** Returns MT-style inline Dart AOT semantic annotation for a CFG instruction, if any. */
    String dartSemanticAnnotation(String rawText) {
        if (!functionIsDart || rawText == null || rawText.isEmpty()) return null;
        String lower = rawText.toLowerCase(Locale.ROOT).replace('	', ' ').trim();
        // LoadClassId: ubfx xD, xS, #12, #20
        if (lower.startsWith("ubfx ") && lower.contains("#12") && lower.contains("#20")) {
            String[] parts = lower.substring(5).split(",");
            if (parts.length >= 2) {
                String dst = parts[0].trim().replace('x', 'r').replace('w', 'r');
                String src = parts[1].trim().replace('x', 'r').replace('w', 'r');
                return "LoadClassId · " + dst + " = classId(" + src + ")";
            }
        }
        // DecompressPointer: add xD, xD, x28, lsl #32
        if (lower.startsWith("add ") && lower.contains("x28") && lower.contains("lsl #32")) {
            String[] parts = lower.substring(4).split(",");
            if (parts.length >= 1) {
                String dst = parts[0].trim().replace('x', 'r');
                return "DecompressPointer · " + dst;
            }
        }
        // Global dispatch table load: ldr x30, [x21, x30, lsl #3]
        if (lower.startsWith("ldr ") && lower.contains("[x21")) {
            return "GDT[cid + disp]()";
        }
        // ObjectPool load: ldr xD, [x27, #imm]
        if ((lower.startsWith("ldr ") || lower.startsWith("ldur ")) && lower.contains("x27")) {
            int hash = lower.indexOf('#');
            if (hash >= 0) {
                int end = hash + 1;
                while (end < lower.length() && lower.charAt(end) != ']' && lower.charAt(end) != ',' && lower.charAt(end) != ' ') end++;
                String tok = lower.substring(hash + 1, end);
                try {
                    long off = tok.startsWith("0x") ? Long.parseUnsignedLong(tok.substring(2), 16) : Long.parseLong(tok);
                    String note = dartPoolNotes != null ? dartPoolNotes.get(off) : null;
                    if (note != null && !note.isEmpty()) {
                        return "PP[0x" + Long.toHexString(off) + "] · " + note;
                    }
                    return "PP[0x" + Long.toHexString(off) + "]";
                } catch (NumberFormatException ignored) {}
            }
        }
        // Dart field load: ldur wD, [xS, #imm]
        if (lower.startsWith("ldur ") && !lower.contains("x29") && !lower.contains("x27") && !lower.contains("x26")) {
            int lb = lower.indexOf('[');
            int hash = lower.indexOf('#');
            if (lb >= 0 && hash > lb) {
                String[] lhs = lower.substring(5, lb).split(",");
                String dst = lhs[0].trim().replace('w', 'r').replace('x', 'r');
                String baseReg = lower.substring(lb + 1, lower.indexOf(',', lb)).trim().replace('x', 'r');
                int end = hash + 1;
                while (end < lower.length() && lower.charAt(end) != ']' && lower.charAt(end) != ' ') end++;
                String off = lower.substring(hash + 1, end);
                if (!off.startsWith("-")) {
                    return "LoadField · " + dst + " = " + baseReg + ".field_" + off;
                }
            }
        }
        // Branch target function name
        if (lower.startsWith("bl ") && dartFuncNames != null && !dartFuncNames.isEmpty()) {
            int idx = lower.indexOf("0x");
            if (idx >= 0) {
                int end = idx + 2;
                while (end < lower.length() && Character.digit(lower.charAt(end), 16) >= 0) end++;
                try {
                    long target = Long.parseUnsignedLong(lower.substring(idx + 2, end), 16);
                    String fn = dartFuncNames.get(target);
                    if (fn != null && !fn.isEmpty()) return "Call · " + fn;
                } catch (NumberFormatException ignored) {}
            }
        }
        return null;
    }

    private LinearLayout makeBlockCard(CfgBlock block, CfgBlock nextBlock,
                                       int onSurface, int onSurfaceVariant) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        card.setClickable(true);
        card.setFocusable(true);

        TextView header = new TextView(this);
        header.setText(formatHex(block.start));
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(header);
        header.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT));
        header.setPadding(0, 0, 0, dp(6));
        AppFont.applyTo(header);
        card.addView(header);

        RowPalette palette = currentPalette();
        for (DisasmLine insn : block.instructions) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(dp(2), dp(2), dp(2), dp(2));
            row.setGravity(Gravity.CENTER_VERTICAL);

            TextView addr = new TextView(this);
            addr.setText(formatHex(insn.address));
            addr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            addr.setTypeface(Typeface.MONOSPACE);
            addr.setTextColor(palette.addr);
            addr.setWidth(dp(76));
            AppFont.applyTo(addr);

            LinearLayout rightCol = new LinearLayout(this);
            rightCol.setOrientation(LinearLayout.VERTICAL);
            rightCol.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            String mnemonic = instMnemonic(insn.text);
            TextView text = new TextView(this);
            text.setText(highlightAsmSyntax(formatDartStyleAsm(insn.text, functionIsDart && isArm64)));
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            text.setTypeface(Typeface.MONOSPACE);
            text.setTextColor(palette.normal);
            AppFont.applyTo(text);
            rightCol.addView(text);

            String semNote = dartSemanticAnnotation(insn.text);
            if (semNote != null && !semNote.isEmpty()) {
                TextView noteTv = new TextView(this);
                noteTv.setText(semNote);
                noteTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                noteTv.setTypeface(Typeface.MONOSPACE);
                noteTv.setTextColor(palette.branch);
                AppFont.applyTo(noteTv);
                rightCol.addView(noteTv);
            }

            row.addView(addr);
            row.addView(rightCol);
            card.addView(row);
        }

        // Branch & flow indicators (Condition true / Fall through / Jump / Return)
        if (!block.outgoing.isEmpty()) {
            LinearLayout edgesCol = new LinearLayout(this);
            edgesCol.setOrientation(LinearLayout.VERTICAL);
            edgesCol.setPadding(dp(2), dp(6), dp(2), dp(2));
            for (CfgEdge edge : block.outgoing) {
                String edgeLabel;
                int edgeColor;
                if (edge.back) {
                    edgeLabel = "Jump → " + formatHex(edge.to.start) + " (loop)";
                    edgeColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorTertiary, Color.TRANSPARENT);
                } else if (edge.kind == CfgEdgeKind.TRUE) {
                    edgeLabel = "Condition true → " + formatHex(edge.to.start);
                    edgeColor = palette.branch;
                } else if (edge.kind == CfgEdgeKind.FALSE
                        || edge.kind == CfgEdgeKind.FALLTHROUGH) {
                    edgeLabel = "Fall through → " + formatHex(edge.to.start);
                    edgeColor = palette.load;
                } else {
                    edgeLabel = "Jump → " + formatHex(edge.to.start);
                    edgeColor = palette.load;
                }
                TextView eTv = new TextView(this);
                eTv.setText(edgeLabel);
                eTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                eTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                eTv.setTextColor(edgeColor);
                eTv.setPadding(dp(6), dp(4), dp(6), dp(4));
                eTv.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
                eTv.setClickable(true);
                eTv.setFocusable(true);
                final long targetVa = edge.to.start;
                eTv.setOnClickListener(v -> {
                    if (findInstructionIndex(targetVa) >= 0) {
                        scrollToInstruction(targetVa);
                    }
                });
                AppFont.applyTo(eTv);
                edgesCol.addView(eTv);
            }
            card.addView(edgesCol);
        } else {
            TextView retTv = new TextView(this);
            retTv.setText("Return / Exit");
            retTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            retTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            retTv.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorTertiary, Color.TRANSPARENT));
            retTv.setPadding(dp(2), dp(6), dp(2), dp(2));
            AppFont.applyTo(retTv);
            card.addView(retTv);
        }

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(4), 0, 0);

        TextView next = new TextView(this);
        next.setText(R.string.so_editor_next_block);
        next.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        next.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT));
        next.setMinHeight(dp(44));
        next.setGravity(Gravity.CENTER_VERTICAL);
        next.setPadding(dp(4), 0, dp(4), 0);
        AppFont.applyTo(next);
        next.setClickable(true);
        next.setFocusable(true);
        next.setOnClickListener(v -> {
            long targetVa = nextBlock != null ? nextBlock.start : block.end;
            if (findInstructionIndex(targetVa) >= 0) {
                scrollToInstruction(targetVa);
            } else if (nextBlock == null) {
                showCfgDialog();
            }
        });
        footer.addView(next);

        card.addView(footer);

        card.setOnClickListener(v -> {
            if (findInstructionIndex(block.start) >= 0) {
                scrollToInstruction(block.start);
            }
        });
        return card;
    }

    private String instMnemonic(String text) {
        if (text == null || text.isEmpty()) return "";
        int end = text.indexOf(' ');
        return end > 0 ? text.substring(0, end) : text;
    }

    // ---- Xrefs bottom sheet ----
    // W-13 P1: xrefs sheet moved to FunctionDetailXrefsSheet.
    private void showXrefsSheet() { xrefsSheet.showXrefsSheet(this); }
    void copyToClipboard(String text, String label) { FunctionDetailXrefsSheet.copyToClipboard(this, text, label); }



    // W-13 P1: edit instructions dialog moved to FunctionDetailEditDialog.
    void showEditInstructionsDialog() { editDialog.showEditInstructionsDialog(this); }
    void showEditInstructionsDialog(ArmInstruction inst) { editDialog.showEditInstructionsDialog(this, inst); }
    // ---- Pending patch queue actions ----

    private void undoLastPatchChange() {
        SOEditorShared.undoLastPatchChange(soPath, patchQueue, patchUndoStack, patchRedoStack,
                msg -> MpFeedback.show(this, msg, bottomBar),
                getString(R.string.so_editor_undo_done),
                e -> getString(R.string.so_editor_undo_failed, Exceptions.briefMessage(e)),
                () -> {
                    updateSaveButtonState();
                    updateOverlaySaveButton();
                    renderChangesList();
                });
    }

    private void redoLastPatchChange() {
        SOEditorShared.redoLastPatchChange(soPath, patchQueue, patchUndoStack, patchRedoStack,
                msg -> MpFeedback.show(this, msg, bottomBar),
                getString(R.string.so_editor_redo_done),
                e -> getString(R.string.so_editor_redo_failed, Exceptions.briefMessage(e)),
                () -> {
                    updateSaveButtonState();
                    updateOverlaySaveButton();
                    renderChangesList();
                });
    }

    void updateSaveButtonState() {
        SOEditorShared.updateSaveButtonState(this, saveBtn, savingPatches, patchQueue);
    }

    void updateOverlaySaveButton() {
        SOEditorShared.updateOverlaySaveButton(this, overlaySaveBtn, savingPatches, patchQueue);
    }

    private void showDetailOverflowMenu(View anchor) {
        PopupMenus.show(anchor, menu -> {
            MenuItem undo = menu.add(0, 20, 0, getString(R.string.so_editor_action_undo))
                    .setIcon(R.drawable.hex_undo_24px);
            undo.setEnabled(!patchUndoStack.isEmpty());
            MenuItem redo = menu.add(0, 21, 1, getString(R.string.so_editor_action_redo))
                    .setIcon(R.drawable.hex_redo_24px);
            redo.setEnabled(!patchRedoStack.isEmpty());
            String changesLabel = getString(R.string.so_editor_action_changes);
            if (patchQueue.size() > 0) changesLabel += " (" + patchQueue.size() + ")";
            menu.add(0, 22, 2, changesLabel).setIcon(R.drawable.ic_history);
        }, item -> {
            switch (item.getItemId()) {
                case 20:
                    undoLastPatchChange();
                    return true;
                case 21:
                    redoLastPatchChange();
                    return true;
                case 22:
                    openChangesScreen();
                    return true;
                default:
                    return false;
            }
        });
    }

    private void showChangesOverflowMenu(View anchor) {
        PopupMenus.show(anchor, menu -> {
            MenuItem undo = menu.add(0, 20, 0, getString(R.string.so_editor_action_undo))
                    .setIcon(R.drawable.hex_undo_24px);
            undo.setEnabled(!patchUndoStack.isEmpty());
            MenuItem redo = menu.add(0, 21, 1, getString(R.string.so_editor_action_redo))
                    .setIcon(R.drawable.hex_redo_24px);
            redo.setEnabled(!patchRedoStack.isEmpty());
        }, item -> {
            switch (item.getItemId()) {
                case 20:
                    undoLastPatchChange();
                    return true;
                case 21:
                    redoLastPatchChange();
                    return true;
                default:
                    return false;
            }
        });
    }

    // ---- Changes overlay screen ----

    private LinearLayout createOverlayScaffold(String sectionTitle, boolean useChangesMenu) {
        closeOverlayScreen();
        LinearLayout screen = SOEditorShared.createOverlayScaffold(this, sectionTitle,
                soPath, 48, this::closeOverlayScreen,
                v -> {
                    if (useChangesMenu) showChangesOverflowMenu(v);
                    else showDetailOverflowMenu(v);
                },
                this::confirmApplyPatches,
                btn -> {
                    overlaySaveBtn = btn;
                    updateOverlaySaveButton();
                });
        overlayScreenView = screen;
        return screen;
    }

    private void closeOverlayScreen() {
        if (overlayScreenView != null
                && overlayScreenView.getParent() instanceof ViewGroup) {
            ((ViewGroup) overlayScreenView.getParent()).removeView(overlayScreenView);
        }
        overlayScreenView = null;
        changesListContainer = null;
        changesEmptyView = null;
        overlaySaveBtn = null;
    }

    private void openChangesScreen() {
        LinearLayout screen = createOverlayScaffold(getString(R.string.so_editor_action_changes), true);
        SOEditorShared.openChangesScreen(this, screen,
                getString(R.string.so_editor_action_changes), getString(R.string.so_editor_patch_empty),
                c -> changesListContainer = c, v -> changesEmptyView = v, this::renderChangesList);
    }

    void renderChangesList() {
        if (changesListContainer == null) return;
        changesListContainer.removeAllViews();
        List<ElfPatch> patches = patchQueue.all();
        if (patches.isEmpty()) {
            if (changesEmptyView != null) {
                changesEmptyView.setText(R.string.so_editor_patch_empty);
                changesListContainer.addView(changesEmptyView);
            }
            return;
        }
        for (ElfPatch patch : patches) {
            MaterialCheckBox cb = MpFields.checkBox(this, null, patch.enabled,
                    isChecked -> {
                        boolean prev = patch.enabled;
                        if (prev != isChecked) {
                            patchQueue.setEnabled(patch.id, isChecked);
                            SOEditorShared.recordPatchToggle(patchUndoStack, patchRedoStack, patch, prev, isChecked);
                            updateSaveButtonState();
                            updateOverlaySaveButton();
                        }
                    });
            cb.setContentDescription(patch.label);

            changesListContainer.addView(SOEditorShared.buildPatchRow(this, cb,
                    getString(R.string.so_editor_edited_message,
                            patch.label != null && !patch.label.isEmpty() ? patch.label : "Patch"),
                    String.format(Locale.US, "OFF %08X · %s",
                            patch.offset & 0xFFFFFFFFL, port().bytesToHex(patch.replacement)),
                    getString(R.string.so_editor_patch_delete), 48, v -> {
                        patchQueue.remove(patch.id);
                        SOEditorShared.recordPatchRemove(patchUndoStack, patchRedoStack, patch);
                        updateSaveButtonState();
                        updateOverlaySaveButton();
                        renderChangesList();
                    }));
        }
    }

    // ---- Save pending patches ----

    private void confirmApplyPatches() {
        SOEditorShared.confirmApplyPatches(this, savingPatches, patchQueue, soPath, bottomBar,
                this::applyPatches, DialogUtil::showStyled);
    }

    private void applyPatches() {
        if (savingPatches || soPath == null) return;
        savingPatches = true;
        updateSaveButtonState();
        updateOverlaySaveButton();
        final File target = new File(soPath);
        final String rootOriginal = originalPath;
        final List<ElfPatch> patches = new ArrayList<>(patchQueue.enabled());
        MpFeedback.show(this, getString(R.string.saving), bottomBar);
        SOEditorShared.savePatchesAsync(this, target, rootOriginal, patches,
                (writeBackSource, patchesToVerify) ->
                        verifyPatchesOnDisk(writeBackSource, patchesToVerify),
                saved -> {
                    if (saved.localSaved()) {
                        verifyPatchesOnDisk(target, patches);
                    }
                    if (saved.rootDifferent()) {
                        File written = new File(rootOriginal);
                        if (written.isFile() && written.canRead()) {
                            verifyPatchesOnDisk(written, patches);
                        }
                    }
                },
                outcome -> {
                    savingPatches = false;
                    if (outcome.error() != null) {
                        updateSaveButtonState();
                        updateOverlaySaveButton();
                        MpFeedback.show(this,
                                getString(R.string.so_editor_save_failed, outcome.error()), bottomBar);
                    } else {
                        patchQueue.clear();
                        patchUndoStack.clear();
                        patchRedoStack.clear();
                        decompileCache.clear();
                        updateSaveButtonState();
                        updateOverlaySaveButton();
                        closeOverlayScreen();
                        MpFeedback.show(this, getString(R.string.so_editor_saved_with_backup,
                                outcome.backupPath() == null ? "-" : outcome.backupPath()), bottomBar);
                        if (currentFunction != null) {
                            loadFunctionCode(currentFunction);
                        } else {
                            startAnalysis();
                        }
                    }
                });
    }

    private static void verifyPatchesOnDisk(File file, List<ElfPatch> patches)
            throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            for (ElfPatch p : patches) {
                byte[] actual = new byte[p.replacement.length];
                raf.seek(p.offset);
                raf.readFully(actual);
                if (!Arrays.equals(actual, p.replacement)) {
                    throw new IOException("Saved bytes do not match at 0x"
                            + Long.toHexString(p.offset));
                }
            }
        }
    }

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
