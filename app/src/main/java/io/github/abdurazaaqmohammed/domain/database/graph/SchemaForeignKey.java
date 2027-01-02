package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One explicit foreign-key constraint on a table. */
public final class SchemaForeignKey {

    public final int id;
    public final List<String> fromColumns;
    public final String toTable;
    public final List<String> toColumns;
    public final String onUpdate;
    public final String onDelete;

    public SchemaForeignKey(int id, List<String> fromColumns, String toTable,
                            List<String> toColumns, String onUpdate, String onDelete) {
        this.id = id;
        this.fromColumns = Collections.unmodifiableList(new ArrayList<>(fromColumns));
        this.toTable = toTable;
        this.toColumns = Collections.unmodifiableList(new ArrayList<>(toColumns));
        this.onUpdate = onUpdate == null ? "" : onUpdate;
        this.onDelete = onDelete == null ? "" : onDelete;
    }
}
