package io.github.abdurazaaqmohammed.domain.database;

import java.util.Locale;

/**
 * Pure column-label rules for the SQLite viewer Structure tab.
 *
 * <p>Every method here is a string operation only. No Android types appear in
 * this file, so the rules stay unit-testable. Column objects stay in the
 * origin and delegate to these statics.</p>
 */
public final class SqliteColumnRules {

    private SqliteColumnRules() {
    }

    /**
     * SQLite treats only an exact INTEGER PRIMARY KEY as the rowid alias.
     * De-typed from SqliteEditor.java lines 329-332: the column becomes a
     * declared type and a primary-key index.
     */
    public static boolean isIntegerPrimaryKey(String declaredType, int primaryKey) {
        return primaryKey == 1 && "INTEGER".equalsIgnoreCase(declaredType.trim());
    }

    /**
     * Returns the uppercase type label. An empty declared type yields "ANY".
     * The caller passes the normalized declared type of the column.
     * Moved from SqliteEditor.java lines 334-337. Body is verbatim.
     */
    public static String typeLabel(String declaredType) {
        if (declaredType.isEmpty()) return "ANY";
        return declaredType.toUpperCase(Locale.ROOT);
    }

    /**
     * Returns true when the type label contains BLOB.
     * De-typed from SqliteEditor.java lines 339-341.
     */
    public static boolean isBlobType(String declaredType) {
        return typeLabel(declaredType).contains("BLOB");
    }

    /**
     * Renders the full column description with the separator used by the
     * viewer grid.
     * Moved from SqliteEditor.java lines 343-350. Body is verbatim.
     */
    public static String describe(String declaredType, int primaryKey, boolean notNull,
                                  boolean generated, String defaultValue) {
        StringBuilder sb = new StringBuilder(typeLabel(declaredType));
        if (primaryKey > 0) sb.append(" · PRIMARY KEY");
        if (notNull) sb.append(" · NOT NULL");
        if (generated) sb.append(" · GENERATED");
        if (defaultValue != null) sb.append(" · DEFAULT ").append(defaultValue);
        return sb.toString();
    }

    /**
     * Renders the constraint-only description for the Structure tab's own
     * Type column. An empty result yields the em dash placeholder.
     * Moved from SqliteEditor.java lines 352-369. Body is verbatim.
     */
    public static String constraints(int primaryKey, boolean notNull, boolean generated,
                                     String defaultValue) {
        StringBuilder sb = new StringBuilder();
        if (primaryKey > 0) sb.append("PRIMARY KEY");
        if (notNull) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("NOT NULL");
        }
        if (generated) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("GENERATED");
        }
        if (defaultValue != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("DEFAULT ").append(defaultValue);
        }
        return sb.length() == 0 ? "\u2014" : sb.toString();
    }
}
