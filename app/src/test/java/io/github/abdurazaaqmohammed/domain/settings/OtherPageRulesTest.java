package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Assert;
import org.junit.Test;

public class OtherPageRulesTest {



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

}