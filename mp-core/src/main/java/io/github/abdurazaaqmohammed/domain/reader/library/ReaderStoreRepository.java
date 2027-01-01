package io.github.abdurazaaqmohammed.domain.reader.library;

import java.io.File;
import java.io.IOException;

/**
 * Repository port for per-book reading progress, bookmarks and quotes.
 * Implementations delegate to the existing reader state store format.
 */
public interface ReaderStoreRepository {

    /** Stable id from path, size and modification time. */
    String bookId(File file);

    /** Content-hash alias id, or null when unreadable. */
    String contentId(File file);

    /** Primary state file for a book under the store directory. */
    File stateFile(File book);

    /** Load state by path id first, then content alias; fresh state when never saved. */
    BookState load(File book);

    /** Persist state (stamps lastOpenedAt and writes both path and content alias ids). */
    void save(File book, BookState state);

    /** Read a state file directly, or null when missing/empty/unreadable. */
    BookState read(File file);

    /** Write a state file directly using the repository format. */
    void write(File file, BookState state);

    /** Load, update unit/fraction and persist; returns the saved state. */
    BookState updatePosition(File book, int unit, float fraction);

    /** Load, append bookmark and persist; returns the saved state. */
    BookState addBookmark(File book, Bookmark bookmark);

    /** Load, replace bookmark at index (when valid) and persist; returns the saved state. */
    BookState updateBookmark(File book, int index, Bookmark bookmark);

    /** Load, remove bookmark at index (when valid) and persist; returns the saved state. */
    BookState removeBookmark(File book, int index);

    /** Load, append quote and persist; returns the saved state. */
    BookState addQuote(File book, Quote quote);

    /** Load, remove quote at index (when valid) and persist; returns the saved state. */
    BookState removeQuote(File book, int index);

    /** Read bounded UTF-8 text from a file. */
    String readTextFile(File file, long maxBytes) throws IOException;

    /** Delete a file tree recursively (Android runtime only). */
    void deleteTree(File file);

    /** Reads up to maxBytes from the start of a file (pure storage read, never exposes streams to UI). */
    byte[] readHead(java.io.File file, int maxBytes) throws java.io.IOException;

    /** Reads all bytes of a small file such as chapter HTML. */
    byte[] readBytes(java.io.File file) throws java.io.IOException;

    /**
     * Writes UTF-8 content to a .part file and atomically renames it to target when target is absent.
     * Returns target on success (or if already present), null when rename fails so callers can fall back.
     */
    java.io.File writeUtf8VariantIfAbsent(java.io.File target, String content) throws java.io.IOException;
}
