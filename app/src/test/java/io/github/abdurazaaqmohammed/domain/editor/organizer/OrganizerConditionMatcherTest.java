package io.github.abdurazaaqmohammed.domain.editor.organizer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import io.github.abdurazaaqmohammed.feature.organizer.OrganizerRule;

/** Plain JUnit4 tests for {@link OrganizerConditionMatcher}. */
public class OrganizerConditionMatcherTest {

    @Test
    public void validWildcardPatternsAreAccepted() {
        assertTrue(OrganizerConditionMatcher.isValidPattern(null));
        assertTrue(OrganizerConditionMatcher.isValidPattern(""));
        assertTrue(OrganizerConditionMatcher.isValidPattern("   "));
        assertTrue(OrganizerConditionMatcher.isValidPattern("*.apk,*.zip"));
        assertTrue(OrganizerConditionMatcher.isValidPattern("*.jpg *.png"));
        assertTrue(OrganizerConditionMatcher.isValidPattern("IMG*"));
        assertTrue(OrganizerConditionMatcher.isValidPattern("report?.txt"));
        assertTrue(OrganizerConditionMatcher.isValidPattern("*"));
        assertTrue(OrganizerConditionMatcher.isValidPattern("apk"));
        assertTrue(OrganizerConditionMatcher.isValidPattern(".tar.gz"));
    }

    @Test
    public void illegalWildcardPatternsAreRejected() {
        assertFalse(OrganizerConditionMatcher.isValidPattern("dir/*.apk"));
        assertFalse(OrganizerConditionMatcher.isValidPattern("foo\\bar*"));
        assertFalse(OrganizerConditionMatcher.isValidPattern("*.jpg, sub/*.png"));
        assertFalse(OrganizerConditionMatcher.isValidPattern("*."));
        assertFalse(OrganizerConditionMatcher.isValidPattern("."));
        assertFalse(OrganizerConditionMatcher.isValidPattern("*.jpg,."));
        assertFalse(OrganizerConditionMatcher.isValidPattern("a\u0000b"));
        assertFalse(OrganizerConditionMatcher.isValidPattern("a\u0007b*"));
    }

    @Test
    public void patternMatchingHandlesCaseAndExtensionForms() {
        assertTrue(OrganizerConditionMatcher.matchesPattern("*.APK", "app.apk"));
        assertTrue(OrganizerConditionMatcher.matchesPattern("*.apk", "APP.APK"));
        assertTrue(OrganizerConditionMatcher.matchesPattern("apk", "app.apk"));
        assertTrue(OrganizerConditionMatcher.matchesPattern(".apk", "app.apk"));
        assertFalse(OrganizerConditionMatcher.matchesPattern("apk", "app.apk.zip"));
        assertFalse(OrganizerConditionMatcher.matchesPattern("*.apk", "apk"));
        assertFalse(OrganizerConditionMatcher.matchesPattern("*.apk", "noext"));

        assertTrue(OrganizerConditionMatcher.matchesPattern(".jpg *.png", "shot.PNG"));
        assertTrue(OrganizerConditionMatcher.matchesPattern("*.jpg, *.png ,GIF", "anim.GIF"));
        assertFalse(OrganizerConditionMatcher.matchesPattern("*.jpg, *.png", "clip.mp4"));

        assertTrue(OrganizerConditionMatcher.matchesPattern("IMG*", "img_2024.jpg"));
        assertFalse(OrganizerConditionMatcher.matchesPattern("IMG*", "photo.jpg"));
        assertTrue(OrganizerConditionMatcher.matchesPattern("report?.txt", "REPORT1.txt"));
        assertFalse(OrganizerConditionMatcher.matchesPattern("report?.txt", "report12.txt"));

        // Empty filter matches everything, even null file names; non-empty does not.
        assertTrue(OrganizerConditionMatcher.matchesPattern(null, "anything.bin"));
        assertTrue(OrganizerConditionMatcher.matchesPattern(" , ", null));
        assertFalse(OrganizerConditionMatcher.matchesPattern("*.apk", null));
    }

    @Test
    public void globMatchingBoundaries() {
        assertTrue(OrganizerConditionMatcher.globMatch("*", ""));
        assertTrue(OrganizerConditionMatcher.globMatch("**a*", "xxa"));
        assertFalse(OrganizerConditionMatcher.globMatch("?", ""));
        assertTrue(OrganizerConditionMatcher.globMatch("?", "x"));
        assertFalse(OrganizerConditionMatcher.globMatch("?", "xy"));
        assertTrue(OrganizerConditionMatcher.globMatch("a*b?c", "a123bXc"));
        assertFalse(OrganizerConditionMatcher.globMatch("a*b?c", "a123bc"));
        assertFalse(OrganizerConditionMatcher.globMatch("*", null));
        assertTrue(OrganizerConditionMatcher.globMatch("", ""));
        assertFalse(OrganizerConditionMatcher.globMatch(null, "a"));
        assertFalse(OrganizerConditionMatcher.globMatch("a*", null));

        assertTrue(OrganizerConditionMatcher.matchesGlob("IMG_??.JPG", "img_01.jpg"));
        assertFalse(OrganizerConditionMatcher.matchesGlob("IMG_??.JPG", "img_1.jpg"));
        assertTrue(OrganizerConditionMatcher.globMatch("*.*", "a.txt"));
        assertFalse(OrganizerConditionMatcher.globMatch("*.*", "noext"));
    }

