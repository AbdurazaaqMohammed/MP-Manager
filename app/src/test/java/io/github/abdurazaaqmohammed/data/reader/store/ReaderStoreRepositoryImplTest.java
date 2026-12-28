package io.github.abdurazaaqmohammed.data.reader.store;
import io.github.abdurazaaqmohammed.feature.reader.store.ReaderStoreRepositoryImpl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import io.github.abdurazaaqmohammed.domain.reader.library.Bookmark;
import io.github.abdurazaaqmohammed.domain.reader.library.BookState;
import io.github.abdurazaaqmohammed.domain.reader.library.Quote;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;

public class ReaderStoreRepositoryImplTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File book(String name, String content) throws Exception {
        File file = folder.newFile(name);
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private static void assertBookmarkEquals(Bookmark expected, Bookmark actual) {
        assertEquals(expected.unit, actual.unit);
        assertEquals(expected.fraction, actual.fraction, 0f);
        assertEquals(expected.label, actual.label);
        assertEquals(expected.createdAt, actual.createdAt);
    }

    private static void assertQuoteEquals(Quote expected, Quote actual) {
        assertEquals(expected.unit, actual.unit);
        assertEquals(expected.text, actual.text);
        assertEquals(expected.note, actual.note);
        assertEquals(expected.colorIndex, actual.colorIndex);
        assertEquals(expected.createdAt, actual.createdAt);
        assertEquals(expected.prefix, actual.prefix);
        assertEquals(expected.suffix, actual.suffix);
        assertEquals(expected.hasRect(), actual.hasRect());
        if (expected.hasRect()) {
            assertEquals(expected.rectX0, actual.rectX0, 0f);
            assertEquals(expected.rectY0, actual.rectY0, 0f);
            assertEquals(expected.rectX1, actual.rectX1, 0f);
            assertEquals(expected.rectY1, actual.rectY1, 0f);
        } else {
            assertTrue(Float.isNaN(actual.rectX0));
            assertNull(actual.rect());
        }
    }

    @Test
    public void freshBookHasEmptyDefaultState() throws Exception {
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(folder.newFolder("store"));
        File book = book("fresh.epub", "fresh-book-content");

        BookState state = repo.load(book);
        assertEquals(0, state.unit);
        assertEquals(0f, state.fraction, 0f);
        assertEquals(0L, state.lastOpenedAt);
        assertTrue(state.bookmarks.isEmpty());
        assertTrue(state.quotes.isEmpty());
        assertNull(repo.read(repo.stateFile(book)));
    }

    @Test
    public void progressRoundTripsAcrossReopenAndMatchesLegacyFormat() throws Exception {
        File dir = folder.newFolder("reader-store");
        File book = book("novel.epub", "same-content-for-alias-test");
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);

        BookState state = repo.load(book);
        state.unit = 7;
        state.fraction = 0.42f;
        Bookmark b1 = new Bookmark(7, 0.42f, "Chapter 8 · novel.epub", 123L);
        Bookmark b2 = new Bookmark(2, 0.125f, "书签含特殊字符 & = % + 100%", 456L);
        Quote q1 = new Quote(3, "a quoted line", "my note", 2, 789L);
        Quote q2 = new Quote(5, "pdf excerpt", "highlight note", 1, 999L,
                "before ", " after", new float[]{10.5f, 20.25f, 110.75f, 42.0f});
        state.bookmarks.add(b1);
        state.bookmarks.add(b2);
        state.quotes.add(q1);
        state.quotes.add(q2);
        repo.save(book, state);

        assertTrue(repo.stateFile(book).isFile());
        assertEquals(repo.bookId(book) + ".txt", repo.stateFile(book).getName());
        String contentId = repo.contentId(book);
        assertNotNull(contentId);
        assertTrue(new File(dir, contentId + ".txt").isFile());

