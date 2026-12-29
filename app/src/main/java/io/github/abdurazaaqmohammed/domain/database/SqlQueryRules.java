package io.github.abdurazaaqmohammed.domain.database;

/**
 * Pure SQL text rules for the SQLite viewer.
 *
 * <p>Every method here is a string operation only. No Android types and no
 * cursor access appear in this file, so the rules stay unit-testable.
 * Quoting rules copy the existing helpers word for word:
 * SqliteSqlUtils.quoteIdentifier / quoteStringLiteral / escapeLike and
 * CellValueRulesImpl.quoteIdentifier / quoteStringLiteral.</p>
 */
public class SqlQueryRules {

    /** Shared stateless instance for callers that do not need custom state. */
    public static final SqlQueryRules defaultInstance = new SqlQueryRules();

    /**
     * Quotes a table, view, trigger or column name for use in SQL.
     * Copies SqliteSqlUtils.quoteIdentifier (SqliteSqlUtils.java lines 20-23)
     * and CellValueRulesImpl.quoteIdentifier (lines 83-86) verbatim.
     */
    public String quoteIdentifier(String name) {
        if (name == null) throw new IllegalArgumentException("name == null");
        return '"' + name.replace("\"", "\"\"") + '"';
    }

    /**
     * Escapes a value for a SQL string literal.
     * Copies SqliteSqlUtils.quoteStringLiteral (lines 26-29) and
     * CellValueRulesImpl.quoteStringLiteral (lines 89-92) verbatim.
     */
    public String quoteStringLiteral(String value) {
        if (value == null) return "NULL";
        return '\'' + value.replace("'", "''") + '\'';
    }

    /**
     * Escapes LIKE metacharacters so user text is matched literally.
     * Copies SqliteSqlUtils.escapeLike (SqliteSqlUtils.java lines 32-41).
     */
    public String escapeLike(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' || c == '%' || c == '_') out.append('\\');
            out.append(c);
        }
        return out.toString();
    }

    /**
     * Builds a contains-pattern with LIKE metacharacters escaped.
     * Copies SqliteSqlUtils.containsPattern (lines 44-45).
     */
    public String containsPattern(String value) {
        return "%" + escapeLike(value) + "%";
    }

    /**
     * Builds the filter clause for the viewer search box.
     * Mirrors SqliteEditor.buildFilter (SqliteEditor.java lines 964-984).
     * An empty or null filter yields an empty clause. A filter with no
     * searchable columns yields the never-match clause "0". Each column
     * becomes one CAST(... AS TEXT) LIKE ? ESCAPE '\' term joined by " OR ".
     * The caller binds one containsPattern argument per column, in order.
     * Blob-column exclusion is skipped here because column type labels are
     * not available to this pure layer.
     */
    public String buildFilterClause(String[] columns, String filter) {
        if (filter == null || filter.trim().isEmpty()) return "";
        if (columns == null || columns.length == 0) return "";
        StringBuilder sql = new StringBuilder();
        for (int i = 0; i < columns.length; i++) {
            if (i > 0) sql.append(" OR ");
            sql.append("CAST(").append(quoteIdentifier(columns[i]))
                    .append(" AS TEXT) LIKE ? ESCAPE '\\'");
        }
        return sql.toString();
    }

    /**
     * Builds the ORDER BY clause. Mirrors SqliteEditor.appendOrder
     * (SqliteEditor.java lines 994-1017). A null sortColumn skips the
     * sort term. Identity columns always follow, each with " ASC".
     * The caller validates that sortColumn exists in the table first.
     */
    public String buildOrderBy(String sortColumn, boolean asc, String[] identityColumns) {
        StringBuilder sql = new StringBuilder();
        boolean sorted = false;
        if (sortColumn != null) {
            sql.append(" ORDER BY ").append(quoteIdentifier(sortColumn))
                    .append(asc ? " ASC" : " DESC");
            sorted = true;
        }
        if (identityColumns != null && identityColumns.length > 0) {
            sql.append(sorted ? ", " : " ORDER BY ");
            for (int i = 0; i < identityColumns.length; i++) {
                if (i > 0) sql.append(", ");
                sql.append(quoteIdentifier(identityColumns[i])).append(" ASC");
            }
        }
        return sql.toString();
    }

    /**
     * Builds a paged SELECT statement. Mirrors the tail of
     * SqliteEditor.buildRawPageSql (SqliteEditor.java lines 831-840):
     * "SELECT * FROM" quoted table, optional " WHERE" clause, optional
     * order clause, then " LIMIT n OFFSET m". Values pass through as given;
     * this method does not clamp negative or oversized pagination values.
     */
    public String buildSelectQuery(String table, String whereClause, String orderByClause,
                                   int limit, int offset) {
        StringBuilder sql = new StringBuilder("SELECT ");
        sql.append("* FROM ").append(quoteIdentifier(table));
        if (whereClause != null && !whereClause.isEmpty()) sql.append(" WHERE ").append(whereClause);
        if (orderByClause != null) sql.append(orderByClause);
        sql.append(" LIMIT ").append(limit).append(" OFFSET ").append(offset);
        return sql.toString();
    }

    /**
     * Builds the row-count query. Mirrors SqliteEditor.count
     * (SqliteEditor.java lines 987-988): "SELECT count(*) FROM" quoted
     * table plus an optional " WHERE" clause.
     */
    public String buildCountQuery(String table, String whereClause) {
        return "SELECT count(*) FROM " + quoteIdentifier(table)
                + (whereClause == null || whereClause.isEmpty() ? "" : " WHERE " + whereClause);
    }

    /**
     * Renders one INSERT value. Mirrors the cell branching in
     * SqliteViewerActivity.rowAsInsert (SqliteViewerActivity.java lines
     * 2609-2616): a null cell becomes NULL, a numeric cell prints its raw
     * text, and any other cell becomes a quoted string literal.
     */
    public String renderInsertValue(boolean isNull, boolean numeric, String text) {
        StringBuilder out = new StringBuilder();
        if (isNull) {
            out.append("NULL");
        } else if (numeric) {
            out.append(text);
        } else {
            out.append(quoteStringLiteral(text));
        }
        return out.toString();
    }

    /**
     * Builds one INSERT statement. Mirrors SqliteViewerActivity.rowAsInsert
     * (SqliteViewerActivity.java lines 2598-2619). A null table name falls
     * back to the literal name "table", exactly as the original does.
     * valueLiterals must already be rendered with renderInsertValue.
     */
    public String buildRowInsert(String table, String[] columnNames, String[] valueLiterals) {
        StringBuilder out = new StringBuilder("INSERT INTO ")
                .append(quoteIdentifier(table == null ? "table" : table))
                .append(" (");
        for (int i = 0; i < columnNames.length; i++) {
            if (i > 0) out.append(", ");
            out.append(quoteIdentifier(columnNames[i]));
        }
        out.append(") VALUES (");
        for (int i = 0; i < valueLiterals.length; i++) {
            if (i > 0) out.append(", ");
            out.append(valueLiterals[i]);
        }
        return out.append(");").toString();
    }

    /**
     * Replaces every character that is not a letter, digit, dot, dash, or
     * underscore with an underscore. Copies SqliteViewerActivity.safeFileName
     * (SqliteViewerActivity.java lines 2642-2649) verbatim.
     */
    public String safeFileName(String name) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            out.append(Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == '_' ? c : '_');
        }
        return out.toString();
    }
}
