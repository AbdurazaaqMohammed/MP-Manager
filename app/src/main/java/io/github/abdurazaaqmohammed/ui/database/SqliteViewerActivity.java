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
import android.widget.EditText;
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
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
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
    private static final Object INVALID = new Object();

    private String dbPath;
    private String originalPath;
    private File workingFile;
    private String originalFingerprint;
    private char delimiter = ',';
    private int pendingExport = EXPORT_CSV;
    private volatile SqliteEditor editor;
    private String passphrase;
    private boolean hintedEncrypted;
    private List<TableInfo> tables = new ArrayList<>();
    private TableInfo table;
    private Page page;
    private int pageIndex;
    private int pageSize = SqliteEditor.PAGE_SIZE;
    private int activeTab;
    private TabLayout tabLayout;
    private LinearLayout dataPage;
    private ScrollView structurePage;
    private ScrollView infoPage;
    private LinearLayout structureBody;
    private LinearLayout infoBody;
    private String filter = "";
    private String sortColumn;
    private boolean sortAsc = true;
    private boolean dirty;
    private boolean busy;
    private boolean readOnly;
    private long loadToken;

    private String restoreTableName;
    private int restoreTab = -1;
    private boolean pendingScrollRestore;
    private int pendingScrollX;
    private int pendingScrollY;
    private int restorePage;
    private String restoreFilter = "";
    private String restoreSortColumn;
    private boolean restoreSortAsc = true;

    private MaterialToolbar toolbar;
    private MaterialButton tableButton;
    private MaterialButton schemaButton;
    private MaterialButton consoleButton;
    private MaterialButton toolsButton;
    private MaterialButton addButton;
    private MaterialButton saveButton;
    private MaterialButton previousButton;
    private MaterialButton nextButton;
    private TextInputLayout searchLayout;
    private TextInputEditText searchInput;
    private TextView infoView;
    private TextView readonlyView;
    private TextView pageView;
    private TextView emptyView;
    private ProgressBar progress;
    private HorizontalScrollView headerScroll;
    private HorizontalScrollView dataScroll;
    private ScrollView dataVertical;
    private TableLayout headerTable;
    private TableLayout dataTable;
    private boolean syncingScroll;
    private Runnable pendingSearch;

    private ActivityResultLauncher<Intent> consoleLauncher;
    private ActivityResultLauncher<Intent> schemaLauncher;
    private ActivityResultLauncher<String> exportLauncher;
    private ActivityResultLauncher<String[]> importLauncher;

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
                new ActivityResultContracts.CreateDocument("*/*"), this::onExportUri);
        importLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(), this::onImportUri);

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
        tableButton.setOnClickListener(v -> showTablePicker());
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
        schemaButton.setOnClickListener(v -> showSchema());
        iconRow.addView(schemaButton);

        consoleButton = UiButtons.createIcon(this, R.drawable.code_24px, R.string.sqlite_sql);
        consoleButton.setOnClickListener(v -> openConsole());
        LinearLayout.LayoutParams consoleLp = new LinearLayout.LayoutParams(wrap(), wrap());
        consoleLp.leftMargin = dp(8);
        iconRow.addView(consoleButton, consoleLp);

        toolsButton = UiButtons.createIcon(this, R.drawable.baseline_more_vert_24,
                R.string.sqlite_tools);
        toolsButton.setOnClickListener(v -> showTools());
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
        pageView.setOnClickListener(v -> choosePageSize());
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
        saveButton.setOnClickListener(v -> saveDatabase(false));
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

    private AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        applyDialogChrome(dialog);
        return dialog;
    }

    private void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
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

    private void renderStructure() {
        if (structureBody == null) return;
        structureBody.removeAllViews();
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int muted = ColorUtils.setAlphaComponent(textColor, 170);
        int accent = color(com.google.android.material.R.attr.colorPrimary, 0xFF90CAF9);

        if (table == null) {
            structureBody.addView(emptyNote(R.string.sqlite_structure_empty));
            return;
        }
        TextView summary = new TextView(this);
        AppFont.applyTo(summary);
        summary.setText(getResources().getQuantityString(
                R.plurals.sqlite_structure_summary, table.columns.size(), table.columns.size()));
        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        summary.setTextColor(muted);
        structureBody.addView(summary, matchWrap());

        TableLayout fields = new TableLayout(this);
        LinearLayout.LayoutParams fieldsLp = new LinearLayout.LayoutParams(match(), wrap());
        fieldsLp.topMargin = dp(8);
        structureBody.addView(fields, fieldsLp);

        TableRow head = new TableRow(this);
        head.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 18));
        head.addView(cellHeader(getString(R.string.sqlite_field_name), textColor));
        head.addView(cellHeader(getString(R.string.sqlite_field_type), textColor));
        head.addView(cellHeader(getString(R.string.sqlite_field_constraints), textColor));
        fields.addView(head, matchWrap());

        for (int i = 0; i < table.columns.size(); i++) {
            SqliteEditor.Column column = table.columns.get(i);
            TableRow row = new TableRow(this);
            if (i % 2 == 0) {
                row.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 8));
            }
            row.addView(cellValue(column.name, textColor));
            row.addView(cellValue(column.typeLabel(), muted));
            row.addView(cellValue(column.constraints(), muted));
            fields.addView(row, matchWrap());
        }

        LinearLayout definitionHead = new LinearLayout(this);
        definitionHead.setOrientation(LinearLayout.HORIZONTAL);
        definitionHead.setGravity(Gravity.CENTER_VERTICAL);
        definitionHead.setPadding(0, dp(18), 0, dp(4));
        TextView label = new TextView(this);
        label.setText(R.string.sqlite_table_definition);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        label.setTextColor(textColor);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(label);
        definitionHead.addView(label, new LinearLayout.LayoutParams(0, wrap(), 1f));
        MaterialButton copy = UiButtons.create(this, getString(R.string.sqlite_copy_sql),
                R.drawable.baseline_content_copy_24, UiButtons.Variant.TONAL);
        AppFont.applyTo(copy);
        UiButtons.configureCompactPill(copy);
        copy.setMinHeight(dp(48));
        copy.setMinimumHeight(dp(48));
        definitionHead.addView(copy);
        structureBody.addView(definitionHead, matchWrap());

        TextView sql = new TextView(this);
        sql.setTypeface(Typeface.MONOSPACE);
        sql.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sql.setTextColor(textColor);
        sql.setTextIsSelectable(true);
        String definition = table.sql == null || table.sql.trim().isEmpty()
                ? "" : table.sql.trim();
        sql.setText(highlightSql(definition, accent));
        LinearLayout.LayoutParams sqlLp = new LinearLayout.LayoutParams(match(), wrap());
        sqlLp.topMargin = dp(6);
        structureBody.addView(sql, sqlLp);
        copy.setOnClickListener(v -> {
            copySql(definition);
            feedback( R.string.sqlite_copied);
        });
    }

    private void renderInfo() {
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
    private int tableCount;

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

    private TextView emptyNote(int text) {
        TextView note = new TextView(this);
        AppFont.applyTo(note);
        note.setText(text);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        note.setAlpha(0.7f);
        note.setPadding(0, dp(24), 0, dp(24));
        return note;
    }

    private TextView cellHeader(String label, int textColor) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        view.setTextColor(textColor);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(view);
        view.setPadding(dp(6), dp(8), dp(6), dp(8));
        view.setLayoutParams(new TableRow.LayoutParams(0, wrap(), 1f));
        return view;
    }

    private TextView cellValue(String label, int textColor) {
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
    private static CharSequence highlightSql(String sql, int accent) {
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

    private void copySql(String sql) {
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

    private void openDatabase() {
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
                String preferredTable = restored ? null : pickInitialTable(opened, loaded);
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

    private void onDatabaseReady(List<TableInfo> loaded, boolean ro, boolean restored) {
        onDatabaseReady(loaded, ro, restored, null);
    }

    private void onDatabaseReady(List<TableInfo> loaded, boolean ro, boolean restored,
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
            table = defaultTable();
            filter = "";
            sortColumn = null;
            sortAsc = true;
            pageIndex = 0;
        }
        if (searchInput != null && !filter.equals(searchInput.getText().toString())) {
            searchInput.setText(filter);
        }
        updateTableButton();
        updateSaveState();
        loadPage();
        if (restored && restoreTab > 0 && tabLayout != null && restoreTab < tabLayout.getTabCount()) {
            TabLayout.Tab tab = tabLayout.getTabAt(restoreTab);
            if (tab != null) tab.select();
        }
    }

    private void loadPage() {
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
                    renderPage(loaded);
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

    // -------------------------------------------------------------- rendering

    private void renderPage(Page loaded) {
        page = loaded;
        table = loaded.table;
        setBusy(false);
        updateTableButton();

        int columns = loaded.columnNames.size();
        if (filter.isEmpty()) {
            infoView.setText(getResources().getQuantityString(
                    R.plurals.sqlite_rows_info, loaded.totalRows, loaded.totalRows, columns));
        } else {
            infoView.setText(getResources().getQuantityString(
                    R.plurals.sqlite_filtered_info, loaded.totalRows,
                    loaded.totalRows, loaded.baseRows, columns));
        }
        pageView.setText(getString(R.string.sqlite_page_info,
                loaded.pageCount == 0 ? 0 : loaded.pageIndex + 1, loaded.pageCount));
        addButton.setEnabled(!readOnly && !busy && table.insertable());
        if (activeTab == 1) renderStructure();
        else if (activeTab == 2) renderInfo();

        renderHeader(loaded.columnNames);
        if (loaded.rows.isEmpty()) {
            pendingScrollRestore = false;
            dataTable.removeAllViews();
            dataScroll.setVisibility(View.GONE);
            emptyView.setText(filter.isEmpty() ? R.string.sqlite_empty_table : R.string.sqlite_no_matches);
            emptyView.setVisibility(View.VISIBLE);
            updateSaveState();
            return;
        }
        emptyView.setVisibility(View.GONE);
        dataScroll.setVisibility(View.VISIBLE);
        renderRows(loaded);
        updateSaveState();
        if (pendingScrollRestore) {
            pendingScrollRestore = false;
            // renderHeader reset both scroll axes above; reapply the restored
            // position deferred until the rebuilt table has been measured.
            int restoreX = pendingScrollX;
            int restoreY = pendingScrollY;
            Runnable restoreScroll = new Runnable() {
                int attempts;
                @Override public void run() {
                    boolean measured = dataVertical.getWidth() > 0
                            && dataScroll.getChildCount() > 0
                            && dataScroll.getChildAt(0).getWidth() > dataScroll.getWidth();
                    if (!measured && ++attempts < 60) {
                        dataVertical.post(this);
                        return;
                    }
                    dataScroll.scrollTo(restoreX, 0);
                    dataVertical.scrollTo(0, restoreY);
                }
            };
            dataVertical.post(restoreScroll);
        }
    }

    private int[] columnWidths(List<String> names, List<Cell[]> rows) {
        int[] widths = new int[names.size()];
        for (int c = 0; c < names.size(); c++) {
            int longest = names.get(c).length();
            if (table != null) {
                SqliteEditor.Column column = table.column(names.get(c));
                if (column != null) longest = Math.max(longest, column.typeLabel().length());
            }
            for (int r = 0; r < rows.size() && r < 30; r++) {
                String value = rows.get(r)[c].text;
                if (value != null) longest = Math.max(longest, Math.min(value.length(), 40));
            }
            widths[c] = dp(Math.max(84, Math.min(300, 24 + longest * 7)));
        }
        return widths;
    }

    private void renderHeader(List<String> names) {
        headerTable.removeAllViews();
        headerScroll.scrollTo(0, 0);
        dataScroll.scrollTo(0, 0);
        if (dataVertical != null) dataVertical.scrollTo(0, 0);
        if (names.isEmpty()) return;

        int surfaceVariant = color(com.google.android.material.R.attr.colorSurfaceVariant, 0xFF2A2A2A);
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int[] widths = columnWidths(names, page == null ? Collections.emptyList() : page.rows);

        TableRow row = new TableRow(this);
        row.setBaselineAligned(false);
        row.setBackgroundColor(surfaceVariant);
        addIndexHeader(row, textColor);
        for (int c = 0; c < names.size(); c++) {
            String name = names.get(c);
            SqliteEditor.Column column = table == null ? null : table.column(name);
            String type = column == null ? "" : column.typeLabel();
            boolean sorted = name.equals(sortColumn);
            if (sorted) type = (sortAsc ? "▲ " : "▼ ") + type;

            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setMinimumHeight(dp(48));
            cell.setPadding(dp(10), dp(8), dp(10), dp(8));
            cell.setBackground(headerBackground(surfaceVariant));

            TextView title = new TextView(this);
            title.setText(name);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            AppFont.applyTo(title);
            title.setTextColor(textColor);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            cell.addView(title, matchWrap());

            TextView subtitle = new TextView(this);
            AppFont.applyTo(subtitle);
            subtitle.setText(type);
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            subtitle.setTextColor(textColor);
            subtitle.setAlpha(0.65f);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            cell.addView(subtitle, matchWrap());

            final String columnName = name;
            cell.setOnClickListener(v -> toggleSort(columnName));
            row.addView(cell, new TableRow.LayoutParams(widths[c], wrap()));
        }
        headerTable.addView(row, new TableLayout.LayoutParams(wrap(), wrap()));
    }

    private android.graphics.drawable.Drawable headerBackground(int baseColor) {
        android.graphics.drawable.GradientDrawable drawable =
                new android.graphics.drawable.GradientDrawable();
        drawable.setColor(baseColor);
        drawable.setStroke(dp(1), ColorUtils.setAlphaComponent(Color.GRAY, 50));
        return drawable;
    }

    private void addIndexHeader(TableRow row, int textColor) {
        TextView index = new TextView(this);
        index.setText("#");
        index.setGravity(Gravity.CENTER);
        index.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        index.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(index);
        index.setMinimumHeight(dp(48));
        index.setTextColor(textColor);
        index.setBackground(headerBackground(color(com.google.android.material.R.attr.colorSurfaceVariant, 0xFF2A2A2A)));
        row.addView(index, new TableRow.LayoutParams(dp(52), wrap()));
    }

    private void renderRows(Page loaded) {
        dataTable.removeAllViews();
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int surface = color(com.google.android.material.R.attr.colorSurface, 0xFF1E1E1E);
        int surfaceVariant = color(com.google.android.material.R.attr.colorSurfaceVariant, 0xFF2A2A2A);
        int alternate = ColorUtils.setAlphaComponent(surfaceVariant, 44);
        int[] widths = columnWidths(loaded.columnNames, loaded.rows);
        int baseRow = loaded.pageIndex * loaded.pageSize;

        for (int r = 0; r < loaded.rows.size(); r++) {
            final RowKeyRef keyRef = new RowKeyRef(
                    loaded.keys.get(r), loaded.rows.get(r), loaded.columnNames);
            int rowColor = r % 2 == 0 ? surface : alternate;

            TableRow row = new TableRow(this);
            // These full-height targets use different font metrics; baseline
            // alignment can shift the index below the row and clip its target.
            row.setBaselineAligned(false);
            row.setBackgroundColor(rowColor);

            TextView index = new TextView(this);
            index.setText(String.valueOf(baseRow + r + 1));
            index.setGravity(Gravity.CENTER);
            index.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            index.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            index.setMinimumHeight(dp(48));
            index.setTextColor(textColor);
            index.setContentDescription(getString(R.string.sqlite_row_actions));
            index.setBackground(cellBackground(rowColor));
            index.setOnClickListener(v -> showRowMenu(keyRef));
            index.setOnLongClickListener(v -> {
                showRowMenu(keyRef);
                return true;
            });
            row.addView(index, new TableRow.LayoutParams(dp(52), wrap()));

            for (int c = 0; c < loaded.columnNames.size(); c++) {
                Cell cell = loaded.rows.get(r)[c];
                TextView view = new TextView(this);
                view.setSingleLine(true);
                view.setEllipsize(TextUtils.TruncateAt.END);
                view.setPadding(dp(10), dp(10), dp(10), dp(10));
                view.setMinimumHeight(dp(48));
                view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                view.setTextColor(textColor);
                view.setBackground(cellBackground(rowColor));
                if (cell.isNull()) {
                    view.setText("NULL");
                    view.setAlpha(0.55f);
                    view.setTypeface(Typeface.DEFAULT, Typeface.ITALIC);
                } else if (cell.isBlob()) {
                    view.setText(cell.text);
                    view.setAlpha(0.7f);
                    view.setTypeface(Typeface.DEFAULT, Typeface.ITALIC);
                } else {
                    view.setText(cell.text);
                    if (cell.numeric) view.setTypeface(Typeface.MONOSPACE);
                }

                final int columnIndex = c;
                final RowKeyRef reference = keyRef;
                view.setOnClickListener(v -> {
                    String name = loaded.columnNames.get(columnIndex);
                    SqliteEditor.Column column = table == null ? null : table.column(name);
                    if (column != null) showCellEditor(reference, column, reference.cells[columnIndex]);
                });
                view.setOnLongClickListener(v -> {
                    showRowMenu(reference);
                    return true;
                });
                row.addView(view, new TableRow.LayoutParams(widths[c], wrap()));
            }
            dataTable.addView(row, new TableLayout.LayoutParams(wrap(), wrap()));
        }
    }

    private android.graphics.drawable.Drawable cellBackground(int baseColor) {
        android.graphics.drawable.GradientDrawable drawable =
                new android.graphics.drawable.GradientDrawable();
        drawable.setColor(baseColor);
        drawable.setStroke(dp(1), ColorUtils.setAlphaComponent(Color.GRAY, 34));
        return drawable;
    }

    private void toggleSort(String columnName) {
        if (busy || table == null || table.column(columnName) == null) return;
        if (columnName.equals(sortColumn)) {
            sortAsc = !sortAsc;
        } else {
            sortColumn = columnName;
            sortAsc = true;
        }
        pageIndex = 0;
        loadPage();
    }

    @Nullable
    private static String pickInitialTable(SqliteEditor opened, List<TableInfo> loaded) {
        if (loaded.isEmpty()) return null;
        for (TableInfo candidate : loaded) {
            if ("android_metadata".equals(candidate.name)) continue;
            if (candidate.editable && candidate.rowIdAlias != null
                    && !candidate.primaryKeyColumns.isEmpty() && opened.hasAnyRow(candidate)) {
                return candidate.name;
            }
        }
        for (TableInfo candidate : loaded) {
            if ("android_metadata".equals(candidate.name)) continue;
            if (opened.hasAnyRow(candidate)) return candidate.name;
        }
        return null;
    }

    private TableInfo defaultTable() {
        TableInfo fallback = null;
        TableInfo rowIdTable = null;
        for (TableInfo candidate : tables) {
            if ("android_metadata".equals(candidate.name)) continue;
            if (fallback == null) fallback = candidate;
            if (!candidate.editable || candidate.rowIdAlias == null) continue;
            // Prefer a table with an explicit key: usually the main object,
            // and it supports every row action.
            if (!candidate.primaryKeyColumns.isEmpty()) return candidate;
            if (rowIdTable == null) rowIdTable = candidate;
        }
        if (rowIdTable != null) return rowIdTable;
        return fallback != null ? fallback : tables.get(0);
    }

    private void updateTableButton() {
        if (table == null) return;
        String suffix = table.view
                ? getString(R.string.sqlite_view_suffix)
                : (table.editable ? "" : getString(R.string.sqlite_read_only_suffix));
        tableButton.setText(table.name + suffix);
    }

    // ---------------------------------------------------------------- actions

    private void showTablePicker() {
        if (busy || tables.isEmpty()) return;
        String[] labels = new String[tables.size()];
        int checked = 0;
        for (int i = 0; i < tables.size(); i++) {
            TableInfo info = tables.get(i);
            labels[i] = info.name
                    + (info.view ? getString(R.string.sqlite_view_suffix) : "")
                    + "  ·  " + getResources().getQuantityString(
                    R.plurals.sqlite_structure_summary, info.columns.size(), info.columns.size());
            if (table != null && info.name.equals(table.name)) checked = i;
        }
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_choose_table)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    selectTable(tables.get(which));
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void selectTable(TableInfo selected) {
        if (busy || selected == null) return;
        if (table != null && selected.name.equals(table.name)) return;
        table = selected;
        page = null;
        pageIndex = 0;
        sortColumn = null;
        sortAsc = true;
        filter = "";
        if (searchInput != null) searchInput.setText("");
        updateTableButton();
        loadPage();
    }

    private void showCellEditor(RowKeyRef reference, SqliteEditor.Column column, Cell cell) {
        if (readOnly) {
            feedback( R.string.sqlite_read_only_notice);
            return;
        }
        if (table == null || !table.editable) {
            feedback( R.string.sqlite_object_read_only);
            return;
        }
        if (cell.isBlob() || column.isBlobType()) {
            openBlobEditor(reference, column);
            return;
        }
        if (cell.truncated) {
            showDialog(BaseDialog.builder(this)
                    .setTitle(column.name + " · " + column.typeLabel())
                    .setMessage(cell.text)
                    .setPositiveButton(android.R.string.ok, null));
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        Field field = field(dialogContext, column.name + " · " + column.typeLabel(),
                cell.isNull() ? "" : cell.text, true);

        String[] modes = {
                getString(R.string.sqlite_type_auto),
                getString(R.string.sqlite_type_text),
                getString(R.string.sqlite_type_integer),
                getString(R.string.sqlite_type_real),
                getString(R.string.sqlite_type_null)
        };
        int[] selectedMode = {0};
        TextInputLayout modeSelect = MpFields.exposedSelect(dialogContext,
                getString(R.string.sqlite_store_as), modes, 0,
                index -> selectedMode[0] = index);

        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(8), dp(24), 0);

        content.addView(modeSelect, matchWrap());
        LinearLayout.LayoutParams fieldLp = new LinearLayout.LayoutParams(match(), wrap());
        fieldLp.topMargin = dp(10);
        content.addView(field.layout, fieldLp);

        AlertDialog dialog = builder
                .setTitle(getString(R.string.sqlite_edit_cell, column.name))
                .setView(content)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.sqlite_type_null,
                        (d, w) -> applyCell(reference, column, null))
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    int selected = selectedMode[0];
                    if (selected == 4) {
                        dialog.dismiss();
                        applyCell(reference, column, null);
                        return;
                    }
                    Object value = parseCellValue(column, field.input.getText().toString(), selected);
                    if (value == INVALID) {
                        field.layout.setError(getString(selected == 2
                                ? R.string.sqlite_invalid_integer : R.string.sqlite_invalid_real));
                        return;
                    }
                    dialog.dismiss();
                    applyCell(reference, column, value);
                }));
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    private void applyCell(RowKeyRef reference, SqliteEditor.Column column, @Nullable Object value) {
        SqliteEditor active = editor;
        if (active == null || table == null || reference.key == null) return;
        final TableInfo target = table;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                active.updateCell(target, reference.key, column.name, value);
                dirty = true;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    updateSaveState();
                    loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    feedback(
                            getString(R.string.sqlite_update_failed, message));
                });
            }
        });
    }

    // ------------------------------------------------------------ blob editor

    /** Bytes the hex editor accepts in one dialog; keeps DEX/heap pressure bounded. */
    private static final int MAX_BLOB_EDIT = 256 * 1024;
    private static final int EXPORT_CSV = 0;
    private static final int EXPORT_JSON = 1;
    private static final int EXPORT_SQL = 2;

    private void openBlobEditor(RowKeyRef reference, SqliteEditor.Column column) {
        SqliteEditor active = editor;
        if (active == null || table == null || reference.key == null) return;
        final TableInfo target = table;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                byte[] bytes = active.readBlob(target, reference.key, column.name);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    showBlobDialog(reference, column, bytes);
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    feedback(
                            getString(R.string.sqlite_update_failed, message));
                });
            }
        });
    }

    private void showBlobDialog(RowKeyRef reference, SqliteEditor.Column column,
                                @Nullable byte[] bytes) {
        int length = bytes == null ? 0 : bytes.length;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        if (length > MAX_BLOB_EDIT) {
            showDialog(builder
                    .setTitle(getString(R.string.sqlite_edit_cell, column.name))
                    .setMessage(getString(R.string.sqlite_blob_too_large,
                            SqliteSqlUtils.formatBytes(length),
                            SqliteSqlUtils.formatBytes(MAX_BLOB_EDIT)))
                    .setPositiveButton(R.string.sqlite_type_null,
                            (d, w) -> applyCell(reference, column, null))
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
                        (d, w) -> applyCell(reference, column, null))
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
                    applyCell(reference, column, parsed);
                }));
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    // ------------------------------------------------------------------ tools

    private void showTools() {
        if (busy) return;
        String[] actions = {getString(R.string.sqlite_integrity_check),
                getString(R.string.sqlite_export_csv),
                getString(R.string.sqlite_export_json),
                getString(R.string.sqlite_export_sql),
                getString(R.string.sqlite_import_csv),
                getString(R.string.sqlite_restore_backup)};
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_tools)
                .setItems(actions, (d, which) -> {
                    if (which == 0) runIntegrityCheck();
                    else if (which == 1) startExport(EXPORT_CSV);
                    else if (which == 2) startExport(EXPORT_JSON);
                    else if (which == 3) startExport(EXPORT_SQL);
                    else if (which == 4) startImport();
                    else showRestorePoints();
                }));
    }

    private void runIntegrityCheck() {
        SqliteEditor active = editor;
        if (active == null) return;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                List<String> problems = new ArrayList<>(active.integrityProblemsFull());
                problems.addAll(active.foreignKeyProblems());
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    boolean ok = problems.isEmpty();
                    showDialog(BaseDialog.builder(this)
                            .setTitle(R.string.sqlite_integrity_check)
                            .setMessage(ok
                                    ? getString(R.string.sqlite_integrity_ok)
                                    : getString(R.string.sqlite_integrity_problems,
                                    problems.size(),
                                    android.text.TextUtils.join("\n", problems)))
                            .setPositiveButton(android.R.string.ok, null));
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    feedback(
                            getString(R.string.sqlite_integrity_failed, message));
                });
            }
        });
    }

    private void startExport(int format) {
        if (table == null) {
            feedback( R.string.sqlite_tools_need_table);
            return;
        }
        pendingExport = format;
        final String base = table.name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (format == EXPORT_CSV) {
            chooseDelimiter(() -> exportLauncher.launch(base + ".csv"));
        } else if (format == EXPORT_JSON) {
            exportLauncher.launch(base + ".json");
        } else {
            exportLauncher.launch(base + ".sql");
        }
    }

    /** Page density picker on the pager footer, mirroring MT's page selector. */
    private void choosePageSize() {
        int[] sizes = {50, 100, 250, 500};
        String[] labels = new String[sizes.length];
        for (int i = 0; i < sizes.length; i++) {
            labels[i] = getString(R.string.sqlite_page_size_format, sizes[i]);
        }
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_page_size_title)
                .setItems(labels, (d, which) -> {
                    if (sizes[which] == pageSize) return;
                    pageSize = sizes[which];
                    pageIndex = 0;
                    loadPage();
                }));
    }

    private void chooseDelimiter(Runnable next) {
        String[] options = {getString(R.string.sqlite_delimiter_comma),
                getString(R.string.sqlite_delimiter_semicolon),
                getString(R.string.sqlite_delimiter_tab)};
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_delimiter_title)
                .setItems(options, (d, which) -> {
                    delimiter = which == 0 ? ',' : which == 1 ? ';' : '\t';
                    next.run();
                }));
    }

    private void onExportUri(@Nullable android.net.Uri uri) {
        if (uri == null) return;
        SqliteEditor active = editor;
        final TableInfo target = table;
        final int format = pendingExport;
        if (active == null || target == null) return;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            String failure = null;
            int rows = 0;
            try (java.io.OutputStream raw = getContentResolver().openOutputStream(uri, "w")) {
                if (raw == null) throw new IOException("The chosen file cannot be written");
                java.io.OutputStreamWriter writer = new java.io.OutputStreamWriter(
                        raw, java.nio.charset.StandardCharsets.UTF_8);
                if (format == EXPORT_CSV) rows = active.exportCsv(target, writer, delimiter);
                else if (format == EXPORT_JSON) rows = active.exportJson(target, writer);
                else rows = active.exportSql(target, writer);
                writer.flush();
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            final String error = failure;
            final int written = rows;
            AppExecutors.runOnUiIfAlive(this, () -> {
                setBusy(false);
                if (error == null) {
                    feedback( getString(R.string.sqlite_export_done,
                            written, uri.getLastPathSegment()));
                } else {
                    feedback(
                            getString(R.string.sqlite_export_failed, error));
                }
            });
        });
    }

    private void startImport() {
        if (table == null) {
            feedback( R.string.sqlite_tools_need_table);
            return;
        }
        if (readOnly || !table.editable) {
            feedback( R.string.sqlite_object_read_only);
            return;
        }
        chooseDelimiter(() ->
                importLauncher.launch(new String[]{"text/*", "text/csv", "application/csv"}));
    }

    private void onImportUri(@Nullable android.net.Uri uri) {
        if (uri == null) return;
        SqliteEditor active = editor;
        final TableInfo target = table;
        final char separator = delimiter;
        if (active == null || target == null) return;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            String failure = null;
            int imported = 0;
            try (java.io.InputStream raw = getContentResolver().openInputStream(uri)) {
                if (raw == null) throw new IOException("The chosen file cannot be read");
                java.io.Reader reader = new java.io.InputStreamReader(
                        raw, java.nio.charset.StandardCharsets.UTF_8);
                try (CsvCodec.CsvReader csv = new CsvCodec.CsvReader(reader, separator)) {
                    imported = active.importRows(target, new CsvTableRows(target, csv));
                }
                if (imported == 0) throw new IOException(getString(R.string.sqlite_import_empty));
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            final String error = failure;
            final int count = imported;
            AppExecutors.runOnUiIfAlive(this, () -> {
                setBusy(false);
                if (error == null) {
                    dirty = true;
                    updateSaveState();
                    loadPage();
                    feedback(
                            getString(R.string.sqlite_import_done, count));
                } else {
                    feedback(
                            getString(R.string.sqlite_import_failed, error));
                }
            });
        });
    }

    private void showRestorePoints() {
        File target = new File(originalPath);
        List<File> backups = new ArrayList<>();
        for (File backup : DatabaseBackups.list(target)) {
            if (backup.isFile() && backup.getName().startsWith(target.getName() + ".bak")) {
                backups.add(backup);
            }
        }
        if (backups.isEmpty()) {
            feedback( R.string.sqlite_no_backups);
            return;
        }
        String[] labels = new String[backups.size()];
        java.text.SimpleDateFormat format =
                new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT);
        for (int i = 0; i < backups.size(); i++) {
            File backup = backups.get(i);
            labels[i] = backup.getName() + "  ·  "
                    + format.format(new java.util.Date(backup.lastModified()))
                    + "  ·  " + SqliteSqlUtils.formatBytes(backup.length());
        }
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_restore_title)
                .setItems(labels, (d, which) -> confirmRestore(backups.get(which))));
    }

    private void confirmRestore(File backup) {
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_restore_title)
                .setMessage(getString(R.string.sqlite_restore_message, backup.getName()))
                .setPositiveButton(R.string.sqlite_restore_backup, (d, w) -> {
                    setBusy(true);
                    AppExecutors.io().execute(() -> {
                        String failure = null;
                        try {
                            SqliteEditor active = editor;
                            if (active != null) active.close();
                            editor = null;
                            DatabaseBackups.restore(backup, new File(originalPath), false);
                            if (workingFile != null) SqliteSave.deleteWorkingCopy(workingFile);
                            workingFile = null;
                            dirty = false;
                        } catch (Exception e) {
                            failure = Exceptions.briefMessage(e);
                        }
                        final String error = failure;
                        AppExecutors.runOnUiIfAlive(this, () -> {
                            setBusy(false);
                            if (error == null) {
                                feedback( R.string.sqlite_restore_done);
                                openDatabase();
                            } else {
                                feedback(
                                        getString(R.string.sqlite_restore_failed, error));
                            }
                        });
                    });
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    /**
     * Lazily maps CSV rows onto table columns. The first line is the header,
     * names match case-insensitively, unknown headers are ignored, missing
     * columns keep their DEFAULT, and an empty field stores NULL.
     */
    private final class CsvTableRows implements Iterable<Map<String, Object>> {

        private final TableInfo target;
        private final CsvCodec.CsvReader reader;
        private final List<SqliteEditor.Column> mapped = new ArrayList<>();
        private final List<Integer> indices = new ArrayList<>();
        private boolean headerRead;
        private int lineNumber = 1;

        CsvTableRows(TableInfo target, CsvCodec.CsvReader reader) {
            this.target = target;
            this.reader = reader;
        }

        @Override
        public java.util.Iterator<Map<String, Object>> iterator() {
            return new java.util.Iterator<Map<String, Object>>() {
                private Map<String, Object> next;

                @Override
                public boolean hasNext() {
                    if (next == null) next = readNext();
                    return next != null;
                }

                @Override
                public Map<String, Object> next() {
                    if (!hasNext()) throw new java.util.NoSuchElementException();
                    Map<String, Object> value = next;
                    next = null;
                    return value;
                }
            };
        }

        @Nullable
        private Map<String, Object> readNext() {
            try {
                if (!headerRead) {
                    List<String> header = reader.readRow();
                    if (header == null) throw new IllegalArgumentException(
                            getString(R.string.sqlite_import_empty));
                    if (!header.isEmpty() && header.get(0).startsWith("\ufeff")) {
                        header.set(0, header.get(0).substring(1));
                    }
                    for (int i = 0; i < header.size(); i++) {
                        SqliteEditor.Column column = target.column(header.get(i).trim());
                        if (column == null || column.generated) continue;
                        mapped.add(column);
                        indices.add(i);
                    }
                    if (mapped.isEmpty()) {
                        throw new IllegalArgumentException(
                                getString(R.string.sqlite_import_no_columns));
                    }
                    headerRead = true;
                }
                while (true) {
                    List<String> line = reader.readRow();
                    if (line == null) return null;
                    lineNumber++;
                    if (line.size() == 1 && line.get(0).isEmpty()) continue;
                    Map<String, Object> values = new LinkedHashMap<>();
                    for (int c = 0; c < mapped.size(); c++) {
                        SqliteEditor.Column column = mapped.get(c);
                        int index = indices.get(c);
                        String cell = index < line.size() ? line.get(index) : "";
                        if (cell.isEmpty()) {
                            values.put(column.name, null);
                            continue;
                        }
                        try {
                            values.put(column.name, convertImportValue(column, cell));
                        } catch (IllegalArgumentException e) {
                            throw new IllegalArgumentException(getString(
                                    R.string.sqlite_import_bad_value, lineNumber,
                                    column.name, cell));
                        }
                    }
                    return values;
                }
            } catch (IOException e) {
                throw new IllegalStateException("Could not read the CSV file: "
                        + Exceptions.briefMessage(e), e);
            }
        }
    }

    private Object convertImportValue(SqliteEditor.Column column, String cell) {
        String type = column.typeLabel();
        if (type.contains("INT")) return Long.parseLong(cell.trim());
        if (type.contains("REAL") || type.contains("FLOA") || type.contains("DOUB")
                || type.contains("NUM") || type.contains("DEC")) {
            return Double.parseDouble(cell.trim());
        }
        if (type.contains("BLOB")) {
            byte[] bytes = SqliteSqlUtils.parseHex(cell);
            if (bytes == null) throw new IllegalArgumentException("Not hex");
            return bytes;
        }
        return cell;
    }

    private void showRowMenu(RowKeyRef reference) {
        if (table == null) return;
        List<String> options = new ArrayList<>();
        if (table.editable) {
            options.add(getString(R.string.sqlite_edit_row));
            if (table.rowIdAlias != null) options.add(getString(R.string.sqlite_duplicate_row));
            options.add(getString(R.string.sqlite_delete_row));
        }
        options.add(getString(R.string.sqlite_copy_json));
        options.add(getString(R.string.sqlite_copy_insert));

        String title = reference.key == null || !reference.key.usesRowId()
                ? getString(R.string.sqlite_row_title_generic)
                : getString(R.string.sqlite_row_title, String.valueOf(reference.key.rowId));
        showDialog(BaseDialog.builder(this)
                .setTitle(title)
                .setItems(options.toArray(new String[0]), (dialog, which) -> {
                    String choice = options.get(which);
                    if (choice.equals(getString(R.string.sqlite_edit_row))) {
                        showRowForm(reference.key, reference.cells, reference.names);
                    } else if (choice.equals(getString(R.string.sqlite_duplicate_row))) {
                        duplicateRow(reference);
                    } else if (choice.equals(getString(R.string.sqlite_delete_row))) {
                        confirmDeleteRow(reference);
                    } else if (choice.equals(getString(R.string.sqlite_copy_json))) {
                        copyToClipboard(rowAsJson(reference.names, reference.cells),
                                getString(R.string.sqlite_copied_json));
                    } else if (choice.equals(getString(R.string.sqlite_copy_insert))) {
                        copyToClipboard(rowAsInsert(reference.names, reference.cells),
                                getString(R.string.sqlite_copied_insert));
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void duplicateRow(RowKeyRef reference) {
        SqliteEditor active = editor;
        if (active == null || table == null || reference.key == null) return;
        final TableInfo target = table;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                active.duplicateRow(target, reference.key);
                dirty = true;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    updateSaveState();
                    feedback( R.string.sqlite_duplicated);
                    loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    feedback(
                            getString(R.string.sqlite_update_failed, message));
                });
            }
        });
    }

    private void confirmDeleteRow(RowKeyRef reference) {
        if (reference.key == null) return;
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_delete_row)
                .setMessage(R.string.sqlite_delete_row_confirm)
                .setPositiveButton(R.string.delete, (d, w) -> deleteRow(reference))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void deleteRow(RowKeyRef reference) {
        SqliteEditor active = editor;
        if (active == null || table == null || reference.key == null) return;
        final TableInfo target = table;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                active.deleteRow(target, reference.key);
                dirty = true;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    updateSaveState();
                    feedback( R.string.sqlite_deleted);
                    loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    feedback(
                            getString(R.string.sqlite_update_failed, message));
                });
            }
        });
    }

    // --------------------------------------------------------------- row form

    private void showRowForm(@Nullable RowKey key, @Nullable Cell[] existing,
                             @Nullable List<String> names) {
        if (readOnly) {
            feedback( R.string.sqlite_read_only_notice);
            return;
        }
        if (table == null || !table.editable) {
            feedback( R.string.sqlite_object_read_only);
            return;
        }
        if (table.columns.isEmpty()) return;

        Map<String, Cell> current = new LinkedHashMap<>();
        if (existing != null && names != null) {
            for (int i = 0; i < names.size() && i < existing.length; i++) {
                current.put(names.get(i), existing[i]);
            }
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        ScrollView scroll = new ScrollView(dialogContext);
        LinearLayout form = new LinearLayout(dialogContext);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(8), dp(24), 0);
        scroll.addView(form, matchWrap());

        List<FormField> fields = new ArrayList<>();
        for (SqliteEditor.Column column : table.columns) {
            if (column.generated) continue;
            Cell cell = current.get(column.name);
            boolean blob = (cell != null && cell.isBlob()) || column.isBlobType()
                    || (cell != null && cell.truncated);

            TextView label = new TextView(dialogContext);
            label.setText(column.name + " · " + column.describe());
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            label.setAlpha(0.75f);
            AppFont.applyTo(label);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(match(), wrap());
            labelLp.topMargin = dp(10);
            form.addView(label, labelLp);

            Field field = field(dialogContext, "", blob ? cell.text :
                    (cell == null || cell.isNull() ? "" : cell.text), false);
            if (blob) field.input.setEnabled(false);

            MaterialCheckBox nullBox = MpFields.checkBox(dialogContext,
                    dialogContext.getString(R.string.sqlite_null_checkbox),
                    cell != null && cell.isNull(), null);

            LinearLayout row = new LinearLayout(dialogContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(field.layout, new LinearLayout.LayoutParams(0, wrap(), 1f));
            row.addView(nullBox, new LinearLayout.LayoutParams(wrap(), wrap()));
            form.addView(row, matchWrap());
            fields.add(new FormField(column, field, nullBox, blob));
        }

        AlertDialog dialog = builder
                .setTitle(key == null ? R.string.sqlite_add_row : R.string.sqlite_edit_row)
                .setView(scroll)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    LinkedHashMap<String, Object> values = new LinkedHashMap<>();
                    for (FormField formField : fields) {
                        String name = formField.column.name;
                        Cell old = current.get(name);
                        if (formField.blob && !formField.nullBox.isChecked()) continue;
                        if (formField.nullBox.isChecked()) {
                            if (key == null || old == null || !old.isNull()) values.put(name, null);
                            continue;
                        }
                        String text = formField.field.input.getText().toString();
                        if (key == null) {
                            if (!text.isEmpty()) values.put(name, autoValue(formField.column, text));
                        } else {
                            if (old != null && !old.isNull() && text.equals(old.text)) continue;
                            values.put(name, autoValue(formField.column, text));
                        }
                    }
                    dialog.dismiss();
                    if (key == null) {
                        insertRow(values);
                    } else if (!values.isEmpty()) {
                        updateRow(key, values);
                    }
                }));
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    private void insertRow(Map<String, Object> values) {
        SqliteEditor active = editor;
        if (active == null || table == null) return;
        final TableInfo target = table;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                active.insertRowTyped(target, values);
                dirty = true;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    updateSaveState();
                    feedback( R.string.sqlite_row_inserted);
                    loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    feedback(
                            getString(R.string.sqlite_insert_failed, message));
                });
            }
        });
    }

    private void updateRow(RowKey key, Map<String, Object> values) {
        SqliteEditor active = editor;
        if (active == null || table == null) return;
        final TableInfo target = table;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                active.updateRow(target, key, values);
                dirty = true;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    updateSaveState();
                    loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    feedback(
                            getString(R.string.sqlite_update_failed, message));
                });
            }
        });
    }

    private Object autoValue(SqliteEditor.Column column, String text) {
        String type = column.typeLabel();
        if (type.contains("INT")) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        if (type.contains("REAL") || type.contains("FLOA") || type.contains("DOUB")) {
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        if (type.contains("NUM") || type.contains("DEC")) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
            }
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return text;
    }

    private Object parseCellValue(SqliteEditor.Column column, String text, int mode) {
        switch (mode) {
            case 1:
                return text;
            case 2:
                try {
                    return Long.parseLong(text.trim());
                } catch (NumberFormatException e) {
                    return INVALID;
                }
            case 3:
                try {
                    return Double.parseDouble(text.trim());
                } catch (NumberFormatException e) {
                    return INVALID;
                }
            case 4:
                return null;
            case 0:
            default:
                return autoValue(column, text);
        }
    }

    // ----------------------------------------------------------------- schema

    private void showSchema() {
        if (busy || workingFile == null) return;
        Intent intent = new Intent(this, SqliteSchemaActivity.class)
                .putExtra(SqliteSchemaActivity.EXTRA_DB_PATH, workingFile.getAbsolutePath())
                .putExtra(SqliteSchemaActivity.EXTRA_DISPLAY_NAME, safeName())
                .putExtra(SqliteSchemaActivity.EXTRA_PASSPHRASE, passphrase);
        schemaLauncher.launch(intent);
    }

    private void onSchemaResult(ActivityResult result) {
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
        String name = result.getData().getStringExtra(SqliteSchemaActivity.EXTRA_OPEN_OBJECT);
        if (TextUtils.isEmpty(name)) return;
        openNamedTable(name);
    }

    private void openNamedTable(String name) {
        SqliteEditor active = editor;
        if (active == null || busy) return;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            TableInfo selected = null;
            String failure = null;
            try {
                selected = active.loadTable(name);
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            final TableInfo loaded = selected;
            final String error = failure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                setBusy(false);
                if (loaded == null) {
                    feedback( getString(R.string.sqlite_query_error,
                            error == null ? name : error));
                    return;
                }
                selectTable(loaded);
            });
        });
    }

    // ------------------------------------------------------------ SQL console

    private void openConsole() {
        if (busy || workingFile == null) return;
        Intent intent = new Intent(this, SqliteQueryActivity.class)
                .putExtra(SqliteQueryActivity.EXTRA_DB_PATH, workingFile.getAbsolutePath())
                .putExtra(SqliteQueryActivity.EXTRA_DISPLAY_NAME, safeName())
                .putExtra(SqliteQueryActivity.EXTRA_PASSPHRASE, passphrase)
                .putExtra(SqliteQueryActivity.EXTRA_ORIGINAL_PATH, originalPath);
        consoleLauncher.launch(intent);
    }

    private void onConsoleResult(ActivityResult result) {
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
        if (!result.getData().getBooleanExtra(SqliteQueryActivity.EXTRA_CHANGED, false)) return;
        dirty = true;
        updateSaveState();
        reloadTables();
    }

    private void reloadTables() {
        SqliteEditor active = editor;
        if (active == null) return;
        final String current = table == null ? null : table.name;
        setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                List<TableInfo> loaded = active.loadTables();
                AppExecutors.runOnUiIfAlive(this, () -> {
                    tables = loaded;
                    tableCount = loaded.size();
                    setBusy(false);
                    if (tables.isEmpty()) {
                        onDatabaseReady(loaded, readOnly, false);
                        return;
                    }
                    TableInfo replacement = tables.get(0);
                    if (current != null) {
                        for (TableInfo candidate : tables) {
                            if (candidate.name.equals(current)) {
                                replacement = candidate;
                                break;
                            }
                        }
                    }
                    pageIndex = 0;
                    table = replacement;
                    updateTableButton();
                    loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    feedback( getString(R.string.sqlite_query_error, message));
                });
            }
        });
    }

    // ------------------------------------------------------------------- save

    private void saveDatabase(boolean finishAfter) {
        SqliteEditor active = editor;
        if (active == null) {
            feedback( getString(R.string.sqlite_save_failed,
                    getString(R.string.sqlite_viewer)));
            return;
        }
        if (!dirty) {
            if (finishAfter) finish();
            return;
        }
        setBusy(true);
        AlertDialog saving = BaseDialog.builder(this)
                .setMessage(R.string.sqlite_saving)
                .setCancelable(false)
                .create();
        saving.show();
        DialogUtil.keepButtonsHorizontal(saving);
        applyDialogChrome(saving);

        final boolean backup = UiPrefs.genBackup(this);
        AppExecutors.io().execute(() -> {
            String failure = null;
            SqliteSave.SaveResult result = null;
            try {
                active.quickCheck();
                java.util.List<String> brokenKeys = active.foreignKeyProblems();
                if (!brokenKeys.isEmpty()) {
                    throw new IOException("Foreign key check failed: "
                            + android.text.TextUtils.join("; ", brokenKeys));
                }
                if (!active.checkpoint()) {
                    throw new IOException("The database is busy; try again once other readers finish");
                }
                active.close();
                editor = null;
                result = SqliteSave.save(this, workingFile, originalPath, backup,
                        originalFingerprint);
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            try {
                SqliteEditor reopened = new SqliteEditor(this, workingFile, passphrase, null);
                reopened.open();
                // Prove the staged bytes still open and pass the integrity
                // check before calling the save complete.
                reopened.quickCheck();
                editor = reopened;
                if (failure == null) {
                    try {
                        originalFingerprint = DatabaseFingerprint
                                .captureSqlite(new File(originalPath)).encode();
                    } catch (Exception ignored) {
                        originalFingerprint = null;
                    }
                }
            } catch (Exception e) {
                if (failure == null) failure = Exceptions.briefMessage(e);
            }
            final String error = failure;
            final SqliteSave.SaveResult saved = result;
            AppExecutors.runOnUiIfAlive(this, () -> {
                saving.dismiss();
                setBusy(false);
                if (error == null && saved != null) {
                    dirty = false;
                    updateSaveState();
                    feedback( getString(R.string.sqlite_saved_verified,
                            SqliteSqlUtils.formatBytes(saved.bytes)));
                    if (finishAfter) {
                        finish();
                    } else {
                        loadPage();
                    }
                } else {
                    updateSaveState();
                    showDialog(BaseDialog.builder(this)
                            .setTitle(R.string.sqlite_save_failed)
                            .setMessage(error == null ? "" : error)
                            .setPositiveButton(android.R.string.ok, null));
                }
            });
        });
    }

    private void attemptFinish() {
        if (busy) return;
        if (!dirty) {
            finish();
            return;
        }
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_leave_title)
                .setMessage(R.string.sqlite_leave_message)
                .setPositiveButton(R.string.save, (d, w) -> saveDatabase(true))
                .setNegativeButton(R.string.sqlite_discard, (d, w) -> finish())
                .setNeutralButton(R.string.sqlite_keep_editing, null));
    }

    private void updateSaveState() {
        if (saveButton != null) {
            saveButton.setEnabled(dirty && !busy && editor != null);
        }
        if (toolbar != null) {
            toolbar.setTitle(safeName() + (dirty ? " •" : ""));
        }
    }

    private void setBusy(boolean value) {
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

    private Field field(Context context, String hint, String value, boolean multiline) {
        Field field = new Field();
        field.layout = MpFields.outlinedText(context,
                hint.isEmpty() ? null : hint, null, multiline);
        field.input = (TextInputEditText) field.layout.getEditText();
        field.input.setText(value);
        field.input.setSingleLine(!multiline);
        if (multiline) field.input.setMinLines(2);
        return field;
    }

    private String rowAsJson(List<String> names, Cell[] cells) {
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

    private String rowAsInsert(List<String> names, Cell[] cells) {
        StringBuilder out = new StringBuilder("INSERT INTO ")
                .append(SqliteSqlUtils.quoteIdentifier(table == null ? "table" : table.name))
                .append(" (");
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(SqliteSqlUtils.quoteIdentifier(names.get(i)));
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
                out.append(SqliteSqlUtils.quoteStringLiteral(cell.text));
            }
        }
        return out.append(");").toString();
    }

    private void copyToClipboard(String text, String message) {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null) return;
        manager.setPrimaryClip(ClipData.newPlainText("SQLite", text));
        feedback( message);
    }

    private String safeName() {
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
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            out.append(Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == '_' ? c : '_');
        }
        return out.toString();
    }

    private int color(int attr, int fallback) {
        return MaterialColors.getColor(getWindow().getDecorView(), attr, fallback);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private int match() {
        return ViewGroup.LayoutParams.MATCH_PARENT;
    }

    private int wrap() {
        return ViewGroup.LayoutParams.WRAP_CONTENT;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(match(), wrap());
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(wrap(), wrap());
    }

    private FrameLayout.LayoutParams matchMatch() {
        return new FrameLayout.LayoutParams(match(), match());
    }

    private static final class Field {
        TextInputLayout layout;
        TextInputEditText input;
    }

    private static final class FormField {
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

    private static final class RowKeyRef {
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
