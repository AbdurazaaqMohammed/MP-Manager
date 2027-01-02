package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import io.github.abdu.feature.reader.ReaderLibraryScanner;
import io.github.abdu.feature.reader.ReaderLibraryStore;
import io.github.abdu.feature.reader.ReaderStore;

public class ReaderLibraryScannerTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File writeEpub(File dir, String name, String title, String author,
                           String series) throws Exception {
        dir.mkdirs();
        File file = new File(dir, name);
        String opf = "<?xml version=\"1.0\"?>"
                + "<package xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                + "<metadata><dc:title>" + title + "</dc:title>"
                + "<dc:creator>" + author + "</dc:creator>"
                + (series == null ? ""
                        : "<meta name=\"calibre:series\" content=\"" + series + "\"/>"
                        + "<meta name=\"calibre:series_index\" content=\"1\"/>")
                + "</metadata><manifest><item id=\"a\" href=\"a.xhtml\"/></manifest>"
                + "<spine><itemref idref=\"a\"/></spine></package>";
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("META-INF/container.xml"));
            zip.write(("<container><rootfiles><rootfile full-path=\"book.opf\"/>"
                    + "</rootfiles></container>").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("book.opf"));
            zip.write(opf.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return file;
    }

    private File writeFb2(File dir, String name, String title, String author) throws Exception {
        dir.mkdirs();
        File file = new File(dir, name);
        String fb2 = "<?xml version=\"1.0\"?>"
                + "<FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\">"
                + "<description><title-info><author><first-name>" + author + "</first-name></author>"
                + "<book-title>" + title + "</book-title></title-info></description>"
                + "<body><section><p>x</p></section></body></FictionBook>";
        Files.write(file.toPath(), fb2.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private static List<String> titles(List<ReaderLibraryStore.Entry> entries) {
        List<String> titles = new ArrayList<>();
        for (ReaderLibraryStore.Entry entry : entries) titles.add(entry.info.title);
        return titles;
    }

    @Test
    public void scanSkipsOfficeDocuments() throws Exception {
        File root = folder.newFolder("office");
        File sheet = new File(root, "table.xlsx");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(sheet))) {
            zip.putNextEntry(new ZipEntry("xl/workbook.xml"));
            zip.write("<workbook/>".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        File deck = new File(root, "deck.pptx");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(deck))) {
            zip.putNextEntry(new ZipEntry("ppt/presentation.xml"));
            zip.write("<presentation/>".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        File doc = writeEpub(root, "book.epub", "Real Book", "Author", null);

        File storeDir = folder.newFolder("reader-store");
        ReaderStore states = new ReaderStore(storeDir);
        ReaderLibraryStore library = new ReaderLibraryStore(folder.newFolder("reader-library"));

        ReaderLibraryScanner.ScanOutcome scan = ReaderLibraryScanner.scan(
                List.of(root), states, library, states);
        assertEquals(1, scan.entries.size());
        assertEquals("Real Book", scan.entries.get(0).info.title);
        assertEquals(2, scan.skippedFiles);
    }

    @Test
    public void scanSortFilterGroupAndCollectionsPersist() throws Exception {
        File root = folder.newFolder("books");
        File sub = new File(root, "sub");
        File great = writeEpub(root, "great.epub", "The Great Book", "Jane Writer", "Saga");
        writeEpub(sub, "second.epub", "Second Tale", "Jane Writer", "Saga");
        writeFb2(root, "night.fb2", "Night Tale", "John Night");
        File notes = new File(root, "notes.txt");
        Files.write(notes.toPath(), "plain text".getBytes(StandardCharsets.UTF_8));
        File ignored = new File(root, "ignored.bin");
        Files.write(ignored.toPath(), new byte[]{1, 2, 3});

        File storeDir = folder.newFolder("reader-store");
        File libDir = folder.newFolder("reader-library");
        ReaderStore states = new ReaderStore(storeDir);
        ReaderLibraryStore library = new ReaderLibraryStore(libDir);

        ReaderLibraryScanner.ScanOutcome scan = ReaderLibraryScanner.scan(
                List.of(root), states, library, states);
        assertEquals(4, scan.entries.size());
        assertTrue(scan.skippedFiles >= 1);
        assertTrue(titles(scan.entries).containsAll(
                List.of("The Great Book", "Second Tale", "Night Tale", "notes")));

        // Title sort.
        List<ReaderLibraryScanner.Row> byTitle = ReaderLibraryScanner.present(
                scan.entries, ReaderLibraryScanner.Sort.TITLE, ReaderLibraryScanner.GroupBy.NONE,
                ReaderLibraryScanner.ShelfFilter.ALL, null, "");
        assertEquals("Night Tale", byTitle.get(0).entry.info.title);

        // Query filter.
        List<ReaderLibraryScanner.Row> queried = ReaderLibraryScanner.present(
                scan.entries, ReaderLibraryScanner.Sort.TITLE, ReaderLibraryScanner.GroupBy.NONE,
                ReaderLibraryScanner.ShelfFilter.ALL, null, "saga");
        assertEquals(2, queried.size());

        // Group by author: empty-author group first, then Jane Writer, John Night.
        List<ReaderLibraryScanner.Row> grouped = ReaderLibraryScanner.present(
                scan.entries, ReaderLibraryScanner.Sort.TITLE, ReaderLibraryScanner.GroupBy.AUTHOR,
                ReaderLibraryScanner.ShelfFilter.ALL, null, "");
        assertEquals(7, grouped.size());
        assertEquals("", grouped.get(0).header);
        assertEquals("Jane Writer", grouped.get(2).header);
        assertEquals("John Night", grouped.get(5).header);

        // Collections persist across a fresh store instance + rescan.
        String greatId = library.byBookId(states.bookId(great)).bookId;
        library.setFavorite(greatId, true);
        library.setShelf(greatId, ReaderLibraryStore.SHELF_TO_READ);
        library.save();

        ReaderLibraryStore reloaded = new ReaderLibraryStore(libDir);
        ReaderLibraryScanner.ScanOutcome rescan = ReaderLibraryScanner.scan(
                List.of(root), states, reloaded, states);
        ReaderLibraryStore.Entry greatEntry = reloaded.byBookId(greatId);
        assertTrue(greatEntry.favorite);
        assertEquals(ReaderLibraryStore.SHELF_TO_READ, greatEntry.shelf);

        List<ReaderLibraryScanner.Row> favorites = ReaderLibraryScanner.present(
                rescan.entries, ReaderLibraryScanner.Sort.TITLE, ReaderLibraryScanner.GroupBy.NONE,
                ReaderLibraryScanner.ShelfFilter.FAVORITES, null, "");
        assertEquals(1, favorites.size());
        assertEquals("The Great Book", favorites.get(0).entry.info.title);

        // Removed entries stay hidden until the file changes.
        reloaded.setRemoved(greatId, true);
        reloaded.save();
        ReaderLibraryStore reloaded2 = new ReaderLibraryStore(libDir);
        ReaderLibraryScanner.ScanOutcome afterRemove = ReaderLibraryScanner.scan(
                List.of(root), states, reloaded2, states);
        assertEquals(3, afterRemove.entries.size());
        // Touch the file (size change) -> removal clears, entry returns.
        try (FileOutputStream append = new FileOutputStream(great, true)) {
            append.write(1);
        }
        ReaderLibraryScanner.ScanOutcome afterTouch = ReaderLibraryScanner.scan(
                List.of(root), states, reloaded2, states);
        assertEquals(4, afterTouch.entries.size());
    }

    @Test
    public void duplicatesMergeUnmergeAndRemove() throws Exception {
        File root = folder.newFolder("dup-books");
        File first = writeEpub(root, "book.epub", "Twin Book", "Ann Author", null);
        File copy = new File(root, "book-copy.epub");
        Files.copy(first.toPath(), copy.toPath());
        writeEpub(root, "other.epub", "Other Book", "Bob Author", null);

        File storeDir = folder.newFolder("dup-store");
        File libDir = folder.newFolder("dup-lib");
        ReaderStore states = new ReaderStore(storeDir);
        ReaderLibraryStore library = new ReaderLibraryStore(libDir);

        ReaderLibraryScanner.ScanOutcome scan = ReaderLibraryScanner.scan(
                List.of(root), states, library, states);
        // Two copies of one book collapse to a single listed entry.
        assertEquals(2, scan.entries.size());
        ReaderLibraryStore.Entry canonical = null;
        for (ReaderLibraryStore.Entry entry : scan.entries) {
            if ("Twin Book".equals(entry.info.title)) canonical = entry;
        }
        assertTrue(canonical != null);
        assertEquals(1, canonical.duplicateBookIds.size());

        // Flags set on either copy merge onto the canonical entry.
        String otherId = canonical.duplicateBookIds.get(0);
        library.setFavorite(otherId, true);
        library.setShelf(canonical.bookId, ReaderLibraryStore.SHELF_TO_READ);
        library.save();
        // Reading progress on the duplicate wins as most recent.
        ReaderStore.BookState progressed = states.load(copy);
        progressed.unit = 7;
        states.save(copy, progressed);

        ReaderLibraryScanner.ScanOutcome merged = ReaderLibraryScanner.scan(
                List.of(root), states, library, states);
        assertEquals(2, merged.entries.size());
        ReaderLibraryStore.Entry mergedCanonical = null;
        for (ReaderLibraryStore.Entry entry : merged.entries) {
            if ("Twin Book".equals(entry.info.title)) mergedCanonical = entry;
        }
        assertTrue(mergedCanonical.favorite);
        assertEquals(ReaderLibraryStore.SHELF_TO_READ, mergedCanonical.shelf);
        assertEquals(7, mergedCanonical.readUnit);

        // Unmerge: both copies listed separately again.
        library.setUnmerged(mergedCanonical.bookId, true);
        library.setUnmerged(otherId, true);
        library.save();
        ReaderLibraryScanner.ScanOutcome unmerged = ReaderLibraryScanner.scan(
                List.of(root), states, library, states);
        assertEquals(3, unmerged.entries.size());

        // Remove duplicates: re-merge, then tombstone the extra copy.
        library.setUnmerged(mergedCanonical.bookId, false);
        library.setUnmerged(otherId, false);
        library.setRemoved(otherId, true);
        library.save();
        ReaderLibraryScanner.ScanOutcome afterRemove = ReaderLibraryScanner.scan(
                List.of(root), states, library, states);
        assertEquals(2, afterRemove.entries.size());
        for (ReaderLibraryStore.Entry entry : afterRemove.entries) {
            if ("Twin Book".equals(entry.info.title)) {
                assertTrue(entry.duplicateBookIds.isEmpty());
            }
        }
    }

    @Test
    public void recentSortUsesReaderStoreLastOpened() throws Exception {
        File root = folder.newFolder("recent-books");
        File alpha = writeEpub(root, "alpha.epub", "Alpha", "Ann Author", null);
        writeEpub(root, "beta.epub", "Beta", "Bob Author", null);

        File storeDir = folder.newFolder("recent-store");
        File libDir = folder.newFolder("recent-lib");
        ReaderStore states = new ReaderStore(storeDir);
        ReaderStore.BookState state = states.load(alpha);
        state.unit = 1;
        states.save(alpha, state);

        ReaderLibraryStore library = new ReaderLibraryStore(libDir);
        ReaderLibraryScanner.ScanOutcome scan = ReaderLibraryScanner.scan(
                List.of(root), states, library, states);
        List<ReaderLibraryScanner.Row> recent = ReaderLibraryScanner.present(
                scan.entries, ReaderLibraryScanner.Sort.RECENT, ReaderLibraryScanner.GroupBy.NONE,
                ReaderLibraryScanner.ShelfFilter.ALL, null, "");
        assertEquals("Alpha", recent.get(0).entry.info.title);
        assertTrue(recent.get(0).entry.lastOpenedAt > 0);
        assertEquals(1, recent.get(0).entry.readUnit);
    }

    @Test
    public void metadataCacheRefreshesOnFileChange() throws Exception {
        File root = folder.newFolder("cache-books");
        File book = writeEpub(root, "book.epub", "Original Title", "Ann Author", null);
        File storeDir = folder.newFolder("cache-store");
        File libDir = folder.newFolder("cache-lib");
        ReaderStore states = new ReaderStore(storeDir);
        ReaderLibraryStore library = new ReaderLibraryStore(libDir);

        ReaderLibraryScanner.scan(List.of(root), states, library, states);
        assertEquals("Original Title",
                library.byBookId(states.bookId(book)).info.title);

        writeEpub(root, "book.epub", "Revised Title Longer", "Ann Author", null);
        ReaderLibraryScanner.scan(List.of(root), states, library, states);
        assertEquals("Revised Title Longer",
                library.byBookId(states.bookId(book)).info.title);
    }
}
