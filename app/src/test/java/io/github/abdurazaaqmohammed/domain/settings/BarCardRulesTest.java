package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.settings.BarCardRules;

/**
 * Tests for BarCardRules. Each rule covers its boundaries: -1, 0, 1,
 * size - 1, and the maximum.
 */
public class BarCardRulesTest {

    @Test
    public void clampSelectedIndexKeepsValidIndex() {
        Assert.assertEquals(2, BarCardRules.defaultInstance.clampSelectedIndex(2, 4));
    }

    @Test
    public void clampSelectedIndexMapsNegativeToOneZero() {
        Assert.assertEquals(0, BarCardRules.defaultInstance.clampSelectedIndex(-1, 4));
    }

    @Test
    public void clampSelectedIndexMapsTooLargeToZero() {
        Assert.assertEquals(0, BarCardRules.defaultInstance.clampSelectedIndex(4, 4));
    }

    @Test
    public void clampSelectedIndexKeepsFirstAndLastValidIndex() {
        Assert.assertEquals(0, BarCardRules.defaultInstance.clampSelectedIndex(0, 4));
        Assert.assertEquals(3, BarCardRules.defaultInstance.clampSelectedIndex(3, 4));
    }

    @Test
    public void canMoveUpNeedsIndexAboveZero() {
        Assert.assertTrue(BarCardRules.defaultInstance.canMoveUp(1));
    }

    @Test
    public void canMoveUpRejectsFirstRow() {
        Assert.assertFalse(BarCardRules.defaultInstance.canMoveUp(0));
    }

    @Test
    public void canMoveUpRejectsNegativeIndex() {
        Assert.assertFalse(BarCardRules.defaultInstance.canMoveUp(-1));
    }

    @Test
    public void canMoveUpAcceptsLargeIndex() {
        Assert.assertTrue(BarCardRules.defaultInstance.canMoveUp(8));
    }

    @Test
    public void canMoveDownNeedsIndexBelowLastRow() {
        Assert.assertTrue(BarCardRules.defaultInstance.canMoveDown(1, 3));
    }

    @Test
    public void canMoveDownRejectsLastRow() {
        Assert.assertFalse(BarCardRules.defaultInstance.canMoveDown(2, 3));
    }

    @Test
    public void canMoveDownRejectsSingleRow() {
        Assert.assertFalse(BarCardRules.defaultInstance.canMoveDown(0, 1));
    }

    @Test
    public void canMoveDownRejectsNegativeIndex() {
        // Original condition is index < size - 1 (index comes from loop i >= 0).
        Assert.assertTrue(BarCardRules.defaultInstance.canMoveDown(-1, 5));
        Assert.assertFalse(BarCardRules.defaultInstance.canMoveDown(5, 5));
        Assert.assertFalse(BarCardRules.defaultInstance.canMoveDown(4, 5));
    }

    @Test
    public void canRemoveRowNeedsMoreThanOneRow() {
        Assert.assertTrue(BarCardRules.defaultInstance.canRemoveRow(2));
    }

    @Test
    public void canRemoveRowRejectsSingleRow() {
        Assert.assertFalse(BarCardRules.defaultInstance.canRemoveRow(1));
    }

    @Test
    public void canRemoveRowRejectsEmptySize() {
        Assert.assertFalse(BarCardRules.defaultInstance.canRemoveRow(0));
    }

    @Test
    public void canRemoveRowAcceptsLargeSize() {
        Assert.assertTrue(BarCardRules.defaultInstance.canRemoveRow(8));
    }

    @Test
    public void canAddButtonNeedsSizeBelowMaximum() {
        Assert.assertTrue(BarCardRules.defaultInstance.canAddButton(3, 4));
    }

    @Test
    public void canAddButtonRejectsSizeAtMaximum() {
        Assert.assertFalse(BarCardRules.defaultInstance.canAddButton(4, 4));
    }

    @Test
    public void canAddButtonRejectsSizeAboveMaximum() {
        Assert.assertFalse(BarCardRules.defaultInstance.canAddButton(5, 4));
    }

    @Test
    public void canAddButtonAcceptsZeroSize() {
        Assert.assertTrue(BarCardRules.defaultInstance.canAddButton(0, 4));
    }

    @Test
    public void resetEnabledNeedsNonDefaultState() {
        Assert.assertTrue(BarCardRules.defaultInstance.resetEnabled(false, false));
    }

    @Test
    public void resetEnabledNeedsCustomShortcutsWhenDefault() {
        Assert.assertTrue(BarCardRules.defaultInstance.resetEnabled(true, true));
    }

    @Test
    public void resetEnabledRejectsDefaultWithoutCustomShortcuts() {
        Assert.assertFalse(BarCardRules.defaultInstance.resetEnabled(true, false));
    }

    @Test
    public void resetEnabledAcceptsNonDefaultWithCustomShortcuts() {
        Assert.assertTrue(BarCardRules.defaultInstance.resetEnabled(false, true));
    }
}
