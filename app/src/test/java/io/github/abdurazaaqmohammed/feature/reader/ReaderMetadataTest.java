package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import io.github.abdu.domain.reader.core.ReaderFormat;
import io.github.abdu.feature.reader.ReaderMetadata;

public class ReaderMetadataTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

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
    public void readsEpubOpfTitleAuthorSeriesAndSpineCount() throws Exception {
        String opf = "<?xml version=\"1.0\"?>"
                + "<package xmlns:dc=\"http://purl.org/dc/elements/1.1/\" "
                + "xmlns:opf=\"http://www.idpf.org/2007/opf\">"
                + "<metadata>"
                + "<dc:title>The Great Book</dc:title>"
                + "<dc:creator>Wrong Person</dc:creator>"
                + "<dc:creator opf:role=\"aut\">Jane Writer</dc:creator>"
                + "<meta name=\"calibre:series\" content=\"The Saga\"/>"
                + "<meta name=\"calibre:series_index\" content=\"2.5\"/>"
                + "</metadata><manifest>"
                + "<item id=\"a\" href=\"a.xhtml\"/><item id=\"b\" href=\"b.xhtml\"/>"
                + "<item id=\"c\" href=\"c.xhtml\"/></manifest>"
                + "<spine><itemref idref=\"a\"/><itemref idref=\"b\"/><itemref idref=\"c\"/></spine>"
                + "</package>";
        File epub = zipBook("great book.epub", new String[][]{
                {"META-INF/container.xml", "<container><rootfiles><rootfile "
                        + "full-path=\"OPS/book.opf\"/></rootfiles></container>"},
                {"OPS/book.opf", opf}});
        ReaderMetadata.BookInfo info = ReaderMetadata.extract(epub);
        assertEquals(ReaderFormat.EPUB, info.format);
        assertEquals("The Great Book", info.title);
        assertEquals("Jane Writer", info.author);
        assertEquals("The Saga", info.series);
        assertEquals(2.5f, info.seriesIndex, 0.001f);
        assertEquals(3, info.unitCount);
    }

    @Test
    public void readsFb2TitleInfoAndStopsBeforeBody() throws Exception {
        String fb2 = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\">"
                + "<description><title-info>"
                + "<author><first-name>John</first-name><last-name>Night</last-name></author>"
                + "<book-title>Night Tale</book-title>"
                + "<sequence name=\"Chronicles\" number=\"1\"/>"
                + "</title-info></description>"
                + "<body><section><p>Body text that must not be read as metadata.</p></section></body>"
                + "</FictionBook>";
        File file = folder.newFile("tale.fb2");
        try (OutputStreamWriter out = new OutputStreamWriter(new FileOutputStream(file),
                StandardCharsets.UTF_8)) {
            out.write(fb2);
        }
        ReaderMetadata.BookInfo info = ReaderMetadata.extract(file);
        assertEquals(ReaderFormat.FB2, info.format);
        assertEquals("Night Tale", info.title);
        assertEquals("John Night", info.author);
        assertEquals("Chronicles", info.series);
        assertEquals(1f, info.seriesIndex, 0.001f);
    }

    @Test
    public void readsPdfLiteralAndHexInfoStrings() throws Exception {
        String pdf = "%PDF-1.4\n1 0 obj\n<</Title (Literal Title)/Author (Pdf Author)>>\nendobj\n";
        File file = folder.newFile("literal.pdf");
        java.nio.file.Files.write(file.toPath(), pdf.getBytes(StandardCharsets.ISO_8859_1));
        ReaderMetadata.BookInfo info = ReaderMetadata.extract(file);
        assertEquals(ReaderFormat.PDF, info.format);
        assertEquals("Literal Title", info.title);
        assertEquals("Pdf Author", info.author);

        // UTF-16BE hex title "Reader" = FEFF 0052 0065 0061 0064 0065 0072
        String hexPdf = "%PDF-1.4\n1 0 obj\n<</Title <FEFF005200650061006400650072>>>endobj\n";
        File hexFile = folder.newFile("hex.pdf");
        java.nio.file.Files.write(hexFile.toPath(), hexPdf.getBytes(StandardCharsets.ISO_8859_1));
        ReaderMetadata.BookInfo hexInfo = ReaderMetadata.extract(hexFile);
        assertEquals("Reader", hexInfo.title);
    }

    @Test
    public void readsMobiExthAuthorAndTitle() throws Exception {
        File mobi = folder.newFile("book.mobi");
        java.nio.file.Files.write(mobi.toPath(), buildMobi(true));
        ReaderMetadata.BookInfo info = ReaderMetadata.extract(mobi);
        assertEquals(ReaderFormat.MOBI, info.format);
        assertEquals("Mobi Title", info.title);
        assertEquals("Mobi Author", info.author);
        assertEquals(5, info.unitCount);

        File plain = folder.newFile("plain.mobi");
        java.nio.file.Files.write(plain.toPath(), buildMobi(false));
        ReaderMetadata.BookInfo plainInfo = ReaderMetadata.extract(plain);
        assertEquals("Mobi Name", plainInfo.title);
    }

    @Test
    public void readsDocxAndOdtCoreProperties() throws Exception {
        File docx = zipBook("notes.docx", new String[][]{
                {"docProps/core.xml", "<?xml version=\"1.0\"?>"
                        + "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\""
                        + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                        + "<dc:title>Doc Title</dc:title><dc:creator>Doc Author</dc:creator>"
                        + "</cp:coreProperties>"},
                {"word/document.xml", "<w:document/>"}});
        ReaderMetadata.BookInfo docxInfo = ReaderMetadata.extract(docx);
        assertEquals(ReaderFormat.DOCX, docxInfo.format);
        assertEquals("Doc Title", docxInfo.title);
        assertEquals("Doc Author", docxInfo.author);

        File odt = zipBook("notes.odt", new String[][]{
                {"meta.xml", "<?xml version=\"1.0\"?>"
                        + "<office:document-meta xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\""
                        + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><office:meta>"
                        + "<dc:title>Odt Title</dc:title><dc:creator>Odt Author</dc:creator>"
                        + "</office:meta></office:document-meta>"},
                {"content.xml", "<office:document-content/>"}});
        ReaderMetadata.BookInfo odtInfo = ReaderMetadata.extract(odt);
        assertEquals(ReaderFormat.ODT, odtInfo.format);
        assertEquals("Odt Title", odtInfo.title);
        assertEquals("Odt Author", odtInfo.author);
    }

    @Test
    public void txtFallsBackToFileName() throws Exception {
        File txt = folder.newFile("my notes.txt");
        java.nio.file.Files.write(txt.toPath(), "hello".getBytes(StandardCharsets.UTF_8));
        ReaderMetadata.BookInfo info = ReaderMetadata.extract(txt);
        assertEquals(ReaderFormat.TXT, info.format);
        assertEquals("my notes", info.title);
        assertEquals("", info.author);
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
