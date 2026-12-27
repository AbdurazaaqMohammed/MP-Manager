package io.github.abdurazaaqmohammed.data.reader.store;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.library.BookInfo;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryEntry;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryGroupBy;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryRow;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryScanResult;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryShelfFilter;
import io.github.abdurazaaqmohammed.domain.reader.library.LibrarySort;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository;
import io.github.abdurazaaqmohammed.feature.reader.ReaderLibraryScanner;
import io.github.abdurazaaqmohammed.feature.reader.ReaderLibraryStore;
import io.github.abdurazaaqmohammed.feature.reader.ReaderMetadata;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;

/**
 * Library index + scanner adapter delegating to ReaderLibraryStore,
 * ReaderLibraryScanner and ReaderMetadata with unchanged persistence format.
 */
public final class ReaderLibraryRepositoryImpl implements ReaderLibraryRepository {

    private final File libraryDir;
    private final java.util.IdentityHashMap<LibraryEntry, ReaderLibraryStore.Entry> presentEntryCache = new java.util.IdentityHashMap<>();
    private final ReaderStore states;
    private final ReaderLibraryStore library;

    /** Composition root / Android entry point: filesDir/reader-library and filesDir/reader-store. */
    public ReaderLibraryRepositoryImpl(Context context) {
        this(new File(context.getFilesDir(), "reader-library"),
                new File(context.getFilesDir(), "reader-store"));
    }

    /** Explicit directories entry point (pure-JVM unit-test friendly). */
    public ReaderLibraryRepositoryImpl(File libraryDir, File storeDir) {
        this.libraryDir = libraryDir;
        this.states = new ReaderStore(storeDir);
        this.library = new ReaderLibraryStore(libraryDir);
    }

    @Override
    public Map<String, LibraryEntry> entries() {
        Map<String, LibraryEntry> out = new LinkedHashMap<>();
        for (Map.Entry<String, ReaderLibraryStore.Entry> e : library.entries().entrySet()) {
            out.put(e.getKey(), toDomainEntry(e.getValue()));
        }
        return out;
    }

    @Override
    public LibraryEntry byBookId(String bookId) {
        return toDomainEntry(library.byBookId(bookId));
    }

    @Override
    public LibraryEntry byContentId(String contentId) {
        return toDomainEntry(library.byContentId(contentId));
    }

    @Override
    public LibraryEntry put(File file, BookInfo info) {
        return toDomainEntry(library.put(states, file, toStoreInfo(info)));
    }

    @Override
    public void setFavorite(String bookId, boolean favorite) {
        library.setFavorite(bookId, favorite);
    }

    @Override
    public void setShelf(String bookId, int shelf) {
        library.setShelf(bookId, shelf);
    }

    @Override
    public void setRemoved(String bookId, boolean removed) {
        library.setRemoved(bookId, removed);
    }

    @Override
    public void setUnmerged(String bookId, boolean unmerged) {
        library.setUnmerged(bookId, unmerged);
    }

    @Override
    public void load() {
        library.load();
    }

    @Override
    public void save() {
        library.save();
    }

    @Override
    public LibraryScanResult scan(List<File> roots) {
        List<File> safeRoots = roots == null ? Collections.<File>emptyList() : roots;
        ReaderLibraryScanner.ScanOutcome outcome =
                ReaderLibraryScanner.scan(safeRoots, states, library, states);
        List<LibraryEntry> entries = new ArrayList<>(outcome.entries.size());
        for (ReaderLibraryStore.Entry entry : outcome.entries) {
            LibraryEntry mapped = toDomainEntry(entry);
            if (mapped != null) entries.add(mapped);
        }
        return new LibraryScanResult(entries, outcome.skippedFiles);
    }

    @Override
    public void attachStates(List<LibraryEntry> entries) {
        if (entries == null || entries.isEmpty()) return;
        List<LibraryEntry> nonNull = new ArrayList<>(entries.size());
        for (LibraryEntry entry : entries) {
            if (entry != null) nonNull.add(entry);
        }
        List<ReaderLibraryStore.Entry> storeList = toStoreEntryList(nonNull, null);
        ReaderLibraryScanner.attachStates(storeList, states);
        for (int i = 0; i < nonNull.size() && i < storeList.size(); i++) {
            ReaderLibraryStore.Entry se = storeList.get(i);
            LibraryEntry de = nonNull.get(i);
            de.lastOpenedAt = se.lastOpenedAt;
            de.readUnit = se.readUnit;
            de.readFraction = se.readFraction;
        }
    }

    @Override
    public List<LibraryRow> present(List<LibraryEntry> entries, LibrarySort sort,
                                    LibraryGroupBy groupBy, LibraryShelfFilter shelfFilter,
                                    String formatFilter, String query) {
        IdentityHashMap<ReaderLibraryStore.Entry, LibraryEntry> backMap = new IdentityHashMap<>();
        List<ReaderLibraryStore.Entry> storeList = toStoreEntryList(entries, backMap);
        List<ReaderLibraryScanner.Row> rows = ReaderLibraryScanner.present(
                storeList, toStoreSort(sort), toStoreGroupBy(groupBy),
                toStoreShelfFilter(shelfFilter), parseFormat(formatFilter), query);
        List<LibraryRow> result = new ArrayList<>(rows.size());
        for (ReaderLibraryScanner.Row row : rows) {
            if (row.isHeader()) {
                result.add(new LibraryRow(row.header, null));
            } else {
                LibraryEntry original = backMap.get(row.entry);
                result.add(new LibraryRow(null,
                        original != null ? original : toDomainEntry(row.entry)));
            }
        }
        return result;
    }

