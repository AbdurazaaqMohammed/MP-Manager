package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.dex.DexMenuActionRules;

/**
 * Behavior tests for {@link DexMenuActionRules}.
 * These tests verify the pure menu-dispatch decisions without Android types.
 * They prove the decision logic works independently of the view layer.
 */
public class DexMenuActionRulesBehaviorTest {

    private final DexMenuActionRules rules = DexMenuActionRules.defaultInstance;

    /**
     * A tab-scoped action runs when the tab area is visible and the index is valid.
     * The first tab, a middle tab, and the last tab all qualify.
     */
    @Test
    public void shouldUseTabScopedActions_visibleAreaWithValidIndex_true() {
        assertTrue(rules.shouldUseTabScopedActions(true, 0, 3));
        assertTrue(rules.shouldUseTabScopedActions(true, 1, 3));
        assertTrue(rules.shouldUseTabScopedActions(true, 2, 3));
    }

    /**
     * A tab-scoped action is rejected when the area is hidden or the index is invalid.
     * Cases: hidden area, index -1, index at tab count, hidden area with invalid index.
     */
    @Test
    public void shouldUseTabScopedActions_hiddenAreaOrBadIndex_false() {
        assertFalse(rules.shouldUseTabScopedActions(false, 0, 3));
        assertFalse(rules.shouldUseTabScopedActions(true, -1, 3));
        assertFalse(rules.shouldUseTabScopedActions(true, 3, 3));
        assertFalse(rules.shouldUseTabScopedActions(false, -1, 0));
    }

    /**
     * A checkable menu item flips its state on every selection.
     * A second flip returns the item to the original state.
     */
    @Test
    public void nextToggleState_checkableSelection_flipsToOppositeState() {
        assertFalse(rules.nextToggleState(true));
        assertTrue(rules.nextToggleState(false));
        assertTrue(rules.nextToggleState(rules.nextToggleState(true)));
        assertFalse(rules.nextToggleState(rules.nextToggleState(false)));
    }

    /**
     * The graph tab always delegates the menu selection to the parent handler.
     * The delegation happens with or without an editor fragment.
     * The graph tab type constant is 2.
     */
    @Test
    public void shouldDelegateToSuper_graphTab_delegatesToParent() {
        assertEquals(2, DexMenuActionRules.GRAPH_TAB_TYPE);
        assertTrue(rules.shouldDelegateToSuper(2, true));
        assertTrue(rules.shouldDelegateToSuper(2, false));
    }

    /**
     * A missing editor fragment sends the selection to the parent handler.
     * A normal tab with a fragment keeps the selection inside the editor.
     */
    @Test
    public void shouldDelegateToSuper_missingFragment_delegatesOtherwiseStays() {
        assertTrue(rules.shouldDelegateToSuper(1, false));
        assertTrue(rules.shouldDelegateToSuper(0, false));
        assertFalse(rules.shouldDelegateToSuper(1, true));
        assertFalse(rules.shouldDelegateToSuper(0, true));
    }
}