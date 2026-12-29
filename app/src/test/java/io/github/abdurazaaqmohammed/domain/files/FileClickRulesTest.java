package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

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

    // isPlainTextSuffix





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
