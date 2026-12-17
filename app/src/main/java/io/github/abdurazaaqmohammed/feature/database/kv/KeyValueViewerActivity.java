package io.github.abdurazaaqmohammed.feature.database.kv;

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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFiles;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFingerprint;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFormat;
import io.github.abdurazaaqmohammed.feature.database.kv.KeyValueEditor.Engine;
import io.github.abdurazaaqmohammed.feature.database.kv.KeyValueEditor.Entry;
import io.github.abdurazaaqmohammed.feature.database.kv.KeyValueEditor.Page;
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

/** Key browser and value editor for LevelDB and RocksDB directories. */
public class KeyValueViewerActivity extends BaseActivity {

    public static final String EXTRA_DB_PATH = "extra_db_path";
    public static final String EXTRA_ORIGINAL_PATH = "extra_original_path";

    private static final String STATE_WORKING = "kv:working";
    private static final String STATE_FINGERPRINT = "kv:fingerprint";
    private static final String STATE_DIRTY = "kv:dirty";
    private static final String STATE_PAGE = "kv:page";
    private static final String STATE_PREFIX = "kv:prefix";
    private static final String STATE_HSCROLL = "kv:hscroll";
    private static final String STATE_VSCROLL = "kv:vscroll";
    private static final String WORK_DIR = "kv_editor";

    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor();

    private String dbPath;
    private String originalPath;
    private File workingDir;
    private String originalFingerprint;
    private volatile KeyValueEditor editor;
    private Page page;
    private int pageIndex;
    private String prefix = "";
    private boolean dirty;
    private boolean busy;
    private long loadToken;

