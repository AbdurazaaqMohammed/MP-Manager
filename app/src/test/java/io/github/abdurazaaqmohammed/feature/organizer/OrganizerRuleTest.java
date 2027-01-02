package io.github.abdurazaaqmohammed.feature.organizer;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.organizer.OrganizerRule;

/** Pure-JVM coverage for OrganizerRule's matching, sizing and rename helpers. */
public class OrganizerRuleTest {

    private static OrganizerRule rule() {
        return new OrganizerRule("id", "name", "/sdcard/Download");
    }

    // ---- parseSize ----
    @Test
    public void parseSizeUnits() {
        assertEquals(0, OrganizerRule.parseSize(null));
        assertEquals(0, OrganizerRule.parseSize(""));
        assertEquals(0, OrganizerRule.parseSize("abc"));
        assertEquals(0, OrganizerRule.parseSize("-5MB")); // non-positive rejected
        assertEquals(512, OrganizerRule.parseSize("512"));
        assertEquals(1024, OrganizerRule.parseSize("1KB"));
        assertEquals(1024L * 1024, OrganizerRule.parseSize("1MB"));
        assertEquals(1536L * 1024 * 1024, OrganizerRule.parseSize("1.5GB"));
    }

    // ---- matchesPattern ----
    @Test
    public void patternEmptyMatchesEverything() {
        OrganizerRule r = rule();
        assertTrue(r.matchesPattern("anything.apk"));
        assertTrue(r.matchesPattern("no-extension"));
    }

    @Test
    public void patternExtensionForms() {
        OrganizerRule r = rule();
        r.pattern = "*.apk";
        assertTrue(r.matchesPattern("app.apk"));
        assertTrue(r.matchesPattern("APP.APK"));  // case-insensitive
        assertFalse(r.matchesPattern("app.zip"));

        r.pattern = ".txt, .pdf";
        assertTrue(r.matchesPattern("notes.txt"));
        assertTrue(r.matchesPattern("book.pdf"));
        assertFalse(r.matchesPattern("book.epub"));
    }

    @Test
    public void patternGlobs() {
        OrganizerRule r = rule();
        r.pattern = "IMG*";
        assertTrue(r.matchesPattern("IMG_2024.jpg"));
        assertFalse(r.matchesPattern("photo.jpg"));

        r.pattern = "report?.txt";
        assertTrue(r.matchesPattern("report1.txt"));
        assertTrue(r.matchesPattern("reportA.txt"));
        assertFalse(r.matchesPattern("report12.txt"));
    }

    // ---- matchesCategory ----
    @Test
    public void patternAcceptsSpacesToo() {
        OrganizerRule r = rule();
        // A space-separated list used to become one literal token and match
        // nothing, so the rule looked broken instead of mis-typed.
        r.pattern = "*.jpg *.png";
        assertTrue(r.matchesPattern("photo.jpg"));
        assertTrue(r.matchesPattern("shot.PNG"));
        assertFalse(r.matchesPattern("clip.mp4"));
        assertEquals(2, r.patterns().size());

        r.pattern = "*.jpg, *.png ,GIF";
        assertEquals(3, r.patterns().size());
        assertTrue(r.matchesPattern("anim.gif"));

        r.pattern = "   ";
        assertTrue(r.patterns().isEmpty());
        assertTrue(r.matchesPattern("anything.bin"));
    }

    @Test
    public void categoryMatchesByExtension() {
        OrganizerRule r = rule();
        assertTrue(r.matchesCategory("photo.JPG"));  // ALL by default
        r.category = OrganizerRule.Category.IMAGE;
        assertTrue(r.matchesCategory("photo.JPG"));
        assertTrue(r.matchesCategory("pic.webp"));
        assertFalse(r.matchesCategory("song.mp3"));
        assertFalse(r.matchesCategory("no-extension"));

        r.category = OrganizerRule.Category.ARCHIVE;
        assertTrue(r.matchesCategory("pack.7z"));
        assertFalse(r.matchesCategory("pack.pdf"));
    }

    @Test
    public void patternAndCategoryCombine() {
        OrganizerRule r = rule();
        r.pattern = "*.jpg,*.mp3";
        r.category = OrganizerRule.Category.IMAGE;
        assertTrue(r.matchesPattern("a.jpg") && r.matchesCategory("a.jpg"));
        assertFalse(r.matchesCategory("b.mp3")); // pattern matches but category does not
    }

