package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Builds a bounded graph of real rows and their foreign-key links. Only
 * read-only SELECT queries with LIMIT are issued; the caller's connection
 * remains untouched.
 */
public final class RecordGraphBuilder {

    public static final int DEFAULT_MAX_NODES = 20;
    public static final int DEFAULT_MAX_EDGES = 32;
    public static final int DEFAULT_FOCUS_ROWS = 4;
    public static final int DEFAULT_CHILD_ROWS = 2;
    public static final int MAX_FIELD_CHARS = 200;
    private static final int LABEL_VALUE_CHARS = 20;

    /** Hard budgets for one sampled record graph. */
    public static final class Limits {
        public final int maxNodes;
        public final int maxEdges;
        public final int focusRows;

        public Limits(int maxNodes, int maxEdges, int focusRows) {
            this.maxNodes = Math.max(1, maxNodes);
            this.maxEdges = Math.max(0, maxEdges);
            this.focusRows = Math.max(1, focusRows);
        }

        public static Limits defaults() {
            return new Limits(DEFAULT_MAX_NODES, DEFAULT_MAX_EDGES, DEFAULT_FOCUS_ROWS);
        }
    }

    private RecordGraphBuilder() {
    }

    /** Tables that can be sampled: real, non-virtual, non-internal tables. */
    public static List<String> selectableTables(SchemaGraph schema) {
        List<String> out = new ArrayList<>();
        if (schema == null) return out;
        for (SchemaNode node : schema.nodes) {
            if (selectable(node)) out.add(node.name);
        }
        return out;
    }

    /** Picks the table with the richest explicit relationship footprint. */
    public static String defaultFocusTable(SchemaGraph schema) {
        if (schema == null) return null;
        String best = null;
        int bestScore = -1;
        for (SchemaNode node : schema.nodes) {
            if (!selectable(node)) continue;
            int outgoing = 0;
            int incoming = 0;
            for (SchemaRelation relation : schema.relations) {
                if (relation.inferred) continue;
                if (relation.from.equals(node.name)) outgoing++;
                if (relation.to.equals(node.name)) incoming++;
            }
            int score = outgoing * 100 + incoming * 10
                    + Math.min(node.columns.size(), 20);
            if (score > bestScore
                    || (score == bestScore && best != null
                    && node.name.compareToIgnoreCase(best) < 0)) {
                bestScore = score;
                best = node.name;
            }
        }
        return best;
    }

    public static SchemaGraph build(SchemaGraph schema, SchemaSource source, String focusTable) {
        return build(schema, source, focusTable, Limits.defaults());
    }

    public static SchemaGraph build(SchemaGraph schema, SchemaSource source, String focusTable,
                                    Limits limits) {
        if (schema == null) throw new IllegalArgumentException("schema == null");
        if (source == null) throw new IllegalArgumentException("source == null");
        SchemaNode focus = resolveFocus(schema, focusTable);
        if (focus == null || !selectable(focus)) {
            return new SchemaGraph(Collections.emptyList(), Collections.emptyList());
        }
        Limits effective = limits == null ? Limits.defaults() : limits;
        Builder builder = new Builder(schema, source, effective);
        builder.sample(focus);
        return new SchemaGraph(builder.nodes, builder.relations);
    }

    private static SchemaNode resolveFocus(SchemaGraph schema, String focusTable) {
        if (focusTable == null || focusTable.isEmpty()) return null;
        SchemaNode exact = schema.node(focusTable);
        if (exact != null) return exact;
        for (SchemaNode node : schema.nodes) {
            if (node.name.equalsIgnoreCase(focusTable)) return node;
        }
        return null;
    }

    private static boolean selectable(SchemaNode node) {
        return node != null && !node.record && !node.view && !node.virtual
                && !node.fts && !node.internal;
    }

