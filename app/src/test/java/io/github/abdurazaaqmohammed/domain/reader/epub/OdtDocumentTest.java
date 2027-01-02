package io.github.abdurazaaqmohammed.domain.reader.epub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import io.github.abdu.domain.reader.epub.OdtDocument;

/** Mirrors the BAKE-SA TextBookEngine test case 8 for OdtDocument (JVM-safe inputs). */
public class OdtDocumentTest {

    @Test
    public void outlineLevelsToHeadings() throws Exception {
        String contentXml = "<?xml version=\"1.0\"?>"
                + "<office:document-content xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\""
                + " xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\"><office:body><office:text>"
                + "<text:h text:outline-level=\"1\">Start</text:h><text:p>Opening words.</text:p>"
                + "<text:h text:outline-level=\"1\">Next Part</text:h><text:p>More words.</text:p>"
                + "</office:text></office:body></office:document-content>";
        List<String[]> chapters = OdtDocument.parseOdt(contentXml.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, chapters.size());
        // outline-level="1" maps to the h1 element.
        assertTrue(chapters.get(0)[1].contains("<h1>Start</h1>"));
        assertTrue(chapters.get(0)[1].contains("<p>Opening words.</p>"));
        assertEquals("Next Part", chapters.get(1)[0]);
        assertTrue(chapters.get(1)[1].contains("<h1>Next Part</h1>"));
    }
}
