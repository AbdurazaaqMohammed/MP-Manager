package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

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

    /**
     * The smali-to-java item is enabled only when both conditions hold.
     * Combinations: both true, sdk false, smali false, both false.
     */
    @Test
    public void isSmaliToJavaItemEnabled_bothConditions_true() {
        assertTrue(rules.isSmaliToJavaItemEnabled(true, true));
        assertFalse(rules.isSmaliToJavaItemEnabled(true, false));
        assertFalse(rules.isSmaliToJavaItemEnabled(false, true));
        assertFalse(rules.isSmaliToJavaItemEnabled(false, false));
    }

    /**
     * Save is enabled by dirty state in the smali tab and by modified state in other tabs.
     * Combinations: smali dirty, smali clean, other modified, other clean, title flip for java mode.
     */
    @Test
    public void isSaveItemEnabled_smaliDirtyOrOtherModified_true() {
        assertTrue(rules.isSaveItemEnabled(true, true, false));
        assertFalse(rules.isSaveItemEnabled(true, false, true));
        assertTrue(rules.isSaveItemEnabled(false, false, true));
        assertFalse(rules.isSaveItemEnabled(false, true, false));
        assertTrue(rules.isSwitchToSmaliTitle(true));
        assertFalse(rules.isSwitchToSmaliTitle(false));
    }
}
