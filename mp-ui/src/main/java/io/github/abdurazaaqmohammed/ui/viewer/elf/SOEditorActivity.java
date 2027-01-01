package io.github.abdurazaaqmohammed.ui.viewer.elf;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.api.Arm64Function;
import io.github.abdurazaaqmohammed.re.api.ArmFunctionDiscovery;
import io.github.abdurazaaqmohammed.re.api.DartAotParser;
import io.github.abdurazaaqmohammed.re.api.DartObjectPool;
import io.github.abdurazaaqmohammed.re.api.MultiEncodingStringScanner;
import io.github.abdurazaaqmohammed.re.api.DartFunctionInfo;
import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.re.api.ElfStructureService;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.re.api.ElfPatchQueue;
import io.github.abdurazaaqmohammed.re.api.ElfStructureReader;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.viewer.elf.FunctionDetailActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * ELF shared-object (.so) structural editor. Displays the symbol/function table
 * of an ELF file with sort and filter controls, plus Structure/Strings/Search
 * tabs. Structure tab is active by default. Supports native ELF and Dart/Flutter
 * AOT (.so) files.
 */
public class SOEditorActivity extends BaseActivity {

    public static final String EXTRA_SO_PATH = "extra_so_path";
    public static final String EXTRA_ORIGINAL_PATH = "extra_original_path";
    public static final String EXTRA_ZIP_PATH = "zipFilePath";
    public static final String EXTRA_ZIP_ENTRY = "zipEntryPath";
    public static final String EXTRA_FUNCTION_ADDRESS = "re_function_address";
    private static final String KEY_EDIT_RESULT = "so_editor_edit_result";
    private static final String KEY_PENDING_FUNCTION_ADDRESS = "pending_function_address";
    Intent pendingEditResult;
    private long pendingFunctionAddress = -1L;

    static final int TAB_STRUCTURE = 0;
    static final int TAB_FUNCTIONS = 1;
    static final int TAB_STRINGS = 2;
    static final int TAB_SEARCH = 3;

    // Sort modes
    private static final int SORT_ADDRESS = 0;
    private static final int SORT_NAME = 1;
    private static final int SORT_SIZE = 2;

    // Filter modes (native ELF)
    private static final int FILTER_ALL = 0;
    private static final int FILTER_WITHOUT_PLT = 1;
    private static final int FILTER_WITH_SYMBOLS = 2;
    private static final int FILTER_WITHOUT_SYMBOLS = 3;
    private static final int FILTER_PLT_STUBS = 4;

    // Filter modes (Dart)
    private static final int DFILTER_ALL = 0;
    private static final int DFILTER_NAMED = 1;
    private static final int DFILTER_UNNAMED = 2;
    private static final int DFILTER_ANONYMOUS = 3;

    private static final int DT_INIT_ARRAY = 0x14;
    private static final int DT_FINI_ARRAY = 0x15;

    private Toolbar toolbar;
    private TabLayout tabLayout;
    LinearLayout body;
    private ScrollView scrollView;
    LinearLayout bottomBar;
    private ImageButton saveBtn;
    private LinearLayout searchBar;
    private TextView metadataBar;
    private AppCompatEditText searchInput;
    private LinearLayout filterToolbar;
    private TextView sortLabel;
    private TextView filterLabel;

    String soPath;
    String originalPath;
    String zipFilePath;
    String zipEntryPath;
    String fileName;

    ElfParser elf;
    private boolean loaded;
    private boolean loading;

    boolean isDart;

    // Parsed function data
    List<FunctionEntry> allFunctions = new ArrayList<>();
    private List<FunctionEntry> filteredFunctions = new ArrayList<>();

    // W-13 split: per-activity controllers (same package, package-private access).
    final SOEditorStringsTab stringsTab = new SOEditorStringsTab();
    final SOEditorSearchTab searchTab = new SOEditorSearchTab();
    final SOEditorStructureTab structureTab = new SOEditorStructureTab();
    final SOEditorOverlayScreens overlays = new SOEditorOverlayScreens();
    final SOEditorPatchDialogs patchDialogs = new SOEditorPatchDialogs();

    // Sort state
    private int sortMode = SORT_ADDRESS;
    private boolean sortReverse = true;

    // Filter state
    private boolean isDartMode = false;
    private int filterMode = FILTER_WITHOUT_PLT;   // native default
    private int dartFilterMode = DFILTER_ALL;       // dart default

    // UI
    private RecyclerView functionRecycler;
    FunctionAdapter functionAdapter;
    FrameLayout functionPane;
    private TextView emptyView;

    int currentTab = TAB_STRUCTURE;
    private boolean tabSelectionInitialized;

    public static final class FunctionEntry {
        public String name;
        public String rawName;
        public String demangledName;
        public String bindName;
        public long va;
        public long size;
        public long fileOffset;
        public String library;
        public boolean isPLT;
        public boolean isPltStub;
        public boolean hasSymbol;
        public boolean isDart;
        public boolean isAnonymous;
        public boolean isAnonymousClosure;
        public boolean isArm32;
        public boolean isThumb;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        soPath = getIntent().getStringExtra(EXTRA_SO_PATH);
        originalPath = getIntent().getStringExtra(EXTRA_ORIGINAL_PATH);
        zipFilePath = getIntent().getStringExtra(EXTRA_ZIP_PATH);
        zipEntryPath = getIntent().getStringExtra(EXTRA_ZIP_ENTRY);
        pendingFunctionAddress = getIntent().getLongExtra(EXTRA_FUNCTION_ADDRESS, -1L);
        if (savedInstanceState != null) {
            soPath = savedInstanceState.getString("so_path", soPath);
            originalPath = savedInstanceState.getString("original_path", originalPath);
            zipFilePath = savedInstanceState.getString("zip_path", zipFilePath);
            zipEntryPath = savedInstanceState.getString("zip_entry", zipEntryPath);
            pendingFunctionAddress = savedInstanceState.getLong(
                    KEY_PENDING_FUNCTION_ADDRESS, pendingFunctionAddress);
            pendingEditResult = savedInstanceState.getParcelable(KEY_EDIT_RESULT);
            if (pendingEditResult != null) {
                setEditorResult(757, pendingEditResult);
            }
        }
        fileName = soPath != null ? new File(soPath).getName() : "";

        buildUi();
        if (soPath != null && !soPath.isEmpty()) {
            loadElf();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("so_path", soPath);
        outState.putString("original_path", originalPath);
        outState.putString("zip_path", zipFilePath);
        outState.putString("zip_entry", zipEntryPath);
        outState.putLong(KEY_PENDING_FUNCTION_ADDRESS, pendingFunctionAddress);
        outState.putParcelable(KEY_EDIT_RESULT, pendingEditResult);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean showExtra = soEditorShowExtraPref();
        if (showExtra != structureTab.extraVisible) {
            structureTab.extraVisible = showExtra;
            if (structureTab.structureBuilt && currentTab == TAB_STRUCTURE && structureTab.structureListContainer != null) {
                renderStructureTab();
            }
        }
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
        toolbar.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));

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
        title.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(fileName);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTextColor(onSurfaceVariant);
        subtitle.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(subtitle);

        titleBlock.addView(title);
        titleBlock.addView(subtitle);

        saveBtn = new ImageButton(this);
        saveBtn.setImageResource(R.drawable.save_24px);
        saveBtn.setContentDescription(getString(R.string.so_editor_save));
        saveBtn.setEnabled(false);
        saveBtn.setAlpha(0.6f);
        saveBtn.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        saveLp.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
        saveLp.setMarginStart(dp(4));
        saveLp.setMarginEnd(dp(8));
        saveBtn.setLayoutParams(saveLp);
        DrawableCompat.setTint(saveBtn.getDrawable(), onSurfaceVariant);
        saveBtn.setOnClickListener(v -> confirmApplyPatches());

        ImageButton overflow = new ImageButton(this);
        overflow.setImageResource(R.drawable.baseline_more_vert_24);
        overflow.setContentDescription(getString(R.string.so_editor_toolbar_more));
        overflow.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        LinearLayout.LayoutParams ovLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        ovLp.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
        ovLp.setMarginEnd(dp(4));
        overflow.setLayoutParams(ovLp);
        DrawableCompat.setTint(overflow.getDrawable(), onSurface);
        overflow.setOnClickListener(this::showOverflowMenu);

