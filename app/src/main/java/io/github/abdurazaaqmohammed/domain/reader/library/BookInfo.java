package io.github.abdurazaaqmohammed.domain.reader.library;

/** Immutable book metadata snapshot used by the library index and list. */
public final class BookInfo {
    public final String path;
    public final String title;
    public final String author;
    public final String series;
    public final float seriesIndex;
    /** Format enum name (for example "EPUB" or "PDF"), or null when unknown. */
    public final String format;
    public final long size;
    public final long modified;
    public final int unitCount;

    public BookInfo(String path, String title, String author, String series,
                    float seriesIndex, String format, long size, long modified,
                    int unitCount) {
        this.path = path == null ? "" : path;
        this.title = title == null ? "" : title;
        this.author = author == null ? "" : author;
        this.series = series == null ? "" : series;
        this.seriesIndex = seriesIndex;
        this.format = format;
        this.size = size;
        this.modified = modified;
        this.unitCount = unitCount;
    }
}
