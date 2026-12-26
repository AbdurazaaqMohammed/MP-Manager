package io.github.abdurazaaqmohammed.ui.database;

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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.IndexColumn;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.IndexInfo;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.SchemaObject;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;

/**
 * Full-screen schema browser.
 *
 * <p>Owns the same four object groups MT Manager exposes (tables, views,
 * indexes, triggers), but adds live record counts, per-object details with
 * index collation/order data, and one-tap opening of a table or view in the
 * editor. Indexes and triggers show their own detail sheet instead of being
 * flattened into the table list.</p>
 */
public class SqliteSchemaActivity extends BaseActivity {

    public static final String EXTRA_DB_PATH = "extra_db_path";
    public static final String EXTRA_DISPLAY_NAME = "extra_display_name";
    public static final String EXTRA_PASSPHRASE = "extra_passphrase";
    /** Name of the table or view the user asked to open, returned as a result. */
    public static final String EXTRA_OPEN_OBJECT = "extra_open_object";

    private static final String KEY_QUERY = "sqlite_schema_query";
    private static final String KEY_TAB = "sqlite_schema_tab";

    private static final String[] TYPES = {"table", "view", "index", "trigger"};
    private static final int[] LABELS = {
            R.string.sqlite_schema_tables, R.string.sqlite_schema_views,
            R.string.sqlite_schema_indexes, R.string.sqlite_schema_triggers
    };

    private static final class Entry {
        final SchemaObject object;
        long records = -1L;

        Entry(SchemaObject object) {
            this.object = object;
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    private SqliteEditor editor;
    private String dbPath;
    private String passphrase;

    private TabLayout tabs;
    private TextInputLayout searchLayout;
    private LinearLayout list;
    private TextView status;

    private String query = "";
    private String pendingQuery;
    private int pendingTab = -1;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingQuery = savedInstanceState.getString(KEY_QUERY);
            pendingTab = savedInstanceState.getInt(KEY_TAB, -1);
        }

        dbPath = getIntent().getStringExtra(EXTRA_DB_PATH);
        passphrase = getIntent().getStringExtra(EXTRA_PASSPHRASE);
        String name = getIntent().getStringExtra(EXTRA_DISPLAY_NAME);
        if (TextUtils.isEmpty(name)) name = dbPath == null ? "" : new File(dbPath).getName();

        if (TextUtils.isEmpty(dbPath)) {
            feedback(R.string.cannot_open_item);
            finish();
            return;
        }

        setContentView(buildUi(name));
        load();
    }

    @Override
    protected void onDestroy() {
        SqliteEditor active = editor;
        editor = null;
        if (active != null) {
            AppExecutors.io().execute(active::close);
        }
        super.onDestroy();
    }

    // -------------------------------------------------------------------- UI

    private View buildUi(String name) {
        int surface = color(com.google.android.material.R.attr.colorSurface, 0xFF1E1E1E);
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(surface);

        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle(R.string.sqlite_schema_title);
        toolbar.setSubtitle(name);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());
        root.addView(toolbar, matchWrap());

        tabs = new TabLayout(this);
        tabs.setTabMode(TabLayout.MODE_FIXED);
        tabs.setTabGravity(TabLayout.GRAVITY_FILL);
        for (int label : LABELS) tabs.addTab(tabs.newTab().setText(label));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                render();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        root.addView(tabs, matchWrap());
        if (pendingTab > 0 && pendingTab < tabs.getTabCount()) {
            tabs.getTabAt(pendingTab).select();
            pendingTab = -1;
        }

        searchLayout = MpFields.outlinedText(this,
                getString(R.string.sqlite_schema_search), null, false);
        searchLayout.setStartIconDrawable(R.drawable.search_24px);
        searchLayout.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(match(), wrap());
        searchLp.setMargins(dp(16), dp(10), dp(16), dp(6));
        root.addView(searchLayout, searchLp);

