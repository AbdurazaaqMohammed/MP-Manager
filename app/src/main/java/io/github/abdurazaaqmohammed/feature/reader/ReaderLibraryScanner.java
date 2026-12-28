package io.github.abdurazaaqmohammed.feature.reader;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;

/**
 * Recursive library scan + pure presentation logic (sort, filter, group).
 * Scan merges on-disk files with the persisted index: unchanged files reuse
 * cached metadata, changed or new files are re-extracted, and collection
 * flags survive moves via the content-hash alias.
 */
public final class ReaderLibraryScanner {

    public enum Sort { TITLE, AUTHOR, RECENT, FORMAT, SIZE }
    public enum GroupBy { NONE, AUTHOR, SERIES, FORMAT }
    public enum ShelfFilter { ALL, FAVORITES, TO_READ, READ }

    /** One presentable row: either a group header or a book. */
    public static final class Row {
        public final String header; // non-null for headers ("" = no author/series sentinel)
        public final ReaderLibraryStore.Entry entry; // non-null for books

        private Row(String header, ReaderLibraryStore.Entry entry) {
            this.header = header;
            this.entry = entry;
        }

        static Row header(String text) {
            return new Row(text, null);
        }

        static Row book(ReaderLibraryStore.Entry entry) {
            return new Row(null, entry);
        }

        public boolean isHeader() {
            return entry == null;
        }
    }

    public static final class ScanOutcome {
        public final List<ReaderLibraryStore.Entry> entries = new ArrayList<>();
        public int skippedFiles;
    }

    private static final int MAX_DEPTH = 10;
    private static final int MAX_FILES = 20_000;

    private ReaderLibraryScanner() {}

    /**
     * Scan root folders for reader formats. {@code states} supplies reading
     * positions for RECENT ordering; passing the shared ReaderStore keeps
     * one source of truth for last-opened times.
     */
    public static ScanOutcome scan(List<File> roots, ReaderStore ids,
                                   ReaderLibraryStore library, ReaderStore states) {
        ScanOutcome outcome = new ScanOutcome();
        Set<String> seenPaths = new LinkedHashSet<>();
        List<File> found = new ArrayList<>();
        for (File root : roots) {
            if (root == null) continue;
            walk(root, 0, found, seenPaths, new int[]{0}, outcome);
        }
        for (File file : found) {
            ReaderFormat format = ReaderFormat.detect(file);
            if (format == null) continue;
            String bookId = ids.bookId(file);
            ReaderLibraryStore.Entry entry = library.byBookId(bookId);
            if (entry == null) {
                // Moved or renamed copy: adopt the shelf state of its twin.
                String contentId = ids.contentId(file);
                ReaderLibraryStore.Entry twin = contentId == null ? null
                        : library.byContentId(contentId);
                if (twin != null) {
                    entry = library.put(ids, file, twin.info);
                    entry.favorite = twin.favorite;
                    entry.shelf = twin.shelf;
                    entry.removed = twin.removed;
                }
            }
            ReaderMetadata.BookInfo info;
            if (entry != null && entry.matches(file) && entry.info != null) {
                info = entry.info;
                info.path = file.getAbsolutePath();
                info.format = format;
            } else {
                info = ReaderMetadata.extract(file);
                entry = library.put(ids, file, info);
            }
            if (entry == null || entry.removed) continue;
            outcome.entries.add(entry);
        }
        attachStates(outcome.entries, states);
        List<ReaderLibraryStore.Entry> scanned = new ArrayList<>(outcome.entries);
        outcome.entries.clear();
        outcome.entries.addAll(mergeDuplicates(scanned));
        return outcome;
    }