    @Test
    public void chipPatternAgreesWithCategoryFilter() {
        // The visible pattern written by a one-tap chip must select exactly the
        // same files the category condition does — no second, divergent table.
        OrganizerRule p = rule();
        OrganizerRule c = rule();
        for (OrganizerRule.Category cat : OrganizerRule.Category.values()) {
            p.pattern = OrganizerRule.patternForCategory(cat);
            c.category = cat;
            String[] names = {"a.jpg", "a.webp", "a.mp4", "a.mp3", "a.pdf", "a.zip", "a.apk", "a.xapk", "a.txt", "noext"};
            for (String n : names) {
                // ALL category -> patternForCategory is empty -> matches all,
                // exactly like matchesCategory for ALL.
                assertEquals("category=" + cat + " file=" + n,
                        c.matchesCategory(n), p.matchesPattern(n));
            }
        }
    }

    // ---- renameFor ----
    @Test
    public void renameExpandsAllTokens() {
        String result = OrganizerRule.renameFor("IMG_001.jpg", "{name}_{index}.{ext}", 3);
        assertEquals("IMG_001_3.jpg", result);

        result = OrganizerRule.renameFor("report.pdf", "X_{index}", 7);
        assertEquals("X_7", result);
    }

    @Test
    public void renameEmptyTemplateUsesSafeDefault() {
        assertEquals("IMG_001_2.jpg", OrganizerRule.renameFor("IMG_001.jpg", "", 2));
        assertEquals("IMG_001_2.jpg", OrganizerRule.renameFor("IMG_001.jpg", null, 2));
    }

    @Test
    public void renameDateTokenHasFixedLength() {
        String result = OrganizerRule.renameFor("a.txt", "{date}_{name}.{ext}", 1);
        assertTrue(result.matches("\\d{8}_a\\.txt"));
    }

    // ---- copy ----
    @Test
    public void copyIsIndependent() {
        OrganizerRule a = rule();
        a.pattern = "*.apk";
        OrganizerRule b = a.copy();
        assertNotSame(a, b);
        b.pattern = "*.zip";
        assertEquals("*.apk", a.pattern);
        assertEquals("*.zip", b.pattern);
    }

    // ---- keyword ----
    @Test
    public void keywordEmptyMatchesEverything() {
        OrganizerRule r = rule();
        assertTrue(r.matchesKeyword("anything.apk"));
        assertTrue(r.matchesKeyword(null));
    }

    @Test
    public void keywordRequiresEveryToken() {
        OrganizerRule r = rule();
        r.keyword = "invoice 2024";
        assertTrue(r.matchesKeyword("Invoice_2024.pdf"));   // case-insensitive
        assertFalse(r.matchesKeyword("invoice_2025.pdf"));  // AND, not OR
        r.keyword = "a, b";
        assertTrue(r.matchesKeyword("b-a.txt"));            // commas split too
        assertFalse(r.matchesKeyword("a.txt"));
    }

    // ---- new action fields ----
    @Test
    public void copyKeepsKeywordAndTrashFlag() {
        OrganizerRule r = rule();
        r.keyword = "tax";
        r.trashOnDelete = true;
        r.excludeKeyword = "thumb";
        OrganizerRule c = r.copy();
        assertEquals("tax", c.keyword);
        assertEquals("thumb", c.excludeKeyword);
        assertTrue(c.trashOnDelete);
    }

    @Test
    public void targetAndTemplateRequirementsPerAction() {
        OrganizerRule r = rule();
        r.action = OrganizerRule.Action.MOVE;
        assertTrue(r.needsTargetDir());
        assertFalse(r.usesNameTemplate());
        r.action = OrganizerRule.Action.RENAME;
        assertFalse(r.needsTargetDir());
        assertTrue(r.usesNameTemplate());
        r.action = OrganizerRule.Action.DELETE;
        assertFalse(r.needsTargetDir());
        assertFalse(r.usesConflict());
    }

    @Test
    public void excludeKeywordSkipsOnAnyHit() {
        OrganizerRule r = rule();
        assertFalse(r.matchesExcludeKeyword("anything.pdf"));  // empty excludes nothing
        r.excludeKeyword = "thumb, temp";
        assertTrue(r.matchesExcludeKeyword("IMG_thumb.jpg"));
        assertTrue(r.matchesExcludeKeyword("TEMP_file.txt"));  // case-insensitive OR
        assertFalse(r.matchesExcludeKeyword("IMG_2024.jpg"));
        assertFalse(r.matchesExcludeKeyword(null));
    }
}
