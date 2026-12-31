package io.github.abdurazaaqmohammed.domain.database;

import java.util.List;

/**
 * Pure page-query and row-identity rules for the SQLite viewer.
 *
 * <p>Every method here is a string, array, or list operation only. No Android
 * types and no cursor access appear in this file, so the rules stay
 * unit-testable. SQL text helpers come from SqlQueryRules.defaultInstance.</p>
 */
public final class SqlitePageRules {

    /** Shared SQL text rules for quoting and order clauses. */
    private static final SqlQueryRules RULES = SqlQueryRules.defaultInstance;

    /**
     * Preview byte budget for the safe page query.
     * Moved from SqliteEditor.java lines 823-825.
     */
    private static final int PREVIEW_MAX_BYTES = 16384;

    /**
     * Preview character budget for large text cells.
     * Moved from SqliteEditor.java lines 823-825.
     */
    private static final int PREVIEW_TEXT_CHARS = 4096;

    /**
     * Prefix for the per-column truncation-length alias.
     * Moved from SqliteEditor.java lines 823-825.
     * Callers seed the buildSafePageSql truncPrefix parameter with it.
     */
    public static final String TRUNC_PREFIX = "_mp_trunc_";

    private SqlitePageRules() {
    }

    /**
     * Returns true when the throwable chain is a cursor-window overflow.
     * Moved from SqliteEditor.java lines 935-946. Body is verbatim.
     */
    public static boolean isCursorWindowOverflow(Throwable t) {
        while (t != null) {
            String name = t.getClass().getSimpleName();
            String msg = t.getMessage();
            if ("SQLiteBlobTooBigException".equals(name)
                    || (msg != null && (msg.contains("CursorWindow") || msg.contains("Row too big")))) {
                return true;
            }
            t = t.getCause();
        }
        return false;
    }

    /**
     * Builds the raw paged SELECT for one page.
     * De-typed from SqliteEditor.java lines 827-840: the table becomes a name
     * plus a column-name list, the filter becomes its SQL text, and the
     * rowid source column and identity columns arrive as rowIdAlias and
     * identityColumns. columnNames is unused by the raw query; bake row 2
     * exposes it for the shared de-typed signature.
     * The caller validates sortColumn and passes null for an unknown column;
     * the origin validation at SqliteEditor.java line 1004 stays in origin.
     */
    public static String buildRawPageSql(String table, List<String> columnNames, String whereSql,
                                         String sortColumn, boolean sortAscending, int page,
                                         int pageSize, String ridAlias, String rowIdAlias,
                                         List<String> identityColumns) {
        StringBuilder sql = new StringBuilder("SELECT ");
        if (ridAlias != null) {
            sql.append(RULES.quoteIdentifier(rowIdAlias))
                    .append(" AS ").append(RULES.quoteIdentifier(ridAlias)).append(", ");
        }
        sql.append("* FROM ").append(RULES.quoteIdentifier(table));
        if (!whereSql.isEmpty()) sql.append(" WHERE ").append(whereSql);
        sql.append(RULES.buildOrderBy(sortColumn, sortAscending,
                orderIdentity(ridAlias, identityColumns)));
        sql.append(" LIMIT ").append(pageSize).append(" OFFSET ").append(page * pageSize);
        return sql.toString();
    }

