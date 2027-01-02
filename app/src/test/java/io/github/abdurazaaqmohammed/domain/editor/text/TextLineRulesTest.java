package io.github.abdurazaaqmohammed.domain.editor.text;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.File;
import io.github.abdu.domain.editor.text.TextLineRules;

public class TextLineRulesTest {
    private static final TextLineRules R = TextLineRules.defaultInstance;

    @Test
    public void causeMessageMatchesOriginal() {
        assertEquals("", R.extractExceptionCauseMessage(null));
        IllegalStateException e = new IllegalStateException("disk full");
        assertEquals(e.toString() + "\n\n", R.extractExceptionCauseMessage(e));
    }

    @Test
    public void pathToDotNotationReplacesSeparator() {
        assertEquals(".tmp.file.txt", R.pathToDotNotation(File.separator + "tmp" + File.separator + "file.txt"));
        assertEquals("a.b.c", R.pathToDotNotation("a" + File.separator + "b" + File.separator + "c"));
        assertEquals("plain", R.pathToDotNotation("plain"));
        assertEquals("", R.pathToDotNotation(""));
        assertEquals(null, R.pathToDotNotation(null));
    }
}
