package io.github.abdurazaaqmohammed.domain.reader.epub;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.reader.epub.RtfDocument;

/** Mirrors the BAKE-SA TextBookEngine test case 6 for RtfDocument (JVM-safe inputs). */
public class RtfDocumentTest {

    @Test
    public void paragraphsUnicodeAndFonttblSkip() {
        String rtf = "{\\rtf1\\ansi {\\fonttbl {\\f0 Arial;}}"
                + "\\f0 First paragraph with caf\\'e9.\\par"
                + "Second \\u1055\\u1088\\u1080\\u1074\\u1077\\u1090 line.\\par}";
        String text = RtfDocument.rtfToText(rtf);
        assertTrue(text.contains("First paragraph"));
        assertTrue(text.contains("café"));
        assertTrue(text.contains("Привет"));
        assertFalse(text.contains("fonttbl"));
        assertFalse(text.contains("Arial"));
    }
}
