package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.ApkInfoFormatRules;

/** Checks the pure formatting rules extracted from ApkInfoDialogs. */
public class ApkInfoFormatRulesTest {

    private static String rep(char c, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }

    // boundedPluginMessage (ApkInfoDialogs lines 1758-1767)

    @Test
    public void boundedPluginMessage_nullReturnsEmpty() {
        assertEquals("", ApkInfoFormatRules.defaultInstance.boundedPluginMessage(null));
    }

    @Test
    public void boundedPluginMessage_emptyReturnsEmpty() {
        assertEquals("", ApkInfoFormatRules.defaultInstance.boundedPluginMessage(""));
    }

    @Test
    public void boundedPluginMessage_shortTextUnchanged() {
        assertEquals("abc", ApkInfoFormatRules.defaultInstance.boundedPluginMessage("abc"));
    }

    @Test
    public void boundedPluginMessage_exactly512Unchanged() {
        String s = rep('a', 512);
        assertEquals(s, ApkInfoFormatRules.defaultInstance.boundedPluginMessage(s));
        assertEquals(512, ApkInfoFormatRules.defaultInstance.boundedPluginMessage(s).length());
    }

    @Test
    public void boundedPluginMessage_513TruncatedTo512() {
        String s = rep('a', 513);
        assertEquals(rep('a', 512), ApkInfoFormatRules.defaultInstance.boundedPluginMessage(s));
    }

    @Test
    public void boundedPluginMessage_600TruncatedTo512() {
        String s = rep('b', 600);
        String out = ApkInfoFormatRules.defaultInstance.boundedPluginMessage(s);
        assertEquals(512, out.length());
        assertEquals(rep('b', 512), out);
    }

    // versionDisplay (ApkInfoDialogs lines 1983-1985)

    @Test
    public void versionDisplay_nameAndCode() {
        assertEquals("1.2.3 (45)",
                ApkInfoFormatRules.defaultInstance.versionDisplay("1.2.3", 45L, "unset"));
    }

    @Test
    public void versionDisplay_codeZeroOmitsSuffix() {
        assertEquals("1.2.3",
                ApkInfoFormatRules.defaultInstance.versionDisplay("1.2.3", 0L, "unset"));
    }

    @Test
    public void versionDisplay_negativeCodeOmitsSuffix() {
        assertEquals("1.2.3",
                ApkInfoFormatRules.defaultInstance.versionDisplay("1.2.3", -1L, "unset"));
    }

    @Test
    public void versionDisplay_nullNameUsesUnsetLabel() {
        assertEquals("unset (45)",
                ApkInfoFormatRules.defaultInstance.versionDisplay(null, 45L, "unset"));
    }

    @Test
    public void versionDisplay_emptyNameUsesUnsetLabel() {
        assertEquals("n/a (7)",
                ApkInfoFormatRules.defaultInstance.versionDisplay("", 7L, "n/a"));
    }

    // installedVersionDisplay (ApkInfoDialogs line 1970)

    @Test
    public void installedVersionDisplay_nameAndCode() {
        assertEquals("1.0 (10)",
                ApkInfoFormatRules.defaultInstance.installedVersionDisplay("1.0", 10L));
    }

    @Test
    public void installedVersionDisplay_emptyName() {
        assertEquals(" (0)",
                ApkInfoFormatRules.defaultInstance.installedVersionDisplay("", 0L));
    }

    @Test
    public void installedVersionDisplay_negativeCode() {
        assertEquals("3.1.4 (-2)",
                ApkInfoFormatRules.defaultInstance.installedVersionDisplay("3.1.4", -2L));
    }

    @Test
    public void installedVersionDisplay_largeCode() {
        assertEquals("beta 2 (999999999999)",
                ApkInfoFormatRules.defaultInstance.installedVersionDisplay("beta 2", 999999999999L));
    }

    // archSuffix (ApkInfoDialogs lines 510 and 517)

    @Test
    public void archSuffix_typicalRow() {
        assertEquals("[arm64-v8a]",
                ApkInfoFormatRules.defaultInstance.archSuffix("libfoo.so  [arm64-v8a]"));
    }

    @Test
    public void archSuffix_bracketAtStart() {
        assertEquals("[armeabi-v7a]",
                ApkInfoFormatRules.defaultInstance.archSuffix("[armeabi-v7a]"));
    }

    @Test
    public void archSuffix_keepsTrailingBrackets() {
        assertEquals("[x] [y]",
                ApkInfoFormatRules.defaultInstance.archSuffix("a [x] [y]"));
    }

    @Test(expected = StringIndexOutOfBoundsException.class)
    public void archSuffix_noBracketThrows() {
        ApkInfoFormatRules.defaultInstance.archSuffix("no brackets");
    }

    @Test(expected = NullPointerException.class)
    public void archSuffix_nullThrows() {
        ApkInfoFormatRules.defaultInstance.archSuffix(null);
    }

    // dedupeOutputName (ApkInfoDialogs lines 1240-1242)

    @Test
    public void dedupeOutputName_apkWithExtension() {
        assertEquals("app_1.apk",
                ApkInfoFormatRules.defaultInstance.dedupeOutputName("app.apk", 1));
    }

    @Test
    public void dedupeOutputName_leadingDotIsNotSeparator() {
        assertEquals(".apk_2",
                ApkInfoFormatRules.defaultInstance.dedupeOutputName(".apk", 2));
    }

    @Test
    public void dedupeOutputName_noExtension() {
        assertEquals("noext_3",
                ApkInfoFormatRules.defaultInstance.dedupeOutputName("noext", 3));
    }

    @Test
    public void dedupeOutputName_lastDotWins() {
        assertEquals("a.b_1.c",
                ApkInfoFormatRules.defaultInstance.dedupeOutputName("a.b.c", 1));
    }

    @Test
    public void dedupeOutputName_multiDigitIndex() {
        assertEquals("app_10.zip",
                ApkInfoFormatRules.defaultInstance.dedupeOutputName("app.zip", 10));
    }

    @Test
    public void dedupeOutputName_emptyName() {
        assertEquals("_1",
                ApkInfoFormatRules.defaultInstance.dedupeOutputName("", 1));
    }

    // protectionSummary (ApkInfoDialogs lines 2032-2033)

    @Test
    public void protectionSummary_protectedWithSummary() {
        assertEquals("\u26A0\uFE0F Packed",
                ApkInfoFormatRules.defaultInstance.protectionSummary(true, "Packed", "None"));
    }

    @Test
    public void protectionSummary_protectedEmptySummary() {
        assertEquals("\u26A0\uFE0F ",
                ApkInfoFormatRules.defaultInstance.protectionSummary(true, "", "None"));
    }

    @Test
    public void protectionSummary_notProtectedUsesLabel() {
        assertEquals("None",
                ApkInfoFormatRules.defaultInstance.protectionSummary(false, "Packed", "None"));
    }

    @Test
    public void protectionSummary_notProtectedEmptySummary() {
        assertEquals("None",
                ApkInfoFormatRules.defaultInstance.protectionSummary(false, "", "None"));
    }
}
