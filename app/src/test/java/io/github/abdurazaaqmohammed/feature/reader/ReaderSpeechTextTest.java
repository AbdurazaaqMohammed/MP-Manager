package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

public class ReaderSpeechTextTest {

    @Test
    public void removesControlCharactersFromPdfText() {
        assertEquals("Hello wor ld", ReaderEngine.sanitizeSpeechText("Hello\u0000 wor\u0007ld"));
        assertEquals("a b", ReaderEngine.sanitizeSpeechText("a\n\tb"));
    }

    @Test
    public void collapsesWhitespaceAndTrims() {
        assertEquals("one two", ReaderEngine.sanitizeSpeechText("  one   two  "));
    }

    @Test
    public void keepsValidSurrogatePairsAndDropsLoneOnes() {
        String emoji = "\uD83D\uDE00";
        assertEquals("x " + emoji + " y", ReaderEngine.sanitizeSpeechText("x " + emoji + " y"));
        assertEquals("a b", ReaderEngine.sanitizeSpeechText("a\uD83Db"));
    }

    @Test
    public void handlesNullAndEmpty() {
        assertEquals("", ReaderEngine.sanitizeSpeechText(null));
        assertEquals("", ReaderEngine.sanitizeSpeechText("   "));
    }
}
