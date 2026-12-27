package io.github.abdurazaaqmohammed.domain.compare.zip;

/** One entry row in an archive header comparison. */
public final class ZipDiffItem {
    public enum Status {
        MODIFIED(0, "M"),
        ADDED(1, "+"),
        REMOVED(2, "-");

        public final int order;
        public final String badge;

        Status(int order, String badge) {
            this.order = order;
            this.badge = badge;
        }
    }

    public final String fileName;
    public final Status status;
    public final long size1;
    public final long size2;

    public ZipDiffItem(String fileName, Status status, long size1, long size2) {
        this.fileName = fileName == null ? "" : fileName;
        this.status = status == null ? Status.MODIFIED : status;
        this.size1 = size1;
        this.size2 = size2;
    }
}