        TextInputEditText searchInput = (TextInputEditText) searchLayout.getEditText();
        searchInput.setSingleLine(true);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                render();
            }
        });
        if (pendingQuery != null && !pendingQuery.isEmpty()) {
            searchInput.setText(pendingQuery);
            pendingQuery = null;
        }
        status = new TextView(this);
        status.setText(R.string.sqlite_schema_loading);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        status.setTextColor(ColorUtils.setAlphaComponent(textColor, 180));
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(16), dp(32), dp(16), dp(16));
        AppFont.applyTo(status);
        root.addView(status, matchWrap());

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, matchWrap());
        root.addView(scroll, new LinearLayout.LayoutParams(match(), 0, 1f));
        return root;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_QUERY, query);
        outState.putInt(KEY_TAB, tabs != null ? tabs.getSelectedTabPosition() : 0);
    }

    private void load() {
        final String path = dbPath;
        final String key = passphrase;
        AppExecutors.io().execute(() -> {
            final List<Entry> loaded = new ArrayList<>();
            String failure = null;
            SqliteEditor active = new SqliteEditor(this, new File(path), key, null);
            try {
                active.open();
                for (SchemaObject object : active.loadSchemaObjects()) {
                    Entry entry = new Entry(object);
                    if ("table".equals(object.type)) {
                        try {
                            entry.records = active.countRows(object.name);
                        } catch (Exception ignored) {
                        }
                    }
                    loaded.add(entry);
                }
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            final String error = failure;
            final SqliteEditor opened = active;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (error != null) {
                    feedback(getString(R.string.sqlite_query_error, error));
                    finish();
                    return;
                }
                editor = opened;
                entries.clear();
                entries.addAll(loaded);
                updateTabCounts();
                status.setVisibility(View.GONE);
                render();
            });
        });
    }

    private void updateTabCounts() {
        int[] counts = new int[TYPES.length];
        for (Entry entry : entries) {
            for (int i = 0; i < TYPES.length; i++) {
                if (TYPES[i].equals(entry.object.type)) counts[i]++;
            }
        }
        for (int i = 0; i < TYPES.length; i++) {
            TabLayout.Tab tab = tabs.getTabAt(i);
            if (tab != null) tab.setText(getString(LABELS[i]) + "  " + counts[i]);
        }
    }

    private void render() {
        if (list == null) return;
        list.removeAllViews();
        int position = tabs.getSelectedTabPosition();
        if (position < 0 || position >= TYPES.length) return;
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int accent = color(com.google.android.material.R.attr.colorPrimary, 0xFF90CAF9);
        String type = TYPES[position];

        int shown = 0;
        for (Entry entry : entries) {
            if (!type.equals(entry.object.type)) continue;
            if (!query.isEmpty()
                    && !entry.object.name.toLowerCase(Locale.ROOT).contains(query)) continue;
            list.addView(objectRow(entry, textColor, accent));
            shown++;
        }
        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText(query.isEmpty()
                    ? getString(R.string.sqlite_schema_group_empty,
                    getString(LABELS[position]).toLowerCase(Locale.ROOT))
                    : getString(R.string.sqlite_no_matches));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            empty.setAlpha(0.7f);
            empty.setPadding(dp(20), dp(28), dp(20), dp(20));
            AppFont.applyTo(empty);
            list.addView(empty);
        }
    }

    private View objectRow(Entry entry, int textColor, int accent) {
        SchemaObject object = entry.object;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(12), dp(12), dp(12));
        row.setMinimumWidth(dp(48));
        // §8.188: the MATCH_PARENT chevron needs 48dp inside the row's padding.
        row.setMinimumHeight(dp(48) + row.getPaddingTop() + row.getPaddingBottom());
        row.setBackgroundResource(selectableBackground());

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        row.addView(text, new LinearLayout.LayoutParams(0, wrap(), 1f));

        TextView name = new TextView(this);
        name.setText(object.name);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(name);
        name.setTextColor(textColor);
        text.addView(name, matchWrap());

        TextView summary = new TextView(this);
        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        summary.setTextColor(ColorUtils.setAlphaComponent(textColor, 170));
        summary.setText(summaryOf(entry));
        AppFont.applyTo(summary);
        LinearLayout.LayoutParams summaryLp = new LinearLayout.LayoutParams(match(), wrap());
        summaryLp.topMargin = dp(1);
        text.addView(summary, summaryLp);

        TextView chevron = new TextView(this);
        // §8.188: keep the system font for this glyph, independent of the app font.
        chevron.setText("\u203A");
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        chevron.setTextColor(ColorUtils.setAlphaComponent(accent, 210));
        chevron.setGravity(Gravity.CENTER);
        chevron.setPadding(dp(12), 0, dp(8), 0);
        chevron.setMinimumWidth(dp(48));
        chevron.setMinimumHeight(dp(48));
        chevron.setBackgroundResource(selectableBackground());
        chevron.setContentDescription(getString(R.string.sqlite_details));
        chevron.setOnClickListener(v -> showDetails(object));
        row.addView(chevron, new LinearLayout.LayoutParams(wrap(), match()));

        row.setOnClickListener(v -> {
            if ("index".equals(object.type) || "trigger".equals(object.type)) {
                showDetails(object);
            } else {
                openObject(object.name);
            }
        });
        row.setOnLongClickListener(v -> {
            showDetails(object);
            return true;
        });

        View divider = new View(this);
        divider.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 22));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(row, matchWrap());
        column.addView(divider, new LinearLayout.LayoutParams(match(), dp(1)));
        return column;
    }

    private String summaryOf(Entry entry) {
        SchemaObject object = entry.object;
        if ("index".equals(object.type) || "trigger".equals(object.type)) {
            return getString(R.string.sqlite_object_table) + ": " + object.tableName;
        }
        String fields = getResources().getQuantityString(
                R.plurals.sqlite_structure_summary, object.columns.size(), object.columns.size());
        if (entry.records < 0) return fields;
        String records = getResources().getQuantityString(
                R.plurals.sqlite_record_count, safeInt(entry.records), entry.records);
        return fields + " \u00B7 " + records;
    }

    private static int safeInt(long value) {
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
    }

    private void openObject(String name) {
        Intent data = new Intent();
        data.putExtra(EXTRA_OPEN_OBJECT, name);
        setResult(RESULT_OK, data);
        finish();
    }

    // --------------------------------------------------------------- details

    private void showDetails(SchemaObject object) {
        int textColor = color(android.R.attr.textColorPrimary, Color.WHITE);
        int accent = color(com.google.android.material.R.attr.colorPrimary, 0xFF90CAF9);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(12), dp(24), dp(4));

        addInfo(dialogContext, content, getString(R.string.sqlite_object_type),
                object.type.toUpperCase(Locale.ROOT), textColor);
        if (!TextUtils.isEmpty(object.tableName)) {
            addInfo(dialogContext, content, getString(R.string.sqlite_object_table), object.tableName, textColor);
        }
        if (!object.columns.isEmpty()) {
            StringBuilder fields = new StringBuilder();
            for (SqliteEditor.Column column : object.columns) {
                if (fields.length() > 0) fields.append('\n');
                fields.append(column.name).append("  ").append(column.typeLabel());
                if (column.primaryKey > 0) fields.append("  PK");
                if (column.notNull) fields.append("  NOT NULL");
            }
            addInfo(dialogContext, content, getString(R.string.sqlite_fields),
                    fields.toString(), textColor);
        }

        IndexInfo index = null;
        if ("index".equals(object.type)) {
            index = editor == null ? null : editor.loadIndexInfo(object.name);
            if (index != null) {
                addInfo(dialogContext, content, getString(R.string.sqlite_index_unique),
                        getString(index.unique ? R.string.sqlite_index_unique_yes
                                : R.string.sqlite_index_unique_no), textColor);
                addInfo(dialogContext, content, getString(R.string.sqlite_index_origin),
                        originLabel(index.origin), textColor);
                if (index.partial) {
                    addInfo(dialogContext, content, getString(R.string.sqlite_index_partial),
                            getString(R.string.save), textColor);
                }
                StringBuilder columns = new StringBuilder();
                for (IndexColumn column : index.columns) {
                    if (columns.length() > 0) columns.append('\n');
                    columns.append(column.name);
                    if (column.collation != null) columns.append("  ").append(column.collation);
                    if (column.descending) columns.append("  DESC");
                }
                if (columns.length() > 0) {
                    addInfo(dialogContext, content, getString(R.string.sqlite_index_columns),
                            columns.toString(), textColor);
                }
            }
        }

        String sql = index != null ? index.sql : object.sql;
        TextView heading = new TextView(dialogContext);
        heading.setText(R.string.sqlite_table_definition);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        heading.setTextColor(accent);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(heading);
        LinearLayout.LayoutParams headingLp = new LinearLayout.LayoutParams(match(), wrap());
        headingLp.topMargin = dp(12);
        content.addView(heading, headingLp);

        TextView sqlView = new TextView(dialogContext);
        sqlView.setText(TextUtils.isEmpty(sql) ? getString(R.string.sqlite_object_no_sql) : sql);
        sqlView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sqlView.setTextColor(textColor);
        sqlView.setTypeface(Typeface.MONOSPACE);
        sqlView.setTextIsSelectable(true);
        sqlView.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 16));
        sqlView.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams sqlLp = new LinearLayout.LayoutParams(match(), wrap());
        sqlLp.topMargin = dp(6);
        content.addView(sqlView, sqlLp);

        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(content, matchWrap());

        DialogUtil.showHorizontal(builder
                .setTitle(object.name)
                .setView(scroll)
                .setPositiveButton(R.string.close, null)
                .setNeutralButton(R.string.sqlite_copy_sql, (dialog, which) -> {
                    if (!TextUtils.isEmpty(sql)) copySql(sql);
                }));
    }

    private String originLabel(String origin) {
        if ("u".equals(origin)) return getString(R.string.sqlite_index_origin_unique);
        if ("pk".equals(origin)) return getString(R.string.sqlite_index_origin_pk);
        if ("c".equals(origin)) return getString(R.string.sqlite_index_origin_create);
        return getString(R.string.sqlite_index_origin_create);
    }

    private void addInfo(Context context, LinearLayout content, String label,
                         String value, int textColor) {
        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        labelView.setTextColor(ColorUtils.setAlphaComponent(textColor, 150));
        AppFont.applyTo(labelView);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(match(), wrap());
        labelLp.topMargin = dp(10);
        content.addView(labelView, labelLp);

        TextView valueView = new TextView(context);
        valueView.setText(value);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        valueView.setTextColor(textColor);
        valueView.setTextIsSelectable(true);
        AppFont.applyTo(valueView);
        content.addView(valueView, matchWrap());
    }

    private void copySql(String sql) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("SQL", sql));
        feedback(R.string.copied);
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    // --------------------------------------------------------------- helpers

    private int selectableBackground() {
        TypedValue value = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        return value.resourceId;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int color(int attr, int fallback) {
        TypedValue value = new TypedValue();
        if (getTheme().resolveAttribute(attr, value, true)) {
            if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return value.data;
            }
            if (value.resourceId != 0) return getColor(value.resourceId);
        }
        return fallback;
    }

    private static int match() {
        return LinearLayout.LayoutParams.MATCH_PARENT;
    }

    private static int wrap() {
        return LinearLayout.LayoutParams.WRAP_CONTENT;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(match(), wrap());
    }
}
