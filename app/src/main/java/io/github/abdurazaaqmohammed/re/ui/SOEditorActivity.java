package io.github.abdurazaaqmohammed.re.ui;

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
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Function;
import io.github.abdurazaaqmohammed.re.arm64.ArmFunctionDiscovery;
import io.github.abdurazaaqmohammed.re.dart.DartAotParser;
import io.github.abdurazaaqmohammed.re.dart.DartObjectPool;
import io.github.abdurazaaqmohammed.re.strings.MultiEncodingStringScanner;
import io.github.abdurazaaqmohammed.re.dart.DartFunctionInfo;
import io.github.abdurazaaqmohammed.re.elf.ElfCacheStore;
import io.github.abdurazaaqmohammed.re.elf.ElfPatch;
import io.github.abdurazaaqmohammed.re.elf.ElfPatchQueue;
import io.github.abdurazaaqmohammed.re.elf.ElfSavePipeline;
import io.github.abdurazaaqmohammed.re.elf.ElfStructureData;
import io.github.abdurazaaqmohammed.re.elf.ElfStructureReader;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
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
    private Intent pendingEditResult;
    private long pendingFunctionAddress = -1L;

    private static final int TAB_STRUCTURE = 0;
    private static final int TAB_FUNCTIONS = 1;
    private static final int TAB_STRINGS = 2;
    private static final int TAB_SEARCH = 3;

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
    private LinearLayout body;
    private ScrollView scrollView;
    private LinearLayout bottomBar;
    private ImageButton saveBtn;
    private LinearLayout searchBar;
    private TextView metadataBar;
    private AppCompatEditText searchInput;
    private LinearLayout filterToolbar;
    private TextView sortLabel;
    private TextView filterLabel;

    private String soPath;
    private String originalPath;
    private String zipFilePath;
    private String zipEntryPath;
    private String fileName;

    private ElfParser elf;
    private boolean loaded;
    private boolean loading;

    private boolean isDart;

    // Parsed function data
    private List<FunctionEntry> allFunctions = new ArrayList<>();
    private List<FunctionEntry> filteredFunctions = new ArrayList<>();

    // Sort state
    private int sortMode = SORT_ADDRESS;
    private boolean sortReverse = true;

    // Filter state
    private boolean isDartMode = false;
    private int filterMode = FILTER_WITHOUT_PLT;   // native default
    private int dartFilterMode = DFILTER_ALL;       // dart default

    // UI
    private RecyclerView functionRecycler;
    private FunctionAdapter functionAdapter;
    private FrameLayout functionPane;
    private TextView emptyView;

    private int currentTab = TAB_STRUCTURE;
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
        if (showExtra != extraVisible) {
            extraVisible = showExtra;
            if (structureBuilt && currentTab == TAB_STRUCTURE && structureListContainer != null) {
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
        title.setTypeface(null, Typeface.BOLD);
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
        sortLabel.setTypeface(null, Typeface.BOLD);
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
        filterLabel.setTypeface(null, Typeface.BOLD);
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
        dataText.setTypeface(null, Typeface.BOLD);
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
        if (!showStructure) structureSearchQuery = "";
        if (searchInput != null && searchInput.length() > 0) {
            searchInput.setText("");
        }

        if (scrollView != null) {
            scrollView.setVisibility((showFunctions || showStrings) ? View.GONE : View.VISIBLE);
        }
        if (functionPane != null) {
            functionPane.setVisibility(showFunctions ? View.VISIBLE : View.GONE);
        }
        if (stringPane != null) {
            stringPane.setVisibility(showStrings ? View.VISIBLE : View.GONE);
        }
        emptyView.setVisibility(View.GONE);
        filterToolbar.setVisibility(showFunctions ? View.VISIBLE : View.GONE);
        topDividerVisible(showFunctions);
        bottomDividerVisible(showFunctions);

        if (stringEmptyView != null) {
            stringEmptyView.setVisibility(View.GONE);
        }
        if (stringFilterToolbar != null) {
            stringFilterToolbar.setVisibility(showStrings ? View.VISIBLE : View.GONE);
        }

        if (searchTriggerBar != null) {
            searchTriggerBar.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (searchTriggerDiv != null) {
            searchTriggerDiv.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (searchStatusBar != null) {
            searchStatusBar.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (searchStatusDiv != null) {
            searchStatusDiv.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (searchResultsContainer != null) {
            searchResultsContainer.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (searchEmptyView != null) {
            searchEmptyView.setVisibility(View.GONE);
        }
        if (searchProgress != null && !showSearch) {
            searchProgress.setVisibility(View.GONE);
        }

        if (structureListContainer != null) {
            structureListContainer.setVisibility(showStructure ? View.VISIBLE : View.GONE);
        }
        if (structureEmptyView != null) {
            structureEmptyView.setVisibility(View.GONE);
        }

        if (showFunctions) {
            rebuildFunctionList();
        } else if (showStrings) {
            buildStringTabUi();
            if (stringPane != null) {
                stringPane.setVisibility(View.VISIBLE);
            }
            if (!stringsBuilt && elf != null) {
                stringsBuilt = true;
                extractStrings();
            } else if (stringsBuilt && !stringsScanning) {
                rebuildStringList();
            }
        } else if (showSearch) {
            buildSearchTabUi();
            if (searchTriggerBar != null) searchTriggerBar.setVisibility(View.VISIBLE);
            if (searchTriggerDiv != null) searchTriggerDiv.setVisibility(View.VISIBLE);
            if (searchStatusBar != null) searchStatusBar.setVisibility(View.VISIBLE);
            if (searchStatusDiv != null) searchStatusDiv.setVisibility(View.VISIBLE);
            refreshSearchStatus();
            if (filteredSearchResults.isEmpty() && (currentSearchQuery == null || currentSearchQuery.isEmpty())) {
                if (searchResultsContainer != null) searchResultsContainer.setVisibility(View.GONE);
                if (searchEmptyView != null) {
                    searchEmptyView.setText(getString(R.string.so_editor_search_empty));
                    searchEmptyView.setVisibility(View.VISIBLE);
                }
            } else {
                renderSearchResults(filteredSearchResults);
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

    // ========================================================================
    // String tab UI (additive feature)
    // ========================================================================

    private void buildStringTabUi() {
        if (stringUiBuilt) return;
        stringUiBuilt = true;
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        // Pinned pane for the Strings tab (fixed header + virtualized RecyclerView).
        stringPane = new LinearLayout(this);
        stringPane.setOrientation(LinearLayout.VERTICAL);
        stringPane.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- Search bar ----
        LinearLayout searchBar = new LinearLayout(this);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceVariant, Color.TRANSPARENT));
        searchBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        searchBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageButton searchIcon = new ImageButton(this);
        searchIcon.setImageResource(R.drawable.baseline_search_24);
        searchIcon.setContentDescription(getString(R.string.cd_search));
        searchIcon.setBackground(null);
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        siLp.gravity = Gravity.CENTER_VERTICAL;
        siLp.setMarginEnd(dp(4));
        searchIcon.setLayoutParams(siLp);
        DrawableCompat.setTint(searchIcon.getDrawable(), onSurfaceVariant);

        ImageButton searchModeButton = new ImageButton(this);
        searchModeButton.setImageResource(R.drawable.arrow_drop_down_24px);
        searchModeButton.setContentDescription("Search filter mode");
        searchModeButton.setBackground(null);
        LinearLayout.LayoutParams smLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        smLp.gravity = Gravity.CENTER_VERTICAL;
        smLp.setMarginEnd(dp(8));
        searchModeButton.setLayoutParams(smLp);
        DrawableCompat.setTint(searchModeButton.getDrawable(), onSurfaceVariant);

        stringSearchInput = new AppCompatEditText(this);
        stringSearchInput.setHint(getString(R.string.so_editor_strings_search_hint));
        stringSearchInput.setHintTextColor(onSurfaceVariant);
        stringSearchInput.setTextColor(onSurface);
        stringSearchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        stringSearchInput.setSingleLine(true);
        stringSearchInput.setBackground(null);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inputLp.gravity = Gravity.CENTER_VERTICAL;
        inputLp.setMarginEnd(dp(4));
        stringSearchInput.setLayoutParams(inputLp);
        AppFont.applyTo(stringSearchInput);

        stringSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                scheduleStringSearch(s == null ? "" : s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        searchBar.addView(searchIcon);
        searchBar.addView(searchModeButton);
        searchBar.addView(stringSearchInput);
        stringPane.addView(searchBar);

        View topDiv = new View(this);
        topDiv.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        topDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        stringPane.addView(topDiv);

        // ---- Filter & Sort Toolbar Row ----
        stringFilterToolbar = new LinearLayout(this);
        stringFilterToolbar.setOrientation(LinearLayout.HORIZONTAL);
        stringFilterToolbar.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        stringFilterToolbar.setPadding(dp(12), dp(8), dp(12), dp(8));
        stringFilterToolbar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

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
        sortIcon.setOnClickListener(v -> showStringSortMenu());
        LinearLayout.LayoutParams si2 = new LinearLayout.LayoutParams(dp(36), dp(36));
        si2.setMarginEnd(dp(6));
        sortIcon.setLayoutParams(si2);
        DrawableCompat.setTint(sortIcon.getDrawable(), onSurfaceVariant);

        stringSortLabel = new TextView(this);
        stringSortLabel.setText(getString(R.string.so_editor_sort_address));
        stringSortLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        stringSortLabel.setTypeface(null, Typeface.BOLD);
        stringSortLabel.setTextColor(onSurface);
        stringSortLabel.setPadding(dp(4), 0, dp(4), 0);
        AppFont.applyTo(stringSortLabel);
        stringSortLabel.setClickable(true);
        stringSortLabel.setFocusable(true);
        stringSortLabel.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        stringSortLabel.setOnClickListener(v -> showStringSortMenu());

        sortRow.addView(sortIcon);
        sortRow.addView(stringSortLabel);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, dp(1), 1f));

        // Right: filter dropdown
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);

        stringFilterLabel = new TextView(this);
        stringFilterLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        stringFilterLabel.setTypeface(null, Typeface.BOLD);
        stringFilterLabel.setTextColor(onSurface);
        stringFilterLabel.setPadding(dp(4), 0, dp(4), 0);
        AppFont.applyTo(stringFilterLabel);
        stringFilterLabel.setClickable(true);
        stringFilterLabel.setFocusable(true);
        stringFilterLabel.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        stringFilterLabel.setOnClickListener(v -> showStringFilterMenu());

        ImageButton filterIcon = new ImageButton(this);
        filterIcon.setImageResource(R.drawable.arrow_drop_down_24px);
        filterIcon.setContentDescription(getString(R.string.so_editor_filter_title));
        filterIcon.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        filterIcon.setClickable(true);
        filterIcon.setFocusable(true);
        filterIcon.setOnClickListener(v -> showStringFilterMenu());
        LinearLayout.LayoutParams fi2 = new LinearLayout.LayoutParams(dp(36), dp(36));
        fi2.setMarginStart(dp(6));
        filterIcon.setLayoutParams(fi2);
        DrawableCompat.setTint(filterIcon.getDrawable(), onSurfaceVariant);

        filterRow.addView(stringFilterLabel);
        filterRow.addView(filterIcon);

        stringFilterToolbar.addView(sortRow);
        stringFilterToolbar.addView(spacer);
        stringFilterToolbar.addView(filterRow);
        stringPane.addView(stringFilterToolbar);

        View bottomDiv = new View(this);
        bottomDiv.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        bottomDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        stringPane.addView(bottomDiv);

        updateStringFilterLabel();

        // ---- Virtualized RecyclerView + empty/loading overlay ----
        FrameLayout listHost = new FrameLayout(this);
        listHost.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        stringRecycler = new RecyclerView(this);
        stringRecycler.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        stringRecycler.setLayoutManager(new LinearLayoutManager(this));
        stringRecycler.setHasFixedSize(true);
        stringRecycler.setItemViewCacheSize(24);
        stringRecycler.setItemAnimator(null);
        stringAdapter = new StringAdapter(onSurface, onSurfaceVariant);
        stringRecycler.setAdapter(stringAdapter);
        listHost.addView(stringRecycler);

        stringEmptyView = new TextView(this);
        stringEmptyView.setText("Scanning strings...");
        stringEmptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        stringEmptyView.setTextColor(onSurfaceVariant);
        stringEmptyView.setGravity(Gravity.CENTER);
        stringEmptyView.setPadding(0, dp(48), 0, dp(48));
        AppFont.applyTo(stringEmptyView);
        stringEmptyView.setVisibility(View.GONE);
        FrameLayout.LayoutParams emptyLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        emptyLp.gravity = Gravity.CENTER;
        listHost.addView(stringEmptyView, emptyLp);

        stringPane.addView(listHost);
        stringPane.setVisibility(View.GONE);

        // Insert right after functionPane inside the root vertical LinearLayout.
        ViewGroup root = (ViewGroup) functionPane.getParent();
        if (root != null) {
            int idx = root.indexOfChild(functionPane);
            root.addView(stringPane, idx >= 0 ? idx + 1 : root.getChildCount());
        }
    }

    private void extractStrings() {
        if (soPath == null) return;
        final String path = soPath;
        stringsScanning = true;

        // Phase 1: show ALL cached Dart snapshot strings (isolate + VM + direct/indirect pool provenance).
        final List<DartObjectPool.DartStringEntry> dartCached = cachedDartStrings;
        if (dartCached != null && !dartCached.isEmpty()) {
            List<StringEntry> initial = new ArrayList<>(dartCached.size());
            for (int i = 0; i < dartCached.size(); i++) {
                initial.add(StringEntry.ofDartEntry(dartCached.get(i)));
            }
            allStrings = initial;
            filteredStrings = new ArrayList<>(initial);
            applyStringFilterTo(filteredStrings);
            applyStringSort(filteredStrings);
            renderStringList(filteredStrings);
        } else if (stringEmptyView != null) {
            stringEmptyView.setText("Scanning strings...");
            stringEmptyView.setVisibility(View.VISIBLE);
        }

        // Phase 2: stream string-bearing ELF sections with strict multi-encoding scanner (UTF-8 / UTF-16LE / ASCII).
        AppExecutors.io().execute(() -> {
            List<StringEntry> strings = new ArrayList<>(
                    dartCached != null ? Math.min(STRING_CAP, dartCached.size() + 2048) : 4096);
            java.util.HashSet<String> seenDart = new java.util.HashSet<>(
                    dartCached != null ? dartCached.size() : 16);
            if (dartCached != null && !dartCached.isEmpty()) {
                for (int i = 0; i < dartCached.size() && strings.size() < STRING_CAP; i++) {
                    DartObjectPool.DartStringEntry de = dartCached.get(i);
                    strings.add(StringEntry.ofDartEntry(de));
                    if (!de.value.isEmpty()) seenDart.add(de.value);
                }
            }

            try (RandomAccessFile localRaf = new RandomAccessFile(new File(path), "r");
                 ElfParser localElf = new ElfParser(localRaf)) {
                // Fallback only if Dart strings were not cached during parseElf.
                if (isDart && (dartCached == null || dartCached.isEmpty())) {
                    try {
                        DartAotParser.ParseResult dr = DartAotParser.parse(localRaf, localElf);
                        if (dr.supported && dr.objectPool != null) {
                            List<DartObjectPool.DartStringEntry> allDart = dr.objectPool.allStrings();
                            cachedDartStrings = allDart;
                            for (int i = 0; i < allDart.size() && strings.size() < STRING_CAP; i++) {
                                DartObjectPool.DartStringEntry de = allDart.get(i);
                                strings.add(StringEntry.ofDartEntry(de));
                                if (!de.value.isEmpty()) seenDart.add(de.value);
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }

                FileChannel channel = localRaf.getChannel();
                ElfParser.Section[] sections = localElf.sections();
                for (ElfParser.Section sec : sections) {
                    if (strings.size() >= STRING_CAP) break;
                    if (sec.name == null || sec.size <= 0) continue;
                    String name = sec.name;
                    if (!name.equals(".dynstr") && !name.equals(".rodata")
                            && !name.equals(".comment") && !name.equals(".data")
                            && !name.equals(".data.rel.ro") && !name.equals(".shstrtab")) {
                        continue;
                    }
                    int remaining = STRING_CAP - strings.size();
                    List<MultiEncodingStringScanner.Hit> hits = MultiEncodingStringScanner.scanSection(
                            channel, sec.offset, sec.addr, sec.size, name,
                            STRING_MIN_LEN, remaining, STRING_SECTION_MAX_BYTES);
                    for (int i = 0; i < hits.size() && strings.size() < STRING_CAP; i++) {
                        MultiEncodingStringScanner.Hit h = hits.get(i);
                        // Avoid duplicating Dart snapshot strings already shown with richer pool metadata.
                        if (isDart && seenDart.contains(h.text)) continue;
                        strings.add(StringEntry.ofHit(h));
                    }
                }

                // Pre-filter and sort off the UI thread so the main thread only binds visible rows.
                final List<StringEntry> sorted = new ArrayList<>(strings);
                applyStringFilterTo(sorted);
                applyStringSort(sorted);
                final List<StringEntry> allResult = strings;

                AppExecutors.runOnUiIfAlive(this, () -> {
                    stringsScanning = false;
                    allStrings = allResult;
                    filteredStrings = sorted;
                    String q = stringSearchInput != null && stringSearchInput.getText() != null
                            ? stringSearchInput.getText().toString() : "";
                    if (!q.isEmpty()) {
                        scheduleStringSearch(q);
                    } else {
                        renderStringList(filteredStrings);
                    }
                    updateStringFilterLabel();
                });
            } catch (Exception e) {
                final String msg = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    stringsScanning = false;
                    if (allStrings.isEmpty() && stringEmptyView != null) {
                        stringEmptyView.setText(getString(R.string.so_editor_no_strings));
                        stringEmptyView.setVisibility(View.VISIBLE);
                    }
                    MpFeedback.show(this, getString(R.string.so_editor_error_parse) + ": " + msg, null);
                });
            }
        });
    }

    private void rebuildStringList() {
        final int gen = stringQueryGen.incrementAndGet();
        final List<StringEntry> snapshot = new ArrayList<>(allStrings);
        final int mode = sstrFilterMode;
        final int sort = sstrSortMode;
        final boolean reverse = sstrSortReverse;
        final String query = stringSearchInput != null && stringSearchInput.getText() != null
                ? stringSearchInput.getText().toString() : "";
        AppExecutors.io().execute(() -> {
            applyStringFilterToMode(snapshot, mode);
            applyStringSortMode(snapshot, sort, reverse);
            List<StringEntry> display = query.isEmpty() ? snapshot : filterStringsByQuery(snapshot, query);
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (gen != stringQueryGen.get()) return;
                filteredStrings = snapshot;
                renderStringList(display);
                updateStringFilterLabel();
            });
        });
    }

    private void applyStringFilterTo(List<StringEntry> list) {
        applyStringFilterToMode(list, sstrFilterMode);
    }

    private static void applyStringFilterToMode(List<StringEntry> list, int mode) {
        SOEditorFormatHelper.applyStringFilterToMode(list, mode);
    }

    private void applyStringSort(List<StringEntry> list) {
        applyStringSortMode(list, sstrSortMode, sstrSortReverse);
    }

    private static void applyStringSortMode(List<StringEntry> list, int sortMode, boolean reverse) {
        SOEditorFormatHelper.applyStringSortMode(list, sortMode, reverse);
    }

    private void scheduleStringSearch(String query) {
        if (pendingStringSearch != null) {
            stringUiHandler.removeCallbacks(pendingStringSearch);
        }
        pendingStringSearch = () -> applyStringSearchFilter(query);
        stringUiHandler.postDelayed(pendingStringSearch, query.isEmpty() ? 0 : 120);
    }

    private void applyStringSearchFilter(String query) {
        final int gen = stringQueryGen.incrementAndGet();
        if (query == null || query.isEmpty()) {
            renderStringList(filteredStrings);
            return;
        }
        final List<StringEntry> base = new ArrayList<>(filteredStrings);
        AppExecutors.io().execute(() -> {
            List<StringEntry> out = filterStringsByQuery(base, query);
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (gen != stringQueryGen.get()) return;
                renderStringList(out);
            });
        });
    }

    private static List<StringEntry> filterStringsByQuery(List<StringEntry> base, String query) {
        return SOEditorFormatHelper.filterStringsByQuery(base, query);
    }

    private void renderStringList(List<StringEntry> list) {
        if (stringAdapter != null) {
            stringAdapter.submit(list);
        }
        if (stringEmptyView != null) {
            if (list.isEmpty()) {
                stringEmptyView.setVisibility(View.VISIBLE);
                stringEmptyView.setText(stringsScanning && allStrings.isEmpty()
                        ? "Scanning strings..." : getString(R.string.so_editor_no_strings));
            } else {
                stringEmptyView.setVisibility(View.GONE);
            }
        }
    }

    private final class StringAdapter extends RecyclerView.Adapter<StringAdapter.VH> {
        private List<StringEntry> items = Collections.emptyList();
        private final int onSurface;
        private final int onSurfaceVariant;
        private final int padH;
        private final int padV;

        StringAdapter(int onSurface, int onSurfaceVariant) {
            this.onSurface = onSurface;
            this.onSurfaceVariant = onSurfaceVariant;
            this.padH = dp(16);
            this.padV = dp(10);
        }

        void submit(List<StringEntry> list) {
            this.items = list != null ? list : Collections.emptyList();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(padH, padV, padH, padV);
            row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            row.setBackground(ContextCompat.getDrawable(parent.getContext(), R.drawable.bg_ripple));
            row.setClickable(true);
            row.setFocusable(true);
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView tvText = new TextView(parent.getContext());
            tvText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tvText.setTypeface(Typeface.MONOSPACE);
            tvText.setTextColor(onSurface);
            tvText.setSingleLine(true);
            tvText.setEllipsize(TextUtils.TruncateAt.END);
            tvText.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            AppFont.applyTo(tvText);

            TextView tvSub = new TextView(parent.getContext());
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tvSub.setTextColor(onSurfaceVariant);
            tvSub.setSingleLine(true);
            tvSub.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            AppFont.applyTo(tvSub);

            row.addView(tvText);
            row.addView(tvSub);
            return new VH(row, tvText, tvSub);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            StringEntry se = items.get(position);
            holder.tvText.setText(se.text);
            holder.tvSub.setText(se.subtitle);
            holder.bound = se;
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        final class VH extends RecyclerView.ViewHolder {
            final TextView tvText;
            final TextView tvSub;
            StringEntry bound;

            VH(LinearLayout row, TextView tvText, TextView tvSub) {
                super(row);
                this.tvText = tvText;
                this.tvSub = tvSub;
                row.setOnClickListener(v -> {
                    if (bound != null) showXrefsSheet(bound);
                });
            }
        }
    }

    private void updateStringFilterLabel() {
        String label;
        switch (sstrFilterMode) {
            case SSTR_FILTER_ALL: label = getString(R.string.so_editor_strings_filter_all); break;
            case SSTR_FILTER_WITH_VA: label = getString(R.string.so_editor_strings_filter_with_va); break;
            case SSTR_FILTER_OFF_ONLY: label = getString(R.string.so_editor_strings_filter_off_only); break;
            default: label = getString(R.string.so_editor_strings_filter_all); break;
        }
        stringFilterLabel.setText(label + "  v");

        String sortLabel;
        switch (sstrSortMode) {
            case SSTR_SORT_ADDRESS: sortLabel = getString(R.string.so_editor_sort_address); break;
            case SSTR_SORT_CONTENT: sortLabel = getString(R.string.so_editor_strings_sort_content); break;
            case SSTR_SORT_SIZE: sortLabel = getString(R.string.so_editor_strings_sort_size); break;
            default: sortLabel = getString(R.string.so_editor_sort_address); break;
        }
        stringSortLabel.setText(sortLabel);
    }

    // ---- String sort / filter popup menus ----

    private void showStringSortMenu() {
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        List<String> items = new ArrayList<>();
        items.add(getString(R.string.so_editor_sort_address));
        items.add(getString(R.string.so_editor_strings_sort_content));
        items.add(getString(R.string.so_editor_strings_sort_size));

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        builder.setTitle(getString(R.string.so_editor_strings_sort_title));
        int checked = sstrSortMode;
        String[] arr = items.toArray(new String[0]);
        builder.setSingleChoiceItems(arr, checked, (d, which) -> {
            sstrSortMode = which;
            d.dismiss();
            rebuildStringList();
        });
        builder.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        showDialog(builder);
    }

    private void showStringFilterMenu() {
        List<String> items = new ArrayList<>();
        items.add(getString(R.string.so_editor_strings_filter_all));
        items.add(getString(R.string.so_editor_strings_filter_with_va));
        items.add(getString(R.string.so_editor_strings_filter_off_only));

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        builder.setTitle(R.string.filter_strings);
        int checked = sstrFilterMode;
        String[] arr = items.toArray(new String[0]);
        builder.setSingleChoiceItems(arr, checked, (d, which) -> {
            sstrFilterMode = which;
            d.dismiss();
            rebuildStringList();
        });
        builder.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        showDialog(builder);
    }

    // ========================================================================
    // Xrefs bottom sheet (additive feature)
    // ========================================================================

    private void showXrefsSheet(StringEntry se) {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(16), dp(16), dp(16));

        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int colorPrimary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);

        TextView sheetTitle = new TextView(this);
        sheetTitle.setText(se.text);
        sheetTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        sheetTitle.setTypeface(null, Typeface.BOLD);
        sheetTitle.setTextColor(onSurface);
        AppFont.applyTo(sheetTitle);
        header.addView(sheetTitle);

        TextView sheetSub = new TextView(this);
        sheetSub.setText(String.format(Locale.US, "Find xrefs · %s",
                se.hasVa ? String.format(Locale.US, "VA %08X", se.va & 0xFFFFFFFFL)
                        : String.format(Locale.US, "OFF %08X", se.offset & 0xFFFFFFFFL)));
        sheetSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sheetSub.setTextColor(onSurfaceVariant);
        AppFont.applyTo(sheetSub);
        header.addView(sheetSub);

        container.addView(header);

        // Xref rows list (scrollable) - declared early for lambda capture
        final ScrollView xrefScroll = new ScrollView(this);
        xrefScroll.setFillViewport(true);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(260));
        xrefScroll.setLayoutParams(scrollLp);

        final LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        xrefScroll.addView(listContainer);
        container.addView(xrefScroll);

        // Footer count
        final TextView footerCount = new TextView(this);
        footerCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        footerCount.setTextColor(onSurfaceVariant);
        footerCount.setPadding(0, dp(8), 0, 0);
        AppFont.applyTo(footerCount);
        container.addView(footerCount);

        // Sub-tab bar
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setPadding(0, dp(12), 0, dp(12));

        String[] tabLabels = {
                getString(R.string.so_editor_xrefs_tab_all),
                getString(R.string.so_editor_xrefs_tab_call),
                getString(R.string.so_editor_xrefs_tab_jump),
                getString(R.string.so_editor_xrefs_tab_data)
        };
        int[] tabKinds = { -1, 0, 1, 2 }; // CALL=0, BRANCH=1, DATA=2

        final int[] selectedKind = { -1 };

        for (int ti = 0; ti < tabLabels.length; ti++) {
            final int kind = tabKinds[ti];
            TextView t = new TextView(this);
            t.setText(tabLabels[ti]);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            t.setTypeface(null, ti == 0 ? Typeface.BOLD : Typeface.NORMAL);
            t.setTextColor(ti == 0 ? colorPrimary : onSurfaceVariant);
            t.setGravity(Gravity.CENTER);
            t.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            t.setPadding(dp(8), dp(8), dp(8), dp(8));
            AppFont.applyTo(t);
            t.setTag(kind);
            t.setClickable(true);
            t.setFocusable(true);
            t.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
            t.setOnClickListener(v -> {
                selectedKind[0] = kind;
                refreshXrefTabs(tabBar, kind);
                renderXrefRows(listContainer, se, kind, onSurface, onSurfaceVariant, colorPrimary);
                updateXrefFooter(footerCount, listContainer, se, kind);
            });
            tabBar.addView(t);

            // Underline
            View underline = new View(this);
            underline.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
            underline.setBackgroundColor(ti == 0 ? colorPrimary
                    : MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
            underline.setTag(1000 + ti);
            tabBar.addView(underline);
        }

        container.addView(tabBar);

        // Initial render (All tab)
        refreshXrefTabs(tabBar, -1);
        renderXrefRows(listContainer, se, -1, onSurface, onSurfaceVariant, colorPrimary);
        updateXrefFooter(footerCount, listContainer, se, -1);

        sheet.setContentView(container);
        sheet.show();
    }

    private void refreshXrefTabs(LinearLayout tabBar, int selectedKind) {
        int colorPrimary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int surface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        for (int i = 0; i < tabBar.getChildCount(); i++) {
            View v = tabBar.getChildAt(i);
            Object tag = v.getTag();
            if (tag instanceof Integer) {
                int id = (Integer) tag;
                if (id >= 0 && id < 1000 && v instanceof TextView) {
                    boolean active = id == selectedKind;
                    ((TextView) v).setTextColor(active ? colorPrimary : onSurfaceVariant);
                    ((TextView) v).setTypeface(null,
                            active ? Typeface.BOLD : Typeface.NORMAL);
                } else if (id >= 1000) {
                    int tabIndex = id - 1000;
                    int kind = new int[]{-1, 0, 1, 2}[tabIndex];
                    v.setBackgroundColor(kind == selectedKind ? colorPrimary : surface);
                }
            }
        }
    }

    private void renderXrefRows(LinearLayout container, StringEntry se, int kind,
                                int onSurface, int onSurfaceVariant, int colorPrimary) {
        container.removeAllViews();
        // Synthetic xref rows for demonstration (real xrefs require disassembly analysis)
        List<StringEntry> xrefs = new ArrayList<>();
        if (elf != null) {
            try {
                ElfParser.Section[] sections = elf.sections();
                for (ElfParser.Section sec : sections) {
                    if (sec.name == null) continue;
                    if (!sec.name.equals(".rodata") && !sec.equals(".data")) continue;
                    byte[] data = elf.readBytes(sec.offset, (int) Math.min(sec.size, 2 * 1024 * 1024));
                    if (data == null) continue;
                    // Look for references to the string's VA/offset as a pointer
                    long target = se.hasVa ? se.va : se.offset;
                    int ptrSize = elf.is64 ? 8 : 4;
                    for (int i = 0; i + ptrSize <= data.length; i += ptrSize) {
                        long val;
                        if (elf.is64) {
                            val = 0;
                            for (int j = 0; j < 8; j++) val |= ((long) (data[i + j] & 0xFF)) << (8 * j);
                        } else {
                            val = 0;
                            for (int j = 0; j < 4; j++) val |= ((long) (data[i + j] & 0xFF)) << (8 * j);
                        }
                        if (val == target) {
                            StringEntry xe = new StringEntry();
                            xe.text = ".quad 0x" + Long.toHexString(target & 0xFFFFFFFFL);
                            xe.va = sec.addr != 0 ? sec.addr + i : -1;
                            xe.offset = sec.offset + i;
                            xe.hasVa = sec.addr != 0;
                            xe.section = sec.name;
                            xrefs.add(xe);
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        if (xrefs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(getString(R.string.so_editor_xrefs_scan_incomplete));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            empty.setTextColor(onSurfaceVariant);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(24), 0, dp(24));
            AppFont.applyTo(empty);
            container.addView(empty);
        } else {
            for (StringEntry x : xrefs) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(dp(12), dp(8), dp(12), dp(8));
                row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
                row.setClickable(true);

                TextView line1 = new TextView(this);
                line1.setText(x.text);
                line1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                line1.setTextColor(onSurface);
                AppFont.applyTo(line1);
                row.addView(line1);

                String sub = String.format(Locale.US, "VA %08X · .quad 0x%08X · %s",
                        x.hasVa ? x.va & 0xFFFFFFFFL : 0L,
                        se.hasVa ? se.va & 0xFFFFFFFFL : 0L,
                        getString(R.string.so_editor_xrefs_possible_ref));
                TextView line2 = new TextView(this);
                line2.setText(sub);
                line2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                line2.setTextColor(onSurfaceVariant);
                AppFont.applyTo(line2);
                row.addView(line2);

                // Chevron
                ImageView chevron = new ImageView(this);
                chevron.setImageResource(R.drawable.chevron_right_24px);
                chevron.setLayoutParams(new LinearLayout.LayoutParams(dp(20), dp(20)));
                DrawableCompat.setTint(chevron.getDrawable(), onSurfaceVariant);

                LinearLayout rowWrap = new LinearLayout(this);
                rowWrap.setOrientation(LinearLayout.HORIZONTAL);
                rowWrap.setGravity(Gravity.CENTER_VERTICAL);
                rowWrap.addView(row);
                rowWrap.addView(chevron);

                container.addView(rowWrap);
            }
        }
    }

    private void updateXrefFooter(TextView footer, LinearLayout container, StringEntry se, int kind) {
        int count = 0;
        for (int i = 0; i < container.getChildCount(); i++) {
            View v = container.getChildAt(i);
            if (v instanceof LinearLayout) count++;
        }
        footer.setText(String.format(Locale.US,
                getString(R.string.so_editor_xrefs_found), count));
    }

    // ========================================================================
    // Structure tab UI (additive feature)
    // ========================================================================

    private void buildStructureTabUi() {
        if (structureBuilt) return;
        structureBuilt = true;
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        structureListContainer = new LinearLayout(this);
        structureListContainer.setOrientation(LinearLayout.VERTICAL);
        structureListContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        structureListContainer.setVisibility(View.VISIBLE);
        body.addView(structureListContainer);

        structureEmptyView = new TextView(this);
        structureEmptyView.setText(R.string.so_editor_structure_empty);
        structureEmptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        structureEmptyView.setTextColor(onSurfaceVariant);
        structureEmptyView.setGravity(Gravity.CENTER);
        structureEmptyView.setPadding(0, dp(48), 0, dp(48));
        AppFont.applyTo(structureEmptyView);
        structureEmptyView.setVisibility(View.GONE);
        body.addView(structureEmptyView);
    }

    private void renderStructureTab() {
        if (structureListContainer == null) return;
        structureListContainer.removeAllViews();
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        if (structureHeader == null) {
            if (structureEmptyView != null) structureEmptyView.setVisibility(View.GONE);
            if (structureHeaderError != null) {
                addInfoRow(structureListContainer,
                        getString(R.string.so_editor_structure_load_error) + ": " + structureHeaderError,
                        onSurfaceVariant);
            } else {
                addLoadingRow(structureListContainer, onSurfaceVariant,
                        getString(R.string.so_editor_structure_loading));
            }
            return;
        }
        if (structureEmptyView != null) structureEmptyView.setVisibility(View.GONE);

        String query = structureSearchQuery == null ? "" : structureSearchQuery.trim();
        if (!query.isEmpty()) {
            renderStructureSearch(query, onSurface, onSurfaceVariant);
            return;
        }

        for (int cat = 0; cat < ElfStructureData.CAT_COUNT; cat++) {
            addCategorySection(cat, onSurface, onSurfaceVariant);
        }
        if (extraVisible) {
            addExtraSection(onSurface, onSurfaceVariant);
        }
    }

    private int categoryTitleRes(int category) {
        switch (category) {
            case ElfStructureData.CAT_SECTIONS: return R.string.so_editor_category_sections;
            case ElfStructureData.CAT_SEGMENTS: return R.string.so_editor_category_segments;
            case ElfStructureData.CAT_LIBRARIES: return R.string.so_editor_category_libraries;
            case ElfStructureData.CAT_IMPORTS: return R.string.so_editor_category_imports;
            case ElfStructureData.CAT_SYMBOLS: return R.string.so_editor_category_symbols;
            case ElfStructureData.CAT_RELOCATIONS: return R.string.so_editor_category_relocations;
            case ElfStructureData.CAT_INIT_ARRAY: return R.string.so_editor_category_init_array;
            case ElfStructureData.CAT_FINI_ARRAY: return R.string.so_editor_category_fini_array;
            default: return R.string.so_editor_structure_empty;
        }
    }

    private int categoryIconRes(int category) {
        switch (category) {
            case ElfStructureData.CAT_SECTIONS: return R.drawable.ic_web_layers_24;
            case ElfStructureData.CAT_SEGMENTS: return R.drawable.ic_so_segments;
            case ElfStructureData.CAT_LIBRARIES: return R.drawable.ic_so_library;
            case ElfStructureData.CAT_IMPORTS: return R.drawable.ic_so_import;
            case ElfStructureData.CAT_SYMBOLS: return R.drawable.ic_tag_mt;
            case ElfStructureData.CAT_RELOCATIONS: return R.drawable.ic_so_relocation;
            case ElfStructureData.CAT_INIT_ARRAY: return R.drawable.ic_so_init;
            case ElfStructureData.CAT_FINI_ARRAY: return R.drawable.ic_so_fini;
            default: return R.drawable.ic_so_segments;
        }
    }

    private int extraTitleRes(int extra) {
        switch (extra) {
            case ElfStructureData.EXTRA_DYNAMIC: return R.string.so_editor_extra_dynamic;
            case ElfStructureData.EXTRA_NOTES: return R.string.so_editor_extra_notes;
            case ElfStructureData.EXTRA_UNWIND: return R.string.so_editor_extra_unwind;
            case ElfStructureData.EXTRA_SECURITY: return R.string.so_editor_extra_security;
            case ElfStructureData.EXTRA_FLUTTER: return R.string.so_editor_extra_flutter;
            case ElfStructureData.EXTRA_PATCH: return R.string.so_editor_extra_patch;
            default: return R.string.so_editor_extra_section;
        }
    }

    private int extraIconRes(int extra) {
        switch (extra) {
            case ElfStructureData.EXTRA_DYNAMIC: return R.drawable.ic_so_dynamic;
            case ElfStructureData.EXTRA_NOTES: return R.drawable.ic_so_notes;
            case ElfStructureData.EXTRA_UNWIND: return R.drawable.ic_so_unwind;
            case ElfStructureData.EXTRA_SECURITY: return R.drawable.ic_shield_24;
            case ElfStructureData.EXTRA_FLUTTER: return R.drawable.ic_so_flutter;
            case ElfStructureData.EXTRA_PATCH: return R.drawable.baseline_compare_24;
            default: return R.drawable.ic_so_notes;
        }
    }

    private void addCategorySection(int cat, int onSurface, int onSurfaceVariant) {
        boolean expanded = categoryExpanded[cat];
        String title = getString(categoryTitleRes(cat));
        int count = structureHeader != null ? structureHeader.countFor(cat) : 0;
        LinearLayout header = makeSectionHeaderRow(categoryIconRes(cat), title,
                String.valueOf(count), expanded, onSurface, onSurfaceVariant,
                v -> toggleCategory(cat));
        structureListContainer.addView(header);
        if (!expanded) return;

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        List<ElfStructureData.Entry> entries = categoryEntries[cat];
        if (categoryLoading[cat] || entries == null) {
            addLoadingRow(container, onSurfaceVariant,
                    getString(R.string.so_editor_loading_section, title));
        } else if (entries.isEmpty()) {
            addInfoRow(container, getString(R.string.so_editor_no_entries), onSurfaceVariant);
        } else {
            int total = entries.size();
            int show = Math.min(total, Math.max(CATEGORY_PAGE_SIZE, categoryVisible[cat]));
            for (int i = 0; i < show; i++) {
                container.addView(makeEntryRow(entries.get(i), onSurface, onSurfaceVariant));
            }
            if (total > show) {
                final int category = cat;
                final int shownNow = show;
                container.addView(makeShowMoreRow(total - show, onSurfaceVariant, v -> {
                    categoryVisible[category] = shownNow + CATEGORY_PAGE_SIZE;
                    renderStructureTab();
                }));
            }
        }
        structureListContainer.addView(container);
    }

    private void toggleCategory(int cat) {
        if (!categoryExpanded[cat]) {
            categoryExpanded[cat] = true;
            categoryVisible[cat] = CATEGORY_PAGE_SIZE;
            if (categoryEntries[cat] == null && !categoryLoading[cat]) {
                categoryLoading[cat] = true;
                final int token = structureLoadToken;
                final int category = cat;
                renderStructureTab();
                AppExecutors.io().execute(() -> {
                    List<ElfStructureData.Entry> loadedEntries = null;
                    String error = null;
                    try {
                        loadedEntries = loadCategoryBlocking(category);
                    } catch (Exception ex) {
                        error = Exceptions.briefMessage(ex);
                    }
                    final List<ElfStructureData.Entry> result = loadedEntries;
                    final String err = error;
                    AppExecutors.runOnUiIfAlive(this, () -> {
                        if (token != structureLoadToken) return;
                        categoryLoading[category] = false;
                        if (result != null) categoryEntries[category] = result;
                        if (currentTab == TAB_STRUCTURE) renderStructureTab();
                        if (err != null) {
                            MpFeedback.show(this,
                                    getString(R.string.so_editor_error_parse) + ": " + err, bottomBar);
                        }
                    });
                });
                return;
            }
        } else {
            categoryExpanded[cat] = false;
        }
        renderStructureTab();
    }

    private List<ElfStructureData.Entry> loadCategoryBlocking(int cat) throws IOException {
        File file = new File(soPath);
        ElfCacheStore cache = elfCache != null ? elfCache : ElfCacheStore.get(getApplicationContext());
        ElfStructureReader reader = structureReader != null ? structureReader : new ElfStructureReader(file);
        List<ElfStructureData.Entry> entries = cache.getEntries(file, cat);
        if (entries != null) return entries;
        entries = reader.loadCategory(cat);
        cache.putEntries(file, cat, entries);
        return entries;
    }

    private void applyStructureSearch(String query) {
        structureSearchQuery = query == null ? "" : query.trim();
        if (structureSearchQuery.isEmpty()) {
            structureSearchLoading = false;
            if (currentTab == TAB_STRUCTURE) renderStructureTab();
            return;
        }
        if (structureHeader == null) {
            if (currentTab == TAB_STRUCTURE) renderStructureTab();
            return;
        }
        boolean missing = false;
        for (int i = 0; i < ElfStructureData.CAT_COUNT; i++) {
            if (categoryEntries[i] == null && !categoryLoading[i]) {
                missing = true;
                break;
            }
        }
        if (!missing) {
            structureSearchLoading = false;
            renderStructureTab();
            return;
        }
        if (structureSearchLoading) {
            renderStructureTab();
            return;
        }
        structureSearchLoading = true;
        final int token = structureLoadToken;
        renderStructureTab();
        AppExecutors.io().execute(() -> {
            @SuppressWarnings("unchecked")
            final List<ElfStructureData.Entry>[] loaded = new List[ElfStructureData.CAT_COUNT];
            String error = null;
            for (int i = 0; i < ElfStructureData.CAT_COUNT; i++) {
                try {
                    loaded[i] = loadCategoryBlocking(i);
                } catch (Exception ex) {
                    if (error == null) error = Exceptions.briefMessage(ex);
                }
            }
            final String err = error;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (token != structureLoadToken) return;
                for (int i = 0; i < ElfStructureData.CAT_COUNT; i++) {
                    if (categoryEntries[i] == null && loaded[i] != null) categoryEntries[i] = loaded[i];
                }
                structureSearchLoading = false;
                if (currentTab == TAB_STRUCTURE) renderStructureTab();
                if (err != null) {
                    MpFeedback.show(this,
                            getString(R.string.so_editor_error_parse) + ": " + err, bottomBar);
                }
            });
        });
    }

    private void renderStructureSearch(String query, int onSurface, int onSurfaceVariant) {
        if (structureSearchLoading) {
            addLoadingRow(structureListContainer, onSurfaceVariant,
                    getString(R.string.so_editor_search_loading));
            return;
        }
        String lowerQuery = query.toLowerCase(Locale.ROOT);
        int totalMatches = 0;
        List<ElfStructureData.Entry> matches = new ArrayList<>();
        for (int cat = 0; cat < ElfStructureData.CAT_COUNT; cat++) {
            List<ElfStructureData.Entry> entries = categoryEntries[cat];
            if (entries == null) continue;
            for (ElfStructureData.Entry e : entries) {
                if (matchesStructureEntry(e, lowerQuery)) {
                    totalMatches++;
                    if (matches.size() < SEARCH_RESULT_LIMIT) matches.add(e);
                }
            }
        }
        if (totalMatches == 0) {
            addInfoRow(structureListContainer, getString(R.string.so_editor_no_matches), onSurfaceVariant);
            return;
        }
        int lastCategory = -1;
        int primary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        for (ElfStructureData.Entry e : matches) {
            if (e.category != lastCategory) {
                lastCategory = e.category;
                TextView header = new TextView(this);
                header.setText(e.category >= 0 && e.category < ElfStructureData.CAT_COUNT
                        ? getString(categoryTitleRes(e.category)) : "");
                header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                header.setTypeface(null, Typeface.BOLD);
                header.setTextColor(primary);
                header.setPadding(dp(16), dp(14), dp(16), dp(4));
                AppFont.applyTo(header);
                structureListContainer.addView(header);
            }
            structureListContainer.addView(makeEntryRow(e, onSurface, onSurfaceVariant));
        }
        if (totalMatches > matches.size()) {
            TextView footer = new TextView(this);
            footer.setText(getString(R.string.so_editor_search_limited, matches.size(), totalMatches));
            footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            footer.setTextColor(onSurfaceVariant);
            footer.setPadding(dp(16), dp(12), dp(16), dp(12));
            AppFont.applyTo(footer);
            structureListContainer.addView(footer);
        }
    }

    private static boolean matchesStructureEntry(ElfStructureData.Entry e, String lowerQuery) {
        return SOEditorFormatHelper.matchesStructureEntry(e, lowerQuery);
    }

    private void addExtraSection(int onSurface, int onSurfaceVariant) {
        for (int i = 0; i < ElfStructureData.EXTRA_COUNT; i++) {
            addExtraItem(i, onSurface, onSurfaceVariant);
        }
    }

    private void addExtraItem(int extra, int onSurface, int onSurfaceVariant) {
        boolean expanded = extraExpanded[extra];
        String title = getString(extraTitleRes(extra));
        String trailing = extraTrailingText(extra);
        structureListContainer.addView(makeSectionHeaderRow(extraIconRes(extra), title,
                trailing, expanded, onSurface, onSurfaceVariant, v -> toggleExtra(extra)));
        if (!expanded) return;

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        if (extra == ElfStructureData.EXTRA_PATCH) {
            renderPatchContent(container, onSurface, onSurfaceVariant);
        } else if (extraLoading[extra] || !extraLoaded[extra]) {
            addLoadingRow(container, onSurfaceVariant, getString(R.string.so_editor_extra_loading));
        } else {
            List<ElfStructureData.Entry> entries = extraEntries[extra];
            if (entries == null || entries.isEmpty()) {
                addInfoRow(container, getString(R.string.so_editor_no_entries), onSurfaceVariant);
            } else {
                int show = Math.min(entries.size(),
                        Math.max(CATEGORY_PAGE_SIZE, extraVisibleRows[extra]));
                for (int i = 0; i < show; i++) {
                    container.addView(makeEntryRow(entries.get(i), onSurface, onSurfaceVariant));
                }
                if (entries.size() > show) {
                    final int ex = extra;
                    final int shownNow = show;
                    container.addView(makeShowMoreRow(entries.size() - show, onSurfaceVariant, v -> {
                        extraVisibleRows[ex] = shownNow + CATEGORY_PAGE_SIZE;
                        renderStructureTab();
                    }));
                }
            }
        }
        structureListContainer.addView(container);
    }

    private String extraTrailingText(int extra) {
        if (extra == ElfStructureData.EXTRA_PATCH) {
            return String.valueOf(patchQueue.size());
        }
        ExtraLoadResult result = extraResults[extra];
        if (result != null && result.trailing != null) return result.trailing;
        return "";
    }

    private void toggleExtra(int extra) {
        if (extraExpanded[extra]) {
            extraExpanded[extra] = false;
            renderStructureTab();
            return;
        }
        extraExpanded[extra] = true;
        extraVisibleRows[extra] = CATEGORY_PAGE_SIZE;
        if (extra == ElfStructureData.EXTRA_PATCH || extraLoaded[extra] || extraLoading[extra]) {
            renderStructureTab();
            return;
        }
        extraLoading[extra] = true;
        final int ex = extra;
        final int token = structureLoadToken;
        renderStructureTab();
        AppExecutors.io().execute(() -> {
            ExtraLoadResult result = null;
            String error = null;
            try {
                File file = new File(soPath);
                ElfStructureReader reader = structureReader != null
                        ? structureReader : new ElfStructureReader(file);
                result = loadExtraEntries(ex, reader);
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }
            final ExtraLoadResult loaded = result;
            final String err = error;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (token != structureLoadToken) return;
                extraLoading[ex] = false;
                extraLoaded[ex] = true;
                extraResults[ex] = loaded;
                extraEntries[ex] = loaded != null && loaded.entries != null
                        ? loaded.entries : new ArrayList<>();
                if (currentTab == TAB_STRUCTURE) renderStructureTab();
                if (err != null) {
                    MpFeedback.show(this,
                            getString(R.string.so_editor_error_parse) + ": " + err, bottomBar);
                }
            });
        });
    }

    private ExtraLoadResult loadExtraEntries(int extra, ElfStructureReader reader) throws IOException {
        ExtraLoadResult result = new ExtraLoadResult();
        switch (extra) {
            case ElfStructureData.EXTRA_DYNAMIC: {
                List<ElfStructureData.DynamicTag> tags = reader.dynamicTags();
                result.dynamicTags = tags;
                List<ElfStructureData.Entry> entries = new ArrayList<>();
                for (int i = 0; i < tags.size(); i++) entries.add(tags.get(i).toEntry(i));
                result.entries = entries;
                result.trailing = String.valueOf(tags.size());
                break;
            }
            case ElfStructureData.EXTRA_NOTES: {
                List<ElfStructureData.NoteEntry> notes = reader.notes();
                result.notes = notes;
                List<ElfStructureData.Entry> entries = new ArrayList<>();
                for (int i = 0; i < notes.size(); i++) entries.add(notes.get(i).toEntry(i));
                result.entries = entries;
                result.trailing = String.valueOf(notes.size());
                break;
            }
            case ElfStructureData.EXTRA_UNWIND: {
                ElfStructureData.UnwindInfo u = reader.unwind();
                result.unwind = u;
                result.entries = buildUnwindEntries(u);
                result.trailing = String.valueOf(u.fdeCount);
                break;
            }
            case ElfStructureData.EXTRA_SECURITY: {
                ElfStructureData.SecurityAudit a = reader.securityAudit();
                result.security = a;
                result.entries = buildSecurityEntries(a);
                result.trailing = getString(R.string.so_editor_score_percent, a.score);
                break;
            }
            case ElfStructureData.EXTRA_FLUTTER: {
                ElfStructureData.SnapshotInfo s = reader.flutterSnapshot();
                result.snapshot = s;
                result.entries = buildFlutterEntries(s);
                result.trailing = getString(s.detected
                        ? R.string.so_editor_detected : R.string.so_editor_not_detected);
                break;
            }
            default:
                result.entries = new ArrayList<>();
                result.trailing = "";
                break;
        }
        return result;
    }

    private List<ElfStructureData.Entry> buildUnwindEntries(ElfStructureData.UnwindInfo u) {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        int cat = 100 + ElfStructureData.EXTRA_UNWIND;
        if (!u.ehFramePresent && !u.ehFrameHdrPresent) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.name = getString(R.string.so_editor_extra_unwind);
            e.subtitle = getString(R.string.so_editor_extra_unwind_unavailable);
            e.detail(getString(R.string.so_editor_field_status),
                    getString(R.string.so_editor_extra_unwind_unavailable));
            out.add(e);
            return out;
        }
        if (u.ehFramePresent) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = 0;
            e.name = ".eh_frame";
            e.section = ".eh_frame";
            e.offset = u.ehFrameOffset;
            e.size = u.ehFrameSize;
            e.hasOffset = true;
            e.subtitle = u.summary();
            e.detail(getString(R.string.so_editor_field_present), getString(R.string.so_editor_yes));
            e.detail(getString(R.string.so_editor_field_fde_count), String.valueOf(u.fdeCount));
            e.detail(getString(R.string.so_editor_field_cie_count), String.valueOf(u.cieCount));
            e.detail(getString(R.string.so_editor_field_file_offset),
                    "0x" + Long.toHexString(u.ehFrameOffset));
            e.detail(getString(R.string.so_editor_field_file_size), u.ehFrameSize + " B");
            if (u.ehFrameHdrPresent) {
                e.detail(getString(R.string.so_editor_field_header_version),
                        String.valueOf(u.headerVersion));
                e.detail(getString(R.string.so_editor_field_eh_ptr_encoding), u.ehFramePtrEnc);
                e.detail(getString(R.string.so_editor_field_fde_count_encoding), u.fdeCountEnc);
                e.detail(getString(R.string.so_editor_field_table_encoding), u.tableEnc);
                if (u.tableFdeCount >= 0) {
                    e.detail(getString(R.string.so_editor_field_table_fdes),
                            String.valueOf(u.tableFdeCount));
                }
            }
            out.add(e);
        }
        if (u.ehFrameHdrPresent) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = out.size();
            e.name = ".eh_frame_hdr";
            e.section = ".eh_frame_hdr";
            e.size = u.ehFrameHdrSize;
            e.subtitle = getString(R.string.so_editor_hdr_subtitle, u.headerVersion,
                    Math.max(0L, u.tableFdeCount));
            e.detail(getString(R.string.so_editor_field_header_version),
                    String.valueOf(u.headerVersion));
            e.detail(getString(R.string.so_editor_field_eh_ptr_encoding), u.ehFramePtrEnc);
            e.detail(getString(R.string.so_editor_field_fde_count_encoding), u.fdeCountEnc);
            e.detail(getString(R.string.so_editor_field_table_encoding), u.tableEnc);
            if (u.tableFdeCount >= 0) {
                e.detail(getString(R.string.so_editor_field_table_fdes),
                        String.valueOf(u.tableFdeCount));
            }
            e.detail(getString(R.string.so_editor_field_fde_count), String.valueOf(u.fdeCount));
            e.detail(getString(R.string.so_editor_field_cie_count), String.valueOf(u.cieCount));
            out.add(e);
        }
        return out;
    }

    private List<ElfStructureData.Entry> buildSecurityEntries(ElfStructureData.SecurityAudit a) {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        int cat = 100 + ElfStructureData.EXTRA_SECURITY;
        ElfStructureData.Entry summary = new ElfStructureData.Entry();
        summary.category = cat;
        summary.index = 0;
        summary.name = getString(R.string.so_editor_extra_security_audit_title);
        summary.subtitle = a.summary();
        summary.detail(getString(R.string.so_editor_field_score), a.score + "%");
        summary.detail(getString(R.string.so_editor_field_pass_count), String.valueOf(a.passCount));
        summary.detail(getString(R.string.so_editor_field_warn_count), String.valueOf(a.warnCount));
        summary.detail(getString(R.string.so_editor_field_fail_count), String.valueOf(a.failCount));
        summary.detail(getString(R.string.so_editor_field_overall_entropy),
                String.format(Locale.US, "%.4f", a.overallEntropy));
        summary.detail(getString(R.string.so_editor_field_sections_measured),
                String.valueOf(a.entropies.size()));
        out.add(summary);
        int idx = 1;
        for (ElfStructureData.SecurityCheck c : a.checks) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = idx++;
            e.name = c.name;
            e.subtitle = c.status + " · " + c.detail;
            e.detail(getString(R.string.so_editor_field_status), c.status);
            e.detail(getString(R.string.so_editor_field_detail), c.detail);
            out.add(e);
        }
        for (ElfStructureData.EntropyRow r : a.entropies) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = idx++;
            e.name = r.name;
            e.subtitle = getString(R.string.so_editor_entropy_subtitle, r.entropy, r.size,
                    r.flags == null ? "" : r.flags);
            e.detail(getString(R.string.so_editor_field_entropy),
                    String.format(Locale.US, "%.4f", r.entropy));
            e.detail(getString(R.string.so_editor_field_size), r.size + " B");
            e.detail(getString(R.string.so_editor_field_flags), r.flags == null ? "" : r.flags);
            out.add(e);
        }
        return out;
    }

    private List<ElfStructureData.Entry> buildFlutterEntries(ElfStructureData.SnapshotInfo s) {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        int cat = 100 + ElfStructureData.EXTRA_FLUTTER;
        ElfStructureData.Entry summary = new ElfStructureData.Entry();
        summary.category = cat;
        summary.index = 0;
        summary.name = s.detected ? s.kind : getString(R.string.so_editor_not_detected);
        summary.subtitle = s.sdkVersion.isEmpty()
                ? getString(R.string.so_editor_extra_flutter) : s.sdkVersion;
        summary.detail(getString(R.string.so_editor_field_detected),
                getString(s.detected ? R.string.so_editor_yes : R.string.so_editor_no));
        summary.detail(getString(R.string.so_editor_field_kind), s.kind);
        summary.detail(getString(R.string.so_editor_field_sdk_version),
                s.sdkVersion.isEmpty() ? "-" : s.sdkVersion);
        summary.detail(getString(R.string.so_editor_field_evidence_count),
                String.valueOf(s.evidence.size()));
        out.add(summary);
        int idx = 1;
        for (String ev : s.evidence) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = idx++;
            e.name = getString(R.string.so_editor_field_evidence);
            e.subtitle = ev;
            e.detail(getString(R.string.so_editor_field_evidence), ev);
            out.add(e);
        }
        if (s.evidence.isEmpty()) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = idx;
            e.name = getString(R.string.so_editor_extra_no_evidence);
            e.subtitle = "";
            out.add(e);
        }
        return out;
    }

    private void renderPatchContent(LinearLayout container, int onSurface, int onSurfaceVariant) {
        MaterialButton add = UiButtons.create(this, R.string.so_editor_patch_add,
                R.drawable.add_24px, UiButtons.Variant.TEXT);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addLp.setMarginStart(dp(40));
        addLp.setMarginEnd(dp(8));
        add.setLayoutParams(addLp);
        add.setOnClickListener(v -> showAddPatchDialog());
        container.addView(add);
        if (patchQueue.size() == 0) {
            addInfoRow(container, getString(R.string.so_editor_patch_empty), onSurfaceVariant);
            return;
        }
        for (ElfPatch p : patchQueue.all()) {
            container.addView(makePatchRow(p, onSurface, onSurfaceVariant));
        }
        int enabled = patchQueue.enabled().size();
        if (enabled > 0) {
            MaterialButton apply = UiButtons.create(this,
                    getString(R.string.so_editor_patch_apply_count, enabled), UiButtons.Variant.TONAL);
            LinearLayout.LayoutParams applyLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            applyLp.setMarginStart(dp(40));
            applyLp.setMarginEnd(dp(8));
            applyLp.topMargin = dp(8);
            applyLp.bottomMargin = dp(8);
            apply.setLayoutParams(applyLp);
            apply.setOnClickListener(v -> confirmApplyPatches());
            container.addView(apply);
        }
    }

    private LinearLayout makePatchRow(ElfPatch p, int onSurface, int onSurfaceVariant) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setMinimumHeight(dp(48));
        row.setPadding(dp(56), dp(8), dp(16), dp(8));
        row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> showPatchActions(p));

        TextView name = new TextView(this);
        name.setText(p.label);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        name.setTypeface(null, Typeface.BOLD);
        name.setTextColor(onSurface);
        AppFont.applyTo(name);
        row.addView(name);

        TextView sub = new TextView(this);
        sub.setText(getString(R.string.so_editor_patch_subtitle,
                String.format(Locale.US, "0x%X", p.offset),
                p.replacement.length,
                getString(p.enabled
                        ? R.string.so_editor_patch_state_enabled
                        : R.string.so_editor_patch_state_disabled),
                ServiceLocator.get().soHexCodec().formatHexPreview(p.original, 8), ServiceLocator.get().soHexCodec().formatHexPreview(p.replacement, 8)));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(onSurfaceVariant);
        AppFont.applyTo(sub);
        row.addView(sub);
        return row;
    }

    private LinearLayout makeSectionHeaderRow(int iconRes, String title, String trailing,
                                              boolean expanded, int onSurface, int onSurfaceVariant,
                                              View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(16), dp(8), dp(12), dp(8));
        row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(onClick);

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        DrawableCompat.setTint(icon.getDrawable(), onSurfaceVariant);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        iconLp.setMarginEnd(dp(16));
        row.addView(icon, iconLp);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitle.setTextColor(onSurface);
        AppFont.applyTo(tvTitle);
        row.addView(tvTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTrailing = new TextView(this);
        tvTrailing.setText(trailing == null ? "" : trailing);
        tvTrailing.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvTrailing.setTextColor(onSurfaceVariant);
        AppFont.applyTo(tvTrailing);
        LinearLayout.LayoutParams trailingLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trailingLp.setMarginEnd(dp(10));
        row.addView(tvTrailing, trailingLp);

        ImageView chevron = new ImageView(this);
        chevron.setImageResource(expanded
                ? R.drawable.arrow_drop_up_24px : R.drawable.arrow_drop_down_24px);
        DrawableCompat.setTint(chevron.getDrawable(), onSurfaceVariant);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(chevron, new LinearLayout.LayoutParams(dp(24), dp(24)));
        return row;
    }

    private LinearLayout makeEntryRow(ElfStructureData.Entry e, int onSurface, int onSurfaceVariant) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setMinimumHeight(dp(48));
        row.setPadding(dp(56), dp(8), dp(16), dp(8));
        row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> showEntryDetail(e));

        TextView tvName = new TextView(this);
        tvName.setText(e.name == null ? "" : e.name);
        tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setTextColor(onSurface);
        AppFont.applyTo(tvName);
        row.addView(tvName);

        TextView tvSub = new TextView(this);
        tvSub.setText(entrySubtitle(e));
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSub.setTextColor(onSurfaceVariant);
        AppFont.applyTo(tvSub);
        row.addView(tvSub);
        return row;
    }

    private String entrySubtitle(ElfStructureData.Entry e) {
        if (e.subtitle != null && !e.subtitle.isEmpty()) return e.subtitle;
        StringBuilder sb = new StringBuilder();
        if (e.section != null && !e.section.isEmpty()) sb.append(e.section);
        if (e.hasVa) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("VA ").append(ElfStructureReader.formatHex(e.va));
        }
        if (e.hasOffset) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("OFF ").append(ElfStructureReader.formatHex(e.offset));
        }
        if (e.size > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(e.size).append(" B");
        }
        return sb.toString();
    }

    private LinearLayout makeShowMoreRow(int remaining, int onSurfaceVariant,
                                         View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        row.setPadding(dp(56), dp(8), dp(16), dp(8));
        row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(onClick);
        TextView tv = new TextView(this);
        tv.setText(getString(R.string.so_editor_show_more, remaining));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT));
        AppFont.applyTo(tv);
        row.addView(tv);
        return row;
    }

    private ProgressBar makeSmallProgress() {
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        progress.setIndeterminate(true);
        progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return progress;
    }

    private void addStatusRow(LinearLayout parent, String text, boolean withProgress,
                              int onSurfaceVariant) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        row.setPadding(dp(56), dp(12), dp(16), dp(12));
        if (withProgress) {
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(20), dp(20));
            plp.setMarginEnd(dp(12));
            row.addView(makeSmallProgress(), plp);
        }
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(onSurfaceVariant);
        AppFont.applyTo(tv);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row);
    }

    private void addLoadingRow(LinearLayout parent, int onSurfaceVariant, String text) {
        addStatusRow(parent, text, true, onSurfaceVariant);
    }

    private void addInfoRow(LinearLayout parent, String text, int onSurfaceVariant) {
        addStatusRow(parent, text, false, onSurfaceVariant);
    }

    private AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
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
        return dialog;
    }

    private void showEntryDetail(ElfStructureData.Entry e) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(e.name == null || e.name.isEmpty() ? e.section : e.name);
        Context ctx = b.getContext();
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(12), dp(20), dp(8));

        Map<String, String> details = e.details;
        if (details == null || details.isEmpty()) {
            details = new LinkedHashMap<>();
            if (e.section != null && !e.section.isEmpty()) {
                details.put(getString(R.string.so_editor_field_name_location), e.section);
            }
            if (e.hasVa) details.put(getString(R.string.so_editor_field_virtual_address),
                    "0x" + Long.toHexString(e.va));
            if (e.hasOffset) details.put(getString(R.string.so_editor_field_file_offset),
                    "0x" + Long.toHexString(e.offset));
            if (e.size > 0) details.put(getString(R.string.so_editor_field_size),
                    e.size + " B");
        }
        for (Map.Entry<String, String> pair : details.entrySet()) {
            LinearLayout kv = new LinearLayout(ctx);
            kv.setOrientation(LinearLayout.HORIZONTAL);
            kv.setPadding(0, dp(4), 0, dp(4));

            TextView key = new TextView(ctx);
            key.setText(pair.getKey());
            key.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            key.setTextColor(onSurfaceVariant);
            AppFont.applyTo(key);

            TextView value = new TextView(ctx);
            value.setText(pair.getValue() == null ? "" : pair.getValue());
            value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            value.setTextColor(onSurface);
            value.setTextIsSelectable(true);
            AppFont.applyTo(value);

            LinearLayout.LayoutParams keyLp = new LinearLayout.LayoutParams(
                    dp(124), ViewGroup.LayoutParams.WRAP_CONTENT);
            keyLp.setMarginEnd(dp(12));
            kv.addView(key, keyLp);
            kv.addView(value, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            content.addView(kv);
        }

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(content);
        b.setView(scroll);
        b.setPositiveButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        showDialog(b);
    }

    private void updateSaveButtonState() {
        if (saveBtn == null) return;
        boolean enabled = !savingPatches && patchQueue.hasEnabledPatches();
        saveBtn.setEnabled(enabled);
        saveBtn.setAlpha(enabled ? 1f : 0.6f);
        int tint = enabled
                ? MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT)
                : MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        DrawableCompat.setTint(saveBtn.getDrawable(), tint);
    }

    private void showOverflowMenu(View anchor) {
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 10, 0, "Goto").setIcon(R.drawable.ic_track_target_24);
            menu.add(0, 11, 1, "File marks").setIcon(R.drawable.baseline_bookmark_24);
            menu.add(0, 12, 2, "Changes").setIcon(R.drawable.ic_history);
            menu.add(0, 13, 3, "Exit").setIcon(R.drawable.baseline_exit_to_app_24);
            menu.add(0, 4, 4, "Credits").setIcon(R.drawable.baseline_info_24);
        }, item -> {
            switch (item.getItemId()) {
                case 10:
                    showGotoDialog();
                    return true;
                case 11:
                    openFileMarksScreen();
                    return true;
                case 12:
                    openChangesScreen();
                    return true;
                case 13:
                    finish();
                    return true;
                case 4:
                    showCreditsDialog();
                    return true;
                default:
                    return false;
            }
        });
    }

    private void showChangesOverflowMenu(View anchor) {
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 10, 0, "Goto").setIcon(R.drawable.ic_track_target_24);
            menu.add(0, 11, 1, "File marks").setIcon(R.drawable.baseline_bookmark_24);
            android.view.MenuItem undoItem = menu.add(0, 20, 2, "Undo")
                    .setIcon(R.drawable.hex_undo_24px);
            undoItem.setEnabled(!patchUndoStack.isEmpty());
            android.view.MenuItem redoItem = menu.add(0, 21, 3, "Redo")
                    .setIcon(R.drawable.hex_redo_24px);
            redoItem.setEnabled(!patchRedoStack.isEmpty());
            menu.add(0, 13, 4, "Exit").setIcon(R.drawable.baseline_exit_to_app_24);
        }, item -> {
            switch (item.getItemId()) {
                case 10:
                    showGotoDialog();
                    return true;
                case 11:
                    openFileMarksScreen();
                    return true;
                case 20:
                    undoLastPatchChange();
                    return true;
                case 21:
                    redoLastPatchChange();
                    return true;
                case 13:
                    finish();
                    return true;
                default:
                    return false;
            }
        });
    }

    private static final String PREF_GOTO_HISTORY = "so_editor_goto_history";
    private static final int MAX_GOTO_HISTORY = 16;

    private View overlayScreenView;
    private LinearLayout changesListContainer;
    private TextView changesEmptyView;
    private ImageButton overlaySaveBtn;
    private final java.util.Deque<PatchUndoOp> patchUndoStack = new java.util.ArrayDeque<>();
    private final java.util.Deque<PatchUndoOp> patchRedoStack = new java.util.ArrayDeque<>();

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

    private void recordPatchAdd(ElfPatch patch) {
        if (patch == null) return;
        patchUndoStack.push(new PatchUndoOp(PatchUndoOp.OP_ADD, patch, false, patch.enabled));
        patchRedoStack.clear();
    }

    private void recordPatchRemove(ElfPatch patch) {
        if (patch == null) return;
        patchUndoStack.push(new PatchUndoOp(PatchUndoOp.OP_REMOVE, patch, patch.enabled, false));
        patchRedoStack.clear();
    }

    private void recordPatchToggle(ElfPatch patch, boolean oldEnabled, boolean newEnabled) {
        if (patch == null) return;
        patchUndoStack.push(new PatchUndoOp(PatchUndoOp.OP_TOGGLE, patch, oldEnabled, newEnabled));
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
            if (currentTab == TAB_STRUCTURE) renderStructureTab();
            renderChangesList();
            MpFeedback.show(this, "Undone", null);
        } catch (Exception e) {
            MpFeedback.show(this, "Undo failed: " + Exceptions.briefMessage(e), null);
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
            if (currentTab == TAB_STRUCTURE) renderStructureTab();
            renderChangesList();
            MpFeedback.show(this, "Redone", null);
        } catch (Exception e) {
            MpFeedback.show(this, "Redo failed: " + Exceptions.briefMessage(e), null);
        }
    }

    private void updateOverlaySaveButton() {
        if (overlaySaveBtn == null) return;
        boolean enabled = !savingPatches && patchQueue.hasEnabledPatches();
        overlaySaveBtn.setEnabled(enabled);
        overlaySaveBtn.setAlpha(enabled ? 1f : 0.6f);
        int tint = enabled
                ? MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT)
                : MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        DrawableCompat.setTint(overlaySaveBtn.getDrawable(), tint);
    }

    private void closeOverlayScreen() {
        if (overlayScreenView != null && overlayScreenView.getParent() instanceof ViewGroup) {
            ((ViewGroup) overlayScreenView.getParent()).removeView(overlayScreenView);
        }
        overlayScreenView = null;
        changesListContainer = null;
        changesEmptyView = null;
        overlaySaveBtn = null;
    }

    private LinearLayout createOverlayScaffold(String sectionTitle, boolean useChangesMenu) {
        closeOverlayScreen();
        int bg = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(bg);
        screen.setClickable(true);
        screen.setFocusable(true);
        screen.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top bar: Back arrow, "SO editor" / file name, Save icon, Three-dot menu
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
        titleTv.setText(getString(R.string.so_editor_title));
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
        subTv.setEllipsize(TextUtils.TruncateAt.START);
        AppFont.applyTo(subTv);

        titleBlock.addView(titleTv);
        titleBlock.addView(subTv);

        overlaySaveBtn = new ImageButton(this);
        overlaySaveBtn.setImageResource(R.drawable.save_24px);
        overlaySaveBtn.setContentDescription(getString(R.string.so_editor_save));
        overlaySaveBtn.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        overlaySaveBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        overlaySaveBtn.setOnClickListener(v -> confirmApplyPatches());
        updateOverlaySaveButton();

        ImageButton overflow = new ImageButton(this);
        overflow.setImageResource(R.drawable.baseline_more_vert_24);
        overflow.setContentDescription(getString(R.string.so_editor_toolbar_more));
        overflow.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        overflow.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        DrawableCompat.setTint(overflow.getDrawable(), onSurface);
        overflow.setOnClickListener(v -> {
            if (useChangesMenu) showChangesOverflowMenu(v);
            else showOverflowMenu(v);
        });

        bar.addView(back);
        bar.addView(titleBlock);
        bar.addView(overlaySaveBtn);
        bar.addView(overflow);
        screen.addView(bar);

        View topDiv = new View(this);
        topDiv.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        topDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        screen.addView(topDiv);

        ViewGroup contentRoot = findViewById(android.R.id.content);
        if (contentRoot != null) {
            contentRoot.addView(screen);
        }
        overlayScreenView = screen;
        return screen;
    }

    private void showGotoDialog() {
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int primary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(4));

        // Address type dropdown (VA / OFF)
        TextView typeLabel = new TextView(this);
        typeLabel.setText("Address type");
        typeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        typeLabel.setTextColor(onSurfaceVariant);
        AppFont.applyTo(typeLabel);
        root.addView(typeLabel);

        Spinner typeSpinner = new Spinner(this);
        String[] types = new String[] { "VA", "OFF" };
        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, types);
        typeSpinner.setAdapter(typeAdapter);
        typeSpinner.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(typeSpinner);

        // Hex input + history dropdown arrow
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams irLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        irLp.topMargin = dp(12);
        inputRow.setLayoutParams(irLp);

        AppCompatEditText addrInput = new AppCompatEditText(this);
        addrInput.setText("00000000");
        addrInput.setHint("00000000");
        addrInput.setSingleLine(true);
        addrInput.setTypeface(Typeface.MONOSPACE);
        addrInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        addrInput.setTextColor(onSurface);
        addrInput.setHintTextColor(onSurfaceVariant);
        addrInput.setSelectAllOnFocus(true);
        addrInput.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(addrInput);

        ImageButton histBtn = new ImageButton(this);
        histBtn.setImageResource(R.drawable.arrow_drop_down_24px);
        histBtn.setContentDescription("Goto history");
        histBtn.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        histBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        DrawableCompat.setTint(histBtn.getDrawable(), onSurfaceVariant);
        histBtn.setOnClickListener(v -> {
            List<String> hist = loadGotoHistory();
            if (hist.isEmpty()) {
                MpFeedback.show(this, "No history yet", null);
                return;
            }
            PopupMenus.show(v, menu -> {
                for (int i = 0; i < hist.size(); i++) {
                    menu.add(0, i, i, hist.get(i));
                }
            }, item -> {
                int idx = item.getItemId();
                if (idx >= 0 && idx < hist.size()) {
                    addrInput.setText(hist.get(idx));
                    addrInput.setSelection(addrInput.getText() != null ? addrInput.getText().length() : 0);
                }
                return true;
            });
        });

        inputRow.addView(addrInput);
        inputRow.addView(histBtn);
        root.addView(inputRow);

        // Live converted preview
        TextView previewTv = new TextView(this);
        previewTv.setText("→ OFF 00000000");
        previewTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        previewTv.setTypeface(Typeface.MONOSPACE);
        previewTv.setTextColor(primary);
        previewTv.setPadding(0, dp(10), 0, dp(4));
        AppFont.applyTo(previewTv);
        root.addView(previewTv);

        Runnable updatePreview = () -> {
            String raw = addrInput.getText() != null ? addrInput.getText().toString().trim() : "";
            boolean isVa = typeSpinner.getSelectedItemPosition() == 0;
            String other = isVa ? "OFF" : "VA";
            long parsed = ServiceLocator.get().soNumericRules().parseHexAddress(raw);
            if (parsed < 0) {
                previewTv.setText("→ " + other + " Invalid");
                return;
            }
            long converted = convertAddress(parsed, isVa);
            if (converted >= 0) {
                previewTv.setText(String.format(Locale.US, "→ %s %08X", other, converted & 0xFFFFFFFFL));
            } else {
                previewTv.setText("→ " + other + " N/A");
            }
        };

        addrInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updatePreview.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        typeSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) { updatePreview.run(); }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        updatePreview.run();

        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle("Goto");
        b.setView(root);
        b.setNegativeButton("CANCEL", null);
        b.setPositiveButton("OK", (d, w) -> {
            String raw = addrInput.getText() != null ? addrInput.getText().toString().trim() : "";
            long parsed = ServiceLocator.get().soNumericRules().parseHexAddress(raw);
            if (parsed < 0) {
                MpFeedback.show(this, "Invalid hex address", null);
                return;
            }
            saveGotoHistory(String.format(Locale.US, "%08X", parsed & 0xFFFFFFFFL));
            boolean isVa = typeSpinner.getSelectedItemPosition() == 0;
            long targetVa = isVa ? parsed : convertAddress(parsed, false);
            long targetOff = isVa ? convertAddress(parsed, true) : parsed;
            if (targetVa < 0 && targetOff < 0) {
                MpFeedback.show(this, "Address not mapped", null);
                return;
            }
            if (targetVa < 0) targetVa = targetOff;
            jumpToVa(targetVa, targetOff);
        });
        showDialog(b);
    }

    private boolean soEditorShowExtraPref() {
        try {
            return PreferenceManager.getDefaultSharedPreferences(this)
                    .getBoolean("so_editor_show_extra", true);
        } catch (Exception e) {
            return true;
        }
    }

    private boolean soEditorReadableNamesPref() {
        try {
            return PreferenceManager.getDefaultSharedPreferences(this)
                    .getBoolean("so_editor_readable_names", false);
        } catch (Exception e) {
            return false;
        }
    }

    private void setSoEditorReadableNamesPref(boolean readable) {
        try {
            PreferenceManager.getDefaultSharedPreferences(this).edit()
                    .putBoolean("so_editor_readable_names", readable).apply();
        } catch (Exception ignored) {
        }
    }

    private long convertAddress(long addr, boolean vaToOff) {
        if (soPath == null) return -1;
        try (RandomAccessFile localRaf = new RandomAccessFile(new File(soPath), "r");
             ElfParser localElf = new ElfParser(localRaf)) {
            return vaToOff ? localElf.addrToOffset(addr) : localElf.offsetToAddr(addr);
        } catch (Exception ignored) {
            return -1;
        }
    }

    private List<String> loadGotoHistory() {
        SharedPreferences sp = getSharedPreferences(PREF_GOTO_HISTORY, MODE_PRIVATE);
        String raw = sp.getString("items", "");
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String s : raw.split(",")) {
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private void saveGotoHistory(String hex) {
        List<String> hist = loadGotoHistory();
        hist.remove(hex);
        hist.add(0, hex);
        if (hist.size() > MAX_GOTO_HISTORY) {
            hist = hist.subList(0, MAX_GOTO_HISTORY);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hist.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(hist.get(i));
        }
        getSharedPreferences(PREF_GOTO_HISTORY, MODE_PRIVATE).edit()
                .putString("items", sb.toString()).apply();
    }

    private void jumpToVa(long targetVa, long targetOff) {
        FunctionEntry match = null;
        for (FunctionEntry fe : allFunctions) {
            if (fe.va == targetVa) {
                match = fe;
                break;
            }
            if (fe.size > 0 && targetVa >= fe.va && targetVa < fe.va + fe.size) {
                match = fe;
                break;
            }
        }
        if (match == null) {
            match = new FunctionEntry();
            match.name = String.format(Locale.US, "sub_%x", targetVa & 0xFFFFFFFFL);
            match.rawName = match.name;
            match.va = targetVa;
            match.fileOffset = targetOff >= 0 ? targetOff : targetVa;
            match.size = 64;
            match.isDart = isDart;
        }
        closeOverlayScreen();
        openFunctionDetail(match, FunctionDetailActivity.TAB_DISASSEMBLY, false);
    }

    private void openFileMarksScreen() {
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int primary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        LinearLayout screen = createOverlayScaffold("File marks", false);

        // Search bar
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceVariant, Color.TRANSPARENT));
        searchRow.setPadding(dp(12), dp(8), dp(12), dp(8));

        ImageView sIcon = new ImageView(this);
        sIcon.setImageResource(R.drawable.baseline_search_24);
        sIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
        DrawableCompat.setTint(sIcon.getDrawable(), onSurfaceVariant);

        AppCompatEditText searchEt = new AppCompatEditText(this);
        searchEt.setHint("Search");
        searchEt.setSingleLine(true);
        searchEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        searchEt.setTextColor(onSurface);
        searchEt.setHintTextColor(onSurfaceVariant);
        searchEt.setBackground(null);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        etLp.setMarginStart(dp(8));
        searchEt.setLayoutParams(etLp);
        AppFont.applyTo(searchEt);

        searchRow.addView(sIcon);
        searchRow.addView(searchEt);
        screen.addView(searchRow);

        // Section header
        TextView header = new TextView(this);
        header.setText("File marks");
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        header.setTypeface(null, Typeface.BOLD);
        header.setTextColor(primary);
        header.setPadding(dp(16), dp(12), dp(16), dp(6));
        AppFont.applyTo(header);
        screen.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        screen.addView(scroll);

        Runnable render = () -> {
            list.removeAllViews();
            String q = searchEt.getText() != null ? searchEt.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
            List<FileMarkItem> items = loadFileMarks();
            int shown = 0;
            for (FileMarkItem fm : items) {
                if (!q.isEmpty()) {
                    String hay = (fm.label + " " + fm.kindLabel + " " + Long.toHexString(fm.va)).toLowerCase(Locale.ROOT);
                    if (!hay.contains(q)) continue;
                }
                shown++;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(12), dp(12), dp(12));
                row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
                row.setClickable(true);
                row.setFocusable(true);

                LinearLayout textCol = new LinearLayout(this);
                textCol.setOrientation(LinearLayout.VERTICAL);
                textCol.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView tvTitle = new TextView(this);
                tvTitle.setText(fm.label);
                tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                tvTitle.setTextColor(onSurface);
                tvTitle.setSingleLine(true);
                tvTitle.setEllipsize(TextUtils.TruncateAt.END);
                AppFont.applyTo(tvTitle);

                TextView tvSub = new TextView(this);
                tvSub.setText(String.format(Locale.US, "%s · VA %08X", fm.kindLabel, fm.va & 0xFFFFFFFFL));
                tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                tvSub.setTextColor(onSurfaceVariant);
                AppFont.applyTo(tvSub);

                textCol.addView(tvTitle);
                textCol.addView(tvSub);

                ImageButton del = new ImageButton(this);
                del.setImageResource(R.drawable.ic_close);
                del.setContentDescription("Remove");
                del.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
                del.setLayoutParams(new LinearLayout.LayoutParams(dp(36), dp(36)));
                DrawableCompat.setTint(del.getDrawable(), onSurfaceVariant);
                del.setOnClickListener(v -> {
                    setFunctionMeta(fm.kind, fm.va, "");
                    if (functionAdapter != null) functionAdapter.notifyDataSetChanged();
                    openFileMarksScreen();
                });

                row.addView(textCol);
                row.addView(del);
                row.setOnClickListener(v -> jumpToVa(fm.va, convertAddress(fm.va, true)));
                list.addView(row);
            }
            if (shown == 0) {
                TextView empty = new TextView(this);
                empty.setText("No data yet");
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                empty.setTextColor(onSurfaceVariant);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(dp(16), dp(64), dp(16), dp(64));
                AppFont.applyTo(empty);
                list.addView(empty);
            }
        };

        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        render.run();
    }

    private static final class FileMarkItem {
        final String kind;
        final String kindLabel;
        final long va;
        final String label;
        FileMarkItem(String kind, String kindLabel, long va, String label) {
            this.kind = kind;
            this.kindLabel = kindLabel;
            this.va = va;
            this.label = label;
        }
    }

    private List<FileMarkItem> loadFileMarks() {
        List<FileMarkItem> out = new ArrayList<>();
        if (soPath == null) return out;
        Map<String, ?> all = getSharedPreferences("so_editor_fn_meta", MODE_PRIVATE).getAll();
        String pBm = "bm:" + soPath + ":";
        String pNote = "note:" + soPath + ":";
        String pAlias = "alias:" + soPath + ":";
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String k = e.getKey();
            String v = e.getValue() != null ? e.getValue().toString() : "";
            if (v.isEmpty()) continue;
            try {
                if (k.startsWith(pBm)) {
                    long va = Long.parseLong(k.substring(pBm.length()));
                    out.add(new FileMarkItem("bm", "Bookmark", va, findFunctionName(va)));
                } else if (k.startsWith(pNote)) {
                    long va = Long.parseLong(k.substring(pNote.length()));
                    out.add(new FileMarkItem("note", "Note", va, v));
                } else if (k.startsWith(pAlias)) {
                    long va = Long.parseLong(k.substring(pAlias.length()));
                    out.add(new FileMarkItem("alias", "Alias", va, v));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        Collections.sort(out, Comparator.comparingLong(a -> a.va));
        return out;
    }

    private String findFunctionName(long va) {
        for (FunctionEntry fe : allFunctions) {
            if (fe.va == va && fe.name != null && !fe.name.isEmpty()) return fe.name;
        }
        return String.format(Locale.US, "sub_%x", va & 0xFFFFFFFFL);
    }

    private void openChangesScreen() {
        int primary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout screen = createOverlayScaffold("Changes", true);

        TextView header = new TextView(this);
        header.setText("Changes");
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
        changesEmptyView.setText("No data yet");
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
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        List<ElfPatch> patches = patchQueue.all();
        if (patches.isEmpty()) {
            if (changesEmptyView != null) {
                changesEmptyView.setText("No data yet");
                changesListContainer.addView(changesEmptyView);
            }
            return;
        }
        for (ElfPatch patch : patches) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));

            CheckBox cb = new CheckBox(this);
            cb.setChecked(patch.enabled);
            cb.setOnCheckedChangeListener((btn, isChecked) -> {
                boolean prev = patch.enabled;
                if (prev != isChecked) {
                    patchQueue.setEnabled(patch.id, isChecked);
                    recordPatchToggle(patch, prev, isChecked);
                    updateSaveButtonState();
                    updateOverlaySaveButton();
                    if (currentTab == TAB_STRUCTURE) renderStructureTab();
                }
            });

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            col.setPadding(dp(6), 0, dp(6), 0);

            TextView tvTitle = new TextView(this);
            tvTitle.setText(patch.label != null && !patch.label.isEmpty() ? patch.label : "Patch");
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
            del.setContentDescription("Delete patch");
            del.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
            del.setLayoutParams(new LinearLayout.LayoutParams(dp(36), dp(36)));
            DrawableCompat.setTint(del.getDrawable(), onSurfaceVariant);
            del.setOnClickListener(v -> {
                patchQueue.remove(patch.id);
                recordPatchRemove(patch);
                updateSaveButtonState();
                updateOverlaySaveButton();
                if (currentTab == TAB_STRUCTURE) renderStructureTab();
                renderChangesList();
            });

            row.addView(cb);
            row.addView(col);
            row.addView(del);
            changesListContainer.addView(row);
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

    private void showCreditsDialog() {
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int primary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(16), dp(24), dp(8));
        scroll.addView(content);

        TextView createdHeader = new TextView(this);
        createdHeader.setText("Created By");
        createdHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        createdHeader.setTypeface(null, Typeface.BOLD);
        createdHeader.setTextColor(primary);
        AppFont.applyTo(createdHeader);
        content.addView(createdHeader);

        TextView nameTv = new TextView(this);
        nameTv.setText("Tawhid Islam");
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        nameTv.setTypeface(null, Typeface.BOLD);
        nameTv.setTextColor(onSurface);
        nameTv.setPadding(0, dp(4), 0, dp(2));
        AppFont.applyTo(nameTv);
        content.addView(nameTv);

        final String githubUrl = "https://github.com/mdtawhidislamtg";
        TextView githubTv = new TextView(this);
        githubTv.setText(githubUrl);
        githubTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        githubTv.setTextColor(primary);
        githubTv.setPaintFlags(githubTv.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        githubTv.setPadding(0, dp(2), 0, dp(8));
        githubTv.setClickable(true);
        githubTv.setFocusable(true);
        githubTv.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(githubUrl)));
            } catch (Exception ignored) {
                MpFeedback.show(this, githubUrl, null);
            }
        });
        AppFont.applyTo(githubTv);
        content.addView(githubTv);

        TextView createdDesc = new TextView(this);
        createdDesc.setText("The original SO Editor feature was designed and developed entirely from scratch by Tawhid Islam.");
        createdDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        createdDesc.setTextColor(onSurfaceVariant);
        createdDesc.setPadding(0, 0, 0, dp(16));
        AppFont.applyTo(createdDesc);
        content.addView(createdDesc);

        View div = new View(this);
        div.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1);
        dlp.bottomMargin = dp(16);
        div.setLayoutParams(dlp);
        content.addView(div);

        TextView contribHeader = new TextView(this);
        contribHeader.setText("Contributions");
        contribHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        contribHeader.setTypeface(null, Typeface.BOLD);
        contribHeader.setTextColor(primary);
        AppFont.applyTo(contribHeader);
        content.addView(contribHeader);

        TextView contribDesc = new TextView(this);
        contribDesc.setText("Future contributors who improve, modify, or extend this feature may be credited in this section. The original \"Created By\" credit above must never be removed, replaced, or overwritten.");
        contribDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        contribDesc.setTextColor(onSurfaceVariant);
        contribDesc.setPadding(0, dp(4), 0, dp(4));
        AppFont.applyTo(contribDesc);
        content.addView(contribDesc);

        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle("SO Editor Credits");
        b.setView(scroll);
        b.setPositiveButton(android.R.string.ok, null);
        showDialog(b);
    }

    private void showDataSheet() {
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(R.string.so_editor_data);
        CharSequence[] items = {
                getString(R.string.so_editor_patch_add),
                getString(R.string.so_editor_data_inspect),
                getString(R.string.so_editor_data_copy_summary),
                getString(R.string.so_editor_data_export),
                getString(R.string.so_editor_data_save),
                getString(R.string.reload)
        };
        b.setItems(items, (d, which) -> {
            d.dismiss();
            switch (which) {
                case 0: showAddPatchDialog(); break;
                case 1: showInspectOffsetDialog(); break;
                case 2: copyStructureSummary(); break;
                case 3: exportPatchedCopy(); break;
                case 4: confirmApplyPatches(); break;
                case 5: reloadFromDisk(); break;
                default: break;
            }
        });
        b.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        showDialog(b);
    }

    private void showAddPatchDialog() {
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(R.string.so_editor_patch_add_title);
        Context ctx = b.getContext();
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(12), dp(20), dp(4));

        final TextInputLayout offsetField = MpFields.outlinedText(ctx,
                getString(R.string.so_editor_patch_offset_label),
                getString(R.string.so_editor_patch_offset_hint), false);
        final TextInputLayout bytesField = MpFields.outlinedText(ctx,
                getString(R.string.so_editor_patch_bytes_label),
                getString(R.string.so_editor_patch_bytes_hint), false);
        final TextInputLayout labelField = MpFields.outlinedText(ctx,
                getString(R.string.so_editor_patch_label_label), null, false);

        LinearLayout.LayoutParams fieldLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fieldLp.bottomMargin = dp(8);
        content.addView(offsetField, fieldLp);
        content.addView(bytesField, fieldLp);
        content.addView(labelField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(content);
        b.setView(scroll);
        b.setNegativeButton(R.string.cancel, (d, w) -> d.dismiss());
        b.setPositiveButton(R.string.add, null);
        AlertDialog dialog = showDialog(b);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            MpFields.setError(offsetField, null);
            MpFields.setError(bytesField, null);
            EditText offsetInput = offsetField.getEditText();
            EditText bytesInput = bytesField.getEditText();
            EditText labelInput = labelField.getEditText();
            String offsetText = offsetInput != null && offsetInput.getText() != null
                    ? offsetInput.getText().toString() : "";
            String bytesText = bytesInput != null && bytesInput.getText() != null
                    ? bytesInput.getText().toString() : "";
            String labelText = labelInput != null && labelInput.getText() != null
                    ? labelInput.getText().toString() : "";
            long offset;
            byte[] bytes;
            try {
                offset = ElfPatchQueue.parseOffset(offsetText);
            } catch (IOException e) {
                MpFields.setError(offsetField, Exceptions.briefMessage(e));
                return;
            }
            try {
                bytes = ElfPatchQueue.parseHex(bytesText);
            } catch (IOException e) {
                MpFields.setError(bytesField, Exceptions.briefMessage(e));
                return;
            }
            if (soPath == null) return;
            try {
                ElfPatch patch = patchQueue.add(new File(soPath), offset, bytes, labelText);
                recordPatchAdd(patch);
                dialog.dismiss();
                updateSaveButtonState();
                updateOverlaySaveButton();
                if (currentTab == TAB_STRUCTURE) renderStructureTab();
                MpFeedback.show(this, getString(R.string.so_editor_patch_added, patch.label),
                        bottomBar);
            } catch (IOException e) {
                String msg = Exceptions.briefMessage(e);
                MpFields.setError(offsetField, msg);
                MpFeedback.show(this, getString(R.string.so_editor_patch_add_failed, msg),
                        bottomBar);
            }
        });
    }

    private void showInspectOffsetDialog() {
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(R.string.so_editor_data_inspect_title);
        Context ctx = b.getContext();
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(12), dp(20), dp(4));
        final TextInputLayout offsetField = MpFields.outlinedText(ctx,
                getString(R.string.so_editor_patch_offset_label),
                getString(R.string.so_editor_patch_offset_hint), false);
        content.addView(offsetField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(content);
        b.setView(scroll);
        b.setNegativeButton(R.string.cancel, (d, w) -> d.dismiss());
        b.setPositiveButton(R.string.so_editor_data_inspect_ok, null);
        AlertDialog dialog = showDialog(b);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            MpFields.setError(offsetField, null);
            EditText input = offsetField.getEditText();
            String text = input != null && input.getText() != null
                    ? input.getText().toString() : "";
            long offset;
            try {
                offset = ElfPatchQueue.parseOffset(text);
            } catch (IOException e) {
                MpFields.setError(offsetField, Exceptions.briefMessage(e));
                return;
            }
            if (soPath == null) return;
            final File source = new File(soPath);
            AppExecutors.io().execute(() -> {
                byte[] bytes = null;
                String error = null;
                try (RandomAccessFile raf = new RandomAccessFile(source, "r")) {
                    if (offset < 0 || offset >= raf.length()) {
                        error = getString(R.string.so_editor_data_inspect_invalid);
                    } else {
                        int len = (int) Math.min(128L, raf.length() - offset);
                        bytes = new byte[len];
                        raf.seek(offset);
                        raf.readFully(bytes);
                    }
                } catch (Exception ex) {
                    error = Exceptions.briefMessage(ex);
                }
                final byte[] data = bytes;
                final String err = error;
                final long startOffset = offset;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (err != null) {
                        MpFeedback.show(this,
                                getString(R.string.so_editor_data_inspect_failed, err), bottomBar);
                    } else {
                        dialog.dismiss();
                        showHexDumpDialog(startOffset, data);
                    }
                });
            });
        });
    }

    private void showHexDumpDialog(long offset, byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < data.length; i += 16) {
            sb.append(String.format(Locale.US, "%08X  ", offset + i));
            for (int j = 0; j < 16; j++) {
                if (i + j < data.length) {
                    sb.append(String.format(Locale.US, "%02X ", data[i + j] & 0xFF));
                } else {
                    sb.append("   ");
                }
            }
            sb.append(' ');
            for (int j = 0; j < 16 && i + j < data.length; j++) {
                int c = data[i + j] & 0xFF;
                sb.append(c >= 0x20 && c < 0x7F ? (char) c : '.');
            }
            sb.append('\n');
        }
        final String dump = sb.toString();
        final String offsetHex = String.format(Locale.US, "0x%X", offset);
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(getString(R.string.so_editor_hex_dump_title, offsetHex));
        Context ctx = b.getContext();
        TextView view = new TextView(ctx);
        view.setText(dump);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        // Data text keeps the monospace family by design (UI standard section 9).
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT));
        view.setTextIsSelectable(true);
        view.setPadding(dp(16), dp(12), dp(16), dp(12));
        ScrollView vertical = new ScrollView(ctx);
        android.widget.HorizontalScrollView horizontal = new android.widget.HorizontalScrollView(ctx);
        horizontal.addView(view);
        vertical.addView(horizontal);
        b.setView(vertical);
        b.setNeutralButton(R.string.so_editor_hex_dump_copy, (d, w) ->
                copyText(getString(R.string.so_editor_hex_dump_title, offsetHex), dump,
                        R.string.so_editor_hex_dump_copied));
        b.setPositiveButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        showDialog(b);
    }

    private void copyText(String label, String text, int feedbackRes) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText(label, text));
        MpFeedback.show(this, getString(feedbackRes), bottomBar);
    }

    private void copyStructureSummary() {
        if (structureHeader == null) {
            MpFeedback.show(this, getString(R.string.so_editor_metadata_not_ready), bottomBar);
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.so_editor_title)).append(": ").append(fileName).append('\n');
        sb.append(getString(R.string.so_editor_summary_path, soPath == null ? "" : soPath)).append('\n');
        sb.append(getString(R.string.so_editor_summary_meta, structureHeader.metaStrip())).append('\n');
        sb.append(getString(R.string.so_editor_summary_size, structureHeader.fileSize)).append('\n');
        if (structureHeader.sha256 != null && !structureHeader.sha256.isEmpty()) {
            sb.append(getString(R.string.so_editor_summary_sha, structureHeader.sha256)).append('\n');
        }
        for (int cat = 0; cat < ElfStructureData.CAT_COUNT; cat++) {
            sb.append(getString(R.string.so_editor_summary_line,
                    getString(categoryTitleRes(cat)), structureHeader.countFor(cat))).append('\n');
        }
        ExtraLoadResult sec = extraResults[ElfStructureData.EXTRA_SECURITY];
        if (sec != null && sec.security != null) {
            sb.append(getString(R.string.so_editor_summary_security, sec.security.summary())).append('\n');
        }
        ExtraLoadResult flutter = extraResults[ElfStructureData.EXTRA_FLUTTER];
        if (flutter != null && flutter.snapshot != null) {
            sb.append(getString(R.string.so_editor_summary_flutter, flutter.snapshot.summary())).append('\n');
        }
        copyText(getString(R.string.so_editor_copy_summary_title), sb.toString(), R.string.copied);
    }

    private void exportPatchedCopy() {
        if (savingPatches) return;
        if (!patchQueue.hasEnabledPatches()) {
            MpFeedback.show(this, getString(R.string.so_editor_patch_none), bottomBar);
            return;
        }
        if (soPath == null) return;
        final File source = new File(soPath);
        final List<ElfPatch> patches = new ArrayList<>(patchQueue.enabled());
        final Context appContext = getApplicationContext();
        AppExecutors.io().execute(() -> {
            try {
                File base = appContext.getExternalFilesDir(null);
                if (base == null) base = appContext.getCacheDir();
                File outDir = new File(base, "so-editor-exports");
                if (!outDir.isDirectory() && !outDir.mkdirs()) {
                    throw new IOException("Export directory is not available");
                }
                File temp = ElfSavePipeline.buildPatchedCopy(source, patches, outDir);
                File dest = new File(outDir, source.getName() + ".patched");
                if (dest.exists() && !dest.delete()) {
                    //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                    throw new IOException("Cannot replace " + dest.getName());
                }
                if (!temp.renameTo(dest)) {
                    //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                    throw new IOException("Cannot create " + dest.getName());
                }
                final String path = dest.getAbsolutePath();
                AppExecutors.runOnUiIfAlive(this, () ->
                        MpFeedback.show(this, getString(R.string.so_editor_exported, path), bottomBar));
            } catch (Exception e) {
                final String msg = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () ->
                        MpFeedback.show(this, getString(R.string.so_editor_export_failed, msg), bottomBar));
            }
        });
    }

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
        showDialog(b);
    }

    private void applyPatches() {
        if (savingPatches || soPath == null) return;
        savingPatches = true;
        updateSaveButtonState();
        final File target = new File(soPath);
        final String rootOriginal = originalPath;
        final List<ElfPatch> patches = new ArrayList<>(patchQueue.enabled());
        final Context appContext = getApplicationContext();
        MpFeedback.show(this, getString(R.string.saving), bottomBar);
        AppExecutors.io().execute(() -> {
            String backupPath = null;
            String error = null;
            boolean localSaved = false;
            try {
                boolean rootDifferent = rootOriginal != null
                        && !rootOriginal.equals(target.getAbsolutePath());
                if (rootDifferent && ServiceLocator.get().genBackup()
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
                        writeBackSource = ElfSavePipeline.buildPatchedCopy(target, patches, cacheDir);
                    }
                    try {
                        PrivilegeManager.Staging.writeBack(appContext, writeBackSource, rootOriginal);
                    } finally {
                        if (!localSaved && writeBackSource != null) {
                            //noinspection ResultOfMethodCallIgnored
                            writeBackSource.delete();
                        }
                    }
                    if (backupPath == null) backupPath = rootOriginal + ".bak";
                }
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }
            final String resultError = error;
            final String resultBackup = backupPath;
            final boolean resultLocalSaved = localSaved;
            AppExecutors.runOnUiIfAlive(this, () -> {
                savingPatches = false;
                if (resultError != null) {
                    updateSaveButtonState();
                    MpFeedback.show(this,
                            getString(R.string.so_editor_save_failed, resultError), bottomBar);
                } else {
                    patchQueue.clear();
                    extraExpanded[ElfStructureData.EXTRA_PATCH] = false;
                    updateSaveButtonState();
                    if (resultLocalSaved) {
                        Intent resultData = new Intent().setData(android.net.Uri.fromFile(target));
                        if (originalPath != null) resultData.putExtra(EXTRA_ORIGINAL_PATH, originalPath);
                        if (zipFilePath != null) resultData.putExtra(EXTRA_ZIP_PATH, zipFilePath);
                        if (zipEntryPath != null) resultData.putExtra(EXTRA_ZIP_ENTRY, zipEntryPath);
                        pendingEditResult = resultData;
                        setEditorResult(757, resultData);
                    }
                    MpFeedback.show(this, getString(R.string.so_editor_saved_with_backup,
                            resultBackup == null ? "-" : resultBackup), bottomBar);
                    reloadFromDiskInternal(false);
                }
            });
        });
    }

    private void reloadFromDisk() {
        MpFeedback.show(this, getString(R.string.so_editor_reloaded), bottomBar);
        reloadFromDiskInternal(true);
    }

    private void reloadFromDiskInternal(boolean clearPatches) {
        structureLoadToken++;
        if (clearPatches) {
            patchQueue.clear();
            updateSaveButtonState();
        }
        structureHeader = null;
        structureHeaderError = null;
        structureSearchQuery = "";
        structureSearchLoading = false;
        for (int i = 0; i < ElfStructureData.CAT_COUNT; i++) {
            categoryExpanded[i] = false;
            categoryLoading[i] = false;
            categoryVisible[i] = 0;
            categoryEntries[i] = null;
        }
        for (int i = 0; i < ElfStructureData.EXTRA_COUNT; i++) {
            extraExpanded[i] = false;
            extraLoading[i] = false;
            extraLoaded[i] = false;
            extraVisibleRows[i] = 0;
            extraEntries[i] = null;
            extraResults[i] = null;
        }
        loaded = false;
        loading = false;
        if (searchInput != null && searchInput.length() > 0) {
            searchInput.setText("");
        }
        if (currentTab == TAB_STRUCTURE) renderStructureTab();
        loadElf();
    }

    private void showPatchActions(ElfPatch patch) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(this);
        b.setTitle(patch.label);
        CharSequence[] items = {
                getString(patch.enabled
                        ? R.string.so_editor_patch_toggle_disable
                        : R.string.so_editor_patch_toggle_enable),
                getString(R.string.so_editor_patch_view_diff),
                getString(R.string.so_editor_patch_remove)
        };
        b.setItems(items, (d, which) -> {
            d.dismiss();
            if (which == 0) {
                patchQueue.setEnabled(patch.id, !patch.enabled);
                updateSaveButtonState();
                renderStructureTab();
            } else if (which == 1) {
                showPatchDiff(patch);
            } else {
                patchQueue.remove(patch.id);
                updateSaveButtonState();
                renderStructureTab();
                MpFeedback.show(this, getString(R.string.so_editor_patch_removed), bottomBar);
            }
        });
        b.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        showDialog(b);
    }

    private void showPatchDiff(ElfPatch patch) {
        ElfStructureData.Entry e = new ElfStructureData.Entry();
        e.category = 100 + ElfStructureData.EXTRA_PATCH;
        e.name = getString(R.string.so_editor_patch_diff_name,
                String.format(Locale.US, "0x%X", patch.offset));
        e.subtitle = patch.label;
        e.detail(getString(R.string.so_editor_field_label), patch.label);
        e.detail(getString(R.string.so_editor_field_file_offset),
                "0x" + Long.toHexString(patch.offset));
        e.detail(getString(R.string.so_editor_field_size),
                patch.replacement.length + " B");
        e.detail(getString(R.string.so_editor_field_state), getString(patch.enabled
                ? R.string.so_editor_patch_state_enabled
                : R.string.so_editor_patch_state_disabled));
        e.detail(getString(R.string.so_editor_field_original_bytes),
                ElfPatchQueue.toHex(patch.original));
        e.detail(getString(R.string.so_editor_field_replacement_bytes),
                ElfPatchQueue.toHex(patch.replacement));
        showEntryDetail(e);
    }


    // ========================================================================
    // Search tab UI (additive feature)
    // ========================================================================

    private void buildSearchTabUi() {
        if (searchTabBuilt) return;
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        // ---- Search trigger bar ----
        searchTriggerBar = new LinearLayout(this);
        searchTriggerBar.setOrientation(LinearLayout.HORIZONTAL);
        searchTriggerBar.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        searchTriggerBar.setPadding(dp(16), dp(12), dp(16), dp(12));
        searchTriggerBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageButton searchIcon = new ImageButton(this);
        searchIcon.setImageResource(R.drawable.baseline_search_24);
        searchIcon.setContentDescription("Search SO file");
        searchIcon.setBackground(null);
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        siLp.gravity = Gravity.CENTER_VERTICAL;
        siLp.setMarginEnd(dp(8));
        searchIcon.setLayoutParams(siLp);
        DrawableCompat.setTint(searchIcon.getDrawable(), onSurfaceVariant);

        TextView triggerLabel = new TextView(this);
        triggerLabel.setText(getString(R.string.so_editor_search_tab_trigger));
        triggerLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        triggerLabel.setTextColor(onSurfaceVariant);
        triggerLabel.setGravity(Gravity.CENTER_VERTICAL);
        AppFont.applyTo(triggerLabel);

        searchTriggerBar.addView(searchIcon);
        searchTriggerBar.addView(triggerLabel);
        searchTriggerBar.setClickable(true);
        searchTriggerBar.setFocusable(true);
        searchTriggerBar.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        searchTriggerBar.setOnClickListener(v -> showSearchDialog());

        searchTriggerDiv = new View(this);
        searchTriggerDiv.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        searchTriggerDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));

        body.addView(searchTriggerBar);
        body.addView(searchTriggerDiv);

        // ---- Search status / filter sub-bar ----
        searchStatusBar = new LinearLayout(this);
        searchStatusBar.setOrientation(LinearLayout.HORIZONTAL);
        searchStatusBar.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        searchStatusBar.setPadding(dp(16), dp(10), dp(16), dp(10));
        searchStatusBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageButton filterIcon = new ImageButton(this);
        filterIcon.setImageResource(R.drawable.baseline_filter_list_24);
        filterIcon.setContentDescription("Filter");
        filterIcon.setBackground(null);
        LinearLayout.LayoutParams fiLp = new LinearLayout.LayoutParams(dp(36), dp(36));
        fiLp.setMarginEnd(dp(8));
        filterIcon.setLayoutParams(fiLp);
        DrawableCompat.setTint(filterIcon.getDrawable(), onSurfaceVariant);

        searchStatusText = new TextView(this);
        searchStatusText.setText(getString(R.string.so_editor_search_status_none));
        searchStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        searchStatusText.setTextColor(onSurfaceVariant);
        searchStatusText.setGravity(Gravity.CENTER_VERTICAL);
        AppFont.applyTo(searchStatusText);

        searchStatusBar.addView(filterIcon);
        searchStatusBar.addView(searchStatusText);

        searchStatusDiv = new View(this);
        searchStatusDiv.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        searchStatusDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));

        searchStatusBar.setClickable(true);
        searchStatusBar.setFocusable(true);
        searchStatusBar.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        searchStatusBar.setOnClickListener(v -> showSearchDialog());

        body.addView(searchStatusBar);
        body.addView(searchStatusDiv);

        // ---- Search results container ----
        searchResultsContainer = new LinearLayout(this);
        searchResultsContainer.setOrientation(LinearLayout.VERTICAL);
        searchResultsContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(searchResultsContainer);

        // Empty view
        searchEmptyView = new TextView(this);
        searchEmptyView.setText(getString(R.string.so_editor_search_empty));
        searchEmptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        searchEmptyView.setTextColor(onSurfaceVariant);
        searchEmptyView.setGravity(Gravity.CENTER);
        searchEmptyView.setPadding(0, dp(48), 0, dp(48));
        AppFont.applyTo(searchEmptyView);
        searchEmptyView.setVisibility(View.GONE);
        body.addView(searchEmptyView);

        // Progress bar (shown while searching)
        searchProgress = new ProgressBar(this, null, android.R.attr.progressBarStyle);
        searchProgress.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        searchProgress.setVisibility(View.GONE);
        body.addView(searchProgress);

        // Initially GONE until Search tab is selected
        searchTriggerBar.setVisibility(View.GONE);
        searchTriggerDiv.setVisibility(View.GONE);
        searchStatusBar.setVisibility(View.GONE);
        searchStatusDiv.setVisibility(View.GONE);
        searchResultsContainer.setVisibility(View.GONE);
        searchEmptyView.setVisibility(View.GONE);
        searchProgress.setVisibility(View.GONE);

        searchTabBuilt = true;
    }

    private void refreshSearchStatus() {
        if (searchStatusText == null) return;
        if (currentSearchQuery == null || currentSearchQuery.isEmpty()) {
            searchStatusText.setText(getString(R.string.so_editor_search_status_none));
        } else {
            String typeLabel;
            switch (searchType) {
                case SEARCH_TYPE_IMMEDIATE: typeLabel = getString(R.string.so_editor_search_type_immediate); break;
                case SEARCH_TYPE_TEXT_BYTES: typeLabel = getString(R.string.so_editor_search_type_text_bytes); break;
                case SEARCH_TYPE_HEX: typeLabel = getString(R.string.so_editor_search_type_hex); break;
                case SEARCH_TYPE_INTEGER: typeLabel = getString(R.string.so_editor_search_type_integer); break;
                case SEARCH_TYPE_ASSEMBLY:
                default: typeLabel = getString(R.string.so_editor_search_type_assembly); break;
            }
            searchStatusText.setText(typeLabel + " · \"" + currentSearchQuery + "\" · "
                    + filteredSearchResults.size() + " matches");
        }
    }

    private void showSearchDialog() {
        SharedPreferences prefs = getSharedPreferences(PREF_SEARCH_HISTORY, Context.MODE_PRIVATE);
        Set<String> history = prefs.getStringSet(PREF_SEARCH_HISTORY, new java.util.HashSet<>());

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        View dialogView = LayoutInflater.from(this).inflate(
                android.R.layout.select_dialog_singlechoice, null, false);
        // Build a custom dialog layout instead
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(20));
        root.setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));

        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int colorPrimary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        // Title
        TextView title = new TextView(dialogContext);
        title.setText(getString(R.string.so_editor_search_dialog_title));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(onSurface);
        title.setPadding(0, 0, 0, dp(16));
        AppFont.applyTo(title);
        root.addView(title);

        // Query input + history dropdown
        LinearLayout queryRow = new LinearLayout(dialogContext);
        queryRow.setOrientation(LinearLayout.HORIZONTAL);
        queryRow.setGravity(Gravity.CENTER_VERTICAL);
        queryRow.setPadding(0, 0, 0, dp(16));

        AutoCompleteTextView queryInput = new AutoCompleteTextView(dialogContext);
        queryInput.setHint(getString(R.string.so_editor_search_tab_trigger));
        queryInput.setHintTextColor(onSurfaceVariant);
        queryInput.setTextColor(onSurface);
        queryInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        queryInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        queryInput.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(queryInput);

        // Load history into adapter
        List<String> historyList = new ArrayList<>(history);
        Collections.reverse(historyList); // most recent first
        ArrayAdapter<String> historyAdapter = new ArrayAdapter<>(dialogContext,
                android.R.layout.simple_dropdown_item_1line, historyList);
        queryInput.setAdapter(historyAdapter);

        ImageButton historyBtn = new ImageButton(dialogContext);
        historyBtn.setImageResource(R.drawable.arrow_drop_down_24px);
        historyBtn.setContentDescription(getString(R.string.so_editor_search_history));
        historyBtn.setBackground(null);
        LinearLayout.LayoutParams hbLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        hbLp.gravity = Gravity.CENTER_VERTICAL;
        historyBtn.setLayoutParams(hbLp);
        DrawableCompat.setTint(historyBtn.getDrawable(), onSurfaceVariant);
        historyBtn.setOnClickListener(v -> queryInput.showDropDown());

        queryRow.addView(queryInput);
        queryRow.addView(historyBtn);
        root.addView(queryRow);

        // Type selector
        LinearLayout typeRow = new LinearLayout(dialogContext);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        typeRow.setGravity(Gravity.CENTER_VERTICAL);
        typeRow.setPadding(0, 0, 0, dp(16));

        TextView typeLabel = new TextView(dialogContext);
        typeLabel.setText(getString(R.string.so_editor_search_type_label));
        typeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        typeLabel.setTextColor(onSurfaceVariant);
        AppFont.applyTo(typeLabel);

        Spinner typeSpinner = new Spinner(dialogContext);
        String[] types = {
                getString(R.string.so_editor_search_type_assembly),
                getString(R.string.so_editor_search_type_immediate),
                getString(R.string.so_editor_search_type_text_bytes),
                getString(R.string.so_editor_search_type_hex),
                getString(R.string.so_editor_search_type_integer)
        };
        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(dialogContext,
                android.R.layout.simple_spinner_item, types);
        typeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        typeSpinner.setAdapter(typeAdapter);
        typeSpinner.setSelection(searchType);
        typeSpinner.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        typeSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                searchType = pos;
                updateDialogCheckboxVisibility(matchOperandsCheck, searchType);
                updateDialogHelperText(helperText, searchType);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        typeRow.addView(typeLabel);
        typeRow.addView(typeSpinner);
        root.addView(typeRow);

        // Context-sensitive checkbox
        matchOperandsCheck = new CheckBox(dialogContext);
        matchOperandsCheck.setText(getString(R.string.so_editor_search_operands_checkbox));
        matchOperandsCheck.setChecked(matchOperandsOnly);
        matchOperandsCheck.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        matchOperandsCheck.setTextColor(onSurface);
        matchOperandsCheck.setPadding(0, dp(4), 0, dp(16));
        AppFont.applyTo(matchOperandsCheck);
        updateDialogCheckboxVisibility(matchOperandsCheck, searchType);
        root.addView(matchOperandsCheck);

        matchOperandsCheck.setOnCheckedChangeListener((buttonView, isChecked) -> {
            matchOperandsOnly = isChecked;
        });

        // Helper text
        helperText = new TextView(dialogContext);
        helperText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        helperText.setTextColor(onSurfaceVariant);
        helperText.setPadding(0, dp(4), 0, dp(16));
        helperText.setLineSpacing(dp(2), 1f);
        AppFont.applyTo(helperText);
        updateDialogHelperText(helperText, searchType);
        root.addView(helperText);

        builder.setView(root);
        builder.setPositiveButton(getString(R.string.so_editor_search_ok), (d, w) -> {
            String query = queryInput.getText() != null ? queryInput.getText().toString().trim() : "";
            if (query.isEmpty()) {
                MpFeedback.show(this, "Enter a search query", null);
                return;
            }
            // Save to history
            Set<String> newHistory = new java.util.LinkedHashSet<>(history);
            newHistory.remove(query);
            newHistory.add(query);
            List<String> ordered = new ArrayList<>(newHistory);
            if (ordered.size() > MAX_SEARCH_HISTORY) {
                ordered = new ArrayList<>(ordered.subList(ordered.size() - MAX_SEARCH_HISTORY, ordered.size()));
            }
            prefs.edit().putStringSet(PREF_SEARCH_HISTORY, new java.util.HashSet<>(ordered)).apply();

            currentSearchQuery = query;
            runSearch(query, searchType, matchOperandsOnly);
            d.dismiss();
        });
        builder.setNegativeButton(getString(R.string.so_editor_search_cancel), (d, w) -> d.dismiss());

        AlertDialog dialog = showDialog(builder);
        // Auto-show keyboard
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
    }

    private CheckBox matchOperandsCheck;
    private TextView helperText;

    private void updateDialogCheckboxVisibility(CheckBox check, int type) {
        if (check == null) return;
        check.setVisibility(type == SEARCH_TYPE_ASSEMBLY ? View.VISIBLE : View.GONE);
    }

    private void updateDialogHelperText(TextView helper, int type) {
        if (helper == null) return;
        switch (type) {
            case SEARCH_TYPE_IMMEDIATE:
                helper.setText(getString(R.string.so_editor_search_helper_immediate)); break;
            case SEARCH_TYPE_TEXT_BYTES:
                helper.setText(getString(R.string.so_editor_search_helper_text_bytes)); break;
            case SEARCH_TYPE_HEX:
                helper.setText(getString(R.string.so_editor_search_helper_hex)); break;
            case SEARCH_TYPE_INTEGER:
                helper.setText(getString(R.string.so_editor_search_helper_integer)); break;
            case SEARCH_TYPE_ASSEMBLY:
            default:
                helper.setText(getString(R.string.so_editor_search_helper_assembly)); break;
        }
    }

    private void runSearch(String query, int type, boolean matchOperandsOnly) {
        if (soPath == null) {
            MpFeedback.show(this, "ELF not loaded", null);
            return;
        }
        if (searchProgress != null) searchProgress.setVisibility(View.VISIBLE);
        if (searchResultsContainer != null) searchResultsContainer.setVisibility(View.GONE);
        if (searchEmptyView != null) searchEmptyView.setVisibility(View.GONE);

        final String path = soPath;
        AppExecutors.io().execute(() -> {
            try (RandomAccessFile localRaf = new RandomAccessFile(new File(path), "r");
                 ElfParser localElf = new ElfParser(localRaf)) {
                List<SearchResult> results = new ArrayList<>();
                switch (type) {
                    case SEARCH_TYPE_ASSEMBLY:
                        results = searchAssembly(localElf, query, matchOperandsOnly);
                        break;
                    case SEARCH_TYPE_IMMEDIATE:
                        results = searchImmediate(localElf, query);
                        break;
                    case SEARCH_TYPE_TEXT_BYTES:
                        results = searchTextBytes(localElf, query);
                        break;
                    case SEARCH_TYPE_HEX:
                        results = searchHex(localElf, query);
                        break;
                    case SEARCH_TYPE_INTEGER:
                        results = searchInteger(localElf, query);
                        break;
                }
                final List<SearchResult> finalResults = results;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (searchProgress != null) searchProgress.setVisibility(View.GONE);
                    allSearchResults = finalResults;
                    filteredSearchResults = new ArrayList<>(finalResults);
                    renderSearchResults(filteredSearchResults);
                    refreshSearchStatus();
                });
            } catch (Exception e) {
                final String msg = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (searchProgress != null) searchProgress.setVisibility(View.GONE);
                    if (searchEmptyView != null) {
                        searchEmptyView.setText("Search failed: " + msg);
                        searchEmptyView.setVisibility(View.VISIBLE);
                    }
                    MpFeedback.show(this, "Search failed: " + msg, null);
                });
            }
        });
    }

    private List<SearchResult> searchAssembly(ElfParser localElf, String query, boolean matchOperandsOnly) throws Exception {
        List<SearchResult> results = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        ElfParser.Section[] sections = localElf.sections();
        for (ElfParser.Section sec : sections) {
            if (sec.name == null) continue;
            if (!sec.name.equals(".text") && !sec.name.equals(".plt")
                    && !sec.name.equals(".plt.sec")) continue;
            byte[] data = localElf.readBytes(sec.offset, (int) Math.min(sec.size, 16 * 1024 * 1024));
            if (data == null || data.length == 0) continue;

            // Simple linear scan for ASCII-printable instruction-like sequences
            // This is a best-effort disassembly-independent search
            long secVaddr = sec.addr;
            for (int i = 0; i < data.length - 2; i++) {
                // Look for printable ASCII sequences that could be disassembly text
                boolean printable = true;
                for (int j = 0; j < 4 && i + j < data.length; j++) {
                    byte b = data[i + j];
                    if (b < 0x20 || b > 0x7E) { printable = false; break; }
                }
                if (!printable) continue;

                int end = i;
                while (end < data.length && end - i < 64) {
                    byte b = data[end];
                    if (b < 0x20 || b > 0x7E) break;
                    end++;
                }
                String candidate = new String(data, i, end - i,
                        java.nio.charset.StandardCharsets.US_ASCII);
                String lower = candidate.toLowerCase(Locale.ROOT);
                boolean matches;
                if (matchOperandsOnly) {
                    // Match against operand portion (after first space/tab/comma)
                    int opIdx = lower.indexOf(' ');
                    if (opIdx < 0) opIdx = lower.indexOf('\t');
                    String operandPart = opIdx >= 0 ? lower.substring(opIdx).trim() : lower;
                    matches = operandPart.contains(q);
                } else {
                    matches = lower.contains(q);
                }
                if (matches) {
                    SearchResult r = new SearchResult();
                    r.display = candidate.trim();
                    r.subtitle = "VA " + formatHex(secVaddr != 0 ? secVaddr + i : 0)
                            + " · " + sec.name;
                    r.va = secVaddr != 0 ? secVaddr + i : -1;
                    r.offset = sec.offset + i;
                    r.section = sec.name;
                    r.type = SEARCH_TYPE_ASSEMBLY;
                    results.add(r);
                    if (results.size() >= SEARCH_MAX_RESULTS) return results;
                }
                i = end;
            }
        }
        return results;
    }

    private List<SearchResult> searchImmediate(ElfParser localElf, String query) throws Exception {
        List<SearchResult> results = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        ElfParser.Section[] sections = localElf.sections();
        for (ElfParser.Section sec : sections) {
            if (sec.name == null) continue;
            if (!sec.name.equals(".text")) continue;
            byte[] data = localElf.readBytes(sec.offset, (int) Math.min(sec.size, 16 * 1024 * 1024));
            if (data == null || data.length == 0) continue;

            long secVaddr = sec.addr;
            for (int i = 0; i < data.length; i++) {
                // Scan for #imm patterns in disassembly-like bytes (best effort)
                // Look for hex immediate patterns like #0x10 or #16
                // This is a simplified byte-level scan for common immediate encodings
                if (data[i] == '#') {
                    int end = i + 1;
                    while (end < data.length && end - i < 12) {
                        byte b = data[end];
                        if ((b >= '0' && b <= '9') || (b >= 'a' && b <= 'f')
                                || (b >= 'A' && b <= 'F') || b == 'x' || b == 'X'
                                || b == '-') {
                            end++;
                        } else break;
                    }
                    String imm = new String(data, i + 1, end - i - 1,
                            java.nio.charset.StandardCharsets.US_ASCII);
                    if (imm.toLowerCase(Locale.ROOT).contains(q)) {
                        SearchResult r = new SearchResult();
                        r.display = "#" + imm;
                        r.subtitle = "VA " + formatHex(secVaddr != 0 ? secVaddr + i : 0)
                                + " · " + sec.name;
                        r.va = secVaddr != 0 ? secVaddr + i : -1;
                        r.offset = sec.offset + i;
                        r.section = sec.name;
                        r.type = SEARCH_TYPE_IMMEDIATE;
                        results.add(r);
                        if (results.size() >= SEARCH_MAX_RESULTS) return results;
                    }
                    i = end;
                }
            }
        }
        return results;
    }

    private List<SearchResult> searchTextBytes(ElfParser localElf, String query) throws Exception {
        List<SearchResult> results = new ArrayList<>();
        byte[] queryBytes = query.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (queryBytes.length == 0) return results;

        // Include cached Dart snapshot strings (isolate + VM + pool metadata) first when searching text.
        List<DartObjectPool.DartStringEntry> pool = cachedDartStrings;
        if (pool != null && !pool.isEmpty()) {
            String qLower = query.toLowerCase(Locale.ROOT);
            for (int pi = 0; pi < pool.size() && results.size() < SEARCH_MAX_RESULTS; pi++) {
                DartObjectPool.DartStringEntry de = pool.get(pi);
                String ds = de != null ? de.value : null;
                if (ds != null && ds.toLowerCase(Locale.ROOT).contains(qLower)) {
                    SearchResult r = new SearchResult();
                    r.display = ds.length() > 120 ? ds.substring(0, 120) : ds;
                    String srcName = de.isVm ? "dart_vm" : "dart_iso";
                    r.subtitle = (de.va >= 0 ? "VA " + formatHex(de.va) : "OFF " + formatHex(de.fileOffset >= 0 ? de.fileOffset : pi))
                            + " · " + srcName + (de.directPoolOffsets.length > 0 ? " · pool=" + de.directPoolOffsets.length : "");
                    r.va = de.va;
                    r.offset = de.fileOffset >= 0 ? de.fileOffset : pi;
                    r.section = srcName;
                    r.type = SEARCH_TYPE_TEXT_BYTES;
                    results.add(r);
                }
            }
        }

        ElfParser.Section[] sections = localElf.sections();
        for (ElfParser.Section sec : sections) {
            if (results.size() >= SEARCH_MAX_RESULTS) break;
            if (sec.name == null || sec.size <= 0) continue;
            byte[] data = localElf.readBytes(sec.offset, (int) Math.min(sec.size, 16 * 1024 * 1024));
            if (data == null || data.length == 0) continue;

            long secVaddr = sec.addr;
            int idx = 0;
            while ((idx = ServiceLocator.get().soHexCodec().indexOfBytes(data, queryBytes, idx)) >= 0) {
                int end = Math.min(idx + queryBytes.length + 32, data.length);
                String preview = new String(data, idx, end - idx,
                        java.nio.charset.StandardCharsets.UTF_8);
                SearchResult r = new SearchResult();
                r.display = preview.trim();
                r.subtitle = "VA " + formatHex(secVaddr != 0 ? secVaddr + idx : 0)
                        + " · " + sec.name;
                r.va = secVaddr != 0 ? secVaddr + idx : -1;
                r.offset = sec.offset + idx;
                r.section = sec.name;
                r.type = SEARCH_TYPE_TEXT_BYTES;
                results.add(r);
                if (results.size() >= SEARCH_MAX_RESULTS) break;
                idx += 1;
            }
        }
        return results;
    }

    private List<SearchResult> searchHex(ElfParser localElf, String query) throws Exception {
        List<SearchResult> results = new ArrayList<>();
        byte[] pattern;
        try {
            pattern = ServiceLocator.get().soHexCodec().parseHexBytes(query);
        } catch (IllegalArgumentException e) {
            throw new Exception(getString(R.string.so_editor_search_invalid_hex), e);
        }

        ElfParser.Section[] sections = localElf.sections();
        for (ElfParser.Section sec : sections) {
            if (sec.name == null || sec.size <= 0) continue;
            byte[] data = localElf.readBytes(sec.offset, (int) Math.min(sec.size, 16 * 1024 * 1024));
            if (data == null || data.length == 0) continue;

            long secVaddr = sec.addr;
            int idx = 0;
            while ((idx = ServiceLocator.get().soHexCodec().indexOfBytes(data, pattern, idx)) >= 0) {
                StringBuilder sb = new StringBuilder();
                int end = Math.min(idx + pattern.length, data.length);
                for (int j = idx; j < end; j++) {
                    sb.append(String.format(Locale.US, "%02X ", data[j] & 0xFF));
                }
                SearchResult r = new SearchResult();
                r.display = sb.toString().trim();
                r.subtitle = "VA " + formatHex(secVaddr != 0 ? secVaddr + idx : 0)
                        + " · " + sec.name;
                r.va = secVaddr != 0 ? secVaddr + idx : -1;
                r.offset = sec.offset + idx;
                r.section = sec.name;
                r.type = SEARCH_TYPE_HEX;
                results.add(r);
                if (results.size() >= SEARCH_MAX_RESULTS) return results;
                idx += 1;
            }
        }
        return results;
    }

    private List<SearchResult> searchInteger(ElfParser localElf, String query) throws Exception {
        List<SearchResult> results = new ArrayList<>();
        long value;
        try {
            value = ServiceLocator.get().soNumericRules().parseIntegerInRange(query, Long.MIN_VALUE, Long.MAX_VALUE);
        } catch (IllegalArgumentException e) {
            throw new Exception("Invalid integer: " + query);
        }

        int width = ServiceLocator.get().soNumericRules().integerByteWidth(value);
        byte[] pattern = ServiceLocator.get().soNumericRules().toLittleEndianBytes(value, width);

        ElfParser.Section[] sections = localElf.sections();
        for (ElfParser.Section sec : sections) {
            if (sec.name == null || sec.size <= 0) continue;
            byte[] data = localElf.readBytes(sec.offset, (int) Math.min(sec.size, 16 * 1024 * 1024));
            if (data == null || data.length == 0) continue;

            long secVaddr = sec.addr;
            int idx = 0;
            while ((idx = ServiceLocator.get().soHexCodec().indexOfBytes(data, pattern, idx)) >= 0) {
                StringBuilder sb = new StringBuilder();
                int end = Math.min(idx + width, data.length);
                for (int j = idx; j < end; j++) {
                    sb.append(String.format(Locale.US, "%02X ", data[j] & 0xFF));
                }
                SearchResult r = new SearchResult();
                r.display = sb.toString().trim() + " (" + value + ")";
                r.subtitle = "VA " + formatHex(secVaddr != 0 ? secVaddr + idx : 0)
                        + " · " + sec.name;
                r.va = secVaddr != 0 ? secVaddr + idx : -1;
                r.offset = sec.offset + idx;
                r.section = sec.name;
                r.type = SEARCH_TYPE_INTEGER;
                results.add(r);
                if (results.size() >= SEARCH_MAX_RESULTS) return results;
                idx += 1;
            }
        }
        return results;
    }

    private void renderSearchResults(List<SearchResult> results) {
        if (searchResultsContainer == null) return;
        searchResultsContainer.removeAllViews();
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        if (results.isEmpty()) {
            searchResultsContainer.setVisibility(View.GONE);
            if (searchEmptyView != null) {
                searchEmptyView.setText(getString(R.string.so_editor_search_empty));
                searchEmptyView.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (searchEmptyView != null) searchEmptyView.setVisibility(View.GONE);
        searchResultsContainer.setVisibility(View.VISIBLE);

        int limit = Math.min(results.size(), SEARCH_MAX_RESULTS);
        for (int i = 0; i < limit; i++) {
            searchResultsContainer.addView(makeSearchResultRow(results.get(i), onSurface, onSurfaceVariant));
        }
    }

    private LinearLayout makeSearchResultRow(SearchResult r, int onSurface, int onSurfaceVariant) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.setBackground(ContextCompat.getDrawable(this, R.drawable.bg_ripple));
        row.setClickable(true);
        row.setFocusable(true);

        TextView tvDisplay = new TextView(this);
        tvDisplay.setText(r.display);
        tvDisplay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvDisplay.setTypeface(Typeface.MONOSPACE);
        tvDisplay.setTextColor(onSurface);
        tvDisplay.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(tvDisplay);

        TextView tvSub = new TextView(this);
        tvSub.setText(r.subtitle);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSub.setTextColor(onSurfaceVariant);
        tvSub.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(tvSub);

        row.addView(tvDisplay);
        row.addView(tvSub);

        row.setOnClickListener(v -> {
            // Navigate to the result location
            MpFeedback.show(this, "Jump to " + r.subtitle, null);
        });

        return row;
    }

    // ---- ELF loading & parsing ----

    private void loadElf() {
        if (loading) return;
        loading = true;
        final File sourceFile = new File(soPath);
        structureReader = new ElfStructureReader(sourceFile);
        elfCache = ElfCacheStore.get(getApplicationContext());
        final int token = ++structureLoadToken;
        AppExecutors.io().execute(() -> {
            try {
                RandomAccessFile raf = new RandomAccessFile(sourceFile, "r");
                elf = new ElfParser(raf);
                parseElf(raf);
                raf.close();
                ElfStructureData.HeaderInfo header = elfCache.getHeader(sourceFile);
                if (header == null) {
                    header = structureReader.readHeader();
                    elfCache.putHeader(sourceFile, header);
                }
                final ElfStructureData.HeaderInfo loadedHeader = header;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (token != structureLoadToken) return;
                    structureHeader = loadedHeader;
                    structureHeaderError = null;
                    onElfLoaded();
                });
            } catch (Exception e) {
                final String msg = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (token != structureLoadToken) return;
                    loading = false;
                    structureHeaderError = msg;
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
        if (structureHeader != null) {
            metadataBar.setText(structureHeader.metaStrip());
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

    private final class FunctionAdapter extends RecyclerView.Adapter<FunctionAdapter.ViewHolder> {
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
            nameView.setTypeface(null, Typeface.BOLD);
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

    private String getFunctionMeta(String kind, long va) {
        if (soPath == null) return "";
        return getSharedPreferences("so_editor_fn_meta", MODE_PRIVATE)
                .getString(kind + ":" + soPath + ":" + va, "");
    }

    private void setFunctionMeta(String kind, long va, String value) {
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

    private void openFunctionDetail(FunctionEntry fe, int initialTab, boolean openXrefs) {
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

    private String formatHex(long v) {
        return String.format(Locale.US, "%08X", v & 0xFFFFFFFFL);
    }


    private int dp(int d) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, d, getResources().getDisplayMetrics()));
    }

    // ========================================================================
    // Structure tab: lazy ELF structure data, Extra section, patch queue
    // ========================================================================

    private static final int CATEGORY_PAGE_SIZE = 100;
    private static final int SEARCH_RESULT_LIMIT = 300;

    // Structure tab UI (built lazily)
    private LinearLayout structureListContainer;
    private TextView structureEmptyView;
    private boolean structureBuilt = false;

    private ElfStructureReader structureReader;
    private ElfCacheStore elfCache;
    private ElfStructureData.HeaderInfo structureHeader;
    private String structureHeaderError;
    private int structureLoadToken;
    private String structureSearchQuery = "";
    private boolean structureSearchLoading;
    private boolean extraVisible = true;

    private final boolean[] categoryExpanded = new boolean[ElfStructureData.CAT_COUNT];
    private final boolean[] categoryLoading = new boolean[ElfStructureData.CAT_COUNT];
    private final int[] categoryVisible = new int[ElfStructureData.CAT_COUNT];
    @SuppressWarnings("unchecked")
    private final List<ElfStructureData.Entry>[] categoryEntries =
            new List[ElfStructureData.CAT_COUNT];

    private final boolean[] extraExpanded = new boolean[ElfStructureData.EXTRA_COUNT];
    private final boolean[] extraLoading = new boolean[ElfStructureData.EXTRA_COUNT];
    private final boolean[] extraLoaded = new boolean[ElfStructureData.EXTRA_COUNT];
    private final int[] extraVisibleRows = new int[ElfStructureData.EXTRA_COUNT];
    @SuppressWarnings("unchecked")
    private final List<ElfStructureData.Entry>[] extraEntries =
            new List[ElfStructureData.EXTRA_COUNT];
    private final ExtraLoadResult[] extraResults = new ExtraLoadResult[ElfStructureData.EXTRA_COUNT];

    private final ElfPatchQueue patchQueue = new ElfPatchQueue();
    private boolean savingPatches;

    private static final class ExtraLoadResult {
        List<ElfStructureData.Entry> entries;
        String trailing;
        List<ElfStructureData.DynamicTag> dynamicTags;
        List<ElfStructureData.NoteEntry> notes;
        ElfStructureData.UnwindInfo unwind;
        ElfStructureData.SecurityAudit security;
        ElfStructureData.SnapshotInfo snapshot;
    }

    // ========================================================================
    // String tab (additive feature — existing tabs unchanged)
    // ========================================================================

    private static final int SSTR_SORT_ADDRESS = 0;
    private static final int SSTR_SORT_CONTENT = 1;
    private static final int SSTR_SORT_SIZE = 2;

    private static final int SSTR_FILTER_ALL = 0;
    private static final int SSTR_FILTER_WITH_VA = 1;
    private static final int SSTR_FILTER_OFF_ONLY = 2;

    private static final int STRING_CAP = 100000;
    private static final int STRING_MIN_LEN = 4;
    private static final int STRING_SECTION_MAX_BYTES = 64 * 1024 * 1024;

    private List<StringEntry> allStrings = new ArrayList<>();
    private List<StringEntry> filteredStrings = new ArrayList<>();
    private volatile List<DartObjectPool.DartStringEntry> cachedDartStrings = null;
    private final Handler stringUiHandler = AppExecutors.mainHandler();
    private final AtomicInteger stringQueryGen = new AtomicInteger(0);
    private Runnable pendingStringSearch;
    private int sstrSortMode = SSTR_SORT_ADDRESS;
    private boolean sstrSortReverse = false;
    private int sstrFilterMode = SSTR_FILTER_ALL;

    // String tab UI (built lazily when the Strings tab is first opened)
    private LinearLayout stringPane;
    private RecyclerView stringRecycler;
    private StringAdapter stringAdapter;
    private TextView stringEmptyView;
    private AppCompatEditText stringSearchInput;
    private LinearLayout stringFilterToolbar;
    private TextView stringSortLabel;
    private TextView stringFilterLabel;
    private boolean stringUiBuilt = false;
    private boolean stringsBuilt = false;
    private volatile boolean stringsScanning = false;

    // ========================================================================
    // Search tab (additive feature)
    // ========================================================================

    private static final int SEARCH_TYPE_ASSEMBLY = 0;
    private static final int SEARCH_TYPE_IMMEDIATE = 1;
    private static final int SEARCH_TYPE_TEXT_BYTES = 2;
    private static final int SEARCH_TYPE_HEX = 3;
    private static final int SEARCH_TYPE_INTEGER = 4;

    private static final String PREF_SEARCH_HISTORY = "so_editor_search_history";
    private static final int MAX_SEARCH_HISTORY = 20;

    private List<SearchResult> allSearchResults = new ArrayList<>();
    private List<SearchResult> filteredSearchResults = new ArrayList<>();
    private int searchType = SEARCH_TYPE_ASSEMBLY;
    private boolean matchOperandsOnly = false;
    private String currentSearchQuery = "";

    private static final int SEARCH_MAX_RESULTS = 1000;

    // Search tab UI (built lazily when the Search tab is first opened)
    private LinearLayout searchTriggerBar;
    private View searchTriggerDiv;
    private LinearLayout searchStatusBar;
    private View searchStatusDiv;
    private TextView searchStatusText;
    private LinearLayout searchResultsContainer;
    private TextView searchEmptyView;
    private ProgressBar searchProgress;
    private boolean searchTabBuilt = false;

    public static final class SearchResult {
        public String display;
        public String subtitle;
        public long va;
        public long offset;
        public String section;
        public int type;
    }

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
