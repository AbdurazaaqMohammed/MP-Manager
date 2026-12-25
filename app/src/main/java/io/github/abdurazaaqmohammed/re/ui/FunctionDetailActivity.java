package io.github.abdurazaaqmohammed.re.ui;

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
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Assembler;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Function;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Instruction;
import io.github.abdurazaaqmohammed.re.arm64.ArmFunctionDiscovery;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.re.arm64.ArmFunctionDisassembler;
import io.github.abdurazaaqmohammed.re.arm64.Elf32DisasmSupport;
import io.github.abdurazaaqmohammed.re.arm64.decoder.Arm32DisasmDecoder;
import io.github.abdurazaaqmohammed.re.arm64.decoder.ArmDisasmDecoder;
import io.github.abdurazaaqmohammed.re.cfg.CfgGraph;
import io.github.abdurazaaqmohammed.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.widget.ProgressBar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import io.github.abdurazaaqmohammed.re.dart.DartAotParser;
import io.github.abdurazaaqmohammed.re.elf.ElfPatch;
import io.github.abdurazaaqmohammed.re.elf.ElfPatchQueue;
import io.github.abdurazaaqmohammed.re.elf.ElfSavePipeline;
import io.github.abdurazaaqmohammed.re.elf.JniEnvTable;
import io.github.abdurazaaqmohammed.re.dart.DartFunctionInfo;
import io.github.abdurazaaqmohammed.re.pseudocode.DecompilerEngine;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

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

    private static final int INSTRUCTION_PAGE_SIZE = 200;
    private static final int MAX_HEX_BYTES = 256;

    private static final int XREF_CALL = 0;
    private static final int XREF_JUMP = 1;
    private static final int XREF_DATA = 2;

    private Toolbar toolbar;
    private LinearLayout tabStrip;
    private TextView subtitleView;
    private ScrollView contentScroll;
    private LinearLayout contentContainer;
    private LinearLayout bottomBar;

    private String soPath;
    private String originalPath;
    private long functionVa;
    private String functionName;
    private String functionRawName;
    private long functionSize;
    private long functionOffset = -1;
    private String functionBind;
    private String functionLibrary;
    private boolean functionArm32;
    private boolean functionThumb;
    private boolean functionHasSymbol;
    private boolean functionIsDart;
    private boolean pendingOpenXrefs;
    private long selectedInstructionVa = -1L;
    private final Map<Long, DecompilerEngine.Result> decompileCache = new HashMap<>();
    private static final Map<String, Map<Long, String>> DART_POOL_NOTES_CACHE = new HashMap<>();
    private static final Map<String, Map<Long, String>> DART_FUNC_NAMES_CACHE = new HashMap<>();
    private volatile Map<Long, String> dartPoolNotes = Collections.emptyMap();
    private volatile Map<Long, String> dartFuncNames = Collections.emptyMap();

    // Navigation history stores selected function start addresses.
    private final Deque<Long> backwardHistory = new ArrayDeque<>(16);
    private final Deque<Long> forwardHistory = new ArrayDeque<>(16);

    // Shared discovery and decode state.
    private final List<Arm64Function> allFunctions = new ArrayList<>();
    private final Map<Long, Arm64Function> functionByVa = new HashMap<>();
    private Arm64Function currentFunction;
    private final List<Arm64Instruction> instructions = new ArrayList<>();
    private final List<DisasmInsn> insnModel = new ArrayList<>();
    private CfgGraph currentCfg = CfgGraph.empty();
    private boolean isArm64 = true;
    private boolean supportedElf = true;
    private boolean analyzing;
    private boolean analysisFailed;
    private String analysisError;
    private boolean instructionsLoading;
    private String loadError;
    private int loadedBytes;
    private int loadToken;
    private int visibleInstructionCount;

    // UI state
    private int currentTab = TAB_DISASSEMBLY;
    private final Map<Integer, TextView> tabLabels = new HashMap<>();
    private final Map<Integer, View> tabUnderlines = new HashMap<>();
    private final Map<Long, View> renderedInstructionRows = new HashMap<>();
    private long pendingScrollVa = -1;

    // Views updated per tab
    private TextView backwardBtn;
    private TextView forwardBtn;
    private TextView ctxBtn;
    private TextView xrefsBtn;
    private TextView indexBtn;
    private ImageButton saveBtn;
    private ImageButton overflowBtn;

    // Pending byte patches for this .so file.
    private final ElfPatchQueue patchQueue = new ElfPatchQueue();
    private final Deque<PatchUndoOp> patchUndoStack = new ArrayDeque<>();
    private final Deque<PatchUndoOp> patchRedoStack = new ArrayDeque<>();
    private boolean savingPatches;

    // Changes overlay screen state.
    private View overlayScreenView;
    private LinearLayout changesListContainer;
    private TextView changesEmptyView;
    private ImageButton overlaySaveBtn;

    private static final class PatchUndoOp {
        static final int OP_ADD = 1;
        static final int OP_REMOVE = 2;
        static final int OP_TOGGLE = 3;
        final int kind;
        final ElfPatch patch;
        final boolean oldEnabled;
        final boolean newEnabled;

        PatchUndoOp(int kind, ElfPatch patch, boolean oldEnabled, boolean newEnabled) {
            this.kind = kind;
            this.patch = patch;
            this.oldEnabled = oldEnabled;
            this.newEnabled = newEnabled;
        }
    }

    private static final class RowPalette {
        int addr;
        int branch;
        int ret;
        int load;
        int normal;
        int hex;
    }

    private static final class XrefItem {
        final long from;
        final long to;
        final int kind;

        XrefItem(long from, long to, int kind) {
            this.from = from;
            this.to = to;
            this.kind = kind;
        }
    }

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
        int surface = resolveColor(com.google.android.material.R.attr.colorSurface);
        int onSurface = resolveColor(com.google.android.material.R.attr.colorOnSurface);
        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);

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
        title.setTypeface(null, Typeface.BOLD);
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
        subtitleView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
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

        int colorPrimary = resolveColor(com.google.android.material.R.attr.colorPrimary);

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
        int colorPrimary = resolveColor(com.google.android.material.R.attr.colorPrimary);
        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);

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
        btn.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        btn.setTextColor(selected ? colorPrimary : onSurfaceVariant);
        btn.setGravity(Gravity.CENTER);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        AppFont.applyTo(btn);

        View underline = new View(this);
        underline.setBackgroundColor(selected ? colorPrimary
                : resolveColor(com.google.android.material.R.attr.colorSurface));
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
        int colorPrimary = resolveColor(com.google.android.material.R.attr.colorPrimary);
        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);
        int surface = resolveColor(com.google.android.material.R.attr.colorSurface);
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
                label.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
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
        btn.setTypeface(null, Typeface.BOLD);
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

    private void updateBottomBar() {
        int colorPrimary = resolveColor(com.google.android.material.R.attr.colorPrimary);
        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);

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
        if (currentCfg == null || currentCfg.isEmpty()) {
            MpFeedback.show(this, getString(R.string.so_editor_cfg_placeholder), null);
            return;
        }
        CfgDialog.show(this, getString(R.string.so_editor_cfg_dialog_title, getDisplayName()),
                currentCfg);
    }

    private void showIndexMenu() {
        if (currentFunction == null) return;
        if (currentCfg == null || currentCfg.isEmpty()) {
            MpFeedback.show(this, getString(R.string.so_editor_no_insns), null);
            return;
        }
        final List<CfgGraph.Node> nodes = currentCfg.nodes;
        String[] labels = new String[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            CfgGraph.Node node = nodes.get(i);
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
        AlertDialog dialog = DialogUtil.showHorizontal(b);
        DialogUtil.applyAppFont(dialog);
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

    private void navigateToFunction(Arm64Function target) {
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

    private void navigateToAddress(long rawVa) {
        if (rawVa <= 0) return;
        long targetVa = Elf32DisasmSupport.normalizeSymbolAddress(rawVa, isArm64);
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
        Arm64Function target = findFunction(targetVa);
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
        Arm64Function target = popValidFunction(backwardHistory);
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
        Arm64Function target = popValidFunction(forwardHistory);
        if (target == null) {
            updateBottomBar();
            return;
        }
        applyFunction(target);
        loadFunctionCode(target);
    }

    private Arm64Function popValidFunction(Deque<Long> stack) {
        while (!stack.isEmpty()) {
            long va = stack.pop();
            Arm64Function f = findFunction(va);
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

    private void startAnalysis() {
        if (analyzing) return;
        analyzing = true;
        analysisFailed = false;
        analysisError = null;
        currentFunction = null;
        instructions.clear();
        insnModel.clear();
        currentCfg = CfgGraph.empty();
        renderedInstructionRows.clear();
        renderCurrentTab();

        final String path = soPath;
        final long requestedVa = functionVa;
        AppExecutors.io().execute(() -> {
            final List<Arm64Function> found = new ArrayList<>();
            final Map<Long, Arm64Function> foundByVa = new HashMap<>();
            Arm64Function selected = null;
            List<Arm64Instruction> decoded = new ArrayList<>();
            List<DisasmInsn> model = new ArrayList<>();
            CfgGraph cfg = CfgGraph.empty();
            int consumedBytes = 0;
            boolean arm64 = true;
            boolean supported = true;
            String error = null;
            try (RandomAccessFile raf = new RandomAccessFile(new File(path), "r")) {
                ElfParser elf = new ElfParser(raf);
                arm64 = ArmFunctionDiscovery.isArm64Elf(elf);
                supported = Elf32DisasmSupport.isSupportedElf(elf.is64, elf.machine);
                long normalized = Elf32DisasmSupport.normalizeSymbolAddress(requestedVa, arm64);
                // Fast path: when opening a Dart function (or any function with known offset/size),
                // skip the slow full-binary ArmFunctionDiscovery scan so disassembly opens instantly.
                if (functionIsDart && functionOffset >= 0 && functionSize > 0) {
                    selected = buildFallbackFunction(normalized, arm64);
                } else {
                    List<Arm64Function> discovered = ArmFunctionDiscovery.discover(raf, elf);
                    if (discovered != null) found.addAll(discovered);
                    for (Arm64Function f : found) foundByVa.put(f.vaddr, f);
                    selected = foundByVa.get(normalized);
                    if (selected == null) selected = buildFallbackFunction(normalized, arm64);
                    if (selected == null && !found.isEmpty()) {
                        selected = ArmFunctionDiscovery.findForAddress(found, normalized);
                    }
                }
                if (selected != null) {
                    if (!foundByVa.containsKey(selected.vaddr)) {
                        found.add(selected);
                        Collections.sort(found, Comparator.comparingLong(f -> f.vaddr));
                        foundByVa.put(selected.vaddr, selected);
                    }
                    if (supported) {
                        int[] consumed = new int[1];
                        decoded = ArmFunctionDisassembler.decodeFunction(raf, selected,
                                arm64, Collections.emptyMap(),
                                new ArmDisasmDecoder(), new Arm32DisasmDecoder(),
                                ArmFunctionDisassembler.DEFAULT_MAX_BYTES, consumed);
                        consumedBytes = consumed[0];
                        model = toModel(decoded);
                        cfg = CfgGraph.fromInstructions(selected.vaddr, model);
                    }
                }
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }

            if (functionIsDart && soPath != null) {
                Map<Long, String> cachedPool = DART_POOL_NOTES_CACHE.get(soPath);
                Map<Long, String> cachedNames = DART_FUNC_NAMES_CACHE.get(soPath);
                if (cachedPool == null || cachedNames == null) {
                    try (RandomAccessFile dRaf = new RandomAccessFile(new File(soPath), "r");
                         ElfParser dElf = new ElfParser(dRaf)) {
                        DartAotParser.ParseResult dr = DartAotParser.parse(dRaf, dElf);
                        if (dr.supported && dr.objectPool != null) {
                            cachedPool = dr.objectPool.buildDecompilerAnnotations();
                            cachedNames = new HashMap<>();
                            for (DartFunctionInfo df : dr.functions) {
                                if (df.displayName != null && !df.displayName.isEmpty()) {
                                    cachedNames.put(df.va, df.displayName);
                                }
                            }
                            DART_POOL_NOTES_CACHE.put(soPath, cachedPool);
                            DART_FUNC_NAMES_CACHE.put(soPath, cachedNames);
                        }
                    } catch (Exception ignored) {
                    }
                }
                if (cachedPool != null) dartPoolNotes = cachedPool;
                if (cachedNames != null) dartFuncNames = cachedNames;
            }
            final List<Arm64Function> finalFound = found;
            final Map<Long, Arm64Function> finalByVa = foundByVa;
            final Arm64Function finalSelected = selected;
            final List<Arm64Instruction> finalDecoded = decoded;
            final List<DisasmInsn> finalModel = model;
            final CfgGraph finalCfg = cfg;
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
                    loadedBytes = finalConsumed;
                    visibleInstructionCount = Math.min(INSTRUCTION_PAGE_SIZE, instructions.size());
                    updateToolbarSubtitle();
                }
                updateBottomBar();
                renderCurrentTab();
            });
        });
    }

    private Arm64Function buildFallbackFunction(long normalizedVa, boolean arm64) {
        if (functionOffset < 0 && functionSize <= 0) return null;
        Arm64Function f = new Arm64Function();
        f.vaddr = normalizedVa;
        f.fileOffset = functionOffset;
        f.size = functionSize;
        String raw = functionRawName != null && !functionRawName.isEmpty()
                ? functionRawName : functionName;
        f.name = raw != null && !raw.isEmpty() ? raw : "sub_" + Long.toHexString(normalizedVa);
        f.demangledName = functionName != null && !functionName.isEmpty() ? functionName : f.name;
        f.bindName = functionBind != null && !functionBind.isEmpty() ? functionBind : "LOCAL";
        f.isExported = "GLOBAL".equals(f.bindName);
        f.isArm32 = !arm64 || functionArm32;
        f.isThumb = functionThumb;
        f.hasSymbol = functionHasSymbol;
        return f;
    }

    private void loadFunctionCode(Arm64Function target) {
        final int token = ++loadToken;
        instructionsLoading = true;
        loadError = null;
        instructions.clear();
        insnModel.clear();
        currentCfg = CfgGraph.empty();
        loadedBytes = 0;
        visibleInstructionCount = 0;
        renderedInstructionRows.clear();
        renderCurrentTab();

        final String path = soPath;
        final boolean arm64 = isArm64;
        final boolean supported = supportedElf;
        AppExecutors.io().execute(() -> {
            List<Arm64Instruction> decoded = new ArrayList<>();
            List<DisasmInsn> model = new ArrayList<>();
            CfgGraph cfg = CfgGraph.empty();
            int consumedBytes = 0;
            String error = null;
            if (supported && path != null) {
                try (RandomAccessFile raf = new RandomAccessFile(new File(path), "r")) {
                    int[] consumed = new int[1];
                    decoded = ArmFunctionDisassembler.decodeFunction(raf, target,
                            arm64, Collections.emptyMap(),
                            new ArmDisasmDecoder(), new Arm32DisasmDecoder(),
                            ArmFunctionDisassembler.DEFAULT_MAX_BYTES, consumed);
                    consumedBytes = consumed[0];
                    model = toModel(decoded);
                    cfg = CfgGraph.fromInstructions(target.vaddr, model);
                } catch (Exception e) {
                    error = Exceptions.briefMessage(e);
                }
            }
            final List<Arm64Instruction> finalDecoded = decoded;
            final List<DisasmInsn> finalModel = model;
            final CfgGraph finalCfg = cfg;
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
                loadedBytes = finalConsumed;
                visibleInstructionCount = Math.min(INSTRUCTION_PAGE_SIZE, instructions.size());
                updateBottomBar();
                renderCurrentTab();
            });
        });
    }

    private void loadMoreCode() {
        if (currentFunction == null || instructionsLoading || !supportedElf) return;
        final Arm64Function target = currentFunction;
        long remaining = target.size - loadedBytes;
        if (remaining <= 0 || target.fileOffset < 0) return;
        final long startOffset = target.fileOffset + loadedBytes;
        final long startVaddr = target.vaddr + loadedBytes;
        final boolean thumbMode = !isArm64 && target.isThumb;
        int align = thumbMode ? 2 : 4;
        int numBytes = (int) Math.min(remaining, ArmFunctionDisassembler.DEFAULT_MAX_BYTES);
        numBytes = (numBytes / align) * align;
        if (numBytes <= 0) return;
        final int finalNumBytes = numBytes;
        final boolean isLastChunk = (loadedBytes + numBytes >= target.size);
        instructionsLoading = true;
        renderCurrentTab();
        final int token = ++loadToken;
        AppExecutors.io().execute(() -> {
            List<Arm64Instruction> extra = new ArrayList<>();
            List<DisasmInsn> model = new ArrayList<>();
            CfgGraph cfg = CfgGraph.empty();
            int consumedBytes = 0;
            String error = null;
            try (RandomAccessFile raf = new RandomAccessFile(new File(soPath), "r")) {
                int[] consumed = new int[1];
                extra = ArmFunctionDisassembler.decodeChunk(raf, startOffset, startVaddr,
                        finalNumBytes, isArm64, thumbMode, isLastChunk,
                        Collections.emptyMap(), new ArmDisasmDecoder(), new Arm32DisasmDecoder(),
                        consumed);
                consumedBytes = consumed[0];
                List<Arm64Instruction> merged = new ArrayList<>(instructions);
                merged.addAll(extra);
                model = toModel(merged);
                cfg = CfgGraph.fromInstructions(target.vaddr, model);
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }
            final List<Arm64Instruction> finalExtra = extra;
            final List<DisasmInsn> finalModel = model;
            final CfgGraph finalCfg = cfg;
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
                if (visibleInstructionCount == 0) {
                    visibleInstructionCount = Math.min(INSTRUCTION_PAGE_SIZE, instructions.size());
                }
                updateBottomBar();
                renderCurrentTab();
            });
        });
    }

    private void applyFunction(Arm64Function f) {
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

    private static List<DisasmInsn> toModel(List<Arm64Instruction> list) {
        List<DisasmInsn> out = new ArrayList<>(list.size());
        for (Arm64Instruction inst : list) {
            int size = inst.rawBytes != null && inst.rawBytes.length > 0
                    ? inst.rawBytes.length : (inst.isThumb ? 2 : 4);
            String text = inst.fullAsm != null && !inst.fullAsm.isEmpty()
                    ? inst.fullAsm : (inst.mnemonic != null ? inst.mnemonic : ".inst");
            out.add(new DisasmInsn(inst.address, size, text));
        }
        return out;
    }

    private Arm64Function findFunction(long va) {
        long normalized = Elf32DisasmSupport.normalizeSymbolAddress(va, isArm64);
        Arm64Function exact = functionByVa.get(normalized);
        if (exact != null) return exact;
        exact = ArmFunctionDiscovery.findExact(allFunctions, normalized);
        if (exact != null) return exact;
        return ArmFunctionDiscovery.findContaining(allFunctions, normalized);
    }

    private int findInstructionIndex(long va) {
        long normalized = Elf32DisasmSupport.normalizeSymbolAddress(va, isArm64);
        for (int i = 0; i < instructions.size(); i++) {
            if (instructions.get(i).address == normalized) return i;
        }
        return -1;
    }

    private String getDisplayName() {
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
        int onSurface = resolveColor(com.google.android.material.R.attr.colorOnSurface);
        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);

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
        DecompilerEngine.Result cached = decompileCache.get(targetVa);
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

        final List<DisasmInsn> snapshot = new ArrayList<>(insnModel);
        final Map<Long, String> symMap = new HashMap<>();
        for (Arm64Function f : allFunctions) {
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
            DecompilerEngine.Result res = DecompilerEngine.decompile(
                    new DecompilerEngine.Request(name, raw, lib, targetVa, size,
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

    private void displayDecompiledResult(DecompilerEngine.Result res, int onSurface, int onSurfaceVariant) {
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

    private static void applySpan(SpannableStringBuilder ssb, Pattern p, int color) {
        Matcher m = p.matcher(ssb);
        while (m.find()) {
            ssb.setSpan(new ForegroundColorSpan(color), m.start(), m.end(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private void renderPlaceholderTab(String message, int color) {
        TextView tv = new TextView(this);
        tv.setText(message);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTextColor(color);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(64), 0, dp(64));
        AppFont.applyTo(tv);
        contentContainer.addView(tv);
    }

    private void renderHexTab(int onSurface, int onSurfaceVariant) {
        if (currentFunction == null || functionSize <= 0 || functionOffset < 0 || soPath == null) {
            renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        long fnStart = currentFunction.fileOffset;
        long fnEnd = fnStart + Math.min(functionSize, MAX_HEX_BYTES);
        // Align window start back by ~5 rows (0x50 bytes) for MT-style surrounding context.
        long baseAligned = Math.max(0L, (fnStart - 0x50L) & ~0xFL);
        long windowEnd;
        byte[] buf;
        int read;
        try (RandomAccessFile raf = new RandomAccessFile(new File(soPath), "r")) {
            long fileLen = raf.length();
            windowEnd = Math.min(fileLen, ((fnEnd + 0x40L) + 0xFL) & ~0xFL);
            int total = (int) Math.min(Math.max(0L, windowEnd - baseAligned), MAX_HEX_BYTES + 0x100);
            if (total <= 0) {
                renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
                return;
            }
            raf.seek(baseAligned);
            buf = new byte[total];
            read = raf.read(buf);
            if (read <= 0) {
                renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
                return;
            }
        } catch (Exception e) {
            renderPlaceholderTab(Exceptions.briefMessage(e), onSurfaceVariant);
            return;
        }

        int surface = resolveColor(com.google.android.material.R.attr.colorSurface);
        int dividerCol = resolveColor(com.google.android.material.R.attr.colorOutlineVariant);
        int secondary = resolveColor(com.google.android.material.R.attr.colorSecondary);
        int onSecondary = resolveColor(com.google.android.material.R.attr.colorOnSecondary);
        int gutterCol = withAlpha(resolveColor(com.google.android.material.R.attr.colorOnSurface), 0x28);
        int dimCol = withAlpha(resolveColor(com.google.android.material.R.attr.colorOnSurface), 0x33);
        int selBg = withAlpha(secondary, 0x99);

        // Status bar text showing currently selected byte offset (e.g. "OFF 00AD435C").
        TextView offStatus = new TextView(this);
        offStatus.setText(String.format(Locale.US, "OFF %08X", fnStart & 0xFFFFFFFFL));
        offStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        offStatus.setTypeface(Typeface.MONOSPACE);
        offStatus.setTextColor(onSurface);
        offStatus.setPadding(dp(12), dp(8), dp(14), dp(8));
        offStatus.setClickable(true);
        offStatus.setFocusable(true);
        offStatus.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));

        // 16-byte-per-row Canvas Hex + ASCII grid (matches MT Manager layout).
        MtHexGridView grid = new MtHexGridView(this, buf, read, baseAligned, fnStart, fnEnd,
                onSurface, onSurfaceVariant, dividerCol, gutterCol, dimCol, selBg, onSecondary);
        grid.setOnOffsetSelected(selOff -> {
            offStatus.setText(String.format(Locale.US, "OFF %08X", selOff & 0xFFFFFFFFL));
        });
        offStatus.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                String txt = offStatus.getText().toString();
                cm.setPrimaryClip(ClipData.newPlainText("OFF", txt));
                MpFeedback.show(this, "Copied " + txt, bottomBar);
            }
        });

        // Fixed column header:  0 1 2 3 4 5 6 7 8 9 A B C D E F | 0123456789ABCDEF
        MtHexHeaderView header = new MtHexHeaderView(this, onSurfaceVariant, surface, dividerCol);
        header.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(22)));
        contentContainer.addView(header);

        View topRule = new View(this);
        topRule.setBackgroundColor(dividerCol);
        topRule.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        contentContainer.addView(topRule);

        contentContainer.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Status strip: keyboard/edit icon on left, "OFF 00AD435C" on right.
        LinearLayout statusBar = new LinearLayout(this);
        statusBar.setOrientation(LinearLayout.HORIZONTAL);
        statusBar.setGravity(Gravity.CENTER_VERTICAL);
        statusBar.setBackgroundColor(surface);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(4);
        statusBar.setLayoutParams(sbLp);

        ImageButton editHexBtn = new ImageButton(this);
        editHexBtn.setImageResource(R.drawable.hex_keyboard_24px);
        editHexBtn.setContentDescription(getString(R.string.cd_edit_bytes));
        editHexBtn.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        editHexBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(38)));
        DrawableCompat.setTint(editHexBtn.getDrawable(), onSurfaceVariant);
        editHexBtn.setOnClickListener(v -> showEditInstructionsDialog());

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));

        statusBar.addView(editHexBtn);
        statusBar.addView(spacer);
        statusBar.addView(offStatus);
        contentContainer.addView(statusBar);
    }

    private interface OnHexOffsetSelected {
        void onSelected(long fileOffset);
    }

    /** Fixed column header matching MT Manager: 0..F | 0123456789ABCDEF. */
    private static final class MtHexHeaderView extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint divPaint = new android.graphics.Paint();
        private final int bgColor;
        private static final String[] HEX_DIGITS = {
                "0","1","2","3","4","5","6","7","8","9","A","B","C","D","E","F"
        };

        MtHexHeaderView(Context ctx, int textColor, int bgColor, int divColor) {
            super(ctx);
            this.bgColor = bgColor;
            paint.setColor(textColor);
            paint.setTypeface(Typeface.MONOSPACE);
            divPaint.setColor(divColor);
            divPaint.setStrokeWidth(1f);
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            super.onDraw(c);
            c.drawColor(bgColor);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0) return;

            float addrW = w * 0.145f;
            float hexW = w * 0.575f;
            float asciiX = addrW + hexW;
            float cellW = hexW / 16f;
            float asciiCellW = (w - asciiX - 4f) / 16f;

            paint.setTextSize(Math.min(h * 0.62f, cellW * 0.78f));
            paint.setTextAlign(android.graphics.Paint.Align.CENTER);
            float baseY = h * 0.73f;

            for (int i = 0; i < 16; i++) {
                c.drawText(HEX_DIGITS[i], addrW + cellW * (i + 0.5f), baseY, paint);
                c.drawText(HEX_DIGITS[i], asciiX + 2f + asciiCellW * (i + 0.5f), baseY, paint);
            }
            c.drawLine(addrW, 0, addrW, h, divPaint);
            c.drawLine(asciiX, 0, asciiX, h, divPaint);
        }
    }

    /** 16-byte-per-row Hex + ASCII Canvas grid matching MT Manager. */
    private static final class MtHexGridView extends View {
        private final byte[] data;
        private final int length;
        private final long baseOff;
        private final long fnStart;
        private final long fnEnd;
        private final int rows;
        private final float density;
        private final float rowH;
        private final int onSurface;
        private final int onSurfaceVariant;
        private final int divColor;
        private final int gutterColor;
        private final int dimColor;
        private final int selBgColor;
        private final int selTextColor;
        private long selectedOff;
        private OnHexOffsetSelected listener;

        private final android.graphics.Paint textPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint addrPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint fillPaint = new android.graphics.Paint();
        private final android.graphics.Paint divPaint = new android.graphics.Paint();
        private static final char[] HEX = "0123456789ABCDEF".toCharArray();

        MtHexGridView(Context ctx, byte[] data, int length, long baseOff, long fnStart, long fnEnd,
                      int onSurface, int onSurfaceVariant, int divColor,
                      int gutterColor, int dimColor, int selBgColor, int selTextColor) {
            super(ctx);
            this.data = data;
            this.length = length;
            this.baseOff = baseOff;
            this.fnStart = fnStart;
            this.fnEnd = fnEnd;
            this.rows = (length + 15) / 16;
            this.density = getResources().getDisplayMetrics().density;
            this.rowH = 19f * density;
            this.onSurface = onSurface;
            this.onSurfaceVariant = onSurfaceVariant;
            this.divColor = divColor;
            this.gutterColor = gutterColor;
            this.dimColor = dimColor;
            this.selBgColor = selBgColor;
            this.selTextColor = selTextColor;
            this.selectedOff = fnStart;

            textPaint.setTypeface(Typeface.MONOSPACE);
            addrPaint.setTypeface(Typeface.MONOSPACE);
            addrPaint.setColor(onSurfaceVariant);
            divPaint.setColor(divColor);
            divPaint.setStrokeWidth(1f);
        }

        void setOnOffsetSelected(OnHexOffsetSelected l) {
            this.listener = l;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            int h = Math.max(1, Math.round(rows * rowH + 4f * density));
            setMeasuredDimension(w, h);
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            super.onDraw(c);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || length <= 0) return;

            float addrW = w * 0.145f;
            float hexW = w * 0.575f;
            float asciiX = addrW + hexW;
            float cellW = hexW / 16f;
            float asciiCellW = (w - asciiX - 4f) / 16f;

            float hexTextSize = Math.min(rowH * 0.64f, cellW * 0.68f);
            float addrTextSize = Math.min(rowH * 0.58f, addrW * 0.245f);
            float asciiTextSize = Math.min(rowH * 0.64f, asciiCellW * 1.15f);

            // Subtle gutter behind address column
            fillPaint.setColor(gutterColor);
            c.drawRect(0, 0, addrW, h, fillPaint);

            for (int r = 0; r < rows; r++) {
                float yTop = r * rowH;
                float baseY = yTop + rowH * 0.72f;
                long rowOff = baseOff + (long) r * 16L;

                // Left address label (e.g. AD4350)
                addrPaint.setTextSize(addrTextSize);
                addrPaint.setTextAlign(android.graphics.Paint.Align.RIGHT);
                c.drawText(String.format(Locale.US, "%06X", rowOff & 0xFFFFFFL),
                        addrW - 4f * density, baseY, addrPaint);

                int rowStart = r * 16;
                int rowEnd = Math.min(length, rowStart + 16);
                for (int col = 0; col < (rowEnd - rowStart); col++) {
                    int idx = rowStart + col;
                    long byteOff = baseOff + idx;
                    int val = data[idx] & 0xFF;
                    boolean inFn = byteOff >= fnStart && byteOff < fnEnd;
                    boolean isSel = byteOff == selectedOff;

                    float hx = addrW + col * cellW;
                    float ax = asciiX + 2f + col * asciiCellW;

                    // Dim out-of-function context bytes (MT Manager style)
                    if (!inFn) {
                        fillPaint.setColor(dimColor);
                        c.drawRect(hx, yTop, hx + cellW, yTop + rowH, fillPaint);
                        c.drawRect(ax, yTop, ax + asciiCellW, yTop + rowH, fillPaint);
                    }
                    // Highlight selected byte in both Hex and ASCII columns
                    if (isSel) {
                        fillPaint.setColor(selBgColor);
                        c.drawRect(hx, yTop + 1f, hx + cellW, yTop + rowH - 1f, fillPaint);
                        c.drawRect(ax, yTop + 1f, ax + asciiCellW, yTop + rowH - 1f, fillPaint);
                    }

                    // Hex byte
                    textPaint.setTextSize(hexTextSize);
                    textPaint.setTextAlign(android.graphics.Paint.Align.CENTER);
                    textPaint.setColor(isSel ? selTextColor : (inFn ? onSurface : onSurfaceVariant));
                    String pair = "" + HEX[(val >> 4) & 0xF] + HEX[val & 0xF];
                    c.drawText(pair, hx + cellW * 0.5f, baseY, textPaint);

                    // ASCII / Latin-1 char
                    textPaint.setTextSize(asciiTextSize);
                    char ch = (val >= 0x20 && val <= 0x7E) ? (char) val
                            : (val >= 0xA0 ? (char) val : ' ');
                    if (ch != ' ') {
                        c.drawText(String.valueOf(ch), ax + asciiCellW * 0.5f, baseY, textPaint);
                    }
                }
            }

            // Crisp vertical column dividers
            c.drawLine(addrW, 0, addrW, h, divPaint);
            c.drawLine(asciiX, 0, asciiX, h, divPaint);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                int w = getWidth();
                if (w <= 0) return true;
                float addrW = w * 0.145f;
                float hexW = w * 0.575f;
                float asciiX = addrW + hexW;
                float cellW = hexW / 16f;
                float asciiCellW = (w - asciiX - 4f) / 16f;

                int row = (int) (e.getY() / rowH);
                int col = -1;
                if (e.getX() >= addrW && e.getX() < asciiX) {
                    col = (int) ((e.getX() - addrW) / cellW);
                } else if (e.getX() >= asciiX) {
                    col = (int) ((e.getX() - asciiX - 2f) / asciiCellW);
                }
                if (row >= 0 && row < rows && col >= 0 && col < 16) {
                    int idx = row * 16 + col;
                    if (idx < length) {
                        selectedOff = baseOff + idx;
                        if (listener != null) listener.onSelected(selectedOff);
                        invalidate();
                        performClick();
                    }
                }
                return true;
            }
            return super.onTouchEvent(e);
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }
    }

    private RowPalette currentPalette() {
        RowPalette p = new RowPalette();
        p.addr = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);
        p.branch = resolveColor(com.google.android.material.R.attr.colorPrimary);
        p.ret = resolveColor(com.google.android.material.R.attr.colorError);
        p.load = resolveColor(com.google.android.material.R.attr.colorSecondary);
        p.normal = resolveColor(com.google.android.material.R.attr.colorOnSurface);
        p.hex = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);
        return p;
    }

    private Arm64Function findNeighborFunction(int delta) {
        if (currentFunction == null) return null;
        long curVa = currentFunction.vaddr;
        if (!allFunctions.isEmpty()) {
            int idx = -1;
            for (int i = 0; i < allFunctions.size(); i++) {
                if (allFunctions.get(i).vaddr == curVa) { idx = i; break; }
            }
            if (idx >= 0) {
                int target = idx + delta;
                if (target >= 0 && target < allFunctions.size()) return allFunctions.get(target);
            }
        }
        if (functionIsDart && dartFuncNames != null && !dartFuncNames.isEmpty()) {
            long bestVa = delta < 0 ? -1L : Long.MAX_VALUE;
            String bestName = null;
            for (Map.Entry<Long, String> e : dartFuncNames.entrySet()) {
                long va = e.getKey();
                if (delta < 0 && va < curVa && va > bestVa) {
                    bestVa = va;
                    bestName = e.getValue();
                } else if (delta > 0 && va > curVa && va < bestVa) {
                    bestVa = va;
                    bestName = e.getValue();
                }
            }
            if (bestName != null) {
                Arm64Function f = new Arm64Function();
                f.vaddr = bestVa;
                f.fileOffset = bestVa;
                f.size = 0;
                f.name = bestName;
                return f;
            }
        }
        return null;
    }

    private void addFunctionHeaderDivider(LinearLayout parent, int onSurface, int onSurfaceVariant) {
        addBoundaryHeaderRow(parent, getDisplayName(), functionLibrary,
                currentFunction != null ? currentFunction.size : functionSize,
                true, null);
    }

    private void addBoundaryHeaderRow(LinearLayout parent, String name, String lib,
                                      long sizeBytes, boolean active, View.OnClickListener onClick) {
        int outline = resolveColor(com.google.android.material.R.attr.colorOutline);
        int outlineVariant = resolveColor(com.google.android.material.R.attr.colorOutlineVariant);
        int containerHigh = resolveColor(com.google.android.material.R.attr.colorSurfaceContainerHigh);
        int containerLow = resolveColor(com.google.android.material.R.attr.colorSurfaceContainerLow);
        int secondary = resolveColor(com.google.android.material.R.attr.colorSecondary);
        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);

        View topRule = new View(this);
        topRule.setBackgroundColor(active ? outline : outlineVariant);
        topRule.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        parent.addView(topRule);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(active ? containerHigh : containerLow);
        bar.setPadding(dp(10), dp(7), dp(10), dp(7));
        if (onClick != null) {
            bar.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
            bar.setClickable(true);
            bar.setFocusable(true);
            bar.setOnClickListener(onClick);
        }

        TextView left = new TextView(this);
        String title = (name != null && !name.isEmpty()) ? name : "unnamed";
        if (lib != null && !lib.isEmpty()) {
            title += " · " + lib;
        }
        left.setText(title);
        left.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        left.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        left.setTextColor(active ? secondary : onSurfaceVariant);
        left.setSingleLine(true);
        left.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(left);

        TextView right = new TextView(this);
        right.setText(sizeBytes > 0 ? (sizeBytes + " B") : "jump");
        right.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        right.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        right.setTextColor(active ? secondary : onSurfaceVariant);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setCornerRadius(dp(8));
        pill.setColor(active ? containerHigh : containerLow);
        right.setBackground(pill);
        right.setPadding(dp(7), dp(2), dp(7), dp(2));
        bar.addView(right);

        parent.addView(bar);

        View botRule = new View(this);
        botRule.setBackgroundColor(active ? outline : outlineVariant);
        botRule.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        parent.addView(botRule);
    }

    private void renderDisassemblyTab(int onSurface, int onSurfaceVariant) {
        int primary = resolveColor(com.google.android.material.R.attr.colorPrimary);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(4), dp(4), dp(4), dp(8));

        TextView hName = new TextView(this);
        hName.setText(getDisplayName());
        hName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        hName.setTypeface(null, Typeface.BOLD);
        hName.setTextColor(onSurface);
        AppFont.applyTo(hName);
        header.addView(hName);

        if (currentFunction.name != null && !currentFunction.name.isEmpty()
                && !currentFunction.name.equals(getDisplayName())) {
            TextView hRaw = new TextView(this);
            hRaw.setText(currentFunction.name);
            hRaw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            hRaw.setTypeface(Typeface.MONOSPACE);
            hRaw.setTextColor(onSurfaceVariant);
            hRaw.setPadding(0, dp(2), 0, 0);
            AppFont.applyTo(hRaw);
            header.addView(hRaw);
        }

        String mode = isArm64 ? "AArch64" : (currentFunction.isThumb ? "Thumb" : "A32");
        String bind = currentFunction.bindName != null && !currentFunction.bindName.isEmpty()
                ? currentFunction.bindName : "LOCAL";
        TextView hMeta = new TextView(this);
        hMeta.setText(String.format(Locale.US, "VA %s · Off %s · %d B · %s · %s",
                formatHex(currentFunction.vaddr), formatHex(Math.max(0, currentFunction.fileOffset)),
                currentFunction.size, bind, mode));
        hMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hMeta.setTextColor(onSurfaceVariant);
        hMeta.setPadding(0, dp(2), 0, 0);
        AppFont.applyTo(hMeta);
        header.addView(hMeta);

        if (!instructions.isEmpty()) {
            TextView hCount = new TextView(this);
            hCount.setText(getString(R.string.so_editor_instruction_count, instructions.size()));
            hCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            hCount.setTextColor(primary);
            hCount.setPadding(0, dp(2), 0, 0);
            AppFont.applyTo(hCount);
            header.addView(hCount);
        }
        contentContainer.addView(header);

        View div = new View(this);
        div.setBackgroundColor(resolveColor(com.google.android.material.R.attr.colorOutlineVariant));
        div.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        ((LinearLayout.LayoutParams) div.getLayoutParams()).setMargins(0, dp(4), 0, dp(8));
        contentContainer.addView(div);

        if (!supportedElf) {
            renderPlaceholderTab(getString(R.string.so_editor_arch_unsupported), onSurfaceVariant);
            return;
        }
        if (instructionsLoading) {
            renderPlaceholderTab(getString(R.string.so_editor_tab_hex_loading), onSurfaceVariant);
            return;
        }
        if (loadError != null && instructions.isEmpty()) {
            renderPlaceholderTab(loadError, onSurfaceVariant);
            return;
        }
        if (instructions.isEmpty()) {
            renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        // Expand the visible page when an internal jump asks for a later row.
        long scrollTarget = -1;
        if (pendingScrollVa >= 0) {
            int idx = findInstructionIndex(pendingScrollVa);
            if (idx >= 0) {
                if (idx >= visibleInstructionCount) {
                    visibleInstructionCount = Math.min(instructions.size(), idx + 1);
                }
                scrollTarget = pendingScrollVa;
            }
            pendingScrollVa = -1;
        }
        if (visibleInstructionCount <= 0) {
            visibleInstructionCount = Math.min(INSTRUCTION_PAGE_SIZE, instructions.size());
        }
        visibleInstructionCount = Math.min(visibleInstructionCount, instructions.size());

        RowPalette palette = currentPalette();
        LinearLayout insnList = new LinearLayout(this);
        insnList.setOrientation(LinearLayout.VERTICAL);

        Arm64Function prevNeighbor = findNeighborFunction(-1);
        if (prevNeighbor != null) {
            final Arm64Function target = prevNeighbor;
            addBoundaryHeaderRow(insnList, "↑ " + target.getDisplayName(), "",
                    target.size, false, v -> navigateToFunction(target));
        }

        addFunctionHeaderDivider(insnList, onSurface, onSurfaceVariant);
        contentContainer.addView(insnList);
        appendInstructionRows(insnList, 0, visibleInstructionCount, palette);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(0, dp(8), 0, dp(8));
        contentContainer.addView(footer);
        addDisassemblyFooter(footer, insnList, palette);

        Arm64Function nextNeighbor = findNeighborFunction(1);
        if (nextNeighbor != null) {
            final Arm64Function target = nextNeighbor;
            addBoundaryHeaderRow(footer, "↓ " + target.getDisplayName(), "",
                    target.size, false, v -> navigateToFunction(target));
        }

        if (scrollTarget >= 0) {
            final View targetRow = renderedInstructionRows.get(scrollTarget);
            if (targetRow != null) {
                contentScroll.post(() -> {
                    int[] rowLoc = new int[2];
                    int[] scrollLoc = new int[2];
                    targetRow.getLocationOnScreen(rowLoc);
                    contentScroll.getLocationOnScreen(scrollLoc);
                    int delta = rowLoc[1] - scrollLoc[1];
                    contentScroll.smoothScrollTo(0, Math.max(0,
                            contentScroll.getScrollY() + delta - dp(16)));
                });
            }
        }
    }

    private void appendInstructionRows(LinearLayout insnList, int from, int to, RowPalette palette) {
        for (int i = from; i < to && i < instructions.size(); i++) {
            Arm64Instruction inst = instructions.get(i);
            LinearLayout row = makeInsnRow(inst, palette);
            insnList.addView(row);
            renderedInstructionRows.put(inst.address, row);
        }
    }

    private void addDisassemblyFooter(LinearLayout footer, LinearLayout insnList, RowPalette palette) {
        footer.removeAllViews();
        int remainingInstr = instructions.size() - visibleInstructionCount;
        if (remainingInstr > 0) {
            MaterialButton more = UiButtons.create(this,
                    getString(R.string.so_editor_show_more, remainingInstr),
                    UiButtons.Variant.OUTLINED);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(4), 0, dp(4));
            more.setLayoutParams(lp);
            more.setOnClickListener(v -> {
                int next = Math.min(instructions.size(),
                        visibleInstructionCount + INSTRUCTION_PAGE_SIZE);
                appendInstructionRows(insnList, visibleInstructionCount, next, palette);
                visibleInstructionCount = next;
                addDisassemblyFooter(footer, insnList, palette);
            });
            footer.addView(more);
        }
        if (supportedElf && currentFunction != null
                && currentFunction.fileOffset >= 0 && currentFunction.size > loadedBytes) {
            MaterialButton loadMore = UiButtons.create(this,
                    R.string.so_editor_load_more_code, UiButtons.Variant.OUTLINED);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(4), 0, dp(4));
            loadMore.setLayoutParams(lp);
            loadMore.setOnClickListener(v -> loadMoreCode());
            footer.addView(loadMore);
        }
    }

    private LinearLayout makeInsnRow(Arm64Instruction inst, RowPalette palette) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(4), dp(4), dp(4), dp(4));
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);

        TextView addr = new TextView(this);
        addr.setText(formatHex(inst.address));
        addr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        addr.setTypeface(Typeface.MONOSPACE);
        addr.setTextColor(palette.addr);
        addr.setWidth(dp(76));
        AppFont.applyTo(addr);

        LinearLayout textColumn = new LinearLayout(this);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        textColumn.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String line = inst.fullAsm != null && !inst.fullAsm.isEmpty()
                ? inst.fullAsm : (inst.mnemonic != null ? inst.mnemonic : ".inst");
        long branchTarget = ArmFunctionDisassembler.branchTarget(inst);
        String annotation = "";
        if (branchTarget > 0) {
            long lookup = Elf32DisasmSupport.normalizeSymbolAddress(branchTarget, isArm64);
            Arm64Function target = functionByVa.get(lookup);
            if (target != null && (currentFunction == null || target.vaddr != currentFunction.vaddr)) {
                annotation = "  <" + target.getDisplayName() + ">";
            } else if (functionIsDart && dartFuncNames != null) {
                String dName = dartFuncNames.get(lookup);
                if (dName != null && !dName.isEmpty()) {
                    annotation = "  <" + dName + ">";
                }
            }
        }

        if (annotation.isEmpty() && functionIsDart && dartPoolNotes != null && !dartPoolNotes.isEmpty()
                && (line.contains("X27") || line.contains("x27"))) {
            int hash = line.indexOf('#');
            if (hash >= 0) {
                int endIdx = hash + 1;
                while (endIdx < line.length() && (Character.isDigit(line.charAt(endIdx))
                        || line.charAt(endIdx) == 'x' || line.charAt(endIdx) == 'X'
                        || (line.charAt(endIdx) >= 'a' && line.charAt(endIdx) <= 'f')
                        || (line.charAt(endIdx) >= 'A' && line.charAt(endIdx) <= 'F'))) {
                    endIdx++;
                }
                String tok = line.substring(hash + 1, endIdx);
                try {
                    long poolOff = (tok.startsWith("0x") || tok.startsWith("0X"))
                            ? Long.parseUnsignedLong(tok.substring(2), 16)
                            : Long.parseLong(tok);
                    String note = dartPoolNotes.get(poolOff);
                    if (note != null && !note.isEmpty()) {
                        annotation = "  ; PP -> " + note;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (annotation.isEmpty() && functionIsDart) {
            String low = line.toLowerCase(Locale.ROOT);
            if (low.startsWith("brk")) {
                annotation = "  ; Throw or rethrow stub";
            } else {
                String sem = dartSemanticAnnotation(line);
                if (sem != null && !sem.isEmpty()) {
                    annotation = "  ; " + sem;
                }
            }
        }
        if (annotation.isEmpty() && !functionIsDart && isArm64
                && (line.contains("[X0") || line.contains("[x0")) && line.contains("#")) {
            int hash = line.indexOf('#');
            int endIdx = hash + 1;
            while (endIdx < line.length() && (Character.isDigit(line.charAt(endIdx))
                    || line.charAt(endIdx) == 'x' || line.charAt(endIdx) == 'X'
                    || (line.charAt(endIdx) >= 'a' && line.charAt(endIdx) <= 'f')
                    || (line.charAt(endIdx) >= 'A' && line.charAt(endIdx) <= 'F'))) endIdx++;
            String tok = line.substring(hash + 1, endIdx);
            try {
                long off = (tok.startsWith("0x") || tok.startsWith("0X"))
                        ? Long.parseUnsignedLong(tok.substring(2), 16) : Long.parseLong(tok);
                String jni = JniEnvTable.lookup64(off);
                if (jni != null) annotation = "  ; JNIEnv->" + jni;
            } catch (NumberFormatException ignored) {}
        }
        TextView asm = new TextView(this);
        String displayLine = formatDartStyleAsm(line, functionIsDart && isArm64);
        asm.setText(highlightAsmSyntax(displayLine + annotation));
        asm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        asm.setTypeface(Typeface.MONOSPACE);
        asm.setTextColor(palette.normal);
        AppFont.applyTo(asm);
        textColumn.addView(asm);

        TextView hex = new TextView(this);
        hex.setText(inst.getHexBytes());
        hex.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        hex.setTypeface(Typeface.MONOSPACE);
        hex.setTextColor(palette.hex);
        AppFont.applyTo(hex);
        textColumn.addView(hex);

        row.addView(addr);
        row.addView(textColumn);
        if (branchTarget > 0) {
            TextView chevron = new TextView(this);
            chevron.setText(">");
            chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            chevron.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            chevron.setTextColor(palette.branch);
            chevron.setPadding(dp(12), dp(8), dp(8), dp(8));
            chevron.setGravity(Gravity.CENTER_VERTICAL);
            chevron.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
            chevron.setClickable(true);
            chevron.setFocusable(true);
            chevron.setOnClickListener(v -> navigateToAddress(branchTarget));
            row.addView(chevron);
        }

        row.setContentDescription(formatHex(inst.address) + ", " + line);
        row.setMinimumHeight(dp(44));
        row.setClickable(true);
        row.setFocusable(true);
        boolean isSelected = selectedInstructionVa > 0 && inst.address == selectedInstructionVa;
        applyInsnRowSelectionBg(row, isSelected);
        row.setOnClickListener(v -> {
            if (selectedInstructionVa == inst.address) {
                // Second tap on already-selected instruction opens Edit instructions dialog.
                showEditInstructionsDialog(inst);
            } else {
                // First tap selects and highlights the instruction without opening the dialog.
                long prevVa = selectedInstructionVa;
                selectedInstructionVa = inst.address;
                if (prevVa > 0) {
                    View prevRow = renderedInstructionRows.get(prevVa);
                    if (prevRow != null) applyInsnRowSelectionBg(prevRow, false);
                }
                applyInsnRowSelectionBg(row, true);
                if (subtitleView != null) {
                    subtitleView.setText(getDisplayName() + " · VA " + formatHex(inst.address));
                }
                updateBottomBar();
            }
        });
        row.setOnLongClickListener(v -> {
            copyToClipboard(formatHex(inst.address) + ": " + line
                    + " [" + inst.getHexBytes() + "]",
                    getString(R.string.so_editor_instruction_label));
            return true;
        });
        return row;
    }

    private void applyInsnRowSelectionBg(View row, boolean selected) {
        if (selected) {
            row.setBackgroundColor(resolveColor(
                    com.google.android.material.R.attr.colorSecondaryContainer));
        } else {
            row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        }
    }

    private int mnemonicColor(Arm64Instruction inst, RowPalette palette) {
        String m = inst.mnemonic;
        if (Elf32DisasmSupport.isReturnMnemonic(m, inst.fullAsm)) return palette.ret;
        if (Elf32DisasmSupport.isBranchMnemonic(m)) return palette.branch;
        if (m != null && (m.startsWith("LDR") || m.startsWith("STR")
                || m.startsWith("LDP") || m.startsWith("STP")
                || m.startsWith("PUSH") || m.startsWith("POP")
                || m.startsWith("LDM") || m.startsWith("STM"))) {
            return palette.load;
        }
        return palette.normal;
    }

    private SpannableStringBuilder highlightMnemonic(String text, String mnemonic, int color) {
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        if (text == null || text.isEmpty()) return sb;
        int end = text.indexOf(' ');
        if (end <= 0) end = text.length();
        sb.setSpan(new ForegroundColorSpan(color), 0, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    /** Formats ARM64 disassembly to lowercase MT-style syntax with Dart ABI register aliases. */
    private static String formatDartStyleAsm(String raw, boolean dartMode) {
        if (raw == null || raw.isEmpty()) return "";
        String s = raw.replace('\t', ' ').trim().toLowerCase(Locale.ROOT);
        // Convert decimal immediates like #72 / #-16 to hex 0x48 / -0x10.
        java.util.regex.Matcher im = Pattern.compile("#(-?)(\\d+)\\b").matcher(s);
        StringBuffer sb = new StringBuffer();
        while (im.find()) {
            String sign = im.group(1);
            try {
                long v = Long.parseLong(im.group(2));
                im.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(sign + "0x" + Long.toHexString(v)));
            } catch (NumberFormatException ignored) {
                im.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(im.group(0)));
            }
        }
        im.appendTail(sb);
        s = sb.toString();
        if (dartMode) {
            s = s.replaceAll("\\bx29\\b", "xFP")
                 .replaceAll("\\bx30\\b", "xLR")
                 .replaceAll("\\bx15\\b", "xSP")
                 .replaceAll("\\bx26\\b", "xTHR")
                 .replaceAll("\\bx27\\b", "xPP")
                 .replaceAll("\\bx21\\b", "xDT")
                 .replaceAll("\\bx28\\b", "xHEAP")
                 .replaceAll("\\bx22\\b", "xNULL");
        }
        return s;
    }

    private SpannableStringBuilder highlightAsmSyntax(String text) {
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        if (text == null || text.isEmpty()) return sb;
        int colorOpcode = resolveColor(com.google.android.material.R.attr.colorSecondary);  // cyan / light blue
        int colorReg = resolveColor(com.google.android.material.R.attr.colorOnSurface);     // light grey / white
        int colorHex = resolveColor(com.google.android.material.R.attr.colorTertiary);      // purple / lavender
        int colorAnnot = resolveColor(com.google.android.material.R.attr.colorPrimary);     // green
        int colorComment = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant); // muted grey

        // Opcode (first token)
        int endOp = text.indexOf(' ');
        if (endOp <= 0) endOp = text.length();
        sb.setSpan(new ForegroundColorSpan(colorOpcode), 0, endOp, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, endOp, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

        // Registers
        applySpan(sb, Pattern.compile("\\b([xwXW]\\d{1,2}|wzr|xzr|sp|SP|xPP|xFP|xLR|xSP|xTHR|xDT|xHEAP|xNULL|r\\d{1,2}|lr|pc|fp)\\b"), colorReg);
        // Hex offsets, immediates, and branch target labels
        applySpan(sb, Pattern.compile("-?#?0x[0-9a-fA-F]+|#?-?\\d+\\b|\\b(sub|loc)_[0-9a-fA-F]+\\b"), colorHex);
        // Inline annotations / resolved target names / strings
        applySpan(sb, Pattern.compile("<[^>]+>|\"[^\"\\n]*\""), colorAnnot);
        // Secondary comments
        applySpan(sb, Pattern.compile("(//|;).*$"), colorComment);
        return sb;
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
        vaRange.setTypeface(null, Typeface.BOLD);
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
        div.setBackgroundColor(resolveColor(com.google.android.material.R.attr.colorOutlineVariant));
        div.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        ((LinearLayout.LayoutParams) div.getLayoutParams()).setMargins(0, dp(4), 0, dp(8));
        contentContainer.addView(div);

        // Embedded vertical top-to-bottom CFG preview; tap anywhere to expand full screen.
        FrameLayout graphCard = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable cardBg = new android.graphics.drawable.GradientDrawable();
        cardBg.setCornerRadius(dp(12));
        cardBg.setColor(resolveColor(com.google.android.material.R.attr.colorSurfaceContainerLow));
        cardBg.setStroke(dp(1), withAlpha(resolveColor(
                com.google.android.material.R.attr.colorSecondary), 0x33));
        graphCard.setBackground(cardBg);
        graphCard.setClipToOutline(true);
        LinearLayout.LayoutParams gcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(260));
        gcLp.bottomMargin = dp(10);
        graphCard.setLayoutParams(gcLp);

        CfgView preview = new CfgView(this);
        preview.setPreviewMode(true);
        preview.setGraph(currentCfg);
        preview.setOnExpandRequested(this::showCfgDialog);
        graphCard.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView expandBadge = new TextView(this);
        expandBadge.setText("Tap for full screen ⤢");
        expandBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        expandBadge.setTypeface(null, Typeface.BOLD);
        expandBadge.setTextColor(resolveColor(com.google.android.material.R.attr.colorOnSurface));
        android.graphics.drawable.GradientDrawable badgeBg = new android.graphics.drawable.GradientDrawable();
        badgeBg.setCornerRadius(dp(14));
        badgeBg.setColor(withAlpha(resolveColor(
                com.google.android.material.R.attr.colorSurfaceContainerHigh), 0xB8));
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

        for (int i = 0; i < currentCfg.nodes.size(); i++) {
            CfgGraph.Node node = currentCfg.nodes.get(i);
            CfgGraph.Node next = i + 1 < currentCfg.nodes.size()
                    ? currentCfg.nodes.get(i + 1) : null;
            contentContainer.addView(makeBlockCard(node, next, onSurface, onSurfaceVariant));
        }
    }

    /** Returns MT-style inline Dart AOT semantic annotation for a CFG instruction, if any. */
    private String dartSemanticAnnotation(String rawText) {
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

    private LinearLayout makeBlockCard(CfgGraph.Node block, CfgGraph.Node nextBlock,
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
        header.setTypeface(null, Typeface.BOLD);
        header.setTextColor(resolveColor(com.google.android.material.R.attr.colorPrimary));
        header.setPadding(0, 0, 0, dp(6));
        AppFont.applyTo(header);
        card.addView(header);

        RowPalette palette = currentPalette();
        for (DisasmInsn insn : block.instructions) {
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
            for (CfgGraph.Edge edge : block.outgoing) {
                String edgeLabel;
                int edgeColor;
                if (edge.back) {
                    edgeLabel = "Jump → " + formatHex(edge.to.start) + " (loop)";
                    edgeColor = resolveColor(com.google.android.material.R.attr.colorTertiary);
                } else if (edge.kind == CfgGraph.EdgeKind.TRUE) {
                    edgeLabel = "Condition true → " + formatHex(edge.to.start);
                    edgeColor = palette.branch;
                } else if (edge.kind == CfgGraph.EdgeKind.FALSE
                        || edge.kind == CfgGraph.EdgeKind.FALLTHROUGH) {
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
            retTv.setTextColor(resolveColor(com.google.android.material.R.attr.colorTertiary));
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
        next.setTextColor(resolveColor(com.google.android.material.R.attr.colorPrimary));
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

    private int mnemonicColorForText(String mnemonic, String fullText, RowPalette palette) {
        if (Elf32DisasmSupport.isReturnMnemonic(mnemonic, fullText)) return palette.ret;
        if (Elf32DisasmSupport.isBranchMnemonic(mnemonic)) return palette.branch;
        if (mnemonic.startsWith("LDR") || mnemonic.startsWith("STR")
                || mnemonic.startsWith("LDP") || mnemonic.startsWith("STP")
                || mnemonic.startsWith("PUSH") || mnemonic.startsWith("POP")
                || mnemonic.startsWith("LDM") || mnemonic.startsWith("STM")) {
            return palette.load;
        }
        return palette.normal;
    }

    // ---- Xrefs bottom sheet ----

    private List<XrefItem> collectXrefs() {
        List<XrefItem> out = new ArrayList<>();
        for (Arm64Instruction inst : instructions) {
            long target = ArmFunctionDisassembler.branchTarget(inst);
            if (target <= 0) continue;
            long normalized = Elf32DisasmSupport.normalizeSymbolAddress(target, isArm64);
            boolean call = inst.mnemonic != null
                    && (inst.mnemonic.equalsIgnoreCase("BL")
                    || inst.mnemonic.equalsIgnoreCase("BLX"));
            out.add(new XrefItem(inst.address, normalized, call ? XREF_CALL : XREF_JUMP));
        }
        return out;
    }

    private void showXrefsSheet() {
        if (currentFunction == null) return;
        List<XrefItem> allXrefs = collectXrefs();

        BottomSheetDialog sheet = BaseDialog.bottomSheet(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(16), dp(16), dp(16));

        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);
        int onSurface = resolveColor(com.google.android.material.R.attr.colorOnSurface);
        int primary = resolveColor(com.google.android.material.R.attr.colorPrimary);

        TextView sheetTitle = new TextView(this);
        sheetTitle.setText(getDisplayName());
        sheetTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        sheetTitle.setTypeface(null, Typeface.BOLD);
        sheetTitle.setTextColor(onSurface);
        AppFont.applyTo(sheetTitle);
        container.addView(sheetTitle);

        TextView sheetSub = new TextView(this);
        sheetSub.setText(getString(R.string.so_editor_xrefs_title) + " · VA "
                + formatHex(functionVa));
        sheetSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sheetSub.setTextColor(onSurfaceVariant);
        AppFont.applyTo(sheetSub);
        container.addView(sheetSub);

        LinearLayout filterTabs = new LinearLayout(this);
        filterTabs.setOrientation(LinearLayout.HORIZONTAL);
        filterTabs.setPadding(0, dp(10), 0, dp(10));

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        TextView count = new TextView(this);
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        count.setTextColor(onSurfaceVariant);
        count.setPadding(0, dp(8), 0, 0);
        AppFont.applyTo(count);

        int[] selectedKind = {-1};
        Runnable refresh = () -> {
            list.removeAllViews();
            List<XrefItem> filtered = new ArrayList<>();
            for (XrefItem x : allXrefs) {
                if (selectedKind[0] < 0 || x.kind == selectedKind[0]) filtered.add(x);
            }
            if (filtered.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText(getString(R.string.so_editor_no_xrefs));
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                empty.setTextColor(onSurfaceVariant);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(0, dp(24), 0, dp(24));
                AppFont.applyTo(empty);
                list.addView(empty);
            } else {
                for (XrefItem x : filtered) {
                    TextView row = new TextView(this);
                    StringBuilder label = new StringBuilder();
                    label.append("VA ").append(formatHex(x.from))
                            .append(" → VA ").append(formatHex(x.to))
                            .append(" · ").append(xrefKindLabel(x.kind));
                    Arm64Function target = functionByVa.get(x.to);
                    if (target != null) {
                        label.append(" · ").append(target.getDisplayName());
                    }
                    row.setText(label.toString());
                    row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    row.setTextColor(onSurface);
                    row.setMinHeight(dp(48));
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(4), dp(4), dp(4), dp(4));
                    AppFont.applyTo(row);
                    row.setClickable(true);
                    row.setFocusable(true);
                    row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
                    row.setOnClickListener(v -> {
                        sheet.dismiss();
                        navigateToAddress(x.to);
                    });
                    list.addView(row);
                }
            }
            count.setText(getString(R.string.so_editor_xrefs_found, filtered.size()));
        };

        String[] tabs = {
                getString(R.string.so_editor_xrefs_tab_all),
                getString(R.string.so_editor_xrefs_tab_call),
                getString(R.string.so_editor_xrefs_tab_jump),
                getString(R.string.so_editor_xrefs_tab_data)
        };
        int[] kinds = {-1, XREF_CALL, XREF_JUMP, XREF_DATA};
        for (int ti = 0; ti < tabs.length; ti++) {
            final int tabIndex = ti;
            final int kind = kinds[ti];
            TextView t = new TextView(this);
            t.setText(tabs[ti]);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            t.setTypeface(null, ti == 0 ? Typeface.BOLD : Typeface.NORMAL);
            t.setTextColor(ti == 0 ? primary : onSurfaceVariant);
            t.setMinHeight(dp(48));
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(dp(10), 0, dp(10), 0);
            AppFont.applyTo(t);
            t.setClickable(true);
            t.setFocusable(true);
            t.setOnClickListener(v -> {
                selectedKind[0] = kind;
                for (int j = 0; j < filterTabs.getChildCount(); j++) {
                    TextView tabView = (TextView) filterTabs.getChildAt(j);
                    boolean active = j == tabIndex;
                    tabView.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
                    tabView.setTextColor(active ? primary : onSurfaceVariant);
                }
                refresh.run();
            });
            filterTabs.addView(t);
        }
        container.addView(filterTabs);
        container.addView(list);
        container.addView(count);
        refresh.run();

        sheet.setContentView(container);
        sheet.show();
    }

    private String xrefKindLabel(int kind) {
        if (kind == XREF_CALL) return getString(R.string.so_editor_xrefs_tab_call)
                .toLowerCase(Locale.ROOT);
        if (kind == XREF_JUMP) return getString(R.string.so_editor_xrefs_tab_jump)
                .toLowerCase(Locale.ROOT);
        return getString(R.string.so_editor_xrefs_tab_data).toLowerCase(Locale.ROOT);
    }

    private void copyToClipboard(String text, String label) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            MpFeedback.show(this, getString(R.string.so_editor_copied, label), null);
        }
    }

    // ---- Edit instructions dialog ----

    private void showEditInstructionsDialog() {
        Arm64Instruction target = null;
        if (selectedInstructionVa > 0) {
            int idx = findInstructionIndex(selectedInstructionVa);
            if (idx >= 0) target = instructions.get(idx);
        }
        if (target == null && !instructions.isEmpty()) {
            target = instructions.get(0);
        }
        showEditInstructionsDialog(target);
    }

    private void showEditInstructionsDialog(Arm64Instruction targetInst) {
        long targetVa = targetInst != null ? targetInst.address
                : (selectedInstructionVa > 0 ? selectedInstructionVa : functionVa);
        long baseOff = currentFunction != null ? currentFunction.fileOffset : functionOffset;
        long baseVa = currentFunction != null ? currentFunction.vaddr : functionVa;
        long targetOff = (baseOff >= 0 && targetVa >= baseVa) ? (baseOff + (targetVa - baseVa)) : baseOff;
        final boolean arm64Mode = isArm64;
        final boolean thumbEdit = !isArm64 && currentFunction != null && currentFunction.isThumb;
        final int maxBytes = arm64Mode ? 4 : (targetInst != null && targetInst.rawBytes != null
                && targetInst.rawBytes.length > 0 ? targetInst.rawBytes.length
                : (thumbEdit ? 2 : 4));
        String initialAsm;
        if (arm64Mode) {
            initialAsm = targetInst != null && targetInst.fullAsm != null
                    && !targetInst.fullAsm.isEmpty()
                    ? formatDartStyleAsm(targetInst.fullAsm, functionIsDart)
                    : "nop";
        } else {
            initialAsm = formatDataFallbackInitial(targetInst, maxBytes);
        }
        final long editVa = targetVa;
        final long editOff = targetOff;

        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(getString(R.string.so_editor_dialog_edit_title));
        String offsetText = editOff < 0 ? "n/a" : formatHex(editOff);
        b.setMessage(getString(R.string.so_editor_dialog_edit_subtitle) + "\n"
                + String.format(Locale.US, "VA %s · OFF %s", formatHex(editVa), offsetText));

        Context dialogContext = b.getContext();
        LinearLayout body = new LinearLayout(dialogContext);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(6), dp(18), dp(4));

        TextInputLayout field = MpFields.outlinedText(dialogContext,
                getString(R.string.so_editor_dialog_edit_field), null, false);
        TextInputEditText input = (TextInputEditText) field.getEditText();
        if (input != null) {
            input.setTypeface(Typeface.MONOSPACE);
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            input.setText(initialAsm);
            input.setSelection(initialAsm.length());
        }
        body.addView(field);

        final int normalHelpColor = resolveColor(
                com.google.android.material.R.attr.colorOnSurfaceVariant);
        final int errorColor = resolveColor(com.google.android.material.R.attr.colorError);
        final int okColor = resolveColor(com.google.android.material.R.attr.colorPrimary);

        // Plain-language semantic description, or a validation error.
        TextView helperTv = new TextView(dialogContext);
        helperTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        helperTv.setTextColor(normalHelpColor);
        helperTv.setPadding(dp(2), dp(8), dp(2), dp(8));
        AppFont.applyTo(helperTv);
        body.addView(helperTv);

        // Checkbox "Fill remaining bytes with NOPs" + byte budget indicator on right.
        LinearLayout optsRow = new LinearLayout(dialogContext);
        optsRow.setOrientation(LinearLayout.HORIZONTAL);
        optsRow.setGravity(Gravity.CENTER_VERTICAL);

        MaterialCheckBox nopFill = MpFields.checkBox(dialogContext,
                getString(R.string.so_editor_edit_fill_nops), true, null);
        nopFill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        nopFill.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView budgetTv = new TextView(dialogContext);
        budgetTv.setText(maxBytes + "/" + maxBytes + " B");
        budgetTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        budgetTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        budgetTv.setTextColor(okColor);
        optsRow.addView(nopFill);
        optsRow.addView(budgetTv);
        body.addView(optsRow);

        b.setView(body);

        final AlertDialog[] dialogRef = new AlertDialog[1];
        final boolean[] valid = new boolean[]{false};
        final Runnable updateState = () -> {
            String txt = input == null || input.getText() == null
                    ? "" : input.getText().toString().trim();
            byte[] assembled = null;
            String err = null;
            if (txt.isEmpty()) {
                err = getString(R.string.so_editor_edit_empty);
            } else {
                try {
                    assembled = assembleEditBytes(txt, editVa, maxBytes,
                            nopFill.isChecked(), arm64Mode, thumbEdit);
                } catch (Arm64Assembler.AssemblyException e) {
                    err = e.getMessage();
                }
            }
            boolean fits = assembled != null;
            if (fits) {
                budgetTv.setText(assembled.length + "/" + maxBytes + " B");
                budgetTv.setTextColor(okColor);
                String help = arm64Mode ? describeInstructionSemantics(txt)
                        : getString(R.string.so_editor_edit_data_only);
                helperTv.setText(help);
                helperTv.setTextColor(normalHelpColor);
            } else {
                budgetTv.setText("?/" + maxBytes + " B");
                budgetTv.setTextColor(errorColor);
                helperTv.setText(err == null ? "" : err);
                helperTv.setTextColor(errorColor);
            }
            valid[0] = fits;
            AlertDialog dlg = dialogRef[0];
            if (dlg != null) {
                Button okBtn = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
                if (okBtn != null) okBtn.setEnabled(fits);
            }
        };

        b.setPositiveButton(getString(R.string.so_editor_dialog_edit_ok), (d, w) -> {
            if (!valid[0]) return;
            if (editOff < 0 || soPath == null) {
                MpFeedback.show(this, getString(R.string.so_editor_edit_no_offset), bottomBar);
                return;
            }
            String instText = input == null || input.getText() == null
                    ? "" : input.getText().toString().trim();
            try {
                byte[] bytes = assembleEditBytes(instText, editVa, maxBytes,
                        nopFill.isChecked(), arm64Mode, thumbEdit);
                queueInstructionPatch(editOff, bytes, instText);
                d.dismiss();
            } catch (Exception e) {
                MpFeedback.show(this, Exceptions.briefMessage(e), bottomBar);
            }
        });
        b.setNegativeButton(getString(R.string.so_editor_dialog_edit_cancel),
                (d, w) -> d.dismiss());

        AlertDialog dialog = b.create();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
        dialog.show();
        dialogRef[0] = dialog;
        updateState.run();

        nopFill.setOnCheckedChangeListener((buttonView, isChecked) -> updateState.run());
        if (input != null) {
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    updateState.run();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
    }

    private static String formatDataFallbackInitial(Arm64Instruction inst, int maxBytes) {
        if (inst != null && inst.rawBytes != null && inst.rawBytes.length > 0) {
            byte[] raw = inst.rawBytes;
            if (raw.length == 2) {
                int value = (raw[0] & 0xFF) | ((raw[1] & 0xFF) << 8);
                return String.format(Locale.US, ".hword 0x%04X", value);
            }
            if (raw.length == 4) {
                int value = (raw[0] & 0xFF) | ((raw[1] & 0xFF) << 8)
                        | ((raw[2] & 0xFF) << 16) | ((raw[3] & 0xFF) << 24);
                return String.format(Locale.US, ".word 0x%08X", value);
            }
            return ElfPatchQueue.toHex(raw);
        }
        return maxBytes == 2 ? ".hword 0x0000" : ".word 0x00000000";
    }

    /**
     * Assembles ARM64 instructions, or parses .word/.inst/raw hex bytes for
     * ARM32 and Thumb. NOP fill uses the correct instruction size for each
     * architecture.
     */
    private static byte[] assembleEditBytes(String text, long pc, int maxBytes, boolean nopFill,
                                            boolean arm64, boolean thumb)
            throws Arm64Assembler.AssemblyException {
        if (arm64) {
            return Arm64Assembler.assemble(pc, text, maxBytes, nopFill);
        }
        byte[] raw = Arm64Assembler.assembleData(text, maxBytes, false);
        if (!nopFill || raw.length == maxBytes) return raw;
        if (raw.length > maxBytes) {
            throw new Arm64Assembler.AssemblyException("Bytes do not fit in " + maxBytes + " bytes");
        }
        int unit = thumb ? 2 : 4;
        if (raw.length % unit != 0 || maxBytes % unit != 0) {
            throw new Arm64Assembler.AssemblyException(
                    "NOP fill needs a multiple of " + unit + " bytes");
        }
        byte[] padded = Arrays.copyOf(raw, maxBytes);
        for (int off = raw.length; off < maxBytes; off += unit) {
            if (thumb) {
                // Thumb NOP is 0xBF00 (little-endian bytes 00 BF).
                padded[off] = 0x00;
                padded[off + 1] = (byte) 0xBF;
            } else {
                // ARM32 NOP hint is 0xE320F000 (little-endian bytes 00 F0 20 E3).
                padded[off] = 0x00;
                padded[off + 1] = (byte) 0xF0;
                padded[off + 2] = 0x20;
                padded[off + 3] = (byte) 0xE3;
            }
        }
        return padded;
    }

    private void queueInstructionPatch(long offset, byte[] replacement, String instText)
            throws IOException {
        if (soPath == null) throw new IOException("Source file is missing");
        File source = new File(soPath);
        if (!source.isFile()) throw new IOException("Source file is missing");
        byte[] current = new byte[replacement.length];
        try (RandomAccessFile raf = new RandomAccessFile(source, "r")) {
            if (offset < 0 || offset > raf.length() - replacement.length) {
                throw new IOException("Patch exceeds end of file");
            }
            raf.seek(offset);
            raf.readFully(current);
        }
        long start = offset;
        long end = offset + replacement.length;
        List<ElfPatch> overlapping = new ArrayList<>();
        for (ElfPatch existing : patchQueue.all()) {
            if (existing.offset < end && start < existing.endOffset()) {
                overlapping.add(existing);
            }
        }
        if (Arrays.equals(current, replacement)) {
            for (ElfPatch existing : overlapping) {
                patchQueue.remove(existing.id);
                recordPatchRemove(existing);
            }
            updateSaveButtonState();
            updateOverlaySaveButton();
            if (changesListContainer != null) renderChangesList();
            MpFeedback.show(this, getString(R.string.so_editor_patch_no_change), bottomBar);
            return;
        }
        for (ElfPatch existing : overlapping) {
            patchQueue.remove(existing.id);
            recordPatchRemove(existing);
        }
        String oneLine = instText.replace('\n', ' ').replace('\r', ' ').trim();
        if (oneLine.length() > 64) oneLine = oneLine.substring(0, 61) + "...";
        String label = String.format(Locale.US, "0x%X · %s", offset, oneLine);
        ElfPatch added = patchQueue.add(source, offset, replacement, label);
        recordPatchAdd(added);
        updateSaveButtonState();
        updateOverlaySaveButton();
        if (changesListContainer != null) renderChangesList();
        MpFeedback.show(this, getString(R.string.so_editor_patch_added, oneLine), bottomBar);
    }

    // ---- Pending patch queue actions ----

    private void recordPatchAdd(ElfPatch patch) {
        if (patch == null) return;
        patchUndoStack.push(new PatchUndoOp(PatchUndoOp.OP_ADD, patch, false, patch.enabled));
        patchRedoStack.clear();
    }

    private void recordPatchRemove(ElfPatch patch) {
        if (patch == null) return;
        patchUndoStack.push(new PatchUndoOp(PatchUndoOp.OP_REMOVE, patch,
                patch.enabled, false));
        patchRedoStack.clear();
    }

    private void recordPatchToggle(ElfPatch patch, boolean oldEnabled, boolean newEnabled) {
        if (patch == null) return;
        patchUndoStack.push(new PatchUndoOp(PatchUndoOp.OP_TOGGLE, patch,
                oldEnabled, newEnabled));
        patchRedoStack.clear();
    }

    private void undoLastPatchChange() {
        if (patchUndoStack.isEmpty() || soPath == null) return;
        PatchUndoOp op = patchUndoStack.pop();
        try {
            if (op.kind == PatchUndoOp.OP_ADD) {
                patchQueue.remove(op.patch.id);
            } else if (op.kind == PatchUndoOp.OP_REMOVE) {
                ElfPatch restored = patchQueue.add(new File(soPath), op.patch.offset,
                        op.patch.replacement, op.patch.label);
                patchQueue.setEnabled(restored.id, op.oldEnabled);
                op = new PatchUndoOp(op.kind, restored, op.oldEnabled, op.newEnabled);
            } else if (op.kind == PatchUndoOp.OP_TOGGLE) {
                patchQueue.setEnabled(op.patch.id, op.oldEnabled);
            }
            patchRedoStack.push(op);
            updateSaveButtonState();
            updateOverlaySaveButton();
            renderChangesList();
            MpFeedback.show(this, getString(R.string.so_editor_undo_done), bottomBar);
        } catch (Exception e) {
            MpFeedback.show(this, getString(R.string.so_editor_undo_failed,
                    Exceptions.briefMessage(e)), bottomBar);
        }
    }

    private void redoLastPatchChange() {
        if (patchRedoStack.isEmpty() || soPath == null) return;
        PatchUndoOp op = patchRedoStack.pop();
        try {
            if (op.kind == PatchUndoOp.OP_ADD) {
                ElfPatch readded = patchQueue.add(new File(soPath), op.patch.offset,
                        op.patch.replacement, op.patch.label);
                patchQueue.setEnabled(readded.id, op.newEnabled);
                op = new PatchUndoOp(op.kind, readded, op.oldEnabled, op.newEnabled);
            } else if (op.kind == PatchUndoOp.OP_REMOVE) {
                patchQueue.remove(op.patch.id);
            } else if (op.kind == PatchUndoOp.OP_TOGGLE) {
                patchQueue.setEnabled(op.patch.id, op.newEnabled);
            }
            patchUndoStack.push(op);
            updateSaveButtonState();
            updateOverlaySaveButton();
            renderChangesList();
            MpFeedback.show(this, getString(R.string.so_editor_redo_done), bottomBar);
        } catch (Exception e) {
            MpFeedback.show(this, getString(R.string.so_editor_redo_failed,
                    Exceptions.briefMessage(e)), bottomBar);
        }
    }

    private void updateSaveButtonState() {
        if (saveBtn == null) return;
        boolean enabled = !savingPatches && patchQueue.hasEnabledPatches();
        saveBtn.setEnabled(enabled);
        saveBtn.setAlpha(enabled ? 1f : 0.6f);
        int tint = enabled
                ? resolveColor(com.google.android.material.R.attr.colorPrimary)
                : resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);
        DrawableCompat.setTint(saveBtn.getDrawable(), tint);
    }

    private void updateOverlaySaveButton() {
        if (overlaySaveBtn == null) return;
        boolean enabled = !savingPatches && patchQueue.hasEnabledPatches();
        overlaySaveBtn.setEnabled(enabled);
        overlaySaveBtn.setAlpha(enabled ? 1f : 0.6f);
        int tint = enabled
                ? resolveColor(com.google.android.material.R.attr.colorPrimary)
                : resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);
        DrawableCompat.setTint(overlaySaveBtn.getDrawable(), tint);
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
        int bg = resolveColor(com.google.android.material.R.attr.colorSurface);
        int onSurface = resolveColor(com.google.android.material.R.attr.colorOnSurface);
        int onSurfaceVariant = resolveColor(
                com.google.android.material.R.attr.colorOnSurfaceVariant);

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(bg);
        screen.setClickable(true);
        screen.setFocusable(true);
        screen.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(bg);
        bar.setPadding(dp(4), dp(6), dp(4), dp(6));
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_back);
        back.setContentDescription(getString(R.string.so_editor_toolbar_back));
        back.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        DrawableCompat.setTint(back.getDrawable(), onSurface);
        back.setOnClickListener(v -> closeOverlayScreen());

        LinearLayout titleBlock = new LinearLayout(this);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        titleBlock.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleBlock.setPadding(dp(4), 0, dp(4), 0);

        TextView titleTv = new TextView(this);
        titleTv.setText(sectionTitle);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        titleTv.setTypeface(null, Typeface.BOLD);
        titleTv.setTextColor(onSurface);
        titleTv.setSingleLine(true);
        AppFont.applyTo(titleTv);

        TextView subTv = new TextView(this);
        subTv.setText(soPath != null ? new File(soPath).getName() : "");
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subTv.setTextColor(onSurfaceVariant);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        AppFont.applyTo(subTv);

        titleBlock.addView(titleTv);
        titleBlock.addView(subTv);

        overlaySaveBtn = new ImageButton(this);
        overlaySaveBtn.setImageResource(R.drawable.save_24px);
        overlaySaveBtn.setContentDescription(getString(R.string.so_editor_save));
        overlaySaveBtn.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        overlaySaveBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        overlaySaveBtn.setOnClickListener(v -> confirmApplyPatches());
        updateOverlaySaveButton();

        ImageButton overflow = new ImageButton(this);
        overflow.setImageResource(R.drawable.baseline_more_vert_24);
        overflow.setContentDescription(getString(R.string.so_editor_toolbar_more));
        overflow.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        overflow.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        DrawableCompat.setTint(overflow.getDrawable(), onSurface);
        overflow.setOnClickListener(v -> {
            if (useChangesMenu) showChangesOverflowMenu(v);
            else showDetailOverflowMenu(v);
        });

        bar.addView(back);
        bar.addView(titleBlock);
        bar.addView(overlaySaveBtn);
        bar.addView(overflow);
        screen.addView(bar);

        View topDiv = new View(this);
        topDiv.setBackgroundColor(resolveColor(
                com.google.android.material.R.attr.colorOutlineVariant));
        topDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        screen.addView(topDiv);

        ViewGroup contentRoot = findViewById(android.R.id.content);
        if (contentRoot != null) contentRoot.addView(screen);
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
        int primary = resolveColor(com.google.android.material.R.attr.colorPrimary);
        int onSurfaceVariant = resolveColor(
                com.google.android.material.R.attr.colorOnSurfaceVariant);

        LinearLayout screen = createOverlayScaffold(
                getString(R.string.so_editor_action_changes), true);

        TextView header = new TextView(this);
        header.setText(R.string.so_editor_action_changes);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        header.setTypeface(null, Typeface.BOLD);
        header.setTextColor(primary);
        header.setPadding(dp(16), dp(12), dp(16), dp(6));
        AppFont.applyTo(header);
        screen.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        changesListContainer = new LinearLayout(this);
        changesListContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(changesListContainer);
        screen.addView(scroll);

        changesEmptyView = new TextView(this);
        changesEmptyView.setText(R.string.so_editor_patch_empty);
        changesEmptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        changesEmptyView.setTextColor(onSurfaceVariant);
        changesEmptyView.setGravity(Gravity.CENTER);
        changesEmptyView.setPadding(dp(16), dp(64), dp(16), dp(64));
        AppFont.applyTo(changesEmptyView);
        changesListContainer.addView(changesEmptyView);

        renderChangesList();
    }

    private void renderChangesList() {
        if (changesListContainer == null) return;
        changesListContainer.removeAllViews();
        int onSurface = resolveColor(com.google.android.material.R.attr.colorOnSurface);
        int onSurfaceVariant = resolveColor(
                com.google.android.material.R.attr.colorOnSurfaceVariant);

        List<ElfPatch> patches = patchQueue.all();
        if (patches.isEmpty()) {
            if (changesEmptyView != null) {
                changesEmptyView.setText(R.string.so_editor_patch_empty);
                changesListContainer.addView(changesEmptyView);
            }
            return;
        }
        for (ElfPatch patch : patches) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));

            MaterialCheckBox cb = MpFields.checkBox(this, null, patch.enabled,
                    isChecked -> {
                        boolean prev = patch.enabled;
                        if (prev != isChecked) {
                            patchQueue.setEnabled(patch.id, isChecked);
                            recordPatchToggle(patch, prev, isChecked);
                            updateSaveButtonState();
                            updateOverlaySaveButton();
                        }
                    });
            cb.setContentDescription(patch.label);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            col.setPadding(dp(6), 0, dp(6), 0);

            TextView tvTitle = new TextView(this);
            tvTitle.setText(getString(R.string.so_editor_edited_message,
                    patch.label != null && !patch.label.isEmpty() ? patch.label : "Patch"));
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tvTitle.setTextColor(onSurface);
            AppFont.applyTo(tvTitle);

            TextView tvSub = new TextView(this);
            tvSub.setText(String.format(Locale.US, "OFF %08X · %s",
                    patch.offset & 0xFFFFFFFFL, ElfPatchQueue.toHex(patch.replacement)));
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tvSub.setTypeface(Typeface.MONOSPACE);
            tvSub.setTextColor(onSurfaceVariant);
            tvSub.setSingleLine(true);
            tvSub.setEllipsize(TextUtils.TruncateAt.END);
            AppFont.applyTo(tvSub);

            col.addView(tvTitle);
            col.addView(tvSub);

            ImageButton del = new ImageButton(this);
            del.setImageResource(R.drawable.ic_close);
            del.setContentDescription(getString(R.string.so_editor_patch_delete));
            del.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
            del.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
            DrawableCompat.setTint(del.getDrawable(), onSurfaceVariant);
            del.setOnClickListener(v -> {
                patchQueue.remove(patch.id);
                recordPatchRemove(patch);
                updateSaveButtonState();
                updateOverlaySaveButton();
                renderChangesList();
            });

            row.addView(cb);
            row.addView(col);
            row.addView(del);
            changesListContainer.addView(row);
        }
    }

    // ---- Save pending patches ----

    private void confirmApplyPatches() {
        if (savingPatches) return;
        if (!patchQueue.hasEnabledPatches()) {
            MpFeedback.show(this, getString(R.string.so_editor_patch_none), bottomBar);
            return;
        }
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(R.string.so_editor_patch_confirm_title);
        b.setMessage(getString(R.string.so_editor_patch_confirm_message,
                patchQueue.enabled().size(), soPath == null ? "" : soPath));
        b.setNegativeButton(R.string.cancel, (d, w) -> d.dismiss());
        b.setPositiveButton(R.string.so_editor_patch_apply, (d, w) -> applyPatches());
        AlertDialog dialog = b.create();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
        dialog.show();
    }

    private void applyPatches() {
        if (savingPatches || soPath == null) return;
        savingPatches = true;
        updateSaveButtonState();
        updateOverlaySaveButton();
        final File target = new File(soPath);
        final String rootOriginal = originalPath;
        final List<ElfPatch> patches = new ArrayList<>(patchQueue.enabled());
        final Context appContext = getApplicationContext();
        MpFeedback.show(this, getString(R.string.saving), bottomBar);
        AppExecutors.io().execute(() -> {
            String backupPath = null;
            String error = null;
            try {
                boolean rootDifferent = rootOriginal != null
                        && !rootOriginal.equals(target.getAbsolutePath());
                if (rootDifferent && UiPrefs.genBackup(appContext)
                        && PrivilegeManager.Files.fileOpsOn(appContext)
                        && PrivilegeManager.Files.exists(appContext, rootOriginal)
                        && !PrivilegeManager.Files.exists(appContext, rootOriginal + ".bak")) {
                    PrivilegeManager.Files.copyFile(appContext, rootOriginal,
                            rootOriginal + ".bak", true);
                    PrivilegeManager.Files.preserveTime(appContext, rootOriginal,
                            rootOriginal + ".bak");
                }
                File backupDir = target.getParentFile();
                if (backupDir == null) throw new IOException("Target directory is not available");
                boolean localSaved = false;
                try {
                    ElfSavePipeline.Result result =
                            ElfSavePipeline.saveWithBackup(target, patches, backupDir);
                    localSaved = true;
                    if (result.backup != null) backupPath = result.backup.getAbsolutePath();
                } catch (IOException localError) {
                    if (!rootDifferent) throw localError;
                }
                if (rootDifferent) {
                    File writeBackSource = target;
                    if (!localSaved) {
                        File cacheDir = new File(appContext.getCacheDir(), "so-editor");
                        if (!cacheDir.isDirectory() && !cacheDir.mkdirs()) {
                            throw new IOException("Cache directory is not available");
                        }
                        writeBackSource = ElfSavePipeline.buildPatchedCopy(
                                target, patches, cacheDir);
                    }
                    try {
                        verifyPatchesOnDisk(writeBackSource, patches);
                        PrivilegeManager.Staging.writeBack(appContext, writeBackSource,
                                rootOriginal);
                    } finally {
                        if (!localSaved && writeBackSource != null) {
                            //noinspection ResultOfMethodCallIgnored
                            writeBackSource.delete();
                        }
                    }
                    if (backupPath == null) backupPath = rootOriginal + ".bak";
                }
                if (localSaved) verifyPatchesOnDisk(target, patches);
                if (rootDifferent) {
                    File written = new File(rootOriginal);
                    if (written.isFile() && written.canRead()) {
                        verifyPatchesOnDisk(written, patches);
                    }
                }
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }
            final String resultError = error;
            final String resultBackup = backupPath;
            AppExecutors.runOnUiIfAlive(this, () -> {
                savingPatches = false;
                if (resultError != null) {
                    updateSaveButtonState();
                    updateOverlaySaveButton();
                    MpFeedback.show(this,
                            getString(R.string.so_editor_save_failed, resultError), bottomBar);
                } else {
                    patchQueue.clear();
                    patchUndoStack.clear();
                    patchRedoStack.clear();
                    decompileCache.clear();
                    updateSaveButtonState();
                    updateOverlaySaveButton();
                    closeOverlayScreen();
                    MpFeedback.show(this, getString(R.string.so_editor_saved_with_backup,
                            resultBackup == null ? "-" : resultBackup), bottomBar);
                    if (currentFunction != null) {
                        loadFunctionCode(currentFunction);
                    } else {
                        startAnalysis();
                    }
                }
            });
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

    private static String describeInstructionSemantics(String asm) {
        if (asm == null || asm.trim().isEmpty()) return "Enter an ARM64 instruction.";
        String low = asm.trim().toLowerCase(Locale.ROOT);
        int sp = low.indexOf(' ');
        String op = sp > 0 ? low.substring(0, sp) : low;
        switch (op) {
            case "stp": return "Stores a pair of registers to memory" + (low.contains("]!") ? " with pre-indexed writeback." : ".");
            case "ldp": return "Loads a pair of registers from memory" + (low.contains("],") ? " with post-indexed writeback." : ".");
            case "str": case "stur": return "Stores a register value to memory.";
            case "ldr": case "ldur": return "Loads a value from memory into a register.";
            case "mov": case "movz": case "movk": return "Moves or sets a value in the destination register.";
            case "add": return "Adds two operands and stores the result.";
            case "sub": return "Subtracts the second operand from the first.";
            case "cmp": return "Compares two values and updates condition flags.";
            case "bl": return "Calls a subroutine and saves the return address in LR.";
            case "b": return "Unconditionally branches to the target address.";
            case "ret": return "Returns from the current function via LR.";
            case "nop": return "No operation (padding / neutralizes an instruction).";
            case "brk": return "Triggers a breakpoint / runtime trap stub.";
            default:
                if (op.startsWith("b.")) return "Conditionally branches to the target address based on flags.";
                return "ARM64 instruction: " + op.toUpperCase(Locale.ROOT);
        }
    }

    // ---- Helpers ----

    private String formatHex(long v) {
        return String.format(Locale.US, "%08X", v);
    }

    private int resolveColor(int attr) {
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0xFFFFFF) | (alpha << 24);
    }

    private int dp(int d) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, d, getResources().getDisplayMetrics()));
    }
}
