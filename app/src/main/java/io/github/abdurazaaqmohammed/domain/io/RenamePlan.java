package io.github.abdurazaaqmohammed.domain.io;

/**
 * One rename row: the source item, its original name, and the result fields
 * that conflict resolution may mutate.
 * Relocated verbatim from util/io/RenameUtil.java:91-103.
 */
public class RenamePlan {
    public final Object item;
    public final String originalName;
    public String newName;
    public String error;
    public boolean noop;

    public RenamePlan(Object item, String originalName, String newName) {
        this.item = item;
        this.originalName = originalName;
        this.newName = newName;
    }
}