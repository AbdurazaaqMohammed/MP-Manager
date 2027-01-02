package io.github.abdu.ui.database;

import io.github.abdu.feature.sqlite.SqliteEditor;
import io.github.abdu.feature.sqlite.SqliteSqlUtils;

// SqliteViewerActivity CSV import value conversion. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerImportOps {

    private SqliteViewerImportOps() {
    }

    static Object convertImportValue(final SqliteViewerActivity host, SqliteEditor.Column column, String cell) {
        String type = column.typeLabel();
        if (type.contains("INT")) return Long.parseLong(cell.trim());
        if (type.contains("REAL") || type.contains("FLOA") || type.contains("DOUB")
                || type.contains("NUM") || type.contains("DEC")) {
            return Double.parseDouble(cell.trim());
        }
        if (type.contains("BLOB")) {
            byte[] bytes = SqliteSqlUtils.parseHex(cell);
            if (bytes == null) throw new IllegalArgumentException("Not hex");
            return bytes;
        }
        return cell;
    }
}
