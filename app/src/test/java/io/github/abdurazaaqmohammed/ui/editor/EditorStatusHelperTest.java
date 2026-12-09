package io.github.abdurazaaqmohammed.ui.editor;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class EditorStatusHelperTest {

    @Test
    public void formatsCursorAndLineSeparator() {
        assertEquals("Ln 1, Col 1", EditorStatusHelper.formatCursorLabel(0, 0));
        assertEquals("Ln 42, Col 10", EditorStatusHelper.formatCursorLabel(41, 9));
        assertEquals("Ln 1, Col 1", EditorStatusHelper.formatCursorLabel(-5, -2));

        assertEquals("LF", EditorStatusHelper.formatLineSeparatorName("LF"));
        assertEquals("CRLF", EditorStatusHelper.formatLineSeparatorName("CRLF"));
        assertEquals("CR", EditorStatusHelper.formatLineSeparatorName("CR"));
        assertEquals("LF", EditorStatusHelper.formatLineSeparatorName("NONE"));
        assertEquals("LF", EditorStatusHelper.formatLineSeparatorName(null));
    }

    @Test
    public void parsesAndClampsJumpTargets() {
        assertArrayEquals(new int[]{0, 0}, EditorStatusHelper.parseJumpTarget("1", 100));
        assertArrayEquals(new int[]{41, 9}, EditorStatusHelper.parseJumpTarget("42:10", 100));
        assertArrayEquals(new int[]{99, 0}, EditorStatusHelper.parseJumpTarget("500", 100));
        assertArrayEquals(new int[]{0, 0}, EditorStatusHelper.parseJumpTarget("0:0", 10));
        assertNull(EditorStatusHelper.parseJumpTarget("", 10));
        assertNull(EditorStatusHelper.parseJumpTarget("abc", 10));
        assertNull(EditorStatusHelper.parseJumpTarget(null, 10));
    }
}
