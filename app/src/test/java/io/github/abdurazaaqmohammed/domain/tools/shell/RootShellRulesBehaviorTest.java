package io.github.abdurazaaqmohammed.domain.tools.shell;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.tools.shell.RootShellRules;

/**
 * Behavior tests for RootShellRules.
 * Each test describes one domain rule that the root shell feature uses.
 * The tests run on the JVM and need no Android context.
 */
public class RootShellRulesBehaviorTest {

    /**
     * A chmod mode holds 3 or 4 octal digits.
     * Short text, long text, and other characters must fail.
     * Null and empty input must fail.
     */
    @Test
    public void chmodModeValidationAcceptsThreeOrFourOctalDigitsAndRejectsOthers() {
        RootShellRules rules = RootShellRules.defaultInstance;
        Assert.assertTrue("755 must pass", rules.isChmodModeValid("755"));
        Assert.assertTrue("000 must pass", rules.isChmodModeValid("000"));
        Assert.assertTrue("0755 must pass with a leading zero", rules.isChmodModeValid("0755"));
        Assert.assertTrue("4755 must pass as a setuid mode", rules.isChmodModeValid("4755"));
        Assert.assertFalse("null must fail", rules.isChmodModeValid(null));
        Assert.assertFalse("empty must fail", rules.isChmodModeValid(""));
        Assert.assertFalse("whitespace must fail", rules.isChmodModeValid("   "));
        Assert.assertFalse("two digits must fail", rules.isChmodModeValid("75"));
        Assert.assertFalse("five digits must fail", rules.isChmodModeValid("75555"));
        Assert.assertFalse("digit 8 is not octal", rules.isChmodModeValid("8755"));
        Assert.assertFalse("letter g is not octal", rules.isChmodModeValid("7g5"));
    }

    /**
     * A chown owner is a plain name with letters, digits, or underscore.
     * One colon may add an optional group suffix.
     * Empty sides and extra parts must fail.
     */
    @Test
    public void chownOwnerValidationAcceptsOwnerWithOptionalSingleGroupSuffix() {
        RootShellRules rules = RootShellRules.defaultInstance;
        Assert.assertTrue("plain owner must pass", rules.isChownOwnerValid("root"));
        Assert.assertTrue("owner with digit must pass", rules.isChownOwnerValid("user1"));
        Assert.assertTrue("owner with underscore must pass", rules.isChownOwnerValid("u_1"));
        Assert.assertTrue("owner and group must pass", rules.isChownOwnerValid("root:root"));
        Assert.assertTrue("owner and group must pass", rules.isChownOwnerValid("user:group"));
        Assert.assertFalse("null must fail", rules.isChownOwnerValid(null));
        Assert.assertFalse("empty must fail", rules.isChownOwnerValid(""));
        Assert.assertFalse("empty group side must fail", rules.isChownOwnerValid("root:"));
        Assert.assertFalse("empty owner side must fail", rules.isChownOwnerValid(":root"));
        Assert.assertFalse("second colon must fail", rules.isChownOwnerValid("a:b:c"));
        Assert.assertFalse("dot must fail", rules.isChownOwnerValid("r.o.o.t"));
        Assert.assertFalse("space must fail", rules.isChownOwnerValid("root group"));
    }

    /**
     * A missing reboot mode means the default reboot.
     * The rule accepts null and empty input as that default.
     * Only recovery, bootloader, and -p pass as explicit modes.
     */
    @Test
    public void rebootModeValidationTreatsNullAndEmptyAsDefaultAndWhitelistsTargets() {
        RootShellRules rules = RootShellRules.defaultInstance;
        Assert.assertTrue("null means default reboot", rules.isRebootModeValid(null));
        Assert.assertTrue("empty means default reboot", rules.isRebootModeValid(""));
        Assert.assertTrue("recovery must pass", rules.isRebootModeValid("recovery"));
        Assert.assertTrue("bootloader must pass", rules.isRebootModeValid("bootloader"));
        Assert.assertTrue("p flag must pass", rules.isRebootModeValid("-p"));
        Assert.assertFalse("fastboot is not whitelisted", rules.isRebootModeValid("fastboot"));
        Assert.assertFalse("space is not a mode", rules.isRebootModeValid(" "));
        Assert.assertFalse("cased text is not a mode", rules.isRebootModeValid(" Recovery "));
        Assert.assertFalse("unknown flag must fail", rules.isRebootModeValid("-s"));
    }

    /**
     * The parser reads the session id from the last bracket pair.
     * It trims spaces around the id and accepts digits only.
     * A missing, empty, or reversed bracket pair yields null.
     */
    @Test
    public void parseSessionIdReturnsLastBracketedNumericIdOrNull() {
        RootShellRules rules = RootShellRules.defaultInstance;
        Assert.assertEquals("must read a simple id", "12345",
                rules.parseSessionId("Session created [12345]"));
        Assert.assertEquals("must trim inner spaces", "42", rules.parseSessionId("done [ 42 ]"));
        Assert.assertEquals("must take the last pair", "2", rules.parseSessionId("a [1] b [2]"));
        Assert.assertNull("null output yields null", rules.parseSessionId(null));
        Assert.assertNull("empty output yields null", rules.parseSessionId(""));
        Assert.assertNull("text without brackets yields null",
                rules.parseSessionId("No brackets here"));
        Assert.assertNull("open bracket alone yields null",
                rules.parseSessionId("[without closing"));
        Assert.assertNull("close bracket alone yields null",
                rules.parseSessionId("without opening]"));
        Assert.assertNull("reversed brackets yield null",
                rules.parseSessionId("[1] trailing ["));
        Assert.assertNull("non numeric id yields null", rules.parseSessionId("abc [xyz] def"));
    }

    /**
     * The parent rule returns null for root, null, and empty input.
     * A bare name or a top folder resolves to root.
     * The trim rule keeps a bare root slash and strips other trailing slashes.
     * NOTE: a trailing slash changes the parent result.
     */
    @Test
    public void parentAndTrailingSlashRulesGuardRootAndSlashBoundaries() {
        RootShellRules rules = RootShellRules.defaultInstance;
        Assert.assertNull("null yields null parent", rules.parentOfPath(null));
        Assert.assertNull("empty yields null parent", rules.parentOfPath(""));
        Assert.assertNull("root yields null parent", rules.parentOfPath("/"));
        Assert.assertEquals("bare name resolves to root", "/", rules.parentOfPath("filename"));
        Assert.assertEquals("top folder resolves to root", "/", rules.parentOfPath("/data"));
        Assert.assertEquals("nested path resolves to its folder",
                "/data", rules.parentOfPath("/data/data"));
        Assert.assertEquals("deep path resolves one level up",
                "/data/data", rules.parentOfPath("/data/data/com.example"));
        Assert.assertEquals("trailing slash changes the parent result",
                "/data/data", rules.parentOfPath("/data/data/"));
        Assert.assertEquals("trim keeps a bare root slash", "/", rules.trimTrailingSlash("/"));
        Assert.assertEquals("trim strips one trailing slash",
                "/data/data", rules.trimTrailingSlash("/data/data/"));
        Assert.assertEquals("trim strips repeated trailing slashes",
                "/data/data", rules.trimTrailingSlash("/data/data///"));
        Assert.assertEquals("trim keeps an empty string", "", rules.trimTrailingSlash(""));
        Assert.assertEquals("trim reduces extra slashes to root",
                "/", rules.trimTrailingSlash("///"));
    }
}