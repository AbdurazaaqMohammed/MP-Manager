package io.github.abdurazaaqmohammed.domain.reader.library;

import java.io.File;
import java.util.List;
import java.util.Map;

/**
 * Repository port for the book library index, shelf collections, scanning,
 * metadata extraction and list presentation.
 */
public interface ReaderLibraryRepository {

    int SHELF_NONE = 0;
    int SHELF_TO_READ = 1;
    int SHELF_READ = 2;

    /** Snapshot map of all indexed entries in insertion order (copies). */
    Map<String, LibraryEntry> entries();

    LibraryEntry byBookId(String bookId);

    LibraryEntry byContentId(String contentId);

    /** Insert or replace cached metadata for file, preserving collection flags. */
    LibraryEntry put(File file, BookInfo info);

    void setFavorite(String bookId, boolean favorite);

    void setShelf(String bookId, int shelf);

    void setRemoved(String bookId, boolean removed);

    void setUnmerged(String bookId, boolean unmerged);

    /** Reload the index from disk into memory. */
    void load();

    /** Persist all in-memory index entries to disk. */
    void save();

    /**
     * Recursively scan root folders, merging cached metadata, collection flags,
     * duplicate copies and reading positions. Does not persist to disk until save().
     */
    LibraryScanResult scan(List<File> roots);

    /** Refresh lastOpenedAt/readUnit/readFraction on the given entries in place. */
    void attachStates(List<LibraryEntry> entries);

    /**
     * Filter, sort and group entries into header/book rows.
     * Returned book rows reference the same LibraryEntry instances as the input list.
     *
     * @param formatFilter format enum name (for example "EPUB") or null/empty for all formats
     */
    List<LibraryRow> present(List<LibraryEntry> entries, LibrarySort sort,
                             LibraryGroupBy groupBy, LibraryShelfFilter shelfFilter,
                             String formatFilter, String query);

    /** Extract bounded metadata for one book file. */
    BookInfo extractMetadata(File file);
}
