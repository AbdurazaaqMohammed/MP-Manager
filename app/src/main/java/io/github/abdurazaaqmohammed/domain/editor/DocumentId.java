package io.github.abdurazaaqmohammed.domain.editor;

import java.util.Objects;

/**
 * Opaque identity of one open document.
 * Value semantics: equals and hashCode use the value only.
 */
public final class DocumentId {

    private final String value;

    public DocumentId(String value) {
        this.value = Objects.requireNonNull(value, "value");
    }

    public String value() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof DocumentId && value.equals(((DocumentId) o).value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    @Override
    public String toString() {
        return value;
    }
}
