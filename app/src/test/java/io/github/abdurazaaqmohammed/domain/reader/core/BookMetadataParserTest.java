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

    /** Minimal PalmDB + record0 (264-byte MOBI header) with optional EXTH. */
    static byte[] buildMobi(boolean withExth) throws Exception {
        java.io.ByteArrayOutputStream rec0 = new java.io.ByteArrayOutputStream();
        rec0.write(new byte[16]); // PalmDOC header, filled below
        byte[] mobiHeader = new byte[264];
        System.arraycopy("MOBI".getBytes(StandardCharsets.ISO_8859_1), 0, mobiHeader, 0, 4);
        putU32(mobiHeader, 4, 264);
        putU32(mobiHeader, 8, 2);
        putU32(mobiHeader, 12, 1252);
        putU32(mobiHeader, 20, 6);
        rec0.write(mobiHeader);
        if (withExth) {
            byte[] author = "Mobi Author".getBytes(StandardCharsets.ISO_8859_1);
            byte[] title = "Mobi Title".getBytes(StandardCharsets.ISO_8859_1);
            int exthLen = 12 + (8 + author.length) + (8 + title.length);
            rec0.write("EXTH".getBytes(StandardCharsets.ISO_8859_1));
            writeU32(rec0, exthLen);
            writeU32(rec0, 2);
            writeU32(rec0, 100);
            writeU32(rec0, 8 + author.length);
            rec0.write(author);
            writeU32(rec0, 503);
            writeU32(rec0, 8 + title.length);
            rec0.write(title);
        }
        byte[] rec0Bytes = rec0.toByteArray();
        putU16(rec0Bytes, 0, 2);   // compression PalmDOC (irrelevant here)
        putU32(rec0Bytes, 4, 100); // text length
        putU16(rec0Bytes, 8, 5);   // text records -> unitCount

        byte[] textRecord = "hello".getBytes(StandardCharsets.ISO_8859_1);
        int headerSize = 78;
        int rec0Offset = headerSize + 2 * 8;
        int rec1Offset = rec0Offset + rec0Bytes.length;
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] header = new byte[headerSize];
        byte[] name = "Mobi Name".getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(name, 0, header, 0, name.length);
        putU16(header, 76, 2);
        out.write(header);
        writeU32(out, rec0Offset);
        out.write(new byte[4]);
        writeU32(out, rec1Offset);
        out.write(new byte[4]);
        out.write(rec0Bytes);
        out.write(textRecord);
        return out.toByteArray();
    }

    private static void putU32(byte[] data, int offset, int value) {
        data[offset] = (byte) (value >> 24);
        data[offset + 1] = (byte) (value >> 16);
        data[offset + 2] = (byte) (value >> 8);
        data[offset + 3] = (byte) value;
    }

    private static void putU16(byte[] data, int offset, int value) {
        data[offset] = (byte) (value >> 8);
        data[offset + 1] = (byte) value;
    }

    private static void writeU32(java.io.ByteArrayOutputStream out, int value) throws Exception {
        out.write((value >> 24) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write(value & 0xFF);
    }
}