    /**
     * Collapse copies with identical content (same content-hash alias) into
     * one canonical entry. Favorites, shelf and the most recent reading
     * position merge onto the canonical copy; the others stay in the index
     * as duplicates (see Entry.duplicateBookIds) until the user unmerges
     * the group or removes the extra copies.
     */
    static List<ReaderLibraryStore.Entry> mergeDuplicates(
            List<ReaderLibraryStore.Entry> scanned) {
        for (ReaderLibraryStore.Entry entry : scanned) {
            entry.duplicateBookIds = java.util.Collections.emptyList();
        }
        Map<String, List<ReaderLibraryStore.Entry>> groups = new LinkedHashMap<>();
        List<ReaderLibraryStore.Entry> merged = new ArrayList<>();
        for (ReaderLibraryStore.Entry entry : scanned) {
            if (entry.contentId == null || entry.contentId.isEmpty()) {
                merged.add(entry);
                continue;
            }
            groups.computeIfAbsent(entry.contentId, key -> new ArrayList<>()).add(entry);
        }
        for (List<ReaderLibraryStore.Entry> group : groups.values()) {
            boolean unmergedGroup = false;
            for (ReaderLibraryStore.Entry entry : group) unmergedGroup |= entry.unmerged;
            if (group.size() == 1 || unmergedGroup) {
                merged.addAll(group);
                continue;
            }
            ReaderLibraryStore.Entry canonical = group.get(0);
            for (ReaderLibraryStore.Entry entry : group) {
                if (compareCanonical(entry, canonical) < 0) canonical = entry;
            }
            boolean favorite = false;
            int shelf = ReaderLibraryStore.SHELF_NONE;
            ReaderLibraryStore.Entry mostRecent = null;
            for (ReaderLibraryStore.Entry entry : group) {
                favorite |= entry.favorite;
                if (entry.shelf == ReaderLibraryStore.SHELF_READ) {
                    shelf = ReaderLibraryStore.SHELF_READ;
                } else if (entry.shelf == ReaderLibraryStore.SHELF_TO_READ
                        && shelf != ReaderLibraryStore.SHELF_READ) {
                    shelf = ReaderLibraryStore.SHELF_TO_READ;
                }
                if (mostRecent == null || entry.lastOpenedAt > mostRecent.lastOpenedAt) {
                    mostRecent = entry;
                }
            }
            canonical.favorite = favorite;
            canonical.shelf = shelf;
            if (mostRecent != null) {
                canonical.lastOpenedAt = mostRecent.lastOpenedAt;
                canonical.readUnit = mostRecent.readUnit;
                canonical.readFraction = mostRecent.readFraction;
            }
            List<String> duplicateIds = new ArrayList<>();
            for (ReaderLibraryStore.Entry entry : group) {
                if (entry != canonical) duplicateIds.add(entry.bookId);
            }
            canonical.duplicateBookIds = duplicateIds;
            merged.add(canonical);
        }
        return merged;
    }

    /** Negative when {@code a} is the better canonical copy. */
    private static int compareCanonical(ReaderLibraryStore.Entry a,
                                        ReaderLibraryStore.Entry b) {
        int byRecent = Long.compare(b.lastOpenedAt, a.lastOpenedAt);
        if (byRecent != 0) return byRecent;
        int byFavorite = Boolean.compare(b.favorite, a.favorite);
        if (byFavorite != 0) return byFavorite;
        int byShelf = Boolean.compare(b.shelf != ReaderLibraryStore.SHELF_NONE,
                a.shelf != ReaderLibraryStore.SHELF_NONE);
        if (byShelf != 0) return byShelf;
        String pathA = a.info == null ? "" : a.info.path;
        String pathB = b.info == null ? "" : b.info.path;
        return pathA.compareTo(pathB);
    }

