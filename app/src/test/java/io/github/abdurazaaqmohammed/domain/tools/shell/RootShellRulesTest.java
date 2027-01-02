package io.github.abdurazaaqmohammed.domain.tools.shell;

import org.junit.Test;
import org.junit.Assert;
import io.github.abdu.domain.tools.shell.RootShellRules;

public class RootShellRulesTest {

    private final RootShellRules rules = RootShellRules.defaultInstance;

    // ==================== isChmodModeValid (original: RootManager.java line 271) ====================

    @Test
    public void testIsChmodModeValid_null() {
        Assert.assertFalse(rules.isChmodModeValid(null));
    }

    @Test
    public void testIsChmodModeValid_empty() {
        Assert.assertFalse(rules.isChmodModeValid(""));
    }

    @Test
    public void testIsChmodModeValid_whitespace() {
        Assert.assertFalse(rules.isChmodModeValid("   "));
    }

    @Test
    public void testIsChmodModeValid_validThreeDigits() {
        Assert.assertTrue(rules.isChmodModeValid("755"));
        Assert.assertTrue(rules.isChmodModeValid("000"));
        Assert.assertTrue(rules.isChmodModeValid("644"));
    }

    @Test
    public void testIsChmodModeValid_validFourDigits() {
        Assert.assertTrue(rules.isChmodModeValid("0755"));
        Assert.assertTrue(rules.isChmodModeValid("4755"));
    }

    @Test
    public void testIsChmodModeValid_invalidChars() {
        Assert.assertFalse(rules.isChmodModeValid("8755"));
        Assert.assertFalse(rules.isChmodModeValid("7g5"));
        Assert.assertFalse(rules.isChmodModeValid("abc"));
    }

    // ==================== isChownOwnerValid (original: RootManager.java line 276) ====================

    @Test
    public void testIsChownOwnerValid_null() {
        Assert.assertFalse(rules.isChownOwnerValid(null));
    }

    @Test
    public void testIsChownOwnerValid_empty() {
        Assert.assertFalse(rules.isChownOwnerValid(""));
    }

    @Test
    public void testIsChownOwnerValid_whitespace() {
        Assert.assertFalse(rules.isChownOwnerValid("   "));
    }

    @Test
    public void testIsChownOwnerValid_singleUser() {
        Assert.assertTrue(rules.isChownOwnerValid("root"));
        Assert.assertTrue(rules.isChownOwnerValid("user1"));
        Assert.assertTrue(rules.isChownOwnerValid("u_1"));
    }

    @Test
    public void testIsChownOwnerValid_ownerGroup() {
        Assert.assertTrue(rules.isChownOwnerValid("root:root"));
        Assert.assertTrue(rules.isChownOwnerValid("user:group"));
    }

    @Test
    public void testIsChownOwnerValid_invalid() {
        Assert.assertFalse(rules.isChownOwnerValid("root:"));
        Assert.assertFalse(rules.isChownOwnerValid(":root"));
        Assert.assertFalse(rules.isChownOwnerValid("r.o.o.t"));
        Assert.assertFalse(rules.isChownOwnerValid("a:b:c"));
    }

    // ==================== isRebootModeValid (original: RootManager.java line 281) ====================

    @Test
    public void testIsRebootModeValid_null() {
        Assert.assertTrue(rules.isRebootModeValid(null));
    }

    @Test
    public void testIsRebootModeValid_empty() {
        Assert.assertTrue(rules.isRebootModeValid(""));
    }

    @Test
    public void testIsRebootModeValid_whitespace() {
        Assert.assertFalse(rules.isRebootModeValid(" "));
        Assert.assertTrue(rules.isRebootModeValid(""));
        Assert.assertTrue(rules.isRebootModeValid(null));
        Assert.assertTrue(rules.isRebootModeValid("recovery"));
    }

    @Test
    public void testIsRebootModeValid_valid() {
        Assert.assertTrue(rules.isRebootModeValid("recovery"));
        Assert.assertTrue(rules.isRebootModeValid("bootloader"));
        Assert.assertTrue(rules.isRebootModeValid("-p"));
    }

    @Test
    public void testIsRebootModeValid_invalid() {
        Assert.assertFalse(rules.isRebootModeValid("fastboot"));
        Assert.assertFalse(rules.isRebootModeValid(" Recovery "));
        Assert.assertFalse(rules.isRebootModeValid("-s"));
        Assert.assertFalse(rules.isRebootModeValid(" ")); 
    }

    // ==================== parseSessionId (original: RootManager.java line 1588) ====================

    @Test
    public void testParseSessionId_null() {
        Assert.assertNull(rules.parseSessionId(null));
    }

    @Test
    public void testParseSessionId_empty() {
        Assert.assertNull(rules.parseSessionId(""));
    }

    @Test
    public void testParseSessionId_whitespace() {
        Assert.assertNull(rules.parseSessionId("   "));
    }

    @Test
    public void testParseSessionId_withBrackets() {
        Assert.assertEquals("12345", rules.parseSessionId("Session created [12345]"));
    }

    @Test
    public void testParseSessionId_noBrackets() {
        Assert.assertNull(rules.parseSessionId("No brackets here"));
        Assert.assertNull(rules.parseSessionId("[without closing"));
        Assert.assertNull(rules.parseSessionId("without opening]"));
        Assert.assertNull(rules.parseSessionId("][]["));
    }

    @Test
    public void testParseSessionId_nonNumericId() {
        Assert.assertNull(rules.parseSessionId("abc [xyz] def"));
    }

    // ==================== findUidInDump (original: RootManager.java line 1696) ====================

    @Test(expected = NullPointerException.class)
    public void testFindUidInDump_null() {
        rules.findUidInDump(null);
    }

