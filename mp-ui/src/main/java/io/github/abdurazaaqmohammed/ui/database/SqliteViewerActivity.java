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
    static final String WORK_DIR = "sqlite_editor";
    static final long STALE_COPY_MS = 2L * 24L * 60L * 60L * 1000L;

    String dbPath;
    String originalPath;
    File workingFile;
    String originalFingerprint;
    char delimiter = ',';
    int pendingExport = SqliteViewerCellOps.EXPORT_CSV;
    volatile SqliteEditor editor;
    String passphrase;
    boolean hintedEncrypted;
    List<TableInfo> tables = new ArrayList<>();
    TableInfo table;
    Page page;
    int pageIndex;
    int pageSize = SqliteEditor.PAGE_SIZE;
    int activeTab;
    TabLayout tabLayout;
    LinearLayout dataPage;
    ScrollView structurePage;
    ScrollView infoPage;
    LinearLayout structureBody;
    LinearLayout infoBody;
    String filter = "";
    String sortColumn;
    boolean sortAsc = true;
    boolean dirty;
    boolean busy;
    boolean readOnly;
    long loadToken;
    String restoreTableName;
    int restoreTab = -1;
    boolean pendingScrollRestore;
    int pendingScrollX;
    int pendingScrollY;
    int restorePage;
    String restoreFilter = "";
    String restoreSortColumn;
    boolean restoreSortAsc = true;
    MaterialToolbar toolbar;
    MaterialButton tableButton;
    MaterialButton schemaButton;
    MaterialButton consoleButton;
    MaterialButton toolsButton;
    MaterialButton addButton;
    MaterialButton saveButton;
    MaterialButton previousButton;
    MaterialButton nextButton;
    TextInputLayout searchLayout;
    TextInputEditText searchInput;
    TextView infoView;
    TextView readonlyView;
    TextView pageView;
    TextView emptyView;
    ProgressBar progress;
    HorizontalScrollView headerScroll;
    HorizontalScrollView dataScroll;
    ScrollView dataVertical;
    TableLayout headerTable;
    TableLayout dataTable;
    boolean syncingScroll;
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

        setContentView(SqliteViewerUiBuilder.buildUi(this));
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
        SqliteViewerOpenFlow.openDatabase(this);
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

    AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        return DialogUtil.showStyled(builder);
    }

    void showTab(int index) {
        if (dataPage == null) return;
        activeTab = index;
        dataPage.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        structurePage.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        infoPage.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        if (index == 1) renderStructure();
        else if (index == 2) SqliteViewerInfoTab.renderInfo(this);
    }


    // ------------------------------------------------------ structure and info

    void renderStructure() {
        SqliteViewerDialogHelper.renderStructure(this);
    }

    long infoToken;
    int tableCount;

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

    private final Object dependencyProgressLock = new Object();
    private volatile ProgressManager dependencyProgressPm;
    volatile TransferControl activeCipherControl;

    /**
     * Progress sink for the SQLCipher download. Callbacks arrive on the
     * database worker thread; {@link ProgressManager} renders on the main one.
     */
    SqlCipherLibraries.Progress dependencyProgress(TransferControl cipherControl) {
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

    void hideDependencyProgress() {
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

    void attemptFinish() {
        DbViewerShared.attemptFinish(this, busy, dirty, this::finish,
                () -> SqliteViewerSaveFlow.saveDatabase(this, true), this::finish);
    }

    void updateSaveState() {
        if (saveButton != null) {
            saveButton.setEnabled(dirty && !busy && editor != null);
        }
        if (toolbar != null) {
            toolbar.setTitle(SqliteViewerUiBuilder.safeName(this) + (dirty ? " •" : ""));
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
        if (toolbar != null) toolbar.setTitle(SqliteViewerUiBuilder.safeName(this) + (dirty ? " •" : ""));
    }

    // ---------------------------------------------------------------- helpers

    void scheduleSearch(String value) {
        if (pendingSearch != null) AppExecutors.mainHandler().removeCallbacks(pendingSearch);
        String next = value == null ? "" : value.trim();
        if (next.equals(filter)) return;
        pendingSearch = () -> {
            if (next.equals(filter)) return;
            filter = next;
            pageIndex = 0;
            SqliteViewerPageOps.loadPage(this);
        };
        AppExecutors.mainHandler().postDelayed(pendingSearch, 320);
    }

    void copyToClipboard(String text, String message) {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null) return;
        manager.setPrimaryClip(ClipData.newPlainText("SQLite", text));
        feedback( message);
    }

    static String safeFileName(String name) {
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
    FrameLayout.LayoutParams matchMatch() {
        return new FrameLayout.LayoutParams(match(), match());
    }
    LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(wrap(), wrap());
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
