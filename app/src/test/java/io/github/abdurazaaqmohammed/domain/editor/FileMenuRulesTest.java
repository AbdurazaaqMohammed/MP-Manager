package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FileMenuRulesTest {

    private final FileMenuRules rules = FileMenuRules.defaultInstance;

    // ---- hasMarkdownExtension (L2520-L2521) ----

    @Test
    public void hasMarkdownExtensionNullIsFalse() {
        assertFalse(rules.hasMarkdownExtension(null));
    }

    @Test
    public void hasMarkdownExtensionEmptyIsFalse() {
        assertFalse(rules.hasMarkdownExtension(""));
        assertFalse(rules.hasMarkdownExtension("   "));
    }

    @Test
    public void hasMarkdownExtensionMdIsTrue() {
        assertTrue(rules.hasMarkdownExtension("notes.md"));
    }

    @Test
    public void hasMarkdownExtensionIsCaseInsensitive() {
        assertTrue(rules.hasMarkdownExtension("NOTES.MD"));
        assertTrue(rules.hasMarkdownExtension("  notes.markdown  "));
    }

    @Test
    public void hasMarkdownExtensionStripsRootSuffix() {
        assertTrue(rules.hasMarkdownExtension("notes.md (root)"));
    }

    @Test
    public void hasMarkdownExtensionOtherExtIsFalse() {
        assertFalse(rules.hasMarkdownExtension("notes.txt"));
        assertFalse(rules.hasMarkdownExtension("md"));
    }

    // ---- isMarkdownEditorMode (L2517-L2522) ----

    @Test
    public void isMarkdownEditorModeSmaliBlocks() {
        assertFalse(rules.isMarkdownEditorMode(true, false, "text.html.markdown", "a.md", null));
    }

    @Test
    public void isMarkdownEditorModeAxmlBlocks() {
        assertFalse(rules.isMarkdownEditorMode(false, true, "text.html.markdown", "a.md", null));
    }

    @Test
    public void isMarkdownEditorModeScopeWins() {
        assertTrue(rules.isMarkdownEditorMode(false, false, "text.html.markdown", "a.txt", "b.txt"));
    }

    @Test
    public void isMarkdownEditorModeFallsBackToNames() {
        assertTrue(rules.isMarkdownEditorMode(false, false, "text.html", "a.md", null));
        assertTrue(rules.isMarkdownEditorMode(false, false, null, null, "doc.markdown"));
    }

    @Test
    public void isMarkdownEditorModeNullNamesIsFalse() {
        assertFalse(rules.isMarkdownEditorMode(false, false, null, null, null));
    }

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

    @Test
    public void isHostAlivePresentIsTrue() {
        assertTrue(rules.isHostAlive(true, false, false));
    }

    @Test
    public void isHostAliveAbsentIsFalse() {
        assertFalse(rules.isHostAlive(false, false, false));
    }

    @Test
    public void isHostAliveFinishingIsFalse() {
        assertFalse(rules.isHostAlive(true, true, false));
    }

    @Test
    public void isHostAliveDestroyedIsFalse() {
        assertFalse(rules.isHostAlive(true, false, true));
    }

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

    @Test
    public void usesEnableEditingLabelLargeNonEditableIsTrue() {
        assertTrue(rules.usesEnableEditingLabel(true, false));
    }

    @Test
    public void usesEnableEditingLabelLargeEditableIsFalse() {
        assertFalse(rules.usesEnableEditingLabel(true, true));
    }

    @Test
    public void usesEnableEditingLabelSmallIsFalse() {
        assertFalse(rules.usesEnableEditingLabel(false, false));
        assertFalse(rules.usesEnableEditingLabel(false, true));
    }
}
