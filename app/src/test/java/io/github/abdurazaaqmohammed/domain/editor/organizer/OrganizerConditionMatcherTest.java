package io.github.abdurazaaqmohammed.domain.editor.organizer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import io.github.abdu.feature.organizer.OrganizerRule;
import io.github.abdu.domain.editor.organizer.OrganizerConditionMatcher;
import io.github.abdu.domain.editor.organizer.OrganizerConditionMatcherImpl;

/** Plain JUnit4 tests for {@link OrganizerConditionMatcher}. */
public class OrganizerConditionMatcherTest {
    private static final io.github.abdu.domain.editor.organizer.OrganizerConditionMatcher svc_organizerConditionMatcher = new io.github.abdu.domain.editor.organizer.OrganizerConditionMatcherImpl();


    @Test
    public void validWildcardPatternsAreAccepted() {
        assertTrue(svc_organizerConditionMatcher.isValidPattern(null));
        assertTrue(svc_organizerConditionMatcher.isValidPattern(""));
        assertTrue(svc_organizerConditionMatcher.isValidPattern("   "));
        assertTrue(svc_organizerConditionMatcher.isValidPattern("*.apk,*.zip"));
        assertTrue(svc_organizerConditionMatcher.isValidPattern("*.jpg *.png"));
        assertTrue(svc_organizerConditionMatcher.isValidPattern("IMG*"));
        assertTrue(svc_organizerConditionMatcher.isValidPattern("report?.txt"));
        assertTrue(svc_organizerConditionMatcher.isValidPattern("*"));
        assertTrue(svc_organizerConditionMatcher.isValidPattern("apk"));
        assertTrue(svc_organizerConditionMatcher.isValidPattern(".tar.gz"));
    }

    @Test
    public void illegalWildcardPatternsAreRejected() {
        assertFalse(svc_organizerConditionMatcher.isValidPattern("dir/*.apk"));
        assertFalse(svc_organizerConditionMatcher.isValidPattern("foo\\bar*"));
        assertFalse(svc_organizerConditionMatcher.isValidPattern("*.jpg, sub/*.png"));
        assertFalse(svc_organizerConditionMatcher.isValidPattern("*."));
        assertFalse(svc_organizerConditionMatcher.isValidPattern("."));
        assertFalse(svc_organizerConditionMatcher.isValidPattern("*.jpg,."));
        assertFalse(svc_organizerConditionMatcher.isValidPattern("a\u0000b"));
        assertFalse(svc_organizerConditionMatcher.isValidPattern("a\u0007b*"));
    }

    @Test
    public void patternMatchingHandlesCaseAndExtensionForms() {
        assertTrue(svc_organizerConditionMatcher.matchesPattern("*.APK", "app.apk"));
        assertTrue(svc_organizerConditionMatcher.matchesPattern("*.apk", "APP.APK"));
        assertTrue(svc_organizerConditionMatcher.matchesPattern("apk", "app.apk"));
        assertTrue(svc_organizerConditionMatcher.matchesPattern(".apk", "app.apk"));
        assertFalse(svc_organizerConditionMatcher.matchesPattern("apk", "app.apk.zip"));
        assertFalse(svc_organizerConditionMatcher.matchesPattern("*.apk", "apk"));
        assertFalse(svc_organizerConditionMatcher.matchesPattern("*.apk", "noext"));

        assertTrue(svc_organizerConditionMatcher.matchesPattern(".jpg *.png", "shot.PNG"));
        assertTrue(svc_organizerConditionMatcher.matchesPattern("*.jpg, *.png ,GIF", "anim.GIF"));
        assertFalse(svc_organizerConditionMatcher.matchesPattern("*.jpg, *.png", "clip.mp4"));

        assertTrue(svc_organizerConditionMatcher.matchesPattern("IMG*", "img_2024.jpg"));
        assertFalse(svc_organizerConditionMatcher.matchesPattern("IMG*", "photo.jpg"));
        assertTrue(svc_organizerConditionMatcher.matchesPattern("report?.txt", "REPORT1.txt"));
        assertFalse(svc_organizerConditionMatcher.matchesPattern("report?.txt", "report12.txt"));

        // Empty filter matches everything, even null file names; non-empty does not.
        assertTrue(svc_organizerConditionMatcher.matchesPattern(null, "anything.bin"));
        assertTrue(svc_organizerConditionMatcher.matchesPattern(" , ", null));
        assertFalse(svc_organizerConditionMatcher.matchesPattern("*.apk", null));
    }

