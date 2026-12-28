package io.github.abdurazaaqmohammed.ui.editor.arsc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import io.github.abdurazaaqmohammed.re.translation.TranslationBottomBarShortcuts;

/**
 * Pure-Java unit tests for TranslationBottomBarShortcuts slot and action validation.
 */
public class TranslationBottomBarShortcutsTest {

    @Test
    public void exposesFiveBottomBarSlotsInOrder() {
        List<String> slots = TranslationBottomBarShortcuts.allSlots();
        assertEquals(5, slots.size());
        assertEquals(TranslationBottomBarShortcuts.SLOT_SELECT_ALL, slots.get(0));
        assertEquals(TranslationBottomBarShortcuts.SLOT_INVERT, slots.get(1));
        assertEquals(TranslationBottomBarShortcuts.SLOT_TRANSLATE, slots.get(2));
        assertEquals(TranslationBottomBarShortcuts.SLOT_JUMP, slots.get(3));
        assertEquals(TranslationBottomBarShortcuts.SLOT_UNTRANSLATED, slots.get(4));
        assertTrue(TranslationBottomBarShortcuts.isValidSlot(TranslationBottomBarShortcuts.SLOT_TRANSLATE));
        assertFalse(TranslationBottomBarShortcuts.isValidSlot("unknown_slot"));
        assertFalse(TranslationBottomBarShortcuts.isValidSlot(null));
    }

    @Test
    public void normalizeActionFallsBackToHintForUnknownValues() {
        assertEquals(TranslationBottomBarShortcuts.ACTION_HINT,
                TranslationBottomBarShortcuts.normalizeAction(null));
        assertEquals(TranslationBottomBarShortcuts.ACTION_HINT,
                TranslationBottomBarShortcuts.normalizeAction("bogus"));
        assertEquals(TranslationBottomBarShortcuts.ACTION_SAVE,
                TranslationBottomBarShortcuts.normalizeAction(TranslationBottomBarShortcuts.ACTION_SAVE));
        assertEquals(TranslationBottomBarShortcuts.ACTION_CHECK,
                TranslationBottomBarShortcuts.normalizeAction(TranslationBottomBarShortcuts.ACTION_CHECK));
        assertEquals(TranslationBottomBarShortcuts.ACTION_CUSTOMIZE,
                TranslationBottomBarShortcuts.normalizeAction(TranslationBottomBarShortcuts.ACTION_CUSTOMIZE));
    }

    @Test
    public void actionsListStartsWithHintAndHasNoDuplicates() {
        List<String> actions = TranslationBottomBarShortcuts.allActions();
        assertEquals(TranslationBottomBarShortcuts.ACTION_HINT, actions.get(0));
        assertEquals(actions.size(), new java.util.LinkedHashSet<>(actions).size());
        assertTrue(actions.contains(TranslationBottomBarShortcuts.ACTION_MINIMIZE));
        assertTrue(actions.contains(TranslationBottomBarShortcuts.ACTION_JUMP_FIRST_UNTRANSLATED));
        assertTrue(actions.contains(TranslationBottomBarShortcuts.ACTION_TOGGLE_NOISE_FILTER));
    }
}
