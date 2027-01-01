package io.github.abdurazaaqmohammed.domain.database;

import java.util.Locale;

/**
 * Pure text-formatting rules for the SQLite viewer exports and SQL console.
 *
 * <p>Every method here is a string operation only. No Android types appear in
 * this file, so the rules stay unit-testable.</p>
 */
public final class SqliteFormatRules {

    private SqliteFormatRules() {
    }

    /**
     * Renders one value as a JSON string literal. A null value yields the
     * text "null".
     * Moved from SqliteEditor.java lines 1363-1381. Body is verbatim.
     */
    public static String jsonString(String value) {
        if (value == null) return "null";
        StringBuilder out = new StringBuilder(value.length() + 2);
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else out.append(c);
            }
        }
        return out.append('"').toString();
    }

    /**
     * Renders one value as a delimited-text field with the comma delimiter.
     * Moved from SqliteEditor.java lines 1437-1439. Body is verbatim.
     */
    public static String csvField(String value) {
        return csvField(value, ',');
    }

    /**
     * Renders one value as a delimited-text field. A null value yields the
     * empty string. A value that contains the delimiter, a quote, or a line
     * break gets quoted, and embedded quotes double.
     * Moved from SqliteEditor.java lines 1441-1447. Body is verbatim.
     */
    public static String csvField(String value, char delimiter) {
        if (value == null) return "";
        boolean needsQuotes = value.indexOf(delimiter) >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
        String escaped = value.replace("\"", "\"\"");
        return needsQuotes ? '"' + escaped + '"' : escaped;
    }

    /**
     * Converts bound arguments to their string form for a raw query. A null
     * argument stays null.
     * Moved from SqliteEditor.java lines 1449-1455. Body is verbatim.
     */
    public static String[] stringArguments(Object[] args) {
        String[] out = new String[args.length];
        for (int i = 0; i < args.length; i++) {
            out[i] = args[i] == null ? null : String.valueOf(args[i]);
        }
        return out;
    }

    /**
     * Describes a mutation statement result for the SQL console.
     * Moved from SqliteEditor.java lines 1658-1664. Body is verbatim.
     */
    public static String describeMutation(String keyword, int affected) {
        if ("INSERT".equals(keyword) || "REPLACE".equals(keyword)
                || "UPDATE".equals(keyword) || "DELETE".equals(keyword)) {
            return affected + (affected == 1 ? " row affected" : " rows affected");
        }
        return "Statement executed";
    }
}
