package io.github.abdurazaaqmohammed.domain.editor.manifest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ManifestRulesTest {

    @Test
    public void installLocationIndexMapsNamesNumbersAndCase() {
        assertEquals(0, ManifestRules.installLocationIndex("auto"));
        assertEquals(0, ManifestRules.installLocationIndex(" AUTO "));
        assertEquals(0, ManifestRules.installLocationIndex("autoInstall"));
        assertEquals(1, ManifestRules.installLocationIndex("internalOnly"));
        assertEquals(1, ManifestRules.installLocationIndex("INTERNAL"));
        assertEquals(2, ManifestRules.installLocationIndex("preferExternal"));
        assertEquals(2, ManifestRules.installLocationIndex("Prefer"));
        assertEquals(0, ManifestRules.installLocationIndex("0"));
        assertEquals(2, ManifestRules.installLocationIndex(" 2 "));
        assertEquals(7, ManifestRules.installLocationIndex("7"));
        assertEquals(-1, ManifestRules.installLocationIndex("-1"));
        assertEquals(3, ManifestRules.installLocationIndex("unspecified"));
        assertEquals(0, ManifestRules.installLocationIndex("autoish2"));
        assertEquals(3, ManifestRules.installLocationIndex("manual"));
    }

    @Test
    public void installLocationIndexHandlesNullAndEmpty() {
        assertEquals(3, ManifestRules.installLocationIndex(null));
        assertEquals(3, ManifestRules.installLocationIndex(""));
        assertEquals(3, ManifestRules.installLocationIndex("   "));
    }

    @Test
    public void escapeXmlAttrEscapesOnlyBareEntitiesAndSpecialChars() {
        assertEquals("", ManifestRules.escapeXmlAttr(null));
        assertEquals("", ManifestRules.escapeXmlAttr(""));
        assertEquals("a &amp; b", ManifestRules.escapeXmlAttr("a & b"));
        assertEquals("&lt;tag attr=&quot;x&quot;&gt;", ManifestRules.escapeXmlAttr("<tag attr=\"x\">"));
        String alreadyEscaped = "&amp; &lt; &gt; &quot; &apos; &#123; &#x1Fa;";
        assertEquals(alreadyEscaped, ManifestRules.escapeXmlAttr(alreadyEscaped));
    }

    @Test
    public void inlineAttrValueReadsExactNameAndHandlesMissingOrNull() {
        String tag = "<uses-permission android:name=\"android.permission.INTERNET\" />";
        assertEquals("android.permission.INTERNET",
                ManifestRules.inlineAttrValue(tag, "android:name"));
        assertNull(ManifestRules.inlineAttrValue(null, "android:name"));
        assertNull(ManifestRules.inlineAttrValue(tag, null));
        assertNull(ManifestRules.inlineAttrValue(tag, "android:label"));
        assertNull(ManifestRules.inlineAttrValue("<x android:name=unquoted/>", "android:name"));

        String similar = "<x android:nameExtra=\"first\" android:name=\"second\">";
        assertEquals("second", ManifestRules.inlineAttrValue(similar, "android:name"));
        assertEquals("first", ManifestRules.inlineAttrValue(similar, "android:nameExtra"));

        String cased = "<x Android:Name=\"upper\" android:name=\"lower\">";
        assertEquals("upper", ManifestRules.inlineAttrValue(cased, "Android:Name"));
        assertEquals("lower", ManifestRules.inlineAttrValue(cased, "android:name"));
    }

    @Test
    public void withInlineAttrInsertsIntoTagForms() {
        assertEquals("<uses-sdk android:minSdkVersion=\"21\"/>",
                ManifestRules.withInlineAttr("<uses-sdk/>", "android:minSdkVersion", "21"));
        assertEquals("<application android:label=\"Demo\">",
                ManifestRules.withInlineAttr("<application>", "android:label", "Demo"));
        assertEquals("<application android:label=\"Demo\"",
                ManifestRules.withInlineAttr("<application", "android:label", "Demo"));
        assertNull(ManifestRules.withInlineAttr(null, "android:label", "Demo"));
        assertEquals("<uses-sdk/>", ManifestRules.withInlineAttr("<uses-sdk/>", null, "21"));
    }

    @Test
    public void withInlineAttrUpdatesDuplicateTargetWithoutAddingSecondCopy() {
        String updated = ManifestRules.withInlineAttr(
                "<uses-sdk android:minSdkVersion=\"21\"/>", "android:minSdkVersion", "A & \"B\"");
        assertEquals("<uses-sdk android:minSdkVersion=\"A &amp; &quot;B&quot;\"/>", updated);
        assertEquals("A &amp; &quot;B&quot;",
                ManifestRules.inlineAttrValue(updated, "android:minSdkVersion"));
        assertEquals(updated, ManifestRules.withInlineAttr(updated, "android:minSdkVersion", "A & \"B\""));
    }

    @Test
    public void replaceInlineAttrOnlyTouchesExistingAttribute() {
        assertEquals("<x android:name=\"new\"/>",
                ManifestRules.replaceInlineAttr("<x android:name=\"old\"/>", "android:name", "new"));
        String absent = "<x android:label=\"L\"/>";
        assertEquals(absent, ManifestRules.replaceInlineAttr(absent, "android:name", "new"));
        assertEquals("<x android:name=\"\"/>",
                ManifestRules.replaceInlineAttr("<x android:name=\"old\"/>", "android:name", null));
        assertNull(ManifestRules.replaceInlineAttr(null, "android:name", "v"));
    }

    @Test
    public void withoutInlineAttrRemovesOnlyTargetAttribute() {
        String tag = "<application android:label=\"A\" android:debuggable=\"true\">";
        String removed = ManifestRules.withoutInlineAttr(tag, "android:label");
        assertEquals("<application android:debuggable=\"true\">", removed);
        assertNull(ManifestRules.inlineAttrValue(removed, "android:label"));
        assertEquals("true", ManifestRules.inlineAttrValue(removed, "android:debuggable"));
        assertEquals(tag, ManifestRules.withoutInlineAttr(tag, "android:theme"));
        assertNull(ManifestRules.withoutInlineAttr(null, "android:label"));
    }

    @Test
    public void disabledNameRulesRoundTripAndRespectCaseAndNull() {
        assertEquals("__DISABLED__", ManifestRules.DISABLED_PREFIX);
        assertFalse(ManifestRules.isDisabledName(null));
        assertFalse(ManifestRules.isDisabledName(""));
        assertFalse(ManifestRules.isDisabledName("android.permission.CAMERA"));
        assertFalse(ManifestRules.isDisabledName("__disabled__android.permission.CAMERA"));
        assertTrue(ManifestRules.isDisabledName("__DISABLED__android.permission.CAMERA"));

        assertNull(ManifestRules.stripDisabledPrefix(null));
        assertEquals("android.permission.CAMERA",
                ManifestRules.stripDisabledPrefix("android.permission.CAMERA"));
        assertEquals("android.permission.CAMERA",
                ManifestRules.stripDisabledPrefix("__DISABLED__android.permission.CAMERA"));
        assertEquals("__DISABLED__x",
                ManifestRules.stripDisabledPrefix("__DISABLED____DISABLED__x"));

        String perm = "android.permission.READ_CONTACTS";
        String disabledTag = "<uses-permission android:name=\"" + ManifestRules.DISABLED_PREFIX + perm + "\"/>";
        String rawName = ManifestRules.inlineAttrValue(disabledTag, "android:name");
        assertTrue(ManifestRules.isDisabledName(rawName));
        assertEquals(perm, ManifestRules.stripDisabledPrefix(rawName));
    }
}
