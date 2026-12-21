package io.github.abdurazaaqmohammed.re.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.TooltipCompat;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer.BasicBlock;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.re.elf.ElfAnalysis;
import io.github.abdurazaaqmohammed.re.arm64.Arm64DisassemblerActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.HexEditorActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Function detail view (Screen B). Opens when a function is tapped from the
 * SO editor function list. Shows four sub-tabs (Hex / Disassembly / Decompile /
 * Control flow), a persistent bottom action bar with Backward / Forward
 * navigation history, an Edit action, Xrefs bottom sheet and an Index button.
 */
public class FunctionDetailActivity extends BaseActivity {

    public static final String EXTRA_SO_PATH = "extra_so_path";
    public static final String EXTRA_ORIGINAL_PATH = "extra_original_path";
    public static final String EXTRA_FUNCTION_VA = "extra_function_va";
    public static final String EXTRA_FUNCTION_NAME = "extra_function_name";
    public static final String EXTRA_FUNCTION_SIZE = "extra_function_size";

    private static final int TAB_HEX = 0;
    private static final int TAB_DISASSEMBLY = 1;
    private static final int TAB_DECOMPILE = 2;
    private static final int TAB_CONTROL_FLOW = 3;

    private static final int CTX_EDIT = 0;
    private static final int CTX_GRAPH = 1;
    private static final int CTX_LIST = 2;

    private Toolbar toolbar;
    private LinearLayout tabStrip;
    private ScrollView contentScroll;
    private LinearLayout contentContainer;
    private LinearLayout bottomBar;

    private String soPath;
    private String originalPath;
    private long functionVa;
    private String functionName;
    private long functionSize;

    // Navigation history
    private final Deque<Long> backwardHistory = new ArrayDeque<>(16);
    private final Deque<Long> forwardHistory = new ArrayDeque<>(16);

    // Analysis
    private NativeAnalyzer.Result analysis;
    private boolean analyzing;
    private boolean analysisFailed;

    // UI state
    private int currentTab = TAB_HEX;
    private boolean cfgGraphMode = false;

    // Views updated per tab
    private TextView backwardBtn;
    private TextView forwardBtn;
    private TextView ctxBtn;
    private TextView xrefsBtn;
    private TextView indexBtn;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        soPath = getIntent().getStringExtra(EXTRA_SO_PATH);
        originalPath = getIntent().getStringExtra(EXTRA_ORIGINAL_PATH);
        functionVa = getIntent().getLongExtra(EXTRA_FUNCTION_VA, 0);
        functionName = getIntent().getStringExtra(EXTRA_FUNCTION_NAME);
        functionSize = getIntent().getLongExtra(EXTRA_FUNCTION_SIZE, 0);
        if (savedInstanceState != null) {
            soPath = savedInstanceState.getString("so_path", soPath);
            originalPath = savedInstanceState.getString("original_path", originalPath);
            functionVa = savedInstanceState.getLong("func_va", functionVa);
            functionName = savedInstanceState.getString("func_name", functionName);
            functionSize = savedInstanceState.getLong("func_size", functionSize);
            currentTab = savedInstanceState.getInt("cur_tab", currentTab);
            cfgGraphMode = savedInstanceState.getBoolean("cfg_graph", cfgGraphMode);
        }

        buildUi();
        if (soPath != null && !soPath.isEmpty()) {
            startAnalysis();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("so_path", soPath);
        outState.putString("original_path", originalPath);
        outState.putLong("func_va", functionVa);
        outState.putString("func_name", functionName);
        outState.putLong("func_size", functionSize);
        outState.putInt("cur_tab", currentTab);
        outState.putBoolean("cfg_graph", cfgGraphMode);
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
        toolbar.setBackgroundColor(resolveColor(com.google.android.material.R.attr.colorSurface));

        LinearLayout toolbarRow = new LinearLayout(this);
        toolbarRow.setOrientation(LinearLayout.HORIZONTAL);
        toolbarRow.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        toolbarRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.chevron_left_24px);
        back.setContentDescription("Navigate up");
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
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        titleBlock.setLayoutParams(titleLp);

