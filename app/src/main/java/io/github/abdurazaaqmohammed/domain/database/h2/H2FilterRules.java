package io.github.abdurazaaqmohammed.domain.database.h2;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.database.SqlQueryRules;

/** Pure filter rules for the H2 editor (A2 row 20; absorbs the Column.binary decision, row 16). */
public final class H2FilterRules {

    private H2FilterRules() {
    }

    /**
     * Body verbatim from origin H2Editor.java:349-369. Column names and types
     * pass in as lists; the binary-exclusion guard from origin lines 355-357
     * lives here via {@link #binary(String)} (Column.binary, origin 110-114).
     * SqlNames.quote repaths to SqlQueryRules.quoteIdentifier (A2 row 22).
     */
    public static H2Filter buildFilter(List<String> columnNames, List<String> columnTypes,
                                       String filter) {
        if (filter == null || filter.trim().isEmpty() || columnNames.isEmpty()) {
            return new H2Filter("", new String[0]);
        }
        List<Integer> searchable = new ArrayList<>();
        for (int i = 0; i < columnNames.size(); i++) {
            if (!binary(columnTypes.get(i))) searchable.add(i);
        }
        if (searchable.isEmpty()) return new H2Filter("1=0", new String[0]);
        String pattern = "%" + filter.trim().replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
        StringBuilder sql = new StringBuilder();
        String[] args = new String[searchable.size()];
        for (int i = 0; i < searchable.size(); i++) {
            if (i > 0) sql.append(" OR ");
            sql.append("CAST(")
                    .append(SqlQueryRules.defaultInstance.quoteIdentifier(columnNames.get(searchable.get(i))))
                    .append(" AS VARCHAR) LIKE ? ESCAPE '\\'");
            args[i] = pattern;
        }
        return new H2Filter(sql.toString(), args);
    }

    /** Body verbatim from origin H2Editor.java:110-114 (Column.binary). */
    private static boolean binary(String type) {
        String upper = type.toUpperCase(Locale.ROOT);
        return upper.contains("BLOB") || upper.contains("BINARY")
                || upper.contains("VARBINARY") || upper.contains("RAW");
    }
}