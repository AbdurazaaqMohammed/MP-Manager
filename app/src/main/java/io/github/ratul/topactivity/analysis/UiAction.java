package io.github.ratul.topactivity.analysis;

/**
 * Immutable accessibility action entry.
 */
public final class UiAction {

    public final int id;
    public final String label;
    public final String description;

    public UiAction(int id, String label, String description) {
        this.id = id;
        this.label = label == null ? "" : label;
        this.description = description == null ? "" : description;
    }
}
