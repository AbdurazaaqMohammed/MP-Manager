package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;

public class ReaderFormatTest {

    @Test
    public void mapsKnownExtensions() {
        assertEquals(ReaderFormat.PDF, ReaderFormat.fromExtension("pdf"));
        assertEquals(ReaderFormat.EPUB, ReaderFormat.fromExtension("EPUB"));
        assertEquals(ReaderFormat.MOBI, ReaderFormat.fromExtension("azw3"));
        assertEquals(ReaderFormat.DJVU, ReaderFormat.fromExtension("djvu"));
        assertEquals(ReaderFormat.CBR, ReaderFormat.fromExtension("cbr"));
        assertNull(ReaderFormat.fromExtension("mp3"));
        assertNull(ReaderFormat.fromExtension(""));
    }

    @Test
    public void directReaderExcludesTxt() {
        assertTrue(ReaderFormat.isDirectReaderExt("pdf"));
        assertTrue(ReaderFormat.isDirectReaderExt("epub"));
        assertTrue(ReaderFormat.isDirectReaderExt("djvu"));
        assertTrue(ReaderFormat.isDirectReaderExt("fb2"));
        assertFalse(ReaderFormat.isDirectReaderExt("txt"));
        assertFalse(ReaderFormat.isDirectReaderExt("zip"));
        assertTrue(ReaderFormat.isDirectReaderName("tale.fb2.zip"));
        assertTrue(ReaderFormat.isDirectReaderName("BOOK.FB2.ZIP"));
        assertFalse(ReaderFormat.isDirectReaderName("archive.zip"));
    }

    @Test
    public void fixedPageFormats() {
        assertTrue(ReaderFormat.PDF.isFixedPage());
        assertTrue(ReaderFormat.DJVU.isFixedPage());
        assertTrue(ReaderFormat.CBZ.isFixedPage());
        assertFalse(ReaderFormat.EPUB.isFixedPage());
        assertFalse(ReaderFormat.MOBI.isFixedPage());
        assertTrue(ReaderFormat.DJVU.needsEnginePack);
        assertFalse(ReaderFormat.PDF.needsEnginePack);
    }

    @Test
    public void detectsZipInnerFormats() throws Exception {
        assertEquals(ReaderFormat.EPUB, detectZip("book.epub", new String[][]{
                {"mimetype", "application/epub+zip"},
                {"OEBPS/content.opf", "<package/>"}}));
        assertEquals(ReaderFormat.DOCX, detectZip("doc.docx", new String[][]{
                {"word/document.xml", "<w:document/>"}}));
        assertEquals(ReaderFormat.FB2, detectZip("book.fb2.zip", new String[][]{
                {"book.fb2", "<FictionBook/>"}}));
        assertEquals(ReaderFormat.ODT, detectZip("doc.odt", new String[][]{
                {"content.xml", "<office/>"}, {"META-INF/manifest.xml", "<manifest/>"}}));
        assertEquals(ReaderFormat.CBZ, detectZip("comic.cbz", new String[][]{
                {"001.jpg", "fake"}, {"002.jpg", "fake"}}));
    }

    @Test
    public void extensionAndSignatureFallback() throws Exception {
        File pdf = File.createTempFile("book", ".bin");
        try (FileOutputStream out = new FileOutputStream(pdf)) {
            out.write("%PDF-1.7\n".getBytes("UTF-8"));
        }
        assertEquals(ReaderFormat.PDF, ReaderFormat.detect(pdf));
        assertEquals("pdf", ReaderFormat.extensionOf("a/b/Book.PDF"));
        assertEquals("", ReaderFormat.extensionOf("README"));
    }

    @Test
    public void compoundOfficeContainersRouteToReader() {
        assertTrue(ReaderFormat.isDirectReaderName("report.xlsx.zip"));
        assertTrue(ReaderFormat.isDirectReaderName("deck.PPTX.ZIP"));
        assertFalse(ReaderFormat.isDirectReaderName("archive.zip"));
    }

    @Test
    public void detectPrefersContentOverLyingOrMissingExtension() throws Exception {
        // Claimed xlsx, EPUB inside: content wins over the name.
        assertEquals(ReaderFormat.EPUB, detectZip("fake.xlsx", new String[][]{
                {"mimetype", "application/epub+zip"},
                {"OEBPS/content.opf", "<package/>"}}));
        // Honest claims keep resolving through inner markers.
        assertEquals(ReaderFormat.XLSX, detectZip("book.xlsx", new String[][]{
                {"xl/workbook.xml", "<workbook/>"}}));
        assertEquals(ReaderFormat.PPTX, detectZip("deck.pptx", new String[][]{
                {"ppt/presentation.xml", "<presentation/>"}}));
        // Compound office container name.
        assertEquals(ReaderFormat.XLSX, detectZip("report.xlsx.zip", new String[][]{
                {"xl/workbook.xml", "<workbook/>"}}));
        // Staged-copy style name without any extension still sniffs.
        assertEquals(ReaderFormat.XLSX, detectZip("staged_1700000000_ab12cd34_file", new String[][]{
                {"xl/workbook.xml", "<workbook/>"}}));
    }

    private ReaderFormat detectZip(String name, String[][] entries) throws Exception {
        File file = File.createTempFile("reader-format-", "-" + name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            for (String[] entry : entries) {
                zip.putNextEntry(new ZipEntry(entry[0]));
                zip.write(entry[1].getBytes("UTF-8"));
                zip.closeEntry();
            }
        }
        ReaderFormat format = ReaderFormat.detect(file);
        file.delete();
        return format;
    }
}
