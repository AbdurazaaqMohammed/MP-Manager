package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Assert;
import org.junit.Test;

/**
 * Behavior tests for OtherPageRules. Each test covers a domain scenario:
 * - Check-now row visibility rule
 * - Accent row enablement rule
 * - Selection required rule
 * - Font index fallback boundary rule
 * - Theme button fallback rule
 */
public class OtherPageRulesBehaviorTest {

    /**
     * Verify the check-now row stays visible only while the update check
     * stays off. Turning the update check on hides the row. The rule is a
     * pure inversion and must give the same answer on repeated calls.
     */
    @Test
    public void checkNowRowVisibleOnlyWhenUpdateCheckIsDisabled() {
        OtherPageRules rules = OtherPageRules.defaultInstance;
        Assert.assertTrue("update check off must show the row",
                rules.shouldCheckNowRowVisible(false));
        Assert.assertFalse("update check on must hide the row",
                rules.shouldCheckNowRowVisible(true));
        Assert.assertTrue("rule must stay stable across calls",
                rules.shouldCheckNowRowVisible(false) == rules.shouldCheckNowRowVisible(false));
    }

    /**
     * Verify the accent row becomes enabled only when the theme is not pure
     * black. Pure black disables the row. The rule depends on one flag only.
     */
    @Test
    public void accentRowEnabledOnlyWhenThemeIsNotPureBlack() {
        OtherPageRules rules = OtherPageRules.defaultInstance;
        Assert.assertTrue("normal theme must enable the row",
                rules.isAccentRowEnabled(false));
        Assert.assertFalse("pure black theme must disable the row",
                rules.isAccentRowEnabled(true));
    }

    /**
     * Verify selection becomes mandatory only while no pack is active.
     * An active pack releases the requirement. The rule reads one flag only.
     */
    @Test
    public void selectionRequiredOnlyWhenNoPackIsActive() {
        OtherPageRules rules = OtherPageRules.defaultInstance;
        Assert.assertTrue("no active pack must require selection",
                rules.isSelectionRequired(false));
        Assert.assertFalse("active pack must release selection",
                rules.isSelectionRequired(true));
    }

    /**
     * Verify the font index rule keeps zero and positive indexes but falls
     * back to the first font below zero. The boundary at zero must hold.
     */
    @Test
    public void fontIndexKeepsZeroAndFallsBackBelowZero() {
        OtherPageRules rules = OtherPageRules.defaultInstance;
        Assert.assertEquals("index 0 must stay 0", 0, rules.fontIndexOrFirst(0));
        Assert.assertEquals("index 1 must stay 1", 1, rules.fontIndexOrFirst(1));
        Assert.assertEquals("index -1 must fall back to 0", 0, rules.fontIndexOrFirst(-1));
        Assert.assertEquals("minimum index must fall back to 0", 0,
                rules.fontIndexOrFirst(Integer.MIN_VALUE));
        Assert.assertEquals("maximum index must stay", Integer.MAX_VALUE,
                rules.fontIndexOrFirst(Integer.MAX_VALUE));
    }

    /**
     * Verify the theme rule maps known ids to button indexes 0, 1, and 2.
     * Unknown, empty, null, and differently cased ids must fall back to the
     * system button index 3.
     */
    @Test
    public void unknownThemeIdAlwaysSelectsSystemButton() {
        OtherPageRules rules = OtherPageRules.defaultInstance;
        Assert.assertEquals("light id must map to button 0", 0, rules.themeButtonIndex("light"));
        Assert.assertEquals("dark id must map to button 1", 1, rules.themeButtonIndex("dark"));
        Assert.assertEquals("black id must map to button 2", 2, rules.themeButtonIndex("black"));
        Assert.assertEquals("unknown id must fall back to button 3", 3, rules.themeButtonIndex("unknown"));
        Assert.assertEquals("empty id must fall back to button 3", 3, rules.themeButtonIndex(""));
        Assert.assertEquals("null id must fall back to button 3", 3, rules.themeButtonIndex(null));
        Assert.assertEquals("wrong case must fall back to button 3", 3, rules.themeButtonIndex("Light"));
    }
}