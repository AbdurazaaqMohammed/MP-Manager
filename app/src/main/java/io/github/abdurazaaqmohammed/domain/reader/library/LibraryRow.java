package io.github.abdurazaaqmohammed.domain.reader.library;

/** One presentable library row: either a group header or a book. */
public final class LibraryRow {
    /** Non-null for headers ("" = no author/series sentinel). */
    public final String header;
    /** Non-null for books, null for headers. */
    public final LibraryEntry entry;

    public LibraryRow(String header, LibraryEntry entry) {
        this.header = header;
        this.entry = entry;
    }

    public boolean isHeader() {
        return entry == null;
    }
}
