package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHintPolicy;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class EditorLongPressHintsTest {

    @Test
    public void prefKey_isUniquePerEditorAndTrimmed() {
        String a = EditorLongPressHintPolicy.prefKey("text_editor");
        String b = EditorLongPressHintPolicy.prefKey("dex_editor");
        assertEquals("hide_text_editor", a);
        assertEquals("hide_dex_editor", b);
        assertNotEquals(a, b);
        assertEquals("hide_hex_editor", EditorLongPressHintPolicy.prefKey("  hex_editor "));
    }

    @Test
    public void shouldShowHint_showsEveryTimeUnlessDismissedOrRestoredOrEmpty() {
        assertTrue(EditorLongPressHintPolicy.shouldShowHint(false, false, 1));
        assertTrue(EditorLongPressHintPolicy.shouldShowHint(false, false, 3));
        assertFalse(EditorLongPressHintPolicy.shouldShowHint(true, false, 2));
        assertFalse(EditorLongPressHintPolicy.shouldShowHint(false, true, 2));
        assertFalse(EditorLongPressHintPolicy.shouldShowHint(false, false, 0));
    }

    @Test
    public void shouldShowHint_suppressesRepeatWithinSameSession() {
        assertTrue(EditorLongPressHintPolicy.shouldShowHint(false, false, false, 2));
        assertFalse(EditorLongPressHintPolicy.shouldShowHint(false, false, true, 2));
    }
}
