package io.github.abdurazaaqmohammed.ui.database;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Cell;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Page;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

import java.util.Collections;
import java.util.List;

/** Grid rendering for {@link SqliteViewerActivity} (part 1: page + header). */
final class SqliteViewerGrid {

    private SqliteViewerGrid() {
    }

    static void renderPage(final SqliteViewerActivity host, Page loaded) {
        host.page = loaded;
        host.table = loaded.table;
        host.setBusy(false);
        SqliteViewerPageOps.updateTableButton(host);

        int columns = loaded.columnNames.size();
        if (host.filter.isEmpty()) {
            host.infoView.setText(host.getResources().getQuantityString(
                    R.plurals.sqlite_rows_info, loaded.totalRows, loaded.totalRows, columns));
        } else {
            host.infoView.setText(host.getResources().getQuantityString(
                    R.plurals.sqlite_filtered_info, loaded.totalRows,
                    loaded.totalRows, loaded.baseRows, columns));
        }
        host.pageView.setText(host.getString(R.string.sqlite_page_info,
                loaded.pageCount == 0 ? 0 : loaded.pageIndex + 1, loaded.pageCount));
        host.addButton.setEnabled(!host.readOnly && !host.busy && host.table.insertable());
        if (host.activeTab == 1) host.renderStructure();
        else if (host.activeTab == 2) SqliteViewerInfoTab.renderInfo(host);

        renderHeader(host, loaded.columnNames);
        if (loaded.rows.isEmpty()) {
            host.pendingScrollRestore = false;
            host.dataTable.removeAllViews();
            host.dataScroll.setVisibility(View.GONE);
            host.emptyView.setText(host.filter.isEmpty() ? R.string.sqlite_empty_table : R.string.sqlite_no_matches);
            host.emptyView.setVisibility(View.VISIBLE);
            host.updateSaveState();
            return;
        }
        host.emptyView.setVisibility(View.GONE);
        host.dataScroll.setVisibility(View.VISIBLE);
        renderRows(host, loaded);
        host.updateSaveState();
        if (host.pendingScrollRestore) {
            host.pendingScrollRestore = false;
            // renderHeader reset both scroll axes above; reapply the restored
            // position deferred until the rebuilt host.table has been measured.
            DbViewerShared.restoreScroll(host.pendingScrollX, host.pendingScrollY, host.dataVertical, host.dataScroll);
        }
    }

    static int[] columnWidths(final SqliteViewerActivity host, List<String> names, List<Cell[]> rows) {
        int[] widths = new int[names.size()];
        for (int c = 0; c < names.size(); c++) {
            int longest = names.get(c).length();
            if (host.table != null) {
                SqliteEditor.Column column = host.table.column(names.get(c));
                if (column != null) longest = Math.max(longest, column.typeLabel().length());
            }
            for (int r = 0; r < rows.size() && r < 30; r++) {
                String value = rows.get(r)[c].text;
                if (value != null) longest = Math.max(longest, Math.min(value.length(), 40));
            }
            widths[c] = host.dp(Math.max(84, Math.min(300, 24 + longest * 7)));
        }
        return widths;
    }

    static void renderHeader(final SqliteViewerActivity host, List<String> names) {
        host.headerTable.removeAllViews();
        host.headerScroll.scrollTo(0, 0);
        host.dataScroll.scrollTo(0, 0);
        if (host.dataVertical != null) host.dataVertical.scrollTo(0, 0);
        if (names.isEmpty()) return;

        int surfaceVariant = host.color(com.google.android.material.R.attr.colorSurfaceVariant, 0xFF2A2A2A);
        int textColor = host.color(android.R.attr.textColorPrimary, Color.WHITE);
        int[] widths = columnWidths(host, names, host.page == null ? Collections.emptyList() : host.page.rows);

        TableRow row = new TableRow(host);
        row.setBaselineAligned(false);
        row.setBackgroundColor(surfaceVariant);
        addIndexHeader(host, row, textColor);
        for (int c = 0; c < names.size(); c++) {
            String name = names.get(c);
            SqliteEditor.Column column = host.table == null ? null : host.table.column(name);
            String type = column == null ? "" : column.typeLabel();
            boolean sorted = name.equals(host.sortColumn);
            if (sorted) type = (host.sortAsc ? "▲ " : "▼ ") + type;

            LinearLayout cell = new LinearLayout(host);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setMinimumHeight(host.dp(48));
            cell.setPadding(host.dp(10), host.dp(8), host.dp(10), host.dp(8));
            cell.setBackground(headerBackground(host, surfaceVariant));

            TextView title = new TextView(host);
            title.setText(name);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            AppFont.bold(title);
            AppFont.applyTo(title);
            title.setTextColor(textColor);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            cell.addView(title, host.matchWrap());

            TextView subtitle = new TextView(host);
            AppFont.applyTo(subtitle);
            subtitle.setText(type);
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            subtitle.setTextColor(textColor);
            subtitle.setAlpha(0.65f);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            cell.addView(subtitle, host.matchWrap());

            final String columnName = name;
            cell.setOnClickListener(v -> toggleSort(host, columnName));
            row.addView(cell, new TableRow.LayoutParams(widths[c], host.wrap()));
        }
        host.headerTable.addView(row, new TableLayout.LayoutParams(host.wrap(), host.wrap()));
    }

