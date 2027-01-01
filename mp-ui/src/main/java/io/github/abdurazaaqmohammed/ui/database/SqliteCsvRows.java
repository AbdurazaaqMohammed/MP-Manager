package io.github.abdurazaaqmohammed.ui.database;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.database.CsvCodec;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.TableInfo;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSqlUtils;
import io.github.abdurazaaqmohammed.util.Exceptions;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lazily maps CSV rows onto table columns. The first line is the header,
 * names match case-insensitively, unknown headers are ignored, missing
 * columns keep their DEFAULT, and an empty field stores NULL.
 */
final class SqliteCsvRows implements Iterable<Map<String, Object>> {

    private final SqliteViewerActivity host;
    private final TableInfo target;
    private final CsvCodec.CsvReader reader;
    private final List<SqliteEditor.Column> mapped = new ArrayList<>();
    private final List<Integer> indices = new ArrayList<>();
    private boolean headerRead;
    private int lineNumber = 1;

    SqliteCsvRows(final SqliteViewerActivity host, TableInfo target, CsvCodec.CsvReader reader) {
        this.host = host;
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
                        host.getString(R.string.sqlite_import_empty));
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
                            host.getString(R.string.sqlite_import_no_columns));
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
                        throw new IllegalArgumentException(host.getString(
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

    private static Object convertImportValue(SqliteEditor.Column column, String cell) {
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
