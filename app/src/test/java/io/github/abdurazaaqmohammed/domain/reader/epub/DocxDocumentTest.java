package io.github.abdurazaaqmohammed.domain.reader.epub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import io.github.abdu.domain.reader.epub.DocxDocument;

/** Mirrors the BAKE-SA TextBookEngine test case 7 for DocxDocument (JVM-safe inputs). */
public class DocxDocumentTest {

    @Test
    public void headingsAndParagraphs() throws Exception {
        String documentXml = "<?xml version=\"1.0\"?>"
                + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"
                + "<w:p><w:r><w:t>Intro paragraph.</w:t></w:r></w:p>"
                + "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>Chapter One</w:t></w:r></w:p>"
                + "<w:p><w:r><w:t>Body text here.</w:t></w:r></w:p>"
                + "</w:body></w:document>";
        List<String[]> chapters = DocxDocument.parseDocx(documentXml.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, chapters.size());
        // First flushed chapter body keeps the plain paragraph.
        assertTrue(chapters.get(0)[0].isEmpty());
        assertTrue(chapters.get(0)[1].contains("<p>Intro paragraph.</p>"));
        // The Heading1 paragraph becomes the next chapter heading with h1 html.
        assertEquals("Chapter One", chapters.get(1)[0]);
        assertTrue(chapters.get(1)[1].startsWith("<h1>Chapter One</h1>"));
        assertTrue(chapters.get(1)[1].contains("<p>Body text here.</p>"));
    }
}
