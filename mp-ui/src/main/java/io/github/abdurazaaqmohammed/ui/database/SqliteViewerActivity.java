package io.github.abdurazaaqmohammed.ui.database;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.database.CellValueRules;
import io.github.abdurazaaqmohammed.feature.database.DatabaseBackups;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFingerprint;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFiles;
import io.github.abdurazaaqmohammed.feature.database.CsvCodec;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Cell;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Page;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.RowKey;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.TableInfo;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSqlUtils;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteFormat;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqlCipherLibraries;
import io.github.abdurazaaqmohammed.domain.database.SqlQueryRules;

/**
 * SQLite viewer and editor.
 *
 * <p>All edits happen on a private working copy, never on the original in
 * place: "Save" is the only operation that writes back, and the result is
 * verified by hash afterwards. Rows are addressed by rowid or by their full
 * primary-key tuple, so tables declared {@code WITHOUT ROWID} work too; views
 * and identity-less tables open read-only.</p>
 */
public class SqliteViewerActivity extends BaseActivity {

    public static final String EXTRA_DB_PATH = "extra_db_path";
    public static final String EXTRA_ORIGINAL_PATH = "extra_original_path";
    /** True when the opener already knows the file is not plain SQLite. */
    public static final String EXTRA_ENCRYPTED = "extra_encrypted";

    private static final String STATE_WORKING = "sqlite:working";
    private static final String STATE_DIRTY = "sqlite:dirty";
    private static final String STATE_TABLE = "sqlite:table";
    private static final String STATE_PAGE = "sqlite:page";
    private static final String STATE_FILTER = "sqlite:filter";
    private static final String STATE_SORT_COLUMN = "sqlite:sort_column";
    private static final String STATE_SORT_ASC = "sqlite:sort_asc";
    private static final String STATE_TAB = "sqlite:tab";
    private static final String STATE_HSCROLL = "sqlite:hscroll";
    private static final String STATE_VSCROLL = "sqlite:vscroll";
    private static final String STATE_FINGERPRINT = "sqlite:fingerprint";
    private static final String WORK_DIR = "sqlite_editor";
    private static final long STALE_COPY_MS = 2L * 24L * 60L * 60L * 1000L;

    private String dbPath;
    String originalPath;
    File workingFile;
    String originalFingerprint;
    char delimiter = ',';
    int pendingExport = SqliteViewerCellOps.EXPORT_CSV;
    volatile SqliteEditor editor;
    String passphrase;
    private boolean hintedEncrypted;
    List<TableInfo> tables = new ArrayList<>();
    TableInfo table;
    Page page;
    int pageIndex;
    int pageSize = SqliteEditor.PAGE_SIZE;
    int activeTab;
    private TabLayout tabLayout;
    private LinearLayout dataPage;
    private ScrollView structurePage;
    private ScrollView infoPage;
    LinearLayout structureBody;
    private LinearLayout infoBody;
    String filter = "";
    String sortColumn;
    boolean sortAsc = true;
    boolean dirty;
    boolean busy;
    boolean readOnly;
    private long loadToken;

    private String restoreTableName;
    private int restoreTab = -1;
    boolean pendingScrollRestore;
    int pendingScrollX;
    int pendingScrollY;
    private int restorePage;
    private String restoreFilter = "";
    private String restoreSortColumn;
    private boolean restoreSortAsc = true;

    private MaterialToolbar toolbar;
    MaterialButton tableButton;
    private MaterialButton schemaButton;
    private MaterialButton consoleButton;
    private MaterialButton toolsButton;
    MaterialButton addButton;
    private MaterialButton saveButton;
    private MaterialButton previousButton;
    private MaterialButton nextButton;
    private TextInputLayout searchLayout;
    TextInputEditText searchInput;
    TextView infoView;
    private TextView readonlyView;
    TextView pageView;
    TextView emptyView;
    private ProgressBar progress;
    HorizontalScrollView headerScroll;
    HorizontalScrollView dataScroll;
    ScrollView dataVertical;
    TableLayout headerTable;
    TableLayout dataTable;
    private boolean syncingScroll;
    private Runnable pendingSearch;

    ActivityResultLauncher<Intent> consoleLauncher;
    ActivityResultLauncher<Intent> schemaLauncher;
    ActivityResultLauncher<String> exportLauncher;
    ActivityResultLauncher<String[]> importLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        dbPath = getIntent().getStringExtra(EXTRA_DB_PATH);
        originalPath = getIntent().getStringExtra(EXTRA_ORIGINAL_PATH);
        hintedEncrypted = getIntent().getBooleanExtra(EXTRA_ENCRYPTED, false);
        if (TextUtils.isEmpty(originalPath)) originalPath = dbPath;
        if (TextUtils.isEmpty(dbPath)) {
            feedback( R.string.cannot_open_item);
            finish();
            return;
        }

        restoreState(savedInstanceState);

        consoleLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), this::onConsoleResult);
        schemaLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), this::onSchemaResult);
        exportLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("*/*"), uri -> SqliteViewerTools.onExportUri(this, uri));
        importLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(), uri -> SqliteViewerTools.onImportUri(this, uri));

        setContentView(buildUi());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                attemptFinish();
            }
        });

        if (savedInstanceState != null) {
            workingFile = new File(savedInstanceState.getString(STATE_WORKING, dbPath));
            if (!workingFile.isFile()) workingFile = null;
            dirty = savedInstanceState.getBoolean(STATE_DIRTY, false);
        }
        openDatabase();
    }

    private void restoreState(@Nullable Bundle state) {
        if (state == null) return;
        restoreTableName = state.getString(STATE_TABLE);
        restorePage = state.getInt(STATE_PAGE, 0);
        restoreFilter = state.getString(STATE_FILTER, "");
        restoreSortColumn = state.getString(STATE_SORT_COLUMN);
        restoreSortAsc = state.getBoolean(STATE_SORT_ASC, true);
        restoreTab = state.getInt(STATE_TAB, 0);
        pendingScrollX = state.getInt(STATE_HSCROLL, 0);
        pendingScrollY = state.getInt(STATE_VSCROLL, 0);
        pendingScrollRestore = pendingScrollX != 0 || pendingScrollY != 0;
        originalFingerprint = state.getString(STATE_FINGERPRINT);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (workingFile != null) outState.putString(STATE_WORKING, workingFile.getAbsolutePath());
        outState.putBoolean(STATE_DIRTY, dirty);
        if (table != null) outState.putString(STATE_TABLE, table.name);
        outState.putInt(STATE_PAGE, pageIndex);
        outState.putString(STATE_FILTER, filter);
        if (sortColumn != null) outState.putString(STATE_SORT_COLUMN, sortColumn);
        outState.putBoolean(STATE_SORT_ASC, sortAsc);
        outState.putInt(STATE_TAB, activeTab);
        outState.putInt(STATE_HSCROLL, dataScroll == null ? 0 : dataScroll.getScrollX());
        outState.putInt(STATE_VSCROLL, dataVertical == null ? 0 : dataVertical.getScrollY());
        if (originalFingerprint != null) {
            outState.putString(STATE_FINGERPRINT, originalFingerprint);
        }
    }

    // -------------------------------------------------------------------- UI

    private View buildUi() {
        int surface = color(com.google.android.material.R.attr.colorSurface, 0xFF1E1E1E);
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int outline = color(com.google.android.material.R.attr.colorOutline, 0x33FFFFFF);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(safeName());
        toolbar.setSubtitle(parentPath());
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            if (toolbar.getChildAt(i) instanceof TextView text) AppFont.applyTo(text);
        }
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> attemptFinish());
        root.addView(toolbar, matchWrap());

        tabLayout = new TabLayout(this);
        tabLayout.setTabMode(TabLayout.MODE_FIXED);
        tabLayout.setTabGravity(TabLayout.GRAVITY_FILL);
        tabLayout.addTab(tabLayout.newTab().setText(R.string.sqlite_tab_data));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.sqlite_tab_structure));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.sqlite_tab_info));
        applyFontToTabTexts(tabLayout);
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                showTab(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        root.addView(tabLayout, matchWrap());

        FrameLayout pages = new FrameLayout(this);
        root.addView(pages, new LinearLayout.LayoutParams(match(), 0, 1f));

        dataPage = new LinearLayout(this);
        dataPage.setOrientation(LinearLayout.VERTICAL);
        pages.addView(dataPage, matchMatch());

        structurePage = buildStructurePage();
        structurePage.setVisibility(View.GONE);
        pages.addView(structurePage, matchMatch());

        infoPage = buildInfoPage();
        infoPage.setVisibility(View.GONE);
        pages.addView(infoPage, matchMatch());

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(16), dp(10), dp(16), dp(4));

        LinearLayout pickerRow = new LinearLayout(this);
        pickerRow.setOrientation(LinearLayout.HORIZONTAL);
        pickerRow.setGravity(Gravity.CENTER_VERTICAL);

        boolean narrow = getResources().getConfiguration().screenWidthDp < 400;
        LinearLayout iconRow = pickerRow;
        if (narrow) {
            pickerRow.setOrientation(LinearLayout.VERTICAL);
            iconRow = new LinearLayout(this);
            iconRow.setOrientation(LinearLayout.HORIZONTAL);
            iconRow.setGravity(Gravity.END);
        }

        tableButton = UiButtons.create(this, getString(R.string.sqlite_choose_table),
                R.drawable.ic_database_24px, UiButtons.Variant.TONAL);
        AppFont.applyTo(tableButton);
        tableButton.setMinHeight(dp(48));
        tableButton.setMinimumHeight(dp(48));
        tableButton.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        tableButton.setOnClickListener(v -> SqliteViewerCellOps.showTablePicker(this));
        if (narrow) {
            LinearLayout.LayoutParams tableLp = new LinearLayout.LayoutParams(match(), wrap());
            tableLp.bottomMargin = dp(8);
            pickerRow.addView(tableButton, tableLp);
            pickerRow.addView(iconRow, matchWrap());
        } else {
            LinearLayout.LayoutParams tableLp = new LinearLayout.LayoutParams(0, wrap(), 1f);
            tableLp.rightMargin = dp(8);
            pickerRow.addView(tableButton, tableLp);
        }

        schemaButton = UiButtons.createIcon(this, R.drawable.ic_database_24px, R.string.sqlite_schema);
        schemaButton.setOnClickListener(v -> SqliteViewerLaunch.showSchema(this));
        iconRow.addView(schemaButton);

        consoleButton = UiButtons.createIcon(this, R.drawable.code_24px, R.string.sqlite_sql);
        consoleButton.setOnClickListener(v -> SqliteViewerLaunch.openConsole(this));
        LinearLayout.LayoutParams consoleLp = new LinearLayout.LayoutParams(wrap(), wrap());
        consoleLp.leftMargin = dp(8);
        iconRow.addView(consoleButton, consoleLp);

        toolsButton = UiButtons.createIcon(this, R.drawable.baseline_more_vert_24,
                R.string.sqlite_tools);
        toolsButton.setOnClickListener(v -> SqliteViewerTools.showTools(this));
        LinearLayout.LayoutParams toolsLp = new LinearLayout.LayoutParams(wrap(), wrap());
        toolsLp.leftMargin = dp(8);
        iconRow.addView(toolsButton, toolsLp);

        controls.addView(pickerRow, matchWrap());

        searchLayout = MpFields.outlinedText(this,
                getString(R.string.sqlite_search_hint), null, false);
        searchLayout.setStartIconDrawable(R.drawable.search_24px);
        searchLayout.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        searchLayout.setEndIconContentDescription(getString(R.string.sqlite_search_hint));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(match(), wrap());
        searchLp.topMargin = dp(10);
        controls.addView(searchLayout, searchLp);

        searchInput = (TextInputEditText) searchLayout.getEditText();
        searchInput.setSingleLine(true);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        searchInput.setText(restoreFilter);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                scheduleSearch(s.toString());
            }
        });

        dataPage.addView(controls, matchWrap());

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        dataPage.addView(progress, new LinearLayout.LayoutParams(match(), dp(3)));

        infoView = new TextView(this);
        AppFont.applyTo(infoView);
        infoView.setPadding(dp(16), dp(6), dp(16), 0);
        infoView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        infoView.setTextColor(textColor);
        infoView.setAlpha(0.72f);
        dataPage.addView(infoView, matchWrap());

        readonlyView = new TextView(this);
        AppFont.applyTo(readonlyView);
        readonlyView.setPadding(dp(16), dp(4), dp(16), 0);
        readonlyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        readonlyView.setText(R.string.sqlite_read_only_notice);
        readonlyView.setTextColor(color(com.google.android.material.R.attr.colorError, 0xFFB3261E));
        readonlyView.setVisibility(View.GONE);
        dataPage.addView(readonlyView, matchWrap());

        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(18));
        card.setCardElevation(0f);
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ColorUtils.setAlphaComponent(outline, 90));
        card.setCardBackgroundColor(surface);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(match(), 0, 1f);
        cardLp.setMargins(dp(16), dp(8), dp(16), dp(4));
        dataPage.addView(card, cardLp);

        LinearLayout cardBody = new LinearLayout(this);
        cardBody.setOrientation(LinearLayout.VERTICAL);
        card.addView(cardBody, matchMatch());

        headerScroll = new HorizontalScrollView(this);
        headerScroll.setHorizontalScrollBarEnabled(false);
        headerScroll.setFillViewport(false);
        headerTable = new TableLayout(this);
        headerScroll.addView(headerTable, wrapWrap());
        cardBody.addView(headerScroll, matchWrap());

        View divider = new View(this);
        divider.setBackgroundColor(ColorUtils.setAlphaComponent(outline, 120));
        cardBody.addView(divider, new LinearLayout.LayoutParams(match(), dp(1)));

        FrameLayout frame = new FrameLayout(this);
        cardBody.addView(frame, new LinearLayout.LayoutParams(match(), 0, 1f));

        dataScroll = new HorizontalScrollView(this);
        dataScroll.setHorizontalScrollBarEnabled(false);
        dataScroll.setFillViewport(false);
        dataVertical = new ScrollView(this);
        dataVertical.setFillViewport(false);
        dataTable = new TableLayout(this);
        dataVertical.addView(dataTable, wrapWrap());
        dataScroll.addView(dataVertical, new FrameLayout.LayoutParams(wrap(), match()));
        frame.addView(dataScroll, matchMatch());

        emptyView = new TextView(this);
        AppFont.applyTo(emptyView);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(24), dp(24), dp(24), dp(24));
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        emptyView.setTextColor(textColor);
        emptyView.setAlpha(0.7f);
        emptyView.setVisibility(View.GONE);
        frame.addView(emptyView, matchMatch());

        wireScrollSync();

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(dp(12), dp(6), dp(12), dp(6));

        previousButton = UiButtons.createIcon(this, R.drawable.keyboard_double_arrow_left_24px,
                R.string.previous);
        previousButton.setOnClickListener(v -> {
            if (!busy && page != null && pageIndex > 0) {
                pageIndex--;
                loadPage();
            }
        });
        bottom.addView(previousButton);

        pageView = new TextView(this);
        pageView.setGravity(Gravity.CENTER);
        pageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pageView.setTypeface(Typeface.MONOSPACE);
        pageView.setMinimumHeight(dp(48));
        pageView.setText(getString(R.string.sqlite_page_info, 0, 0));
        pageView.setClickable(true);
        pageView.setOnClickListener(v -> SqliteViewerTools.choosePageSize(this));
        pageView.setContentDescription(getString(R.string.sqlite_page_size_title));
        bottom.addView(pageView, new LinearLayout.LayoutParams(dp(64), wrap()));

        nextButton = UiButtons.createIcon(this, R.drawable.keyboard_double_arrow_right_24px,
                R.string.next);
        nextButton.setOnClickListener(v -> {
            if (!busy && page != null && pageIndex + 1 < page.pageCount) {
                pageIndex++;
                loadPage();
            }
        });
        bottom.addView(nextButton);

        View spacer = new View(this);
        bottom.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        addButton = UiButtons.createIcon(this, R.drawable.add_24px, R.string.sqlite_add_row);
        addButton.setOnClickListener(v -> showRowForm(null, null, null));
        bottom.addView(addButton);

        saveButton = UiButtons.create(this, getString(R.string.save),
                R.drawable.save_24px, UiButtons.Variant.PRIMARY);
        AppFont.applyTo(saveButton);
        saveButton.setMinHeight(dp(48));
        saveButton.setMinimumHeight(dp(48));
        if (narrow) {
            saveButton.setText(null);
            saveButton.setContentDescription(getString(R.string.save));
            saveButton.setIconPadding(0);
        }
        saveButton.setOnClickListener(v -> SqliteViewerSaveFlow.saveDatabase(this, false));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(wrap(), wrap());
        saveLp.leftMargin = dp(8);
        bottom.addView(saveButton, saveLp);

        dataPage.addView(bottom, matchWrap());

        updateSaveState();
        return root;
    }

    private static void applyFontToTabTexts(ViewGroup parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof TextView text) AppFont.applyTo(text);
            if (child instanceof ViewGroup group) applyFontToTabTexts(group);
        }
    }

    AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        return DialogUtil.showStyled(builder);
    }

    /** Data / Structure / Info switch; only one page is attached at a time. */
    private void showTab(int index) {
        if (dataPage == null) return;
        activeTab = index;
        dataPage.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        structurePage.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        infoPage.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        if (index == 1) renderStructure();
        else if (index == 2) renderInfo();
    }

    private ScrollView buildStructurePage() {
        ScrollView scroll = new ScrollView(this);
        structureBody = new LinearLayout(this);
        structureBody.setOrientation(LinearLayout.VERTICAL);
        structureBody.setPadding(dp(16), dp(12), dp(16), dp(24));
        scroll.addView(structureBody, matchWrap());
        return scroll;
    }

    private ScrollView buildInfoPage() {
        ScrollView scroll = new ScrollView(this);
        infoBody = new LinearLayout(this);
        infoBody.setOrientation(LinearLayout.VERTICAL);
        infoBody.setPadding(dp(16), dp(12), dp(16), dp(24));
        scroll.addView(infoBody, matchWrap());
        return scroll;
    }

    // ------------------------------------------------------ structure and info

    void renderStructure() {
        SqliteViewerDialogHelper.renderStructure(this);
    }

    void renderInfo() {
        if (infoBody == null) return;
        SqliteEditor active = editor;
        if (active == null) {
            infoBody.removeAllViews();
            infoBody.addView(emptyNote(R.string.sqlite_info_empty));
            return;
        }
        infoBody.removeAllViews();
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int muted = ColorUtils.setAlphaComponent(textColor, 170);

        addInfoRow(getString(R.string.sqlite_info_file), originalPath == null ? dbPath : originalPath,
                textColor, muted);
        File disk = new File(originalPath == null ? dbPath : originalPath);
        addInfoRow(getString(R.string.sqlite_info_size),
                SqliteSqlUtils.formatBytes(disk.length()), textColor, muted);
        addInfoRow(getString(R.string.sqlite_info_tables),
                Integer.toString(editor == null ? 0 : tableCount), textColor, muted);
        if (originalFingerprint != null) {
            addInfoRow(getString(R.string.sqlite_info_fingerprint),
                    shortFingerprint(originalFingerprint), textColor, muted);
        }

        final long token = ++infoToken;
        AppExecutors.io().execute(() -> {
            Map<String, String> values;
            try {
                values = active.databaseInfo();
            } catch (Exception e) {
                values = new LinkedHashMap<>();
                values.put("Error", Exceptions.briefMessage(e));
            }
            final Map<String, String> loaded = values;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (token != infoToken || infoBody == null) return;
                for (Map.Entry<String, String> entry : loaded.entrySet()) {
                    addInfoRow(entry.getKey(), entry.getValue(), textColor, muted);
                }
            });
        });
    }

    private long infoToken;
    int tableCount;

    private void addInfoRow(String label, String value, int textColor, int muted) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        TextView name = new TextView(this);
        AppFont.applyTo(name);
        name.setText(label);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        name.setTextColor(muted);
        row.addView(name, matchWrap());
        TextView content = new TextView(this);
        AppFont.applyTo(content);
        content.setText(value);
        content.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        content.setTextColor(textColor);
        content.setTextIsSelectable(true);
        row.addView(content, matchWrap());
        infoBody.addView(row, matchWrap());
        View divider = new View(this);
        divider.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 24));
        infoBody.addView(divider, new LinearLayout.LayoutParams(match(), dp(1)));
    }

    TextView emptyNote(int text) {
        TextView note = new TextView(this);
        AppFont.applyTo(note);
        note.setText(text);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        note.setAlpha(0.7f);
        note.setPadding(0, dp(24), 0, dp(24));
        return note;
    }

    TextView cellHeader(String label, int textColor) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        view.setTextColor(textColor);
        AppFont.bold(view);
        AppFont.applyTo(view);
        view.setPadding(dp(6), dp(8), dp(6), dp(8));
        view.setLayoutParams(new TableRow.LayoutParams(0, wrap(), 1f));
        return view;
    }

    TextView cellValue(String label, int textColor) {
        TextView view = new TextView(this);
        AppFont.applyTo(view);
        view.setText(label == null ? "\u2014" : label);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        view.setTextColor(textColor);
        view.setPadding(dp(6), dp(8), dp(6), dp(8));
        view.setLayoutParams(new TableRow.LayoutParams(0, wrap(), 1f));
        return view;
    }

    /** Tiny highlighter for the CREATE statement shown on the Structure tab. */
    static CharSequence highlightSql(String sql, int accent) {
        if (sql.isEmpty()) return sql;
        android.text.SpannableString text = new android.text.SpannableString(sql);
        String[] keywords = {"CREATE", "TABLE", "VIEW", "INDEX", "TRIGGER", "INTEGER",
                "TEXT", "REAL", "BLOB", "NUMERIC", "PRIMARY", "KEY", "NOT", "NULL",
                "UNIQUE", "DEFAULT", "FOREIGN", "REFERENCES", "CHECK", "AUTOINCREMENT",
                "COLLATE", "CONSTRAINT", "WITHOUT", "ROWID", "STRICT"};
        String upper = sql.toUpperCase(Locale.ROOT);
        for (String keyword : keywords) {
            int from = 0;
            while (true) {
                int at = upper.indexOf(keyword, from);
                if (at < 0) break;
                boolean left = at == 0 || !Character.isLetterOrDigit(upper.charAt(at - 1));
                int end = at + keyword.length();
                boolean right = end >= upper.length() || !Character.isLetterOrDigit(upper.charAt(end));
                if (left && right) {
                    text.setSpan(new android.text.style.ForegroundColorSpan(accent), at, end,
                            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                from = end;
            }
        }
        return text;
    }

    void copySql(String sql) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("SQL", sql));
    }

    private static String shortFingerprint(String encoded) {
        int bar = encoded.lastIndexOf('|');
        String digest = bar < 0 ? encoded : encoded.substring(bar + 1);
        return digest.length() > 16 ? digest.substring(0, 16) + "\u2026" : digest;
    }

    private void wireScrollSync() {
        headerScroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            if (syncingScroll) return;
            syncingScroll = true;
            dataScroll.scrollTo(x, 0);
            syncingScroll = false;
        });
        dataScroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            if (syncingScroll) return;
            syncingScroll = true;
            headerScroll.scrollTo(x, 0);
            syncingScroll = false;
        });
    }

    // --------------------------------------------------------------- loading

    void openDatabase() {
        final File source = new File(dbPath);
        final boolean restored = workingFile != null && workingFile.isFile();
        setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                if (!restored) workingFile = prepareWorkingCopy(source);
                boolean plain = SqliteFormat.isPlain(workingFile);
                if (!plain && passphrase == null) {
                    AppExecutors.runOnUiIfAlive(this, () -> {
                        setBusy(false);
                        promptPassphrase(null);
                    });
                    return;
                }
                final TransferControl cipherControl = new TransferControl();
                activeCipherControl = cipherControl;
                SqliteEditor opened = new SqliteEditor(this, workingFile,
                        plain ? null : passphrase, dependencyProgress(cipherControl), cipherControl);
                try {
                    opened.open();
                } finally {
                    activeCipherControl = null;
                    hideDependencyProgress();
                }
                List<TableInfo> loaded;
                try {
                    loaded = opened.loadTables();
                } catch (Exception e) {
                    opened.close();
                    throw e;
                }
                String preferredTable = restored ? null : SqliteViewerPageOps.pickInitialTable(opened, loaded);
                editor = opened;
                boolean ro = opened.isReadOnly();
                AppExecutors.runOnUiIfAlive(this, () -> onDatabaseReady(loaded, ro, restored, preferredTable));
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)) {
                    AppExecutors.runOnUiIfAlive(this, () -> {
                        setBusy(false);
                        hideDependencyProgress();
                        finish();
                    });
                    return;
                }
                String message = Exceptions.briefMessage(e);
                final boolean dependency = causeOf(e) instanceof SqlCipherLibraries.UnavailableException;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    hideDependencyProgress();
                    if (dependency) {
                        showDependencyFailure((SqlCipherLibraries.UnavailableException) causeOf(e));
                    } else if (passphrase != null) {
                        showOpenFailure(message);
                    } else {
                        showDialog(BaseDialog.builder(this)
                                .setTitle(R.string.sqlite_viewer)
                                .setMessage(message)
                                .setPositiveButton(android.R.string.ok, (d, w) -> finish()));
                    }
                });
            }
        });
    }

    /** Asks for the SQLCipher key; the working copy stays encrypted on disk. */
    private void promptPassphrase(@Nullable String error) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        TextInputLayout layout = MpFields.outlinedText(dialogContext,
                getString(R.string.sqlite_passphrase_hint), null, false);
        layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        int pad = dp(20);
        layout.setPadding(pad, dp(8), pad, 0);
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        builder.setTitle(R.string.sqlite_passphrase_title)
                .setView(layout)
                .setPositiveButton(R.string.sqlite_unlock, null)
                .setNegativeButton(android.R.string.cancel, (d, w) -> finish());
        if (error != null) builder.setMessage(error);
        else if (hintedEncrypted) builder.setMessage(R.string.sqlite_passphrase_message);
        AlertDialog dialog = showDialog(builder);
        // Keep-open on an empty passphrase so the draft entry is not lost (§8.157).
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String entered = input.getText().toString();
            if (entered.isEmpty()) {
                MpFields.setError(layout, getString(R.string.sqlite_passphrase_empty));
                return;
            }
            MpFields.setError(layout, null);
            passphrase = entered;
            dialog.dismiss();
            openDatabase();
        });
    }

    private void showOpenFailure(String message) {
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_viewer)
                .setMessage(message)
                .setPositiveButton(R.string.sqlite_retry_password, (d, w) -> {
                    passphrase = null;
                    promptPassphrase(getString(R.string.sqlite_wrong_passphrase));
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> finish()));
    }

    private void showDependencyFailure(SqlCipherLibraries.UnavailableException failure) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle(R.string.sqlite_cipher_title)
                .setMessage(Exceptions.briefMessage(failure))
                .setNegativeButton(android.R.string.cancel, (d, w) -> finish());
        if (failure.retryable()) {
            builder.setPositiveButton(R.string.sqlite_cipher_retry, (d, w) -> openDatabase());
        } else {
            builder.setPositiveButton(android.R.string.ok, (d, w) -> finish());
        }
        showDialog(builder);
    }

    private static Throwable causeOf(Throwable throwable) {
        Throwable current = throwable;
        for (int depth = 0; current != null && depth < 8; depth++) {
            if (current instanceof SqlCipherLibraries.UnavailableException) return current;
            current = current.getCause();
        }
        return throwable;
    }

    // --------------------------------------------------- dependency provisioning

    private final Object dependencyProgressLock = new Object();
    private volatile ProgressManager dependencyProgressPm;
    private volatile TransferControl activeCipherControl;

    /**
     * Progress sink for the SQLCipher download. Callbacks arrive on the
     * database worker thread; {@link ProgressManager} renders on the main one.
     */
    private SqlCipherLibraries.Progress dependencyProgress(TransferControl cipherControl) {
        return new SqlCipherLibraries.Progress() {
            @Override
            public void onStatus(String status) {
                ProgressManager pm = ensureDependencyProgress(cipherControl);
                if (pm != null) pm.setText(status);
            }

            @Override
            public void onProgress(long bytes, long total) {
                ProgressManager pm = ensureDependencyProgress(cipherControl);
                if (pm != null) pm.setBytes(bytes, total);
            }
        };
    }

    private ProgressManager ensureDependencyProgress(TransferControl cipherControl) {
        synchronized (dependencyProgressLock) {
            ProgressManager pm = dependencyProgressPm;
            if (pm != null || isFinishing() || isDestroyed()) return pm;
            pm = new ProgressManager(this, true)
                    .setOperation(R.string.sqlite_cipher_title)
                    .setCancellable(true)
                    .setHideable(false);
            pm.onCancel(() -> {
                if (cipherControl != null) cipherControl.cancel();
            });
            dependencyProgressPm = pm;
            pm.show();
            return pm;
        }
    }

    private void hideDependencyProgress() {
        ProgressManager pm;
        synchronized (dependencyProgressLock) {
            pm = dependencyProgressPm;
            dependencyProgressPm = null;
        }
        if (pm != null) {
            pm.onFinished();
            pm.dismiss();
        }
    }

    private File prepareWorkingCopy(File source) throws IOException {
        if (!source.isFile()) throw new IOException("Database file not found: " + dbPath);
        cleanupStaleCopies();
        DatabaseFiles.recoverInterrupted(source);
        File dir = workDir();
        DatabaseFingerprint before = DatabaseFingerprint.captureSqlite(source);
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            File copy = new File(dir,
                    System.currentTimeMillis() + "-" + safeFileName(source.getName()));
            try {
                SqliteSave.copyFile(source, copy);
                // Committed pages can still live in a sidecar; without it the
                // working copy would silently lose the newest transactions.
                stageSidecar(originalPath + "-wal", copy.getPath() + "-wal");
                stageSidecar(originalPath + "-journal", copy.getPath() + "-journal");
                DatabaseFingerprint after = DatabaseFingerprint.captureSqlite(source);
                if (before.sameAs(after)) {
                    originalFingerprint = after.encode();
                    return copy;
                }
                // The writer moved bytes while the snapshot was taken. Start
                // over instead of saving a half-copied WAL database.
                SqliteSave.deleteWorkingCopy(copy);
                before = after;
                last = new IOException("The database is being written by another app");
            } catch (IOException e) {
                SqliteSave.deleteWorkingCopy(copy);
                last = e;
            }
        }
        throw last != null ? last
                : new IOException("Could not take a stable snapshot of the database");
    }

    private void stageSidecar(String originalSidecar, String destination) throws IOException {
        File direct = new File(originalSidecar);
        if (direct.isFile() && direct.canRead()) {
            try {
                SqliteSave.copyFile(direct, new File(destination));
            } catch (IOException e) {
                throw new IOException("Could not read database sidecar: " + direct.getName(), e);
            }
            return;
        }

        boolean elevated = false;
        try {
            elevated = PrivilegeManager.Files.fileOpsOn(this)
                    && PrivilegeManager.Files.exists(this, originalSidecar);
        } catch (Exception ignored) {
        }
        if (!elevated) {
            if (direct.isFile()) {
                throw new IOException("Could not read database sidecar: " + direct.getName());
            }
            return;
        }

        File staged = null;
        try {
            staged = PrivilegeManager.Files.stageForRead(this, originalSidecar);
            SqliteSave.copyFile(staged, new File(destination));
        } catch (Exception e) {
            throw new IOException("Could not read database sidecar: " + originalSidecar, e);
        } finally {
            SqliteSave.deleteQuiet(staged);
        }
    }

    private File workDir() throws IOException {
        File dir = new File(getCacheDir(), WORK_DIR);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Could not create the working folder");
        }
        return dir;
    }

    private void cleanupStaleCopies() {
        try {
            File dir = new File(getCacheDir(), WORK_DIR);
            File[] files = dir.listFiles();
            if (files == null) return;
            long now = System.currentTimeMillis();
            for (File file : files) {
                if (now - file.lastModified() > STALE_COPY_MS) {
                    SqliteSave.deleteWorkingCopy(file);
                }
            }
        } catch (Exception ignored) {
        }
    }

    void onDatabaseReady(List<TableInfo> loaded, boolean ro, boolean restored) {
        onDatabaseReady(loaded, ro, restored, null);
    }

    void onDatabaseReady(List<TableInfo> loaded, boolean ro, boolean restored,
                                 @Nullable String preferredTable) {
        tables = loaded;
        tableCount = loaded.size();
        readOnly = ro;
        readonlyView.setVisibility(ro ? View.VISIBLE : View.GONE);
        setBusy(false);

        if (tables.isEmpty()) {
            tableButton.setText(R.string.sqlite_choose_table);
            tableButton.setEnabled(false);
            addButton.setEnabled(false);
            emptyView.setText(R.string.sqlite_no_tables);
            emptyView.setVisibility(View.VISIBLE);
            dataScroll.setVisibility(View.GONE);
            infoView.setText("");
            pageView.setText(getString(R.string.sqlite_page_info, 0, 0));
            updateSaveState();
            return;
        }
        tableButton.setEnabled(true);

        table = null;
        if (restored && !TextUtils.isEmpty(restoreTableName)) {
            for (TableInfo candidate : tables) {
                if (candidate.name.equals(restoreTableName)) {
                    table = candidate;
                    break;
                }
            }
            filter = restoreFilter;
            sortColumn = restoreSortColumn;
            sortAsc = restoreSortAsc;
            pageIndex = restorePage;
        }
        if (table == null && !TextUtils.isEmpty(preferredTable)) {
            for (TableInfo candidate : tables) {
                if (candidate.name.equals(preferredTable)) {
                    table = candidate;
                    break;
                }
            }
        }
        if (table == null) {
            table = SqliteViewerPageOps.defaultTable(this);
            filter = "";
            sortColumn = null;
            sortAsc = true;
            pageIndex = 0;
        }
        if (searchInput != null && !filter.equals(searchInput.getText().toString())) {
            searchInput.setText(filter);
        }
        SqliteViewerPageOps.updateTableButton(this);
        updateSaveState();
        loadPage();
        if (restored && restoreTab > 0 && tabLayout != null && restoreTab < tabLayout.getTabCount()) {
            TabLayout.Tab tab = tabLayout.getTabAt(restoreTab);
            if (tab != null) tab.select();
        }
    }

    void loadPage() {
        SqliteEditor active = editor;
        if (active == null || table == null) return;
        final long token = ++loadToken;
        final TableInfo target = table;
        final String search = filter;
        final String sort = sortColumn;
        final boolean asc = sortAsc;
        final int requested = pageIndex;
        final int size = pageSize;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                Page loaded = active.loadPage(target, search, sort, asc, requested, size);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (token != loadToken || isFinishing()) return;
                    pageIndex = loaded.pageIndex;
                    SqliteViewerGrid.renderPage(this, loaded);
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (token != loadToken) return;
                    setBusy(false);
                    feedback( getString(R.string.sqlite_query_error, message));
                });
            }
        });
    }

    void showBlobDialog(RowKeyRef reference, SqliteEditor.Column column,
                                @Nullable byte[] bytes) {
        int length = bytes == null ? 0 : bytes.length;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        if (length > SqliteViewerCellOps.MAX_BLOB_EDIT) {
            showDialog(builder
                    .setTitle(getString(R.string.sqlite_edit_cell, column.name))
                    .setMessage(getString(R.string.sqlite_blob_too_large,
                            SqliteSqlUtils.formatBytes(length),
                            SqliteSqlUtils.formatBytes(SqliteViewerCellOps.MAX_BLOB_EDIT)))
                    .setPositiveButton(R.string.sqlite_type_null,
                            (d, w) -> SqliteViewerCellOps.applyCell(this, reference, column, null))
                    .setNegativeButton(android.R.string.cancel, null));
            return;
        }

        TextInputLayout layout = MpFields.outlinedText(dialogContext,
                getString(R.string.sqlite_blob_hint,
                        SqliteSqlUtils.formatBytes(length)), null, true);
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        input.setTypeface(Typeface.MONOSPACE);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setMinLines(4);
        input.setMaxLines(12);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (length > 0) input.setText(SqliteSqlUtils.hex(bytes));
        layout.setHelperText(getString(R.string.sqlite_blob_bytes, length));
        int pad = dp(20);
        layout.setPadding(pad, dp(8), pad, 0);

        AlertDialog dialog = builder
                .setTitle(getString(R.string.sqlite_edit_cell, column.name))
                .setView(layout)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.sqlite_type_null,
                        (d, w) -> SqliteViewerCellOps.applyCell(this, reference, column, null))
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String text = input.getText() == null ? "" : input.getText().toString();
                    byte[] parsed = SqliteSqlUtils.parseHex(text);
                    if (parsed == null) {
                        layout.setError(getString(R.string.sqlite_invalid_hex));
                        return;
                    }
                    dialog.dismiss();
                    SqliteViewerCellOps.applyCell(this, reference, column, parsed);
                }));
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
    }

    // --------------------------------------------------------------- row form

    void showRowForm(@Nullable RowKey key, @Nullable Cell[] existing,
                             @Nullable List<String> names) {
        SqliteViewerDialogHelper.showRowForm(this, key, existing, names);
    }

    // ----------------------------------------------------------------- schema

    private void onSchemaResult(ActivityResult result) {
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
        String name = result.getData().getStringExtra(SqliteSchemaActivity.EXTRA_OPEN_OBJECT);
        if (TextUtils.isEmpty(name)) return;
        SqliteViewerLaunch.openNamedTable(this, name);
    }

    // ------------------------------------------------------------ SQL console

    private void onConsoleResult(ActivityResult result) {
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
        if (!result.getData().getBooleanExtra(SqliteQueryActivity.EXTRA_CHANGED, false)) return;
        dirty = true;
        updateSaveState();
        SqliteViewerLaunch.reloadTables(this);
    }

    // ------------------------------------------------------------------- save

    private void attemptFinish() {
        DbViewerShared.attemptFinish(this, busy, dirty, this::finish,
                () -> SqliteViewerSaveFlow.saveDatabase(this, true), this::finish);
    }

    void updateSaveState() {
        if (saveButton != null) {
            saveButton.setEnabled(dirty && !busy && editor != null);
        }
        if (toolbar != null) {
            toolbar.setTitle(safeName() + (dirty ? " •" : ""));
        }
    }

    void setBusy(boolean value) {
        busy = value;
        progress.setVisibility(value ? View.VISIBLE : View.GONE);
        if (tableButton != null) tableButton.setEnabled(!value && !tables.isEmpty());
        if (schemaButton != null) schemaButton.setEnabled(!value);
        if (consoleButton != null) consoleButton.setEnabled(!value);
        if (addButton != null) {
            addButton.setEnabled(!value && !readOnly && table != null && table.insertable());
        }
        if (previousButton != null) {
            previousButton.setEnabled(!value && page != null && pageIndex > 0);
        }
        if (nextButton != null) {
            nextButton.setEnabled(!value && page != null && pageIndex + 1 < page.pageCount);
        }
        if (saveButton != null) saveButton.setEnabled(dirty && !value && editor != null);
        if (toolbar != null) toolbar.setTitle(safeName() + (dirty ? " •" : ""));
    }

    // ---------------------------------------------------------------- helpers

    private void scheduleSearch(String value) {
        if (pendingSearch != null) AppExecutors.mainHandler().removeCallbacks(pendingSearch);
        String next = value == null ? "" : value.trim();
        if (next.equals(filter)) return;
        pendingSearch = () -> {
            if (next.equals(filter)) return;
            filter = next;
            pageIndex = 0;
            loadPage();
        };
        AppExecutors.mainHandler().postDelayed(pendingSearch, 320);
    }

    Field field(Context context, String hint, String value, boolean multiline) {
        Field field = new Field();
        field.layout = MpFields.outlinedText(context,
                hint.isEmpty() ? null : hint, null, multiline);
        field.input = (TextInputEditText) field.layout.getEditText();
        field.input.setText(value);
        field.input.setSingleLine(!multiline);
        if (multiline) field.input.setMinLines(2);
        return field;
    }

    String rowAsJson(List<String> names, Cell[] cells) {
        StringBuilder out = new StringBuilder("{\n");
        for (int i = 0; i < names.size(); i++) {
            Cell cell = cells[i];
            out.append("  ").append(org.json.JSONObject.quote(names.get(i))).append(": ");
            if (cell.isNull()) {
                out.append("null");
            } else if (cell.numeric) {
                out.append(cell.text);
            } else {
                out.append(org.json.JSONObject.quote(cell.text == null ? "" : cell.text));
            }
            if (i < names.size() - 1) out.append(',');
            out.append('\n');
        }
        return out.append('}').toString();
    }

    String rowAsInsert(List<String> names, Cell[] cells) {
        StringBuilder out = new StringBuilder("INSERT INTO ")
                .append(UiPortsEditor.cellValueRules().quoteIdentifier(table == null ? "table" : table.name))
                .append(" (");
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(UiPortsEditor.cellValueRules().quoteIdentifier(names.get(i)));
        }
        out.append(") VALUES (");
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) out.append(", ");
            Cell cell = cells[i];
            if (cell.isNull()) {
                out.append("NULL");
            } else if (cell.numeric) {
                out.append(cell.text);
            } else {
                out.append(UiPortsEditor.cellValueRules().quoteStringLiteral(cell.text));
            }
        }
        return out.append(");").toString();
    }

    void copyToClipboard(String text, String message) {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null) return;
        manager.setPrimaryClip(ClipData.newPlainText("SQLite", text));
        feedback( message);
    }

    String safeName() {
        String path = originalPath != null ? originalPath : dbPath;
        if (path == null) return "database";
        String name = new File(path).getName();
        return name.isEmpty() ? path : name;
    }

    private String parentPath() {
        String path = originalPath != null ? originalPath : dbPath;
        if (path == null) return "";
        File parent = new File(path).getParentFile();
        return parent == null ? path : parent.getAbsolutePath();
    }

    private static String safeFileName(String name) {
        return SqlQueryRules.defaultInstance.safeFileName(name);
    }

    int color(int attr, int fallback) {
        return MaterialColors.getColor(getWindow().getDecorView(), attr, fallback);
    }

    int dp(int value) {
        return DbViewerShared.dp(this, value);
    }

    void feedback(CharSequence message) {
        DbViewerShared.feedback(this, message);
    }

    void feedback(@androidx.annotation.StringRes int resId) {
        DbViewerShared.feedback(this, resId);
    }

    int match() {
        return DbViewerShared.match();
    }

    int wrap() {
        return DbViewerShared.wrap();
    }

    LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(match(), wrap());
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(wrap(), wrap());
    }

    private FrameLayout.LayoutParams matchMatch() {
        return new FrameLayout.LayoutParams(match(), match());
    }

    static final class Field {
        TextInputLayout layout;
        TextInputEditText input;
    }

    static final class FormField {
        final SqliteEditor.Column column;
        final Field field;
        final MaterialCheckBox nullBox;
        final boolean blob;

        FormField(SqliteEditor.Column column, Field field, MaterialCheckBox nullBox, boolean blob) {
            this.column = column;
            this.field = field;
            this.nullBox = nullBox;
            this.blob = blob;
        }
    }

    static final class RowKeyRef {
        final SqliteEditor.RowKey key;
        final Cell[] cells;
        final List<String> names;

        RowKeyRef(SqliteEditor.RowKey key, Cell[] cells, List<String> names) {
            this.key = key;
            this.cells = cells;
            this.names = names;
        }
    }
    @Override
    protected void onDestroy() {
        TransferControl ctrl = activeCipherControl;
        activeCipherControl = null;
        if (ctrl != null) ctrl.cancel();
        hideDependencyProgress();
        AppExecutors.mainHandler().removeCallbacksAndMessages(null);
        final SqliteEditor active = editor;
        editor = null;
        final File working = workingFile;
        final boolean finishing = isFinishing();
        AppExecutors.io().execute(() -> {
            if (active != null) active.close();
            if (finishing && working != null && !SqliteSave.isSameFile(working, new File(originalPath))) {
                SqliteSave.deleteWorkingCopy(working);
            }
        });
        super.onDestroy();
    }
}
