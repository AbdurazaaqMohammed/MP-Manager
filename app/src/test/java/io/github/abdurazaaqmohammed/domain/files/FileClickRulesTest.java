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

    @Test
    public void isPlainTextSuffix_nullReturnsFalse() {
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix(null));
    }

    @Test
    public void isPlainTextSuffix_emptyReturnsFalse() {
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix(""));
    }

    @Test
    public void isPlainTextSuffix_matchesTextSuffixes() {
        assertTrue(FileClickRules.defaultInstance.isPlainTextSuffix("notes.txt"));
        assertTrue(FileClickRules.defaultInstance.isPlainTextSuffix("data.json"));
        assertTrue(FileClickRules.defaultInstance.isPlainTextSuffix("build.gradle"));
        assertTrue(FileClickRules.defaultInstance.isPlainTextSuffix("config.rc"));
    }

    @Test
    public void isPlainTextSuffix_rejectsUnknownSuffix() {
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix("photo.jpg"));
        assertFalse(FileClickRules.defaultInstance.isPlainTextSuffix("txt"));
    }

    // isImageSuffixOrDevBlock

    @Test
    public void isImageSuffixOrDevBlock_nullNameFalseUnlessDevBlock() {
        assertFalse(FileClickRules.defaultInstance.isImageSuffixOrDevBlock(null, false));
        assertTrue(FileClickRules.defaultInstance.isImageSuffixOrDevBlock(null, true));
    }

    @Test
    public void isImageSuffixOrDevBlock_matchesImgAndIso() {
        assertTrue(FileClickRules.defaultInstance.isImageSuffixOrDevBlock("boot.img", false));
        assertTrue(FileClickRules.defaultInstance.isImageSuffixOrDevBlock("system.iso", false));
    }

    @Test
    public void isImageSuffixOrDevBlock_devBlockPathWins() {
        assertTrue(FileClickRules.defaultInstance.isImageSuffixOrDevBlock("anything", true));
    }

    @Test
    public void isImageSuffixOrDevBlock_rejectsOtherNames() {
        assertFalse(FileClickRules.defaultInstance.isImageSuffixOrDevBlock("file.zip", false));
        assertFalse(FileClickRules.defaultInstance.isImageSuffixOrDevBlock("file.img.exe", false));
    }

    // isPayloadSuffix

    @Test
    public void isPayloadSuffix_nullReturnsFalse() {
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix(null));
    }

    @Test
    public void isPayloadSuffix_matchesPayloadBin() {
        assertTrue(FileClickRules.defaultInstance.isPayloadSuffix("payload.bin"));
    }

    @Test
    public void isPayloadSuffix_matchesBinAndPayload() {
        assertTrue(FileClickRules.defaultInstance.isPayloadSuffix("firmware.bin"));
        assertTrue(FileClickRules.defaultInstance.isPayloadSuffix("update.payload"));
    }

    @Test
    public void isPayloadSuffix_rejectsUnrelated() {
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix("payload.txt"));
        assertFalse(FileClickRules.defaultInstance.isPayloadSuffix("payload"));
    }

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

    @Test
    public void isDatabaseExtension_nullReturnsFalse() {
        assertFalse(FileClickRules.defaultInstance.isDatabaseExtension(null));
    }

    @Test
    public void isDatabaseExtension_matchesCoreExtensions() {
        assertTrue(FileClickRules.defaultInstance.isDatabaseExtension(".db"));
        assertTrue(FileClickRules.defaultInstance.isDatabaseExtension(".sqlite"));
        assertTrue(FileClickRules.defaultInstance.isDatabaseExtension(".sqlite3"));
        assertTrue(FileClickRules.defaultInstance.isDatabaseExtension(".db3"));
    }

    @Test
    public void isDatabaseExtension_rejectsOtherExtensions() {
        assertFalse(FileClickRules.defaultInstance.isDatabaseExtension(".txt"));
        assertFalse(FileClickRules.defaultInstance.isDatabaseExtension("db"));
    }

    @Test
    public void isDatabaseExtension_emptyReturnsFalse() {
        assertFalse(FileClickRules.defaultInstance.isDatabaseExtension(""));
    }

    // matchesAnyExtension

    @Test
    public void matchesAnyExtension_nullExtReturnsFalse() {
        assertFalse(FileClickRules.defaultInstance.matchesAnyExtension(null, TEXT_EXTS));
    }

    @Test
    public void matchesAnyExtension_nullListReturnsFalse() {
        assertFalse(FileClickRules.defaultInstance.matchesAnyExtension(".txt", null));
    }

    @Test
    public void matchesAnyExtension_matchesInList() {
        assertTrue(FileClickRules.defaultInstance.matchesAnyExtension(".txt", TEXT_EXTS));
        assertTrue(FileClickRules.defaultInstance.matchesAnyExtension(".md", TEXT_EXTS));
    }

    @Test
    public void matchesAnyExtension_rejectsOutsideListAndEmptyList() {
        assertFalse(FileClickRules.defaultInstance.matchesAnyExtension(".zip", TEXT_EXTS));
        assertFalse(FileClickRules.defaultInstance.matchesAnyExtension(".txt", EMPTY_EXTS));
    }
}
