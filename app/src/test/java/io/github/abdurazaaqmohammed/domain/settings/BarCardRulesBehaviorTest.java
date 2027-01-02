package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.settings.BarCardRules;

/**
 * Behavior tests for BarCardRules. Each test covers a domain scenario:
 * - Move up and move down boundary rules
 * - Add button size limit
 * - Remove row minimum requirement
 * - Index clamping at boundaries
 */
public class BarCardRulesBehaviorTest {

    /**
     * Verify the rule blocks move up at the first row and allows it elsewhere.
     * Move up is gated by index > 0 only.
     */
    @Test
    public void canMoveUpBlocksFirstRowAllowsOthers() {
        BarCardRules rules = BarCardRules.defaultInstance;
        Assert.assertFalse("index 0 must block move up", rules.canMoveUp(0));
        Assert.assertTrue("index 1 must allow move up", rules.canMoveUp(1));
        Assert.assertTrue("index 50 must allow move up", rules.canMoveUp(50));
    }

    /**
     * Verify the rule blocks move down at the last row and allows it elsewhere.
     * Move down is gated by index < size - 1 only.
     */
    @Test
    public void canMoveDownBlocksLastRowAllowsOthers() {
        BarCardRules rules = BarCardRules.defaultInstance;
        Assert.assertTrue("index 0 of 3 must allow move down", rules.canMoveDown(0, 3));
        Assert.assertTrue("index 1 of 3 must allow move down", rules.canMoveDown(1, 3));
        Assert.assertFalse("last index 2 of 3 must block move down", rules.canMoveDown(2, 3));
    }

    /**
     * Verify add is enabled only while the current count stays below the maximum.
     * When size reaches maxButtons the add action must be blocked.
     */
    @Test
    public void canAddButtonEnabledBelowMaxDisabledAtMax() {
        BarCardRules rules = BarCardRules.defaultInstance;
        Assert.assertTrue("empty list must allow add with max 4", rules.canAddButton(0, 4));
        Assert.assertTrue("size 3 must allow add with max 4", rules.canAddButton(3, 4));
        Assert.assertFalse("size 4 must block add with max 4", rules.canAddButton(4, 4));
        Assert.assertFalse("size 5 must block add with max 4", rules.canAddButton(5, 4));
    }

    /**
     * Verify remove is blocked when there is one or zero rows and enabled with more.
     * Remove requires size > 1 so at least two rows survive after removal.
     */
    @Test
    public void canRemoveRowBlockedWithOneRowEnabledWithTwo() {
        BarCardRules rules = BarCardRules.defaultInstance;
        Assert.assertFalse("size 0 must block remove", rules.canRemoveRow(0));
        Assert.assertFalse("size 1 must block remove", rules.canRemoveRow(1));
        Assert.assertTrue("size 2 must allow remove", rules.canRemoveRow(2));
        Assert.assertTrue("size 10 must allow remove", rules.canRemoveRow(10));
    }

    /**
     * Verify index clamping maps negative and out-of-bounds values to zero
     * while keeping valid indices intact.
     */
    @Test
    public void clampSelectedIndexClampsBoundariesReturnsValid() {
        BarCardRules rules = BarCardRules.defaultInstance;
        Assert.assertEquals("negative index maps to 0", 0, rules.clampSelectedIndex(-5, 10));
        Assert.assertEquals("out-of-bounds index maps to 0", 0, rules.clampSelectedIndex(10, 10));
        Assert.assertEquals("valid index 0 stays 0", 0, rules.clampSelectedIndex(0, 10));
        Assert.assertEquals("valid index 4 stays 4", 4, rules.clampSelectedIndex(4, 10));
        Assert.assertEquals("last valid index 9 stays 9", 9, rules.clampSelectedIndex(9, 10));
    }
}
