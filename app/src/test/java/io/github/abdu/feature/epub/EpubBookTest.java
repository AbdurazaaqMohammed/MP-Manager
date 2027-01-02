package io.github.abdu.feature.epub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import io.github.abdu.feature.epub.EpubBook;

/** Small generated EPUB fixtures exercise real container/OPF/extraction code without Android. */
public class EpubBookTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void nestedPackageResolvesPlusPercentNamesFragmentsAndSpineOrder() throws Exception {
        File epub = write(fixture());
        try (EpubBook book = EpubBook.open(epub, temp.newFolder())) {
            assertEquals("Fixture & title", book.title);
            assertEquals(List.of("OPS/text/second.xhtml", "OPS/text/a+b %.xhtml"), book.chapters);
            File original = new File(book.rootDir, book.chapters.get(1));
            String url = book.resourceUrl(original);
            assertTrue(url, url.contains("a+b%20%25.xhtml"));
            assertEquals(original.getCanonicalFile(), book.resolveResource(url + "#part%202"));
            assertEquals(1, book.chapterIndex(book.resolveResource(url)));
        }
    }

    @Test public void compressedOversizedContainerAndOpfFailAndLeaveNoSession() throws Exception {
        for (String metadata : new String[] {"META-INF/container.xml", "OPS/package/book.opf"}) {
            Map<String, String> entries = fixture();
            entries.put(metadata, entries.get(metadata) + " ".repeat(32 * 1024));
            assertRejected(entries, limits(4096, 4096, 64 * 1024, 128 * 1024, 100));
        }
    }

    @Test public void chapterPerEntryTotalAndEntryCountLimitsCleanPartialExtraction() throws Exception {
        Map<String, String> entries = fixture();
        entries.put("OPS/text/second.xhtml", "x".repeat(2049));
        assertRejected(entries, limits(4096, 2048, 4096, 32 * 1024, 100));

        entries = fixture();
        entries.put("OPS/images/one.bin", "x".repeat(2049));
        assertRejected(entries, limits(4096, 4096, 2048, 32 * 1024, 100));

        entries = fixture();
        entries.put("OPS/images/one.bin", "x".repeat(1600));
        entries.put("OPS/images/two.bin", "x".repeat(1600));
        // First resource is written; the second exceeds the remaining total budget.
        assertRejected(entries, limits(4096, 4096, 4096, 3600, 100));
        assertRejected(fixture(), limits(4096, 4096, 4096, 32 * 1024, 2));
    }

    @Test public void invalidPackageZipTraversalAndXmlEntitiesLeaveNoSession() throws Exception {
        Map<String, String> entries = fixture();
        entries.put("OPS/package/book.opf", "<package><manifest>");
        assertRejected(entries, EpubBook.DEFAULT_LIMITS);
        entries = fixture();
        entries.put("../outside.txt", "escape");
        assertRejected(entries, EpubBook.DEFAULT_LIMITS);
        entries = fixture();
        entries.put("META-INF/container.xml", "<!DOCTYPE container [<!ENTITY x SYSTEM "
                + "'https://example.org/entity'>]>" + entries.get("META-INF/container.xml"));
        assertRejected(entries, EpubBook.DEFAULT_LIMITS);
    }

    @Test public void concurrentOpensAndClosesOwnIndependentSessionsAndVirtualOrigins() throws Exception {
        File epub = write(fixture());
        File cache = new File(temp.newFolder(), "shared-cache");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<EpubBook> one = pool.submit(() -> EpubBook.open(epub, cache));
            Future<EpubBook> two = pool.submit(() -> EpubBook.open(epub, cache));
            try (EpubBook first = one.get(5, TimeUnit.SECONDS);
                 EpubBook second = two.get(5, TimeUnit.SECONDS)) {
                assertNotEquals(first.rootDir, second.rootDir);
                File firstFile = first.prepareChapter(0, "<style>body{color:red}</style>");
                File secondFile = second.prepareChapter(0, "<style>body{color:blue}</style>");
                assertNull(first.resolveResource(second.resourceUrl(secondFile)));
                first.close();
                assertFalse(first.rootDir.exists());
                assertTrue(secondFile.isFile());
                assertNotNull(second.resolveResource(second.resourceUrl(secondFile)));
                assertThrows(IOException.class, () -> first.prepareChapter(0, ""));
                assertFalse(firstFile.exists());
            }
            assertEquals(0, cache.list().length);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test public void atomicStyledCopiesRetainUtf8AndOriginalRelativeDirectory() throws Exception {
        Map<String, String> entries = fixture();
        String html = "<html><head></head><body>" + "a".repeat(16383) + "😀é文</body></html>";
        entries.put("OPS/text/second.xhtml", html);
        try (EpubBook book = EpubBook.open(write(entries), temp.newFolder())) {
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                String style = "<style>body{color:red}</style>";
                Future<File> first = pool.submit(() -> book.prepareChapter(0, style));
                Future<File> second = pool.submit(() -> book.prepareChapter(0, style));
                File styled = first.get(5, TimeUnit.SECONDS);
                assertEquals(styled, second.get(5, TimeUnit.SECONDS));
                assertEquals(new File(book.rootDir, "OPS/text").getCanonicalFile(), styled.getParentFile());
                assertEquals(html.replace("</head>", style + "</head>"),
                        Files.readString(styled.toPath(), StandardCharsets.UTF_8));
                assertEquals(html, Files.readString(new File(book.rootDir,
                        book.chapters.get(0)).toPath(), StandardCharsets.UTF_8));
                assertEquals(0, styled.getParentFile().listFiles((dir, name) -> name.endsWith(".part")).length);
                assertEquals(0, book.chapterIndex(styled));
            } finally {
                pool.shutdownNow();
            }
        }
    }

    @Test public void boundaryRejectsNetworkContentRawFilesTraversalAndSiblingSessions() throws Exception {
        try (EpubBook book = EpubBook.open(write(fixture()), temp.newFolder())) {
            File file = new File(book.rootDir, book.chapters.get(0));
            String url = book.resourceUrl(file);
            try (InputStream in = book.openResource(url)) {
                assertEquals('<', in.read());
            }
            String rootUrl = url.substring(0, url.indexOf("/OPS/"));
            for (String blocked : List.of("https://example.org/image.png", "http://epub.invalid/x",
                    "content://provider/file", "data:text/html,hello", "javascript:alert(1)",
                    file.toURI().toString(), rootUrl + "/../outside", rootUrl + "/%2e%2e/outside",
                    url + "?redirect=1", url.replace("epub.invalid", "epub.invalid.evil"),
                    url.replace("epub.invalid", "user@epub.invalid"),
                    url.replace("epub.invalid", "epub.invalid:443"))) {
                assertNull(blocked, book.resolveResource(blocked));
                assertThrows(blocked, IOException.class, () -> book.openResource(blocked));
            }
        }
    }

    private void assertRejected(Map<String, String> entries, EpubBook.Limits limits) throws Exception {
        File epub = write(entries);
        File cache = temp.newFolder();
        assertThrows(Exception.class, () -> EpubBook.open(epub, cache, limits));
        assertEquals("Failed opens must remove their partial session", 0, cache.list().length);
    }

    private static EpubBook.Limits limits(long metadata, long chapter, long entry, long total, int count) {
        return new EpubBook.Limits(metadata, chapter, entry, total, count);
    }

    private File write(Map<String, String> entries) throws IOException {
        File epub = temp.newFile();
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(epub))) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return epub;
    }

    private static Map<String, String> fixture() {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("META-INF/container.xml", "<container><rootfiles><rootfile "
                + "full-path='OPS/package/book.opf'/></rootfiles></container>");
        entries.put("OPS/package/book.opf", "<package xmlns:dc='http://purl.org/dc/elements/1.1/'>"
                + "<metadata><dc:title>Fixture &amp; title</dc:title></metadata><manifest>"
                + "<item id='one' href='../text/a+b%20%25.xhtml#part%202'/>"
                + "<item id='two' href='../text/second.xhtml'/></manifest><spine>"
                + "<itemref idref='two'/><itemref idref='one'/></spine></package>");
        entries.put("OPS/text/a+b %.xhtml", "<html><head></head><body id='part 2'>one</body></html>");
        entries.put("OPS/text/second.xhtml", "<html><head></head><body>two</body></html>");
        return entries;
    }
}