    static android.graphics.drawable.Drawable headerBackground(final SqliteViewerActivity host, int baseColor) {
        android.graphics.drawable.GradientDrawable drawable =
                new android.graphics.drawable.GradientDrawable();
        drawable.setColor(baseColor);
        drawable.setStroke(host.dp(1), ColorUtils.setAlphaComponent(Color.GRAY, 50));
        return drawable;
    }

    static void addIndexHeader(final SqliteViewerActivity host, TableRow row, int textColor) {
        TextView index = new TextView(host);
        index.setText("#");
        index.setGravity(Gravity.CENTER);
        index.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        AppFont.bold(index);
        AppFont.applyTo(index);
        index.setMinimumHeight(host.dp(48));
        index.setTextColor(textColor);
        index.setBackground(headerBackground(host, host.color(com.google.android.material.R.attr.colorSurfaceVariant, 0xFF2A2A2A)));
        row.addView(index, new TableRow.LayoutParams(host.dp(52), host.wrap()));
    }
    static void renderRows(final SqliteViewerActivity host, Page loaded) {
        host.dataTable.removeAllViews();
        int textColor = host.color(android.R.attr.textColorPrimary, Color.WHITE);
        int surface = host.color(com.google.android.material.R.attr.colorSurface, 0xFF1E1E1E);
        int surfaceVariant = host.color(com.google.android.material.R.attr.colorSurfaceVariant, 0xFF2A2A2A);
        int alternate = ColorUtils.setAlphaComponent(surfaceVariant, 44);
        int[] widths = columnWidths(host, loaded.columnNames, loaded.rows);
        int baseRow = loaded.pageIndex * loaded.pageSize;

        for (int r = 0; r < loaded.rows.size(); r++) {
            final SqliteViewerActivity.RowKeyRef keyRef = new SqliteViewerActivity.RowKeyRef(
                    loaded.keys.get(r), loaded.rows.get(r), loaded.columnNames);
            int rowColor = r % 2 == 0 ? surface : alternate;

            TableRow row = new TableRow(host);
            // These full-height targets use different font metrics; baseline
            // alignment can shift the index below the row and clip its target.
            row.setBaselineAligned(false);
            row.setBackgroundColor(rowColor);

            TextView index = new TextView(host);
            index.setText(String.valueOf(baseRow + r + 1));
            index.setGravity(Gravity.CENTER);
            index.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            index.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            index.setMinimumHeight(host.dp(48));
            index.setTextColor(textColor);
            index.setContentDescription(host.getString(R.string.sqlite_row_actions));
            index.setBackground(cellBackground(host, rowColor));
            index.setOnClickListener(v -> SqliteViewerRowOps.showRowMenu(host, keyRef));
            index.setOnLongClickListener(v -> {
                SqliteViewerRowOps.showRowMenu(host, keyRef);
                return true;
            });
            row.addView(index, new TableRow.LayoutParams(host.dp(52), host.wrap()));

            for (int c = 0; c < loaded.columnNames.size(); c++) {
                Cell cell = loaded.rows.get(r)[c];
                TextView view = new TextView(host);
                view.setSingleLine(true);
                view.setEllipsize(TextUtils.TruncateAt.END);
                view.setPadding(host.dp(10), host.dp(10), host.dp(10), host.dp(10));
                view.setMinimumHeight(host.dp(48));
                view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                view.setTextColor(textColor);
                view.setBackground(cellBackground(host, rowColor));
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
                final SqliteViewerActivity.RowKeyRef reference = keyRef;
                view.setOnClickListener(v -> {
                    String name = loaded.columnNames.get(columnIndex);
                    SqliteEditor.Column column = host.table == null ? null : host.table.column(name);
                    if (column != null) SqliteViewerCellOps.showCellEditor(host, reference, column, reference.cells[columnIndex]);
                });
                view.setOnLongClickListener(v -> {
                    SqliteViewerRowOps.showRowMenu(host, reference);
                    return true;
                });
                row.addView(view, new TableRow.LayoutParams(widths[c], host.wrap()));
            }
            host.dataTable.addView(row, new TableLayout.LayoutParams(host.wrap(), host.wrap()));
        }
    }

    static android.graphics.drawable.Drawable cellBackground(final SqliteViewerActivity host, int baseColor) {
        android.graphics.drawable.GradientDrawable drawable =
                new android.graphics.drawable.GradientDrawable();
        drawable.setColor(baseColor);
        drawable.setStroke(host.dp(1), ColorUtils.setAlphaComponent(Color.GRAY, 34));
        return drawable;
    }

    static void toggleSort(final SqliteViewerActivity host, String columnName) {
        if (host.busy || host.table == null || host.table.column(columnName) == null) return;
        if (columnName.equals(host.sortColumn)) {
            host.sortAsc = !host.sortAsc;
        } else {
            host.sortColumn = columnName;
            host.sortAsc = true;
        }
        host.pageIndex = 0;
        SqliteViewerPageOps.loadPage(host);
    }
}
