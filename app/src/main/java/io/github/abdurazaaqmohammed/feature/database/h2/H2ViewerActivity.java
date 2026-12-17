package io.github.abdurazaaqmohammed.feature.database.h2;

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
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFiles;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFingerprint;
import io.github.abdurazaaqmohammed.feature.database.h2.H2Editor.Column;
import io.github.abdurazaaqmohammed.feature.database.h2.H2Editor.Page;
import io.github.abdurazaaqmohammed.feature.database.h2.H2Editor.SqlResult;
import io.github.abdurazaaqmohammed.feature.database.h2.H2Editor.Table;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Table browser and row editor for H2 database files. */
public class H2ViewerActivity extends BaseActivity {

    public static final String EXTRA_DB_PATH = "extra_db_path";
    public static final String EXTRA_ORIGINAL_PATH = "extra_original_path";

    private static final String STATE_WORKING = "h2:working";
    private static final String STATE_FINGERPRINT = "h2:fingerprint";
    private static final String STATE_DIRTY = "h2:dirty";
    private static final String STATE_TABLE = "h2:table";
    private static final String STATE_PAGE = "h2:page";
    private static final String STATE_FILTER = "h2:filter";
    private static final String STATE_HSCROLL = "h2:hscroll";
    private static final String STATE_VSCROLL = "h2:vscroll";
    private static final String WORK_DIR = "h2_editor";

    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor();

    private String dbPath;
    private String originalPath;
    private File workingFile;
    private String originalFingerprint;
    private volatile H2Editor editor;
    private List<Table> tables = new ArrayList<>();
    private Table table;
    private Page page;
    private int pageIndex;
    private String filter = "";
    private boolean dirty;
    private boolean busy;
    private boolean readOnly;
    private long loadToken;

    private MaterialToolbar toolbar;
    private MaterialButton tableButton;
    private MaterialButton saveButton;
    private MaterialButton addButton;
    private MaterialButton previousButton;
    private MaterialButton nextButton;
    private TextInputLayout searchLayout;
    private TextInputEditText searchInput;
    private TextView infoView;
    private TextView readonlyView;
    private TextView emptyView;
    private TextView pageView;
    private ProgressBar progress;
    private HorizontalScrollView headerScroll;
    private HorizontalScrollView dataScroll;
    private ScrollView verticalScroll;
    private boolean pendingScrollRestore;
    private int pendingScrollX;
    private int pendingScrollY;
    private String pendingTableLabel;
    private TableLayout headerTable;
    private TableLayout dataTable;

