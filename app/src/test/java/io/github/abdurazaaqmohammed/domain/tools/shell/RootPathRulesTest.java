package io.github.abdurazaaqmohammed.domain.tools.shell;

import org.junit.Test;
import org.junit.Assert;
import io.github.abdu.domain.tools.shell.RootPathRules;

/**
 * Tests for RootPathRules extracted from RootManager.
 */
public class RootPathRulesTest {

    private final RootPathRules rules = RootPathRules.defaultInstance;

    // --- emulatedAlias ---

    @Test
    public void emulatedAlias_null() {
        Assert.assertNull(rules.emulatedAlias(null));
    }

    @Test
    public void emulatedAlias_empty() {
        Assert.assertEquals("", rules.emulatedAlias(""));
    }

    @Test
    public void emulatedAlias_exactRoot() {
        Assert.assertEquals("/data/media", rules.emulatedAlias("/storage/emulated"));
    }

    @Test
    public void emulatedAlias_prefixed() {
        Assert.assertEquals("/data/media/0/Android/data/com.test",
                rules.emulatedAlias("/storage/emulated/0/Android/data/com.test"));
    }

    @Test
    public void emulatedAlias_unchanged() {
        Assert.assertEquals("/system/bin", rules.emulatedAlias("/system/bin"));
    }

    // --- isPackageRootDir ---

    @Test
    public void isPackageRootDir_null() {
        Assert.assertFalse(rules.isPackageRootDir(null));
    }

    @Test
    public void isPackageRootDir_empty() {
        Assert.assertFalse(rules.isPackageRootDir(""));
    }

    @Test
    public void isPackageRootDir_valid() {
        Assert.assertTrue(rules.isPackageRootDir("/storage/emulated/0/Android/data"));
        Assert.assertTrue(rules.isPackageRootDir("/sdcard/Android/obb"));
        Assert.assertTrue(rules.isPackageRootDir("/data/media/0/Android/data/"));
    }

    @Test
    public void isPackageRootDir_partial() {
        Assert.assertFalse(rules.isPackageRootDir("/data/media"));
    }

    // --- canonicalCacheKey ---

    @Test
    public void canonicalCacheKey_empty() {
        Assert.assertEquals("", rules.canonicalCacheKey(""));
    }

    @Test
    public void canonicalCacheKey_sdcardRoot() {
        Assert.assertEquals("/data/media/0", rules.canonicalCacheKey("/sdcard"));
    }

    @Test
    public void canonicalCacheKey_sdcardNested() {
        Assert.assertEquals("/data/media/0/Download", rules.canonicalCacheKey("/sdcard/Download/"));
    }

    @Test
    public void canonicalCacheKey_storageEmulatedWithTrailingSlash() {
        Assert.assertEquals("/data/media/0/x",
                rules.canonicalCacheKey("/storage/emulated/0/x/"));
    }

    @Test
    public void canonicalCacheKey_rootPath() {
        Assert.assertEquals("/foo", rules.canonicalCacheKey("/foo/"));
    }
}
