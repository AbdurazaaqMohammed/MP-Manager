package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Extracts a schema graph with lightweight read-only SQLite calls. */
public final class SchemaExtractor {

    private static final Pattern FTS_USING =
            Pattern.compile("\\bUSING\\s+FTS[345]?\\b", Pattern.CASE_INSENSITIVE);
    private static final Set<String> FTS_SHADOW_SUFFIXES = Set.of(
            "_data", "_idx", "_docsize", "_config", "_content",
            "_segments", "_segdir", "_stat");

    private SchemaExtractor() {
    }

    public static SchemaGraph extract(SchemaSource source) {
        List<RawObject> objects = readObjects(source);
        Set<String> ftsTables = new LinkedHashSet<>();
        for (RawObject object : objects) {
            if (!object.view && object.virtual && object.fts) ftsTables.add(object.name);
        }

        List<SchemaNode> nodes = new ArrayList<>();
        List<SchemaRelation> explicit = new ArrayList<>();
        for (RawObject object : objects) {
            boolean internal = isInternal(object.name, ftsTables);
            List<RawColumn> columns = readColumns(source, object.name);
            List<SchemaForeignKey> fks = object.view
                    ? Collections.emptyList() : readForeignKeys(source, object.name);
            List<SchemaIndex> indexes = object.view
                    ? Collections.emptyList() : readIndexes(source, object.name);

            Set<String> uniqueColumns = new LinkedHashSet<>();
            for (SchemaIndex index : indexes) {
                if (index.unique && index.columns.size() == 1) {
                    uniqueColumns.add(index.columns.get(0).toLowerCase(Locale.ROOT));
                }
            }
            Set<String> fkColumns = new LinkedHashSet<>();
            for (SchemaForeignKey fk : fks) {
                for (String column : fk.fromColumns) {
                    if (column != null) fkColumns.add(column.toLowerCase(Locale.ROOT));
                }
            }

            List<SchemaColumn> builtColumns = new ArrayList<>();
            List<RawPk> pk = new ArrayList<>();
            for (RawColumn column : columns) {
                String lower = column.name.toLowerCase(Locale.ROOT);
                builtColumns.add(new SchemaColumn(column.name, column.type, column.notNull,
                        column.pk, column.defaultValue, uniqueColumns.contains(lower),
                        fkColumns.contains(lower)));
                if (column.pk > 0) pk.add(new RawPk(column.pk, column.name));
            }
            pk.sort(Comparator.comparingInt(a -> a.order));
            List<String> pkNames = new ArrayList<>();
            for (RawPk key : pk) pkNames.add(key.name);

            String upper = object.sql.toUpperCase(Locale.ROOT);
            boolean withoutRowId = !object.view && upper.contains("WITHOUT ROWID");
            SchemaNode node = new SchemaNode(object.name, object.sql, object.view,
                    object.virtual, object.fts, internal, withoutRowId, builtColumns,
                    pkNames, indexes, fks);
            nodes.add(node);

            int fkOrder = 0;
            for (SchemaForeignKey fk : fks) {
                explicit.add(new SchemaRelation(
                        "fk:" + object.name + ":" + fk.id + ":" + fkOrder,
                        object.name, fk.fromColumns, fk.toTable, fk.toColumns, false,
                        fk.onUpdate, fk.onDelete));
                fkOrder++;
            }
        }

        List<SchemaRelation> relations = new ArrayList<>(explicit);
        relations.sort(Comparator.comparing((SchemaRelation r) -> r.from)
                .thenComparing(r -> r.id));
        relations.addAll(inferRelations(nodes));
        return new SchemaGraph(nodes, relations);
    }

    private static List<SchemaRelation> inferRelations(List<SchemaNode> nodes) {
        Map<String, SchemaNode> targets = new LinkedHashMap<>();
        for (SchemaNode node : nodes) {
            if (node.view || node.fts || node.internal) continue;
            if (node.primaryKeyColumns.size() == 1
                    && "id".equalsIgnoreCase(node.primaryKeyColumns.get(0))) {
                targets.put(node.name.toLowerCase(Locale.ROOT), node);
            }
        }
        List<SchemaRelation> inferred = new ArrayList<>();
        for (SchemaNode node : nodes) {
            if (node.view || node.fts || node.internal) continue;
            Set<String> explicitFk = new LinkedHashSet<>();
            for (SchemaForeignKey fk : node.foreignKeys) {
                for (String column : fk.fromColumns) {
                    if (column != null) explicitFk.add(column.toLowerCase(Locale.ROOT));
                }
            }
            for (SchemaColumn column : node.columns) {
                String lower = column.name.toLowerCase(Locale.ROOT);
                if (!lower.endsWith("_id") || lower.length() <= 3) continue;
                if (explicitFk.contains(lower)) continue;
                String base = lower.substring(0, lower.length() - 3);
                Set<SchemaNode> matches = new LinkedHashSet<>();
                for (String candidate : pluralCandidates(base)) {
                    SchemaNode target = targets.get(candidate);
                    if (target != null && target != node) matches.add(target);
                }
                if (matches.size() != 1) continue;
                SchemaNode target = matches.iterator().next();
                inferred.add(new SchemaRelation(
                        "infer:" + node.name + ":" + column.name + "->" + target.name,
                        node.name, Collections.singletonList(column.name), target.name,
                        Collections.singletonList(target.primaryKeyColumns.get(0)),
                        true, "", ""));
            }
        }
        inferred.sort(Comparator.comparing((SchemaRelation r) -> r.from)
                .thenComparing(r -> r.id));
        return inferred;
    }