    @Override
    protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        dbPath = getIntent().getStringExtra(EXTRA_DB_PATH);
        originalPath = getIntent().getStringExtra(EXTRA_ORIGINAL_PATH);
        if (TextUtils.isEmpty(originalPath)) originalPath = dbPath;
        if (TextUtils.isEmpty(dbPath)) {
            feedback(R.string.cannot_open_item);
            finish();
            return;
        }
        setContentView(buildUi());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                attemptFinish();
            }
        });
        if (state != null) {
            String saved = state.getString(STATE_WORKING);
            if (saved != null) {
                File candidate = new File(saved);
                if (candidate.isFile()) workingFile = candidate;
            }
            dirty = state.getBoolean(STATE_DIRTY, false);
            filter = state.getString(STATE_FILTER, "");
            originalFingerprint = state.getString(STATE_FINGERPRINT);
            if (searchInput != null) searchInput.setText(filter);
            // After setText: its watcher resets pageIndex to 0, so restore the
            // saved page last or recreation would always land on page one.
            pageIndex = state.getInt(STATE_PAGE, 0);
            pendingTableLabel = state.getString(STATE_TABLE);
            pendingScrollX = state.getInt(STATE_HSCROLL, 0);
            pendingScrollY = state.getInt(STATE_VSCROLL, 0);
            pendingScrollRestore = pendingScrollX != 0 || pendingScrollY != 0;
        }
        openDatabase();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (workingFile != null) out.putString(STATE_WORKING, workingFile.getAbsolutePath());
        if (originalFingerprint != null) {
            out.putString(STATE_FINGERPRINT, originalFingerprint);
        }
        out.putBoolean(STATE_DIRTY, dirty);
        out.putInt(STATE_PAGE, pageIndex);
        out.putString(STATE_FILTER, filter);
        out.putInt(STATE_HSCROLL, dataScroll == null ? 0 : dataScroll.getScrollX());
        out.putInt(STATE_VSCROLL, verticalScroll == null ? 0 : verticalScroll.getScrollY());
        if (table != null) out.putString(STATE_TABLE, table.label());
    }

    private View buildUi() {
        int surface = color(com.google.android.material.R.attr.colorSurface, 0xFF1E1E1E);
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int outline = color(com.google.android.material.R.attr.colorOutline, 0x33FFFFFF);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(new File(dbPath).getName());
        toolbar.setSubtitle(getString(R.string.database_h2_subtitle, folder()));
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            if (toolbar.getChildAt(i) instanceof TextView text) AppFont.applyTo(text);
        }
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> attemptFinish());
        root.addView(toolbar, wrap());

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(16), dp(10), dp(16), dp(4));

        LinearLayout pickerRow = new LinearLayout(this);
        pickerRow.setGravity(Gravity.CENTER_VERTICAL);
        tableButton = UiButtons.create(this, getString(R.string.sqlite_choose_table),
                R.drawable.ic_database_24px, UiButtons.Variant.TONAL);
        AppFont.applyTo(tableButton);
        tableButton.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        tableButton.setOnClickListener(v -> showTablePicker());
        pickerRow.addView(tableButton, new LinearLayout.LayoutParams(0, wrap(), 1f));

        MaterialButton sqlButton = UiButtons.createIcon(this, R.drawable.code_24px,
                R.string.sqlite_sql);
        sqlButton.setOnClickListener(v -> showSqlDialog());
        LinearLayout.LayoutParams sqlLp = new LinearLayout.LayoutParams(wrap(), wrap());
        sqlLp.leftMargin = dp(8);
        pickerRow.addView(sqlButton, sqlLp);
        controls.addView(pickerRow, wrap());
        root.addView(controls, wrap());

        searchLayout = MpFields.outlinedText(this,
                getString(R.string.sqlite_search_hint), null, false);
        searchLayout.setStartIconDrawable(R.drawable.search_24px);
        searchLayout.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        searchInput = (TextInputEditText) searchLayout.getEditText();
        searchInput.setSingleLine(true);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                filter = s.toString();
                pageIndex = 0;
                loadPage();
            }
        });
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                match(), ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.setMargins(dp(16), dp(4), dp(16), 0);
        root.addView(searchLayout, searchLp);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        root.addView(progress, new LinearLayout.LayoutParams(match(), dp(3)));

        infoView = new TextView(this);
        infoView.setPadding(dp(16), dp(6), dp(16), 0);
        infoView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        infoView.setTextColor(textColor);
        infoView.setAlpha(0.72f);
        AppFont.applyTo(infoView);
        root.addView(infoView);

        readonlyView = new TextView(this);
        readonlyView.setPadding(dp(16), dp(4), dp(16), 0);
        readonlyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        readonlyView.setText(R.string.database_read_only);
        readonlyView.setTextColor(color(com.google.android.material.R.attr.colorError, 0xFFB3261E));
        AppFont.applyTo(readonlyView);
        readonlyView.setVisibility(View.GONE);
        root.addView(readonlyView);

        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(18));
        card.setCardElevation(0f);
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ColorUtils.setAlphaComponent(outline, 90));
        card.setCardBackgroundColor(surface);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(match(), 0, 1f);
        cardLp.setMargins(dp(16), dp(8), dp(16), dp(4));
        root.addView(card, cardLp);

        LinearLayout cardBody = new LinearLayout(this);
        cardBody.setOrientation(LinearLayout.VERTICAL);
        card.addView(cardBody);

        headerScroll = new HorizontalScrollView(this);
        headerScroll.setHorizontalScrollBarEnabled(false);
        headerTable = new TableLayout(this);
        headerScroll.addView(headerTable);
        cardBody.addView(headerScroll, wrap());

        View divider = new View(this);
        divider.setBackgroundColor(ColorUtils.setAlphaComponent(outline, 120));
        cardBody.addView(divider, new LinearLayout.LayoutParams(match(), dp(1)));

        FrameLayout frame = new FrameLayout(this);
        cardBody.addView(frame, new LinearLayout.LayoutParams(match(), 0, 1f));
        dataScroll = new HorizontalScrollView(this);
        dataScroll.setHorizontalScrollBarEnabled(false);
        verticalScroll = new ScrollView(this);
        dataTable = new TableLayout(this);
        verticalScroll.addView(dataTable);
        dataScroll.addView(verticalScroll);
        frame.addView(dataScroll);
        emptyView = new TextView(this);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(24), dp(24), dp(24), dp(24));
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        emptyView.setTextColor(textColor);
        emptyView.setAlpha(0.7f);
        AppFont.applyTo(emptyView);
        emptyView.setVisibility(View.GONE);
        frame.addView(emptyView);

        headerScroll.setOnScrollChangeListener((v, x, y, ox, oy) -> dataScroll.scrollTo(x, 0));
        dataScroll.setOnScrollChangeListener((v, x, y, ox, oy) -> headerScroll.scrollTo(x, 0));

        LinearLayout bottom = new LinearLayout(this);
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
        pageView.setTypeface(Typeface.MONOSPACE);
        pageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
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
        bottom.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        addButton = UiButtons.createIcon(this, R.drawable.add_24px, R.string.sqlite_add_row);
        addButton.setOnClickListener(v -> showRowForm(-1, null));
        bottom.addView(addButton);
        saveButton = UiButtons.create(this, getString(R.string.save), R.drawable.save_24px,
                UiButtons.Variant.PRIMARY);
        AppFont.applyTo(saveButton);
        saveButton.setOnClickListener(v -> saveDatabase(false));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(wrap(), wrap());
        saveLp.leftMargin = dp(8);
        bottom.addView(saveButton, saveLp);
        root.addView(bottom);
        updateSaveState();
        return root;
    }

    // --------------------------------------------------------------- loading

    private void openDatabase() {
        final File source = new File(dbPath);
        final boolean reuse = workingFile != null && workingFile.isFile();
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                if (!reuse) workingFile = prepareWorkingCopy(source);
                H2Editor opened = new H2Editor(this, workingFile);
                opened.open();
                List<Table> loaded;
                try {
                    loaded = opened.loadTables();
                } catch (Exception e) {
                    opened.close();
                    throw e;
                }
                editor = opened;
                readOnly = opened.isReadOnly();
                AppExecutors.runOnUiIfAlive(this, () -> onDatabaseReady(loaded, reuse));
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.database_h2_title)
                            .setMessage(message)
                            .setPositiveButton(android.R.string.ok, (d, w) -> finish()));
                    applyDialogChrome(dialog);
                });
            }
        });
    }

    private File prepareWorkingCopy(File source) throws Exception {
        if (source == null || !source.isFile()) {
            throw new java.io.IOException("Database file not found: " + dbPath);
        }
        cleanupStaleCopies();
        File dir = new File(getCacheDir(), WORK_DIR);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new java.io.IOException("Could not create the editor workspace");
        }
        String name = source.getName().toLowerCase(java.util.Locale.ROOT);
        String suffix = name.endsWith(".mv.db") ? ".mv.db"
                : name.endsWith(".h2.db") ? ".h2.db" : ".mv.db";
        String base = source.getName();
        if (base.toLowerCase(java.util.Locale.ROOT).endsWith(suffix)) {
            base = base.substring(0, base.length() - suffix.length());
        }
        File copy = new File(dir, System.currentTimeMillis() + "-" + safe(base) + suffix);
        SqliteSave.copyFile(source, copy);
        originalFingerprint = DatabaseFingerprint.capture(source).encode();
        return copy;
    }

    private void cleanupStaleCopies() {
        File dir = new File(getCacheDir(), WORK_DIR);
        File[] children = dir.listFiles();
        if (children == null) return;
        long cutoff = System.currentTimeMillis() - 2L * 24L * 60L * 60L * 1000L;
        for (File child : children) {
            if (child.lastModified() < cutoff) DatabaseFiles.deleteTree(child);
        }
    }

    private void onDatabaseReady(List<Table> loaded, boolean restored) {
        tables = loaded;
        setBusy(false);
        if (tables.isEmpty()) {
            showEmpty(getString(R.string.sqlite_no_tables));
            return;
        }
        Table chosen = tables.get(0);
        if (restored) {
            // Fresh instance: page is null, so restore the saved table label
            // (and keep the saved page) instead of always landing on table one.
            for (Table candidate : tables) {
                if (candidate.label().equals(pendingTableLabel)) {
                    chosen = candidate;
                    break;
                }
            }
        } else {
            pageIndex = 0;
        }
        table = chosen;
        updateTableButton();
        loadPage();
    }

    // ------------------------------------------------------------------ page

    private void loadPage() {
        H2Editor active = editor;
        Table selected = table;
        if (active == null || selected == null) return;
        final long token = ++loadToken;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                Page loaded = active.loadPage(selected, filter, null, true, pageIndex);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (token != loadToken) return;
                    renderPage(loaded);
                    setBusy(false);
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (token != loadToken) return;
                    setBusy(false);
                    showError(message);
                });
            }
        });
    }

    private void renderPage(Page loaded) {
        page = loaded;
        readonlyView.setVisibility(table != null && !table.editable ? View.VISIBLE : View.GONE);
        String info = getString(R.string.database_rows_info, loaded.totalRows,
                loaded.pageIndex + 1, loaded.pageCount);
        if (!filter.isEmpty() && loaded.baseRows != loaded.totalRows) {
            info += " · " + getString(R.string.database_filter_info, loaded.totalRows, loaded.baseRows);
        }
        infoView.setText(info);
        pageView.setText(getString(R.string.sqlite_page_info,
                loaded.pageIndex + 1, loaded.pageCount));
        previousButton.setEnabled(loaded.pageIndex > 0);
        nextButton.setEnabled(loaded.pageIndex + 1 < loaded.pageCount);
        renderTable(loaded);
        if (pendingScrollRestore) {
            pendingScrollRestore = false;
            // Defer until the rebuilt table has been measured, otherwise the
            // scroll views clamp against the not-yet-measured content width.
            int restoreX = pendingScrollX;
            int restoreY = pendingScrollY;
            Runnable restoreScroll = new Runnable() {
                int attempts;
                @Override public void run() {
                    boolean measured = verticalScroll.getWidth() > 0
                            && dataScroll.getChildCount() > 0
                            && dataScroll.getChildAt(0).getWidth() > dataScroll.getWidth();
                    if (!measured && ++attempts < 60) {
                        verticalScroll.post(this);
                        return;
                    }
                    dataScroll.scrollTo(restoreX, 0);
                    verticalScroll.scrollTo(0, restoreY);
                }
            };
            verticalScroll.post(restoreScroll);
        }
    }

    private void renderTable(Page loaded) {
        headerTable.removeAllViews();
        dataTable.removeAllViews();
        if (loaded.columnNames.isEmpty()) {
            showEmpty(getString(R.string.sqlite_no_tables));
            return;
        }
        emptyView.setVisibility(View.GONE);
        int[] widths = columnWidths(loaded);
        TableRow header = new TableRow(this);
        for (int i = 0; i < loaded.columnNames.size(); i++) {
            TextView cell = new TextView(this);
            cell.setText(loaded.columnNames.get(i));
            cell.setTypeface(Typeface.DEFAULT_BOLD);
            AppFont.applyTo(cell);
            cell.setTextColor(color(android.R.attr.textColorPrimary, Color.WHITE));
            cell.setPadding(dp(12), dp(10), dp(12), dp(10));
            cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            header.addView(cell, new TableRow.LayoutParams(widths[i], wrap()));
        }
        headerTable.addView(header);
        if (loaded.rows.isEmpty()) {
            emptyView.setVisibility(View.VISIBLE);
            emptyView.setText(R.string.database_no_rows);
        }
        for (int r = 0; r < loaded.rows.size(); r++) {
            final int rowIndex = r;
            TableRow row = new TableRow(this);
            String[] values = loaded.rows.get(r);
            for (int c = 0; c < values.length; c++) {
                final int columnIndex = c;
                TextView cell = new TextView(this);
                String value = values[c];
                cell.setText(value == null ? "NULL" : value);
                if (value == null) cell.setAlpha(0.5f);
                cell.setTextColor(color(android.R.attr.textColorPrimary, Color.WHITE));
                cell.setTypeface(Typeface.MONOSPACE);
                cell.setMaxLines(3);
                cell.setPadding(dp(12), dp(10), dp(12), dp(10));
                cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                cell.setOnClickListener(v -> showRowForm(rowIndex, values));
                row.addView(cell, new TableRow.LayoutParams(widths[c], wrap()));
            }
            row.setOnLongClickListener(v -> {
                showRowMenu(rowIndex);
                return true;
            });
            row.setFocusable(true);
            StringBuilder description = new StringBuilder();
            for (int c = 0; c < row.getChildCount(); c++) {
                if (c > 0) description.append(", ");
                description.append(((TextView) row.getChildAt(c)).getText());
            }
            row.setContentDescription(description);
            dataTable.addView(row);
        }
    }

    private int[] columnWidths(Page loaded) {
        int[] widths = new int[loaded.columnNames.size()];
        for (int i = 0; i < widths.length; i++) {
            int longest = loaded.columnNames.get(i).length();
            for (String[] row : loaded.rows) {
                if (row[i] != null) longest = Math.max(longest, Math.min(row[i].length(), 46));
            }
            widths[i] = dp(Math.max(88, Math.min(236, 20 + longest * 7)));
        }
        return widths;
    }

    private void showEmpty(String message) {
        emptyView.setText(message);
        emptyView.setVisibility(View.VISIBLE);
        headerTable.removeAllViews();
        dataTable.removeAllViews();
    }

    // --------------------------------------------------------------- actions

    private void showTablePicker() {
        if (tables.isEmpty()) return;
        String[] labels = new String[tables.size()];
        for (int i = 0; i < tables.size(); i++) labels[i] = tables.get(i).label();
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_choose_table)
                .setItems(labels, (d, which) -> {
                    table = tables.get(which);
                    pageIndex = 0;
                    updateTableButton();
                    loadPage();
                }));
        applyDialogChrome(dialog);
    }

    private void updateTableButton() {
        if (tableButton == null) return;
        tableButton.setText(table == null ? getString(R.string.sqlite_choose_table) : table.label());
    }

    private void showRowForm(int rowIndex, @Nullable String[] existing) {
        if (table == null || busy) return;
        if (!table.editable) {
            feedback(R.string.database_table_read_only);
            return;
        }
        boolean insert = existing == null;
        Object[] key = insert ? null : page.keys.get(rowIndex);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout body = new LinearLayout(dialogContext);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        body.setPadding(pad, dp(8), pad, 0);
        View scroll = KeyboardUtil.boundedScroll(dialogContext, body);
        List<TextInputEditText> inputs = new ArrayList<>();
        List<Column> editableColumns = new ArrayList<>();
        for (Column column : table.columns) {
            boolean skip = !insert && column.primaryKey;
            TextInputLayout layout = MpFields.outlinedText(dialogContext,
                    column.name + " · " + column.type, null, true);
            if (!column.nullable || column.primaryKey) {
                layout.setHelperText(column.primaryKey ? getString(R.string.database_primary_key)
                        : getString(R.string.database_required));
            }
            TextInputEditText input = (TextInputEditText) layout.getEditText();
            input.setSingleLine(false);
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            if (!insert) {
                int index = page.columnNames.indexOf(column.name);
                if (index >= 0 && existing != null) input.setText(existing[index]);
                if (skip) input.setEnabled(false);
            } else if (column.defaultValue != null) {
                layout.setHelperText(getString(R.string.database_default, column.defaultValue));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(match(), wrap());
            lp.bottomMargin = dp(8);
            body.addView(layout, lp);
            inputs.add(input);
            editableColumns.add(column);
        }

        builder.setTitle(insert ? R.string.sqlite_add_row : R.string.database_edit_row)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    Map<String, Object> values = new LinkedHashMap<>();
                    for (int i = 0; i < editableColumns.size(); i++) {
                        Column column = editableColumns.get(i);
                        if (!insert && column.primaryKey) continue;
                        String text = text(inputs.get(i));
                        if (text.isEmpty() && column.nullable && !column.primaryKey) {
                            values.put(column.name, null);
                        } else if (!insert || !text.isEmpty()) {
                            values.put(column.name, typed(column, text));
                        }
                    }
                    dialog.dismiss();
                    if (insert) insertRow(values);
                    else updateRow(key, values);
                }));
        KeyboardUtil.resizeForIme(dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    private void insertRow(Map<String, Object> values) {
        H2Editor active = editor;
        if (active == null || table == null) return;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                active.insertRow(table, values);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    dirty = true;
                    updateSaveState();
                    setBusy(false);
                    loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    showError(message);
                });
            }
        });
    }

    private void updateRow(Object[] key, Map<String, Object> values) {
        H2Editor active = editor;
        if (active == null || table == null) return;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                active.updateRow(table, key, values);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    dirty = true;
                    updateSaveState();
                    setBusy(false);
                    loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    showError(message);
                });
            }
        });
    }

    private void showRowMenu(int rowIndex) {
        if (page == null || rowIndex < 0 || rowIndex >= page.keys.size()) return;
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.database_row_actions)
                .setItems(new String[]{getString(R.string.database_edit_row),
                        getString(R.string.database_delete_row)}, (d, which) -> {
                    if (which == 0) showRowForm(rowIndex, page.rows.get(rowIndex));
                    else deleteRow(rowIndex);
                }));
        applyDialogChrome(dialog);
    }

    private void deleteRow(int rowIndex) {
        H2Editor active = editor;
        if (active == null || table == null) return;
        Object[] key = page.keys.get(rowIndex);
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.database_delete_row_title)
                .setMessage(R.string.database_delete_row_message)
                .setPositiveButton(R.string.database_delete_row, (d, w) -> {
                    setBusy(true);
                    dbExecutor.execute(() -> {
                        try {
                            active.deleteRow(table, key);
                            AppExecutors.runOnUiIfAlive(this, () -> {
                                dirty = true;
                                updateSaveState();
                                setBusy(false);
                                loadPage();
                            });
                        } catch (Exception e) {
                            String message = Exceptions.briefMessage(e);
                            AppExecutors.runOnUiIfAlive(this, () -> {
                                setBusy(false);
                                showError(message);
                            });
                        }
                    });
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyDialogChrome(dialog);
    }

    private void showSqlDialog() {
        if (editor == null || busy) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        TextInputLayout layout = MpFields.outlinedText(dialogContext, null,
                "SELECT * FROM \"PUBLIC\".\"TABLE\"", true);
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        input.setMinLines(4);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setTypeface(Typeface.MONOSPACE);
        int pad = dp(20);
        FrameLayout wrapper = new FrameLayout(dialogContext);
        wrapper.setPadding(pad, dp(8), pad, 0);
        wrapper.addView(layout);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.sqlite_sql)
                .setView(wrapper)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.database_run, (d, w) ->
                        runSql(text(input))));
        applyDialogChrome(dialog);
    }

    private void runSql(String sql) {
        H2Editor active = editor;
        if (active == null) return;
        if (sql.trim().isEmpty()) {
            feedback(R.string.database_enter_sql);
            return;
        }
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                SqlResult result = active.executeSql(sql);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    if (result.changed) {
                        dirty = true;
                        updateSaveState();
                        reloadTables();
                    }
                    showSqlResult(result);
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    showError(message);
                });
            }
        });
    }

    private void showSqlResult(SqlResult result) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout body = new LinearLayout(dialogContext);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        body.setPadding(pad, dp(8), pad, 0);
        TextView summary = new TextView(dialogContext);
        summary.setText(result.message);
        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        summary.setAlpha(0.75f);
        AppFont.applyTo(summary);
        body.addView(summary);
        if (result.hasRows()) {
            HorizontalScrollView horizontal = new HorizontalScrollView(dialogContext);
            LinearLayout vertical = new LinearLayout(dialogContext);
            vertical.setOrientation(LinearLayout.VERTICAL);
            TableLayout grid = new TableLayout(dialogContext);
            TableRow header = new TableRow(dialogContext);
            for (String column : result.columns) {
                TextView cell = new TextView(dialogContext);
                cell.setText(column);
                cell.setTypeface(Typeface.DEFAULT_BOLD);
                AppFont.applyTo(cell);
                cell.setPadding(dp(10), dp(8), dp(10), dp(8));
                cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                header.addView(cell);
            }
            grid.addView(header);
            for (String[] row : result.rows) {
                TableRow tableRow = new TableRow(dialogContext);
                for (String value : row) {
                    TextView cell = new TextView(dialogContext);
                    cell.setText(value == null ? "NULL" : value);
                    cell.setTypeface(Typeface.MONOSPACE);
                    cell.setMaxLines(4);
                    cell.setPadding(dp(10), dp(8), dp(10), dp(8));
                    cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                    tableRow.addView(cell);
                }
                grid.addView(tableRow);
            }
            horizontal.addView(grid);
            vertical.addView(horizontal);
            ScrollView scroll = new ScrollView(dialogContext);
            scroll.addView(vertical);
            body.addView(scroll, new LinearLayout.LayoutParams(match(), dp(280)));
        }
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.database_query_result)
                .setView(body)
                .setPositiveButton(android.R.string.ok, null));
        applyDialogChrome(dialog);
    }

    private void reloadTables() {
        H2Editor active = editor;
        if (active == null) return;
        final String current = table == null ? null : table.label();
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                List<Table> loaded = active.loadTables();
                Table chosen = loaded.isEmpty() ? null : loaded.get(0);
                for (Table candidate : loaded) {
                    if (candidate.label().equals(current)) {
                        chosen = candidate;
                        break;
                    }
                }
                Table finalChosen = chosen;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    tables = loaded;
                    table = finalChosen;
                    setBusy(false);
                    updateTableButton();
                    if (table == null) showEmpty(getString(R.string.sqlite_no_tables));
                    else loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    showError(message);
                });
            }
        });
    }

    // ------------------------------------------------------------------ save

    private void saveDatabase(boolean finishAfter) {
        if (editor == null) {
            feedback(getString(R.string.sqlite_save_failed,
                    getString(R.string.database_h2_title)));
            return;
        }
        if (!dirty) {
            if (finishAfter) finish();
            return;
        }
        setBusy(true);
        final boolean backup = UiPrefs.genBackup(this);
        ProgressManager saving = new ProgressManager(this, true)
                .setOperation(R.string.database_saving)
                .setText(getString(R.string.database_saving))
                .setCancellable(true)
                .setHideable(false);
        saving.show();
        H2Editor active = editor;
        Future<?> future = dbExecutor.submit(() -> {
            String failure = null;
            DatabaseFiles.SaveResult result = null;
            boolean cancelled = false;
            try {
                saving.control().checkpoint();
                active.quickCheck();
                saving.control().checkpoint();
                active.checkpoint();
                saving.control().checkpoint();
                active.close();
                editor = null;
                result = DatabaseFiles.saveFile(this, workingFile, originalPath, backup,
                        originalFingerprint);
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || saving.isCancelling()) {
                    cancelled = true;
                } else {
                    failure = Exceptions.briefMessage(e);
                }
            } finally {
                try {
                    H2Editor reopened = new H2Editor(this, workingFile);
                    reopened.open();
                    editor = reopened;
                } catch (Exception e) {
                    if (!cancelled && failure == null) failure = Exceptions.briefMessage(e);
                }
            }
            if (!cancelled && failure == null) {
                try {
                    originalFingerprint = DatabaseFingerprint
                            .capture(new File(originalPath)).encode();
                } catch (Exception ignored) {
                    originalFingerprint = null;
                }
            }
            final boolean wasCancelled = cancelled;
            final String error = failure;
            final DatabaseFiles.SaveResult saved = result;
            saving.onFinished();
            saving.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                setBusy(false);
                if (wasCancelled) {
                    MpFeedback.show(this, getString(R.string.cancelled), null);
                    return;
                }
                if (error == null && saved != null) {
                    dirty = false;
                    updateSaveState();
                    AlertDialog savedDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.database_saved)
                            .setMessage(getString(R.string.database_saved_message,
                                    saved.bytes, saved.sha256))
                            .setPositiveButton(android.R.string.ok, (d, w) -> {
                                if (finishAfter) finish();
                            }));
                    applyDialogChrome(savedDialog);
                } else {
                    AlertDialog failedDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.database_save_failed_title)
                            .setMessage(error == null ? getString(R.string.sqlite_save_failed,
                                    getString(R.string.database_h2_title)) : error)
                            .setPositiveButton(android.R.string.ok, null));
                    applyDialogChrome(failedDialog);
                }
            });
        });
        saving.bindFuture(future);
    }

    private void attemptFinish() {
        if (busy) return;
        if (!dirty) {
            closeAndFinish();
            return;
        }
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_leave_title)
                .setMessage(R.string.sqlite_leave_message)
                .setPositiveButton(R.string.save, (d, w) -> saveDatabase(true))
                .setNegativeButton(R.string.sqlite_discard, (d, w) -> {
                    discardWorking();
                    finish();
                })
                .setNeutralButton(R.string.sqlite_keep_editing, null));
        applyDialogChrome(dialog);
    }

    private void closeAndFinish() {
        H2Editor active = editor;
        editor = null;
        if (active != null) {
            dbExecutor.execute(active::close);
        }
        finish();
    }

    private void discardWorking() {
        H2Editor active = editor;
        editor = null;
        dbExecutor.execute(() -> {
            if (active != null) active.close();
            if (workingFile != null) DatabaseFiles.deleteTree(workingFile);
        });
    }

    @Override
    protected void onDestroy() {
        // Explicit finish paths close via closeAndFinish/discardWorking, but
        // recreation (rotation, theme change) reaches onDestroy with the editor
        // still open; releasing its connection here lets the restored instance
        // reopen the same working copy.
        H2Editor active = editor;
        editor = null;
        if (active != null) active.close();
        dbExecutor.shutdown();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- helpers

    private void updateSaveState() {
        if (saveButton != null) saveButton.setEnabled(dirty && !busy && editor != null);
        if (toolbar != null) toolbar.setTitle(new File(dbPath).getName() + (dirty ? " •" : ""));
    }

    private void setBusy(boolean value) {
        busy = value;
        if (progress != null) progress.setVisibility(value ? View.VISIBLE : View.GONE);
        if (saveButton != null) saveButton.setEnabled(dirty && !value && editor != null);
        if (addButton != null) addButton.setEnabled(!value && editor != null && table != null
                && table.editable);
    }

    private void showError(String message) {
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.database_h2_title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null));
        applyDialogChrome(dialog);
    }

    private void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private Object typed(Column column, String value) {
        String type = column.type.toUpperCase(java.util.Locale.ROOT);
        try {
            if (type.contains("INT")) return Long.parseLong(value.trim());
            if (type.contains("DECIMAL") || type.contains("NUMERIC")) {
                return new java.math.BigDecimal(value.trim());
            }
            if (type.contains("DOUBLE") || type.contains("REAL") || type.contains("FLOAT")) {
                return Double.parseDouble(value.trim());
            }
            if (type.contains("BOOL")) return Boolean.parseBoolean(value.trim());
            if (type.contains("TIMESTAMP")) return java.sql.Timestamp.valueOf(value.trim());
            if (type.equals("DATE")) return java.sql.Date.valueOf(value.trim());
            if (type.equals("TIME")) return java.sql.Time.valueOf(value.trim());
        } catch (Exception ignored) {
            // Send the raw text; H2 reports the conversion error verbatim.
        }
        return value;
    }

    private static String text(EditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }

    private String folder() {
        File parent = new File(dbPath).getParentFile();
        return parent == null ? "" : parent.getName();
    }

    private static String safe(String name) {
        String out = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        return out.isEmpty() ? "database" : out;
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private int color(int attr, int fallback) {
        return com.google.android.material.color.MaterialColors.getColor(this, attr, fallback);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int match() {
        return ViewGroup.LayoutParams.MATCH_PARENT;
    }

    private int wrap() {
        return ViewGroup.LayoutParams.WRAP_CONTENT;
    }
}
