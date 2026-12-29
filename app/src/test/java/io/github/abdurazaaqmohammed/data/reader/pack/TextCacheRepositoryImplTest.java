package io.github.abdurazaaqmohammed.data.reader.pack;
import io.github.abdurazaaqmohammed.feature.reader.pack.TextCacheRepositoryImpl;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import io.github.abdurazaaqmohammed.domain.reader.pack.TextCacheRepository;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;

public class TextCacheRepositoryImplTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File pdf(String name, String bytes) throws Exception {
        File file = folder.newFile(name);
        Files.write(file.toPath(), bytes.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    @Test
    public void cacheFileMatchesOriginalPathAndContentIdLayout() throws Exception {
        File cacheDir = folder.newFolder("cache");
        File book = pdf("book.pdf", "fake pdf bytes for cache key");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);
        ReaderStore store = new ReaderStore(new File(cacheDir, "reader-store"));

        String contentId = store.contentId(book);
        assertNotNull(contentId);
        File expected = new File(cacheDir, "reader-text/" + contentId + ".txt");
        assertEquals(expected, repo.cacheFile(book));
        assertEquals("reader-text", repo.cacheFile(book).getParentFile().getName());
    }

    @Test
    public void cacheFileFallsBackToBookIdWhenSourceFileMissing() throws Exception {
        File cacheDir = folder.newFolder("fallback-cache");
        File missing = new File(folder.getRoot(), "missing-source.pdf");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);
        ReaderStore store = new ReaderStore(folder.getRoot());

        assertNull(store.contentId(missing));
        String bookId = store.bookId(missing);
        assertEquals(new File(cacheDir, "reader-text/" + bookId + ".txt"), repo.cacheFile(missing));
    }

    @Test
    public void saveThenLoadRoundTripsWithExactFormFeedUtf8Format() throws Exception {
        File cacheDir = folder.newFolder("roundtrip-cache");
        File book = pdf("roundtrip.pdf", "roundtrip pdf bytes");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);
        String[] pages = {"First page text", "", "line1\nline2  spaced", "最后一页"};

        repo.savePdfTexts(book, pages);

        File file = repo.cacheFile(book);
        assertTrue(file.isFile());
        String raw = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        assertEquals(String.join("\f", pages), raw);
        assertArrayEquals(pages, repo.loadPdfTexts(book));
    }

    @Test
    public void loadReturnsNullWhenCacheAbsentOrNotRegularFile() throws Exception {
        File cacheDir = folder.newFolder("missing-cache");
        File book = pdf("absent.pdf", "absent cache content");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);

        assertNull(repo.loadPdfTexts(book));

        File directoryAtCachePath = repo.cacheFile(book);
        assertTrue(directoryAtCachePath.mkdirs());
        assertNull(repo.loadPdfTexts(book));
    }

    @Test
    public void savingTwiceOverwritesPreviousLongerContent() throws Exception {
        File cacheDir = folder.newFolder("overwrite-cache");
        File book = pdf("overwrite.pdf", "overwrite content");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);

        repo.savePdfTexts(book, new String[]{"alpha", "beta", "gamma"});
        repo.savePdfTexts(book, new String[]{"x"});

        assertArrayEquals(new String[]{"x"}, repo.loadPdfTexts(book));
        String raw = new String(Files.readAllBytes(repo.cacheFile(book).toPath()), StandardCharsets.UTF_8);
        assertEquals("x", raw);
    }

    @Test
    public void emptyPageArrayMatchesOriginalSplitSemantics() throws Exception {
        File cacheDir = folder.newFolder("empty-cache");
        File book = pdf("empty.pdf", "empty content");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);

        repo.savePdfTexts(book, new String[0]);

        assertTrue(repo.cacheFile(book).isFile());
        assertArrayEquals(new String[]{""}, repo.loadPdfTexts(book));
    }

    @Test
    public void ioFailuresAreSwallowedAndLoadDegradesToNull() throws Exception {
        File cacheDir = folder.newFolder("blocked-cache");
        File blocker = new File(cacheDir, "reader-text");
        Files.write(blocker.toPath(), new byte[]{1});
        File book = pdf("blocked.pdf", "blocked content");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);

        repo.savePdfTexts(book, new String[]{"cannot write"});

        assertNull(repo.loadPdfTexts(book));
    }
}
