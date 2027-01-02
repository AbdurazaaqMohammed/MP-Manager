package io.github.abdurazaaqmohammed.domain.reader.epub;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import io.github.abdu.domain.reader.epub.BookZipXml;

/** Mirrors the BAKE-SA TextBookEngine test case 14 for BookZipXml (JVM-safe inputs). */
public class BookZipXmlTest {

    @Test
    public void namespaceAwareParsingAndEntryRead() throws Exception {
        ByteArrayOutputStream zipOut = new ByteArrayOutputStream();
        byte[] presentationBytes;
        try (ZipOutputStream zip = new ZipOutputStream(zipOut)) {
            String presentation = "<?xml version=\"1.0\"?>"
                    + "<p:presentation xmlns:p=\"urn:test:presentation\"><p:sld/></p:presentation>";
            presentationBytes = presentation.getBytes(StandardCharsets.UTF_8);
            zip.putNextEntry(new ZipEntry("ppt/presentation.xml"));
            zip.write(presentationBytes);
            zip.closeEntry();
        }
        try (java.util.zip.ZipFile parsed = new java.util.zip.ZipFile(
                tempZip(zipOut.toByteArray()))) {
            // readEntry returns the entry bytes; null for a missing entry.
            assertArrayEquals(presentationBytes, BookZipXml.readEntry(parsed, "ppt/presentation.xml"));
            assertNull(BookZipXml.readEntry(parsed, "ppt/missing.xml"));
        }
        // Parser is namespace-aware with DOCDECL processing off; local() strips prefixes.
        XmlPullParser parser = BookZipXml.xmlParser(new ByteArrayInputStream(presentationBytes));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                assertEquals("presentation", BookZipXml.local(parser));
                assertEquals("urn:test:presentation", parser.getNamespace());
                break;
            }
        }
        // Attribute name with a prefix is stripped by local(parser, index).
        String prefixed = "<a:table xmlns:a=\"urn:test:a\" a:val=\"1\"/>";
        XmlPullParser attrParser = BookZipXml.xmlParser(new ByteArrayInputStream(prefixed.getBytes(StandardCharsets.UTF_8)));
        while (attrParser.next() != XmlPullParser.START_TAG) {
            // advance to the a:table start tag
        }
        assertEquals("table", BookZipXml.local(attrParser));
        assertEquals("val", BookZipXml.local(attrParser, 0));
    }

    private static File tempZip(byte[] bytes) throws Exception {
        File file = File.createTempFile("bookzip", ".zip");
        file.deleteOnExit();
        java.nio.file.Files.write(file.toPath(), bytes);
        return file;
    }
}
