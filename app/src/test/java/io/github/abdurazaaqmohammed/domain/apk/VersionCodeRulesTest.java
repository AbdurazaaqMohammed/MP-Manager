package io.github.abdurazaaqmohammed.domain.apk;

import org.junit.Test;
import org.junit.Assert;
import io.github.abdu.domain.apk.VersionCodeRules;

public class VersionCodeRulesTest {

    private final VersionCodeRules rules = VersionCodeRules.defaultInstance;

    @Test
    public void testGetAndroidVersionDescription_sdk0() {
        Assert.assertEquals("SDK 0", rules.getAndroidVersionDescription(0));
    }

    @Test
    public void testGetAndroidVersionDescription_sdk37() {
        Assert.assertEquals("Android 17 (SDK 37)", rules.getAndroidVersionDescription(37));
    }

    @Test
    public void testGetAndroidVersionDescription_sdkOverflow() {
        Assert.assertEquals("Android 18 (SDK 38)", rules.getAndroidVersionDescription(38));
        Assert.assertEquals("Android 21 (SDK 41)", rules.getAndroidVersionDescription(41));
    }

    @Test
    public void testGetAndroidVersionDescription_negativeSdk() {
        Assert.assertEquals("SDK -1", rules.getAndroidVersionDescription(-1));
    }

    @Test
    public void testGetAndroidVersionDescription_midSdk() {
        Assert.assertEquals("Android 5.0 (SDK 21)", rules.getAndroidVersionDescription(21));
        Assert.assertEquals("Android 1.0 (SDK 1)", rules.getAndroidVersionDescription(1));
    }

    @Test
    public void testIsDowngrade_normalDowngrade() {
        Assert.assertTrue(rules.isDowngrade(200L, 100L));
    }

    @Test
    public void testIsDowngrade_notDowngrade() {
        Assert.assertFalse(rules.isDowngrade(100L, 200L));
    }

    @Test
    public void testIsDowngrade_zeroVsNegative() {
        Assert.assertTrue(rules.isDowngrade(0L, -1L));
        Assert.assertTrue(rules.isDowngrade(-1L, -100L));
    }

    @Test
    public void testIsDowngrade_equalVersions() {
        Assert.assertFalse(rules.isDowngrade(50L, 50L));
        Assert.assertFalse(rules.isDowngrade(0L, 0L));
        Assert.assertFalse(rules.isDowngrade(-50L, -50L));
    }
}
