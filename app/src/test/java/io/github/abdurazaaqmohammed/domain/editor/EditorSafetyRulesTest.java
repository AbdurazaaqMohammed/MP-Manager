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
    @Test public void wordWrap_sessionOverride_true() {
        Assert.assertTrue(EditorSafetyRules.defaultInstance.resolveEffectiveWordWrap(true, true, 99_999_999, true));
    }
    @Test public void wordWrap_sessionOverride_false() {
        Assert.assertFalse(EditorSafetyRules.defaultInstance.resolveEffectiveWordWrap(false, false, 0, true));
    }

    /** long line under threshold forces wrap on */
    @Test public void wordWrap_ultraLongLine_atThreshold() {
        Assert.assertTrue(EditorSafetyRules.defaultInstance.resolveEffectiveWordWrap(
                null, true, EditorSafetyRules.defaultInstance.AUTO_WORD_WRAP_MAX_CHARS, false));
    }
    /** long line over threshold falls through to default */
    @Test public void wordWrap_ultraLongLine_overThreshold() {
        Assert.assertFalse(EditorSafetyRules.defaultInstance.resolveEffectiveWordWrap(
                null, true, EditorSafetyRules.defaultInstance.AUTO_WORD_WRAP_MAX_CHARS + 1, false));
    }
    /** long line at zero length — edge case 0 */
    @Test public void wordWrap_ultraLongLine_zeroLen() {
        Assert.assertTrue(EditorSafetyRules.defaultInstance.resolveEffectiveWordWrap(null, true, 0, false));
    }

    /** no ultra-long, large file, over threshold → default */
    @Test public void wordWrap_default_overThreshold() {
        Assert.assertFalse(EditorSafetyRules.defaultInstance.resolveEffectiveWordWrap(
                null, false, EditorSafetyRules.defaultInstance.AUTO_WORD_WRAP_MAX_CHARS + 1, false));
    }
    /** no ultra-long, large file, at threshold → default */
    @Test public void wordWrap_default_atThreshold() {
        Assert.assertTrue(EditorSafetyRules.defaultInstance.resolveEffectiveWordWrap(
                null, false, EditorSafetyRules.defaultInstance.AUTO_WORD_WRAP_MAX_CHARS, true));
    }
    /** no ultra-long, large file, zero → default */
    @Test public void wordWrap_default_zeroLen() {
        Assert.assertTrue(EditorSafetyRules.defaultInstance.resolveEffectiveWordWrap(null, false, 0, true));
    }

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
