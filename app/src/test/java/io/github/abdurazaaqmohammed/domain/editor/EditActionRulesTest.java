package io.github.abdurazaaqmohammed.domain.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.EditActionRules;

public class EditActionRulesTest {
    private static final EditActionRules R = EditActionRules.defaultInstance;

    @Test
    public void editableEditorAllowsEveryAction() {
        for (int which = -1; which < 20; which++) {
            assertTrue(R.canRunEditAction(true, which, 15));
        }
    }

    @Test
    public void readOnlyBlocksNormalActionsButNotCopyOrCustomize() {
        assertFalse(R.canRunEditAction(false, 2, 15));
        assertFalse(R.canRunEditAction(false, 12, 15));
        assertTrue(R.canRunEditAction(false, 0, 15));
        assertTrue(R.canRunEditAction(false, 15, 15));
    }

    @Test
    public void titleCaseMatchesOriginalExpression() {
        assertEquals("Hello", R.toTitleCaseLine("HELLO"));
        assertEquals("Abc", R.toTitleCaseLine("abc"));
        assertEquals("A", R.toTitleCaseLine("a"));
    }

    @Test
    public void titleCaseEdgeInputs() {
        assertEquals("", R.toTitleCaseLine(""));
        assertNull(R.toTitleCaseLine(null));
        assertEquals("12ab", R.toTitleCaseLine("12AB"));
    }
}