    private static String quote(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    private static String literal(String value) {
        return "'" + value.replace("'", "''") + "'";
    }

    private static String fieldList(List<String> columns) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(columns.get(i));
        }
        return out.toString();
    }

    private static final class Row {
        final Map<String, String> values = new HashMap<>();

        String value(String column) {
            if (column == null) return null;
            return values.get(column.toLowerCase(Locale.ROOT));
        }
    }

    private static final class RecordRow {
        final SchemaNode table;
        final Row row;
        final String id;

        RecordRow(SchemaNode table, Row row, String id) {
            this.table = table;
            this.row = row;
            this.id = id;
        }
    }

    private static final class Builder {
        final SchemaGraph schema;
        final SchemaSource source;
        final Limits limits;
        final List<SchemaNode> nodes = new ArrayList<>();
        final List<SchemaRelation> relations = new ArrayList<>();
        final Map<String, SchemaNode> nodesById = new HashMap<>();
        final Map<String, Row> fetchCache = new HashMap<>();
        final Set<String> emptyFetches = new HashSet<>();
        int edgeSequence;
        int anonymousRows;

        Builder(SchemaGraph schema, SchemaSource source, Limits limits) {
            this.schema = schema;
            this.source = source;
            this.limits = limits;
        }

        void sample(SchemaNode focus) {
            List<Row> focusRows = focusRows(focus);
            List<RecordRow> sampled = new ArrayList<>();
            for (int i = 0; i < focusRows.size() && nodes.size() < limits.maxNodes; i++) {
                SchemaNode node = addRecord(focus, focusRows.get(i));
                if (node != null) sampled.add(new RecordRow(focus, focusRows.get(i), node.name));
            }
            for (RecordRow row : sampled) resolveParents(row);
            for (RecordRow row : sampled) {
                if (nodes.size() >= limits.maxNodes || relations.size() >= limits.maxEdges) break;
                resolveChildren(row);
            }
        }

        List<Row> focusRows(SchemaNode focus) {
            StringBuilder sql = new StringBuilder("SELECT * FROM ")
                    .append(quote(focus.name));
            if (!focus.primaryKeyColumns.isEmpty()) {
                sql.append(" ORDER BY ");
                for (int i = 0; i < focus.primaryKeyColumns.size(); i++) {
                    if (i > 0) sql.append(", ");
                    sql.append(quote(focus.primaryKeyColumns.get(i)));
                }
            }
            int limit = Math.min(limits.focusRows, limits.maxNodes);
            sql.append(" LIMIT ").append(limit);
            return queryRows(sql.toString(), limit);
        }

        void resolveParents(RecordRow child) {
            for (SchemaRelation relation : schema.relations) {
                if (relation.inferred || !relation.from.equals(child.table.name)) continue;
                if (relations.size() >= limits.maxEdges) return;
                SchemaNode target = schema.node(relation.to);
                if (!selectable(target)) continue;
                List<String> targetColumns = resolvedTargetColumns(relation, target);
                if (targetColumns == null) continue;
                List<String[]> conditions = new ArrayList<>();
                for (int i = 0; i < relation.fromColumns.size(); i++) {
                    String value = child.row.value(relation.fromColumns.get(i));
                    if (value == null) {
                        conditions = null;
                        break;
                    }
                    conditions.add(new String[]{targetColumns.get(i), value});
                }
                if (conditions == null || conditions.isEmpty()) continue;
                Row parentRow = fetchOne(target.name, conditions);
                if (parentRow == null) continue;
                SchemaNode parent = addRecord(target, parentRow);
                if (parent == null) continue;
                List<String> parentValues = new ArrayList<>();
                for (String[] condition : conditions) parentValues.add(condition[1]);
                addEdge(child.id, parent.name, relation.fromColumns, targetColumns,
                        assignmentLabel(relation.fromColumns, parentValues));
            }
        }

        void resolveChildren(RecordRow parent) {
            for (SchemaRelation relation : schema.relations) {
                if (relation.inferred || !relation.to.equals(parent.table.name)) continue;
                if (relation.from.equals(parent.table.name)) continue;
                if (relations.size() >= limits.maxEdges || nodes.size() >= limits.maxNodes) {
                    return;
                }
                SchemaNode child = schema.node(relation.from);
                if (!selectable(child)) continue;
                List<String> sourceColumns = relation.fromColumns;
                List<String> parentColumns = resolvedTargetColumns(relation, parent.table);
                if (parentColumns == null || parentColumns.size() != sourceColumns.size()) {
                    continue;
                }
                List<String[]> conditions = new ArrayList<>();
                for (int i = 0; i < parentColumns.size(); i++) {
                    String value = parent.row.value(parentColumns.get(i));
                    if (value == null) {
                        conditions = null;
                        break;
                    }
                    conditions.add(new String[]{sourceColumns.get(i), value});
                }
                if (conditions == null || conditions.isEmpty()) continue;
                String sql = selectSql(child.name, conditions)
                        + " LIMIT " + DEFAULT_CHILD_ROWS;
                List<Row> childRows = queryRows(sql, DEFAULT_CHILD_ROWS);
                for (Row row : childRows) {
                    if (relations.size() >= limits.maxEdges || nodes.size() >= limits.maxNodes) {
                        return;
                    }
                    SchemaNode childNode = addRecord(child, row);
                    if (childNode == null) continue;
                    List<String> values = new ArrayList<>();
                    for (String column : sourceColumns) values.add(row.value(column));
                    addEdge(childNode.name, parent.id, sourceColumns, parentColumns,
                            assignmentLabel(sourceColumns, values));
                }
            }
        }

        List<String> resolvedTargetColumns(SchemaRelation relation, SchemaNode target) {
            if (relation.fromColumns.isEmpty()) return null;
            if (relation.toColumns.size() == relation.fromColumns.size()) {
                boolean complete = true;
                for (String column : relation.toColumns) {
                    if (column == null || column.isEmpty()) {
                        complete = false;
                        break;
                    }
                }
                if (complete) return relation.toColumns;
            }
            if (target.primaryKeyColumns.size() == relation.fromColumns.size()) {
                return target.primaryKeyColumns;
            }
            return null;
        }

        Row fetchOne(String table, List<String[]> conditions) {
            String sql = selectSql(table, conditions) + " LIMIT 1";
            if (emptyFetches.contains(sql)) return null;
            if (fetchCache.containsKey(sql)) return fetchCache.get(sql);
            List<Row> rows = queryRows(sql, 1);
            if (rows.isEmpty()) {
                emptyFetches.add(sql);
                return null;
            }
            Row row = rows.get(0);
            fetchCache.put(sql, row);
            return row;
        }

        String selectSql(String table, List<String[]> conditions) {
            StringBuilder sql = new StringBuilder("SELECT * FROM ").append(quote(table));
            sql.append(" WHERE ");
            for (int i = 0; i < conditions.size(); i++) {
                if (i > 0) sql.append(" AND ");
                sql.append(quote(conditions.get(i)[0])).append(" = ")
                        .append(literal(conditions.get(i)[1]));
            }
            return sql.toString();
        }

        List<Row> queryRows(String sql, int limit) {
            List<Row> rows = new ArrayList<>();
            try (SchemaSource.Cursor cursor = source.query(sql)) {
                int count = cursor.columnCount();
                String[] names = new String[count];
                for (int i = 0; i < count; i++) {
                    String name = cursor.columnName(i);
                    names[i] = name == null ? "" : name.toLowerCase(Locale.ROOT);
                }
                while (rows.size() < limit && cursor.moveToNext()) {
                    Row row = new Row();
                    for (int i = 0; i < count; i++) {
                        try {
                            if (cursor.isNull(i)) {
                                row.values.put(names[i], null);
                            } else {
                                row.values.put(names[i], cursor.getString(i));
                            }
                        } catch (RuntimeException ignored) {
                            row.values.put(names[i], "<unreadable>");
                        }
                    }
                    rows.add(row);
                }
            } catch (RuntimeException ignored) {
                // Keep the records sampled so far rather than failing the page.
            }
            return rows;
        }

        SchemaNode addRecord(SchemaNode table, Row row) {
            List<String> keyValues = new ArrayList<>();
            boolean hasKey = !table.primaryKeyColumns.isEmpty();
            for (String column : table.primaryKeyColumns) {
                String value = row.value(column);
                if (value == null) hasKey = false;
                keyValues.add(value);
            }
            String id;
            String keyText;
            if (hasKey) {
                id = "record:" + table.name + ":" + encodeKey(table.primaryKeyColumns,
                        keyValues);
                keyText = fieldList(keyValues);
            } else {
                id = "record:" + table.name + ":row" + (++anonymousRows);
                keyText = "row " + anonymousRows;
            }
            SchemaNode existing = nodesById.get(id);
            if (existing != null) return existing;
            if (nodes.size() >= limits.maxNodes) return null;
            String title = table.name + " #" + GraphMetrics.truncate(keyText, 24);
            List<SchemaColumn> fields = orderedFields(table, row);
            SchemaNode node = new SchemaNode(id, "", false, false, false, false, false,
                    fields, table.primaryKeyColumns, Collections.emptyList(),
                    Collections.emptyList(), true, title, table.name);
            nodes.add(node);
            nodesById.put(id, node);
            return node;
        }

        List<SchemaColumn> orderedFields(SchemaNode table, Row row) {
            List<SchemaColumn> fields = new ArrayList<>();
            for (int rank = 0; rank < 3; rank++) {
                for (SchemaColumn column : table.columns) {
                    if (fieldRank(column) != rank) continue;
                    fields.add(new SchemaColumn(column.name, "", false, 0, null, false,
                            false, formatValue(row.value(column.name))));
                }
            }
            return fields;
        }

        int fieldRank(SchemaColumn column) {
            if (column.primaryKey() || column.foreignKey) return 2;
            String type = column.typeLabel();
            boolean text = type.contains("CHAR") || type.contains("TEXT")
                    || type.contains("CLOB") || type.contains("JSON");
            return text ? 0 : 1;
        }

        String formatValue(String raw) {
            if (raw == null) return "NULL";
            StringBuilder out = new StringBuilder(raw.length());
            for (int i = 0; i < raw.length(); i++) {
                char c = raw.charAt(i);
                out.append(c < 0x20 ? ' ' : c);
            }
            return GraphMetrics.truncate(out.toString(), MAX_FIELD_CHARS);
        }

        String encodeKey(List<String> columns, List<String> values) {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < values.size(); i++) {
                if (i > 0) out.append(';');
                String column = i < columns.size() ? columns.get(i) : "";
                String value = values.get(i) == null ? "" : values.get(i);
                out.append(column.length()).append(':').append(column)
                        .append('=').append(value.length()).append(':').append(value);
            }
            return out.toString();
        }

        String assignmentLabel(List<String> columns, List<String> values) {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < columns.size(); i++) {
                if (i > 0) out.append(", ");
                out.append(columns.get(i)).append(" = ");
                String value = i < values.size() ? values.get(i) : null;
                out.append(value == null ? "NULL"
                        : GraphMetrics.truncate(value, LABEL_VALUE_CHARS));
            }
            return out.toString();
        }

        void addEdge(String from, String to, List<String> fromColumns,
                     List<String> toColumns, String label) {
            if (relations.size() >= limits.maxEdges) return;
            relations.add(new SchemaRelation("record-link:" + (edgeSequence++),
                    from, fromColumns, to, toColumns, false, "", "", label));
        }
    }
}
