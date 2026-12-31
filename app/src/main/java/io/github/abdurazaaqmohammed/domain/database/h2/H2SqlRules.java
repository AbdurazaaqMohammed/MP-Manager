package io.github.abdurazaaqmohammed.domain.database.h2;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.database.SqlQueryRules;

/** Pure SQL text rules for the H2 editor (A2 rows 18 and 21). */
public final class H2SqlRules {

    private H2SqlRules() {
    }

    /** Body verbatim from origin H2Editor.java:143-145; SqlNames.quote repaths to SqlQueryRules.quoteIdentifier (A2 row 22). */
    public static String qualified(String schema, String name) {
        return SqlQueryRules.defaultInstance.quoteIdentifier(schema)
                + "." + SqlQueryRules.defaultInstance.quoteIdentifier(name);
    }

    /** Body verbatim from origin H2Editor.java:465-472; SqlNames.quote repaths to SqlQueryRules.quoteIdentifier (A2 row 22). */
    public static String primaryKeyWhere(List<String> primaryKeyColumns) {
        StringBuilder sql = new StringBuilder();
        for (String column : primaryKeyColumns) {
            if (sql.length() > 0) sql.append(" AND ");
            sql.append(SqlQueryRules.defaultInstance.quoteIdentifier(column)).append(" = ?");
        }
        return sql.toString();
    }
}