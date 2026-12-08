package io.github.abdurazaaqmohammed.ui.editor;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class EditorStatusHelperTest {

    @Test
    public void detectsAndConvertsLineEndings() {
        assertEquals(EditorStatusHelper.LineEnding.LF,
                EditorStatusHelper.detectLineEnding("a\nb\nc"));
        assertEquals(EditorStatusHelper.LineEnding.CRLF,
                EditorStatusHelper.detectLineEnding("a\r\nb\r\nc"));
        assertEquals(EditorStatusHelper.LineEnding.CRLF,
                EditorStatusHelper.detectLineEnding("a\r\nb\r\nc\nd"));
        assertEquals(EditorStatusHelper.LineEnding.LF,
                EditorStatusHelper.detectLineEnding(null));

        assertEquals("a\r\nb\r\nc",
                EditorStatusHelper.convertLineEndings("a\nb\nc", EditorStatusHelper.LineEnding.CRLF));
        assertEquals("a\nb\nc",
                EditorStatusHelper.convertLineEndings("a\r\nb\rc", EditorStatusHelper.LineEnding.LF));
    }

    @Test
    public void detectionIsBoundedForLargeSingleLineDocuments() {
        StringBuilder huge = new StringBuilder(EditorStatusHelper.LINE_ENDING_SAMPLE_LIMIT + 1024);
        for (int i = 0; i < EditorStatusHelper.LINE_ENDING_SAMPLE_LIMIT + 1024; i++) huge.append('a');
        assertEquals(EditorStatusHelper.LineEnding.LF,
                EditorStatusHelper.detectLineEnding(huge));
    }

    @Test
    public void parsesJumpTargets() {
        assertArrayEquals(new int[]{0, 0}, EditorStatusHelper.parseJumpTarget("1", 50));
        assertArrayEquals(new int[]{49, 0}, EditorStatusHelper.parseJumpTarget("999", 50));
        assertArrayEquals(new int[]{14, 7}, EditorStatusHelper.parseJumpTarget("15:8", 50));
        assertArrayEquals(new int[]{0, 0}, EditorStatusHelper.parseJumpTarget(" 1:1 ", 50));
        assertNull(EditorStatusHelper.parseJumpTarget("abc", 50));
        assertNull(EditorStatusHelper.parseJumpTarget("0", 50));
        assertNull(EditorStatusHelper.parseJumpTarget("1:0", 50));
        assertEquals("Ln 15, Col 8", EditorStatusHelper.formatCursorLabel(14, 7));
    }
}
