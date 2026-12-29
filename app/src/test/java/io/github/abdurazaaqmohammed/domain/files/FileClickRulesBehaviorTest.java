package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Behavioral tests for suffix case, compound names, and cross-category boundaries. */
public class FileClickRulesBehaviorTest {

    private static final String[] TEXT_EXTS = {".txt", ".md", ".json", ".db"};

    // 1. Suffix case insensitivity: normalizeName lowercases, then all suffix checks match.

    @Test
    public void fileSuffixCaseInsensitivity() {
        // normalizeName lowercases; callers pass the normalized name to suffix checks.
        String json = FileClickRules.defaultInstance.normalizeName("DATA.JSON");
        String gradle = FileClickRules.defaultInstance.normalizeName("BUILD.GRADLE");
        String yaml = FileClickRules.defaultInstance.normalizeName("CONFIG.YAML");
        assertTrue(FileClickRules.defaultInstance.isPlainTextSuffix(json));
        assertTrue(FileClickRules.defaultInstance.isPlainTextSuffix(gradle));
        assertTrue(FileClickRules.defaultInstance.isPlainTextSuffix(yaml));

        String img = FileClickRules.defaultInstance.normalizeName("BOOT.IMG");
        String iso = FileClickRules.defaultInstance.normalizeName("SYSTEM.ISO");
        assertTrue(FileClickRules.defaultInstance.isImageSuffixOrDevBlock(img, false));
        assertTrue(FileClickRules.defaultInstance.isImageSuffixOrDevBlock(iso, false));

        String bin = FileClickRules.defaultInstance.normalizeName("FIRMWARE.BIN");
        String payload = FileClickRules.defaultInstance.normalizeName("UPDATE.PAYLOAD");
        assertTrue(FileClickRules.defaultInstance.isPayloadSuffix(bin));
        assertTrue(FileClickRules.defaultInstance.isPayloadSuffix(payload));

        String apks = FileClickRules.defaultInstance.normalizeName("APP.APKS");
        String xapk = FileClickRules.defaultInstance.normalizeName("APP.XAPK");
        String aspk = FileClickRules.defaultInstance.normalizeName("APP.ASPK");
        String apkm = FileClickRules.defaultInstance.normalizeName("APP.APKM");
        assertTrue(FileClickRules.defaultInstance.isSplitPackageSuffix(apks));
        assertTrue(FileClickRules.defaultInstance.isSplitPackageSuffix(xapk));
        assertTrue(FileClickRules.defaultInstance.isSplitPackageSuffix(aspk));
        assertTrue(FileClickRules.defaultInstance.isSplitPackageSuffix(apkm));

        assertEquals("data.json", FileClickRules.defaultInstance.normalizeName("DATA.JSON"));
    }

    // 2. Compound filenames with multiple dots — last suffix determines behavior.

    @Test
    public void compoundFileSuffixes() {
        // Payload compound — .bin suffix recognized
        assertTrue(FileClickRules.defaultInstance.isPayloadSuffix("firmware.bin"));

        // Split-package compound — .apks suffix recognized
        assertTrue(FileClickRules.defaultInstance.isSplitPackageSuffix("app.apks"));

        // Image compound with dot-separated version — ends with .iso
        assertTrue(FileClickRules.defaultInstance.isImageSuffixOrDevBlock("system.v1.iso", false));

        // Plain compound where backup suffix does NOT match any recognized category
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix("notes.txt.bak"));
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix("firmware.bin.bak"));
        assertFalse(FileClickRules.defaultInstance.isImageSuffixOrDevBlock("boot.img.bak", false));
        assertFalse(FileClickRules.defaultInstance.isSplitPackageSuffix("app.apks.bak"));
    }

    // 3. Text vs. database recognition boundary — no overlap.

    @Test
    public void textVsDatabaseRecognitionBoundary() {
        // .db is database, NOT plain text
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix("mydb.db"));

        // .json is text, NOT database
        assertTrue(FileClickRules.defaultInstance.isPlainTextSuffix("data.json"));
        assertFalse(FileClickRules.defaultInstance.isDatabaseExtension(".json"));

        // .sqlite is database, NOT text
        assertTrue(FileClickRules.defaultInstance.isDatabaseExtension(".sqlite"));
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix("data.sqlite"));

        // .db3 is database, NOT text
        assertTrue(FileClickRules.defaultInstance.isDatabaseExtension(".db3"));
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix("data.db3"));

        // .txt is text, NOT database
        assertTrue(FileClickRules.defaultInstance.isPlainTextSuffix("notes.txt"));
        assertFalse(FileClickRules.defaultInstance.isDatabaseExtension(".txt"));

        // matchesAnyExtension: database exts should match a list containing them
        assertTrue(FileClickRules.defaultInstance.matchesAnyExtension(".db", TEXT_EXTS));
    }

    // 4. Cross-category rejection — a file in one category must not leak into another.

    @Test
    public void crossCategoryRejection() {
        // Database files should not be payload
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix("mydb.db"));
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix("data.sqlite"));

        // Database files should not be split packages
        assertFalse(FileClickRules.defaultInstance.isSplitPackageSuffix("mydb.db"));
        assertFalse(FileClickRules.defaultInstance.isSplitPackageSuffix("data.sqlite"));

        // Payload files should not be plain text
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix("firmware.bin"));
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix("update.payload"));

        // Split-package files should not be plain text or payload
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix("app.apks"));
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix("app.xapk"));

        // Image files should not be payload
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix("boot.img"));
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix("system.iso"));
    }

    // 5. Null safety and normalizeName edge behavior.

    @Test
    public void nullSafetyAndNormalizeEdgeBehavior() {
        // normalizeName: null maps to empty string
        assertEquals("", FileClickRules.defaultInstance.normalizeName(null));
        assertEquals("", FileClickRules.defaultInstance.normalizeName(""));

        // Empty string is safe for all suffix checks
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix(""));
        assertFalse(FileClickRules.defaultInstance.isImageSuffixOrDevBlock("", false));
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix(""));
        assertFalse(FileClickRules.defaultInstance.isSplitPackageSuffix(""));
        assertFalse(FileClickRules.defaultInstance.isDatabaseExtension(""));

        // Null name is safe for all suffix checks
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix(null));
        assertFalse(FileClickRules.defaultInstance.isImageSuffixOrDevBlock(null, false));
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix(null));
        assertFalse(FileClickRules.defaultInstance.isSplitPackageSuffix(null));
        assertFalse(FileClickRules.defaultInstance.isDatabaseExtension(null));

        // null in matchesAnyExtension is safe
        assertFalse(FileClickRules.defaultInstance.matchesAnyExtension(null, TEXT_EXTS));
        assertFalse(FileClickRules.defaultInstance.matchesAnyExtension(".txt", null));
    }
}
