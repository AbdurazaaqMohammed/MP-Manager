package io.github.abdurazaaqmohammed.data.reader.store;
import io.github.abdurazaaqmohammed.feature.reader.store.ReaderLibraryRepositoryImpl;
import io.github.abdurazaaqmohammed.feature.reader.store.ReaderStoreRepositoryImpl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.library.BookInfo;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryEntry;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryGroupBy;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryRow;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryScanResult;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryShelfFilter;
import io.github.abdurazaaqmohammed.domain.reader.library.LibrarySort;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository;
import io.github.abdurazaaqmohammed.feature.reader.ReaderLibraryScanner;
import io.github.abdurazaaqmohammed.feature.reader.ReaderLibraryStore;
import io.github.abdurazaaqmohammed.feature.reader.ReaderMetadata;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;

public class ReaderLibraryRepositoryImplTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File writeEpub(File dir, String name, String title, String author, String series)
            throws Exception {
        dir.mkdirs();
        File file = new File(dir, name);
        String opf = "<?xml version=\"1.0\"?>"
                + "<package xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                + "<metadata><dc:title>" + title + "</dc:title>"
                + "<dc:creator>" + author + "</dc:creator>"
                + (series == null ? ""
                        : "<meta name=\"calibre:series\" content=\"" + series + "\"/>"
                        + "<meta name=\"calibre:series_index\" content=\"2\"/>")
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

    private ReaderLibraryRepositoryImpl newRepo(File libraryDir, File storeDir) {
        return new ReaderLibraryRepositoryImpl(libraryDir, storeDir);
    }

    @Test
    public void scanAndCollectionFlagsPersistInLegacyIndexFile() throws Exception {
        File root = folder.newFolder("books");
        File alpha = writeEpub(root, "alpha.epub", "Alpha Tale", "Ann Author", null);
        writeEpub(root, "beta.epub", "Beta Tale", "Bob Writer", "Saga");

        File xlsx = new File(root, "skip.xlsx");
        Files.write(xlsx.toPath(), "not-a-zip".getBytes(StandardCharsets.UTF_8));

        File libraryDir = folder.newFolder("reader-library");
        File storeDir = folder.newFolder("reader-store");
        ReaderLibraryRepository repo = newRepo(libraryDir, storeDir);

        LibraryScanResult scan = repo.scan(Arrays.asList(root));
        assertEquals(2, scan.entries.size());
        assertEquals(1, scan.skippedFiles);

        LibraryEntry alphaEntry = null;
        for (LibraryEntry e : scan.entries) {
            if (e.info.title.equals("Alpha Tale")) {
                alphaEntry = e;
                assertEquals("Ann Author", e.info.author);
                assertEquals("EPUB", e.info.format);
                assertEquals(1, e.info.unitCount);
            }
        }
        assertNotNull(alphaEntry);
        String alphaId = alphaEntry.bookId;

        // Save progress into reader-store and attach it to the entries.
        ReaderStoreRepository states = new ReaderStoreRepositoryImpl(storeDir);
        states.updatePosition(alpha, 4, 0.5f);
        repo.attachStates(scan.entries);
        LibraryEntry attachedAlpha = null;
        for (LibraryEntry e : scan.entries) {
            if (e.bookId.equals(alphaId)) attachedAlpha = e;
        }
        assertNotNull(attachedAlpha);
        assertEquals(4, attachedAlpha.readUnit);
        assertEquals(0.5f, attachedAlpha.readFraction, 0f);
        assertTrue(attachedAlpha.lastOpenedAt > 0L);

        repo.setFavorite(alphaId, true);
        repo.setShelf(alphaId, ReaderLibraryRepository.SHELF_TO_READ);
        repo.save();

        assertTrue(new File(libraryDir, "library-index.txt").isFile());
        assertFalse(new File(libraryDir, ".domain-adapter-scratch").exists());

        // Fresh repository loads persisted flags; legacy ReaderLibraryStore agrees.
        ReaderLibraryRepository reopened = newRepo(libraryDir, storeDir);
        LibraryEntry loaded = reopened.byBookId(alphaId);
        assertNotNull(loaded);
        assertTrue(loaded.favorite);
        assertEquals(ReaderLibraryRepository.SHELF_TO_READ, loaded.shelf);

        ReaderLibraryStore legacyStore = new ReaderLibraryStore(libraryDir);
        assertTrue(legacyStore.byBookId(alphaId).favorite);
        assertEquals(ReaderLibraryStore.SHELF_TO_READ, legacyStore.byBookId(alphaId).shelf);

        // Removing then reloading drops removed entries from presentation.
        reopened.setRemoved(alphaId, true);
        reopened.save();
        LibraryScanResult afterRemove = newRepo(libraryDir, storeDir).scan(Arrays.asList(root));
        assertEquals(1, afterRemove.entries.size());
        assertEquals("Beta Tale", afterRemove.entries.get(0).info.title);
    }

    @Test
    public void presentMatchesLegacyScannerAndPreservesEntryIdentity() throws Exception {
        File libraryDir = folder.newFolder("present-library");
        File storeDir = folder.newFolder("present-store");
        ReaderLibraryRepositoryImpl repo = newRepo(libraryDir, storeDir);

        BookInfo info1 = new BookInfo("/nonexistent/b1.epub", "Bravo", "Zoe", "S", 2f,
                "EPUB", 200L, 1000L, 10);
        BookInfo info2 = new BookInfo("/nonexistent/b2.epub", "alpha", "Amy", "S", 1f,
                "EPUB", 500L, 2000L, 10);
        BookInfo info3 = new BookInfo("/nonexistent/b3.pdf", "Charlie", "Bob", "", 0f,
                "PDF", 100L, 3000L, 30);

        LibraryEntry e1 = new LibraryEntry("id-1");
        e1.info = info1;
        e1.shelf = ReaderLibraryRepository.SHELF_TO_READ;
        e1.lastOpenedAt = 50L;
        LibraryEntry e2 = new LibraryEntry("id-2");
        e2.info = info2;
        e2.favorite = true;
        e2.lastOpenedAt = 200L;
        LibraryEntry e3 = new LibraryEntry("id-3");
        e3.info = info3;
        e3.shelf = ReaderLibraryRepository.SHELF_READ;
        e3.lastOpenedAt = 100L;

        List<LibraryEntry> entries = new ArrayList<>(Arrays.asList(e1, e2, e3));

        // Build equivalent legacy entries from disk-free scratch via real store put.
        File legacyLibDir = new File(folder.getRoot(), "legacy-ref-lib");
        ReaderLibraryStore legacyStore = new ReaderLibraryStore(legacyLibDir);
        ReaderStore legacyIds = new ReaderStore(new File(folder.getRoot(), "legacy-ref-store"));
        List<ReaderLibraryStore.Entry> legacyEntries = new ArrayList<>();
        for (LibraryEntry e : entries) {
            ReaderMetadata.BookInfo bi = new ReaderMetadata.BookInfo();
            bi.path = e.info.path;
            bi.title = e.info.title;
            bi.author = e.info.author;
            bi.series = e.info.series;
            bi.seriesIndex = e.info.seriesIndex;
            bi.format = e.info.format.equals("EPUB") ? ReaderFormat.EPUB : ReaderFormat.PDF;
            bi.size = e.info.size;
            bi.modified = e.info.modified;
            bi.unitCount = e.info.unitCount;
            ReaderLibraryStore.Entry se = legacyStore.put(legacyIds, new File(e.info.path), bi);
            se.favorite = e.favorite;
            se.shelf = e.shelf;
            se.removed = e.removed;
            se.lastOpenedAt = e.lastOpenedAt;
            legacyEntries.add(se);
        }

        LibrarySort[] sorts = {LibrarySort.TITLE, LibrarySort.AUTHOR, LibrarySort.RECENT,
                LibrarySort.FORMAT, LibrarySort.SIZE};
        LibraryShelfFilter[] filters = {LibraryShelfFilter.ALL, LibraryShelfFilter.FAVORITES,
                LibraryShelfFilter.TO_READ, LibraryShelfFilter.READ};
        LibraryGroupBy[] groups = {LibraryGroupBy.NONE, LibraryGroupBy.AUTHOR,
                LibraryGroupBy.SERIES, LibraryGroupBy.FORMAT};

        Map<String, LibraryEntry> expectedByTitle = new java.util.HashMap<>();
        for (LibraryEntry e : entries) expectedByTitle.put(e.info.title, e);

        for (LibrarySort sort : sorts) {
            for (LibraryShelfFilter filter : filters) {
                for (LibraryGroupBy group : groups) {
                    List<LibraryRow> actual = repo.present(entries, sort, group, filter, null, "");
                    List<ReaderLibraryScanner.Row> expected = ReaderLibraryScanner.present(
                            legacyEntries, ReaderLibraryScanner.Sort.valueOf(sort.name()),
                            ReaderLibraryScanner.GroupBy.valueOf(group.name()),
                            ReaderLibraryScanner.ShelfFilter.valueOf(filter.name()),
                            null, "");
                    assertEquals("row count mismatch", expected.size(), actual.size());
                    int bookRowIndex = 0;
                    for (int i = 0; i < expected.size(); i++) {
                        ReaderLibraryScanner.Row er = expected.get(i);
                        LibraryRow ar = actual.get(i);
                        assertEquals(er.isHeader(), ar.isHeader());
                        if (er.isHeader()) {
                            assertEquals(er.header, ar.header);
                        } else {
                            assertSame(expectedByTitle.get(er.entry.info.title), ar.entry);
                            assertEquals(er.entry.info.title, ar.entry.info.title);
                            bookRowIndex++;
                        }
                    }
                    assertEquals(bookRowIndex, countBooks(actual));
                }
            }
        }

        // Format filter and query.
        List<LibraryRow> epubOnly = repo.present(entries, LibrarySort.TITLE, LibraryGroupBy.NONE,
                LibraryShelfFilter.ALL, "EPUB", "");
        assertEquals(2, epubOnly.size());
        List<LibraryRow> queryAlpha = repo.present(entries, LibrarySort.TITLE, LibraryGroupBy.NONE,
                LibraryShelfFilter.ALL, null, "alpha");
        assertEquals(1, queryAlpha.size());
        assertSame(e2, queryAlpha.get(0).entry);

        // present() never mutates the persisted index or writes scratch directories.
        assertTrue(repo.entries().isEmpty());
        assertFalse(new File(libraryDir, ".domain-adapter-scratch").exists());
        assertFalse(new File(libraryDir, "library-index.txt").exists());
    }

    private static int countBooks(List<LibraryRow> rows) {
        int n = 0;
        for (LibraryRow r : rows) if (!r.isHeader()) n++;
        return n;
    }

    @Test
    public void duplicateMergeUnmergeAndMetadataExtractionDelegateToEngines() throws Exception {
        File root = folder.newFolder("dup-books");
        File first = writeEpub(root, "copy1.epub", "Dup Book", "Author", null);
        byte[] raw = Files.readAllBytes(first.toPath());
        File second = new File(root, "copy2.epub");
        Files.write(second.toPath(), raw);

        File libraryDir = folder.newFolder("dup-library");
        File storeDir = folder.newFolder("dup-store");
        ReaderLibraryRepository repo = newRepo(libraryDir, storeDir);

        LibraryScanResult scan = repo.scan(Arrays.asList(root));
        assertEquals(1, scan.entries.size());
        LibraryEntry canonical = scan.entries.get(0);
        assertEquals(1, canonical.duplicateBookIds.size());

        repo.setUnmerged(canonical.bookId, true);
        for (String dupId : canonical.duplicateBookIds) {
            repo.setUnmerged(dupId, true);
        }
        repo.save();
        LibraryScanResult unmerged = repo.scan(Arrays.asList(root));
        assertEquals(2, unmerged.entries.size());

        // entries() and byContentId() views work on persisted index.
        Map<String, LibraryEntry> all = repo.entries();
        assertEquals(2, all.size());
        String contentId = repo.byBookId(canonical.bookId).contentId;
        assertNotNull(contentId);
        assertNotNull(repo.byContentId(contentId));

        BookInfo extracted = repo.extractMetadata(first);
        assertEquals("Dup Book", extracted.title);
        assertEquals("EPUB", extracted.format);
        assertEquals(first.getAbsolutePath(), extracted.path);
        assertNull(repo.byBookId("missing-id"));
    }
}
