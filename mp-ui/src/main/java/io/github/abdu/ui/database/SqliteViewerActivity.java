package io.github.abdu.ui.database;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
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
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferControl;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.feature.database.CsvCodec;
import io.github.abdu.feature.sqlite.SqliteEditor.Cell;
import io.github.abdu.feature.sqlite.SqliteEditor.Page;
import io.github.abdu.feature.sqlite.SqliteEditor.RowKey;
import io.github.abdu.feature.sqlite.SqliteEditor.TableInfo;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.feature.sqlite.SqliteSave;
import io.github.abdu.feature.sqlite.SqliteEditor;
import io.github.abdu.feature.sqlite.SqlCipherLibraries;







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

    static final String STATE_WORKING = "sqlite:working";
    static final String STATE_DIRTY = "sqlite:dirty";
    static final String STATE_TABLE = "sqlite:table";
    static final String STATE_PAGE = "sqlite:page";
    static final String STATE_FILTER = "sqlite:filter";
    static final String STATE_SORT_COLUMN = "sqlite:sort_column";
    static final String STATE_SORT_ASC = "sqlite:sort_asc";
    static final String STATE_TAB = "sqlite:tab";
    static final String STATE_HSCROLL = "sqlite:hscroll";
    static final String STATE_VSCROLL = "sqlite:vscroll";
    static final String STATE_FINGERPRINT = "sqlite:fingerprint";
    static final String WORK_DIR = "sqlite_editor";
    static final long STALE_COPY_MS = 2L * 24L * 60L * 60L * 1000L;

    String dbPath;
    String originalPath;
    File workingFile;
    String originalFingerprint;
    char delimiter = ',';
    int pendingExport = EXPORT_CSV;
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
    Runnable pendingSearch;

    ActivityResultLauncher<Intent> consoleLauncher;
    ActivityResultLauncher<Intent> schemaLauncher;
    ActivityResultLauncher<String> exportLauncher;
    ActivityResultLauncher<String[]> importLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        consoleLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), this::onConsoleResult);
        schemaLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), this::onSchemaResult);
        exportLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("*/*"), this::onExportUri);
        importLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(), this::onImportUri);
        SqliteViewerLifecycleOps.onCreate(this, savedInstanceState);
    }

    private void restoreState(@Nullable Bundle state) { SqliteViewerStateOps.restoreState(this, state); }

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

    private View buildUi() { return SqliteViewerUiBuilder.buildUi(this); }

    private static void applyFontToTabTexts(ViewGroup parent) { SqliteViewerUiBuilder.applyFontToTabTexts(parent); }

    AlertDialog showDialog(MaterialAlertDialogBuilder builder) { return SqliteViewerDialogOps.showDialog(this, builder); }

    void applyDialogChrome(AlertDialog dialog) { SqliteViewerDialogOps.applyDialogChrome(this, dialog); }

    /** Data / Structure / Info switch; only one page is attached at a time. */
    void showTab(int index) {
        SqliteViewerTabOps.showTab(this, index);
    }

    private ScrollView buildStructurePage() { return SqliteViewerUiBuilder.buildStructurePage(this); }

    private ScrollView buildInfoPage() { return SqliteViewerInfoTab.buildInfoPage(this); }

    // ------------------------------------------------------ structure and info

    void renderStructure() { SqliteViewerStructureOps.renderStructure(this); }

    private void renderInfo() { SqliteViewerInfoTab.renderInfo(this); }

    long infoToken;
    int tableCount;

    private void addInfoRow(String label, String value, int textColor, int muted) { SqliteViewerInfoOps.addInfoRow(this, label, value, textColor, muted); }

    TextView emptyNote(int text) { return SqliteViewerStructureOps.emptyNote(this, text); }




    void copySql(String sql) { SqliteViewerStructureOps.copySql(this, sql); }

    private static String shortFingerprint(String encoded) { return SqliteViewerInfoOps.shortFingerprint(encoded); }

    private void wireScrollSync() { SqliteViewerUiBuilder.wireScrollSync(this); }

    // --------------------------------------------------------------- loading

    private void openDatabase() { SqliteViewerOpenFlow.openDatabase(this); }

    /** Asks for the SQLCipher key; the working copy stays encrypted on disk. */
    private void promptPassphrase(@Nullable String error) {
        SqliteViewerPassphraseOps.promptPassphrase(this, error);
    }

    private void showOpenFailure(String message) { SqliteViewerPassphraseOps.showOpenFailure(this, message); }

    private void showDependencyFailure(SqlCipherLibraries.UnavailableException failure) { SqliteViewerPassphraseOps.showDependencyFailure(this, failure); }

    private static Throwable causeOf(Throwable throwable) { return SqliteViewerPassphraseOps.causeOf(throwable); }

    // --------------------------------------------------- dependency provisioning

    final Object dependencyProgressLock = new Object();
    volatile ProgressManager dependencyProgressPm;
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

    private ProgressManager ensureDependencyProgress(TransferControl cipherControl) { return SqliteViewerCipherProgressOps.ensureDependencyProgress(this, cipherControl); }

    void hideDependencyProgress() { SqliteViewerCipherProgressOps.hideDependencyProgress(this); }

    private File prepareWorkingCopy(File source) throws IOException { return SqliteViewerWorkingCopy.prepareWorkingCopy(this, source); }




    private void onDatabaseReady(List<TableInfo> loaded, boolean ro, boolean restored) { SqliteViewerPageOps.onDatabaseReady(this, loaded, ro, restored); }

    private void onDatabaseReady(List<TableInfo> loaded, boolean ro, boolean restored,
                                 @Nullable String preferredTable) {
        SqliteViewerPageOps.onDatabaseReady(this, loaded, ro, restored, preferredTable);
    }

    void loadPage() { SqliteViewerPageOps.loadPage(this); }

    // -------------------------------------------------------------- rendering

    private void renderPage(Page loaded) { SqliteViewerGrid.renderPage(this, loaded); }

    private int[] columnWidths(List<String> names, List<Cell[]> rows) { return SqliteViewerGrid.columnWidths(this, names, rows); }

    private void renderHeader(List<String> names) { SqliteViewerGrid.renderHeader(this, names); }

    private android.graphics.drawable.Drawable headerBackground(int baseColor) { return SqliteViewerGrid.headerBackground(this, baseColor); }

    private void addIndexHeader(TableRow row, int textColor) { SqliteViewerGrid.addIndexHeader(this, row, textColor); }

    private void renderRows(Page loaded) { SqliteViewerGrid.renderRows(this, loaded); }

    private android.graphics.drawable.Drawable cellBackground(int baseColor) { return SqliteViewerGrid.cellBackground(this, baseColor); }

    private void toggleSort(String columnName) { SqliteViewerGrid.toggleSort(this, columnName); }

    @Nullable
    private static String pickInitialTable(SqliteEditor opened, List<TableInfo> loaded) {
        return SqliteViewerPageOps.pickInitialTable(opened, loaded);
    }

    private TableInfo defaultTable() { return SqliteViewerPageOps.defaultTable(this); }

    private void updateTableButton() { SqliteViewerPageOps.updateTableButton(this); }

    // ---------------------------------------------------------------- actions

    private void showTablePicker() { SqliteViewerCellOps.showTablePicker(this); }

    private void selectTable(TableInfo selected) { SqliteViewerCellOps.selectTable(this, selected); }

    private void showCellEditor(RowKeyRef reference, SqliteEditor.Column column, Cell cell) { SqliteViewerCellOps.showCellEditor(this, reference, column, cell); }

    private void applyCell(RowKeyRef reference, SqliteEditor.Column column, @Nullable Object value) { SqliteViewerCellOps.applyCell(this, reference, column, value); }

    // ------------------------------------------------------------ blob editor

    /** Bytes the hex editor accepts in one dialog; keeps DEX/heap pressure bounded. */
    static final int MAX_BLOB_EDIT = 256 * 1024;
    private static final int EXPORT_CSV = 0;
    private static final int EXPORT_JSON = 1;
    private static final int EXPORT_SQL = 2;

    private void openBlobEditor(RowKeyRef reference, SqliteEditor.Column column) { SqliteViewerCellOps.openBlobEditor(this, reference, column); }

    void showBlobDialog(RowKeyRef reference, SqliteEditor.Column column,
                                @Nullable byte[] bytes) {
        SqliteViewerBlobOps.showBlobDialog(this, reference, column, bytes);
    }

    // ------------------------------------------------------------------ tools

    private void showTools() { SqliteViewerTools.showTools(this); }

    private void runIntegrityCheck() { SqliteViewerTools.runIntegrityCheck(this); }

    private void startExport(int format) { SqliteViewerTools.startExport(this, format); }

    /** Page density picker on the pager footer, mirroring MT's page selector. */
    private void choosePageSize() {
        SqliteViewerTools.choosePageSize(this);
    }

    private void chooseDelimiter(Runnable next) { SqliteViewerTools.chooseDelimiter(this, next); }

    private void onExportUri(@Nullable android.net.Uri uri) { SqliteViewerTools.onExportUri(this, uri); }

    void startImport() { SqliteViewerTools.startImport(this); }

    void onImportUri(@Nullable android.net.Uri uri) { SqliteViewerTools.onImportUri(this, uri); }

    void showRestorePoints() { SqliteViewerTools.showRestorePoints(this); }

    private void confirmRestore(File backup) { SqliteViewerTools.confirmRestore(this, backup); }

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

    private Object convertImportValue(SqliteEditor.Column column, String cell) { return SqliteViewerImportOps.convertImportValue(this, column, cell); }

    void showRowMenu(RowKeyRef reference) { SqliteViewerRowOps.showRowMenu(this, reference); }

    private void duplicateRow(RowKeyRef reference) { SqliteViewerRowWriteOps.duplicateRow(this, reference); }

    private void confirmDeleteRow(RowKeyRef reference) { SqliteViewerRowOps.confirmDeleteRow(this, reference); }

    private void deleteRow(RowKeyRef reference) { SqliteViewerRowWriteOps.deleteRow(this, reference); }

    // --------------------------------------------------------------- row form

    void showRowForm(@Nullable RowKey key, @Nullable Cell[] existing,
                             @Nullable List<String> names) {
        SqliteViewerRowFormOps.showRowForm(this, key, existing, names);
    }

    void insertRow(Map<String, Object> values) { SqliteViewerRowOps.insertRow(this, values); }

    void updateRow(RowKey key, Map<String, Object> values) { SqliteViewerRowOps.updateRow(this, key, values); }

    // ----------------------------------------------------------------- schema

    void showSchema() { SqliteViewerLaunch.showSchema(this); }

    void onSchemaResult(ActivityResult result) { SqliteViewerResultOps.onSchemaResult(this, result); }
    // Kept: onCreate registers this::onSchemaResult as a launcher callback.

    private void openNamedTable(String name) { SqliteViewerLaunch.openNamedTable(this, name); }

    // ------------------------------------------------------------ SQL console

    void openConsole() { SqliteViewerLaunch.openConsole(this); }

    void onConsoleResult(ActivityResult result) { SqliteViewerResultOps.onConsoleResult(this, result); }
    // Kept: onCreate registers this::onConsoleResult as a launcher callback.

    private void reloadTables() { SqliteViewerLaunch.reloadTables(this); }

    // ------------------------------------------------------------------- save

    void saveDatabase(boolean finishAfter) { SqliteViewerSaveOps.saveDatabase(this, finishAfter); }

    void attemptFinish() { SqliteViewerSaveOps.attemptFinish(this); }

    void updateSaveState() { SqliteViewerBusyOps.updateSaveState(this); }

    void setBusy(boolean value) { SqliteViewerBusyOps.setBusy(this, value); }

    // ---------------------------------------------------------------- helpers

    void scheduleSearch(String value) { SqliteViewerSearchOps.scheduleSearch(this, value); }

    Field field(Context context, String hint, String value, boolean multiline) { return SqliteViewerRowFormOps.field(this, context, hint, value, multiline); }

    private String rowAsJson(List<String> names, Cell[] cells) { return SqliteViewerRowOps.rowAsJson(this, names, cells); }

    private String rowAsInsert(List<String> names, Cell[] cells) { return SqliteViewerRowOps.rowAsInsert(this, names, cells); }

    void copyToClipboard(String text, String message) { SqliteViewerClipboardOps.copyToClipboard(this, text, message); }

    String safeName() { return SqliteViewerUiBuilder.safeName(this); }

    String parentPath() { return SqliteViewerUiBuilder.parentPath(this); }

    static String safeFileName(String name) { return SqliteViewerPathOps.safeFileName(name); }

    int color(int attr, int fallback) { return SqliteViewerStyleOps.color(this, attr, fallback); }

    int dp(int value) { return SqliteViewerStyleOps.dp(this, value); }

    void feedback(CharSequence message) { SqliteViewerFeedbackOps.feedback(this, message); }

    void feedback(@androidx.annotation.StringRes int resId) { SqliteViewerFeedbackOps.feedback(this, resId); }

    int match() { return SqliteViewerStyleOps.match(this); }

    int wrap() { return SqliteViewerStyleOps.wrap(this); }

    LinearLayout.LayoutParams matchWrap() { return SqliteViewerStyleOps.matchWrap(this); }

    LinearLayout.LayoutParams wrapWrap() { return SqliteViewerStyleOps.wrapWrap(this); }

    FrameLayout.LayoutParams matchMatch() { return SqliteViewerStyleOps.matchMatch(this); }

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
