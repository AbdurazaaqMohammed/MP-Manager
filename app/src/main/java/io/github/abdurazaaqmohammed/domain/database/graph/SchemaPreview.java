package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Reads up to twenty preview rows with one read-only select. */
public final class SchemaPreview {

    public static final int MAX_ROWS = 20;

    /** Immutable preview result. A null cell represents SQL NULL. */
    public static final class Result {
        public final List<String> columns;
        public final List<List<String>> rows;

        public Result(List<String> columns, List<List<String>> rows) {
            List<String> keptColumns = new ArrayList<>(columns);
            List<List<String>> keptRows = new ArrayList<>();
            for (List<String> row : rows) {
                keptRows.add(Collections.unmodifiableList(new ArrayList<>(row)));
            }
            this.columns = Collections.unmodifiableList(keptColumns);
            this.rows = Collections.unmodifiableList(keptRows);
        }

        public int rowCount() {
            return rows.size();
        }
    }

    private SchemaPreview() {
    }

    /** Loads at most twenty rows from one table or view. */
    public static Result load(SchemaSource source, String objectName) {
        if (source == null) throw new IllegalArgumentException("source == null");
        if (objectName == null || objectName.isEmpty()) {
            throw new IllegalArgumentException("objectName is empty");
        }
        String sql = "SELECT * FROM " + quoteIdentifier(objectName)
                + " LIMIT " + MAX_ROWS;
        List<String> columns = new ArrayList<>();
        List<List<String>> rows = new ArrayList<>();
        try (SchemaSource.Cursor cursor = source.query(sql)) {
            int count = cursor.columnCount();
            for (int i = 0; i < count; i++) {
                String name = cursor.columnName(i);
                columns.add(name == null ? "" : name);
            }
            while (rows.size() < MAX_ROWS && cursor.moveToNext()) {
                List<String> row = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    row.add(cursor.isNull(i) ? null : cursor.getString(i));
                }
                rows.add(row);
            }
        }
        return new Result(columns, rows);
    }

    private static String quoteIdentifier(String name) {
        return "\"" + name.replace("\"", "\"\"") + "\"";
    }
}
