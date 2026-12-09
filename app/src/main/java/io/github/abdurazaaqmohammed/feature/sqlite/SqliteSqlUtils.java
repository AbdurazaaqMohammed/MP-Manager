package io.github.abdurazaaqmohammed.feature.sqlite;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure SQL-text helpers for the database editor.
 *
 * <p>Identifier and literal quoting lives here so every generated statement
 * goes through one implementation. None of this code touches Android, which
 * keeps it unit-testable on the JVM.</p>
 */
public final class SqliteSqlUtils {

    private SqliteSqlUtils() {
    }

    /** Quotes a table, view, trigger or column name for use in SQL. */
    public static String quoteIdentifier(String name) {
        if (name == null) throw new IllegalArgumentException("name == null");
        return '"' + name.replace("\"", "\"\"") + '"';
    }

    /** Escapes a value for a SQL string literal (used only for display/copy). */
    public static String quoteStringLiteral(String value) {
        if (value == null) return "NULL";
        return '\'' + value.replace("'", "''") + '\'';
    }

    /** Escapes LIKE metacharacters so user text is matched literally. */
    public static String escapeLike(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' || c == '%' || c == '_') out.append('\\');
            out.append(c);
        }
        return out.toString();
    }

    /** Builds a contains-pattern with LIKE metacharacters escaped. */
    public static String containsPattern(String value) {
        return "%" + escapeLike(value) + "%";
    }

    /**
     * Returns the first SQL keyword, skipping whitespace and comments.
     */
    public static String firstKeyword(String sql) {
        if (sql == null) return "";
        int i = 0;
        int n = sql.length();
        while (i < n) {
            char c = sql.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '-' && i + 1 < n && sql.charAt(i + 1) == '-') {
                i += 2;
                while (i < n && sql.charAt(i) != '\n') i++;
            } else if (c == '/' && i + 1 < n && sql.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < n && !(sql.charAt(i) == '*' && sql.charAt(i + 1) == '/')) i++;
                i = Math.min(n, i + 2);
            } else {
                break;
            }
        }
        int start = i;
        while (i < n && Character.isLetter(sql.charAt(i))) i++;
        return sql.substring(start, i).toUpperCase(Locale.ROOT);
    }

    /** True when the statement produces a result set. */
    public static boolean isResultStatement(String keyword) {
        return "SELECT".equals(keyword)
                || "PRAGMA".equals(keyword)
                || "EXPLAIN".equals(keyword)
                || "VALUES".equals(keyword);
    }

    /**
     * Splits a script on semicolons that are outside strings and comments.
     *
     * <p>Trigger bodies contain semicolons; a script that starts with
     * {@code CREATE TRIGGER} is therefore treated as one statement. That is a
     * deliberate trade: silently cutting a trigger in half is worse than
     * asking the user to run one trigger per execution.</p>
     */
    public static List<String> splitStatements(String sql) {
        List<String> statements = new ArrayList<>();
        if (sql == null) return statements;
        String trimmed = sql.trim();
        if (trimmed.isEmpty()) return statements;
        if (trimmed.toUpperCase(Locale.ROOT).startsWith("CREATE TRIGGER")
                || trimmed.toUpperCase(Locale.ROOT).startsWith("CREATE TEMP TRIGGER")
                || trimmed.toUpperCase(Locale.ROOT).startsWith("CREATE TEMPORARY TRIGGER")) {
            statements.add(trimmed);
            return statements;
        }

        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean inBacktick = false;
        boolean inBracket = false;
        boolean lineComment = false;
        boolean blockComment = false;
        int n = sql.length();
        for (int i = 0; i < n; i++) {
            char c = sql.charAt(i);
            char next = i + 1 < n ? sql.charAt(i + 1) : '\0';

            if (lineComment) {
                current.append(c);
                if (c == '\n') lineComment = false;
                continue;
            }
            if (blockComment) {
                current.append(c);
                if (c == '*' && next == '/') {
                    current.append(next);
                    i++;
                    blockComment = false;
                }
                continue;
            }
            if (inSingle) {
                current.append(c);
                if (c == '\'') {
                    if (next == '\'') {
                        current.append(next);
                        i++;
                    } else {
                        inSingle = false;
                    }
                }
                continue;
            }
            if (inDouble) {
                current.append(c);
                if (c == '"') {
                    if (next == '"') {
                        current.append(next);
                        i++;
                    } else {
                        inDouble = false;
                    }
                }
                continue;
            }
            if (inBacktick) {
                current.append(c);
                if (c == '`') {
                    if (next == '`') {
                        current.append(next);
                        i++;
                    } else {
                        inBacktick = false;
                    }
                }
                continue;
            }
            if (inBracket) {
                current.append(c);
                if (c == ']') inBracket = false;
                continue;
            }

            if (c == '-' && next == '-') {
                current.append(c).append(next);
                i++;
                lineComment = true;
            } else if (c == '/' && next == '*') {
                current.append(c).append(next);
                i++;
                blockComment = true;
            } else if (c == '\'') {
                current.append(c);
                inSingle = true;
            } else if (c == '"') {
                current.append(c);
                inDouble = true;
            } else if (c == '`') {
                current.append(c);
                inBacktick = true;
            } else if (c == '[') {
                current.append(c);
                inBracket = true;
            } else if (c == ';') {
                String statement = current.toString().trim();
                if (!statement.isEmpty()) statements.add(statement);
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        String tail = current.toString().trim();
        if (!tail.isEmpty()) statements.add(tail);
        return statements;
    }

    /** Lower-case hex for BLOB display and CSV export. */
    public static String hex(byte[] bytes) {
        if (bytes == null) return "";
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        }
        return out.toString();
    }

    /**
     * Parses hex text, ignoring whitespace. Returns null when the text has an
     * odd digit count or a non-hex character.
     */
    public static byte[] parseHex(String text) {
        if (text == null) return null;
        String clean = text.replaceAll("\\s+", "");
        if (clean.isEmpty()) return new byte[0];
        if (clean.length() % 2 != 0) return null;
        byte[] out = new byte[clean.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(clean.charAt(i * 2), 16);
            int lo = Character.digit(clean.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) return null;
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    /** Renders bytes in a compact, locale-independent way. */
    public static String formatBytes(long bytes) {        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024L) {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024L * 1024L) {
            return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format(Locale.ROOT, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    /** Shortens a value for a grid cell without breaking surrogate pairs. */
    public static String abbreviate(String value, int max) {
        if (value == null) return "";
        if (max <= 0 || value.length() <= max) return value;
        int end = max;
        if (end > 0 && Character.isHighSurrogate(value.charAt(end - 1))) end--;
        return value.substring(0, end) + "\u2026";
    }

    /** Collapses tabs/newlines so a cell stays on one visual line. */
    public static String singleLine(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length());
        boolean lastSpace = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t') {
                if (!lastSpace) {
                    out.append(' ');
                    lastSpace = true;
                }
            } else {
                out.append(c);
                lastSpace = c == ' ';
            }
        }
        return out.toString();
    }
}
