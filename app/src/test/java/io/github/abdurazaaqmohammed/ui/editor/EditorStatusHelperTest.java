package io.github.abdurazaaqmohammed.ui.editor;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class EditorStatusHelperTest {

    @Test
    public void detectsAndConvertsLineEndings() {
        assertEquals(EditorStatusHelper.LineEnding.LF,
                EditorStatusHelper.detectLineEnding("a\nb\nc"));
        assertEquals(EditorStatusHelper.LineEnding.CRLF,
                EditorStatusHelper.detectLineEnding("a\r\nb\r\nc"));

        assertEquals("a\r\nb\r\nc",
                EditorStatusHelper.convertLineEndings("a\nb\nc", EditorStatusHelper.LineEnding.CRLF));
        assertEquals("a\nb\nc",
                EditorStatusHelper.convertLineEndings("a\r\nb\rc", EditorStatusHelper.LineEnding.LF));
    }

    @Test
    public void parsesJumpTargetsAndSupportsRequiredCharsets() {
        assertArrayEquals(new int[]{0, 0}, EditorStatusHelper.parseJumpTarget("1", 50));
        assertArrayEquals(new int[]{49, 0}, EditorStatusHelper.parseJumpTarget("999", 50));
        assertArrayEquals(new int[]{14, 7}, EditorStatusHelper.parseJumpTarget("15:8", 50));
        assertNull(EditorStatusHelper.parseJumpTarget("abc", 50));
        assertEquals("Ln 15, Col 8", EditorStatusHelper.formatCursorLabel(14, 7));

        assertTrue(EditorStatusHelper.SUPPORTED_CHARSETS.contains("UTF-8"));
        assertTrue(EditorStatusHelper.SUPPORTED_CHARSETS.contains("GBK"));
        assertTrue(EditorStatusHelper.SUPPORTED_CHARSETS.contains("UTF-16"));
        assertTrue(EditorStatusHelper.SUPPORTED_CHARSETS.contains("ISO-8859-1"));
    }
}