    private static List<String> pluralCandidates(String base) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        out.add(base);
        out.add(base + "s");
        out.add(base + "es");
        if (base.endsWith("y") && base.length() > 1) {
            out.add(base.substring(0, base.length() - 1) + "ies");
        }
        return new ArrayList<>(out);
    }

    private static List<RawObject> readObjects(SchemaSource source) {
        List<RawObject> objects = new ArrayList<>();
        try (SchemaSource.Cursor c = source.query(
                "SELECT type, name, sql FROM sqlite_master"
                        + " WHERE type IN ('table','view')"
                        + " ORDER BY name COLLATE NOCASE, name")) {
            int typeIdx = c.columnIndex("type");
            int nameIdx = c.columnIndex("name");
            int sqlIdx = c.columnIndex("sql");
            while (c.moveToNext()) {
                String type = text(c, typeIdx);
                String name = text(c, nameIdx);
                if (name == null) continue;
                String sql = text(c, sqlIdx);
                String upper = sql.toUpperCase(Locale.ROOT);
                boolean view = "view".equalsIgnoreCase(type);
                boolean virtual = !view && upper.contains("CREATE VIRTUAL TABLE");
                boolean fts = virtual && FTS_USING.matcher(sql).find();
                objects.add(new RawObject(name, sql, view, virtual, fts));
            }
        }
        return objects;
    }

    private static List<RawColumn> readColumns(SchemaSource source, String table) {
        List<RawColumn> columns = new ArrayList<>();
        try (SchemaSource.Cursor c = source.query(
                "PRAGMA table_info(" + quoteIdentifier(table) + ")")) {
            int nameIdx = c.columnIndex("name");
            int typeIdx = c.columnIndex("type");
            int notNullIdx = c.columnIndex("notnull");
            int defaultIdx = c.columnIndex("dflt_value");
            int pkIdx = c.columnIndex("pk");
            while (c.moveToNext()) {
                String name = text(c, nameIdx);
                if (name == null) continue;
                columns.add(new RawColumn(name, text(c, typeIdx), integer(c, notNullIdx) != 0,
                        integer(c, pkIdx), text(c, defaultIdx)));
            }
        } catch (RuntimeException ignored) {
            // Keep the remaining schema available when one object is malformed.
        }
        return columns;
    }

    private static List<SchemaForeignKey> readForeignKeys(SchemaSource source, String table) {
        Map<Integer, FkGroup> groups = new LinkedHashMap<>();
        try (SchemaSource.Cursor c = source.query(
                "PRAGMA foreign_key_list(" + quoteIdentifier(table) + ")")) {
            int idIdx = c.columnIndex("id");
            int seqIdx = c.columnIndex("seq");
            int tableIdx = c.columnIndex("table");
            int fromIdx = c.columnIndex("from");
            int toIdx = c.columnIndex("to");
            int updateIdx = c.columnIndex("on_update");
            int deleteIdx = c.columnIndex("on_delete");
            while (c.moveToNext()) {
                int id = integer(c, idIdx);
                FkGroup group = groups.get(id);
                if (group == null) {
                    group = new FkGroup(text(c, tableIdx), text(c, updateIdx),
                            text(c, deleteIdx));
                    groups.put(id, group);
                }
                group.from.add(new SeqValue(integer(c, seqIdx), text(c, fromIdx)));
                group.to.add(new SeqValue(integer(c, seqIdx), text(c, toIdx)));
            }
        } catch (RuntimeException ignored) {
        }
        List<Integer> ids = new ArrayList<>(groups.keySet());
        Collections.sort(ids);
        List<SchemaForeignKey> out = new ArrayList<>();
        for (Integer id : ids) {
            FkGroup group = groups.get(id);
            List<String> from = ordered(group.from);
            List<String> to = ordered(group.to);
            if (from.isEmpty()) continue;
            out.add(new SchemaForeignKey(id, from, group.table, to, group.onUpdate,
                    group.onDelete));
        }
        return out;
    }

    private static List<String> ordered(List<SeqValue> values) {
        values.sort(Comparator.comparingInt(v -> v.seq));
        List<String> out = new ArrayList<>();
        for (SeqValue value : values) out.add(value.value);
        return out;
    }

    private static List<SchemaIndex> readIndexes(SchemaSource source, String table) {
        List<SchemaIndex> indexes = new ArrayList<>();
        List<RawIndex> list = new ArrayList<>();
        try (SchemaSource.Cursor c = source.query(
                "PRAGMA index_list(" + quoteIdentifier(table) + ")")) {
            int nameIdx = c.columnIndex("name");
            int uniqueIdx = c.columnIndex("unique");
            int originIdx = c.columnIndex("origin");
            int partialIdx = c.columnIndex("partial");
            while (c.moveToNext()) {
                String name = text(c, nameIdx);
                if (name == null) continue;
                list.add(new RawIndex(name, integer(c, uniqueIdx) != 0,
                        text(c, originIdx), integer(c, partialIdx) != 0));
            }
        } catch (RuntimeException ignored) {
            return indexes;
        }
        for (RawIndex raw : list) {
            indexes.add(new SchemaIndex(raw.name, raw.unique, raw.partial, raw.origin,
                    readIndexColumns(source, raw.name)));
        }
        return indexes;
    }

    private static List<String> readIndexColumns(SchemaSource source, String index) {
        List<SeqValue> values = new ArrayList<>();
        try (SchemaSource.Cursor c = source.query(
                "PRAGMA index_info(" + quoteIdentifier(index) + ")")) {
            int seqIdx = c.columnIndex("seqno");
            int nameIdx = c.columnIndex("name");
            while (c.moveToNext()) {
                String name = text(c, nameIdx);
                values.add(new SeqValue(integer(c, seqIdx),
                        name == null ? "(expression)" : name));
            }
        } catch (RuntimeException ignored) {
        }
        return ordered(values);
    }

    private static boolean isInternal(String name, Set<String> ftsTables) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.startsWith("sqlite_") || lower.equals("android_metadata")) return true;
        for (String fts : ftsTables) {
            String prefix = fts.toLowerCase(Locale.ROOT);
            if (lower.startsWith(prefix)) {
                String suffix = lower.substring(prefix.length());
                if (FTS_SHADOW_SUFFIXES.contains(suffix)) return true;
            }
        }
        return false;
    }

    private static String quoteIdentifier(String name) {
        return "\"" + name.replace("\"", "\"\"") + "\"";
    }

    private static String text(SchemaSource.Cursor cursor, int index) {
        if (index < 0 || cursor.isNull(index)) return null;
        return cursor.getString(index);
    }

    private static int integer(SchemaSource.Cursor cursor, int index) {
        if (index < 0 || cursor.isNull(index)) return 0;
        return cursor.getInt(index);
    }

    private static final class RawObject {
        final String name;
        final String sql;
        final boolean view;
        final boolean virtual;
        final boolean fts;

        RawObject(String name, String sql, boolean view, boolean virtual, boolean fts) {
            this.name = name;
            this.sql = sql;
            this.view = view;
            this.virtual = virtual;
            this.fts = fts;
        }
    }

    private static final class RawColumn {
        final String name;
        final String type;
        final boolean notNull;
        final int pk;
        final String defaultValue;

        RawColumn(String name, String type, boolean notNull, int pk, String defaultValue) {
            this.name = name;
            this.type = type;
            this.notNull = notNull;
            this.pk = pk;
            this.defaultValue = defaultValue;
        }
    }

    private static final class RawPk {
        final int order;
        final String name;

        RawPk(int order, String name) {
            this.order = order;
            this.name = name;
        }
    }

    private static final class RawIndex {
        final String name;
        final boolean unique;
        final String origin;
        final boolean partial;

        RawIndex(String name, boolean unique, String origin, boolean partial) {
            this.name = name;
            this.unique = unique;
            this.origin = origin;
            this.partial = partial;
        }
    }

    private static final class SeqValue {
        final int seq;
        final String value;

        SeqValue(int seq, String value) {
            this.seq = seq;
            this.value = value;
        }
    }

    private static final class FkGroup {
        final String table;
        final String onUpdate;
        final String onDelete;
        final List<SeqValue> from = new ArrayList<>();
        final List<SeqValue> to = new ArrayList<>();

        FkGroup(String table, String onUpdate, String onDelete) {
            this.table = table;
            this.onUpdate = onUpdate;
            this.onDelete = onDelete;
        }
    }
}
