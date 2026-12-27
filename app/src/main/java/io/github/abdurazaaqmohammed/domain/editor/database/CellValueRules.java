package io.github.abdurazaaqmohammed.domain.editor.database;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.util.Locale;

/**
 * Pure cell-value conversion and SQL literal formatting rules for database
 * editors. Column-type coercion, strict typed-cell parsing, and copy-as-SQL
 * quoting live here so activities stay UI-only and rules stay JVM-testable.
 */
public final class CellValueRules {

    /** Infer storage class from the column type label (SQLite AUTO mode). */
    public static final int MODE_AUTO = 0;
    /** Store the raw editor text unchanged. */
    public static final int MODE_TEXT = 1;
    /** Store a 64-bit signed integer; reject non-integer text. */
    public static final int MODE_INTEGER = 2;
    /** Store a double-precision float; reject non-numeric text. */
    public static final int MODE_REAL = 3;
    /** Store SQL NULL. */
    public static final int MODE_NULL = 4;

    private CellValueRules() {
    }

    /**
     * Parses cell-editor text under an explicit storage mode.
     *
     * @param typeLabel normalized SQLite column type label (affinity hint)
     * @param text      raw editor text
     * @param mode      one of the {@code MODE_*} constants
     * @return converted value, or {@code null} when {@code mode == MODE_NULL}
     * @throws IllegalArgumentException for invalid input in INTEGER or REAL mode
     */
    public static Object parseSqliteCell(String typeLabel, String text, int mode) {
        switch (mode) {
            case MODE_TEXT:
                return text;
            case MODE_INTEGER:
                if (text == null) throw new IllegalArgumentException("text == null");
                return Long.parseLong(text.trim());
            case MODE_REAL:
                if (text == null) throw new IllegalArgumentException("text == null");
                return Double.parseDouble(text.trim());
            case MODE_NULL:
                return null;
            case MODE_AUTO:
            default:
                return autoValue(typeLabel, text);
        }
    }

    /**
     * Applies SQLite affinity-based coercion, keeping the original text when
     * the value does not parse for the hinted numeric affinity.
     */
    public static Object autoValue(String typeLabel, String text) {
        if (text == null) return null;
        String type = typeLabel == null ? "" : typeLabel.toUpperCase(Locale.ROOT);
        if (type.contains("INT")) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        if (type.contains("REAL") || type.contains("FLOA") || type.contains("DOUB")) {
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        if (type.contains("NUM") || type.contains("DEC")) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
            }
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return text;
    }

    /**
     * Converts H2 form input by declared SQL type. Invalid input falls back to
     * the raw text so the H2 engine reports the conversion error verbatim.
     */
    public static Object parseH2Value(String columnType, String value) {
        String type = columnType == null ? "" : columnType.toUpperCase(Locale.ROOT);
        try {
            if (type.contains("INT")) return Long.parseLong(value.trim());
            if (type.contains("DECIMAL") || type.contains("NUMERIC")) {
                return new BigDecimal(value.trim());
            }
            if (type.contains("DOUBLE") || type.contains("REAL") || type.contains("FLOAT")) {
                return Double.parseDouble(value.trim());
            }
            if (type.contains("BOOL")) return Boolean.parseBoolean(value.trim());
            if (type.contains("TIMESTAMP")) return Timestamp.valueOf(value.trim());
            if (type.equals("DATE")) return Date.valueOf(value.trim());
            if (type.equals("TIME")) return Time.valueOf(value.trim());
        } catch (Exception ignored) {
            // Fall back to raw text; the database engine reports the error.
        }
        return value;
    }

    /** Quotes a table or column name for display/copy SQL (double quotes). */
    public static String quoteIdentifier(String name) {
        if (name == null) throw new IllegalArgumentException("name == null");
        return '"' + name.replace("\"", "\"\"") + '"';
    }

    /** Formats a SQL string literal, escaping single quotes; null becomes NULL. */
    public static String quoteStringLiteral(String value) {
        if (value == null) return "NULL";
        return '\'' + value.replace("'", "''") + '\'';
    }
}