        TextView title = new TextView(this);
        title.setText(R.string.so_editor_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(onSurface);
        title.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(functionName == null || functionName.isEmpty()
                ? (soPath != null ? new File(soPath).getName() : "")
                : functionName + " · VA " + formatHex(functionVa));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTextColor(onSurfaceVariant);
        subtitle.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(subtitle);

        titleBlock.addView(title);
        titleBlock.addView(subtitle);

        ImageButton saveBtn = new ImageButton(this);
        saveBtn.setImageResource(R.drawable.save_24px);
        saveBtn.setContentDescription("Save");
        saveBtn.setEnabled(false);
        saveBtn.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        saveLp.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
        saveLp.setMarginStart(dp(4));
        saveLp.setMarginEnd(dp(8));
        saveBtn.setLayoutParams(saveLp);
        DrawableCompat.setTint(saveBtn.getDrawable(), onSurfaceVariant);

        ImageButton overflow = new ImageButton(this);
        overflow.setImageResource(R.drawable.baseline_more_vert_24);
        overflow.setContentDescription("More options");
        overflow.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        LinearLayout.LayoutParams ovLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        ovLp.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
        ovLp.setMarginEnd(dp(4));
        overflow.setLayoutParams(ovLp);
        DrawableCompat.setTint(overflow.getDrawable(), onSurface);

        toolbarRow.addView(back);
        toolbarRow.addView(titleBlock);
        toolbarRow.addView(saveBtn);
        toolbarRow.addView(overflow);
        toolbar.addView(toolbarRow);

        root.addView(toolbar);

        setSupportActionBar(toolbar);
        ActionBar ab = getSupportActionBar();
        if (ab != null) {
            ab.setDisplayShowTitleEnabled(false);
            ab.setDisplayHomeAsUpEnabled(true);
            ab.setHomeAsUpIndicator(R.drawable.chevron_left_24px);
        }

        // ---- Tab strip (4 sub-tabs) ----
        tabStrip = new LinearLayout(this);
        tabStrip.setOrientation(LinearLayout.HORIZONTAL);
        tabStrip.setBackgroundColor(resolveColor(com.google.android.material.R.attr.colorSurface));
        tabStrip.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        addTabButton(TAB_HEX, R.string.so_editor_detail_hex, true);
        addTabButton(TAB_DISASSEMBLY, R.string.so_editor_detail_disassembly, false);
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
        bottomBar.setBackgroundColor(resolveColor(com.google.android.material.R.attr.colorSurface));
        bottomBar.setPadding(dp(12), dp(8), dp(12), dp(8));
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
        bottomBar.addView(sep3);
        bottomBar.addView(indexBtn);

        updateBottomBar();
        root.addView(bottomBar);

        renderCurrentTab();
    }

    private void addTabButton(int tabId, int titleRes, boolean selected) {
        int onSurface = resolveColor(com.google.android.material.R.attr.colorOnSurface);
        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);
        int colorPrimary = resolveColor(com.google.android.material.R.attr.colorPrimary);

        TextView btn = new TextView(this);
        btn.setText(getString(titleRes));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        btn.setTextColor(selected ? colorPrimary : onSurfaceVariant);
        btn.setGravity(Gravity.CENTER);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        btn.setPadding(0, dp(12), 0, dp(8));
        AppFont.applyTo(btn);
        btn.setTag(tabId);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        btn.setOnClickListener(v -> {
            Integer id = (Integer) v.getTag();
            if (id != null) switchTab(id);
        });
        tabStrip.addView(btn);

