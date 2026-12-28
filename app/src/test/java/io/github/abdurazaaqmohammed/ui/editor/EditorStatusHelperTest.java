package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.core.EditorStatusHelper;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class EditorStatusHelperTest {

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
        assertEquals("Ln 1, Col 1", EditorStatusHelper.formatCursorLabel(-5, -5));
    }
}
