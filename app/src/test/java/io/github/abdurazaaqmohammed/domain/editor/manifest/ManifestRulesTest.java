package io.github.abdurazaaqmohammed.domain.editor.manifest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.manifest.ManifestRules;
import io.github.abdu.domain.editor.manifest.ManifestRulesImpl;

public class ManifestRulesTest {
    private static final io.github.abdu.domain.editor.manifest.ManifestRules svc_manifestRules = new io.github.abdu.domain.editor.manifest.ManifestRulesImpl();


    @Test
    public void installLocationIndexMapsNamesNumbersAndCase() {
        assertEquals(0, svc_manifestRules.installLocationIndex("auto"));
        assertEquals(0, svc_manifestRules.installLocationIndex(" AUTO "));
        assertEquals(0, svc_manifestRules.installLocationIndex("autoInstall"));
        assertEquals(1, svc_manifestRules.installLocationIndex("internalOnly"));
        assertEquals(1, svc_manifestRules.installLocationIndex("INTERNAL"));
        assertEquals(2, svc_manifestRules.installLocationIndex("preferExternal"));
        assertEquals(2, svc_manifestRules.installLocationIndex("Prefer"));
        assertEquals(0, svc_manifestRules.installLocationIndex("0"));
        assertEquals(2, svc_manifestRules.installLocationIndex(" 2 "));
        assertEquals(7, svc_manifestRules.installLocationIndex("7"));
        assertEquals(-1, svc_manifestRules.installLocationIndex("-1"));
        assertEquals(3, svc_manifestRules.installLocationIndex("unspecified"));
        assertEquals(0, svc_manifestRules.installLocationIndex("autoish2"));
        assertEquals(3, svc_manifestRules.installLocationIndex("manual"));
    }

    @Test
    public void installLocationIndexHandlesNullAndEmpty() {
        assertEquals(3, svc_manifestRules.installLocationIndex(null));
        assertEquals(3, svc_manifestRules.installLocationIndex(""));
        assertEquals(3, svc_manifestRules.installLocationIndex("   "));
    }

    @Test
    public void escapeXmlAttrEscapesOnlyBareEntitiesAndSpecialChars() {
        assertEquals("", svc_manifestRules.escapeXmlAttr(null));
        assertEquals("", svc_manifestRules.escapeXmlAttr(""));
        assertEquals("a &amp; b", svc_manifestRules.escapeXmlAttr("a & b"));
        assertEquals("&lt;tag attr=&quot;x&quot;&gt;", svc_manifestRules.escapeXmlAttr("<tag attr=\"x\">"));
        String alreadyEscaped = "&amp; &lt; &gt; &quot; &apos; &#123; &#x1Fa;";
        assertEquals(alreadyEscaped, svc_manifestRules.escapeXmlAttr(alreadyEscaped));
    }

    @Test
    public void inlineAttrValueReadsExactNameAndHandlesMissingOrNull() {
        String tag = "<uses-permission android:name=\"android.permission.INTERNET\" />";
        assertEquals("android.permission.INTERNET",
                svc_manifestRules.inlineAttrValue(tag, "android:name"));
        assertNull(svc_manifestRules.inlineAttrValue(null, "android:name"));
        assertNull(svc_manifestRules.inlineAttrValue(tag, null));
        assertNull(svc_manifestRules.inlineAttrValue(tag, "android:label"));
        assertNull(svc_manifestRules.inlineAttrValue("<x android:name=unquoted/>", "android:name"));

        String similar = "<x android:nameExtra=\"first\" android:name=\"second\">";
        assertEquals("second", svc_manifestRules.inlineAttrValue(similar, "android:name"));
        assertEquals("first", svc_manifestRules.inlineAttrValue(similar, "android:nameExtra"));

        String cased = "<x Android:Name=\"upper\" android:name=\"lower\">";
        assertEquals("upper", svc_manifestRules.inlineAttrValue(cased, "Android:Name"));
        assertEquals("lower", svc_manifestRules.inlineAttrValue(cased, "android:name"));
    }