    @Override
    public BookInfo extractMetadata(File file) {
        return toDomainInfo(ReaderMetadata.extract(file));
    }

    /**
     * Converts domain entries into detached ReaderLibraryStore.Entry objects for
     * pure presentation/attach helpers without mutating the real index or disk.
     * Entry creation goes through ReaderLibraryStore.put on a throwaway in-memory
     * store that is never saved and whose scratch directory never exists on disk.
     */
    private List<ReaderLibraryStore.Entry> toStoreEntryList(List<LibraryEntry> source,
                                                            IdentityHashMap<ReaderLibraryStore.Entry, LibraryEntry> backMap) {
        List<ReaderLibraryStore.Entry> out = new ArrayList<>();
        if (source == null || source.isEmpty()) return out;
        if (presentEntryCache.size() > Math.max(64, source.size() * 2)) presentEntryCache.clear();
        int i = 0;
        for (LibraryEntry e : source) {
            int index = i++;
            if (e == null) continue;
            ReaderLibraryStore.Entry se = presentEntryCache.get(e);
            if (se == null) {
                File scratchDir = new File(libraryDir, ".domain-adapter-scratch");
                ReaderLibraryStore staging = new ReaderLibraryStore(scratchDir);
                File keyFile = new File(scratchDir, "entry-" + index);
                se = staging.put(states, keyFile, toStoreInfo(e.info));
                presentEntryCache.put(e, se);
            } else {
                se.info = toStoreInfo(e.info);
            }
            se.contentId = e.contentId == null ? "" : e.contentId;
            se.favorite = e.favorite;
            se.shelf = e.shelf;
            se.removed = e.removed;
            se.unmerged = e.unmerged;
            se.duplicateBookIds = e.duplicateBookIds == null
                    ? Collections.<String>emptyList() : new ArrayList<>(e.duplicateBookIds);
            se.lastOpenedAt = e.lastOpenedAt;
            se.readUnit = e.readUnit;
            se.readFraction = e.readFraction;
            out.add(se);
            if (backMap != null) backMap.put(se, e);
        }
        return out;
    }

    private static LibraryEntry toDomainEntry(ReaderLibraryStore.Entry e) {
        if (e == null) return null;
        LibraryEntry out = new LibraryEntry(e.bookId);
        out.contentId = e.contentId == null ? "" : e.contentId;
        out.info = toDomainInfo(e.info);
        out.favorite = e.favorite;
        out.shelf = e.shelf;
        out.removed = e.removed;
        out.unmerged = e.unmerged;
        out.duplicateBookIds = e.duplicateBookIds == null
                ? Collections.<String>emptyList() : new ArrayList<>(e.duplicateBookIds);
        out.lastOpenedAt = e.lastOpenedAt;
        out.readUnit = e.readUnit;
        out.readFraction = e.readFraction;
        return out;
    }

    private static BookInfo toDomainInfo(ReaderMetadata.BookInfo info) {
        if (info == null) return null;
        return new BookInfo(info.path, info.title, info.author, info.series,
                info.seriesIndex, info.format == null ? null : info.format.name(),
                info.size, info.modified, info.unitCount);
    }

    private static ReaderMetadata.BookInfo toStoreInfo(BookInfo info) {
        if (info == null) return null;
        ReaderMetadata.BookInfo out = new ReaderMetadata.BookInfo();
        out.path = info.path;
        out.title = info.title;
        out.author = info.author;
        out.series = info.series;
        out.seriesIndex = info.seriesIndex;
        out.format = parseFormat(info.format);
        out.size = info.size;
        out.modified = info.modified;
        out.unitCount = info.unitCount;
        return out;
    }

    private static ReaderFormat parseFormat(String name) {
        if (name == null || name.isEmpty()) return null;
        try {
            return ReaderFormat.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ReaderLibraryScanner.Sort toStoreSort(LibrarySort sort) {
        return sort == null ? ReaderLibraryScanner.Sort.TITLE
                : ReaderLibraryScanner.Sort.valueOf(sort.name());
    }

    private static ReaderLibraryScanner.GroupBy toStoreGroupBy(LibraryGroupBy groupBy) {
        return groupBy == null ? ReaderLibraryScanner.GroupBy.NONE
                : ReaderLibraryScanner.GroupBy.valueOf(groupBy.name());
    }

    private static ReaderLibraryScanner.ShelfFilter toStoreShelfFilter(LibraryShelfFilter filter) {
        return filter == null ? ReaderLibraryScanner.ShelfFilter.ALL
                : ReaderLibraryScanner.ShelfFilter.valueOf(filter.name());
    }
}
