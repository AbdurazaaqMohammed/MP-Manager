package io.github.abdurazaaqmohammed.domain.editor.text;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.editor.text.SyntaxFileNames;

/**
 * Bake case 11 from SC.md test case list (mirrors UnifiedEditorFragment.java:2684).
 */
public class SyntaxFileNamesTest {

    @Test
    public void cases11() {
        assertEquals("My_Grammar.tmLanguage.json", SyntaxFileNames.suggestedExportFileName("My Grammar", false));
        assertEquals("syntax.mtsx", SyntaxFileNames.suggestedExportFileName(null, true));
        assertEquals("syntax.mtsx", SyntaxFileNames.suggestedExportFileName("___", true));
    }
}