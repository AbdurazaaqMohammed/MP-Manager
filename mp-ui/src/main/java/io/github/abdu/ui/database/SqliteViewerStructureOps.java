package io.github.abdu.ui.database;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.google.android.material.button.MaterialButton;

import java.util.Locale;

import io.github.abdu.feature.sqlite.SqliteEditor;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.MPManager.R;

// SqliteViewerActivity structure tab rendering and SQL copy. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerStructureOps {

    private SqliteViewerStructureOps() {
    }

    static void renderStructure(SqliteViewerActivity host) {
        if (host.structureBody == null) return;
        host.structureBody.removeAllViews();
        int textColor = SqliteViewerStyleOps.color(host, android.R.attr.textColorPrimary, Color.WHITE);
        int muted = ColorUtils.setAlphaComponent(textColor, 170);
        int accent = SqliteViewerStyleOps.color(host, com.google.android.material.R.attr.colorPrimary, 0xFF90CAF9);

        if (host.table == null) {
            host.structureBody.addView(emptyNote(host, R.string.sqlite_structure_empty));
            return;
        }
        TextView summary = new TextView(host);
        AppFont.applyTo(summary);
        summary.setText(host.getResources().getQuantityString(
                R.plurals.sqlite_structure_summary, host.table.columns.size(),
                host.table.columns.size()));
        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        summary.setTextColor(muted);
        host.structureBody.addView(summary, SqliteViewerStyleOps.matchWrap(host));

        TableLayout fields = new TableLayout(host);
        LinearLayout.LayoutParams fieldsLp = new LinearLayout.LayoutParams(SqliteViewerStyleOps.match(host), SqliteViewerStyleOps.wrap(host));
        fieldsLp.topMargin = SqliteViewerStyleOps.dp(host, 8);
        host.structureBody.addView(fields, fieldsLp);

        TableRow head = new TableRow(host);
        head.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 18));
        head.addView(cellHeader(host, host.getString(R.string.sqlite_field_name), textColor));
        head.addView(cellHeader(host, host.getString(R.string.sqlite_field_type), textColor));
        head.addView(cellHeader(host, host.getString(R.string.sqlite_field_constraints), textColor));
        fields.addView(head, SqliteViewerStyleOps.matchWrap(host));

        for (int i = 0; i < host.table.columns.size(); i++) {
            SqliteEditor.Column column = host.table.columns.get(i);
            TableRow row = new TableRow(host);
            if (i % 2 == 0) {
                row.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 8));
            }
            row.addView(cellValue(host, column.name, textColor));
            row.addView(cellValue(host, column.typeLabel(), muted));
            row.addView(cellValue(host, column.constraints(), muted));
            fields.addView(row, SqliteViewerStyleOps.matchWrap(host));
        }

        LinearLayout definitionHead = new LinearLayout(host);
        definitionHead.setOrientation(LinearLayout.HORIZONTAL);
        definitionHead.setGravity(Gravity.CENTER_VERTICAL);
        definitionHead.setPadding(0, SqliteViewerStyleOps.dp(host, 18), 0, SqliteViewerStyleOps.dp(host, 4));
        TextView label = new TextView(host);
        label.setText(R.string.sqlite_table_definition);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        label.setTextColor(textColor);
        AppFont.bold(label);
        AppFont.applyTo(label);
        definitionHead.addView(label, new LinearLayout.LayoutParams(0, SqliteViewerStyleOps.wrap(host), 1f));
        MaterialButton copy = UiButtons.create(host, host.getString(R.string.sqlite_copy_sql),
                R.drawable.baseline_content_copy_24, UiButtons.Variant.TONAL);
        AppFont.applyTo(copy);
        UiButtons.configureCompactPill(copy);
        copy.setMinHeight(SqliteViewerStyleOps.dp(host, 48));
        copy.setMinimumHeight(SqliteViewerStyleOps.dp(host, 48));
        definitionHead.addView(copy);
        host.structureBody.addView(definitionHead, SqliteViewerStyleOps.matchWrap(host));

        TextView sql = new TextView(host);
        sql.setTypeface(Typeface.MONOSPACE);
        sql.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sql.setTextColor(textColor);
        sql.setTextIsSelectable(true);
        String definition = host.table.sql == null || host.table.sql.trim().isEmpty()
                ? "" : host.table.sql.trim();
        sql.setText(highlightSql(definition, accent));
        LinearLayout.LayoutParams sqlLp = new LinearLayout.LayoutParams(SqliteViewerStyleOps.match(host), SqliteViewerStyleOps.wrap(host));
        sqlLp.topMargin = SqliteViewerStyleOps.dp(host, 6);
        host.structureBody.addView(sql, sqlLp);
        copy.setOnClickListener(v -> {
            copySql(host, definition);
            SqliteViewerFeedbackOps.feedback(host,  R.string.sqlite_copied);
        });
    }

    static TextView emptyNote(SqliteViewerActivity host, int text) {
        TextView note = new TextView(host);
        AppFont.applyTo(note);
        note.setText(text);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        note.setAlpha(0.7f);
        note.setPadding(0, SqliteViewerStyleOps.dp(host, 24), 0, SqliteViewerStyleOps.dp(host, 24));
        return note;
    }

    static TextView cellHeader(SqliteViewerActivity host, String label, int textColor) {
        TextView view = new TextView(host);
        view.setText(label);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        view.setTextColor(textColor);
        AppFont.bold(view);
        AppFont.applyTo(view);
        view.setPadding(SqliteViewerStyleOps.dp(host, 6), SqliteViewerStyleOps.dp(host, 8), SqliteViewerStyleOps.dp(host, 6), SqliteViewerStyleOps.dp(host, 8));
        view.setLayoutParams(new TableRow.LayoutParams(0, SqliteViewerStyleOps.wrap(host), 1f));
        return view;
    }

    static TextView cellValue(SqliteViewerActivity host, String label, int textColor) {
        TextView view = new TextView(host);
        AppFont.applyTo(view);
        view.setText(label == null ? "\u2014" : label);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        view.setTextColor(textColor);
        view.setPadding(SqliteViewerStyleOps.dp(host, 6), SqliteViewerStyleOps.dp(host, 8), SqliteViewerStyleOps.dp(host, 6), SqliteViewerStyleOps.dp(host, 8));
        view.setLayoutParams(new TableRow.LayoutParams(0, SqliteViewerStyleOps.wrap(host), 1f));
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

    static void copySql(SqliteViewerActivity host, String sql) {
        ClipboardManager clipboard = (ClipboardManager) host.getSystemService(host.CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("SQL", sql));
    }
}