    @Test
    public void globMatchingBoundaries() {
        assertTrue(svc_organizerConditionMatcher.globMatch("*", ""));
        assertTrue(svc_organizerConditionMatcher.globMatch("**a*", "xxa"));
        assertFalse(svc_organizerConditionMatcher.globMatch("?", ""));
        assertTrue(svc_organizerConditionMatcher.globMatch("?", "x"));
        assertFalse(svc_organizerConditionMatcher.globMatch("?", "xy"));
        assertTrue(svc_organizerConditionMatcher.globMatch("a*b?c", "a123bXc"));
        assertFalse(svc_organizerConditionMatcher.globMatch("a*b?c", "a123bc"));
        assertFalse(svc_organizerConditionMatcher.globMatch("*", null));
        assertTrue(svc_organizerConditionMatcher.globMatch("", ""));
        assertFalse(svc_organizerConditionMatcher.globMatch(null, "a"));
        assertFalse(svc_organizerConditionMatcher.globMatch("a*", null));

        assertTrue(svc_organizerConditionMatcher.matchesGlob("IMG_??.JPG", "img_01.jpg"));
        assertFalse(svc_organizerConditionMatcher.matchesGlob("IMG_??.JPG", "img_1.jpg"));
        assertTrue(svc_organizerConditionMatcher.globMatch("*.*", "a.txt"));
        assertFalse(svc_organizerConditionMatcher.globMatch("*.*", "noext"));
    }

    @Test
    public void keywordAndExcludeMatchingSemantics() {
        // Include keywords: AND, case-insensitive.
        assertTrue(svc_organizerConditionMatcher.matchesKeywords("invoice 2024", "Invoice_2024.pdf"));
        assertFalse(svc_organizerConditionMatcher.matchesKeywords("invoice 2024", "invoice_2025.pdf"));
        assertTrue(svc_organizerConditionMatcher.matchesKeywords("a, b", "B-A.txt"));
        assertTrue(svc_organizerConditionMatcher.matchesKeywords(null, null));
        assertTrue(svc_organizerConditionMatcher.matchesKeywords("  ", "anything"));
        assertFalse(svc_organizerConditionMatcher.matchesKeywords("a", null));

        // Exclude keywords: OR, case-insensitive, never matches null file name.
        assertTrue(svc_organizerConditionMatcher.matchesExcludeKeywords("thumb,temp", "IMG_TEMP.jpg"));
        assertFalse(svc_organizerConditionMatcher.matchesExcludeKeywords("thumb,temp", "IMG_2024.jpg"));
        assertFalse(svc_organizerConditionMatcher.matchesExcludeKeywords("", "anything.pdf"));
        assertFalse(svc_organizerConditionMatcher.matchesExcludeKeywords("thumb", null));
    }

    @Test
    public void tokensSplitOnCommasAndWhitespace() {
        assertEquals(Arrays.asList("*.jpg", "*.png", "gif"),
                svc_organizerConditionMatcher.tokens(" *.JPG, \t *.PNG\nGIF "));
        assertEquals(Collections.emptyList(), svc_organizerConditionMatcher.tokens(null));
        assertEquals(Collections.emptyList(), svc_organizerConditionMatcher.tokens(" , \n "));
    }

    @Test
    public void categoryForPatternLookup() {
        String[] names = {"ALL", "IMAGE", "APK"};
        String[] patterns = {"", "*.jpg,*.png", "*.apk,*.xapk"};
        assertEquals("IMAGE", svc_organizerConditionMatcher.categoryForPattern(
                "*.jpg,*.png", names, patterns, "ALL"));
        assertEquals("APK", svc_organizerConditionMatcher.categoryForPattern(
                "*.apk,*.xapk", names, patterns, "ALL"));
        assertEquals("ALL", svc_organizerConditionMatcher.categoryForPattern(
                "", names, patterns, "ALL"));
        assertEquals("ALL", svc_organizerConditionMatcher.categoryForPattern(
                null, names, patterns, "ALL"));
        assertEquals("ALL", svc_organizerConditionMatcher.categoryForPattern(
                "*.custom", names, patterns, "ALL"));
        // Length mismatch never indexes out of bounds.
        assertEquals("ALL", svc_organizerConditionMatcher.categoryForPattern(
                "*.apk,*.xapk", names, new String[]{""}, "ALL"));
        assertEquals("ALL", svc_organizerConditionMatcher.categoryForPattern(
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
                                svc_organizerConditionMatcher.matchesPattern(p, f));
                        assertEquals(label, rule.matchesKeyword(f),
                                svc_organizerConditionMatcher.matchesKeywords(k, f));
                        assertEquals(label, rule.matchesExcludeKeyword(f),
                                svc_organizerConditionMatcher.matchesExcludeKeywords(e, f));
                    }
                }
            }
        }
    }
}
