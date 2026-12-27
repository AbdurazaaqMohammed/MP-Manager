package io.github.abdurazaaqmohammed.domain.reader.library;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-book reading state: last position, bookmarks and quotes.
 * Field names and mutability mirror the legacy store DTO so callers can
 * update lists in place and persist through the repository.
 */
public final class BookState {
    public int unit = 0;
    public float fraction = 0f;
    public long lastOpenedAt = 0L;
    public final List<Bookmark> bookmarks = new ArrayList<>();
    public final List<Quote> quotes = new ArrayList<>();

    public BookState() {
    }
}
