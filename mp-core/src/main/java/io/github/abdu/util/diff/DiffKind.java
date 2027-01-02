package io.github.abdu.util.diff;

/**
 * Kind of a diff block. {@link #EQUAL} is never stored in a delta; it is used
 * by views that render full sequences.
 */
public enum DiffKind {
    EQUAL,
    INSERT,
    DELETE,
    CHANGE
}
