package io.github.abdurazaaqmohammed.feature.sqlite;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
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
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONArray;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Statement console for one database file. Reports changes back to the viewer. */
public class SqliteQueryActivity extends BaseActivity {

    public static final String EXTRA_DB_PATH = "extra_db_path";
    public static final String EXTRA_ORIGINAL_PATH = "extra_original_path";
    public static final String EXTRA_DISPLAY_NAME = "extra_display_name";
    public static final String EXTRA_CHANGED = "extra_changed";
    public static final String EXTRA_PASSPHRASE = "extra_passphrase";

    private static final String PREFS = "sqlite_query_history";
    private static final String KEY_QUERY_DRAFT = "sqlite_query_draft";
    private static final int MAX_HISTORY = 40;
    private static final int MAX_CELL_WIDTH_DP = 220;

    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor();

    private File dbFile;
    private String pendingQueryDraft;
    private String historyKey = "history";
    private volatile SqliteEditor editor;
    private boolean changed;
    private boolean busy;

    private TextInputEditText input;
    private MaterialButton runButton;
    private MaterialButton historyButton;
    private TextView resultInfo;
    private TextView emptyView;
    private ProgressBar progress;
    private TableLayout resultTable;
    private HorizontalScrollView resultScroll;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingQueryDraft = savedInstanceState.getString(KEY_QUERY_DRAFT);
        }

        String path = getIntent().getStringExtra(EXTRA_DB_PATH);
        if (TextUtils.isEmpty(path) || !new File(path).isFile()) {
            feedback(R.string.cannot_open_item);
            finish();
            return;
        }
        dbFile = new File(path);
        String original = getIntent().getStringExtra(EXTRA_ORIGINAL_PATH);
        historyKey = "history_" + (original == null ? path : original).hashCode();
        setContentView(buildUi());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                close();
            }
        });

        dbExecutor.execute(() -> {
            try {
                SqliteEditor opened = new SqliteEditor(SqliteQueryActivity.this, dbFile,
                        getIntent().getStringExtra(EXTRA_PASSPHRASE), null);
                opened.open();
                editor = opened;
                AppExecutors.runOnUiIfAlive(this, () -> setBusy(false));
            } catch (Exception e) {
                String message = messageOf(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.sqlite_query_title)
                            .setMessage(message)
                            .setPositiveButton(android.R.string.ok, (d, w) -> close()));
                });
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (input != null && input.getText() != null) {
            outState.putString(KEY_QUERY_DRAFT, input.getText().toString());
        }
    }

    private View buildUi() {
        int surface = color(com.google.android.material.R.attr.colorSurface, 0xFF1E1E1E);
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int outline = color(com.google.android.material.R.attr.colorOutline, 0x33FFFFFF);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle(R.string.sqlite_query_title);
        String name = getIntent().getStringExtra(EXTRA_DISPLAY_NAME);
        toolbar.setSubtitle(TextUtils.isEmpty(name) ? dbFile.getName() : name);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> close());
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            if (toolbar.getChildAt(i) instanceof TextView text) AppFont.applyTo(text);
        }
        root.addView(toolbar, matchWrap());

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(10), dp(16), dp(8));

        TextInputLayout inputLayout = MpFields.outlinedText(this,
                getString(R.string.sqlite_query_hint), null, true);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(match(), wrap());
        body.addView(inputLayout, inputLp);

        input = (TextInputEditText) inputLayout.getEditText();
        input.setSingleLine(false);
        input.setMinLines(5);
        input.setMaxLines(9);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setText(mostRecentHistory());
        if (pendingQueryDraft != null) {
            input.setText(pendingQueryDraft);
            input.setSelection(pendingQueryDraft.length());
            pendingQueryDraft = null;
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setBaselineAligned(false);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(match(), wrap());
        actionsLp.topMargin = dp(8);
        body.addView(actions, actionsLp);

        runButton = UiButtons.create(this, getString(R.string.sqlite_run),
                R.drawable.play_24px, UiButtons.Variant.PRIMARY);
        UiButtons.configureCompactPill(runButton);
        runButton.setMinHeight(dp(48));
        runButton.setMinimumHeight(dp(48));
        AppFont.applyTo(runButton);
        runButton.setOnClickListener(v -> run());
        actions.addView(runButton);

        historyButton = UiButtons.create(this, getString(R.string.sqlite_history),
                UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(historyButton);
        historyButton.setMinHeight(dp(48));
        historyButton.setMinimumHeight(dp(48));
        AppFont.applyTo(historyButton);
        historyButton.setOnClickListener(v -> showHistory());
        LinearLayout.LayoutParams historyLp = new LinearLayout.LayoutParams(wrap(), wrap());
        historyLp.leftMargin = dp(8);
        actions.addView(historyButton, historyLp);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(match(), dp(3));
        progressLp.topMargin = dp(8);
        body.addView(progress, progressLp);

        resultInfo = new TextView(this);
        AppFont.applyTo(resultInfo);
        resultInfo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        resultInfo.setTextColor(textColor);
        resultInfo.setAlpha(0.72f);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(match(), wrap());
        infoLp.topMargin = dp(6);
        body.addView(resultInfo, infoLp);

        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(18));
        card.setCardElevation(0f);
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ColorUtils.setAlphaComponent(outline, 90));
        card.setCardBackgroundColor(surface);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(match(), 0, 1f);
        cardLp.topMargin = dp(8);
        body.addView(card, cardLp);

        FrameLayout frame = new FrameLayout(this);
        card.addView(frame, matchMatch());

        resultScroll = new HorizontalScrollView(this);
        resultScroll.setHorizontalScrollBarEnabled(true);
        ScrollView vertical = new ScrollView(this);
        resultTable = new TableLayout(this);
        vertical.addView(resultTable, wrapWrap());
        resultScroll.addView(vertical, new FrameLayout.LayoutParams(wrap(), match()));
        frame.addView(resultScroll, matchMatch());

        emptyView = new TextView(this);
        AppFont.applyTo(emptyView);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(24), dp(24), dp(24), dp(24));
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        emptyView.setTextColor(textColor);
        emptyView.setAlpha(0.6f);
        emptyView.setText(R.string.sqlite_query_hint);
        frame.addView(emptyView, matchMatch());

        root.addView(body, new LinearLayout.LayoutParams(match(), 0, 1f));

        setBusy(true);
        return root;
    }

    private void run() {
        if (busy) return;
        final String sql = input.getText() == null ? "" : input.getText().toString().trim();
        if (sql.isEmpty()) return;
        SqliteEditor active = editor;
        if (active == null) {
            feedback(R.string.sqlite_viewer);
            return;
        }
        setBusy(true);
        dbExecutor.execute(() -> {
            try {
                SqliteEditor.SqlResult result = active.executeSql(sql);
                if (result.changed) changed = true;
                remember(sql);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    showResult(result);
                });
            } catch (Exception e) {
                String message = messageOf(e);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    setBusy(false);
                    DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.sqlite_query_title)
                            .setMessage(getString(R.string.sqlite_query_error, message))
                            .setPositiveButton(android.R.string.ok, null));
                });
            }
        });
    }

    private void showResult(SqliteEditor.SqlResult result) {
        resultTable.removeAllViews();
        resultScroll.scrollTo(0, 0);
        resultInfo.setText(result.message);

        if (!result.hasRows()) {
            emptyView.setVisibility(View.VISIBLE);
            emptyView.setText(result.changed ? R.string.sqlite_query_changed : R.string.sqlite_no_result);
            resultScroll.setVisibility(View.GONE);
            return;
        }

        emptyView.setVisibility(View.GONE);
        resultScroll.setVisibility(View.VISIBLE);

        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int surfaceVariant = color(com.google.android.material.R.attr.colorSurfaceVariant, 0xFF2A2A2A);
        int surface = color(com.google.android.material.R.attr.colorSurface, 0xFF1E1E1E);
        int alternate = ColorUtils.setAlphaComponent(surfaceVariant, 44);

        TableRow header = new TableRow(this);
        header.setBackgroundColor(surfaceVariant);
        for (int c = 0; c < result.columns.size(); c++) {
            String column = result.columns.get(c);
            header.addView(cell(column, textColor, true, surfaceVariant),
                    new TableRow.LayoutParams(cellWidth(column, result.rows, c), wrap()));
        }
        resultTable.addView(header, new TableLayout.LayoutParams(wrap(), wrap()));

        for (int r = 0; r < result.rows.size(); r++) {
            int rowColor = r % 2 == 0 ? surface : alternate;
            TableRow row = new TableRow(this);
            row.setBaselineAligned(false);
            row.setBackgroundColor(rowColor);
            String[] values = result.rows.get(r);
            for (int c = 0; c < values.length; c++) {
                TextView cell = cell(values[c], textColor, false, rowColor);
                if ("NULL".equals(values[c])) {
                    cell.setAlpha(0.55f);
                    cell.setTypeface(Typeface.DEFAULT, Typeface.ITALIC);
                    AppFont.applyTo(cell);
                } else {
                    cell.setTypeface(Typeface.MONOSPACE);
                }
                row.addView(cell, new TableRow.LayoutParams(
                        cellWidth(result.columns.get(c), result.rows, c), wrap()));
            }
            resultTable.addView(row, new TableLayout.LayoutParams(wrap(), wrap()));
        }
    }

    private int cellWidth(String column, List<String[]> rows, int columnIndex) {
        int longest = column.length();
        for (int r = 0; r < rows.size() && r < 40; r++) {
            String[] row = rows.get(r);
            if (columnIndex < row.length && row[columnIndex] != null) {
                longest = Math.max(longest, Math.min(row[columnIndex].length(), 40));
            }
        }
        return dp(Math.max(84, Math.min(MAX_CELL_WIDTH_DP, 24 + longest * 7)));
    }

    private TextView cell(String text, int textColor, boolean header, int background) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setSingleLine(true);
        view.setEllipsize(android.text.TextUtils.TruncateAt.END);
        view.setPadding(dp(10), dp(9), dp(10), dp(9));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        view.setTextColor(textColor);
        if (header) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
            AppFont.applyTo(view);
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        }
        android.graphics.drawable.GradientDrawable backgroundDrawable =
                new android.graphics.drawable.GradientDrawable();
        backgroundDrawable.setColor(background);
        backgroundDrawable.setStroke(dp(1), ColorUtils.setAlphaComponent(Color.GRAY, 40));
        view.setBackground(backgroundDrawable);
        return view;
    }

    private void showHistory() {
        List<String> entries = readHistory();
        if (entries.isEmpty()) {
            feedback(R.string.sqlite_history_empty);
            return;
        }
        String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            String entry = SqliteSqlUtils.singleLine(entries.get(i));
            labels[i] = SqliteSqlUtils.abbreviate(entry, 120);
        }
        DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.sqlite_history)
                .setItems(labels, (dialog, which) -> {
                    input.setText(entries.get(which));
                    input.setSelection(input.getText() == null ? 0 : input.getText().length());
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void remember(String sql) {
        try {
            List<String> entries = readHistory();
            entries.remove(sql);
            entries.add(0, sql);
            while (entries.size() > MAX_HISTORY) entries.remove(entries.size() - 1);
            JSONArray array = new JSONArray();
            for (String entry : entries) array.put(entry);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(historyKey, array.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private List<String> readHistory() {
        List<String> entries = new ArrayList<>();
        try {
            String raw = getSharedPreferences(PREFS, MODE_PRIVATE).getString(historyKey, null);
            if (raw == null) return entries;
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                String entry = array.optString(i, null);
                if (entry != null && !entry.isEmpty()) entries.add(entry);
            }
        } catch (Exception ignored) {
        }
        return entries;
    }

    private String mostRecentHistory() {
        List<String> entries = readHistory();
        return entries.isEmpty() ? "" : entries.get(0);
    }

    private void close() {
        if (changed) {
            setResult(Activity.RESULT_OK, new android.content.Intent().putExtra(EXTRA_CHANGED, true));
        }
        finish();
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private void setBusy(boolean value) {
        busy = value;
        progress.setVisibility(value ? View.VISIBLE : View.GONE);
        if (runButton != null) runButton.setEnabled(!value);
        if (historyButton != null) historyButton.setEnabled(!value);
    }

    private static String messageOf(Throwable throwable) {
        String message = throwable.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return throwable.getClass().getSimpleName();
        }
        return message;
    }

    private int color(int attr, int fallback) {
        return MaterialColors.getColor(getWindow().getDecorView(), attr, fallback);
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

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(match(), wrap());
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(wrap(), wrap());
    }

    private FrameLayout.LayoutParams matchMatch() {
        return new FrameLayout.LayoutParams(match(), match());
    }

    @Override
    protected void onDestroy() {
        final SqliteEditor active = editor;
        editor = null;
        dbExecutor.execute(() -> {
            if (active != null) active.close();
        });
        dbExecutor.shutdown();
        super.onDestroy();
    }
}