    /**
     * Builds the truncation-safe paged SELECT for one page.
     * De-typed from SqliteEditor.java lines 842-878: column metadata becomes a
     * name list and the filter becomes its SQL text. truncPrefix is the
     * caller's seed for the truncation alias; seed TRUNC_PREFIX to copy the
     * origin collision loop at lines 845-852. The collision loop stays here.
     */
    public static String buildSafePageSql(String table, List<String> columnNames, String whereSql,
                                          String sortColumn, boolean sortAscending, int page,
                                          int pageSize, String ridAlias, String rowIdAlias,
                                          List<String> identityColumns, String truncPrefix) {
        outer:
        while (true) {
            for (int i = 0; i < columnNames.size(); i++) {
                if (hasColumn(columnNames, truncPrefix + i)) {
                    truncPrefix += "_";
                    continue outer;
                }
            }
            break;
        }
        StringBuilder sql = new StringBuilder("SELECT ");
        if (ridAlias != null) {
            sql.append(RULES.quoteIdentifier(rowIdAlias))
                    .append(" AS ").append(RULES.quoteIdentifier(ridAlias)).append(", ");
        }
        for (int i = 0; i < columnNames.size(); i++) {
            if (i > 0) sql.append(", ");
            String qCol = RULES.quoteIdentifier(columnNames.get(i));
            sql.append("CASE WHEN typeof(").append(qCol).append(") = 'text' AND length(CAST(")
                    .append(qCol).append(" AS BLOB)) > ").append(PREVIEW_MAX_BYTES)
                    .append(" THEN substr(").append(qCol).append(", 1, ").append(PREVIEW_TEXT_CHARS).append(")")
                    .append(" WHEN typeof(").append(qCol).append(") = 'blob' AND length(")
                    .append(qCol).append(") > ").append(PREVIEW_MAX_BYTES)
                    .append(" THEN zeroblob(0) ELSE ").append(qCol).append(" END AS ").append(qCol);
            sql.append(", CASE WHEN (typeof(").append(qCol).append(") = 'text' OR typeof(")
                    .append(qCol).append(") = 'blob') AND length(CAST(").append(qCol)
                    .append(" AS BLOB)) > ").append(PREVIEW_MAX_BYTES)
                    .append(" THEN length(CAST(").append(qCol).append(" AS BLOB)) ELSE -1 END AS ")
                    .append(RULES.quoteIdentifier(truncPrefix + i));
        }
        sql.append(" FROM ").append(RULES.quoteIdentifier(table));
        if (!whereSql.isEmpty()) sql.append(" WHERE ").append(whereSql);
        sql.append(RULES.buildOrderBy(sortColumn, sortAscending,
                orderIdentity(ridAlias, identityColumns)));
        sql.append(" LIMIT ").append(pageSize).append(" OFFSET ").append(page * pageSize);
        return sql.toString();
    }

    /**
     * Picks the first unshadowed rowid alias candidate.
     * De-typed from SqliteEditor.java lines 540-553: column metadata becomes a
     * name list.
     */
    public static String chooseRowIdAlias(List<String> columnNames) {
        String[] candidates = {"rowid", "_rowid_", "oid"};
        for (String candidate : candidates) {
            boolean shadowed = false;
            for (String name : columnNames) {
                if (name.equalsIgnoreCase(candidate)) {
                    shadowed = true;
                    break;
                }
            }
            if (!shadowed) return candidate;
        }
        return null;
    }

    /**
     * Appends the WHERE clause that addresses one row.
     * De-typed from SqliteEditor.java lines 1494-1505. A null
     * primaryKeyColumnNames list is the rowid form and appends
     * WHERE rowIdAlias = ?. Any other list appends the composite IS ? chain.
     */
    public static void appendIdentityWhere(StringBuilder sql, String rowIdAlias,
                                           List<String> primaryKeyColumnNames) {
        if (primaryKeyColumnNames == null) {
            sql.append(" WHERE ").append(RULES.quoteIdentifier(rowIdAlias)).append(" = ?");
            return;
        }
        sql.append(" WHERE ");
        for (int i = 0; i < primaryKeyColumnNames.size(); i++) {
            if (i > 0) sql.append(" AND ");
            sql.append(RULES.quoteIdentifier(primaryKeyColumnNames.get(i)))
                    .append(" IS ?");
        }
    }

    /**
     * Binds the identity arguments for one row.
     * De-typed from SqliteEditor.java lines 1507-1514. A null
     * primaryKeyValues array is the rowid form and yields {rowId}.
     * The origin pad loop at lines 1509-1512 padded short value arrays to the
     * primary-key size with nulls. That pad is unreachable here because the
     * caller passes one value per primary-key column, so the loop is a plain
     * copy.
     */
    public static Object[] identityArguments(long rowId, Object[] primaryKeyValues) {
        if (primaryKeyValues == null) return new Object[]{rowId};
        Object[] values = new Object[primaryKeyValues.length];
        for (int i = 0; i < values.length; i++) {
            values[i] = primaryKeyValues[i];
        }
        return values;
    }

    /**
     * Builds the identity column list for the order clause.
     * De-typed from SqliteEditor.java lines 995-1002. The alias form wins when
     * ridAlias is set; otherwise the primary-key names feed the order clause.
     * SqlQueryRules.buildOrderBy quotes each name.
     */
    private static String[] orderIdentity(String ridAlias, List<String> identityColumns) {
        if (ridAlias != null) return new String[]{ridAlias};
        if (identityColumns == null) return new String[0];
        return identityColumns.toArray(new String[0]);
    }

    /**
     * Returns true when a column name exists, ignoring case.
     * De-typed from SqliteEditor.java lines 948-951.
     */
    private static boolean hasColumn(List<String> columnNames, String name) {
        for (String candidate : columnNames) {
            if (candidate.equalsIgnoreCase(name)) return true;
        }
        return false;
    }
}
