package io.github.abdurazaaqmohammed.data.reader.cacheextra;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import io.github.abdurazaaqmohammed.feature.reader.pack.TextCacheRepositoryImpl;
import io.github.abdurazaaqmohammed.domain.reader.pack.TextCacheRepository;

/**
 * Boundary contract tests for {@link TextCacheRepositoryImpl} via its pure File constructor.
 *
 * Source-derived rules under test:
 * - cacheFile(pdf) resolves id = ReaderStore.contentId(pdf) (SHA-256 of "reader-content|" + totalLength
 *   plus first 256 KiB, prefixed with "content-"), falling back to bookId(pdf) (64-hex SHA-256 of
 *   absolutePath|length|lastModified) when contentId returns null (e.g. unreadable/missing file).
 * - savePdfTexts writes String.join("\f", texts) as UTF-8 (no BOM, no extra newline) under
 *   cacheDir/reader-text/<id>.txt.
 * - loadPdfTexts returns null when the cache file is absent or readTextFile fails (max 256 MiB),
 *   otherwise returns readTextFile(...).split("\f", -1) (negative limit keeps trailing empty strings).
 */
public class TextCacheRepositoryBoundaryContractTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File newPdf(String relativePath, byte[] content) throws IOException {
        File file = new File(folder.getRoot(), relativePath);
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create parent dir " + parent);
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content);
        }
        return file;
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String readFileUtf8(File file) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (Reader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            char[] buf = new char[4096];
            int read;
            while ((read = reader.read(buf)) != -1) {
                sb.append(buf, 0, read);
            }
        }
        return sb.toString();
    }

    private static String[] loadNonNull(TextCacheRepository repo, File pdf) {
        String[] loaded = repo.loadPdfTexts(pdf);
        assertNotNull("Expected cached pages to be present for " + pdf, loaded);
        return loaded;
    }

    @Test
    public void multiPageUnicodeRoundTripsExactlyElementByElement() throws Exception {
        File cacheDir = folder.newFolder("cache-unicode");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);
        File pdf = newPdf("books/sample.pdf", utf8("%PDF-fake-nonempty-payload-unicode"));

        String[] pages = {
                "第一页：你好，世界！",
                "Emoji and surrogate pairs: 📚📄✨🎉🚀",
                "line1\nline2\r\nline3\n\nlast",
                "\"double quotes\" and 'single quotes' and \\backslash\\ and \t tab",
                "  leading and trailing spaces preserved  ",
                "混合 English 中文 🚀\n第二行「引号」与《书名号》"
        };

        repo.savePdfTexts(pdf, pages);

        File cacheFile = repo.cacheFile(pdf);
        assertTrue(cacheFile.isFile());
        assertEquals(new File(cacheDir, "reader-text"), cacheFile.getParentFile());
        assertEquals(String.join("\f", pages), readFileUtf8(cacheFile));

        String[] loaded = loadNonNull(repo, pdf);
        assertEquals(pages.length, loaded.length);
        for (int i = 0; i < pages.length; i++) {
            assertEquals("page index " + i, pages[i], loaded[i]);
        }
        assertArrayEquals(pages, loaded);
    }

    @Test
    public void emptyFirstLastAndInteriorPagesArePreservedBySplitWithNegativeLimit() throws Exception {
        File cacheDir = folder.newFolder("cache-empty-pages");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);

        File book = newPdf("books/empty-boundaries.pdf", utf8("pdf bytes for empty boundary pages"));
        String[] pages = {"", "第二页有内容\n换行", "", "第四页", ""};
        repo.savePdfTexts(book, pages);

        // String.join produces "\f第二页有内容\n换行\f\f第四页\f"; split("\f", -1) keeps all 5 parts.
        assertEquals("\f第二页有内容\n换行\f\f第四页\f", readFileUtf8(repo.cacheFile(book)));
        assertArrayEquals(pages, loadNonNull(repo, book));

        File twoEmpty = newPdf("books/two-empty.pdf", utf8("pdf bytes for two empty pages"));
        repo.savePdfTexts(twoEmpty, new String[]{"", ""});
        assertArrayEquals(new String[]{"", ""}, loadNonNull(repo, twoEmpty));

        File onlyMiddleEmpty = newPdf("books/only-middle-empty.pdf", utf8("pdf bytes only middle empty"));
        repo.savePdfTexts(onlyMiddleEmpty, new String[]{"head", "", "tail"});
        assertArrayEquals(new String[]{"head", "", "tail"}, loadNonNull(repo, onlyMiddleEmpty));
    }

    @Test
    public void zeroPageArrayLoadsBackAsSingleEmptyStringPerJavaSplitContract() throws Exception {
        File cacheDir = folder.newFolder("cache-zero-pages");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);
        File pdf = newPdf("books/zero-pages.pdf", utf8("pdf bytes for zero pages"));

        // String.join("\f", new String[0]) == "" and String.join("\f", new String[]{""}) == "".
        // Both write a 0-byte file, and "".split("\f", -1) yields a single-element array {""}.
        repo.savePdfTexts(pdf, new String[0]);
        assertTrue(repo.cacheFile(pdf).isFile());
        assertEquals(0L, repo.cacheFile(pdf).length());
        assertArrayEquals(new String[]{""}, loadNonNull(repo, pdf));

        File singleEmpty = newPdf("books/single-empty.pdf", utf8("pdf bytes for single empty page"));
        repo.savePdfTexts(singleEmpty, new String[]{""});
        assertEquals(0L, repo.cacheFile(singleEmpty).length());
        assertArrayEquals(new String[]{""}, loadNonNull(repo, singleEmpty));
    }

    @Test
    public void loadPdfTextsReturnsNullWhenCacheFileDoesNotExist() throws Exception {
        File cacheDir = folder.newFolder("cache-absent");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);
        File pdf = newPdf("books/never-saved.pdf", utf8("never saved pdf content"));

        assertFalse(repo.cacheFile(pdf).exists());
        assertNull(repo.loadPdfTexts(pdf));

        File missingSource = new File(folder.getRoot(), "missing-dir/missing-book.pdf");
        assertFalse(repo.cacheFile(missingSource).exists());
        assertNull(repo.loadPdfTexts(missingSource));
    }

    @Test
    public void identicalContentUnderDifferentFilenamesSharesContentIdCache() throws Exception {
        File cacheDir = folder.newFolder("cache-shared");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);

        byte[] identicalBytes = utf8("%PDF-identical-binary-content-\u0000\u0001\u00ff-shared-across-names");
        File first = newPdf("dir-a/original-name.pdf", identicalBytes);
        File second = newPdf("dir-b/renamed-copy.pdf", identicalBytes);

        File firstKey = repo.cacheFile(first);
        File secondKey = repo.cacheFile(second);
        assertEquals(firstKey, secondKey);
        assertTrue(firstKey.getName().startsWith("content-"));
        assertTrue(firstKey.getName().endsWith(".txt"));

        String[] pages = {"shared page 1", "共享第 2 页 🚀", ""};
        repo.savePdfTexts(first, pages);

        // Second filename hits the cache written via the first filename (content key, not path key).
        assertTrue(secondKey.isFile());
        assertArrayEquals(pages, loadNonNull(repo, second));

        String[] updatedViaSecond = {"updated via second path"};
        repo.savePdfTexts(second, updatedViaSecond);
        assertArrayEquals(updatedViaSecond, loadNonNull(repo, first));
    }

    @Test
    public void contentIdKeyHashesTotalLengthAndFirst256KiBPrefixOnly() throws Exception {
        File cacheDir = folder.newFolder("cache-prefix-key");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);

        int prefixSize = 256 * 1024;
        byte[] bodyA = new byte[prefixSize + 1024];
        for (int i = 0; i < bodyA.length; i++) {
            bodyA[i] = (byte) (i % 251);
        }
        byte[] bodyB = bodyA.clone();
        // Differ only past the 256 KiB prefix, with identical total length.
        bodyB[prefixSize + 10] = (byte) (bodyB[prefixSize + 10] + 1);

        File pdfA = newPdf("books/prefix-a.pdf", bodyA);
        File pdfB = newPdf("books/prefix-b.pdf", bodyB);
        assertEquals(repo.cacheFile(pdfA), repo.cacheFile(pdfB));

        // Changing only total length changes contentId even when the 256 KiB prefix matches.
        File longer = newPdf("books/prefix-longer.pdf", java.util.Arrays.copyOf(bodyA, bodyA.length + 1));
        assertNotEquals(repo.cacheFile(pdfA), repo.cacheFile(longer));
    }

    @Test
    public void differentContentGeneratesDifferentCacheFilePathsAndIsolatedEntries() throws Exception {
        File cacheDir = folder.newFolder("cache-distinct");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);

        File pdfA = newPdf("books/a.pdf", utf8("distinct content A"));
        File pdfB = newPdf("books/b.pdf", utf8("distinct content B"));
        File pdfC = newPdf("books/c.pdf", utf8("distinct content A plus longer tail"));

        File keyA = repo.cacheFile(pdfA);
        File keyB = repo.cacheFile(pdfB);
        File keyC = repo.cacheFile(pdfC);
        assertNotEquals(keyA, keyB);
        assertNotEquals(keyA, keyC);
        assertNotEquals(keyB, keyC);

        repo.savePdfTexts(pdfA, new String[]{"alpha"});
        repo.savePdfTexts(pdfB, new String[]{"beta", "beta2"});

        assertArrayEquals(new String[]{"alpha"}, loadNonNull(repo, pdfA));
        assertArrayEquals(new String[]{"beta", "beta2"}, loadNonNull(repo, pdfB));
        assertNull(repo.loadPdfTexts(pdfC));
    }

    @Test
    public void missingPdfFallsBackToBookIdThenSwitchesToContentIdOnceReadable() throws Exception {
        File cacheDir = folder.newFolder("cache-fallback");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);

        File pdf = new File(folder.getRoot(), "late-arrival/book.pdf");
        File fallbackKey = repo.cacheFile(pdf);

        // bookId = sha256Hex(absolutePath + "|" + length + "|" + lastModified): 64 lowercase hex chars.
        assertTrue(fallbackKey.getParentFile().equals(new File(cacheDir, "reader-text")));
        assertTrue(fallbackKey.getName().matches("[0-9a-f]{64}\\.txt"));

        File otherMissing = new File(folder.getRoot(), "late-arrival/other-missing.pdf");
        assertNotEquals(fallbackKey, repo.cacheFile(otherMissing));

        // Once the file exists and is readable, contentId() succeeds and replaces bookId in cacheFile().
        newPdf("late-arrival/book.pdf", utf8("now present non-empty content"));
        File contentKey = repo.cacheFile(pdf);
        assertNotEquals(fallbackKey, contentKey);
        assertTrue(contentKey.getName().startsWith("content-"));
    }

    @Test
    public void cacheFileIsPureFunctionOfPdfAndDoesNotCreateFileOnDisk() throws Exception {
        File cacheDir = folder.newFolder("cache-pure-lookup");
        TextCacheRepository repo = new TextCacheRepositoryImpl(cacheDir);
        File pdf = newPdf("books/lookup-only.pdf", utf8("lookup only pdf bytes"));

        File key = repo.cacheFile(pdf);
        assertFalse(key.exists());
        assertFalse(key.getParentFile().exists());
        assertEquals(key, repo.cacheFile(pdf));
    }
}