        toolbarRow.addView(back);
        toolbarRow.addView(titleBlock);
        toolbarRow.addView(saveBtn);
        toolbarRow.addView(overflow);
        toolbar.addView(toolbarRow);

        root.addView(toolbar);

        // ---- Tab strip ----
        tabLayout = new TabLayout(this);
        tabLayout.setTabGravity(TabLayout.GRAVITY_FILL);
        tabLayout.setTabMode(TabLayout.MODE_FIXED);
        tabLayout.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        tabLayout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.so_editor_tab_structure));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.so_editor_tab_functions));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.so_editor_tab_strings));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.so_editor_tab_search));
        root.addView(tabLayout);

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) {
                refreshTabTextColors();
                onTabChanged(tab.getPosition());
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
        refreshTabTextColors();

        // ---- Search bar ----
        searchBar = new LinearLayout(this);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceVariant, Color.TRANSPARENT));
        searchBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        searchBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageButton searchIcon = new ImageButton(this);
        searchIcon.setImageResource(R.drawable.baseline_search_24);
        searchIcon.setContentDescription(getString(R.string.so_editor_search_icon));
        searchIcon.setBackground(null);
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        siLp.gravity = Gravity.CENTER_VERTICAL;
        siLp.setMarginEnd(dp(4));
        searchIcon.setLayoutParams(siLp);
        DrawableCompat.setTint(searchIcon.getDrawable(), onSurfaceVariant);

        ImageButton searchModeButton = new ImageButton(this);
        searchModeButton.setImageResource(R.drawable.arrow_drop_down_24px);
        searchModeButton.setContentDescription(getString(R.string.so_editor_search_mode));
        searchModeButton.setBackground(null);
        LinearLayout.LayoutParams smLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        smLp.gravity = Gravity.CENTER_VERTICAL;
        smLp.setMarginEnd(dp(8));
        searchModeButton.setLayoutParams(smLp);
        DrawableCompat.setTint(searchModeButton.getDrawable(), onSurfaceVariant);

        searchInput = new AppCompatEditText(this);
        searchInput.setHint(getString(R.string.so_editor_search_structure_hint));
        searchInput.setHintTextColor(onSurfaceVariant);
        searchInput.setTextColor(onSurface);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        searchInput.setBackground(null);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inputLp.gravity = Gravity.CENTER_VERTICAL;
        inputLp.setMarginEnd(dp(4));
        searchInput.setLayoutParams(inputLp);
        AppFont.applyTo(searchInput);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                applySearchFilter(s == null ? "" : s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        searchBar.addView(searchIcon);
        searchBar.addView(searchModeButton);
        searchBar.addView(searchInput);
        root.addView(searchBar);

        // ---- Filter & Sort Toolbar Row ----
        filterToolbar = new LinearLayout(this);
        filterToolbar.setOrientation(LinearLayout.HORIZONTAL);
        filterToolbar.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        filterToolbar.setPadding(dp(12), dp(8), dp(12), dp(8));
        filterToolbar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        filterToolbar.setVisibility(View.GONE);

        // top divider
        View topDiv = new View(this);
        topDiv.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        topDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        topDiv.setVisibility(View.GONE);
        root.addView(topDiv);

        // Left: sort dropdown
        LinearLayout sortRow = new LinearLayout(this);
        sortRow.setOrientation(LinearLayout.HORIZONTAL);
        sortRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);

        ImageButton sortIcon = new ImageButton(this);
        sortIcon.setImageResource(R.drawable.ic_format_code_mt);
        sortIcon.setContentDescription(getString(R.string.so_editor_sort_title));
        sortIcon.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        sortIcon.setClickable(true);
        sortIcon.setFocusable(true);
        sortIcon.setOnClickListener(v -> showSortMenu());
        LinearLayout.LayoutParams si2 = new LinearLayout.LayoutParams(dp(36), dp(36));
        si2.setMarginEnd(dp(6));
        sortIcon.setLayoutParams(si2);
        DrawableCompat.setTint(sortIcon.getDrawable(), onSurfaceVariant);

        sortLabel = new TextView(this);
        sortLabel.setText(getString(R.string.so_editor_sort_address));
        sortLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.bold(sortLabel);
        sortLabel.setTextColor(onSurface);
        sortLabel.setPadding(dp(4), 0, dp(4), 0);
        AppFont.applyTo(sortLabel);
        sortLabel.setClickable(true);
        sortLabel.setFocusable(true);
        sortLabel.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        sortLabel.setOnClickListener(v -> showSortMenu());

        sortRow.addView(sortIcon);
        sortRow.addView(sortLabel);

        // spacer
        // A wrap_content empty View grows to the available height in a
        // weighted horizontal row. Keep a tight height to avoid hiding content.
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, dp(1), 1f));

        // Right: filter dropdown
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);

        filterLabel = new TextView(this);
        filterLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.bold(filterLabel);
        filterLabel.setTextColor(onSurface);
        filterLabel.setPadding(dp(4), 0, dp(4), 0);
        AppFont.applyTo(filterLabel);
        filterLabel.setClickable(true);
        filterLabel.setFocusable(true);
        filterLabel.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        filterLabel.setOnClickListener(v -> showFilterMenu());

        ImageButton filterIcon = new ImageButton(this);
        filterIcon.setImageResource(R.drawable.arrow_drop_down_24px);
        filterIcon.setContentDescription(getString(R.string.so_editor_filter_title));
        filterIcon.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        filterIcon.setClickable(true);
        filterIcon.setFocusable(true);
        filterIcon.setOnClickListener(v -> showFilterMenu());
        LinearLayout.LayoutParams fi2 = new LinearLayout.LayoutParams(dp(36), dp(36));
        fi2.setMarginStart(dp(6));
        filterIcon.setLayoutParams(fi2);
        DrawableCompat.setTint(filterIcon.getDrawable(), onSurfaceVariant);

        filterRow.addView(filterLabel);
        filterRow.addView(filterIcon);

        filterToolbar.addView(sortRow);
        filterToolbar.addView(spacer);
        filterToolbar.addView(filterRow);

        root.addView(filterToolbar);

        // bottom divider
        View bottomDiv = new View(this);
        bottomDiv.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        bottomDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        bottomDiv.setVisibility(View.GONE);
        root.addView(bottomDiv);

        // ---- ELF metadata bar ----
        metadataBar = new TextView(this);
        metadataBar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        metadataBar.setTextColor(onSurfaceVariant);
        metadataBar.setPadding(dp(12), dp(4), dp(12), dp(6));
        metadataBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(metadataBar);
        root.addView(metadataBar);

        View metaDivider = new View(this);
        metaDivider.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        metaDivider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        root.addView(metaDivider);

        updateFilterLabel();

        // ---- Main scrollable body ----
        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(12), dp(16), dp(12));
        scrollView.addView(body);
        root.addView(scrollView);

        // Functions tab uses a RecyclerView so large function lists stay responsive.
        functionPane = new FrameLayout(this);
        functionPane.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        functionPane.setVisibility(View.GONE);

        functionRecycler = new RecyclerView(this);
        functionRecycler.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        functionRecycler.setLayoutManager(new LinearLayoutManager(this));
        functionAdapter = new FunctionAdapter();
        functionRecycler.setAdapter(functionAdapter);
        functionPane.addView(functionRecycler);

        // Empty view
        emptyView = new TextView(this);
        emptyView.setText(getString(R.string.so_editor_no_functions));
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        emptyView.setTextColor(onSurfaceVariant);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(24), dp(48), dp(24), dp(48));
        AppFont.applyTo(emptyView);
        emptyView.setVisibility(View.GONE);
        FrameLayout.LayoutParams emptyLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        emptyLp.gravity = Gravity.CENTER;
        functionPane.addView(emptyView, emptyLp);
        root.addView(functionPane);

        // ---- Bottom action bar ----
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        bottomBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        bottomBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int primary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        ImageView dataIcon = new ImageView(this);
        dataIcon.setImageResource(R.drawable.ic_disk_drive_24px);
        DrawableCompat.setTint(dataIcon.getDrawable(), primary);
        dataIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams dataIconLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        dataIconLp.gravity = Gravity.CENTER_VERTICAL;
        dataIconLp.setMarginEnd(dp(8));
        dataIcon.setLayoutParams(dataIconLp);

        TextView dataText = new TextView(this);
        dataText.setText(R.string.so_editor_data);
        dataText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.bold(dataText);
        dataText.setTextColor(primary);
        dataText.setPadding(0, 0, 0, 0);
        AppFont.applyTo(dataText);

        LinearLayout dataRow = new LinearLayout(this);
        dataRow.setOrientation(LinearLayout.HORIZONTAL);
        dataRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        dataRow.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) dataRow.getLayoutParams()).weight = 1f;
        dataRow.setMinimumHeight(dp(48));
        dataRow.setContentDescription(getString(R.string.so_editor_data_actions));
        dataRow.addView(dataIcon);
        dataRow.addView(dataText);
        dataRow.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        dataRow.setOnClickListener(v -> showDataSheet());

        bottomBar.addView(dataRow);
        View bottomBarDivider = new View(this);
        bottomBarDivider.setBackgroundColor(
                MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        root.addView(bottomBarDivider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        root.addView(bottomBar);

        // TabLayout auto-selects the first tab when it is added, before the
        // listener exists, so selecting it again is a no-op. Drive the initial
        // tab state explicitly so Structure is always both selected and rendered.
        TabLayout.Tab structureTab = tabLayout.getTabAt(TAB_STRUCTURE);
        if (tabLayout.getSelectedTabPosition() != TAB_STRUCTURE && structureTab != null) {
            structureTab.select();
        }
        if (!tabSelectionInitialized) {
            onTabChanged(TAB_STRUCTURE);
        }
        refreshTabTextColors();
        updateSaveButtonState();
    }

    private void refreshTabTextColors() {
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        tabLayout.setTabTextColors(onSurfaceVariant, onSurface);
    }

    private void onTabChanged(int position) {
        tabSelectionInitialized = true;
        currentTab = position;
        boolean showStructure = position == TAB_STRUCTURE;
        boolean showFunctions = position == TAB_FUNCTIONS;
        boolean showStrings = position == TAB_STRINGS;
        boolean showSearch = position == TAB_SEARCH;

        if (searchBar != null) {
            searchBar.setVisibility(showStructure || showFunctions ? View.VISIBLE : View.GONE);
        }
        if (searchInput != null) {
            String hint;
            if (showStructure) {
                hint = getString(R.string.so_editor_search_structure_hint);
            } else {
                hint = getString(R.string.so_editor_search_hint);
            }
            searchInput.setHint(hint);
        }
        if (!showStructure) structureTab.structureSearchQuery = "";
        if (searchInput != null && searchInput.length() > 0) {
            searchInput.setText("");
        }

        if (scrollView != null) {
            scrollView.setVisibility((showFunctions || showStrings) ? View.GONE : View.VISIBLE);
        }
        if (functionPane != null) {
            functionPane.setVisibility(showFunctions ? View.VISIBLE : View.GONE);
        }
        if (stringsTab.stringPane != null) {
            stringsTab.stringPane.setVisibility(showStrings ? View.VISIBLE : View.GONE);
        }
        emptyView.setVisibility(View.GONE);
        filterToolbar.setVisibility(showFunctions ? View.VISIBLE : View.GONE);
        topDividerVisible(showFunctions);
        bottomDividerVisible(showFunctions);

        if (stringsTab.stringEmptyView != null) {
            stringsTab.stringEmptyView.setVisibility(View.GONE);
        }
        if (stringsTab.stringFilterToolbar != null) {
            stringsTab.stringFilterToolbar.setVisibility(showStrings ? View.VISIBLE : View.GONE);
        }

        if (searchTab.searchTriggerBar != null) {
            searchTab.searchTriggerBar.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (searchTab.searchTriggerDiv != null) {
            searchTab.searchTriggerDiv.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (searchTab.searchStatusBar != null) {
            searchTab.searchStatusBar.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (searchTab.searchStatusDiv != null) {
            searchTab.searchStatusDiv.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (searchTab.searchResultsContainer != null) {
            searchTab.searchResultsContainer.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (searchTab.searchEmptyView != null) {
            searchTab.searchEmptyView.setVisibility(View.GONE);
        }
        if (searchTab.searchProgress != null && !showSearch) {
            searchTab.searchProgress.setVisibility(View.GONE);
        }

        if (structureTab.structureListContainer != null) {
            structureTab.structureListContainer.setVisibility(showStructure ? View.VISIBLE : View.GONE);
        }
        if (structureTab.structureEmptyView != null) {
            structureTab.structureEmptyView.setVisibility(View.GONE);
        }

        if (showFunctions) {
            rebuildFunctionList();
        } else if (showStrings) {
            buildStringTabUi();
            if (stringsTab.stringPane != null) {
                stringsTab.stringPane.setVisibility(View.VISIBLE);
            }
            if (!stringsTab.stringsBuilt && elf != null) {
                stringsTab.stringsBuilt = true;
                extractStrings();
            } else if (stringsTab.stringsBuilt && !stringsTab.stringsScanning) {
                rebuildStringList();
            }
        } else if (showSearch) {
            buildSearchTabUi();
            if (searchTab.searchTriggerBar != null) searchTab.searchTriggerBar.setVisibility(View.VISIBLE);
            if (searchTab.searchTriggerDiv != null) searchTab.searchTriggerDiv.setVisibility(View.VISIBLE);
            if (searchTab.searchStatusBar != null) searchTab.searchStatusBar.setVisibility(View.VISIBLE);
            if (searchTab.searchStatusDiv != null) searchTab.searchStatusDiv.setVisibility(View.VISIBLE);
            refreshSearchStatus();
            if (searchTab.filteredSearchResults.isEmpty() && (searchTab.currentSearchQuery == null || searchTab.currentSearchQuery.isEmpty())) {
                if (searchTab.searchResultsContainer != null) searchTab.searchResultsContainer.setVisibility(View.GONE);
                if (searchTab.searchEmptyView != null) {
                    searchTab.searchEmptyView.setText(getString(R.string.so_editor_search_empty));
                    searchTab.searchEmptyView.setVisibility(View.VISIBLE);
                }
            } else {
                renderSearchResults(searchTab.filteredSearchResults);
            }
        } else if (showStructure) {
            buildStructureTabUi();
            renderStructureTab();
        } else {
            showPlaceholderTab(position);
        }
    }

    private void topDividerVisible(boolean show) {
        // divider is added directly in root; find by index after toolbar(0), tabs(1), search(2)
        // We manage visibility by toggling the view added at index 3.
        View v = getDividerAt(3);
        if (v != null) v.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void bottomDividerVisible(boolean show) {
        View v = getDividerAt(5);
        if (v != null) v.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private View getDividerAt(int index) {
        ViewGroup parent = (ViewGroup) toolbar.getParent();
        if (index >= 0 && index < parent.getChildCount()) {
            return parent.getChildAt(index);
        }
        return null;
    }

    private void showPlaceholderTab(int position) {
        if (emptyView == null) return;
        emptyView.setVisibility(View.GONE);
    }

    // W-13 P1: strings tab moved to SOEditorStringsTab, xrefs sheet to SOEditorXrefsSheet.
    private void buildStringTabUi() { stringsTab.buildStringTabUi(this); }
    private void extractStrings() { stringsTab.extractStrings(this); }
    private void rebuildStringList() { stringsTab.rebuildStringList(this); }
    private void applyStringFilterTo(List<StringEntry> list) { stringsTab.applyStringFilterTo(list); }
    private void applyStringSort(List<StringEntry> list) { stringsTab.applyStringSort(list); }
    private void scheduleStringSearch(String query) { stringsTab.scheduleStringSearch(this, query); }
    private void applyStringSearchFilter(String query) { stringsTab.applyStringSearchFilter(this, query); }
    private void renderStringList(List<StringEntry> list) { stringsTab.renderStringList(this, list); }
    private void updateStringFilterLabel() { stringsTab.updateStringFilterLabel(this); }
    private void showStringSortMenu() { stringsTab.showStringSortMenu(this); }
    private void showStringFilterMenu() { stringsTab.showStringFilterMenu(this); }
    private void showXrefsSheet(StringEntry se) { SOEditorXrefsSheet.showXrefsSheet(this, se); }
    private void refreshXrefTabs(LinearLayout tabBar, int selectedKind) { SOEditorXrefsSheet.refreshXrefTabs(this, tabBar, selectedKind); }
    private void renderXrefRows(LinearLayout container, StringEntry se, int kind,
            int onSurface, int onSurfaceVariant, int colorPrimary) { SOEditorXrefsSheet.renderXrefRows(this, container, se, kind, onSurface, onSurfaceVariant, colorPrimary); }
    private void updateXrefFooter(TextView footer, LinearLayout container, StringEntry se, int kind) { SOEditorXrefsSheet.updateXrefFooter(this, footer, container, se, kind); }


    // ========================================================================
    // Structure tab UI (additive feature)
    // ========================================================================

    // W-13 P2: structure tab moved to SOEditorStructureTab / SOEditorStructureExtras / SOEditorStructureRows.
    private void buildStructureTabUi() { structureTab.buildStructureTabUi(this); }
    void renderStructureTab() { structureTab.renderStructureTab(this); }
    private void applyStructureSearch(String query) { structureTab.applyStructureSearch(this, query); }
    void showEntryDetail(ElfStructureData.Entry e) { SOEditorStructureRows.showEntryDetail(this, e); }
    AlertDialog showDialog(MaterialAlertDialogBuilder builder) { return SOEditorStructureRows.showDialog(this, builder); }

    void updateSaveButtonState() {
        SOEditorShared.updateSaveButtonState(this, saveBtn, patchDialogs.savingPatches, patchQueue);
    }
    // W-13 P2: overlay screens moved to SOEditorOverlayScreens.
    void closeOverlayScreen() { overlays.closeOverlayScreen(this); }
    void updateOverlaySaveButton() { overlays.updateOverlaySaveButton(this); }
    private boolean soEditorShowExtraPref() { return overlays.soEditorShowExtraPref(this); }
    private boolean soEditorReadableNamesPref() { return overlays.soEditorReadableNamesPref(this); }
    private void setSoEditorReadableNamesPref(boolean readable) { overlays.setSoEditorReadableNamesPref(this, readable); }
    private void showOverflowMenu(View anchor) { overlays.showOverflowMenu(this, anchor); }
    void showAddPatchDialog() { patchDialogs.showAddPatchDialog(this); }
    void renderChangesList() { overlays.renderChangesList(this); }


    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (overlays.overlayScreenView != null) {
            closeOverlayScreen();
            return;
        }
        super.onBackPressed();
    }
    // W-13 P2: patch/apply/save dialogs moved to SOEditorPatchDialogs.
    void confirmApplyPatches() { patchDialogs.confirmApplyPatches(this); }
    private void showDataSheet() { patchDialogs.showDataSheet(this); }


    void reloadFromDiskInternal(boolean clearPatches) {
        if (clearPatches) {
            patchQueue.clear();
            updateSaveButtonState();
        }
        structureTab.resetState();
        loaded = false;
        loading = false;
        if (searchInput != null && searchInput.length() > 0) {
            searchInput.setText("");
        }
        if (currentTab == TAB_STRUCTURE) renderStructureTab();
        loadElf();
    }



    // W-13 P1: search tab methods moved to SOEditorSearchTab / SOEditorSearchScan.
    private void buildSearchTabUi() { searchTab.buildSearchTabUi(this); }
    private void refreshSearchStatus() { searchTab.refreshSearchStatus(this); }
    private void showSearchDialog() { searchTab.showSearchDialog(this); }
    private void updateDialogCheckboxVisibility(CheckBox check, int type) { searchTab.updateDialogCheckboxVisibility(check, type); }
    private void updateDialogHelperText(TextView helper, int type) { searchTab.updateDialogHelperText(this, helper, type); }
    private void runSearch(String query, int type, boolean matchOperandsOnly) { searchTab.runSearch(this, query, type, matchOperandsOnly); }
    private void renderSearchResults(List<SOEditorSearchScan.SearchResult> results) { searchTab.renderSearchResults(this, results); }
    private LinearLayout makeSearchResultRow(SOEditorSearchScan.SearchResult r, int onSurface, int onSurfaceVariant) { return searchTab.makeSearchResultRow(this, r, onSurface, onSurfaceVariant); }

    // ---- ELF loading & parsing ----

    private void loadElf() {
        if (loading) return;
        loading = true;
        final File sourceFile = new File(soPath);
        final int token = ++structureTab.structureLoadToken;
        AppExecutors.io().execute(() -> {
            try {
                RandomAccessFile raf = new RandomAccessFile(sourceFile, "r");
                elf = new ElfParser(raf);
                parseElf(raf);
                raf.close();
                ElfStructureData.HeaderInfo header =
                        ReGatewayHolder.gateway().elfStructureService().readHeader(sourceFile);
                final ElfStructureData.HeaderInfo loadedHeader = header;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (token != structureTab.structureLoadToken) return;
                    structureTab.structureHeader = loadedHeader;
                    structureTab.structureHeaderError = null;
                    onElfLoaded();
                });
            } catch (Exception e) {
                final String msg = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (token != structureTab.structureLoadToken) return;
                    loading = false;
                    structureTab.structureHeaderError = msg;
                    if (currentTab == TAB_STRUCTURE) renderStructureTab();
                    MpFeedback.show(this, getString(R.string.so_editor_error_parse) + ": " + msg, null);
                });
            }
        });
    }

    private void parseElf(RandomAccessFile raf) throws Exception {
        if (elf == null) return;

        // Detect Dart/Flutter AOT from real snapshot symbols.
        isDart = detectDart();
        isDartMode = isDart;

        List<FunctionEntry> funcs = new ArrayList<>();
        if (isDart) {
            DartAotParser.ParseResult dartRes = DartAotParser.parse(raf, elf);
            if (dartRes.supported && !dartRes.functions.isEmpty()) {
                for (DartFunctionInfo df : dartRes.functions) {
                    FunctionEntry fe = new FunctionEntry();
                    fe.name = df.displayName != null ? df.displayName : "";
                    fe.rawName = df.rawName != null ? df.rawName : "";
                    fe.demangledName = "";
                    fe.bindName = df.scope != null ? df.scope : "";
                    fe.va = df.va;
                    fe.size = df.size;
                    long off = elf.addrToOffset(df.va);
                    fe.fileOffset = off >= 0 ? off : df.va;
                    fe.hasSymbol = !df.isAnonymous;
                    fe.isDart = true;
                    fe.isAnonymous = df.isAnonymous;
                    fe.isAnonymousClosure = df.isAnonymousClosure;
                    fe.library = df.libraryUri != null ? df.libraryUri : "";
                    funcs.add(fe);
                }
                allFunctions = funcs;
                // Cache unique Dart pool strings now so the Strings tab skips re-parsing the snapshot.
                try {
                    if (dartRes.objectPool != null) {
                        cachedDartStrings = dartRes.objectPool.allStrings();
                    }
                } catch (Exception ignored) {
                    cachedDartStrings = null;
                }
                return;
            }
            // Fall back to native ARM64 discovery when the snapshot hash is unsupported.
            isDartMode = false;
            final String dartErr = dartRes.errorMessage;
            if (dartErr != null && !dartErr.isEmpty()) {
                runOnUiThread(() -> MpFeedback.show(this, dartErr, null));
            }
        }

        // Use the ARM64 Disassembler discovery path so SO editor rows and
        // function detail code use the same functions, names and addresses.
        boolean readableNames = soEditorReadableNamesPref();
        List<Arm64Function> discovered = ArmFunctionDiscovery.discover(raf, elf);
        for (Arm64Function af : discovered) {
            FunctionEntry fe = new FunctionEntry();
            fe.rawName = af.name != null ? af.name : "";
            fe.demangledName = af.demangledName != null ? af.demangledName : "";
            boolean hasDemangled = !fe.demangledName.isEmpty()
                    && !fe.demangledName.equals(fe.rawName);
            fe.name = (readableNames && hasDemangled) ? fe.demangledName : fe.rawName;
            if (fe.name == null || fe.name.isEmpty()) fe.name = fe.rawName;
            fe.bindName = af.bindName != null ? af.bindName : "";
            fe.va = af.vaddr;
            fe.size = af.size;
            fe.fileOffset = af.fileOffset;
            fe.hasSymbol = af.hasSymbol;
            fe.isArm32 = af.isArm32;
            fe.isThumb = af.isThumb;
            fe.isPltStub = af.isPltStub;
            fe.isPLT = af.isPltStub;
            fe.isDart = isDart;
            fe.isAnonymous = !fe.hasSymbol;
            fe.library = "";
            funcs.add(fe);
        }
        allFunctions = funcs;
    }

    private boolean detectDart() throws IOException {
        if (elf == null) return false;
        boolean hasData = false;
        boolean hasInstructions = false;
        for (ElfParser.Symbol s : elf.symbols(".dynsym")) {
            if ("_kDartIsolateSnapshotData".equals(s.name)) hasData = true;
            if ("_kDartIsolateSnapshotInstructions".equals(s.name)) hasInstructions = true;
        }
        if (hasData && hasInstructions) return true;
        boolean hasVmData = false;
        boolean hasVmInstructions = false;
        for (ElfParser.Symbol s : elf.symbols(".dynsym")) {
            if ("_kDartVmSnapshotData".equals(s.name)) hasVmData = true;
            if ("_kDartVmSnapshotInstructions".equals(s.name)) hasVmInstructions = true;
        }
        return hasData && hasInstructions || hasVmData && hasVmInstructions;
    }

    private void onElfLoaded() {
        loading = false;
        loaded = true;
        buildMetadataBar();
        if (currentTab == TAB_STRUCTURE) {
            renderStructureTab();
        } else if (currentTab == TAB_FUNCTIONS) {
            if (searchInput != null) {
                searchInput.setHint(R.string.so_editor_search_hint);
            }
            rebuildFunctionList();
        }
        updateSaveButtonState();
        if (pendingFunctionAddress >= 0L) {
            long targetVa = pendingFunctionAddress;
            pendingFunctionAddress = -1L;
            TabLayout.Tab fnTab = tabLayout != null ? tabLayout.getTabAt(TAB_FUNCTIONS) : null;
            if (fnTab != null) fnTab.select();
            FunctionEntry match = findFunctionByAddress(targetVa);
            if (match != null) {
                openFunctionDetail(match, FunctionDetailActivity.TAB_DISASSEMBLY, false);
            }
        }
    }

    @Nullable
    private FunctionEntry findFunctionByAddress(long targetVa) {
        if (allFunctions == null || allFunctions.isEmpty()) return null;
        long normalized = targetVa & ~1L;
        FunctionEntry containing = null;
        for (FunctionEntry fe : allFunctions) {
            if (fe == null) continue;
            if (fe.va == targetVa || (fe.isThumb && fe.va == normalized)) {
                return fe;
            }
            if (containing == null && fe.size > 0
                    && targetVa >= fe.va && targetVa < fe.va + fe.size) {
                containing = fe;
            }
        }
        return containing;
    }

    private void buildMetadataBar() {
        if (structureTab.structureHeader != null) {
            metadataBar.setText(structureTab.structureHeader.metaStrip());
            return;
        }
        if (elf == null) {
            metadataBar.setText("");
            return;
        }
        String arch = ElfParser.machineName(elf.machine);
        String elfClass = elf.is64 ? getString(R.string.so_editor_class_elf64)
                : getString(R.string.so_editor_class_elf32);
        String endian = getString(R.string.so_editor_endian_little);
        String type;
        switch (elf.elfType) {
            case 1: type = getString(R.string.so_editor_type_rel); break;
            case 2: type = getString(R.string.so_editor_type_exec); break;
            case 3: type = getString(R.string.so_editor_type_dyn); break;
            case 4: type = getString(R.string.so_editor_type_core); break;
            default: type = getString(R.string.so_editor_type_unknown); break;
        }
        metadataBar.setText(String.format(Locale.US, "%s · %s · %s · %s",
                arch, elfClass, endian, type));
    }

    // ---- Sorting / Filtering ----

    private void rebuildFunctionList() {
        List<FunctionEntry> source = new ArrayList<>(allFunctions);
        applyFilterTo(source);
        applySort(source);
        filteredFunctions = source;
        String query = (currentTab == TAB_FUNCTIONS && searchInput != null)
                ? searchInput.getText().toString() : "";
        if (query == null || query.trim().isEmpty()) {
            submitFunctionList(filteredFunctions);
        } else {
            submitFunctionList(findMatchingFunctions(filteredFunctions, query));
        }
        updateSortLabel();
        updateFilterLabel();
    }

    private void applyFilterTo(List<FunctionEntry> list) {
        if (isDartMode) {
            switch (dartFilterMode) {
                case DFILTER_ALL:
                    break;
                case DFILTER_NAMED:
                    list.removeIf(f -> f.isAnonymous);
                    break;
                case DFILTER_UNNAMED:
                    list.removeIf(f -> !f.isAnonymous);
                    break;
                case DFILTER_ANONYMOUS:
                    list.removeIf(f -> !f.isAnonymousClosure);
                    break;
                default:
                    break;
            }
        } else {
            switch (filterMode) {
                case FILTER_ALL:
                    break;
                case FILTER_WITHOUT_PLT:
                    list.removeIf(f -> f.isPltStub);
                    break;
                case FILTER_WITH_SYMBOLS:
                    list.removeIf(f -> !f.hasSymbol || f.isPltStub);
                    break;
                case FILTER_WITHOUT_SYMBOLS:
                    list.removeIf(f -> f.hasSymbol || f.isPltStub);
                    break;
                case FILTER_PLT_STUBS:
                    list.removeIf(f -> !f.isPltStub);
                    break;
                default:
                    break;
            }
        }
    }

    private void applySort(List<FunctionEntry> list) {
        Comparator<FunctionEntry> c;
        switch (sortMode) {
            case SORT_NAME:
                c = Comparator.comparing(f -> f.name.toLowerCase(Locale.ROOT));
                break;
            case SORT_SIZE:
                c = Comparator.comparingLong(f -> f.size);
                break;
            case SORT_ADDRESS:
            default:
                c = Comparator.comparingLong(f -> f.va);
                break;
        }
        if (sortReverse) {
            c = c.reversed();
        }
        Collections.sort(list, c);
    }

    private void applySearchFilter(String query) {
        if (currentTab == TAB_STRUCTURE) {
            applyStructureSearch(query);
            return;
        }
        if (currentTab != TAB_FUNCTIONS) return;
        if (query == null || query.trim().isEmpty()) {
            submitFunctionList(filteredFunctions);
            return;
        }
        submitFunctionList(findMatchingFunctions(filteredFunctions, query));
    }

    private List<FunctionEntry> findMatchingFunctions(List<FunctionEntry> source, String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        String hexQ = q.startsWith("0x") ? q.substring(2) : q;
        List<FunctionEntry> out = new ArrayList<>();
        for (FunctionEntry f : source) {
            if (f.name != null && f.name.toLowerCase(Locale.ROOT).contains(q)) {
                out.add(f);
            } else if (f.rawName != null && f.rawName.toLowerCase(Locale.ROOT).contains(q)) {
                out.add(f);
            } else if (!hexQ.isEmpty()
                    && Long.toHexString(f.va).toLowerCase(Locale.ROOT).contains(hexQ)) {
                out.add(f);
            }
        }
        return out;
    }

    private void submitFunctionList(List<FunctionEntry> list) {
        if (functionAdapter == null || emptyView == null) return;
        functionAdapter.submit(list);
        boolean isEmpty = list == null || list.isEmpty();
        if (isEmpty) {
            if (allFunctions.isEmpty() && loading) {
                emptyView.setText(R.string.so_editor_functions_loading);
            } else if (allFunctions.isEmpty()) {
                emptyView.setText(R.string.so_editor_no_functions);
            } else {
                emptyView.setText(R.string.so_editor_no_matches);
            }
            emptyView.setVisibility(View.VISIBLE);
        } else {
            emptyView.setVisibility(View.GONE);
            if (functionRecycler != null) functionRecycler.scrollToPosition(0);
        }
    }

    final class FunctionAdapter extends RecyclerView.Adapter<FunctionAdapter.ViewHolder> {
        private List<FunctionEntry> items = new ArrayList<>();

        void submit(List<FunctionEntry> list) {
            items = list == null ? new ArrayList<>() : new ArrayList<>(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int onSurface = MaterialColors.getColor(SOEditorActivity.this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
            int onSurfaceVariant = MaterialColors.getColor(SOEditorActivity.this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

            LinearLayout row = new LinearLayout(SOEditorActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(56));
            row.setPadding(dp(16), dp(8), dp(16), dp(8));
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setBackground(ContextCompat.getDrawable(SOEditorActivity.this, R.drawable.bg_ripple));
            row.setClickable(true);
            row.setFocusable(true);

            ImageView icon = new ImageView(SOEditorActivity.this);
            icon.setImageResource(R.drawable.code_24px);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            DrawableCompat.setTint(icon.getDrawable(), onSurfaceVariant);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(24), dp(24));
            iconLp.setMarginEnd(dp(12));
            row.addView(icon, iconLp);

            LinearLayout textColumn = new LinearLayout(SOEditorActivity.this);
            textColumn.setOrientation(LinearLayout.VERTICAL);
            textColumn.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameView = new TextView(SOEditorActivity.this);
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            AppFont.bold(nameView);
            nameView.setTextColor(onSurface);
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.START);
            AppFont.applyTo(nameView);

            TextView subView = new TextView(SOEditorActivity.this);
            subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            subView.setTextColor(onSurfaceVariant);
            subView.setMaxLines(2);
            subView.setEllipsize(TextUtils.TruncateAt.END);
            subView.setPadding(0, dp(2), 0, 0);
            AppFont.applyTo(subView);

            textColumn.addView(nameView);
            textColumn.addView(subView);
            row.addView(textColumn);

            return new ViewHolder(row, icon, nameView, subView);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            if (position < 0 || position >= items.size()) return;
            FunctionEntry fe = items.get(position);
            String alias = getFunctionMeta("alias", fe.va);
            String displayName = (alias != null && !alias.isEmpty()) ? alias : fe.name;
            boolean bookmarked = "1".equals(getFunctionMeta("bm", fe.va));
            holder.nameView.setText(bookmarked ? ("★ " + displayName) : displayName);
            String base;
            if (isDart) {
                base = String.format(Locale.US, "VA %s · %d B",
                        formatHex(fe.va), fe.size);
                if (fe.library != null && !fe.library.isEmpty()) {
                    base += " · " + fe.library;
                }
            } else {
                base = String.format(Locale.US, "VA %s · %d B",
                        formatHex(fe.va), fe.size);
            }
            holder.subView.setText(base);
            holder.icon.setImageResource(isDart
                    ? R.drawable.ic_so_flutter
                    : R.drawable.code_24px);
            DrawableCompat.setTint(holder.icon.getDrawable(),
                    MaterialColors.getColor(SOEditorActivity.this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT));
            holder.itemView.setContentDescription(fe.name + ", " + base);
            holder.itemView.setOnClickListener(v -> openDisassemblyAt(fe));
            holder.itemView.setOnLongClickListener(v -> {
                showFunctionContextMenu(fe);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        final class ViewHolder extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView nameView;
            final TextView subView;

            ViewHolder(View itemView, ImageView icon, TextView nameView, TextView subView) {
                super(itemView);
                this.icon = icon;
                this.nameView = nameView;
                this.subView = subView;
            }
        }
    }

    // ---- Sort / Filter popup panels ----

    private static final class PanelRow {
        final String label;
        final int count;
        final boolean dividerAfter;
        final Runnable action;
        boolean selected;

        PanelRow(String label, int count, boolean dividerAfter, boolean selected, Runnable action) {
            this.label = label;
            this.count = count;
            this.dividerAfter = dividerAfter;
            this.selected = selected;
            this.action = action;
        }
    }

    private void showSortMenu() {
        Context overlay = new ContextThemeWrapper(this, R.style.AppTheme_PopupOverlay);
        int onSurface = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int onSurfaceVariant = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
        int colorPrimary = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorPrimary, Color.BLUE);
        int outline = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOutlineVariant, 0x22000000);

        LinearLayout panel = new LinearLayout(overlay);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorSurface, Color.WHITE));
        final PopupWindow[] popupRef = new PopupWindow[1];

        List<PanelRow> rows = new ArrayList<>();
        rows.add(new PanelRow(getString(R.string.so_editor_sort_address), -1,
                false, sortMode == SORT_ADDRESS, () -> sortMode = SORT_ADDRESS));
        rows.add(new PanelRow(getString(R.string.so_editor_sort_name), -1,
                false, sortMode == SORT_NAME, () -> sortMode = SORT_NAME));
        rows.add(new PanelRow(getString(R.string.so_editor_sort_size), -1,
                true, sortMode == SORT_SIZE, () -> sortMode = SORT_SIZE));
        for (PanelRow row : rows) {
            panel.addView(makeRadioPanelRow(overlay, row, onSurface, onSurfaceVariant,
                    colorPrimary, outline, popupRef, true));
        }
        appendCheckPanelRow(panel, overlay,
                getString(R.string.so_editor_sort_reverse), sortReverse,
                onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, () -> {
                    sortReverse = !sortReverse;
                    rebuildFunctionList();
                });
        if (hasDemangledFunctionNames()) {
            appendCheckPanelRow(panel, overlay,
                    getString(R.string.so_editor_sort_readable_names),
                    soEditorReadableNamesPref(),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, () -> {
                        boolean next = !soEditorReadableNamesPref();
                        setSoEditorReadableNamesPref(next);
                        applyFunctionNames();
                        rebuildFunctionList();
                    });
        }
        showAnchoredPanel(popupRef, panel, overlay, sortLabel, Gravity.START, dp(196));
    }

    private void showFilterMenu() {
        Context overlay = new ContextThemeWrapper(this, R.style.AppTheme_PopupOverlay);
        int onSurface = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int onSurfaceVariant = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
        int colorPrimary = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorPrimary, Color.BLUE);
        int outline = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOutlineVariant, 0x22000000);

        LinearLayout panel = new LinearLayout(overlay);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorSurface, Color.WHITE));
        final PopupWindow[] popupRef = new PopupWindow[1];

        int all = allFunctions.size();
        int withoutPlt = 0, withSymbols = 0, withoutSymbols = 0, pltStubs = 0;
        int named = 0, unnamed = 0, closures = 0;
        for (FunctionEntry f : allFunctions) {
            if (f.isPltStub) pltStubs++;
            else {
                withoutPlt++;
                if (f.hasSymbol) withSymbols++;
                else withoutSymbols++;
            }
            if (f.isAnonymous) unnamed++;
            else named++;
            if (f.isAnonymousClosure) closures++;
        }
        if (isDartMode) {
            panel.addView(makeRadioPanelRow(overlay, new PanelRow(
                    getString(R.string.so_editor_dfilter_all), all, false,
                    dartFilterMode == DFILTER_ALL, () -> dartFilterMode = DFILTER_ALL),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(overlay, new PanelRow(
                    getString(R.string.so_editor_dfilter_named), named, false,
                    dartFilterMode == DFILTER_NAMED, () -> dartFilterMode = DFILTER_NAMED),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(overlay, new PanelRow(
                    getString(R.string.so_editor_dfilter_unnamed), unnamed, false,
                    dartFilterMode == DFILTER_UNNAMED, () -> dartFilterMode = DFILTER_UNNAMED),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(overlay, new PanelRow(
                    getString(R.string.so_editor_dfilter_anonymous), closures, false,
                    dartFilterMode == DFILTER_ANONYMOUS, () -> dartFilterMode = DFILTER_ANONYMOUS),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
        } else {
            panel.addView(makeRadioPanelRow(overlay, new PanelRow(
                    getString(R.string.so_editor_filter_all), all, false,
                    filterMode == FILTER_ALL, () -> filterMode = FILTER_ALL),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(overlay, new PanelRow(
                    getString(R.string.so_editor_filter_without_plt), withoutPlt, true,
                    filterMode == FILTER_WITHOUT_PLT, () -> filterMode = FILTER_WITHOUT_PLT),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(overlay, new PanelRow(
                    getString(R.string.so_editor_filter_with_symbols), withSymbols, false,
                    filterMode == FILTER_WITH_SYMBOLS, () -> filterMode = FILTER_WITH_SYMBOLS),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(overlay, new PanelRow(
                    getString(R.string.so_editor_filter_without_symbols), withoutSymbols, false,
                    filterMode == FILTER_WITHOUT_SYMBOLS, () -> filterMode = FILTER_WITHOUT_SYMBOLS),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(overlay, new PanelRow(
                    getString(R.string.so_editor_filter_plt_stubs), pltStubs, false,
                    filterMode == FILTER_PLT_STUBS, () -> filterMode = FILTER_PLT_STUBS),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
        }
        showAnchoredPanel(popupRef, panel, overlay, filterLabel, Gravity.END, dp(280));
    }

    private View makeRadioPanelRow(Context overlay, PanelRow row, int onSurface,
                                   int onSurfaceVariant, int colorPrimary, int outline,
                                   PopupWindow[] popupRef, boolean closeOnPick) {
        LinearLayout item = new LinearLayout(overlay);
        item.setOrientation(LinearLayout.VERTICAL);
        LinearLayout line = new LinearLayout(overlay);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(48));
        line.setPadding(dp(16), dp(8), dp(12), dp(8));

        TextView label = new TextView(overlay);
        label.setText(row.label);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        label.setTextColor(onSurface);
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(label);
        line.addView(label);

        if (row.count >= 0) {
            TextView count = new TextView(overlay);
            count.setText(String.valueOf(row.count));
            count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            count.setTextColor(onSurfaceVariant);
            count.setPadding(0, 0, dp(12), 0);
            AppFont.applyTo(count);
            line.addView(count);
        }

        RadioButton radio = new RadioButton(overlay);
        radio.setClickable(false);
        radio.setFocusable(false);
        radio.setChecked(row.selected);
        radio.setButtonTintList(new ColorStateList(
                new int[][]{ {android.R.attr.state_checked}, {} },
                new int[]{colorPrimary, onSurfaceVariant}));
        line.addView(radio);

        line.setBackground(ContextCompat.getDrawable(overlay, R.drawable.bg_ripple));
        line.setClickable(true);
        line.setFocusable(true);
        line.setOnClickListener(v -> {
            row.action.run();
            rebuildFunctionList();
            if (closeOnPick && popupRef[0] != null) popupRef[0].dismiss();
        });
        item.addView(line);
        if (row.dividerAfter) {
            View div = new View(overlay);
            div.setBackgroundColor(outline);
            item.addView(div, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
        return item;
    }

    private void appendCheckPanelRow(LinearLayout panel, Context overlay, String labelText,
                                     boolean checked, int onSurface, int onSurfaceVariant,
                                     int colorPrimary, int outline, PopupWindow[] popupRef,
                                     Runnable onToggle) {
        LinearLayout line = new LinearLayout(overlay);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(48));
        line.setPadding(dp(16), dp(8), dp(12), dp(8));
        line.setBackground(ContextCompat.getDrawable(overlay, R.drawable.bg_ripple));
        line.setClickable(true);
        line.setFocusable(true);

        TextView label = new TextView(overlay);
        label.setText(labelText);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        label.setTextColor(onSurface);
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(label);
        line.addView(label);

        CheckBox check = new CheckBox(overlay);
        check.setClickable(false);
        check.setFocusable(false);
        check.setChecked(checked);
        check.setButtonTintList(new ColorStateList(
                new int[][]{ {android.R.attr.state_checked}, {} },
                new int[]{colorPrimary, onSurfaceVariant}));
        line.addView(check);
        line.setOnClickListener(v -> {
            onToggle.run();
            check.setChecked(!check.isChecked());
        });
        panel.addView(line);
    }

    private void showAnchoredPanel(PopupWindow[] popupRef, View content, Context overlay,
                                   View anchor, int gravity, int maxWidthPx) {
        if (anchor == null) return;
        PopupWindow popup = new PopupWindow(content,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(com.google.android.material.color.MaterialColors
                .getColor(overlay, com.google.android.material.R.attr.colorSurface, Color.WHITE)));
        popup.setOutsideTouchable(true);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            popup.setElevation(dp(8));
        }
        popupRef[0] = popup;
        int maxWidth = Math.min(maxWidthPx,
                getResources().getDisplayMetrics().widthPixels - dp(16));
        content.measure(View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int w = Math.min(content.getMeasuredWidth(), maxWidth);
        if (w <= 0) w = maxWidth;
        popup.setWidth(w);
        try {
            popup.showAsDropDown(anchor, 0, dp(4), gravity);
        } catch (Exception e) {
            popup.showAsDropDown(anchor);
        }
    }

    private void applyFunctionNames() {
        boolean readable = soEditorReadableNamesPref();
        for (FunctionEntry f : allFunctions) {
            boolean hasDemangled = f.demangledName != null && !f.demangledName.isEmpty()
                    && !f.demangledName.equals(f.rawName);
            f.name = (readable && hasDemangled) ? f.demangledName : f.rawName;
        }
    }

    private boolean hasDemangledFunctionNames() {
        for (FunctionEntry f : allFunctions) {
            if (f.demangledName != null && !f.demangledName.isEmpty()
                    && !f.demangledName.equals(f.rawName)) return true;
        }
        return false;
    }

    private void updateSortLabel() {
        String label;
        switch (sortMode) {
            case SORT_NAME: label = getString(R.string.so_editor_sort_name); break;
            case SORT_SIZE: label = getString(R.string.so_editor_sort_size); break;
            case SORT_ADDRESS:
            default: label = getString(R.string.so_editor_sort_address); break;
        }
        if (sortLabel != null) sortLabel.setText(label);
    }

    private void updateFilterLabel() {
        String label;
        if (isDartMode) {
            switch (dartFilterMode) {
                case DFILTER_NAMED: label = getString(R.string.so_editor_dfilter_named); break;
                case DFILTER_UNNAMED: label = getString(R.string.so_editor_dfilter_unnamed); break;
                case DFILTER_ANONYMOUS: label = getString(R.string.so_editor_dfilter_anonymous); break;
                case DFILTER_ALL:
                default: label = getString(R.string.so_editor_dfilter_all); break;
            }
        } else {
            switch (filterMode) {
                case FILTER_ALL: label = getString(R.string.so_editor_filter_all); break;
                case FILTER_WITH_SYMBOLS: label = getString(R.string.so_editor_filter_with_symbols); break;
                case FILTER_WITHOUT_SYMBOLS: label = getString(R.string.so_editor_filter_without_symbols); break;
                case FILTER_PLT_STUBS: label = getString(R.string.so_editor_filter_plt_stubs); break;
                case FILTER_WITHOUT_PLT:
                default: label = getString(R.string.so_editor_filter_without_plt); break;
            }
        }
        if (filterLabel != null) filterLabel.setText(label);
    }

    // ---- Navigation ----

    private void showFunctionContextMenu(FunctionEntry fe) {
        if (fe == null) return;
        boolean bookmarked = "1".equals(getFunctionMeta("bm", fe.va));
        String[] labels = new String[] {
                "Disassembly",
                "Decompile",
                "Control flow",
                "Find xrefs",
                "──────────",
                bookmarked ? "Remove bookmark" : "Add bookmark",
                "Add note",
                "Function alias",
                "Copy VA",
                "Copy OFF"
        };
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        String alias = getFunctionMeta("alias", fe.va);
        b.setTitle((alias != null && !alias.isEmpty()) ? alias : fe.name);
        b.setItems(labels, (d, which) -> {
            d.dismiss();
            switch (which) {
                case 0: openFunctionDetail(fe, FunctionDetailActivity.TAB_DISASSEMBLY, false); break;
                case 1: openFunctionDetail(fe, FunctionDetailActivity.TAB_DECOMPILE, false); break;
                case 2: openFunctionDetail(fe, FunctionDetailActivity.TAB_CONTROL_FLOW, false); break;
                case 3: openFunctionDetail(fe, FunctionDetailActivity.TAB_DISASSEMBLY, true); break;
                case 5:
                    setFunctionMeta("bm", fe.va, bookmarked ? "" : "1");
                    if (functionAdapter != null) functionAdapter.notifyDataSetChanged();
                    MpFeedback.show(this, bookmarked ? "Bookmark removed" : "Bookmark added", null);
                    break;
                case 6: showFunctionMetaInputDialog(fe, "note", "Add note", "Note for " + formatHex(fe.va)); break;
                case 7: showFunctionMetaInputDialog(fe, "alias", "Function alias", "Custom name"); break;
                case 8:
                    copyTextToClipboard("0x" + Long.toHexString(fe.va).toUpperCase(Locale.US), "VA");
                    break;
                case 9:
                    copyTextToClipboard("0x" + Long.toHexString(fe.fileOffset).toUpperCase(Locale.US), "OFF");
                    break;
                default:
                    break;
            }
        });
        b.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        showDialog(b);
    }

    private void showFunctionMetaInputDialog(FunctionEntry fe, String kind, String title, String hint) {
        String existing = getFunctionMeta(kind, fe.va);
        com.google.android.material.textfield.TextInputLayout field = new com.google.android.material.textfield.TextInputLayout(this);
        field.setHint(hint);
        com.google.android.material.textfield.TextInputEditText et = new com.google.android.material.textfield.TextInputEditText(this);
        et.setText(existing);
        field.addView(et);
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(title);
        b.setView(field);
        b.setPositiveButton(android.R.string.ok, (d, w) -> {
            String val = field.getEditText() != null ? field.getEditText().getText().toString().trim() : "";
            setFunctionMeta(kind, fe.va, val);
            if (functionAdapter != null) functionAdapter.notifyDataSetChanged();
            MpFeedback.show(this, val.isEmpty() ? "Cleared" : "Saved", null);
        });
        b.setNegativeButton(android.R.string.cancel, (d, w) -> d.dismiss());
        showDialog(b);
    }

    String getFunctionMeta(String kind, long va) {
        if (soPath == null) return "";
        return getSharedPreferences("so_editor_fn_meta", MODE_PRIVATE)
                .getString(kind + ":" + soPath + ":" + va, "");
    }

    void setFunctionMeta(String kind, long va, String value) {
        if (soPath == null) return;
        android.content.SharedPreferences.Editor ed =
                getSharedPreferences("so_editor_fn_meta", MODE_PRIVATE).edit();
        String key = kind + ":" + soPath + ":" + va;
        if (value == null || value.isEmpty()) ed.remove(key);
        else ed.putString(key, value);
        ed.apply();
    }

    private void copyTextToClipboard(String text, String label) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            MpFeedback.show(this, label + " copied: " + text, null);
        }
    }

    private void openDisassemblyAt(FunctionEntry fe) {
        openFunctionDetail(fe, FunctionDetailActivity.TAB_DISASSEMBLY, false);
    }

    void openFunctionDetail(FunctionEntry fe, int initialTab, boolean openXrefs) {
        if (soPath == null || fe == null) return;
        String alias = getFunctionMeta("alias", fe.va);
        String nameToPass = (alias != null && !alias.isEmpty()) ? alias : fe.name;
        Intent intent = new Intent(this, FunctionDetailActivity.class)
                .putExtra(FunctionDetailActivity.EXTRA_SO_PATH, soPath)
                .putExtra(FunctionDetailActivity.EXTRA_ORIGINAL_PATH,
                        (originalPath != null) ? originalPath : soPath)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_VA, fe.va)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_NAME, nameToPass)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_RAW_NAME, fe.rawName)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_DEMANGLED, fe.demangledName)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_LIBRARY, fe.library)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_SIZE, fe.size)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_OFFSET, fe.fileOffset)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_BIND, fe.bindName)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_ARM32, fe.isArm32)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_THUMB, fe.isThumb)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_HAS_SYMBOL, fe.hasSymbol)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_IS_DART, fe.isDart)
                .putExtra(FunctionDetailActivity.EXTRA_INITIAL_TAB, initialTab)
                .putExtra(FunctionDetailActivity.EXTRA_OPEN_XREFS, openXrefs);
        putWritebackMetadata(intent);
        try {
            startActivity(intent);
        } catch (Exception e) {
            MpFeedback.show(this, Exceptions.briefMessage(e), null);
        }
    }

    private void putWritebackMetadata(Intent intent) {
        if (zipFilePath != null) {
            intent.putExtra("zipFilePath", zipFilePath);
            intent.putExtra("zf", zipFilePath);
        }
        if (zipEntryPath != null) {
            intent.putExtra("zipEntryPath", zipEntryPath);
        }
        if (originalPath != null && !originalPath.equals(soPath)) {
            intent.putExtra("rootOriginalPath", originalPath);
        }
    }

    // ---- Formatting / utils ----

    String formatHex(long v) {
        return String.format(Locale.US, "%08X", v & 0xFFFFFFFFL);
    }


    int dp(int d) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, d, getResources().getDisplayMetrics()));
    }

    // ========================================================================
    // Structure tab: lazy ELF structure data, Extra section, patch queue
    // ========================================================================


    final ElfPatchQueue patchQueue = new ElfPatchQueue();
    // String tab state moved to SOEditorStringsTab (W-13 P1); Dart cache stays (parseElf writes it).
    volatile List<DartObjectPool.DartStringEntry> cachedDartStrings = null;

    public static final class StringEntry {
        public String text;
        public String textLower;
        public String subtitle;
        public String addrHexLower;
        public long va;
        public long offset;
        public int size;
        public String section;
        public String encoding;
        public String tag;
        public int score;
        public int poolCount;
        public int indirectCount;
        public boolean hasVa;

        static StringEntry ofDartEntry(DartObjectPool.DartStringEntry de) {
            StringEntry se = new StringEntry();
            se.text = de.value;
            se.textLower = de.value.toLowerCase(Locale.ROOT);
            se.offset = de.fileOffset >= 0 ? de.fileOffset : de.refId;
            se.va = de.va;
            se.hasVa = de.va >= 0;
            se.size = de.byteLength;
            se.section = de.isVm ? "dart_vm" : "dart_iso";
            se.encoding = de.isTwoByte ? "utf16le" : "onebyte";
            se.poolCount = de.directPoolOffsets.length;
            se.indirectCount = de.indirectPoolCount;
            se.tag = MultiEncodingStringScanner.classifyTag(de.value);
            se.score = MultiEncodingStringScanner.scoreString(
                    de.value, se.poolCount > 0 || se.indirectCount > 0, false);
            long displayAddr = se.hasVa ? se.va : se.offset;
            se.addrHexLower = Long.toHexString(displayAddr);
            StringBuilder sub = new StringBuilder();
            sub.append(se.hasVa ? "VA " : "OFF ")
               .append(String.format(Locale.US, "%08X", displayAddr & 0xFFFFFFFFL))
               .append(" · ").append(se.size).append(" B")
               .append(" · ").append(se.section)
               .append(" · ").append(se.encoding);
            if (se.poolCount > 0) {
                sub.append(" · pool=").append(se.poolCount);
            } else if (se.indirectCount > 0) {
                sub.append(" · indirect=").append(se.indirectCount);
                if (!de.indirectOwner.isEmpty()) sub.append(" (").append(de.indirectOwner).append(')');
            }
            if (!MultiEncodingStringScanner.TAG_TEXT.equals(se.tag)) {
                sub.append(" · ").append(se.tag);
            }
            se.subtitle = sub.toString();
            return se;
        }

        static StringEntry ofHit(MultiEncodingStringScanner.Hit h) {
            StringEntry se = new StringEntry();
            se.text = h.text;
            se.textLower = h.text.toLowerCase(Locale.ROOT);
            se.offset = h.fileOffset;
            se.va = h.hasVa ? h.va : -1;
            se.hasVa = h.hasVa;
            se.size = h.byteLength;
            se.section = h.section;
            se.encoding = h.encoding;
            se.tag = h.tag;
            se.score = h.score;
            long displayAddr = se.hasVa ? se.va : se.offset;
            se.addrHexLower = Long.toHexString(displayAddr);
            StringBuilder sub = new StringBuilder();
            sub.append(se.hasVa ? "VA " : "OFF ")
               .append(String.format(Locale.US, "%08X", displayAddr & 0xFFFFFFFFL))
               .append(" · ").append(se.size).append(" B")
               .append(" · ").append(se.section)
               .append(" · ").append(se.encoding);
            if (!MultiEncodingStringScanner.TAG_TEXT.equals(se.tag)) {
                sub.append(" · ").append(se.tag);
            }
            se.subtitle = sub.toString();
            return se;
        }
    }
}
