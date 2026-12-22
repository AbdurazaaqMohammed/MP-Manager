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
import android.widget.ImageButton;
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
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
import io.github.abdurazaaqmohammed.re.elf.JniEnvTable;
import io.github.abdurazaaqmohammed.re.dart.DartFunctionInfo;
import io.github.abdurazaaqmohammed.re.pseudocode.DecompilerEngine;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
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
                List<Arm64Function> discovered = ArmFunctionDiscovery.discover(raf, elf);
                if (discovered != null) found.addAll(discovered);
                for (Arm64Function f : found) foundByVa.put(f.vaddr, f);

                long normalized = Elf32DisasmSupport.normalizeSymbolAddress(requestedVa, arm64);
                selected = foundByVa.get(normalized);
                if (selected == null) selected = buildFallbackFunction(normalized, arm64);
                if (selected == null && !found.isEmpty()) {
                    selected = ArmFunctionDiscovery.findForAddress(found, normalized);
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
        codeView.setText(highlightCode(res.code));
        codeView.setTextIsSelectable(true);
        codeView.setTypeface(android.graphics.Typeface.MONOSPACE);
        codeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        codeView.setTextColor(onSurface);
        codeView.setLineSpacing(dp(2), 1.1f);
        codeView.setPadding(dp(8), dp(8), dp(8), dp(24));
        contentContainer.addView(codeView);
    }

    private static CharSequence highlightCode(String code) {
        SpannableStringBuilder ssb = new SpannableStringBuilder(code);
        int colorComment = 0xFF7C8B99;
        int colorKeyword = 0xFF66B2FF;
        int colorAbi = 0xFF4DD0E1;
        int colorNumber = 0xFFFFB74D;
        int colorString = 0xFF81C784;
        int colorLabel = 0xFFCE93D8;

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
        TextView hint = new TextView(this);
        hint.setText(getDisplayName() + " · VA " + formatHex(functionVa)
                + " · " + functionSize + " B");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setTextColor(onSurfaceVariant);
        hint.setPadding(0, 0, 0, dp(8));
        AppFont.applyTo(hint);
        contentContainer.addView(hint);

        if (currentFunction == null || functionSize <= 0 || functionOffset < 0) {
            renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        try (RandomAccessFile raf = new RandomAccessFile(new File(soPath), "r")) {
            long offset = currentFunction.fileOffset;
            int bytes = (int) Math.min(functionSize, MAX_HEX_BYTES);
            raf.seek(offset);
            byte[] buf = new byte[bytes];
            int read = raf.read(buf);
            if (read <= 0) {
                renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
                return;
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < read; i++) {
                if (i > 0 && i % 8 == 0) sb.append('\n');
                sb.append(String.format(Locale.US, "%02X ", buf[i] & 0xFF));
            }
            TextView hex = new TextView(this);
            hex.setText(sb.toString());
            hex.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            hex.setTypeface(Typeface.MONOSPACE);
            hex.setTextColor(onSurface);
            AppFont.applyTo(hex);
            contentContainer.addView(hex);
        } catch (Exception e) {
            renderPlaceholderTab(Exceptions.briefMessage(e), onSurfaceVariant);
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

    private void addFunctionHeaderDivider(LinearLayout parent, int onSurface, int onSurfaceVariant) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF1B2430);
        bar.setPadding(dp(10), dp(6), dp(10), dp(6));

        TextView left = new TextView(this);
        String title = getDisplayName();
        if (functionLibrary != null && !functionLibrary.isEmpty()) {
            title += " · " + functionLibrary;
        }
        left.setText(title);
        left.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        left.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        left.setTextColor(0xFF4DD0E1);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(left);

        TextView right = new TextView(this);
        right.setText(functionSize + " B");
        right.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        right.setTypeface(Typeface.MONOSPACE);
        right.setTextColor(0xFF9FB0C0);
        bar.addView(right);

        parent.addView(bar);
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
        addFunctionHeaderDivider(insnList, onSurface, onSurfaceVariant);
        contentContainer.addView(insnList);
        appendInstructionRows(insnList, 0, visibleInstructionCount, palette);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(0, dp(8), 0, dp(8));
        contentContainer.addView(footer);
        addDisassemblyFooter(footer, insnList, palette);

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
        asm.setText(highlightAsmSyntax(line + annotation));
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
            chevron.setTextColor(0xFF4DD0E1);
            chevron.setPadding(dp(8), 0, dp(4), 0);
            chevron.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(chevron);
        }
        if (selectedInstructionVa > 0 && inst.address == selectedInstructionVa) {
            row.setBackgroundColor(0xFF1E3A5F);
        }

        row.setContentDescription(formatHex(inst.address) + ", " + line);
        if (branchTarget > 0) {
            row.setMinimumHeight(dp(48));
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
            row.setOnClickListener(v -> navigateToAddress(branchTarget));
        }
        row.setOnLongClickListener(v -> {
            copyToClipboard(formatHex(inst.address) + ": " + line
                    + " [" + inst.getHexBytes() + "]",
                    getString(R.string.so_editor_instruction_label));
            return true;
        });
        return row;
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

    private SpannableStringBuilder highlightAsmSyntax(String text) {
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        if (text == null || text.isEmpty()) return sb;
        int colorOpcode = 0xFF4DD0E1;    // cyan / light blue
        int colorReg = 0xFFE6EDF3;       // light grey / white
        int colorHex = 0xFFCE93D8;       // purple / lavender
        int colorAnnot = 0xFF81C784;     // green
        int colorComment = 0xFF7C8B99;   // muted grey

        // Opcode (first token)
        int endOp = text.indexOf(' ');
        if (endOp <= 0) endOp = text.length();
        sb.setSpan(new ForegroundColorSpan(colorOpcode), 0, endOp, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, endOp, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

        // Registers
        applySpan(sb, Pattern.compile("\\b([xwXW]\\d{1,2}|wzr|xzr|sp|SP|xPP|xFP|xLR|xSP|xTHR|r\\d{1,2}|lr|pc|fp)\\b"), colorReg);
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
        count.setText(getString(R.string.so_editor_basic_blocks_count, currentCfg.nodes.size()));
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

        for (int i = 0; i < currentCfg.nodes.size(); i++) {
            CfgGraph.Node node = currentCfg.nodes.get(i);
            CfgGraph.Node next = i + 1 < currentCfg.nodes.size()
                    ? currentCfg.nodes.get(i + 1) : null;
            contentContainer.addView(makeBlockCard(node, next, onSurface, onSurfaceVariant));
        }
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

            String mnemonic = instMnemonic(insn.text);
            TextView text = new TextView(this);
            text.setText(highlightMnemonic(insn.text, mnemonic,
                    mnemonicColorForText(mnemonic, insn.text, palette)));
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            text.setTypeface(Typeface.MONOSPACE);
            text.setTextColor(palette.normal);
            text.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            AppFont.applyTo(text);

            row.addView(addr);
            row.addView(text);
            card.addView(row);
        }

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(6), 0, 0);

        TextView next = new TextView(this);
        next.setText(R.string.so_editor_next_block);
        next.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        next.setTextColor(resolveColor(com.google.android.material.R.attr.colorPrimary));
        next.setMinHeight(dp(48));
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

        BottomSheetDialog sheet = new BottomSheetDialog(this);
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
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(getString(R.string.so_editor_dialog_edit_title));
        long offset = currentFunction != null ? currentFunction.fileOffset : functionOffset;
        String offsetText = offset < 0 ? "n/a" : formatHex(offset);
        b.setMessage(String.format(Locale.US,
                getString(R.string.so_editor_dialog_edit_subtitle),
                formatHex(functionVa), offsetText));

        Context dialogContext = b.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                getString(R.string.so_editor_dialog_edit_field), null, false);
        TextInputEditText input = (TextInputEditText) field.getEditText();
        if (input != null) {
            input.setTypeface(Typeface.MONOSPACE);
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            input.setText("stp xFP, xLR, [xSP, -0x10]!");
        }
        b.setView(field);

        b.setPositiveButton(getString(R.string.so_editor_dialog_edit_ok), (d, w) -> {
            String inst = input == null || input.getText() == null
                    ? "" : input.getText().toString();
            MpFeedback.show(this, getString(R.string.so_editor_edited_message, inst), null);
        });
        b.setNegativeButton(getString(R.string.so_editor_dialog_edit_cancel),
                (d, w) -> d.dismiss());

        AlertDialog dialog = b.create();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
        dialog.show();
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

    private int dp(int d) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, d, getResources().getDisplayMetrics()));
    }
}
