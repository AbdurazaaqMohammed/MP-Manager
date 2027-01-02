package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.dex.OptionsMenuStateRules;

/**
 * Behavior tests for {@link OptionsMenuStateRules}.
 * These tests verify the pure domain rules without Android types.
 * They prove the logic layer works independently of business concerns.
 */
public class OptionsMenuStateRulesBehaviorTest {

    private final OptionsMenuStateRules rules = OptionsMenuStateRules.defaultInstance;

    /**
     * The smali-only item is visible only in the smali tab.
     * Combinations: smali true, java false, graph false, mixed false.
     */
    @Test
    public void isSmaliOnlyItemVisible_smaliTab_true() {
        assertTrue(rules.isSmaliOnlyItemVisible(true));
        assertFalse(rules.isSmaliOnlyItemVisible(false));
        assertFalse(rules.isSmaliOnlyItemVisible(false));
        assertTrue(rules.isSmaliOnlyItemVisible(true));
    }

    /**
     * The view-smali item is visible only in the java tab.
     * Combinations: java true, smali false, graph false, java true again.
     */
    @Test
    public void isViewSmaliItemVisible_javaTab_true() {
        assertTrue(rules.isViewSmaliItemVisible(true));
        assertFalse(rules.isViewSmaliItemVisible(false));
        assertFalse(rules.isViewSmaliItemVisible(false));
        assertTrue(rules.isViewSmaliItemVisible(true));
    }

    /**
     * Text tool items are hidden in the graph tab and visible in other tabs.
     * Combinations: graph false visible, graph true hidden, java false visible, smali false visible.
     */
    @Test
    public void isTextToolItemVisible_graphTab_false() {
        assertTrue(rules.isTextToolItemVisible(false));
        assertFalse(rules.isTextToolItemVisible(true));
        assertTrue(rules.isTextToolItemVisible(false));
        assertTrue(rules.isTextToolItemVisible(false));
    }


}
