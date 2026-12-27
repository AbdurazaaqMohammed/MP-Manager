package io.github.abdurazaaqmohammed.ui.database;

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
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFiles;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFingerprint;
import io.github.abdurazaaqmohammed.feature.database.DatabaseRuntimeLibs;
import io.github.abdurazaaqmohammed.feature.database.realm.RealmEditor.ClassInfo;
import io.github.abdurazaaqmohammed.feature.database.realm.RealmEditor.Field;
import io.github.abdurazaaqmohammed.feature.database.realm.RealmEditor.Page;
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
import io.realm.DynamicRealmObject;
import io.realm.RealmFieldType;
import io.github.abdurazaaqmohammed.feature.database.realm.RealmEditor;

/** Class browser and object editor for Realm files, driven by the file schema. */
public class RealmViewerActivity extends BaseActivity {

    public static final String EXTRA_DB_PATH = "extra_db_path";
    public static final String EXTRA_ORIGINAL_PATH = "extra_original_path";
    public static final String EXTRA_HEX_KEY = "extra_hex_key";

    private static final String STATE_WORKING = "realm:working";
    private static final String STATE_FINGERPRINT = "realm:fingerprint";
    private static final String STATE_DIRTY = "realm:dirty";
    private static final String STATE_CLASS = "realm:class";
    private static final String STATE_PAGE = "realm:page";
    private static final String STATE_HSCROLL = "realm:hscroll";
    private static final String STATE_VSCROLL = "realm:vscroll";
    private static final String WORK_DIR = "realm_editor";

    // shortcut: DynamicRealm is thread-confined to its opening thread, so all
    // db work for one editor must run on this single dedicated thread; revisit
    // only if the Realm editor is replaced with a thread-safe engine.
    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor();

    private String dbPath;
    private String originalPath;
    private File workingFile;
    private String originalFingerprint;
    private volatile RealmEditor editor;
    private List<ClassInfo> classes = new ArrayList<>();
    private String className;
    private Page page;
    private int pageIndex;
    private boolean dirty;
    private boolean busy;
    private boolean readOnly;
    private long loadToken;

