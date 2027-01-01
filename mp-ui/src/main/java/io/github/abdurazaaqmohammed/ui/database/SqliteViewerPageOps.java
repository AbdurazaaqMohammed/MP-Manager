package io.github.abdurazaaqmohammed.ui.database;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.TableInfo;

import java.util.List;

/** Table selection helpers for {@link SqliteViewerActivity}. */
final class SqliteViewerPageOps {

    private SqliteViewerPageOps() {
    }

    @Nullable
    static String pickInitialTable(SqliteEditor opened, List<TableInfo> loaded) {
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

    static TableInfo defaultTable(final SqliteViewerActivity host) {
        TableInfo fallback = null;
        TableInfo rowIdTable = null;
        for (TableInfo candidate : host.tables) {
            if ("android_metadata".equals(candidate.name)) continue;
            if (fallback == null) fallback = candidate;
            if (!candidate.editable || candidate.rowIdAlias == null) continue;
            // Prefer a table with an explicit key: usually the main object,
            // and it supports every row action.
            if (!candidate.primaryKeyColumns.isEmpty()) return candidate;
            if (rowIdTable == null) rowIdTable = candidate;
        }
        if (rowIdTable != null) return rowIdTable;
        return fallback != null ? fallback : host.tables.get(0);
    }

    static void updateTableButton(final SqliteViewerActivity host) {
        if (host.table == null) return;
        String suffix = host.table.view
                ? host.getString(R.string.sqlite_view_suffix)
                : (host.table.editable ? "" : host.getString(R.string.sqlite_read_only_suffix));
        host.tableButton.setText(host.table.name + suffix);
    }
}
