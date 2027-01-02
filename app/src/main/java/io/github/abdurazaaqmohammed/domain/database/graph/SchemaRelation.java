package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One relation edge from a referencing node to a referenced node. */
public final class SchemaRelation {

    public final String id;
    public final String from;
    public final List<String> fromColumns;
    public final String to;
    public final List<String> toColumns;
    public final boolean inferred;
    public final String onUpdate;
    public final String onDelete;
    /** Optional label override; null falls back to {@link #columnLabel()}. */
    public final String displayLabel;

    public SchemaRelation(String id, String from, List<String> fromColumns,
                          String to, List<String> toColumns, boolean inferred,
                          String onUpdate, String onDelete) {
        this(id, from, fromColumns, to, toColumns, inferred, onUpdate, onDelete, null);
    }

    public SchemaRelation(String id, String from, List<String> fromColumns,
                          String to, List<String> toColumns, boolean inferred,
                          String onUpdate, String onDelete, String displayLabel) {
        this.id = id;
        this.from = from;
        this.fromColumns = Collections.unmodifiableList(new ArrayList<>(fromColumns));
        this.to = to;
        this.toColumns = Collections.unmodifiableList(new ArrayList<>(toColumns));
        this.inferred = inferred;
        this.onUpdate = onUpdate == null ? "" : onUpdate;
        this.onDelete = onDelete == null ? "" : onDelete;
        this.displayLabel = displayLabel;
    }

    public String columnLabel() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < fromColumns.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(fromColumns.get(i));
        }
        if (!fromColumns.isEmpty() && !toColumns.isEmpty()) out.append(" \u2192 ");
        for (int i = 0; i < toColumns.size(); i++) {
            if (i > 0) out.append(", ");
            if (toColumns.get(i) != null && !toColumns.get(i).isEmpty()) {
                out.append(toColumns.get(i));
            }
        }
        return out.toString();
    }

    /** Text shown on the edge label pill. */
    public String edgeLabel() {
        if (displayLabel != null && !displayLabel.isEmpty()) return displayLabel;
        return columnLabel();
    }
}
