package io.github.abdurazaaqmohammed.domain.reader.library;

import java.util.Collections;
import java.util.List;

/**
 * One library index entry (metadata plus shelf flags and reading progress).
 * Collection flags are persisted through ReaderLibraryRepository setters and save().
 */
public final class LibraryEntry {
    public final String bookId;
    public String contentId = "";
    public BookInfo info;
    public boolean favorite;
    public int shelf = ReaderLibraryRepository.SHELF_NONE;
    public boolean removed;
    /** When true, this copy is shown separately instead of merged. */
    public boolean unmerged;
    /** Book ids of merged-away duplicate copies (scan-time only). */
    public List<String> duplicateBookIds = Collections.emptyList();
    /** Last-opened time from reading state; refreshed at scan time. */
    public long lastOpenedAt;
    /** Reading position unit from reading state; refreshed at scan time. */
    public int readUnit;
    /** Reading position fraction from reading state; refreshed at scan time. */
    public float readFraction;

    public LibraryEntry(String bookId) {
        this.bookId = bookId;
    }
}
