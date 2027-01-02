package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.files.OpenTargetRules;

/**
 * Unit checks for {@link OpenTargetRules}.
 * Cover isCompareDiffName and builtinDefaultKey boundaries.
 */
public class OpenTargetRulesTest {

    // --- isCompareDiffName ---

    @Test
    public void mtcrSuffixIsCompareDiff() {
        assertTrue(OpenTargetRules.isCompareDiffName("result.mtcr"));
    }

    @Test
    public void dexdiffSuffixIsCompareDiff() {
        assertTrue(OpenTargetRules.isCompareDiffName("result.dexdiff"));
    }

    @Test
    public void suffixCheckIgnoresCase() {
        assertTrue(OpenTargetRules.isCompareDiffName("RESULT.MTCR"));
        assertTrue(OpenTargetRules.isCompareDiffName("Result.DexDiff"));
    }

    @Test
    public void dotOnlyNameWithSuffixIsCompareDiff() {
        assertTrue(OpenTargetRules.isCompareDiffName(".mtcr"));
        assertTrue(OpenTargetRules.isCompareDiffName(".dexdiff"));
    }

    @Test
    public void otherNamesAreNotCompareDiff() {
        assertFalse(OpenTargetRules.isCompareDiffName("notes.txt"));
        assertFalse(OpenTargetRules.isCompareDiffName("mtcr"));
        assertFalse(OpenTargetRules.isCompareDiffName("result.mtcrgz"));
        assertFalse(OpenTargetRules.isCompareDiffName("result.dexdiff.bak"));
    }

    @Test
    public void nullNameIsNotCompareDiff() {
        assertFalse(OpenTargetRules.isCompareDiffName(null));
    }

    @Test
    public void emptyNameIsNotCompareDiff() {
        assertFalse(OpenTargetRules.isCompareDiffName(""));
    }

    // --- builtinDefaultKey ---

    @Test
    public void extensionMapsToKey() {
        assertEquals("openwith_builtin_txt", OpenTargetRules.builtinDefaultKey("notes.txt"));
    }

    @Test
    public void lastExtensionWins() {
        assertEquals("openwith_builtin_gz", OpenTargetRules.builtinDefaultKey("archive.tar.gz"));
    }

    @Test
    public void keyUsesLowerCase() {
        assertEquals("openwith_builtin_txt", OpenTargetRules.builtinDefaultKey("NOTES.TXT"));
    }

    @Test
    public void keyStripsNonAlphanumericChars() {
        assertEquals("openwith_builtin_xt2", OpenTargetRules.builtinDefaultKey("app.xt-2"));
    }

    @Test
    public void nameWithoutExtensionUsesNoext() {
        assertEquals("openwith_builtin_noext", OpenTargetRules.builtinDefaultKey("noext"));
    }

    @Test
    public void trailingDotUsesNoext() {
        assertEquals("openwith_builtin_noext", OpenTargetRules.builtinDefaultKey("file."));
    }

    @Test
    public void emptyNameUsesNoext() {
        assertEquals("openwith_builtin_noext", OpenTargetRules.builtinDefaultKey(""));
    }

    @Test
    public void nullNameUsesNoext() {
        assertEquals("openwith_builtin_noext", OpenTargetRules.builtinDefaultKey(null));
    }

    @Test
    public void nonAsciiExtensionUsesNoext() {
        assertEquals("openwith_builtin_noext", OpenTargetRules.builtinDefaultKey("\u6587\u4ef6.\u6587\u6863"));
    }
}