    @Test
    public void testFindUidInDump_empty() {
        Assert.assertNull(rules.findUidInDump(""));
    }

    @Test
    public void testFindUidInDump_whitespace() {
        Assert.assertNull(rules.findUidInDump("   "));
    }

    @Test
    public void testFindUidInDump_userId() {
        Assert.assertEquals("0", rules.findUidInDump("userId=0"));
        Assert.assertEquals("1000", rules.findUidInDump("userId=1000 data=/data"));
    }

    @Test
    public void testFindUidInDump_appId() {
        Assert.assertEquals("9999", rules.findUidInDump("appId=9999"));
        Assert.assertEquals("2000", rules.findUidInDump("some appId=2000 text"));
    }

    @Test
    public void testFindUidInDump_noMatch() {
        Assert.assertNull(rules.findUidInDump("no uid here"));
        Assert.assertNull(rules.findUidInDump("userId="));
        Assert.assertNull(rules.findUidInDump("userId"));
    }

    // ==================== isStaticSystemDir (original: RootManager.java line 1923) ====================

    @Test
    public void testIsStaticSystemDir_null() {
        Assert.assertFalse(rules.isStaticSystemDir(null));
    }

    @Test
    public void testIsStaticSystemDir_empty() {
        Assert.assertFalse(rules.isStaticSystemDir(""));
    }

    @Test
    public void testIsStaticSystemDir_whitespace() {
        Assert.assertFalse(rules.isStaticSystemDir("   "));
    }

    @Test
    public void testIsStaticSystemDir_validPaths() {
        Assert.assertTrue(rules.isStaticSystemDir("/system/bin"));
        Assert.assertTrue(rules.isStaticSystemDir("/vendor/lib"));
        Assert.assertTrue(rules.isStaticSystemDir("/apex/com.android.runtime"));
        Assert.assertTrue(rules.isStaticSystemDir("/product/priv-app"));
        Assert.assertTrue(rules.isStaticSystemDir("/odm/bin"));
        Assert.assertTrue(rules.isStaticSystemDir("/system_ext/priv-app"));
    }

    @Test
    public void testIsStaticSystemDir_invalidPaths() {
        Assert.assertFalse(rules.isStaticSystemDir("/data"));
        Assert.assertFalse(rules.isStaticSystemDir("/sdcard"));
        Assert.assertFalse(rules.isStaticSystemDir("/tmp"));
    }

    // ==================== trimTrailingSlash (original: RootManager.java line 2001) ====================

    @Test(expected = NullPointerException.class)
    public void testTrimTrailingSlash_null() {
        rules.trimTrailingSlash(null);
    }

    @Test
    public void testTrimTrailingSlash_empty() {
        Assert.assertEquals("", rules.trimTrailingSlash(""));
    }

    @Test
    public void testTrimTrailingSlash_singleSlash() {
        Assert.assertEquals("/", rules.trimTrailingSlash("/"));
    }

    @Test
    public void testTrimTrailingSlash_noTrailingSlash() {
        Assert.assertEquals("/data/data", rules.trimTrailingSlash("/data/data"));
    }

    @Test
    public void testTrimTrailingSlash_withTrailingSlash() {
        Assert.assertEquals("/data/data", rules.trimTrailingSlash("/data/data/"));
        Assert.assertEquals("/data/data", rules.trimTrailingSlash("/data/data///"));
    }

    // ==================== parentOfPath (original: RootManager.java line 2007) ====================

    @Test
    public void testParentOfPath_null() {
        Assert.assertNull(rules.parentOfPath(null));
    }

    @Test
    public void testParentOfPath_empty() {
        Assert.assertNull(rules.parentOfPath(""));
    }

    @Test
    public void testParentOfPath_whitespace() {
        Assert.assertEquals("/", rules.parentOfPath(" "));
        Assert.assertEquals(null, rules.parentOfPath(""));
        Assert.assertEquals(null, rules.parentOfPath("/"));
        Assert.assertEquals(null, rules.parentOfPath(null));
    }

    @Test
    public void testParentOfPath_root() {
        Assert.assertNull(rules.parentOfPath("/"));
    }

    @Test
    public void testParentOfPath_nested() {
        Assert.assertEquals("/data", rules.parentOfPath("/data/data"));
        Assert.assertEquals("/data/data", rules.parentOfPath("/data/data/com.example"));
    }

    @Test
    public void testParentOfPath_noSlash() {
        Assert.assertEquals("/", rules.parentOfPath("filename"));
    }

    // ==================== isAppDataDir (original: RootManager.java line 2168) ====================

    @Test
    public void testIsAppDataDir_null() {
        Assert.assertFalse(rules.isAppDataDir(null));
    }

    @Test
    public void testIsAppDataDir_empty() {
        Assert.assertFalse(rules.isAppDataDir(""));
    }

    @Test
    public void testIsAppDataDir_whitespace() {
        Assert.assertFalse(rules.isAppDataDir("   "));
    }

    @Test
    public void testIsAppDataDir_dataData() {
        Assert.assertTrue(rules.isAppDataDir("/data/data"));
        Assert.assertTrue(rules.isAppDataDir("/data/data/"));
    }

    @Test
    public void testIsAppDataDir_userDirs() {
        Assert.assertTrue(rules.isAppDataDir("/data/user/0"));
        Assert.assertTrue(rules.isAppDataDir("/data/user_de/0"));
        Assert.assertTrue(rules.isAppDataDir("/data/user/10"));
    }

    @Test
    public void testIsAppDataDir_invalid() {
        Assert.assertFalse(rules.isAppDataDir("/data/data/com.example.app"));
        Assert.assertFalse(rules.isAppDataDir(""));
        Assert.assertFalse(rules.isAppDataDir(null));
        Assert.assertTrue(rules.isAppDataDir("/data/data"));
    }
}
