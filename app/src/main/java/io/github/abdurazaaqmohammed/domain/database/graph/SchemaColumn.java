package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** One column of a table or view, or one displayed field of a sampled record. */
public final class SchemaColumn {

    public final String name;
    public final String declaredType;
    public final boolean notNull;
    public final int primaryKeyOrder;
    public final String defaultValue;
    public final boolean unique;
    public final boolean foreignKey;
    /** Non-null only for record fields: the formatted cell value from the sampled row. */
    public final String value;

    public SchemaColumn(String name, String declaredType, boolean notNull,
                        int primaryKeyOrder, String defaultValue,
                        boolean unique, boolean foreignKey) {
        this(name, declaredType, notNull, primaryKeyOrder, defaultValue, unique,
                foreignKey, null);
    }

    public SchemaColumn(String name, String declaredType, boolean notNull,
                        int primaryKeyOrder, String defaultValue,
                        boolean unique, boolean foreignKey, String value) {
        this.name = name;
        this.declaredType = declaredType == null ? "" : declaredType;
        this.notNull = notNull;
        this.primaryKeyOrder = primaryKeyOrder;
        this.defaultValue = defaultValue;
        this.unique = unique;
        this.foreignKey = foreignKey;
        this.value = value;
    }

    public boolean primaryKey() {
        return primaryKeyOrder > 0;
    }

    public boolean recordField() {
        return value != null;
    }

    public String typeLabel() {
        String trimmed = declaredType.trim();
        if (trimmed.isEmpty()) return "ANY";
        return trimmed.toUpperCase(Locale.ROOT);
    }

    /** Schema type label, or the record cell value for record fields. */
    public String displayValue() {
        return value != null ? value : typeLabel();
    }

    /** Labels shown on the graph card. */
    public List<String> indicators() {
        if (value != null) return Collections.emptyList();
        List<String> labels = new ArrayList<>(4);
        if (primaryKey()) labels.add("PK");
        if (foreignKey) labels.add("FK");
        if (notNull) labels.add("NOT NULL");
        if (unique) labels.add("UNIQUE");
        return Collections.unmodifiableList(labels);
    }
}