        // Reopen via a fresh repository instance (fresh state on disk).
        ReaderStoreRepository reopened = new ReaderStoreRepositoryImpl(dir);
        BookState loaded = reopened.load(book);
        assertEquals(7, loaded.unit);
        assertEquals(0.42f, loaded.fraction, 0f);
        assertTrue(loaded.lastOpenedAt > 0L);
        assertEquals(2, loaded.bookmarks.size());
        assertBookmarkEquals(b1, loaded.bookmarks.get(0));
        assertBookmarkEquals(b2, loaded.bookmarks.get(1));
        assertEquals(2, loaded.quotes.size());
        assertQuoteEquals(q1, loaded.quotes.get(0));
        assertQuoteEquals(q2, loaded.quotes.get(1));

        // Cross-read with the legacy store directly: identical on-disk format.
        ReaderStore legacy = new ReaderStore(dir);
        ReaderStore.BookState legacyLoaded = legacy.load(book);
        assertEquals(7, legacyLoaded.unit);
        assertEquals(0.42f, legacyLoaded.fraction, 0f);
        assertEquals(2, legacyLoaded.bookmarks.size());
        assertEquals("Chapter 8 · novel.epub", legacyLoaded.bookmarks.get(0).label);
        assertEquals(2, legacyLoaded.quotes.size());
        assertEquals(110.75f, legacyLoaded.quotes.get(1).rectX1, 0f);

