package io.github.abdurazaaqmohammed.domain.reader.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import io.github.abdu.domain.reader.core.BookMetadataParser;
import static io.github.abdurazaaqmohammed.testkit.JvmTestSupport.*;

/**
 * Cases baked per B2 test rows 9-10 for the moved parser methods.
 * buildMobi and the u32 helpers mirror ReaderMetadataTest.java:159-225
 * (package-private in feature.reader), unchanged.
 */
public class BookMetadataParserTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    /** Mirrors ReaderMetadataTest.java:23-33 (zipBook). */
    private File zipBook(String name, String[][] entries) throws Exception {
        File file = folder.newFile(name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            for (String[] entry : entries) {
                zip.putNextEntry(new ZipEntry(entry[0]));
                zip.write(entry[1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return file;
    }

    @Test
    public void mobiResolvedTitlePrefersExth503ThenHeaderThenPalmName() throws Exception {
        byte[] withExth = buildMobi(true);
        assertEquals("Mobi Title",
                BookMetadataParser.mobiResolvedTitle(withExth, 94, "windows-1252", "Mobi Name"));
        byte[] plain = buildMobi(false);
        assertEquals("Mobi Name",
                BookMetadataParser.mobiResolvedTitle(plain, 94, "windows-1252", "Mobi Name"));
        // Callers supply the PalmDB name (TextBookEngine reads bytes 0..59);
        // a null palmName with no EXTH/header title resolves to empty.
        assertEquals("",
                BookMetadataParser.mobiResolvedTitle(plain, 94, "windows-1252", null));
    }

    @Test
    public void pdfStringValueLiteralEscapeHexAndAbsent() {
        String literal = "%PDF-1.4\n1 0 obj\n<</Title (Literal Title)/Author (Pdf Author)>>\nendobj\n";
        assertEquals("Literal Title", BookMetadataParser.pdfStringValue(literal, "/Title"));
        assertEquals("Pdf Author", BookMetadataParser.pdfStringValue(literal, "/Author"));
        assertEquals("a)b(c", BookMetadataParser.pdfStringValue("/Title (a\\)b\\(c)", "/Title"));
        assertEquals("n\nt\tr", BookMetadataParser.pdfStringValue("/Title (n\\nt\\tr)", "/Title"));
        // UTF-16BE hex title "Reader" = FEFF 0052 0065 0061 0064 0065 0072
        String hexPdf = "%PDF-1.4\n1 0 obj\n<</Title <FEFF005200650061006400650072>>>endobj\n";
        assertEquals("Reader", BookMetadataParser.pdfStringValue(hexPdf, "/Title"));
        assertNull(BookMetadataParser.pdfStringValue("%PDF-1.4\n<< /Other (x) >>", "/Title"));
    }

    /**
     * Baked per B2 test row 5; zip shapes mirror ReaderMetadataTest.java:123-147.
     */
    @Test
    public void readsDocxAndOdtCoreProperties() throws Exception {
        File docx = zipBook("notes.docx", new String[][]{
                {"docProps/core.xml", "<?xml version=\"1.0\"?>"
                        + "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\""
                        + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                        + "<dc:title>Doc Title</dc:title><dc:creator>Doc Author</dc:creator>"
                        + "</cp:coreProperties>"},
                {"word/document.xml", "<w:document/>"}});
        BookMetadataParser.Info docxInfo = BookMetadataParser.parseDocx(docx);
        assertEquals("Doc Title", docxInfo.title);
        assertEquals("Doc Author", docxInfo.author);

        File odt = zipBook("notes.odt", new String[][]{
                {"meta.xml", "<?xml version=\"1.0\"?>"
                        + "<office:document-meta xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\""
                        + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><office:meta>"
                        + "<dc:title>Odt Title</dc:title><dc:creator>Odt Author</dc:creator>"
                        + "</office:meta></office:document-meta>"},
                {"content.xml", "<office:document-content/>"}});
        BookMetadataParser.Info odtInfo = BookMetadataParser.parseOdt(odt);
        assertEquals("Odt Title", odtInfo.title);
        assertEquals("Odt Author", odtInfo.author);
    }
}
