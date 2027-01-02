package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.files.FileClickRules;

/** Unit tests for the pure click-branch conditions in FileClickRules. */
public class FileClickRulesTest {

    private static final String[] TEXT_EXTS = {".txt", ".md"};
    private static final String[] EMPTY_EXTS = {};

    // normalizeName

    @Test
    public void normalizeName_nullReturnsEmpty() {
        assertEquals("", FileClickRules.defaultInstance.normalizeName(null));
    }

    @Test
    public void normalizeName_emptyReturnsEmpty() {
        assertEquals("", FileClickRules.defaultInstance.normalizeName(""));
    }

    @Test
    public void normalizeName_lowercasesMixedCase() {
        assertEquals("readme.md", FileClickRules.defaultInstance.normalizeName("ReaDMe.MD"));
    }

    @Test
    public void normalizeName_keepsLowerCaseUnchanged() {
        assertEquals("file.txt", FileClickRules.defaultInstance.normalizeName("file.txt"));
    }

    @Test
    public void stripDuplicateSuffixOnlyRemovesNumericMarkers() {
        FileClickRules rules = FileClickRules.defaultInstance;
        assertEquals("file.json", rules.stripDuplicateSuffix("file.json (1) (23)"));
        assertEquals("file (1).json", rules.stripDuplicateSuffix("file (1).json"));
        assertEquals("file.json (draft)", rules.stripDuplicateSuffix("file.json (draft)"));
        assertEquals("file.json ()", rules.stripDuplicateSuffix("file.json ()"));
        assertEquals("", rules.stripDuplicateSuffix(null));
    }





    // isImageSuffixOrDevBlock





    // isPayloadSuffix





    // isSplitPackageSuffix

    @Test
    public void isSplitPackageSuffix_nullReturnsFalse() {
        assertFalse(FileClickRules.defaultInstance.isSplitPackageSuffix(null));
    }

    @Test
    public void isSplitPackageSuffix_matchesAllFourSuffixes() {
        assertTrue(FileClickRules.defaultInstance.isSplitPackageSuffix("app.apks"));
        assertTrue(FileClickRules.defaultInstance.isSplitPackageSuffix("app.xapk"));
        assertTrue(FileClickRules.defaultInstance.isSplitPackageSuffix("app.aspk"));
        assertTrue(FileClickRules.defaultInstance.isSplitPackageSuffix("app.apkm"));
    }

    @Test
    public void isSplitPackageSuffix_rejectsPlainApk() {
        assertFalse(FileClickRules.defaultInstance.isSplitPackageSuffix("app.apk"));
        assertFalse(FileClickRules.defaultInstance.isSplitPackageSuffix("apks"));
    }

    @Test
    public void isSplitPackageSuffix_emptyReturnsFalse() {
        assertFalse(FileClickRules.defaultInstance.isSplitPackageSuffix(""));
    }

    // isDatabaseExtension





    // matchesAnyExtension




}
