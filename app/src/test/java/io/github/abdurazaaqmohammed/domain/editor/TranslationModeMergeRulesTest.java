package io.github.abdurazaaqmohammed.domain.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import io.github.abdu.domain.editor.TranslationModeMergeRules;

public class TranslationModeMergeRulesTest {

    private final TranslationModeMergeRules rules = TranslationModeMergeRules.defaultInstance;

    @Test
    public void singletonHandleIsShared() {
        assertSame(TranslationModeMergeRules.defaultInstance, rules);
    }

    @Test
    public void isXmlPathMatchesCaseInsensitiveSuffix() {
        assertFalse(rules.isXmlPath(null));
        assertFalse(rules.isXmlPath(""));
        assertFalse(rules.isXmlPath("strings.json"));
        assertFalse(rules.isXmlPath("dir.xml/file.txt"));
        assertTrue(rules.isXmlPath("strings.xml"));
        assertTrue(rules.isXmlPath("STRINGS.XML"));
        assertTrue(rules.isXmlPath("/data/local/tmp/a.Xml"));
    }

    @Test
    public void isApkXmlPathRequiresNonEmptyPath() {
        assertFalse(rules.isApkXmlPath(null));
        assertFalse(rules.isApkXmlPath(""));
        assertTrue(rules.isApkXmlPath("/sdcard/base.apk"));
        assertTrue(rules.isApkXmlPath(" "));
    }

    @Test
    public void orDefaultLanguageFallsBackOnlyForEmptyInput() {
        assertEquals("en", rules.orDefaultLanguage(null));
        assertEquals("en", rules.orDefaultLanguage(""));
        assertEquals("fr", rules.orDefaultLanguage("fr"));
        assertEquals("zh-CN", rules.orDefaultLanguage("zh-CN"));
    }

    @Test
    public void apkXmlOutputNameInsertsMarkerBeforeLastDot() {
        assertEquals("base_xml_translated.apk", rules.apkXmlOutputName("base.apk"));
        assertEquals("my.app_xml_translated.apk", rules.apkXmlOutputName("my.app.apk"));
        assertEquals("plain_xml_translated.apk", rules.apkXmlOutputName("plain"));
        assertEquals(".hidden_xml_translated.apk", rules.apkXmlOutputName(".hidden"));
        assertEquals("a_xml_translated.", rules.apkXmlOutputName("a."));
    }

    @Test
    public void collectSaveChangesSkipsIdenticalUnlessKept() {
        Map<String, String> modified = new LinkedHashMap<>();
        modified.put("same", "same");
        modified.put("a", "A");
        modified.put("b", "B2");

        Map<String, String> filtered = rules.collectSaveChanges(modified, false);
        assertEquals(2, filtered.size());
        assertFalse(filtered.containsKey("same"));
        assertEquals("A", filtered.get("a"));

        Map<String, String> kept = rules.collectSaveChanges(modified, true);
        assertEquals(3, kept.size());
        assertEquals("same", kept.get("same"));
        assertEquals(3, modified.size());
    }

    @Test
    public void collectSaveChangesPreservesOrderAndDoesNotMutateInput() {
        Map<String, String> modified = new LinkedHashMap<>();
        modified.put("z", "26");
        modified.put("x", "x");
        modified.put("a", "1");
        Map<String, String> out = rules.collectSaveChanges(modified, false);
        assertEquals(List.of("z", "a"), List.copyOf(out.keySet()));
        assertEquals(3, modified.size());
        assertTrue(rules.collectSaveChanges(new LinkedHashMap<>(), true).isEmpty());
    }

    @Test
    public void mergeNonEmptyTranslationsAppliesBaselineAndOverrides() {
        Map<String, String> baseline = new LinkedHashMap<>();
        baseline.put("k1", "v1");
        baseline.put("k2", "v2");
        baseline.put("k3", "");
        baseline.put(null, "ignored");
        baseline.put("knull", null);
        baseline.put("k5", "keep");

        Map<String, String> modified = new LinkedHashMap<>();
        modified.put("k2", "v2-new");
        modified.put("k3", "v3-new");
        modified.put("k4", "v4");
        modified.put("k1", "");
        modified.put("k5", null);
        modified.put(null, "nope");

        Map<String, String> merged = rules.mergeNonEmptyTranslations(baseline, modified);
        assertEquals(List.of("k2", "k5", "k3", "k4"), List.copyOf(merged.keySet()));
        assertEquals("v2-new", merged.get("k2"));
        assertEquals("v3-new", merged.get("k3"));
        assertEquals("v4", merged.get("k4"));
        assertEquals("keep", merged.get("k5"));
        assertFalse(merged.containsKey("k1"));

        assertEquals(6, baseline.size());
        assertTrue(merged instanceof LinkedHashMap);
    }

    @Test
    public void replaceInTextLiteralModesRespectCaseAndSpecialChars() {
        assertEquals("Hello X HELLO", rules.replaceInText(
                "Hello hello HELLO", "hello", "X", true, false, false, null));
        assertEquals("X X X", rules.replaceInText(
                "Hello hello HELLO", "hello", "X", false, false, false, null));
        assertEquals("a$1\\z", rules.replaceInText(
                "aXz", "X", "$1\\", false, false, false, null));
        assertEquals("a$1z", rules.replaceInText(
                "aXz", "X", "$1", true, false, false, null));
        assertEquals("abb axb", rules.replaceInText(
                "a.b axb", ".", "b", true, false, false, null));
    }

    @Test
    public void replaceInTextExactModeUsesWholeStringComparison() {
        assertEquals("rep", rules.replaceInText("abc", "abc", "rep", true, false, true, null));
        assertEquals("abc", rules.replaceInText("abc", "ABC", "rep", true, false, true, null));
        assertEquals("rep", rules.replaceInText("abc", "ABC", "rep", false, false, true, null));
        assertEquals("zabcz", rules.replaceInText("zabcz", "abc", "rep", true, false, true, null));
        assertEquals("rep", rules.replaceInText("abc", "abc", "rep", true, true, true, null));
    }

    @Test
    public void replaceInTextRegexModeExpandsGroups() {
        Pattern p = Pattern.compile("(a+)");
        assertEquals("[aa]b", rules.replaceInText("aab", "x", "[$1]", true, true, false, p));
        assertEquals("Xb", rules.replaceInText("aab", "x", "X", true, true, false, Pattern.compile("a+")));
    }

    @Test
    public void replaceInTextRegexModeFallsBackOnInvalidGroupReference() {
        Pattern p = Pattern.compile("(a+)");
        assertEquals("$9", rules.replaceInText("aa", "x", "$9", true, true, false, p));
        assertEquals("bad\\", rules.replaceInText("aa", "x", "bad\\", true, true, false, p));
    }
}