    private static void walk(File dir, int depth, List<File> found, Set<String> seenPaths,
                             int[] counter, ScanOutcome outcome) {
        if (counter[0] > MAX_FILES) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (counter[0] > MAX_FILES) return;
            if (child.isDirectory()) {
                if (depth < MAX_DEPTH) walk(child, depth + 1, found, seenPaths, counter, outcome);
            } else if (child.isFile()) {
                counter[0]++;
                String path = child.getAbsolutePath();
                if (!seenPaths.add(path)) continue;
                String ext = ReaderFormat.extensionOf(child.getName());
                if ((ReaderFormat.fromExtension(ext) != null && !ReaderFormat.XLSX.equals(ReaderFormat.fromExtension(ext))
                        && !ReaderFormat.PPTX.equals(ReaderFormat.fromExtension(ext)))
                        || "zip".equals(ext)) {
                    found.add(child);
                } else {
                    outcome.skippedFiles++;
                }
            }
        }
    }

    /** Refresh reading positions from the shared reading-state store. */
    public static void attachStates(List<ReaderLibraryStore.Entry> entries, ReaderStore states) {
        if (states == null) return;
        for (ReaderLibraryStore.Entry entry : entries) {
            if (entry.info == null) continue;
            ReaderStore.BookState state = states.load(new File(entry.info.path));
            entry.lastOpenedAt = state.lastOpenedAt;
            entry.readUnit = state.unit;
            entry.readFraction = state.fraction;
        }
    }

    public static long lastOpenedOf(ReaderLibraryStore.Entry entry) {
        return entry.lastOpenedAt;
    }

    // ---- presentation ----

    public static List<Row> present(List<ReaderLibraryStore.Entry> entries, Sort sort,
                                    GroupBy groupBy, ShelfFilter shelfFilter,
                                    ReaderFormat formatFilter, String query) {
        List<ReaderLibraryStore.Entry> filtered = new ArrayList<>();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (ReaderLibraryStore.Entry entry : entries) {
            if (entry.info == null) continue;
            if (shelfFilter == ShelfFilter.FAVORITES && !entry.favorite) continue;
            if (shelfFilter == ShelfFilter.TO_READ && entry.shelf != ReaderLibraryStore.SHELF_TO_READ) continue;
            if (shelfFilter == ShelfFilter.READ && entry.shelf != ReaderLibraryStore.SHELF_READ) continue;
            if (formatFilter != null && entry.info.format != formatFilter) continue;
            if (!needle.isEmpty()) {
                String haystack = (entry.info.title + "\n" + entry.info.author + "\n"
                        + entry.info.series).toLowerCase(Locale.ROOT);
                if (!haystack.contains(needle)) continue;
            }
            filtered.add(entry);
        }
        filtered.sort(comparator(sort, groupBy));
        List<Row> rows = new ArrayList<>();
        String currentGroup = null;
        for (ReaderLibraryStore.Entry entry : filtered) {
            String group = groupBy == GroupBy.NONE ? null : groupKey(entry, groupBy);
            if (groupBy != GroupBy.NONE && !group.equals(currentGroup)) {
                rows.add(Row.header(group));
                currentGroup = group;
            }
            rows.add(Row.book(entry));
        }
        return rows;
    }

    static String groupKey(ReaderLibraryStore.Entry entry, GroupBy groupBy) {
        switch (groupBy) {
            case AUTHOR:
                return entry.info.author == null ? "" : entry.info.author;
            case SERIES:
                return entry.info.series == null ? "" : entry.info.series;
            case FORMAT:
                return entry.info.format == null ? "" : entry.info.format.name();
            default:
                return "";
        }
    }

    private static Comparator<ReaderLibraryStore.Entry> comparator(Sort sort, GroupBy groupBy) {
        return (a, b) -> {
            if (groupBy != GroupBy.NONE) {
                int byGroup = String.CASE_INSENSITIVE_ORDER.compare(
                        groupKey(a, groupBy), groupKey(b, groupBy));
                if (byGroup != 0) return byGroup;
                if (groupBy == GroupBy.SERIES) {
                    int byIndex = Float.compare(a.info.seriesIndex, b.info.seriesIndex);
                    if (byIndex != 0) return byIndex;
                }
            }
            int primary;
            switch (sort) {
                case AUTHOR:
                    primary = String.CASE_INSENSITIVE_ORDER.compare(
                            nullToEmpty(a.info.author), nullToEmpty(b.info.author));
                    break;
                case RECENT:
                    primary = Long.compare(lastOpenedOf(b), lastOpenedOf(a));
                    break;
                case FORMAT:
                    primary = Integer.compare(formatOrdinal(a), formatOrdinal(b));
                    break;
                case SIZE:
                    primary = Long.compare(b.info.size, a.info.size);
                    break;
                case TITLE:
                default:
                    primary = 0;
                    break;
            }
            if (primary != 0) return primary;
            int byTitle = String.CASE_INSENSITIVE_ORDER.compare(
                    nullToEmpty(a.info.title), nullToEmpty(b.info.title));
            if (byTitle != 0) return byTitle;
            return String.CASE_INSENSITIVE_ORDER.compare(
                    nullToEmpty(a.info.author), nullToEmpty(b.info.author));
        };
    }

    private static int formatOrdinal(ReaderLibraryStore.Entry entry) {
        return entry.info.format == null ? Integer.MAX_VALUE : entry.info.format.ordinal();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