        // Underline indicator for the active tab
        View underline = new View(this);
        underline.setBackgroundColor(selected ? colorPrimary
                : resolveColor(com.google.android.material.R.attr.colorSurface));
        LinearLayout.LayoutParams ulLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2));
        ulLp.gravity = Gravity.BOTTOM;
        underline.setLayoutParams(ulLp);
        underline.setTag(tabId + 1000);
        tabStrip.addView(underline);
    }

    private void switchTab(int tabId) {
        if (tabId == currentTab) return;
        currentTab = tabId;
        cfgGraphMode = false;
        refreshTabStrip();
        updateBottomBar();
        renderCurrentTab();
    }

    private void refreshTabStrip() {
        int colorPrimary = resolveColor(com.google.android.material.R.attr.colorPrimary);
        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);
        int surface = resolveColor(com.google.android.material.R.attr.colorSurface);
        for (int i = 0; i < tabStrip.getChildCount(); i++) {
            View v = tabStrip.getChildAt(i);
            Object tag = v.getTag();
            if (tag instanceof Integer) {
                int id = (Integer) tag;
                if (id < 1000 && v instanceof TextView) {
                    boolean active = id == currentTab;
                    ((TextView) v).setTextColor(active ? colorPrimary : onSurfaceVariant);
                    ((TextView) v).setTypeface(null,
                            active ? Typeface.BOLD : Typeface.NORMAL);
                } else if (id >= 1000) {
                    v.setBackgroundColor((id - 1000 == currentTab) ? colorPrimary : surface);
                }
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
        btn.setPadding(dp(10), dp(6), dp(10), dp(6));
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

        backwardBtn.setEnabled(canBack);
        backwardBtn.setAlpha(canBack ? 1f : 0.45f);
        forwardBtn.setEnabled(canFwd);
        forwardBtn.setAlpha(canFwd ? 1f : 0.45f);

        // Context action label depends on tab
        String ctxLabel;
        int ctxCode;
        if (currentTab == TAB_CONTROL_FLOW) {
            ctxLabel = cfgGraphMode
                    ? getString(R.string.so_editor_action_list)
                    : getString(R.string.so_editor_action_graph);
            ctxCode = cfgGraphMode ? CTX_LIST : CTX_GRAPH;
        } else {
            ctxLabel = getString(R.string.so_editor_action_edit);
            ctxCode = CTX_EDIT;
        }
        ctxBtn.setText(ctxLabel);
        ctxBtn.setTag(ctxCode);

        xrefsBtn.setEnabled(true);
        indexBtn.setEnabled(true);
    }

    private void onContextAction() {
        Integer code = (Integer) ctxBtn.getTag();
        if (code == null) return;
        switch (code) {
            case CTX_EDIT:
                showEditInstructionsDialog();
                break;
            case CTX_GRAPH:
                cfgGraphMode = true;
                refreshTabStrip();
                updateBottomBar();
                renderCurrentTab();
                break;
            case CTX_LIST:
                cfgGraphMode = false;
                refreshTabStrip();
                updateBottomBar();
                renderCurrentTab();
                break;
        }
    }

    private void showIndexMenu() {
        MpFeedback.show(this, "Index", null);
    }

    // ---- Navigation history ----

    private void navigateTo(long newVa) {
        if (newVa == functionVa) return;
        backwardHistory.push(functionVa);
        if (backwardHistory.size() > 16) backwardHistory.removeLast();
        forwardHistory.clear();
        functionVa = newVa;
        functionName = resolveFunctionName(newVa);
        updateToolbarSubtitle();
        updateBottomBar();
        renderCurrentTab();
    }

    private void navigateBackward() {
        if (backwardHistory.isEmpty()) return;
        forwardHistory.push(functionVa);
        functionVa = backwardHistory.pop();
        functionName = resolveFunctionName(functionVa);
        updateToolbarSubtitle();
        updateBottomBar();
        renderCurrentTab();
    }

    private void navigateForward() {
        if (forwardHistory.isEmpty()) return;
        backwardHistory.push(functionVa);
        functionVa = forwardHistory.pop();
        functionName = resolveFunctionName(functionVa);
        updateToolbarSubtitle();
        updateBottomBar();
        renderCurrentTab();
    }

    private void updateToolbarSubtitle() {
        TextView subtitle = null;
        ViewGroup toolbarRow = (ViewGroup) toolbar.getChildAt(0);
        for (int i = 0; i < toolbarRow.getChildCount(); i++) {
            View v = toolbarRow.getChildAt(i);
            if (v instanceof LinearLayout) {
                LinearLayout blk = (LinearLayout) v;
                for (int j = 0; j < blk.getChildCount(); j++) {
                    View cv = blk.getChildAt(j);
                    if (cv instanceof TextView && cv != toolbarRow.getChildAt(1)) {
                        // titleBlock's second child is subtitle
                    }
                }
            }
        }
        // Simpler: rebuild subtitle text by finding the subtitle TextView in titleBlock
        // titleBlock is toolbarRow child index 1
        if (toolbarRow.getChildCount() > 1) {
            LinearLayout titleBlock = (LinearLayout) toolbarRow.getChildAt(1);
            if (titleBlock.getChildCount() > 1) {
                TextView sub = (TextView) titleBlock.getChildAt(1);
                sub.setText(functionName == null || functionName.isEmpty()
                        ? (soPath != null ? new File(soPath).getName() : "")
                        : functionName + " · VA " + formatHex(functionVa));
            }
        }
    }

    // ---- Analysis ----

    private void startAnalysis() {
        if (analyzing) return;
        analyzing = true;
        contentContainer.removeAllViews();
        TextView loading = new TextView(this);
        loading.setText(getString(R.string.so_editor_tab_hex_loading));
        loading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        loading.setTextColor(resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant));
        loading.setGravity(Gravity.CENTER);
        loading.setPadding(0, dp(48), 0, dp(48));
        AppFont.applyTo(loading);
        contentContainer.addView(loading);

        AppExecutors.io().execute(() -> {
            try {
                ElfAnalysis analysis = new ElfAnalysis(new File(soPath));
                NativeAnalyzer.Result result = NativeAnalyzer.analyze(analysis, null, null);
                analysis.close();
                AppExecutors.runOnUiIfAlive(this, () -> {
                    analyzing = false;
                    this.analysis = result;
                    analysisFailed = false;
                    renderCurrentTab();
                });
            } catch (Exception e) {
                analysisFailed = true;
                analyzing = false;
                final String msg = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    contentContainer.removeAllViews();
                    TextView err = new TextView(this);
                    err.setText(getString(R.string.so_editor_error_parse) + ": " + msg);
                    err.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                    err.setTextColor(resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant));
                    err.setGravity(Gravity.CENTER);
                    err.setPadding(0, dp(48), 0, dp(48));
                    AppFont.applyTo(err);
                    contentContainer.addView(err);
                });
            }
        });
    }

    // ---- Tab rendering ----

    private void renderCurrentTab() {
        contentContainer.removeAllViews();
        int onSurface = resolveColor(com.google.android.material.R.attr.colorOnSurface);
        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);

        switch (currentTab) {
            case TAB_HEX:
                renderHexTab(onSurface, onSurfaceVariant);
                break;
            case TAB_DISASSEMBLY:
                renderDisassemblyTab(onSurface, onSurfaceVariant);
                break;
            case TAB_DECOMPILE:
                renderPlaceholderTab(getString(R.string.so_editor_decompile_placeholder),
                        onSurfaceVariant);
                break;
            case TAB_CONTROL_FLOW:
                if (cfgGraphMode) {
                    renderPlaceholderTab(getString(R.string.so_editor_cfg_placeholder),
                            onSurfaceVariant);
                } else {
                    renderControlFlowList(onSurface, onSurfaceVariant);
                }
                break;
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
        // Render a simple hex dump of the function's byte range
        TextView hint = new TextView(this);
        hint.setText(functionName + " · VA " + formatHex(functionVa)
                + " · " + functionSize + " B");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setTextColor(onSurfaceVariant);
        hint.setPadding(0, 0, 0, dp(8));
        AppFont.applyTo(hint);
        contentContainer.addView(hint);

        if (functionSize <= 0) {
            renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        try (RandomAccessFile raf = new RandomAccessFile(new File(soPath), "r")) {
            long offset = elfAddrToOffset(functionVa);
            if (offset < 0) offset = functionVa;
            int bytes = (int) Math.min(functionSize, 256);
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

    private void renderDisassemblyTab(int onSurface, int onSurfaceVariant) {
        if (analysis == null || analysis.functions == null) {
            renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        // Find the function containing functionVa
        NativeAnalyzer.Function target = null;
        for (NativeAnalyzer.Function f : analysis.functions) {
            if (functionVa >= f.address && functionVa < f.address + Math.max(f.size, 1)) {
                target = f;
                break;
            }
        }
        if (target == null) {
            // closest function
            NativeAnalyzer.Function closest = null;
            long best = Long.MAX_VALUE;
            for (NativeAnalyzer.Function f : analysis.functions) {
                long d = Math.abs(functionVa - f.address);
                if (d < best) { best = d; closest = f; }
            }
            target = closest;
        }

        if (target == null || target.blocks.isEmpty()) {
            renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        // Header divider bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setPadding(dp(8), dp(8), dp(8), dp(8));
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView hName = new TextView(this);
        hName.setText(target.displayName != null && !target.displayName.isEmpty()
                ? target.displayName : target.rawName);
        hName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        hName.setTypeface(null, Typeface.BOLD);
        hName.setTextColor(onSurface);
        hName.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(hName);

        TextView hSize = new TextView(this);
        hSize.setText(target.size + " B");
        hSize.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hSize.setTextColor(onSurfaceVariant);
        AppFont.applyTo(hSize);

        header.addView(hName);
        header.addView(hSize);
        contentContainer.addView(header);

        View div = new View(this);
        div.setBackgroundColor(resolveColor(com.google.android.material.R.attr.colorOutlineVariant));
        div.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        ((LinearLayout.LayoutParams) div.getLayoutParams()).setMargins(0, dp(4), 0, dp(8));
        contentContainer.addView(div);

        // Instruction rows
        int insnCount = 0;
        for (BasicBlock block : target.blocks) {
            for (DisasmInsn insn : block.instructions) {
                if (insnCount++ > 400) break;
                contentContainer.addView(makeInsnRow(insn, onSurface, onSurfaceVariant));
            }
            if (insnCount > 400) break;
        }

        if (insnCount == 0) {
            renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
        }
    }

    private LinearLayout makeInsnRow(DisasmInsn insn, int onSurface, int onSurfaceVariant) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(4), dp(3), dp(4), dp(3));
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);

        TextView addr = new TextView(this);
        addr.setText(formatHex(insn.address));
        addr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        addr.setTypeface(Typeface.MONOSPACE);
        addr.setTextColor(onSurfaceVariant);
        addr.setWidth(dp(70));
        AppFont.applyTo(addr);

        TextView text = new TextView(this);
        text.setText(highlightInsn(insn.text));
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        text.setTypeface(Typeface.MONOSPACE);
        AppFont.applyTo(text);

        row.addView(addr);
        row.addView(text);
        return row;
    }

    private SpannableStringBuilder highlightInsn(String text) {
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        int colorMnemonic = resolveColor(com.google.android.material.R.attr.colorPrimary); // blue
        int colorReg = 0xFF00B0FF; // cyan
        int colorImm = 0xFFBB86FC; // purple

        // Tokenize by whitespace, color first token (mnemonic)
        String[] parts = text.split("\\s+", 2);
        if (parts.length > 0) {
            String mnem = parts[0];
            int idx = text.indexOf(mnem);
            if (idx >= 0) {
                sb.setSpan(new ForegroundColorSpan(colorMnemonic), idx, idx + mnem.length(),
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new StyleSpan(Typeface.BOLD), idx, idx + mnem.length(),
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return sb;
    }

    private void renderControlFlowList(int onSurface, int onSurfaceVariant) {
        if (analysis == null || analysis.functions == null) {
            renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }
        NativeAnalyzer.Function target = findFunction(functionVa);
        if (target == null || target.blocks.isEmpty()) {
            renderPlaceholderTab(getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        // Sub-header
        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        sub.setPadding(dp(8), dp(6), dp(8), dp(6));
        sub.setGravity(Gravity.CENTER_VERTICAL);

        TextView vaRange = new TextView(this);
        vaRange.setText("VA [" + formatHex(target.address) + ", "
                + formatHex(target.address + target.size) + "]");
        vaRange.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        vaRange.setTypeface(null, Typeface.BOLD);
        vaRange.setTextColor(onSurface);
        vaRange.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(vaRange);

        TextView count = new TextView(this);
        count.setText(target.blocks.size() + " basic blocks");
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

        int bi = 0;
        for (BasicBlock block : target.blocks) {
            contentContainer.addView(makeBlockCard(block, bi++, onSurface, onSurfaceVariant));
        }
    }

    private LinearLayout makeBlockCard(BasicBlock block, int index,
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

        for (DisasmInsn insn : block.instructions) {
            card.addView(makeInsnRow(insn, onSurface, onSurfaceVariant));
        }

        // Footer navigation links
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(6), 0, 0);

        TextView next = new TextView(this);
        next.setText("Next block ↗");
        next.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        next.setTextColor(resolveColor(com.google.android.material.R.attr.colorPrimary));
        next.setPadding(dp(4), 0, dp(4), 0);
        AppFont.applyTo(next);
        next.setClickable(true);
        next.setOnClickListener(v -> {
            long targetVa = block.end;
            if (targetVa != functionVa) navigateTo(targetVa);
        });
        footer.addView(next);

        card.addView(footer);

        card.setOnClickListener(v -> {
            long targetVa = block.start;
            if (targetVa != functionVa) navigateTo(targetVa);
        });
        return card;
    }

    // ---- Xrefs bottom sheet ----

    private void showXrefsSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        View view = View.inflate(this, R.layout.dialog_file_menu, null);
        // Reuse a generic list layout inline instead
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(16), dp(16), dp(16));

        int onSurfaceVariant = resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);
        int onSurface = resolveColor(com.google.android.material.R.attr.colorOnSurface);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView sheetTitle = new TextView(this);
        sheetTitle.setText(functionName == null || functionName.isEmpty()
                ? "Xrefs" : functionName);
        sheetTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        sheetTitle.setTypeface(null, Typeface.BOLD);
        sheetTitle.setTextColor(onSurface);
        sheetTitle.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(sheetTitle);

        TextView sheetSub = new TextView(this);
        sheetSub.setText("Find xrefs · VA " + formatHex(functionVa));
        sheetSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sheetSub.setTextColor(onSurfaceVariant);
        AppFont.applyTo(sheetSub);

        header.addView(sheetTitle);
        container.addView(header);
        container.addView(sheetSub);

        // Filter tabs
        LinearLayout filterTabs = new LinearLayout(this);
        filterTabs.setOrientation(LinearLayout.HORIZONTAL);
        filterTabs.setPadding(0, dp(10), 0, dp(10));

        String[] tabs = {
                getString(R.string.so_editor_xrefs_tab_all),
                getString(R.string.so_editor_xrefs_tab_call),
                getString(R.string.so_editor_xrefs_tab_jump),
                getString(R.string.so_editor_xrefs_tab_data)
        };
        int[] kinds = { -1, NativeAnalyzer.Xref.CALL, NativeAnalyzer.Xref.BRANCH,
                NativeAnalyzer.Xref.DATA };
        for (int ti = 0; ti < tabs.length; ti++) {
            final int kind = kinds[ti];
            TextView t = new TextView(this);
            t.setText(tabs[ti]);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            t.setTypeface(null, ti == 0 ? Typeface.BOLD : Typeface.NORMAL);
            t.setTextColor(ti == 0
                    ? resolveColor(com.google.android.material.R.attr.colorPrimary)
                    : onSurfaceVariant);
            t.setPadding(dp(10), dp(6), dp(10), dp(6));
            AppFont.applyTo(t);
            t.setTag(kind);
            t.setClickable(true);
            final String tabName = tabs[ti];
            t.setOnClickListener(v -> {
                // filter would re-render; for now just acknowledge
                MpFeedback.show(FunctionDetailActivity.this, tabName, null);
            });
            filterTabs.addView(t);
        }
        container.addView(filterTabs);

        // Content: xref list
        List<NativeAnalyzer.Xref> xrefs = new ArrayList<>();
        if (analysis != null && analysis.xrefs != null) {
            for (NativeAnalyzer.Xref x : analysis.xrefs) {
                if (x.to == functionVa || x.from == functionVa) xrefs.add(x);
            }
        }

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        if (xrefs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(getString(R.string.so_editor_xrefs_scan_incomplete));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            empty.setTextColor(onSurfaceVariant);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(24), 0, dp(24));
            AppFont.applyTo(empty);
            list.addView(empty);
        } else {
            for (NativeAnalyzer.Xref x : xrefs) {
                TextView row = new TextView(this);
                row.setText("VA " + formatHex(x.from) + " → VA " + formatHex(x.to)
                        + " · " + xrefKindLabel(x.kind));
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                row.setTextColor(onSurface);
                row.setPadding(dp(4), dp(6), dp(4), dp(6));
                AppFont.applyTo(row);
                row.setClickable(true);
                row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
                final long target = x.from == functionVa ? x.to : x.from;
                row.setOnClickListener(v -> navigateTo(target));
                list.addView(row);
            }
        }
        container.addView(list);

        // Footer count
        TextView count = new TextView(this);
        count.setText(String.format(Locale.US, getString(R.string.so_editor_xrefs_found),
                xrefs.size()));
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        count.setTextColor(onSurfaceVariant);
        count.setPadding(0, dp(8), 0, 0);
        AppFont.applyTo(count);
        container.addView(count);

        sheet.setContentView(container);
        sheet.show();
    }

    private String xrefKindLabel(int kind) {
        switch (kind) {
            case NativeAnalyzer.Xref.CALL: return "call";
            case NativeAnalyzer.Xref.BRANCH: return "jump";
            case NativeAnalyzer.Xref.DATA: return "data";
            default: return "ref";
        }
    }

    // ---- Edit instructions dialog ----

    private void showEditInstructionsDialog() {
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(getString(R.string.so_editor_dialog_edit_title));
        long offset = elfAddrToOffset(functionVa);
        String offsetText = offset < 0 ? "n/a" : formatHex(offset);
        b.setMessage(String.format(Locale.US,
                getString(R.string.so_editor_dialog_edit_subtitle),
                formatHex(functionVa), offsetText));

        AppCompatEditText input = new AppCompatEditText(this);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        input.setTypeface(Typeface.MONOSPACE);
        input.setText("stp xFP, xLR, [xSP, -0x10]!");
        input.setPadding(dp(12), dp(12), dp(12), dp(12));
        AppFont.applyTo(input);
        b.setView(input);

        b.setPositiveButton(getString(R.string.so_editor_dialog_edit_ok), (d, w) -> {
            String inst = input.getText().toString();
            MpFeedback.show(this, "Edited: " + inst, null);
        });
        b.setNegativeButton(getString(R.string.so_editor_dialog_edit_cancel), (d, w) -> d.dismiss());

        AlertDialog dialog = b.create();
        DialogUtil.applyAppFont(dialog);
        dialog.show();
    }

    // ---- Helpers ----

    private NativeAnalyzer.Function findFunction(long va) {
        if (analysis == null || analysis.functions == null) return null;
        for (NativeAnalyzer.Function f : analysis.functions) {
            if (va >= f.address && va < f.address + Math.max(f.size, 1)) return f;
        }
        return null;
    }

    private String resolveFunctionName(long va) {
        if (analysis != null && analysis.byAddress != null) {
            NativeAnalyzer.Function f = analysis.byAddress.get(va);
            if (f != null) {
                return (f.displayName != null && !f.displayName.isEmpty())
                        ? f.displayName : f.rawName;
            }
        }
        return "sub_" + Long.toHexString(va);
    }

    private long elfAddrToOffset(long vaddr) {
        try {
            ElfAnalysis ea = new ElfAnalysis(new File(soPath));
            try {
                return ea.parser().addrToOffset(vaddr);
            } finally {
                ea.close();
            }
        } catch (Exception e) {
            return -1;
        }
    }

    private String formatHex(long v) {
        return String.format(Locale.US, "%08X", v & 0xFFFFFFFFL);
    }

    private int resolveColor(int attr) {
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }

    private int dp(int d) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, d, getResources().getDisplayMetrics()));
    }
}
