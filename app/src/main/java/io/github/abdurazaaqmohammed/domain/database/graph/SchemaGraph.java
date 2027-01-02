package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable extracted schema graph or sampled record graph. */
public final class SchemaGraph {

    public final List<SchemaNode> nodes;
    public final List<SchemaRelation> relations;
    private final Map<String, SchemaNode> byName;

    public SchemaGraph(List<SchemaNode> nodes, List<SchemaRelation> relations) {
        this.nodes = Collections.unmodifiableList(new ArrayList<>(nodes));
        this.relations = Collections.unmodifiableList(new ArrayList<>(relations));
        Map<String, SchemaNode> map = new LinkedHashMap<>();
        for (SchemaNode node : this.nodes) map.put(node.name, node);
        this.byName = Collections.unmodifiableMap(map);
    }

    public SchemaNode node(String name) {
        return byName.get(name);
    }

    public boolean isRecordGraph() {
        for (SchemaNode node : nodes) {
            if (node.record) return true;
        }
        return false;
    }

    public SchemaGraph visible(boolean showViews, boolean showInternal) {
        List<SchemaNode> kept = new ArrayList<>();
        for (SchemaNode node : nodes) {
            if (node.view && !showViews) continue;
            if (node.internal && !showInternal) continue;
            kept.add(node);
        }
        List<SchemaRelation> edges = new ArrayList<>();
        for (SchemaRelation relation : relations) {
            if (byName.containsKey(relation.from) && byName.containsKey(relation.to)
                    && kept.contains(byName.get(relation.from))
                    && kept.contains(byName.get(relation.to))) {
                edges.add(relation);
            }
        }
        return new SchemaGraph(kept, edges);
    }

    /** Keeps nodes whose name, display title, columns, or record values match. */
    public SchemaGraph filter(String query) {
        if (query == null) return this;
        String needle = query.trim().toLowerCase(java.util.Locale.ROOT);
        if (needle.isEmpty()) return this;
        java.util.Set<String> kept = new java.util.LinkedHashSet<>();
        for (SchemaNode node : nodes) {
            boolean match = node.name.toLowerCase(java.util.Locale.ROOT).contains(needle)
                    || node.title.toLowerCase(java.util.Locale.ROOT).contains(needle)
                    || node.tableName.toLowerCase(java.util.Locale.ROOT).contains(needle);
            if (!match) {
                for (SchemaColumn column : node.columns) {
                    if (column.name.toLowerCase(java.util.Locale.ROOT).contains(needle)
                            || (column.value != null
                            && column.value.toLowerCase(java.util.Locale.ROOT).contains(needle))) {
                        match = true;
                        break;
                    }
                }
            }
            if (match) kept.add(node.name);
        }
        List<SchemaNode> keptNodes = new ArrayList<>();
        for (SchemaNode node : nodes) {
            if (kept.contains(node.name)) keptNodes.add(node);
        }
        List<SchemaRelation> keptRelations = new ArrayList<>();
        for (SchemaRelation relation : relations) {
            if (kept.contains(relation.from) && kept.contains(relation.to)) {
                keptRelations.add(relation);
            }
        }
        return new SchemaGraph(keptNodes, keptRelations);
    }

    public int inferredRelationCount() {
        int count = 0;
        for (SchemaRelation relation : relations) {
            if (relation.inferred) count++;
        }
        return count;
    }
}
