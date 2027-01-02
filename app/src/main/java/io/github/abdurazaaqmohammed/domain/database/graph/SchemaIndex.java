package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One index defined on a table. */
public final class SchemaIndex {

    public final String name;
    public final boolean unique;
    public final boolean partial;
    public final String origin;
    public final List<String> columns;

    public SchemaIndex(String name, boolean unique, boolean partial,
                       String origin, List<String> columns) {
        this.name = name;
        this.unique = unique;
        this.partial = partial;
        this.origin = origin == null ? "" : origin;
        this.columns = Collections.unmodifiableList(new ArrayList<>(columns));
    }

    public String columnSummary() {
        if (columns.isEmpty()) return "(no columns)";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(columns.get(i));
        }
        return out.toString();
    }
}
