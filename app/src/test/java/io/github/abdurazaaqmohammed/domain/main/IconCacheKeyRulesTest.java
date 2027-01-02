package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.main.IconCacheKeyRules;

/** Unit tests for {@link IconCacheKeyRules}. */
public class IconCacheKeyRulesTest {

    @Test
    public void testZipThumbCacheKeyCombinesAllParts() {
        assertEquals("zip:/a.zip!img/p.png:100",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey("/a.zip", "img/p.png", 100L));
        assertEquals("zip:/b.zip!dir/e.png:7",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey("/b.zip", "dir/e.png", 7L));
        assertEquals("zip:c.zip!d:0",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey("c.zip", "d", 0L));
        assertEquals("zip:x!y:1234567890",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey("x", "y", 1234567890L));
    }

    @Test
    public void testZipThumbCacheKeyWithEmptyStrings() {
        assertEquals("zip:!:0",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey("", "", 0L));
        assertEquals("zip:a!:5",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey("a", "", 5L));
        assertEquals("zip:!b:-3",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey("", "b", -3L));
        assertEquals("zip:x!y:-1",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey("x", "y", -1L));
    }

    @Test
    public void testZipThumbCacheKeyWithNullParts() {
        assertEquals("zip:null!e:1",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey(null, "e", 1L));
        assertEquals("zip:/a.zip!null:2",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey("/a.zip", null, 2L));
        assertEquals("zip:null!null:0",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey(null, null, 0L));
        assertEquals("zip:/b.zip!e.png:-9",
                IconCacheKeyRules.defaultInstance.zipThumbCacheKey("/b.zip", "e.png", -9L));
    }

    @Test
    public void testIsSplitArchiveNameAcceptsFourSuffixes() {
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName("mod.apks"));
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName("mod.xapk"));
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName("mod.apkm"));
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName("mod.aspk"));
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName("z.apks"));
    }

    @Test
    public void testIsSplitArchiveNameAcceptsMixedCase() {
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName("MOD.XAPK"));
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName("x.APKM"));
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName("y.APKS"));
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName("z.XaPk"));
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName("w.AsPk"));
    }

    @Test
    public void testIsSplitArchiveNameRejectsPlainNames() {
        assertFalse(IconCacheKeyRules.defaultInstance.isSplitArchiveName("mod.apk"));
        assertFalse(IconCacheKeyRules.defaultInstance.isSplitArchiveName("mod.bak"));
        assertFalse(IconCacheKeyRules.defaultInstance.isSplitArchiveName("apks"));
        assertFalse(IconCacheKeyRules.defaultInstance.isSplitArchiveName("mod.apkx"));
        assertFalse(IconCacheKeyRules.defaultInstance.isSplitArchiveName("mod.xapk.bak"));
    }

    @Test
    public void testIsSplitArchiveNameNullEmptyAndExactSuffix() {
        assertFalse(IconCacheKeyRules.defaultInstance.isSplitArchiveName(null));
        assertFalse(IconCacheKeyRules.defaultInstance.isSplitArchiveName(""));
        assertTrue(IconCacheKeyRules.defaultInstance.isSplitArchiveName(".apks"));
        assertFalse(IconCacheKeyRules.defaultInstance.isSplitArchiveName(".apks."));
        assertFalse(IconCacheKeyRules.defaultInstance.isSplitArchiveName("."));
    }

    @Test
    public void testTrimTrailingSlashRemovesOneSlash() {
        assertEquals("/root/dir",
                IconCacheKeyRules.defaultInstance.trimTrailingSlash("/root/dir/"));
        assertEquals("/root",
                IconCacheKeyRules.defaultInstance.trimTrailingSlash("/root/"));
        assertEquals("/a",
                IconCacheKeyRules.defaultInstance.trimTrailingSlash("/a/"));
        assertEquals("/x/y/z",
                IconCacheKeyRules.defaultInstance.trimTrailingSlash("/x/y/z"));
        assertEquals("/tmp/dir/",
                IconCacheKeyRules.defaultInstance.trimTrailingSlash("/tmp/dir//"));
    }

    @Test
    public void testTrimTrailingSlashKeepsRootAndEmpty() {
        assertEquals("/", IconCacheKeyRules.defaultInstance.trimTrailingSlash("/"));
        assertEquals("/", IconCacheKeyRules.defaultInstance.trimTrailingSlash("//"));
        assertEquals("//", IconCacheKeyRules.defaultInstance.trimTrailingSlash("///"));
        assertEquals("", IconCacheKeyRules.defaultInstance.trimTrailingSlash(""));
        assertNull(IconCacheKeyRules.defaultInstance.trimTrailingSlash(null));
    }

    @Test
    public void testTrimTrailingSlashWithoutTrailingSlash() {
        assertEquals("/home/user",
                IconCacheKeyRules.defaultInstance.trimTrailingSlash("/home/user"));
        assertEquals("file.txt",
                IconCacheKeyRules.defaultInstance.trimTrailingSlash("file.txt"));
        assertEquals("a", IconCacheKeyRules.defaultInstance.trimTrailingSlash("a"));
        assertEquals("/x/y", IconCacheKeyRules.defaultInstance.trimTrailingSlash("/x/y"));
        assertEquals("", IconCacheKeyRules.defaultInstance.trimTrailingSlash(""));
    }

    @Test
    public void testSplitBadgeCacheKey() {
        assertEquals("split:mod.apks",
                IconCacheKeyRules.defaultInstance.splitBadgeCacheKey("mod.apks"));
        assertEquals("split:", IconCacheKeyRules.defaultInstance.splitBadgeCacheKey(""));
        assertEquals("split:null", IconCacheKeyRules.defaultInstance.splitBadgeCacheKey(null));
        assertEquals("split:/store/x.xapk",
                IconCacheKeyRules.defaultInstance.splitBadgeCacheKey("/store/x.xapk"));
        assertEquals("split:a", IconCacheKeyRules.defaultInstance.splitBadgeCacheKey("a"));
    }

    @Test
    public void testPkgBadgeCacheKey() {
        assertEquals("pkg:com.demo", IconCacheKeyRules.defaultInstance.pkgBadgeCacheKey("com.demo"));
        assertEquals("pkg:", IconCacheKeyRules.defaultInstance.pkgBadgeCacheKey(""));
        assertEquals("pkg:null", IconCacheKeyRules.defaultInstance.pkgBadgeCacheKey(null));
        assertEquals("pkg:io.github.example",
                IconCacheKeyRules.defaultInstance.pkgBadgeCacheKey("io.github.example"));
        assertEquals("pkg:a.b.c", IconCacheKeyRules.defaultInstance.pkgBadgeCacheKey("a.b.c"));
    }

    @Test
    public void testDefaultInstanceIsSharedSingleton() {
        assertNotNull(IconCacheKeyRules.defaultInstance);
        assertSame(IconCacheKeyRules.defaultInstance, IconCacheKeyRules.defaultInstance);
        assertEquals("split:x", IconCacheKeyRules.defaultInstance.splitBadgeCacheKey("x"));
        assertEquals("pkg:y", IconCacheKeyRules.defaultInstance.pkgBadgeCacheKey("y"));
    }
}
