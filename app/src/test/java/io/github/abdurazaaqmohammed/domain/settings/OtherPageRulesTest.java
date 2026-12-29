package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Assert;
import org.junit.Test;

public class OtherPageRulesTest {

    @Test
    public void checkNowRowVisibleWhenCheckForUpdatesOff() {
        Assert.assertTrue(OtherPageRules.defaultInstance.shouldCheckNowRowVisible(false));
        Assert.assertTrue(OtherPageRules.defaultInstance.shouldCheckNowRowVisible(false));
    }

    @Test
    public void checkNowRowHiddenWhenCheckForUpdatesOn() {
        Assert.assertFalse(OtherPageRules.defaultInstance.shouldCheckNowRowVisible(true));
        Assert.assertFalse(OtherPageRules.defaultInstance.shouldCheckNowRowVisible(true));
    }

    @Test
    public void accentRowEnabledWhenPureBlackOff() {
        Assert.assertTrue(OtherPageRules.defaultInstance.isAccentRowEnabled(false));
        Assert.assertTrue(OtherPageRules.defaultInstance.isAccentRowEnabled(false));
    }

    @Test
    public void accentRowDisabledWhenPureBlackOn() {
        Assert.assertFalse(OtherPageRules.defaultInstance.isAccentRowEnabled(true));
        Assert.assertFalse(OtherPageRules.defaultInstance.isAccentRowEnabled(true));
    }

    @Test
    public void fontIndexKeepsValidIndex() {
        Assert.assertEquals(0, OtherPageRules.defaultInstance.fontIndexOrFirst(0));
        Assert.assertEquals(3, OtherPageRules.defaultInstance.fontIndexOrFirst(3));
    }

    @Test
    public void fontIndexFallsBackToFirstWhenNegative() {
        Assert.assertEquals(0, OtherPageRules.defaultInstance.fontIndexOrFirst(-1));
        Assert.assertEquals(0, OtherPageRules.defaultInstance.fontIndexOrFirst(-7));
    }

    @Test
    public void themeButtonIndexMapsIdsToButtonIndexes() {
        Assert.assertEquals(0, OtherPageRules.defaultInstance.themeButtonIndex("light"));
        Assert.assertEquals(1, OtherPageRules.defaultInstance.themeButtonIndex("dark"));
        Assert.assertEquals(2, OtherPageRules.defaultInstance.themeButtonIndex("black"));
        Assert.assertEquals(3, OtherPageRules.defaultInstance.themeButtonIndex("system"));
    }

    @Test
    public void themeButtonIndexFallsBackToSystemButton() {
        Assert.assertEquals(3, OtherPageRules.defaultInstance.themeButtonIndex("unknown"));
        Assert.assertEquals(3, OtherPageRules.defaultInstance.themeButtonIndex(""));
        Assert.assertEquals(3, OtherPageRules.defaultInstance.themeButtonIndex(null));
    }

    @Test
    public void selectionRequiredWhenNoActivePack() {
        Assert.assertTrue(OtherPageRules.defaultInstance.isSelectionRequired(false));
        Assert.assertTrue(OtherPageRules.defaultInstance.isSelectionRequired(false));
    }

    @Test
    public void selectionNotRequiredWhenActivePackExists() {
        Assert.assertFalse(OtherPageRules.defaultInstance.isSelectionRequired(true));
    }

    @Test
    public void fontIndexKeepsPositiveAndMaxIndexes() {
        Assert.assertEquals(1, OtherPageRules.defaultInstance.fontIndexOrFirst(1));
        Assert.assertEquals(100, OtherPageRules.defaultInstance.fontIndexOrFirst(100));
        Assert.assertEquals(Integer.MAX_VALUE, OtherPageRules.defaultInstance.fontIndexOrFirst(Integer.MAX_VALUE));
        Assert.assertEquals(0, OtherPageRules.defaultInstance.fontIndexOrFirst(0));
    }

    @Test
    public void themeButtonIndexMatchesIdsCaseSensitively() {
        Assert.assertEquals(3, OtherPageRules.defaultInstance.themeButtonIndex("Light"));
        Assert.assertEquals(3, OtherPageRules.defaultInstance.themeButtonIndex("DARK"));
        Assert.assertEquals(3, OtherPageRules.defaultInstance.themeButtonIndex("Black"));
        Assert.assertEquals(0, OtherPageRules.defaultInstance.themeButtonIndex("light"));
    }
}