    @Test
    public void withInlineAttrInsertsIntoTagForms() {
        assertEquals("<uses-sdk android:minSdkVersion=\"21\"/>",
                svc_manifestRules.withInlineAttr("<uses-sdk/>", "android:minSdkVersion", "21"));
        assertEquals("<application android:label=\"Demo\">",
                svc_manifestRules.withInlineAttr("<application>", "android:label", "Demo"));
        assertEquals("<application android:label=\"Demo\"",
                svc_manifestRules.withInlineAttr("<application", "android:label", "Demo"));
        assertNull(svc_manifestRules.withInlineAttr(null, "android:label", "Demo"));
        assertEquals("<uses-sdk/>", svc_manifestRules.withInlineAttr("<uses-sdk/>", null, "21"));
    }

    @Test
    public void withInlineAttrUpdatesDuplicateTargetWithoutAddingSecondCopy() {
        String updated = svc_manifestRules.withInlineAttr(
                "<uses-sdk android:minSdkVersion=\"21\"/>", "android:minSdkVersion", "A & \"B\"");
        assertEquals("<uses-sdk android:minSdkVersion=\"A &amp; &quot;B&quot;\"/>", updated);
        assertEquals("A &amp; &quot;B&quot;",
                svc_manifestRules.inlineAttrValue(updated, "android:minSdkVersion"));
        assertEquals(updated, svc_manifestRules.withInlineAttr(updated, "android:minSdkVersion", "A & \"B\""));
    }

    @Test
    public void replaceInlineAttrOnlyTouchesExistingAttribute() {
        assertEquals("<x android:name=\"new\"/>",
                svc_manifestRules.replaceInlineAttr("<x android:name=\"old\"/>", "android:name", "new"));
        String absent = "<x android:label=\"L\"/>";
        assertEquals(absent, svc_manifestRules.replaceInlineAttr(absent, "android:name", "new"));
        assertEquals("<x android:name=\"\"/>",
                svc_manifestRules.replaceInlineAttr("<x android:name=\"old\"/>", "android:name", null));
        assertNull(svc_manifestRules.replaceInlineAttr(null, "android:name", "v"));
    }

    @Test
    public void withoutInlineAttrRemovesOnlyTargetAttribute() {
        String tag = "<application android:label=\"A\" android:debuggable=\"true\">";
        String removed = svc_manifestRules.withoutInlineAttr(tag, "android:label");
        assertEquals("<application android:debuggable=\"true\">", removed);
        assertNull(svc_manifestRules.inlineAttrValue(removed, "android:label"));
        assertEquals("true", svc_manifestRules.inlineAttrValue(removed, "android:debuggable"));
        assertEquals(tag, svc_manifestRules.withoutInlineAttr(tag, "android:theme"));
        assertNull(svc_manifestRules.withoutInlineAttr(null, "android:label"));
    }

    @Test
    public void disabledNameRulesRoundTripAndRespectCaseAndNull() {
        assertEquals("__DISABLED__", ManifestRules.DISABLED_PREFIX);
        assertFalse(svc_manifestRules.isDisabledName(null));
        assertFalse(svc_manifestRules.isDisabledName(""));
        assertFalse(svc_manifestRules.isDisabledName("android.permission.CAMERA"));
        assertFalse(svc_manifestRules.isDisabledName("__disabled__android.permission.CAMERA"));
        assertTrue(svc_manifestRules.isDisabledName("__DISABLED__android.permission.CAMERA"));

        assertNull(svc_manifestRules.stripDisabledPrefix(null));
        assertEquals("android.permission.CAMERA",
                svc_manifestRules.stripDisabledPrefix("android.permission.CAMERA"));
        assertEquals("android.permission.CAMERA",
                svc_manifestRules.stripDisabledPrefix("__DISABLED__android.permission.CAMERA"));
        assertEquals("__DISABLED__x",
                svc_manifestRules.stripDisabledPrefix("__DISABLED____DISABLED__x"));

        String perm = "android.permission.READ_CONTACTS";
        String disabledTag = "<uses-permission android:name=\"" + ManifestRules.DISABLED_PREFIX + perm + "\"/>";
        String rawName = svc_manifestRules.inlineAttrValue(disabledTag, "android:name");
        assertTrue(svc_manifestRules.isDisabledName(rawName));
        assertEquals(perm, svc_manifestRules.stripDisabledPrefix(rawName));
    }
}
