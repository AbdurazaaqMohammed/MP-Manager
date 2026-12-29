package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OpenTargetNameRulesTest {

    // isPayloadName: original FileOpener.java L280 / L2314

    @Test(expected = NullPointerException.class)
    public void isPayloadName_nullThrows() {
        OpenTargetNameRules.defaultInstance.isPayloadName(null);
    }

    @Test
    public void isPayloadName_emptyIsFalse() {
        assertFalse(OpenTargetNameRules.defaultInstance.isPayloadName(""));
    }

    @Test
    public void isPayloadName_exactPayloadBinIsTrue() {
        assertTrue(OpenTargetNameRules.defaultInstance.isPayloadName("payload.bin"));
    }

    @Test
    public void isPayloadName_suffixChecks() {
        assertTrue(OpenTargetNameRules.defaultInstance.isPayloadName("boot.bin"));
        assertTrue(OpenTargetNameRules.defaultInstance.isPayloadName("update.payload"));
        assertFalse(OpenTargetNameRules.defaultInstance.isPayloadName("notes.txt"));
    }

    // isDatabaseSidecarName: original FileOpener.java L890

    @Test(expected = NullPointerException.class)
    public void isDatabaseSidecarName_nullThrows() {
        OpenTargetNameRules.defaultInstance.isDatabaseSidecarName(null);
    }

    @Test
    public void isDatabaseSidecarName_emptyIsFalse() {
        assertFalse(OpenTargetNameRules.defaultInstance.isDatabaseSidecarName(""));
    }

    @Test
    public void isDatabaseSidecarName_walAndShmAreTrue() {
        assertTrue(OpenTargetNameRules.defaultInstance.isDatabaseSidecarName("main-wal"));
        assertTrue(OpenTargetNameRules.defaultInstance.isDatabaseSidecarName("main-shm"));
    }

    @Test
    public void isDatabaseSidecarName_journalTrueAndPlainDbFalse() {
        assertTrue(OpenTargetNameRules.defaultInstance.isDatabaseSidecarName("main-journal"));
        assertFalse(OpenTargetNameRules.defaultInstance.isDatabaseSidecarName("main.db"));
    }

    // isOfficePreviewName: original FileOpener.java L1518-1519

    @Test(expected = NullPointerException.class)
    public void isOfficePreviewName_nullThrows() {
        OpenTargetNameRules.defaultInstance.isOfficePreviewName(null);
    }

    @Test
    public void isOfficePreviewName_emptyIsFalse() {
        assertFalse(OpenTargetNameRules.defaultInstance.isOfficePreviewName(""));
    }

    @Test
    public void isOfficePreviewName_officeSuffixesAreTrue() {
        assertTrue(OpenTargetNameRules.defaultInstance.isOfficePreviewName("book.xlsx"));
        assertTrue(OpenTargetNameRules.defaultInstance.isOfficePreviewName("deck.pptx"));
    }

    @Test
    public void isOfficePreviewName_compoundNamesAndOtherFalse() {
        assertTrue(OpenTargetNameRules.defaultInstance.isOfficePreviewName("book.xlsx.zip"));
        assertTrue(OpenTargetNameRules.defaultInstance.isOfficePreviewName("deck.pptx.zip"));
        assertFalse(OpenTargetNameRules.defaultInstance.isOfficePreviewName("book.docx"));
    }

    // isClassFileName: original FileOpener.java L1827-1828

    @Test
    public void isClassFileName_nullIsFalse() {
        assertFalse(OpenTargetNameRules.defaultInstance.isClassFileName(null));
    }

    @Test
    public void isClassFileName_emptyIsFalse() {
        assertFalse(OpenTargetNameRules.defaultInstance.isClassFileName(""));
    }

    @Test
    public void isClassFileName_classSuffixesAreTrue() {
        assertTrue(OpenTargetNameRules.defaultInstance.isClassFileName("Main.class"));
        assertTrue(OpenTargetNameRules.defaultInstance.isClassFileName("foo.CLASS"));
    }

    @Test
    public void isClassFileName_otherNamesAreFalse() {
        assertFalse(OpenTargetNameRules.defaultInstance.isClassFileName("foo.class.txt"));
        assertFalse(OpenTargetNameRules.defaultInstance.isClassFileName("classes"));
    }
}
