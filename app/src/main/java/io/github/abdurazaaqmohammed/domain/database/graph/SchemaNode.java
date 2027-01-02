package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** One table, view, virtual table, internal SQLite table, or sampled record. */
public final class SchemaNode {

    public final String name;
    public final String sql;
    public final boolean view;
    public final boolean virtual;
    public final boolean fts;
    public final boolean internal;
    public final boolean withoutRowId;
    public final boolean junction;
    public final List<SchemaColumn> columns;
    public final List<String> primaryKeyColumns;
    public final List<SchemaIndex> indexes;
    public final List<SchemaForeignKey> foreignKeys;
    /** True when this node represents one sampled row rather than a table/view. */
    public final boolean record;
    /** Display heading for the card. Schema nodes use their name. */
    public final String title;
    /** Underlying table name for record nodes; the node name otherwise. */
    public final String tableName;

    public SchemaNode(String name, String sql, boolean view, boolean virtual, boolean fts,
                      boolean internal, boolean withoutRowId, List<SchemaColumn> columns,
                      List<String> primaryKeyColumns, List<SchemaIndex> indexes,
                      List<SchemaForeignKey> foreignKeys) {
        this(name, sql, view, virtual, fts, internal, withoutRowId, columns,
                primaryKeyColumns, indexes, foreignKeys, false, name, name);
    }

    public SchemaNode(String name, String sql, boolean view, boolean virtual, boolean fts,
                      boolean internal, boolean withoutRowId, List<SchemaColumn> columns,
                      List<String> primaryKeyColumns, List<SchemaIndex> indexes,
                      List<SchemaForeignKey> foreignKeys, boolean record, String title,
                      String tableName) {
        this.name = name;
        this.sql = sql == null ? "" : sql;
        this.view = view;
        this.virtual = virtual;
        this.fts = fts;
        this.internal = internal;
        this.withoutRowId = withoutRowId;
        this.columns = Collections.unmodifiableList(new ArrayList<>(columns));
        this.primaryKeyColumns =
                Collections.unmodifiableList(new ArrayList<>(primaryKeyColumns));
        this.indexes = Collections.unmodifiableList(new ArrayList<>(indexes));
        this.foreignKeys = Collections.unmodifiableList(new ArrayList<>(foreignKeys));
        this.record = record;
        this.title = title == null || title.isEmpty() ? name : title;
        this.tableName = tableName == null || tableName.isEmpty() ? name : tableName;
        this.junction = !record && computeJunction(view, fts, internal, this.columns,
                this.primaryKeyColumns, this.foreignKeys);
    }

    private static boolean computeJunction(boolean view, boolean fts, boolean internal,
                                           List<SchemaColumn> columns,
                                           List<String> primaryKeyColumns,
                                           List<SchemaForeignKey> foreignKeys) {
        if (view || fts || internal || foreignKeys.size() < 2 || primaryKeyColumns.isEmpty()) {
            return false;
        }
        Set<String> fkColumns = new LinkedHashSet<>();
        for (SchemaForeignKey fk : foreignKeys) {
            for (String column : fk.fromColumns) {
                if (column != null) fkColumns.add(column.toLowerCase(Locale.ROOT));
            }
        }
        for (String pk : primaryKeyColumns) {
            if (!fkColumns.contains(pk.toLowerCase(Locale.ROOT))) return false;
        }
        return true;
    }

    /** Badge text for the graph card. */
    public String badge() {
        if (record) return "Row";
        if (fts) return "FTS";
        if (view) return "View";
        if (junction) return "Junction";
        return "Table";
    }

    public String displayTitle() {
        return title;
    }

    /** Name of the table or view this node describes or samples. */
    public String queryName() {
        return record ? tableName : name;
    }

    public SchemaColumn column(String columnName) {
        if (columnName == null) return null;
        for (SchemaColumn column : columns) {
            if (column.name.equals(columnName)) return column;
        }
        return null;
    }

    public boolean compositePrimaryKey() {
        return primaryKeyColumns.size() > 1;
    }
}
