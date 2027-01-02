package io.github.abdurazaaqmohammed.feature.reader;

import io.github.abdu.domain.reader.library.Bookmark;
import io.github.abdu.domain.reader.library.Quote;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import io.github.abdu.feature.reader.ReaderStore;

public class ReaderStoreTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File book(String name, String content) throws Exception {
        File file = folder.newFile(name);
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    @Test
    public void roundTripsPositionBookmarksAndQuotes() throws Exception {
        ReaderStore store = new ReaderStore(folder.newFolder("store"));
        File book = book("novel.epub", "same-content-for-alias-test");
        ReaderStore.BookState state = store.load(book);
        assertEquals(0, state.unit);
        state.unit = 7;
        state.fraction = 0.42f;
        state.bookmarks.add(new Bookmark(7, 0.42f, "Chapter 8 · novel.epub", 123L));
        state.quotes.add(new Quote(3, "a quoted line", "my note", 0, 456L));
        store.save(book, state);

        ReaderStore.BookState loaded = store.load(book);
        assertEquals(7, loaded.unit);
        assertEquals(0.42f, loaded.fraction, 0.0001f);
        assertEquals(1, loaded.bookmarks.size());
        assertEquals("Chapter 8 · novel.epub", loaded.bookmarks.get(0).label);
        assertEquals(1, loaded.quotes.size());
        assertEquals("a quoted line", loaded.quotes.get(0).text);
        assertEquals("my note", loaded.quotes.get(0).note);
        assertTrue(loaded.lastOpenedAt > 0);
    }

    @Test
    public void movedCopyKeepsStateViaContentAlias() throws Exception {
        ReaderStore store = new ReaderStore(folder.newFolder("store2"));
        File original = book("first.epub", "traveling-content-".repeat(4));
        ReaderStore.BookState state = store.load(original);
        state.unit = 11;
        state.fraction = 0.25f;
        store.save(original, state);

        // Same bytes, different name/path/mtime: the content alias must find it.
        File moved = book("renamed-copy.epub", "traveling-content-".repeat(4));
        moved.setLastModified(original.lastModified() + 60_000);
        ReaderStore.BookState loaded = store.load(moved);
        assertEquals(11, loaded.unit);
        assertEquals(0.25f, loaded.fraction, 0.0001f);
    }

    @Test
    public void missingFileIsFreshState() throws Exception {
        ReaderStore store = new ReaderStore(folder.newFolder("store3"));
        File file = folder.newFile("never-opened.txt");
        FileOutputStream out = new FileOutputStream(file);
        out.write("x".getBytes(StandardCharsets.UTF_8));
        out.close();
        ReaderStore.BookState state = store.load(file);
        assertEquals(0, state.unit);
        assertTrue(state.bookmarks.isEmpty());
        assertTrue(state.quotes.isEmpty());
    }

    @Test
    public void bookIdIsStableAndPathSensitive() throws Exception {
        ReaderStore store = new ReaderStore(folder.newFolder("store4"));
        File a = book("a.epub", "content-a");
        File b = book("b.epub", "content-a");
        assertEquals(store.bookId(a), store.bookId(a));
        assertTrue(!store.bookId(a).equals(store.bookId(b)));
        assertEquals(64, store.bookId(a).length());
    }
}
