package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.files.PreviewOptionsRules;

/**
 * Tests for PreviewOptionsRules. Each rule has at least four cases.
 * Cases map to the original FileOpener.java lines shown in the rule comments.
 */
public class PreviewOptionsRulesTest {

    // isValidOptionIndex (FileOpener.java:1675)

    @Test
    public void isValidOptionIndexAcceptsFirstOption() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.isValidOptionIndex(0, 8));
    }

    @Test
    public void isValidOptionIndexAcceptsLastOption() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.isValidOptionIndex(7, 8));
    }

    @Test
    public void isValidOptionIndexRejectsNegativeIndex() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isValidOptionIndex(-1, 8));
    }

    @Test
    public void isValidOptionIndexRejectsIndexAtCount() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isValidOptionIndex(8, 8));
    }

    // isElfMachine (FileOpener.java:1685)

    @Test
    public void isElfMachineAcceptsZero() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.isElfMachine(0));
    }

    @Test
    public void isElfMachineAcceptsPositiveMachine() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.isElfMachine(183));
    }

    @Test
    public void isElfMachineRejectsNegativeMachine() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isElfMachine(-1));
    }

    @Test
    public void isElfMachineRejectsLargeNegativeMachine() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isElfMachine(-183));
    }

    // isInvalidHookEntry (FileOpener.java:1692)

    @Test
    public void isInvalidHookEntryRejectsNullId() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.isInvalidHookEntry(null, "plugin"));
    }

    @Test
    public void isInvalidHookEntryRejectsNullPlugin() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.isInvalidHookEntry("id", null));
    }

    @Test
    public void isInvalidHookEntryRejectsEmptyStrings() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.isInvalidHookEntry("", ""));
    }

    @Test
    public void isInvalidHookEntryAcceptsCompleteEntry() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isInvalidHookEntry("id", "plugin"));
    }

    // usesFallbackTitle (FileOpener.java:1712)

    @Test
    public void usesFallbackTitleRejectsNullTitle() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.usesFallbackTitle(null));
    }

    @Test
    public void usesFallbackTitleRejectsEmptyTitle() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.usesFallbackTitle(""));
    }

    @Test
    public void usesFallbackTitleAcceptsPlainTitle() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.usesFallbackTitle("ELF"));
    }

    @Test
    public void usesFallbackTitleAcceptsTitleWithSpaces() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.usesFallbackTitle("  ELF  "));
    }

    // isArm64Magic (FileOpener.java:1959)

    @Test
    public void isArm64MagicAcceptsArm64Bytes() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.isArm64Magic('A', 'R', 'M', 0x64));
    }

    @Test
    public void isArm64MagicRejectsWrongLastByte() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isArm64Magic('A', 'R', 'M', 0x63));
    }

    @Test
    public void isArm64MagicRejectsWrongFirstByte() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isArm64Magic('a', 'R', 'M', 0x64));
    }

    @Test
    public void isArm64MagicRejectsWrongOrder() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isArm64Magic('R', 'A', 'M', 0x64));
    }

    // isZImageMagic (FileOpener.java:1966)

    @Test
    public void isZImageMagicAcceptsMagicValue() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.isZImageMagic(0x016f2818));
    }

    @Test
    public void isZImageMagicRejectsZero() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isZImageMagic(0));
    }

    @Test
    public void isZImageMagicRejectsNearValue() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isZImageMagic(0x016f2819));
    }

    @Test
    public void isZImageMagicRejectsNegativeValue() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.isZImageMagic(-1));
    }

    // hasBanner (FileOpener.java:2015)

    @Test
    public void hasBannerAcceptsNonEmptyBanner() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.hasBanner("kernel"));
    }

    @Test
    public void hasBannerAcceptsWhitespaceBanner() {
        Assert.assertTrue(PreviewOptionsRules.defaultInstance.hasBanner(" "));
    }

    @Test
    public void hasBannerRejectsEmptyBanner() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.hasBanner(""));
    }

    @Test
    public void hasBannerRejectsNullBanner() {
        Assert.assertFalse(PreviewOptionsRules.defaultInstance.hasBanner(null));
    }
}