    private MaterialToolbar toolbar;
    private MaterialButton classButton;
    private MaterialButton saveButton;
    private MaterialButton addButton;
    private MaterialButton previousButton;
    private MaterialButton nextButton;
    private TextView infoView;
    private TextView emptyView;
    private TextView pageView;
    private ProgressBar progress;
    private HorizontalScrollView headerScroll;
    private HorizontalScrollView dataScroll;
    private ScrollView verticalScroll;
    private boolean pendingScrollRestore;
    private int pendingScrollX;
    private int pendingScrollY;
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
            pageIndex = state.getInt(STATE_PAGE, 0);
            className = state.getString(STATE_CLASS);
            originalFingerprint = state.getString(STATE_FINGERPRINT);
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
        out.putInt(STATE_HSCROLL, dataScroll == null ? 0 : dataScroll.getScrollX());
        out.putInt(STATE_VSCROLL, verticalScroll == null ? 0 : verticalScroll.getScrollY());
        if (className != null) out.putString(STATE_CLASS, className);
    }

    private View buildUi() {
        int surface = color(com.google.android.material.R.attr.colorSurface, 0xFF1E1E1E);
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int outline = color(com.google.android.material.R.attr.colorOutline, 0x33FFFFFF);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(new File(dbPath).getName());
        toolbar.setSubtitle(getString(R.string.database_realm_subtitle, folder()));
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
        classButton = UiButtons.create(this, getString(R.string.sqlite_choose_table),
                R.drawable.ic_database_24px, UiButtons.Variant.TONAL);
        AppFont.applyTo(classButton);
        classButton.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        classButton.setOnClickListener(v -> showClassPicker());
        pickerRow.addView(classButton, new LinearLayout.LayoutParams(0, wrap(), 1f));

        MaterialButton schemaButton = UiButtons.createIcon(this, R.drawable.code_24px,
                R.string.database_schema_action);
        schemaButton.setOnClickListener(v -> showSchema());
        LinearLayout.LayoutParams schemaLp = new LinearLayout.LayoutParams(wrap(), wrap());
        schemaLp.leftMargin = dp(8);
        pickerRow.addView(schemaButton, schemaLp);
        controls.addView(pickerRow, wrap());
        root.addView(controls, wrap());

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
        addButton.setOnClickListener(v -> showRowForm(-1));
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
                // Downloads + loads librealm-jni.so on first use (not packaged),
                // then Realm.init marks it loaded so ReLinker stays out of the way.
                DatabaseRuntimeLibs.ensureRealmLoaded(this);
                io.realm.Realm.init(this);
                RealmEditor opened = new RealmEditor(workingFile);
                opened.open();
                List<ClassInfo> loaded;
                try {
                    loaded = opened.loadClasses();
                } catch (Exception e) {
                    opened.close();
                    throw e;
                }
                editor = opened;
                AppExecutors.runOnUiIfAlive(this, () -> onDatabaseReady(loaded, reuse));
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.database_realm_title)
                            .setMessage(message)
                            .setPositiveButton(android.R.string.ok, (d, w) -> finish()));
                    applyDialogChrome(dialog);
                });
            }
        });
    }

    private File prepareWorkingCopy(File source) throws Exception {
        if (source == null || !source.isFile()) {
            throw new java.io.IOException("Realm file not found: " + dbPath);
        }
        cleanupStaleCopies();
        File dir = new File(getCacheDir(), WORK_DIR + "/" + System.currentTimeMillis()
                + "-" + safe(stripRealm(source.getName())));
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new java.io.IOException("Could not create the editor workspace");
        }
        File copy = new File(dir, source.getName());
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

    private static String stripRealm(String name) {
        return name.toLowerCase(java.util.Locale.ROOT).endsWith(".realm") ? name.substring(0, name.length() - 6) : name;
    }

    private void onDatabaseReady(List<ClassInfo> loaded, boolean restored) {
        classes = loaded;
        setBusy(false);
        if (classes.isEmpty()) {
            showEmpty(getString(R.string.database_schema_empty));
            return;
        }
        ClassInfo chosen = classes.get(0);
        if (restored && className != null) {
            for (ClassInfo info : classes) {
                if (info.name.equals(className)) {
                    chosen = info;
                    break;
                }
            }
        }
        className = chosen.name;
        pageIndex = restored ? pageIndex : 0;
        updateClassButton();
        loadPage();
    }

    private void loadPage() {
        RealmEditor active = editor;
        String selected = className;
        if (active == null || selected == null) return;
        final long token = ++loadToken;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                Page loaded = active.loadPage(selected, pageIndex);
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
        readOnly = false;
        infoView.setText(getString(R.string.database_objects_info, loaded.totalRows,
                loaded.pageIndex + 1, loaded.pageCount));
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
        if (loaded.fieldNames.isEmpty()) {
            showEmpty(getString(R.string.sqlite_no_tables));
            return;
        }
        emptyView.setVisibility(View.GONE);
        int[] widths = columnWidths(loaded);
        TableRow header = new TableRow(this);
        for (int i = 0; i < loaded.fieldNames.size(); i++) {
            TextView cell = new TextView(this);
            cell.setText(loaded.fieldNames.get(i));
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
                TextView cell = new TextView(this);
                String value = values[c];
                cell.setText(value == null ? getString(R.string.database_null_value) : value);
                if (value == null) cell.setAlpha(0.5f);
                cell.setTextColor(color(android.R.attr.textColorPrimary, Color.WHITE));
                cell.setTypeface(Typeface.MONOSPACE);
                cell.setMaxLines(3);
                cell.setPadding(dp(12), dp(10), dp(12), dp(10));
                cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                cell.setOnClickListener(v -> showRowForm(rowIndex));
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
        int[] widths = new int[loaded.fieldNames.size()];
        for (int i = 0; i < widths.length; i++) {
            int longest = loaded.fieldNames.get(i).length();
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

    private void showClassPicker() {
        if (classes.isEmpty()) return;
        String[] labels = new String[classes.size()];
        for (int i = 0; i < classes.size(); i++) labels[i] = classes.get(i).name;
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_choose_table)
                .setItems(labels, (d, which) -> {
                    className = classes.get(which).name;
                    pageIndex = 0;
                    updateClassButton();
                    loadPage();
                }));
        applyDialogChrome(dialog);
    }

    private void updateClassButton() {
        if (classButton == null) return;
        classButton.setText(className == null ? getString(R.string.sqlite_choose_table) : className);
    }

    private void showRowForm(int rowIndex) {
        if (busy || className == null) return;
        ClassInfo info = currentClass();
        if (info == null) return;
        boolean insert = rowIndex < 0;
        DynamicRealmObject object = insert ? null : page.objects.get(rowIndex);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout body = new LinearLayout(dialogContext);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        body.setPadding(pad, dp(8), pad, 0);
        View scroll = KeyboardUtil.boundedScroll(dialogContext, body);
        List<TextInputEditText> inputs = new ArrayList<>();
        List<MaterialCheckBox> nullBoxes = new ArrayList<>();
        List<Field> editable = new ArrayList<>();
        for (Field field : info.fields) {
            boolean unsupported = field.type == RealmFieldType.OBJECT
                    || field.type == RealmFieldType.LINKING_OBJECTS
                    || field.type == RealmFieldType.LIST
                    || field.type.name().endsWith("_LIST")
                    || field.type.name().endsWith("_SET")
                    || field.type.name().contains("_MAP");
            TextInputLayout layout = MpFields.outlinedText(dialogContext,
                    field.name + " · " + field.type.name(), null, false);
            if (field.primaryKey) layout.setHelperText(getString(R.string.database_primary_key));
            else if (unsupported) layout.setHelperText(getString(R.string.database_table_read_only));
            TextInputEditText input = (TextInputEditText) layout.getEditText();
            input.setSingleLine(false);
            input.setEnabled(!unsupported && !(field.primaryKey && !insert));
            // Seed from the already-materialized row strings: page.objects are
            // live Realm objects confined to the loader thread, so touching
            // them here (main thread) throws — display() ran on that thread
            // when the page was loaded (§8.176).
            int fieldIndex = page.fieldNames.indexOf(field.name);
            String[] rowValues = insert || object == null ? null : page.rows.get(rowIndex);
            if (!insert && object != null && fieldIndex >= 0
                    && fieldIndex < rowValues.length && rowValues[fieldIndex] != null) {
                input.setText(rowValues[fieldIndex]);
            }
            body.addView(layout, layoutParams(dp(8)));
            inputs.add(input);
            editable.add(field);

            boolean nullChecked = !insert && object != null && !unsupported
                    && fieldIndex >= 0 && fieldIndex < rowValues.length
                    && rowValues[fieldIndex] == null;
            MaterialCheckBox nullBox = MpFields.checkBox(dialogContext,
                    getString(R.string.database_null_value), nullChecked, null);
            nullBox.setVisibility(field.required || field.primaryKey || unsupported
                    ? View.GONE : View.VISIBLE);
            body.addView(nullBox, new LinearLayout.LayoutParams(match(), wrap()));
            nullBoxes.add(nullBox);
        }

        builder.setTitle(insert ? R.string.sqlite_add_row : R.string.database_edit_row)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    try {
                        Map<String, Object> values = collectValues(info, editable, inputs, nullBoxes, insert);
                        dialog.dismiss();
                        if (insert) insertRow(values);
                        else updateRow(object, values);
                    } catch (IllegalArgumentException e) {
                        showError(e.getMessage());
                    }
                }));
        KeyboardUtil.resizeForIme(dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    private Map<String, Object> collectValues(ClassInfo info, List<Field> fields,
                                              List<TextInputEditText> inputs,
                                              List<MaterialCheckBox> nullBoxes, boolean insert) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (int i = 0; i < fields.size(); i++) {
            Field field = fields.get(i);
            boolean unsupported = field.type == RealmFieldType.OBJECT
                    || field.type == RealmFieldType.LINKING_OBJECTS
                    || field.type == RealmFieldType.LIST
                    || field.type.name().endsWith("_LIST")
                    || field.type.name().endsWith("_SET")
                    || field.type.name().contains("_MAP");
            if (unsupported || (field.primaryKey && !insert)) continue;
            String text = text(inputs.get(i));
            boolean isNull = nullBoxes.get(i).isChecked();
            if (isNull) {
                if (field.required) {
                    throw new IllegalArgumentException(
                            getString(R.string.database_required_value, field.name));
                }
                values.put(field.name, null);
                continue;
            }
            if (text.isEmpty()) {
                if (insert && field.required && field.type != RealmFieldType.STRING) {
                    throw new IllegalArgumentException(
                            getString(R.string.database_required_value, field.name));
                }
                if (!insert && !field.required) {
                    values.put(field.name, null);
                } else if (field.type == RealmFieldType.STRING) {
                    values.put(field.name, "");
                }
                continue;
            }
            values.put(field.name, parse(field, text));
        }
        return values;
    }

    private Object parse(Field field, String text) {
        try {
            switch (field.type) {
                case INTEGER:
                    return Long.parseLong(text.trim());
                case BOOLEAN:
                    return Boolean.parseBoolean(text.trim());
                case STRING:
                    return text;
                case FLOAT:
                    return Float.parseFloat(text.trim());
                case DOUBLE:
                    return Double.parseDouble(text.trim());
                case DECIMAL128:
                    return new org.bson.types.Decimal128(new BigDecimal(text.trim()));
                case DATE:
                    return new Date(Long.parseLong(text.trim()));
                case OBJECT_ID:
                    return new org.bson.types.ObjectId(text.trim());
                case UUID:
                    return UUID.fromString(text.trim());
                default:
                    return text;
            }
        } catch (Exception e) {
            throw new IllegalArgumentException(
                    getString(R.string.database_invalid_value, text, field.type.name()));
        }
    }

    private void insertRow(Map<String, Object> values) {
        RealmEditor active = editor;
        String selected = className;
        if (active == null || selected == null) return;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                active.insertRow(selected, values);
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

    private void updateRow(DynamicRealmObject object, Map<String, Object> values) {
        RealmEditor active = editor;
        if (active == null) return;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                active.updateRow(object, values);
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
        if (page == null || rowIndex < 0 || rowIndex >= page.objects.size()) return;
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.database_row_actions)
                .setItems(new String[]{getString(R.string.database_edit_row),
                        getString(R.string.database_delete_row)}, (d, which) -> {
                    if (which == 0) showRowForm(rowIndex);
                    else deleteRow(rowIndex);
                }));
        applyDialogChrome(dialog);
    }

    private void deleteRow(int rowIndex) {
        RealmEditor active = editor;
        if (active == null) return;
        DynamicRealmObject object = page.objects.get(rowIndex);
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.database_delete_row_title)
                .setMessage(R.string.database_delete_row_message)
                .setPositiveButton(R.string.database_delete_row, (d, w) -> {
                    setBusy(true);
                    dbExecutor.execute(() -> {
                        try {
                            active.deleteRow(object);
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

    // ---------------------------------------------------------------- schema

    private void showSchema() {
        RealmEditor active = editor;
        if (active == null || busy) return;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                List<ClassInfo> loaded = active.loadClasses();
                long version = active.version();
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    openSchemaSheet(loaded, version);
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

    private void openSchemaSheet(List<ClassInfo> loaded, long version) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout body = new LinearLayout(dialogContext);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        body.setPadding(pad, dp(8), pad, 0);
        TextView header = new TextView(dialogContext);
        header.setText(getString(R.string.database_schema_version, version));
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        header.setAlpha(0.7f);
        AppFont.applyTo(header);
        body.addView(header);

        MaterialButton addClass = UiButtons.create(dialogContext, getString(R.string.database_add_class),
                R.drawable.add_24px, UiButtons.Variant.TONAL);
        AppFont.applyTo(addClass);
        addClass.setOnClickListener(v -> promptAddClass());
        body.addView(addClass, layoutParams(dp(8)));

        ScrollView scroll = new ScrollView(dialogContext);
        LinearLayout list = new LinearLayout(dialogContext);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        body.addView(scroll, new LinearLayout.LayoutParams(match(), dp(360)));

        for (ClassInfo info : loaded) {
            MaterialCardView card = new MaterialCardView(dialogContext);
            card.setRadius(dp(14));
            card.setCardElevation(0f);
            card.setStrokeWidth(dp(1));
            LinearLayout inner = new LinearLayout(dialogContext);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(dp(14), dp(10), dp(14), dp(10));
            TextView title = new TextView(dialogContext);
            title.setText(info.name + (info.primaryKey == null ? "" : " · PK " + info.primaryKey));
            title.setTypeface(Typeface.DEFAULT_BOLD);
            AppFont.applyTo(title);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            inner.addView(title);
            TextView fieldsView = new TextView(dialogContext);
            StringBuilder names = new StringBuilder();
            for (Field field : info.fields) {
                if (names.length() > 0) names.append('\n');
                names.append(field.name).append(" · ").append(field.describe());
            }
            fieldsView.setText(names.toString());
            fieldsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            fieldsView.setAlpha(0.78f);
            AppFont.applyTo(fieldsView);
            fieldsView.setPadding(0, dp(4), 0, dp(4));
            inner.addView(fieldsView);
            card.addView(inner);
            card.setOnClickListener(v -> showClassActions(info));
            body.addView(card, layoutParams(dp(8)));
        }

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.database_schema_action)
                .setView(body)
                .setPositiveButton(android.R.string.ok, null));
        applyDialogChrome(dialog);
    }

    private void showClassActions(ClassInfo info) {
        String[] actions = {getString(R.string.database_add_field),
                getString(R.string.database_clear_class),
                getString(R.string.database_delete_class)};
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(info.name)
                .setItems(actions, (d, which) -> {
                    if (which == 0) promptAddField(info);
                    else if (which == 1) confirmClearClass(info);
                    else confirmDeleteClass(info);
                }));
        applyDialogChrome(dialog);
    }

    private void promptAddClass() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        TextInputLayout layout = MpFields.outlinedText(dialogContext,
                getString(R.string.database_class_name), null, false);
        int pad = dp(20);
        layout.setPadding(pad, dp(8), pad, 0);
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.database_add_class)
                .setView(layout)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> runSchemaTask(
                        () -> editor.createClass(text(input)),
                        () -> getString(R.string.database_add_class))));
        applyDialogChrome(dialog);
    }

    private void promptAddField(ClassInfo info) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout body = new LinearLayout(dialogContext);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        body.setPadding(pad, dp(8), pad, 0);

        TextInputLayout nameLayout = MpFields.outlinedText(dialogContext,
                getString(R.string.database_field_name), null, false);
        TextInputEditText nameInput = (TextInputEditText) nameLayout.getEditText();
        body.addView(nameLayout, layoutParams(dp(8)));

        List<RealmFieldType> types = RealmEditor.addableTypes();
        String[] typeLabels = new String[types.size()];
        for (int i = 0; i < types.size(); i++) typeLabels[i] = types.get(i).name();
        final RealmFieldType[] chosen = {types.get(0)};
        TextInputLayout typeLayout = MpFields.exposedSelect(dialogContext,
                getString(R.string.database_field_type), typeLabels, 0,
                index -> chosen[0] = types.get(index));
        body.addView(typeLayout, layoutParams(dp(8)));

        MaterialCheckBox primary = MpFields.checkBox(dialogContext,
                getString(R.string.database_field_primary), false, null);
        body.addView(primary);
        MaterialCheckBox required = MpFields.checkBox(dialogContext,
                getString(R.string.database_field_required), false, null);
        body.addView(required);

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.database_add_field)
                .setView(body)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String fieldName = text(nameInput);
                    runSchemaTask(
                            () -> editor.addField(info.name, fieldName, chosen[0],
                                    primary.isChecked(), required.isChecked()),
                            () -> getString(R.string.database_add_field));
                }));
        applyDialogChrome(dialog);
    }

    private void confirmClearClass(ClassInfo info) {
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.database_clear_class_title, info.name))
                .setMessage(R.string.database_clear_class_message)
                .setPositiveButton(R.string.database_clear_class, (d, w) -> runSchemaTask(
                        () -> editor.clearClass(info.name),
                        () -> getString(R.string.database_clear_class)))
                .setNegativeButton(android.R.string.cancel, null));
        applyDialogChrome(dialog);
    }

    private void confirmDeleteClass(ClassInfo info) {
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.database_delete_class_title, info.name))
                .setMessage(R.string.database_delete_class_message)
                .setPositiveButton(R.string.database_delete_class, (d, w) -> runSchemaTask(
                        () -> editor.deleteClass(info.name),
                        () -> getString(R.string.database_delete_class)))
                .setNegativeButton(android.R.string.cancel, null));
        applyDialogChrome(dialog);
    }

    /** Runs a schema mutation off the main thread, then refreshes the sheet. */
    private void runSchemaTask(Runnable task, java.util.function.Supplier<String> label) {
        RealmEditor active = editor;
        if (active == null) return;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                task.run();
                List<ClassInfo> loaded = active.loadClasses();
                long version = active.version();
                AppExecutors.runOnUiIfAlive(this, () -> {
                    dirty = true;
                    updateSaveState();
                    setBusy(false);
                    classes = loaded;
                    if (className == null || !hasClass(loaded, className)) {
                        className = loaded.isEmpty() ? null : loaded.get(0).name;
                    }
                    updateClassButton();
                    if (className != null) loadPage();
                    else showEmpty(getString(R.string.database_schema_empty));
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

    private static boolean hasClass(List<ClassInfo> classes, String name) {
        for (ClassInfo info : classes) {
            if (info.name.equals(name)) return true;
        }
        return false;
    }

    private ClassInfo currentClass() {
        for (ClassInfo info : classes) {
            if (info.name.equals(className)) return info;
        }
        return null;
    }

    // ------------------------------------------------------------------ save

    private void saveDatabase(boolean finishAfter) {
        if (editor == null) {
            feedback(getString(R.string.sqlite_save_failed,
                    getString(R.string.database_realm_title)));
            return;
        }
        if (!dirty) {
            if (finishAfter) finish();
            return;
        }
        setBusy(true);
        final boolean backup = ServiceLocator.get().genBackup();
        ProgressManager saving = new ProgressManager(this, true)
                .setOperation(R.string.database_saving)
                .setText(getString(R.string.database_saving))
                .setCancellable(true)
                .setHideable(false);
        saving.show();
        RealmEditor active = editor;
        Future<?> future = dbExecutor.submit(() -> {
            String failure = null;
            DatabaseFiles.SaveResult result = null;
            boolean cancelled = false;
            try {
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
                    RealmEditor reopened = new RealmEditor(workingFile);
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
                    // Reload so grid objects belong to the reopened realm
                    // (the pre-save page's objects are closed with it).
                    if (!finishAfter) loadPage();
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
                                    getString(R.string.database_realm_title)) : error)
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
        RealmEditor active = editor;
        editor = null;
        if (active != null) dbExecutor.execute(active::close);
        finish();
    }

    private void discardWorking() {
        RealmEditor active = editor;
        editor = null;
        dbExecutor.execute(() -> {
            if (active != null) active.close();
            if (workingFile != null) DatabaseFiles.deleteTree(workingFile.getParentFile());
        });
    }

    @Override
    protected void onDestroy() {
        // Explicit finish paths close via closeAndFinish/discardWorking, but
        // recreation (rotation, theme change) reaches onDestroy with the editor
        // still open. Realm instances are thread-confined, so close on the
        // dbExecutor that opened it and wait for that before shutting down,
        // letting the restored instance reopen the same working copy.
        RealmEditor active = editor;
        editor = null;
        if (active != null) {
            try {
                dbExecutor.submit(active::close).get(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception ignored) {
            }
        }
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
        if (addButton != null) addButton.setEnabled(!value && editor != null);
    }

    private void showError(String message) {
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.database_realm_title)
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

    private LinearLayout.LayoutParams layoutParams(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(match(), wrap());
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(match(), wrap());
    }
}
