package io.github.abdurazaaqmohammed.data.reader.libfilter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.reader.store.ReaderLibraryRepositoryImpl;
import io.github.abdurazaaqmohammed.domain.reader.library.BookInfo;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryEntry;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryGroupBy;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryRow;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryShelfFilter;
import io.github.abdurazaaqmohammed.domain.reader.library.LibrarySort;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository;

/**
 * Pure-JVM contract tests for {@link ReaderLibraryRepository#present}.
 * Expectations mirror ReaderLibraryScanner.present comparators/filters and the
 * repository adapter's back-map identity and parseFormat rules.
 */
public class ReaderLibraryPresentFilterContractTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File libraryDir;
    private File storeDir;

    private ReaderLibraryRepositoryImpl newRepo() throws Exception {
        libraryDir = folder.newFolder();
        storeDir = folder.newFolder();
        return new ReaderLibraryRepositoryImpl(libraryDir, storeDir);
    }

    private static LibraryEntry entry(String id, String title, String author, String series,
                                      float seriesIndex, String format, long size,
                                      long lastOpenedAt) {
        LibraryEntry e = new LibraryEntry(id);
        e.info = new BookInfo("/virtual/" + id + ".book", title, author, series, seriesIndex,
                format, size, 1000L, 10);
        e.lastOpenedAt = lastOpenedAt;
        return e;
    }

    private static List<LibraryEntry> booksOnly(List<LibraryRow> rows) {
        List<LibraryEntry> out = new ArrayList<>();
        for (LibraryRow row : rows) {
            assertFalse("expected book row, got header '" + row.header + "'", row.isHeader());
            assertNull(row.header);
            out.add(row.entry);
        }
        return out;
    }

    private static void assertSameEntries(List<LibraryEntry> expected, List<LibraryRow> rows) {
        List<LibraryEntry> books = booksOnly(rows);
        assertEquals("book count mismatch", expected.size(), books.size());
        for (int i = 0; i < expected.size(); i++) {
            assertSame("instance mismatch at book index " + i, expected.get(i), books.get(i));
        }
    }

    private static void assertHeader(LibraryRow row, String expectedHeader) {
        assertTrue("expected header row", row.isHeader());
        assertNull(row.entry);
        assertEquals(expectedHeader, row.header);
    }

    @Test
    public void titleSortIsCaseInsensitiveWithAuthorTieBreakAndStableTies() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry e1 = entry("e1", "banana", "Zoe", "", 0f, "EPUB", 10, 10);
        LibraryEntry e2 = entry("e2", "Apple", "Bob", "", 0f, "EPUB", 10, 10);
        LibraryEntry e3 = entry("e3", "apple", "alice", "", 0f, "EPUB", 10, 10);
        LibraryEntry e4 = entry("e4", "Cherry", "Ann", "", 0f, "EPUB", 10, 10);
        LibraryEntry e5 = entry("e5", "Cherry", "ann", "", 0f, "EPUB", 10, 10);

        // e5 precedes e4 in input; both tie on title and author under CASE_INSENSITIVE_ORDER,
        // so List.sort stability must keep e5 before e4.
        List<LibraryEntry> input = new ArrayList<>(Arrays.asList(e1, e2, e3, e5, e4));
        List<LibraryRow> rows = repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                LibraryShelfFilter.ALL, null, "");

        // "apple" titles tie ignoring case -> author "alice" < "Bob"; then "banana", then "Cherry".
        assertSameEntries(Arrays.asList(e3, e2, e1, e5, e4), rows);
        // Input list order is never mutated by presentation.
        assertSame(e1, input.get(0));
        assertSame(e2, input.get(1));
        assertSame(e3, input.get(2));
        assertSame(e5, input.get(3));
        assertSame(e4, input.get(4));
    }

    @Test
    public void sizeSortIsDescendingWithCaseInsensitiveTitleTieBreak() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry s1 = entry("s1", "zeta", "A", "", 0f, "EPUB", 300L, 1);
        LibraryEntry s2 = entry("s2", "Alpha", "A", "", 0f, "EPUB", 1000L, 1);
        LibraryEntry s3 = entry("s3", "beta", "A", "", 0f, "EPUB", 300L, 1);
        LibraryEntry s4 = entry("s4", "Gamma", "A", "", 0f, "EPUB", 1000L, 1);
        LibraryEntry s5 = entry("s5", "tiny", "A", "", 0f, "EPUB", 0L, 1);

        List<LibraryRow> rows = repo.present(Arrays.asList(s1, s2, s3, s4, s5),
                LibrarySort.SIZE, LibraryGroupBy.NONE, LibraryShelfFilter.ALL, null, null);

        assertSameEntries(Arrays.asList(s2, s4, s3, s1, s5), rows);
    }

    @Test
    public void formatSortUsesReaderFormatOrdinalWithUnknownAndNullFormatsLast() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry f1 = entry("f1", "b", "A", "", 0f, "EPUB", 10, 1);
        LibraryEntry f2 = entry("f2", "z", "A", "", 0f, "PDF", 10, 1);
        LibraryEntry f3 = entry("f3", "a", "A", "", 0f, "EPUB", 10, 1);
        LibraryEntry f4 = entry("f4", "c", "A", "", 0f, "TXT", 10, 1);
        LibraryEntry f5 = entry("f5", "n", "A", "", 0f, null, 10, 1);
        // parseFormat("UNKNOWN_FORMAT") returns null -> null format -> Integer.MAX_VALUE ordinal.
        LibraryEntry f6 = entry("f6", "u", "A", "", 0f, "UNKNOWN_FORMAT", 10, 1);

        List<LibraryRow> rows = repo.present(Arrays.asList(f1, f2, f3, f4, f5, f6),
                LibrarySort.FORMAT, LibraryGroupBy.NONE, LibraryShelfFilter.ALL, null, null);

        // ReaderFormat ordinals: PDF=0 < EPUB=1 < TXT=2; null/unknown last ordered by title.
        assertSameEntries(Arrays.asList(f2, f3, f1, f4, f5, f6), rows);
    }

    @Test
    public void authorAndRecentSortFollowSourceComparators() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry a1 = entry("a1", "M", "zoe", "", 0f, "EPUB", 10, 10);
        LibraryEntry a2 = entry("a2", "b", "Amy", "", 0f, "EPUB", 10, 10);
        LibraryEntry a3 = entry("a3", "A", "amy", "", 0f, "EPUB", 10, 10);
        LibraryEntry a4 = entry("a4", "X", null, "", 0f, "EPUB", 10, 10); // null author -> ""

        assertSameEntries(Arrays.asList(a4, a3, a2, a1),
                repo.present(Arrays.asList(a1, a2, a3, a4), LibrarySort.AUTHOR,
                        LibraryGroupBy.NONE, LibraryShelfFilter.ALL, null, null));

        LibraryEntry r1 = entry("r1", "Alpha", "A", "", 0f, "EPUB", 10, 100L);
        r1.readFraction = 0.9f;
        r1.readUnit = 5;
        LibraryEntry r2 = entry("r2", "Beta", "Zed", "", 0f, "EPUB", 10, 500L);
        LibraryEntry r3 = entry("r3", "Gamma", "A", "", 0f, "EPUB", 10, 300L);
        LibraryEntry r4 = entry("r4", "beta", "Al", "", 0f, "EPUB", 10, 500L);
        r4.readFraction = 0.5f;

        // RECENT is lastOpenedAt descending; ties break by case-insensitive title then author.
        assertSameEntries(Arrays.asList(r4, r2, r3, r1),
                repo.present(Arrays.asList(r1, r2, r3, r4), LibrarySort.RECENT,
                        LibraryGroupBy.NONE, LibraryShelfFilter.ALL, null, null));
    }

    @Test
    public void shelfFiltersSelectFavoritesToReadAndRead() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry favToRead = entry("ft", "FavToRead", "A", "", 0f, "EPUB", 10, 1);
        favToRead.favorite = true;
        favToRead.shelf = ReaderLibraryRepository.SHELF_TO_READ;
        LibraryEntry favRead = entry("fr", "FavRead", "A", "", 0f, "PDF", 10, 1);
        favRead.favorite = true;
        favRead.shelf = ReaderLibraryRepository.SHELF_READ;
        LibraryEntry plainToRead = entry("pt", "PlainToRead", "A", "", 0f, "EPUB", 10, 1);
        plainToRead.shelf = ReaderLibraryRepository.SHELF_TO_READ;
        LibraryEntry plainRead = entry("pr", "PlainRead", "A", "", 0f, "TXT", 10, 1);
        plainRead.shelf = ReaderLibraryRepository.SHELF_READ;
        LibraryEntry noneShelf = entry("ns", "NoneShelf", "A", "", 0f, "EPUB", 10, 1);

        List<LibraryEntry> all = Arrays.asList(favToRead, favRead, plainToRead, plainRead, noneShelf);

        assertSameEntries(Arrays.asList(favRead, favToRead, noneShelf, plainRead, plainToRead),
                repo.present(all, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, null, null));

        // Null shelf filter maps to ShelfFilter.ALL in the adapter.
        assertSameEntries(Arrays.asList(favRead, favToRead, noneShelf, plainRead, plainToRead),
                repo.present(all, LibrarySort.TITLE, LibraryGroupBy.NONE, null, null, null));

        List<LibraryRow> favRows = repo.present(all, LibrarySort.TITLE, LibraryGroupBy.NONE,
                LibraryShelfFilter.FAVORITES, null, null);
        assertSameEntries(Arrays.asList(favRead, favToRead), favRows);
        for (LibraryRow row : favRows) assertTrue(row.entry.favorite);

        assertSameEntries(Arrays.asList(favToRead, plainToRead),
                repo.present(all, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.TO_READ, null, null));
        assertSameEntries(Arrays.asList(favRead, plainRead),
                repo.present(all, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.READ, null, null));

        // Filters compose (AND): FAVORITES + format "EPUB" leaves only favToRead.
        assertSameEntries(Arrays.asList(favToRead),
                repo.present(all, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.FAVORITES, "EPUB", null));
    }

    @Test
    public void formatFilterMatchesFormatNameAndNullOrEmptyMeansAll() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry ep1 = entry("ep1", "E1", "A", "", 0f, "EPUB", 10, 1);
        LibraryEntry ep2 = entry("ep2", "e2", "A", "", 0f, "EPUB", 10, 1);
        ep2.favorite = true;
        LibraryEntry pdf1 = entry("pdf1", "P1", "A", "", 0f, "PDF", 10, 1);
        LibraryEntry txt1 = entry("txt1", "T1", "A", "", 0f, "TXT", 10, 1);
        List<LibraryEntry> input = Arrays.asList(ep1, ep2, pdf1, txt1);

        assertSameEntries(Arrays.asList(ep1, ep2),
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, "EPUB", null));
        assertSameEntries(Arrays.asList(pdf1),
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, "PDF", null));

        List<LibraryEntry> allTitleOrder = Arrays.asList(ep1, ep2, pdf1, txt1);
        assertSameEntries(allTitleOrder,
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, null, null));
        assertSameEntries(allTitleOrder,
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, "", null));

        // parseFormat uses ReaderFormat.valueOf (case-sensitive) and falls back to null
        // (no format filtering) on unrecognized names.
        assertSameEntries(allTitleOrder,
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, "epub", null));

        assertSameEntries(Arrays.asList(ep2),
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.FAVORITES, "EPUB", null));
    }

    @Test
    public void groupByAuthorEmitsHeaderRowsAndSortsGroupsCaseInsensitively() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry g1 = entry("g1", "Zebra", "bravo", "", 0f, "EPUB", 10, 1);
        LibraryEntry g2 = entry("g2", "Apple", "bravo", "", 0f, "EPUB", 10, 1);
        LibraryEntry g3 = entry("g3", "Mango", "Alpha", "", 0f, "PDF", 10, 1);
        LibraryEntry g4 = entry("g4", "NoAuthor", null, "", 0f, "TXT", 10, 1); // group key ""

        List<LibraryRow> rows = repo.present(Arrays.asList(g1, g2, g3, g4),
                LibrarySort.TITLE, LibraryGroupBy.AUTHOR, LibraryShelfFilter.ALL, null, null);

        assertEquals(7, rows.size());
        assertHeader(rows.get(0), "");
        assertSame(g4, rows.get(1).entry);
        assertHeader(rows.get(2), "Alpha");
        assertSame(g3, rows.get(3).entry);
        assertHeader(rows.get(4), "bravo");
        assertSame(g2, rows.get(5).entry);
        assertSame(g1, rows.get(6).entry);

        assertFalse(rows.get(1).isHeader());
        assertNull(rows.get(1).header);
    }

    @Test
    public void groupBySeriesOrdersBySeriesIndexBeforeSortPrimary() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry sB2 = entry("sb2", "Z1", "A", "Zulu", 1f, "EPUB", 10, 1);
        LibraryEntry sA2 = entry("sa2", "AAA", "A", "Saga", 2f, "EPUB", 10, 1);
        LibraryEntry sA1 = entry("sa1", "ZZZ", "A", "Saga", 1f, "EPUB", 10, 1);
        LibraryEntry sA1b = entry("sa1b", "MMM", "A", "Saga", 1f, "EPUB", 10, 1);

        List<LibraryRow> rows = repo.present(Arrays.asList(sB2, sA2, sA1, sA1b),
                LibrarySort.TITLE, LibraryGroupBy.SERIES, LibraryShelfFilter.ALL, null, null);

        // Within "Saga", seriesIndex (1 before 2) outranks TITLE; equal seriesIndex ties by title.
        assertEquals(6, rows.size());
        assertHeader(rows.get(0), "Saga");
        assertSame(sA1b, rows.get(1).entry);
        assertSame(sA1, rows.get(2).entry);
        assertSame(sA2, rows.get(3).entry);
        assertHeader(rows.get(4), "Zulu");
        assertSame(sB2, rows.get(5).entry);
    }

    @Test
    public void groupByFormatEmitsFormatNameHeadersAndNoneEmitsNoHeaders() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry ep = entry("ep", "E", "A", "", 0f, "EPUB", 10, 1);
        LibraryEntry pdf = entry("pdf", "P", "A", "", 0f, "PDF", 10, 1);
        LibraryEntry txt = entry("txt", "T", "A", "", 0f, "TXT", 10, 1);
        List<LibraryEntry> input = Arrays.asList(ep, pdf, txt);

        List<LibraryRow> grouped = repo.present(input, LibrarySort.TITLE, LibraryGroupBy.FORMAT,
                LibraryShelfFilter.ALL, null, null);
        assertEquals(6, grouped.size());
        assertHeader(grouped.get(0), "EPUB");
        assertSame(ep, grouped.get(1).entry);
        assertHeader(grouped.get(2), "PDF");
        assertSame(pdf, grouped.get(3).entry);
        assertHeader(grouped.get(4), "TXT");
        assertSame(txt, grouped.get(5).entry);

        for (LibraryGroupBy groupBy : LibraryGroupBy.values()) {
            List<LibraryRow> rows = repo.present(input, LibrarySort.TITLE, groupBy,
                    LibraryShelfFilter.ALL, null, null);
            boolean sawHeader = false;
            for (LibraryRow row : rows) {
                if (row.isHeader()) sawHeader = true;
            }
            assertEquals(groupBy != LibraryGroupBy.NONE, sawHeader);
        }
    }

    @Test
    public void queryMatchesTitleAuthorAndSeriesCaseInsensitivelyAndTrimmed() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry qTitle = entry("qt", "Hobbit Tales", "Alice", "Alpha Series", 0f, "EPUB", 10, 1);
        LibraryEntry qAuthor = entry("qa", "Different", "Bilbo Hobbit", "Beta Series", 0f, "EPUB", 10, 1);
        LibraryEntry qSeries = entry("qs", "Elsewhere", "Carol", "Hobbit Saga", 0f, "EPUB", 10, 1);
        LibraryEntry qNone = entry("qn", "Plain", "Dave", "Gamma", 0f, "EPUB", 10, 1);
        List<LibraryEntry> input = Arrays.asList(qTitle, qAuthor, qSeries, qNone);

        assertSameEntries(Arrays.asList(qAuthor, qSeries, qTitle),
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, null, "hObBiT"));
        assertSameEntries(Arrays.asList(qSeries),
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, null, "  hobbit saga  "));
        assertSameEntries(Arrays.asList(qTitle),
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, null, "alice"));
        assertSameEntries(Arrays.asList(qTitle),
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, null, "alpha series"));

        List<LibraryEntry> allTitleOrder = Arrays.asList(qAuthor, qSeries, qTitle, qNone);
        assertSameEntries(allTitleOrder,
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, null, null));
        assertSameEntries(allTitleOrder,
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, null, ""));
        assertSameEntries(allTitleOrder,
                repo.present(input, LibrarySort.TITLE, LibraryGroupBy.NONE,
                        LibraryShelfFilter.ALL, null, "   "));
    }

    @Test
    public void nullEnumsDefaultToTitleNoneAllAndEmptyOrNullInputsYieldNoRows() throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry b = entry("b", "bravo", "A", "", 0f, "EPUB", 10, 1);
        LibraryEntry a = entry("a", "Alpha", "A", "", 0f, "EPUB", 10, 1);

        assertSameEntries(Arrays.asList(a, b),
                repo.present(Arrays.asList(b, a), null, null, null, null, null));

        assertTrue(repo.present(new ArrayList<LibraryEntry>(), LibrarySort.TITLE,
                LibraryGroupBy.AUTHOR, LibraryShelfFilter.ALL, null, null).isEmpty());
        assertTrue(repo.present(null, LibrarySort.TITLE, LibraryGroupBy.FORMAT,
                LibraryShelfFilter.ALL, null, null).isEmpty());
    }

    @Test
    public void presentSkipsNullEntriesAndNullInfoAndPreservesIdentityForDuplicateIds()
            throws Exception {
        ReaderLibraryRepositoryImpl repo = newRepo();
        LibraryEntry copyA = entry("same-book-id", "Twin", "Author", "", 0f, "EPUB", 42L, 7L);
        LibraryEntry copyB = entry("same-book-id", "Twin", "Author", "", 0f, "EPUB", 42L, 7L);
        LibraryEntry nullInfo = new LibraryEntry("no-info");
        nullInfo.info = null;

        List<LibraryEntry> input = new ArrayList<>(Arrays.asList(copyA, null, nullInfo, copyB));
        List<LibraryRow> rows = repo.present(input, LibrarySort.TITLE, LibraryGroupBy.AUTHOR,
                LibraryShelfFilter.ALL, null, null);

        assertEquals(3, rows.size());
        assertHeader(rows.get(0), "Author");
        assertSame(copyA, rows.get(1).entry);
        assertSame(copyB, rows.get(2).entry);
        assertEquals(4, input.size());

        // Pure presentation never populates the persisted index or writes scratch/index files.
        assertTrue(repo.entries().isEmpty());
        assertFalse(new File(libraryDir, ".domain-adapter-scratch").exists());
        assertFalse(new File(libraryDir, "library-index.txt").exists());
    }
}
