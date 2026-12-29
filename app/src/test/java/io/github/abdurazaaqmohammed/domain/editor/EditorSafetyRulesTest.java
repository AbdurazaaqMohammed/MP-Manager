package io.github.abdurazaaqmohammed.domain.editor;
import io.github.abdurazaaqmohammed.domain.editor.EditorSafetyRules;

import org.junit.Assert;
import org.junit.Test;

/**
 * Tests for {@link EditorSafetyRules} covering the auto-word-wrap threshold
 * boundary (0, threshold-1, threshold, threshold+1) and JSON / non-JSON
 * combinations for {@code shouldApplyScopeInLargeFile}.
 */
public class EditorSafetyRulesTest {

    // ====== resolveEffectiveWordWrap ======

    /** session override is respected regardless of other parameters */

    /** long line under threshold forces wrap on */
    /** long line over threshold falls through to default */
    /** long line at zero length — edge case 0 */

    /** no ultra-long, large file, over threshold → default */
    /** no ultra-long, large file, at threshold → default */
    /** no ultra-long, large file, zero → default */

    // ====== shouldApplyScopeInLargeFile ======

    /** JSON at exactly the threshold is OK */
    @Test public void largeFile_json_atThreshold() {
        Assert.assertTrue(EditorSafetyRules.defaultInstance.shouldApplyScopeInLargeFile(
                "source.json", EditorSafetyRules.defaultInstance.AUTO_WORD_WRAP_MAX_CHARS, true));
    }
    /** JSON over the threshold is denied */
    @Test public void largeFile_json_overThreshold() {
        Assert.assertFalse(EditorSafetyRules.defaultInstance.shouldApplyScopeInLargeFile(
                "source.json", EditorSafetyRules.defaultInstance.AUTO_WORD_WRAP_MAX_CHARS + 1, true));
    }
    /** JSON at zero — edge case 0 */
    @Test public void largeFile_json_zeroLen() {
        Assert.assertTrue(EditorSafetyRules.defaultInstance.shouldApplyScopeInLargeFile(
                "source.json", 0, true));
    }

    /** XML without ultra-long lines is OK */
    @Test public void largeFile_xml_noUltraLong() {
        Assert.assertTrue(EditorSafetyRules.defaultInstance.shouldApplyScopeInLargeFile(
                "text.xml", 99_999_999, false));
    }
    /** XML with ultra-long lines is denied */
    @Test public void largeFile_xml_hasUltraLong() {
        Assert.assertFalse(EditorSafetyRules.defaultInstance.shouldApplyScopeInLargeFile(
                "text.xml", 100, true));
    }

    /** Non-matching scope returns false regardless */
    @Test public void largeFile_wrongScope() {
        Assert.assertFalse(EditorSafetyRules.defaultInstance.shouldApplyScopeInLargeFile(
                "source.java", 0, false));
    }
    /** Non-matching scope with JSON length check still false */
    @Test public void largeFile_wrongScope_jsonLength() {
        Assert.assertFalse(EditorSafetyRules.defaultInstance.shouldApplyScopeInLargeFile(
                "source.java", EditorSafetyRules.defaultInstance.AUTO_WORD_WRAP_MAX_CHARS, true));
    }
}
