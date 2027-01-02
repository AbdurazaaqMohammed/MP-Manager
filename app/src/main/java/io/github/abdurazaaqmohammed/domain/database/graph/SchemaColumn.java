package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** One column of a table or view. */
public final class SchemaColumn {

    public final String name;
    public final String declaredType;
    public final boolean notNull;
    public final int primaryKeyOrder;
    public final String defaultValue;
    public final boolean unique;
    public final boolean foreignKey;

    public SchemaColumn(String name, String declaredType, boolean notNull,
                        int primaryKeyOrder, String defaultValue,
                        boolean unique, boolean foreignKey) {
        this.name = name;
        this.declaredType = declaredType == null ? "" : declaredType;
        this.notNull = notNull;
        this.primaryKeyOrder = primaryKeyOrder;
        this.defaultValue = defaultValue;
        this.unique = unique;
        this.foreignKey = foreignKey;
    }

    public boolean primaryKey() {
        return primaryKeyOrder > 0;
    }

    public String typeLabel() {
        String trimmed = declaredType.trim();
        if (trimmed.isEmpty()) return "ANY";
        return trimmed.toUpperCase(Locale.ROOT);
    }

    /** Labels shown on the graph card. */
    public List<String> indicators() {
        List<String> labels = new ArrayList<>(4);
        if (primaryKey()) labels.add("PK");
        if (foreignKey) labels.add("FK");
        if (notNull) labels.add("NOT NULL");
        if (unique) labels.add("UNIQUE");
        return Collections.unmodifiableList(labels);
    }
}
