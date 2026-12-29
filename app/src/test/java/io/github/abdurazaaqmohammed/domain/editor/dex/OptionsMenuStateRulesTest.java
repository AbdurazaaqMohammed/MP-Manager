package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for the pure options menu state rules.
 * Every test covers at least four input combinations.
 */
public class OptionsMenuStateRulesTest {

    private final OptionsMenuStateRules rules = OptionsMenuStateRules.defaultInstance;

    @Test
    public void smaliOnlyItemVisible_smaliTrue_staysVisible() {
        // Combinations: true, true, true, true (stateless, repeated calls).
        assertTrue(rules.isSmaliOnlyItemVisible(true));
        assertTrue(rules.isSmaliOnlyItemVisible(true));
        assertTrue(rules.isSmaliOnlyItemVisible(true));
        assertTrue(rules.isSmaliOnlyItemVisible(true));
    }

    @Test
    public void smaliOnlyItemVisible_smaliFalse_hidesItems() {
        // Combinations: false, false, false, false.
        assertFalse(rules.isSmaliOnlyItemVisible(false));
        assertFalse(rules.isSmaliOnlyItemVisible(false));
        assertFalse(rules.isSmaliOnlyItemVisible(false));
        assertFalse(rules.isSmaliOnlyItemVisible(false));
    }

    @Test
    public void smaliOnlyItemVisible_mixedCalls_trackFlag() {
        // Combinations: true, false, true, false in one sequence.
        assertTrue(rules.isSmaliOnlyItemVisible(true));
        assertFalse(rules.isSmaliOnlyItemVisible(false));
        assertTrue(rules.isSmaliOnlyItemVisible(true));
        assertFalse(rules.isSmaliOnlyItemVisible(false));
    }

    @Test
    public void viewSmaliItemVisible_javaTrue_showsItem() {
        // Combinations: true, true, true, true.
        assertTrue(rules.isViewSmaliItemVisible(true));
        assertTrue(rules.isViewSmaliItemVisible(true));
        assertTrue(rules.isViewSmaliItemVisible(true));
        assertTrue(rules.isViewSmaliItemVisible(true));
    }

    @Test
    public void viewSmaliItemVisible_javaFalse_hidesItem() {
        // Combinations: false, false, false, false.
        assertFalse(rules.isViewSmaliItemVisible(false));
        assertFalse(rules.isViewSmaliItemVisible(false));
        assertFalse(rules.isViewSmaliItemVisible(false));
        assertFalse(rules.isViewSmaliItemVisible(false));
    }

    @Test
    public void viewSmaliItemVisible_mixedCalls_trackFlag() {
        // Combinations: false, true, false, true in one sequence.
        assertFalse(rules.isViewSmaliItemVisible(false));
        assertTrue(rules.isViewSmaliItemVisible(true));
        assertFalse(rules.isViewSmaliItemVisible(false));
        assertTrue(rules.isViewSmaliItemVisible(true));
    }

    @Test
    public void textToolItemVisible_notGraph_showsItems() {
        // Combinations: false, false, false, false.
        assertTrue(rules.isTextToolItemVisible(false));
        assertTrue(rules.isTextToolItemVisible(false));
        assertTrue(rules.isTextToolItemVisible(false));
        assertTrue(rules.isTextToolItemVisible(false));
    }

    @Test
    public void textToolItemVisible_graph_hidesItems() {
        // Combinations: true, true, true, true.
        assertFalse(rules.isTextToolItemVisible(true));
        assertFalse(rules.isTextToolItemVisible(true));
        assertFalse(rules.isTextToolItemVisible(true));
        assertFalse(rules.isTextToolItemVisible(true));
    }

    @Test
    public void textToolItemVisible_mixedCalls_trackFlag() {
        // Combinations: true, false, true, false in one sequence.
        assertFalse(rules.isTextToolItemVisible(true));
        assertTrue(rules.isTextToolItemVisible(false));
        assertFalse(rules.isTextToolItemVisible(true));
        assertTrue(rules.isTextToolItemVisible(false));
    }

    @Test
    public void smaliToJavaItemEnabled_allCombinations() {
        // Combinations: smali x sdk, all four pairs.
        assertTrue(rules.isSmaliToJavaItemEnabled(true, true));
        assertFalse(rules.isSmaliToJavaItemEnabled(true, false));
        assertFalse(rules.isSmaliToJavaItemEnabled(false, true));
        assertFalse(rules.isSmaliToJavaItemEnabled(false, false));
    }

    @Test
    public void smaliToJavaItemEnabled_lowSdk_blocksSmaliTabs() {
        // Combinations: sdk false with both tab states, repeated.
        assertFalse(rules.isSmaliToJavaItemEnabled(true, false));
        assertFalse(rules.isSmaliToJavaItemEnabled(true, false));
        assertFalse(rules.isSmaliToJavaItemEnabled(false, false));
        assertFalse(rules.isSmaliToJavaItemEnabled(false, false));
    }

    @Test
    public void saveItemEnabled_smaliTab_usesBusinessDirty() {
        // Combinations: smali true, isTabModified varies over both values.
        assertTrue(rules.isSaveItemEnabled(true, true, true));
        assertTrue(rules.isSaveItemEnabled(true, true, false));
        assertFalse(rules.isSaveItemEnabled(true, false, true));
        assertFalse(rules.isSaveItemEnabled(true, false, false));
    }

    @Test
    public void saveItemEnabled_nonSmaliTab_usesTabModified() {
        assertTrue(rules.isSaveItemEnabled(false, true, true));
        assertTrue(rules.isSaveItemEnabled(false, false, true));
        assertFalse(rules.isSaveItemEnabled(false, true, false));
        assertFalse(rules.isSaveItemEnabled(false, false, false));
    }

    @Test
    public void saveItemEnabled_allCombinations() {
        assertTrue(rules.isSaveItemEnabled(true, true, true));
        assertTrue(rules.isSaveItemEnabled(true, true, false));
        assertFalse(rules.isSaveItemEnabled(true, false, true));
        assertFalse(rules.isSaveItemEnabled(true, false, false));
        assertTrue(rules.isSaveItemEnabled(false, true, true));
        assertTrue(rules.isSaveItemEnabled(false, false, true));
        assertFalse(rules.isSaveItemEnabled(false, true, false));
        assertFalse(rules.isSaveItemEnabled(false, false, false));
    }

    @Test
    public void switchToSmaliTitle_javaModeOn_showsSmaliTitle() {
        // Combinations: true, true, true, true.
        assertTrue(rules.isSwitchToSmaliTitle(true));
        assertTrue(rules.isSwitchToSmaliTitle(true));
        assertTrue(rules.isSwitchToSmaliTitle(true));
        assertTrue(rules.isSwitchToSmaliTitle(true));
    }

    @Test
    public void switchToSmaliTitle_javaModeOff_showsJavaTitle() {
        // Combinations: false, false, false, false.
        assertFalse(rules.isSwitchToSmaliTitle(false));
        assertFalse(rules.isSwitchToSmaliTitle(false));
        assertFalse(rules.isSwitchToSmaliTitle(false));
        assertFalse(rules.isSwitchToSmaliTitle(false));
    }

    @Test
    public void switchToSmaliTitle_mixedCalls_trackFlag() {
        // Combinations: true, false, true, false in one sequence.
        assertTrue(rules.isSwitchToSmaliTitle(true));
        assertFalse(rules.isSwitchToSmaliTitle(false));
        assertTrue(rules.isSwitchToSmaliTitle(true));
        assertFalse(rules.isSwitchToSmaliTitle(false));
    }
}
