package io.github.abdurazaaqmohammed.domain.compare.arsc;

/** One added, removed, or changed resource-table leaf entry. */
public final class ArscComparedEntry {
    public enum Status { ADDED, REMOVED, CHANGED }

    public final String path;
    public final Status status;

    public ArscComparedEntry(String path, Status status) {
        this.path = path == null ? "" : path;
        this.status = status == null ? Status.CHANGED : status;
    }
}