    private MaterialToolbar toolbar;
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
                if (candidate.isDirectory()) workingDir = candidate;
            }
            dirty = state.getBoolean(STATE_DIRTY, false);
            prefix = state.getString(STATE_PREFIX, "");
            originalFingerprint = state.getString(STATE_FINGERPRINT);
            if (searchInput != null) searchInput.setText(prefix);
            // After setText: its watcher resets pageIndex to 0, so restore the
            // saved page last or recreation would always land on page one.
            pageIndex = state.getInt(STATE_PAGE, 0);
            pendingScrollX = state.getInt(STATE_HSCROLL, 0);
            pendingScrollY = state.getInt(STATE_VSCROLL, 0);
            pendingScrollRestore = pendingScrollX != 0 || pendingScrollY != 0;
        }
        openDatabase();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (workingDir != null) out.putString(STATE_WORKING, workingDir.getAbsolutePath());
        if (originalFingerprint != null) {
            out.putString(STATE_FINGERPRINT, originalFingerprint);
        }
        out.putBoolean(STATE_DIRTY, dirty);
        out.putInt(STATE_PAGE, pageIndex);
        out.putString(STATE_PREFIX, prefix);
        out.putInt(STATE_HSCROLL, dataScroll == null ? 0 : dataScroll.getScrollX());
        out.putInt(STATE_VSCROLL, verticalScroll == null ? 0 : verticalScroll.getScrollY());
    }

    private View buildUi() {
        int surface = color(com.google.android.material.R.attr.colorSurface, 0xFF1E1E1E);
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int outline = color(com.google.android.material.R.attr.colorOutline, 0x33FFFFFF);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(new File(dbPath).getName());
        toolbar.setSubtitle(getString(R.string.database_kv_title));
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            if (toolbar.getChildAt(i) instanceof TextView text) AppFont.applyTo(text);
        }
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> attemptFinish());
        root.addView(toolbar, wrap());

        searchLayout = MpFields.outlinedText(this,
                getString(R.string.database_prefix_hint), null, false);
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
                prefix = s.toString();
                pageIndex = 0;
                loadPage();
            }
        });
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(match(), wrap());
        searchLp.setMargins(dp(16), dp(10), dp(16), 0);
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
        readonlyView.setVisibility(View.GONE);
        AppFont.applyTo(readonlyView);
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
            if (!busy && page != null && pageIndex + 1 < page.pageCount()) {
                pageIndex++;
                loadPage();
            }
        });
        bottom.addView(nextButton);
        bottom.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        addButton = UiButtons.createIcon(this, R.drawable.add_24px, R.string.database_add_entry);
        addButton.setOnClickListener(v -> showEntryForm(-1));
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
        final boolean reuse = workingDir != null && workingDir.isDirectory();
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                DatabaseFormat format = DatabaseFormat.detect(source);
                Engine engine = format.kind == DatabaseFormat.Kind.ROCKSDB
                        ? Engine.ROCKSDB : Engine.LEVELDB;
                if (!reuse) workingDir = prepareWorkingCopy(source);
                KeyValueEditor opened = new KeyValueEditor(this, workingDir, engine);
                opened.open();
                editor = opened;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    toolbar.setSubtitle(getString(R.string.database_kv_subtitle,
                            engine.label, folder()));
                    readonlyView.setVisibility(opened.isReadOnly() ? View.VISIBLE : View.GONE);
                    setBusy(false);
                    loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.database_kv_title)
                            .setMessage(message)
                            .setPositiveButton(android.R.string.ok, (d, w) -> finish()));
                    applyDialogChrome(dialog);
                });
            }
        });
    }

    private File prepareWorkingCopy(File source) throws Exception {
        if (source == null || !source.isDirectory()) {
            throw new java.io.IOException("Store folder not found: " + dbPath);
        }
        cleanupStaleCopies();
        File dir = new File(getCacheDir(), WORK_DIR + "/" + System.currentTimeMillis()
                + "-" + safe(source.getName()));
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new java.io.IOException("Could not create the editor workspace");
        }
        File copy = new File(dir, "store");
        DatabaseFiles.copyTree(source, copy);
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

    private void loadPage() {
        KeyValueEditor active = editor;
        if (active == null) return;
        final long token = ++loadToken;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                Page loaded = active.loadPage(prefix, pageIndex * KeyValueEditor.PAGE_SIZE);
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
        int currentPage = loaded.offset / KeyValueEditor.PAGE_SIZE + 1;
        String info = loaded.capped
                ? getString(R.string.database_entries_capped, loaded.totalRows,
                currentPage, loaded.pageCount())
                : getString(R.string.database_entries_info, loaded.totalRows,
                currentPage, loaded.pageCount());
        info += " · " + getString(R.string.database_storage_size,
                humanSize(DatabaseFiles.sizeOf(workingDir)), editor.engine().label);
        infoView.setText(info);
        pageView.setText(getString(R.string.sqlite_page_info, currentPage, loaded.pageCount()));
        previousButton.setEnabled(currentPage > 1);
        nextButton.setEnabled(currentPage < loaded.pageCount());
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
        TableRow header = new TableRow(this);
        TextView keyHeader = new TextView(this);
        keyHeader.setText(R.string.database_key);
        keyHeader.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(keyHeader);
        keyHeader.setTextColor(color(android.R.attr.textColorPrimary, Color.WHITE));
        keyHeader.setPadding(dp(12), dp(10), dp(12), dp(10));
        keyHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        header.addView(keyHeader, new TableRow.LayoutParams(dp(220), wrap()));
        TextView valueHeader = new TextView(this);
        valueHeader.setText(R.string.database_value);
        valueHeader.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(valueHeader);
        valueHeader.setTextColor(color(android.R.attr.textColorPrimary, Color.WHITE));
        valueHeader.setPadding(dp(12), dp(10), dp(12), dp(10));
        valueHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        header.addView(valueHeader, new TableRow.LayoutParams(dp(300), wrap()));
        headerTable.addView(header);

        if (loaded.entries.isEmpty()) {
            emptyView.setVisibility(View.VISIBLE);
            emptyView.setText(R.string.database_empty_store);
            return;
        }
        emptyView.setVisibility(View.GONE);
        for (int i = 0; i < loaded.entries.size(); i++) {
            final int index = i;
            Entry entry = loaded.entries.get(i);
            TableRow row = new TableRow(this);
            TextView key = cell(KeyValueEditor.preview(entry.key));
            key.setTypeface(Typeface.MONOSPACE);
            row.addView(key, new TableRow.LayoutParams(dp(220), wrap()));
            TextView value = cell(KeyValueEditor.preview(entry.value));
            value.setTypeface(Typeface.MONOSPACE);
            row.addView(value, new TableRow.LayoutParams(dp(300), wrap()));
            row.setFocusable(true);
            row.setContentDescription(key.getText() + ", " + value.getText());
            row.setOnClickListener(v -> showEntryForm(index));
            row.setOnLongClickListener(v -> {
                showEntryMenu(index);
                return true;
            });
            dataTable.addView(row);
        }
    }

    private TextView cell(@Nullable String text) {
        TextView cell = new TextView(this);
        cell.setText(text == null ? getString(R.string.database_null_value) : text);
        cell.setTextColor(color(android.R.attr.textColorPrimary, Color.WHITE));
        cell.setMaxLines(3);
        cell.setPadding(dp(12), dp(10), dp(12), dp(10));
        cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        return cell;
    }

    // --------------------------------------------------------------- actions

    private void showEntryForm(int index) {
        if (busy || page == null) return;
        boolean insert = index < 0;
        Entry existing = insert ? null : page.entries.get(index);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout body = new LinearLayout(dialogContext);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        body.setPadding(pad, dp(8), pad, 0);

        TextInputLayout keyLayout = MpFields.outlinedText(dialogContext,
                getString(R.string.database_key), null, false);
        TextInputEditText keyInput = (TextInputEditText) keyLayout.getEditText();
        keyInput.setSingleLine(true);
        body.addView(keyLayout, layoutParams(dp(8)));

        TextInputLayout valueLayout = MpFields.outlinedText(dialogContext,
                getString(R.string.database_value), null, true);
        TextInputEditText valueInput = (TextInputEditText) valueLayout.getEditText();
        valueInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        valueInput.setMinLines(3);
        valueInput.setGravity(Gravity.TOP | Gravity.START);
        valueInput.setTypeface(Typeface.MONOSPACE);
        body.addView(valueLayout, layoutParams(dp(8)));

        MaterialCheckBox hex = MpFields.checkBox(dialogContext,
                getString(R.string.database_hex), false, null);
        body.addView(hex);

        if (existing != null) {
            keyInput.setText(new String(existing.key, StandardCharsets.UTF_8));
            if (KeyValueEditor.isPrintable(existing.value)) {
                valueInput.setText(new String(existing.value, StandardCharsets.UTF_8));
            } else {
                valueInput.setText(KeyValueEditor.hex(existing.value, 4096));
                hex.setChecked(true);
            }
        }

        builder.setTitle(insert ? R.string.database_add_entry : R.string.database_edit_entry)
                .setView(KeyboardUtil.boundedScroll(dialogContext, body))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String keyText = text(keyInput);
                    if (keyText.isEmpty()) {
                        showError(getString(R.string.database_required_value, getString(R.string.database_key)));
                        return;
                    }
                    byte[] valueBytes;
                    if (hex.isChecked()) {
                        valueBytes = KeyValueEditor.parseHex(text(valueInput));
                        if (valueBytes == null) {
                            showError(getString(R.string.database_invalid_hex));
                            return;
                        }
                    } else {
                        valueBytes = text(valueInput).getBytes(StandardCharsets.UTF_8);
                    }
                    byte[] keyBytes = keyText.getBytes(StandardCharsets.UTF_8);
                    dialog.dismiss();
                    if (insert) insertEntry(keyBytes, valueBytes);
                    else updateEntry(existing.key, keyBytes, valueBytes);
                }));
        KeyboardUtil.resizeForIme(dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    private void showEntryMenu(int index) {
        if (page == null || index < 0 || index >= page.entries.size()) return;
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.database_entry_actions)
                .setItems(new String[]{getString(R.string.database_edit_entry),
                        getString(R.string.database_delete_entry)}, (d, which) -> {
                    if (which == 0) showEntryForm(index);
                    else deleteEntry(index);
                }));
        applyDialogChrome(dialog);
    }

    private void insertEntry(byte[] key, byte[] value) {
        KeyValueEditor active = editor;
        if (active == null) return;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                if (active.has(key)) {
                    throw new IllegalArgumentException(getString(R.string.database_key_exists));
                }
                active.put(key, value);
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

    private void updateEntry(byte[] oldKey, byte[] newKey, byte[] value) {
        KeyValueEditor active = editor;
        if (active == null) return;
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                boolean renamed = !java.util.Arrays.equals(oldKey, newKey);
                if (renamed && active.has(newKey)) {
                    throw new IllegalArgumentException(getString(R.string.database_key_exists));
                }
                if (renamed) active.rename(oldKey, newKey, value);
                else active.put(newKey, value);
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

    private void deleteEntry(int index) {
        KeyValueEditor active = editor;
        if (active == null) return;
        byte[] key = page.entries.get(index).key;
        String label = KeyValueEditor.preview(key);
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.database_delete_entry_title)
                .setMessage(getString(R.string.database_delete_entry_message)
                        + (label == null ? "" : "\n\n" + label))
                .setPositiveButton(R.string.database_delete_entry, (d, w) -> {
                    setBusy(true);
                    dbExecutor.execute(() -> {
                        try {
                            active.delete(key);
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

    // ------------------------------------------------------------------ save

    private void saveDatabase(boolean finishAfter) {
        if (editor == null) {
            feedback(getString(R.string.sqlite_save_failed,
                    getString(R.string.database_kv_title)));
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
        KeyValueEditor active = editor;
        Engine engine = active.engine();
        Future<?> future = dbExecutor.submit(() -> {
            String failure = null;
            DatabaseFiles.SaveResult result = null;
            boolean cancelled = false;
            try {
                saving.control().checkpoint();
                active.checkpoint();
                saving.control().checkpoint();
                active.close();
                editor = null;
                result = DatabaseFiles.saveDirectory(this, workingDir, originalPath, backup,
                        originalFingerprint);
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || saving.isCancelling()) {
                    cancelled = true;
                } else {
                    failure = Exceptions.briefMessage(e);
                }
            } finally {
                try {
                    KeyValueEditor reopened = new KeyValueEditor(this, workingDir, engine);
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
                                    getString(R.string.database_kv_title)) : error)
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
        KeyValueEditor active = editor;
        editor = null;
        if (active != null) dbExecutor.execute(active::close);
        finish();
    }

    private void discardWorking() {
        KeyValueEditor active = editor;
        editor = null;
        dbExecutor.execute(() -> {
            if (active != null) active.close();
            if (workingDir != null) DatabaseFiles.deleteTree(workingDir.getParentFile());
        });
    }

    @Override
    protected void onDestroy() {
        // Explicit finish paths close via closeAndFinish/discardWorking, but
        // recreation (rotation, theme change) reaches onDestroy with the editor
        // still open; releasing its LevelDB/RocksDB lock here lets the restored
        // instance reopen the same working copy.
        KeyValueEditor active = editor;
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
        if (addButton != null) addButton.setEnabled(!value && editor != null);
    }

    private void showError(String message) {
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.database_kv_title)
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

    private static String humanSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double value = bytes;
        String[] units = {"KB", "MB", "GB", "TB"};
        for (String unit : units) {
            value /= 1024.0;
            if (value < 1024.0) return String.format(java.util.Locale.ROOT, "%.1f %s", value, unit);
        }
        return String.format(java.util.Locale.ROOT, "%.1f PB", value / 1024.0);
    }

    private static String safe(String name) {
        String out = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        return out.isEmpty() ? "store" : out;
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
}