    @Test
    public void keywordAndExcludeMatchingSemantics() {
        // Include keywords: AND, case-insensitive.
        assertTrue(OrganizerConditionMatcher.matchesKeywords("invoice 2024", "Invoice_2024.pdf"));
        assertFalse(OrganizerConditionMatcher.matchesKeywords("invoice 2024", "invoice_2025.pdf"));
        assertTrue(OrganizerConditionMatcher.matchesKeywords("a, b", "B-A.txt"));
        assertTrue(OrganizerConditionMatcher.matchesKeywords(null, null));
        assertTrue(OrganizerConditionMatcher.matchesKeywords("  ", "anything"));
        assertFalse(OrganizerConditionMatcher.matchesKeywords("a", null));

        // Exclude keywords: OR, case-insensitive, never matches null file name.
        assertTrue(OrganizerConditionMatcher.matchesExcludeKeywords("thumb,temp", "IMG_TEMP.jpg"));
        assertFalse(OrganizerConditionMatcher.matchesExcludeKeywords("thumb,temp", "IMG_2024.jpg"));
        assertFalse(OrganizerConditionMatcher.matchesExcludeKeywords("", "anything.pdf"));
        assertFalse(OrganizerConditionMatcher.matchesExcludeKeywords("thumb", null));
    }

    @Test
    public void tokensSplitOnCommasAndWhitespace() {
        assertEquals(Arrays.asList("*.jpg", "*.png", "gif"),
                OrganizerConditionMatcher.tokens(" *.JPG, \t *.PNG\nGIF "));
        assertEquals(Collections.emptyList(), OrganizerConditionMatcher.tokens(null));
        assertEquals(Collections.emptyList(), OrganizerConditionMatcher.tokens(" , \n "));
    }

    @Test
    public void categoryForPatternLookup() {
        String[] names = {"ALL", "IMAGE", "APK"};
        String[] patterns = {"", "*.jpg,*.png", "*.apk,*.xapk"};
        assertEquals("IMAGE", OrganizerConditionMatcher.categoryForPattern(
                "*.jpg,*.png", names, patterns, "ALL"));
        assertEquals("APK", OrganizerConditionMatcher.categoryForPattern(
                "*.apk,*.xapk", names, patterns, "ALL"));
        assertEquals("ALL", OrganizerConditionMatcher.categoryForPattern(
                "", names, patterns, "ALL"));
        assertEquals("ALL", OrganizerConditionMatcher.categoryForPattern(
                null, names, patterns, "ALL"));
        assertEquals("ALL", OrganizerConditionMatcher.categoryForPattern(
                "*.custom", names, patterns, "ALL"));
        // Length mismatch never indexes out of bounds.
        assertEquals("ALL", OrganizerConditionMatcher.categoryForPattern(
                "*.apk,*.xapk", names, new String[]{""}, "ALL"));
        assertEquals("ALL", OrganizerConditionMatcher.categoryForPattern(
                "*.jpg", null, patterns, "ALL"));
    }

    @Test
    public void matchesFeatureOrganizerRuleModel() {
        String[] patterns = {"", "*.apk", ".txt, .pdf", "IMG*", "report?.txt", "*.jpg *.png",
                "a?c*", "*report*", "ZIP"};
        String[] keywords = {null, "", "invoice 2024", "a,b"};
        String[] excludes = {null, "", "thumb temp"};
        String[] files = {null, "app.apk", "APP.APK", "report1.txt", "report12.txt", "reportA.txt",
                "photo.jpg", "shot.PNG", "noext", "Invoice_2024.pdf", "IMG_thumb.jpg", "a1c2.jpg"};

        OrganizerRule rule = new OrganizerRule("id", "name", "/src");
        for (String p : patterns) {
            rule.pattern = p;
            for (String k : keywords) {
                rule.keyword = k;
                for (String e : excludes) {
                    rule.excludeKeyword = e;
                    for (String f : files) {
                        String label = "p=" + p + " k=" + k + " e=" + e + " f=" + f;
                        assertEquals(label, rule.matchesPattern(f),
                                OrganizerConditionMatcher.matchesPattern(p, f));
                        assertEquals(label, rule.matchesKeyword(f),
                                OrganizerConditionMatcher.matchesKeywords(k, f));
                        assertEquals(label, rule.matchesExcludeKeyword(f),
                                OrganizerConditionMatcher.matchesExcludeKeywords(e, f));
                    }
                }
            }
        }
    }
}