        // And legacy store writes -> repository reads.
        legacyLoaded.unit = 12;
        legacyLoaded.fraction = 0.75f;
        legacyLoaded.bookmarks.add(new ReaderStore.Bookmark(12, 0.75f, "legacy bookmark", 555L));
        legacy.save(book, legacyLoaded);
        BookState viaRepo = reopened.load(book);
        assertEquals(12, viaRepo.unit);
        assertEquals(0.75f, viaRepo.fraction, 0f);
        assertEquals(3, viaRepo.bookmarks.size());
        assertEquals("legacy bookmark", viaRepo.bookmarks.get(2).label);
    }

    @Test
    public void addUpdateRemoveBookmarkAndQuoteOperationsPersist() throws Exception {
        File dir = folder.newFolder("crud-store");
        File book = book("crud.epub", "crud-book-content");
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);

        Bookmark first = new Bookmark(1, 0.1f, "first", 1001L);
        Bookmark second = new Bookmark(2, 0.2f, "second", 1002L);
        repo.addBookmark(book, first);
        repo.addBookmark(book, second);

        BookState afterAdd = new ReaderStoreRepositoryImpl(dir).load(book);
        assertEquals(2, afterAdd.bookmarks.size());
        assertBookmarkEquals(first, afterAdd.bookmarks.get(0));
        assertBookmarkEquals(second, afterAdd.bookmarks.get(1));

        Bookmark updated = new Bookmark(4, 0.65f, "updated bookmark", 2001L);
        repo.updateBookmark(book, 0, updated);
        BookState afterUpdate = new ReaderStoreRepositoryImpl(dir).load(book);
        assertEquals(2, afterUpdate.bookmarks.size());
        assertBookmarkEquals(updated, afterUpdate.bookmarks.get(0));
        assertBookmarkEquals(second, afterUpdate.bookmarks.get(1));

        // In-place UI style mutation then save() also works.
        BookState inPlace = repo.load(book);
        inPlace.bookmarks.remove(0);
        inPlace.unit = 9;
        inPlace.fraction = 0.33f;
        repo.save(book, inPlace);
        BookState afterInPlace = repo.load(book);
        assertEquals(9, afterInPlace.unit);
        assertEquals(0.33f, afterInPlace.fraction, 0f);
        assertEquals(1, afterInPlace.bookmarks.size());
        assertBookmarkEquals(second, afterInPlace.bookmarks.get(0));

        // Remove operations (valid and out-of-range).
        repo.removeBookmark(book, 0);
        repo.removeBookmark(book, 99);
        assertTrue(repo.load(book).bookmarks.isEmpty());

        Quote plain = new Quote(1, "plain quote", "note a", 0, 3001L);
        Quote withRect = new Quote(6, "rect quote", "note b", 3, 3002L,
                "pre", "suf", new float[]{1f, 2f, 3f, 4f});
        repo.addQuote(book, plain);
        repo.addQuote(book, withRect);
        BookState quotesAdded = new ReaderStoreRepositoryImpl(dir).load(book);
        assertEquals(2, quotesAdded.quotes.size());
        assertQuoteEquals(plain, quotesAdded.quotes.get(0));
        assertQuoteEquals(withRect, quotesAdded.quotes.get(1));

        repo.removeQuote(book, 0);
        BookState afterQuoteRemove = new ReaderStoreRepositoryImpl(dir).load(book);
        assertEquals(1, afterQuoteRemove.quotes.size());
        assertQuoteEquals(withRect, afterQuoteRemove.quotes.get(0));

        BookState posUpdated = repo.updatePosition(book, 15, 0.875f);
        assertEquals(15, posUpdated.unit);
        assertEquals(0.875f, posUpdated.fraction, 0f);
        BookState reloaded = new ReaderStoreRepositoryImpl(dir).load(book);
        assertEquals(15, reloaded.unit);
        assertEquals(0.875f, reloaded.fraction, 0f);
        assertEquals(1, reloaded.quotes.size());
        assertQuoteEquals(withRect, reloaded.quotes.get(0));
    }

    @Test
    public void multipleBooksKeepIndependentState() throws Exception {
        File dir = folder.newFolder("multi-store");
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);
        File a = book("a.epub", "content-a-book");
        File b = book("b.epub", "content-b-book");

        assertFalse(repo.bookId(a).equals(repo.bookId(b)));
        repo.updatePosition(a, 3, 0.3f);
        repo.updatePosition(b, 20, 0.8f);
        repo.addBookmark(a, new Bookmark(3, 0.3f, "only A", 11L));

        BookState a1 = repo.load(a);
        BookState b1 = repo.load(b);
        assertEquals(3, a1.unit);
        assertEquals(0.3f, a1.fraction, 0f);
        assertEquals(1, a1.bookmarks.size());
        assertEquals(20, b1.unit);
        assertEquals(0.8f, b1.fraction, 0f);
        assertTrue(b1.bookmarks.isEmpty());

        // Repeated loads do not mutate or mix state.
        a1.bookmarks.add(new Bookmark(99, 1f, "local-only not saved", 1L));
        BookState a2 = repo.load(a);
        assertEquals(1, a2.bookmarks.size());
        assertEquals(3, a2.unit);

        // Direct read/write by state file path.
        assertEquals(a2.unit, repo.read(repo.stateFile(a)).unit);
        assertNull(repo.read(new File(dir, "does-not-exist.txt")));
        File custom = new File(dir, "custom-state.txt");
        repo.write(custom, b1);
        assertEquals(20, repo.read(custom).unit);
    }

    @Test
    public void movedCopyStillFindsProgressByContentAlias() throws Exception {
        File dir = folder.newFolder("alias-store");
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);
        File original = book("original.epub", "traveling-content-".repeat(8));
        repo.updatePosition(original, 11, 0.25f);

        File moved = book("renamed-copy.epub", "traveling-content-".repeat(8));
        moved.setLastModified(original.lastModified() + 60_000L);
        BookState loaded = new ReaderStoreRepositoryImpl(dir).load(moved);
        assertEquals(11, loaded.unit);
        assertEquals(0.25f, loaded.fraction, 0f);
    }

    @Test
    public void readTextFileReadsUtf8AndEnforcesLimit() throws Exception {
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(folder.newFolder("txt-store"));
        File text = book("sample.html", "<p>你好, reader</p>");
        assertEquals("<p>你好, reader</p>", repo.readTextFile(text, 1024));
        try {
            repo.readTextFile(text, 4);
            fail("Expected IOException when file exceeds maxBytes");
        } catch (IOException expected) {
            // expected
        }
    }
}
