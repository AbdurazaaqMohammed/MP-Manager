package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.editor.FileMenuRules;

public class FileMenuRulesTest {

    private final FileMenuRules rules = FileMenuRules.defaultInstance;

    // ---- hasMarkdownExtension (L2520-L2521) ----







    // ---- isMarkdownEditorMode (L2517-L2522) ----






    // ---- resolveViewTitle (L2528-L2529) ----

    @Test
    public void resolveViewTitlePrefersFileName() {
        assertEquals("a.md", rules.resolveViewTitle("a.md", "b"));
    }

    @Test
    public void resolveViewTitleFallsBackToTitle() {
        assertEquals("b", rules.resolveViewTitle(null, "b"));
        assertEquals("b", rules.resolveViewTitle("", "b"));
    }

    @Test
    public void resolveViewTitleDefaultWhenBothEmpty() {
        assertEquals("Markdown", rules.resolveViewTitle(null, null));
        assertEquals("Markdown", rules.resolveViewTitle("", ""));
    }

    // ---- hasText (L2536) ----

    @Test
    public void hasTextNullIsFalse() {
        assertFalse(rules.hasText(null));
    }

    @Test
    public void hasTextEmptyIsFalse() {
        assertFalse(rules.hasText(""));
    }

    @Test
    public void hasTextWhitespaceIsTrue() {
        assertTrue(rules.hasText(" "));
    }

    @Test
    public void hasTextValueIsTrue() {
        assertTrue(rules.hasText("/root/file"));
    }

    // ---- isHostAlive (L2557, L2579) ----





    // ---- showsReadOnlyToggle (L2424) ----

    @Test
    public void showsReadOnlyToggleJavaTypeIsFalse() {
        assertFalse(rules.showsReadOnlyToggle(1, 1));
    }

    @Test
    public void showsReadOnlyToggleOtherTypeIsTrue() {
        assertTrue(rules.showsReadOnlyToggle(0, 1));
        assertTrue(rules.showsReadOnlyToggle(2, 1));
    }

    @Test
    public void showsReadOnlyToggleNegativeTypeIsTrue() {
        assertTrue(rules.showsReadOnlyToggle(-1, 1));
    }

    // ---- usesEnableEditingLabel (L2426) ----



}
