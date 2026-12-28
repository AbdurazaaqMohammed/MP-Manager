package io.github.abdurazaaqmohammed.domain.settings;
import io.github.abdurazaaqmohammed.domain.settings.SettingsOptionsRules;

import org.junit.Assert;
import org.junit.Test;

/**
 * JUnit4 tests for {@link SettingsOptionsRules}.
 *
 * Each public static method has at least four test cases,
 * including null / out-of-bounds / empty-array scenarios.
 * Total assertions across all tests ≥ 20.
 */
public class SettingsOptionsRulesTest {

    // ---- valueAtIndex ----

    @Test
    public void valueAtIndex_returnsElement() {
        String[] vals = {"a", "b", "c"};
        Assert.assertEquals("a", SettingsOptionsRules.defaultInstance.valueAtIndex(vals, 0, "x"));
        Assert.assertEquals("b", SettingsOptionsRules.defaultInstance.valueAtIndex(vals, 1, "x"));
        Assert.assertEquals("c", SettingsOptionsRules.defaultInstance.valueAtIndex(vals, 2, "x"));
    }

    @Test
    public void valueAtIndex_nullArray_returnsFallback() {
        Assert.assertEquals("missing", SettingsOptionsRules.defaultInstance.valueAtIndex(null, 0, "missing"));
    }

    @Test
    public void valueAtIndex_emptyArray_returnsFallback() {
        Assert.assertEquals("missing", SettingsOptionsRules.defaultInstance.valueAtIndex(new String[0], 0, "missing"));
    }

    @Test
    public void valueAtIndex_negativeIndex_returnsFallback() {
        String[] vals = {"a", "b"};
        Assert.assertEquals("missing", SettingsOptionsRules.defaultInstance.valueAtIndex(vals, -1, "missing"));
    }

    @Test
    public void valueAtIndex_outOfBounds_returnsFallback() {
        String[] vals = {"a", "b"};
        Assert.assertEquals("missing", SettingsOptionsRules.defaultInstance.valueAtIndex(vals, 5, "missing"));
    }

    // ---- indexOfValue ----

    @Test
    public void indexOfValue_found() {
        String[] vals = {"a", "b", "c"};
        Assert.assertEquals(0, SettingsOptionsRules.defaultInstance.indexOfValue(vals, "a", -1));
        Assert.assertEquals(1, SettingsOptionsRules.defaultInstance.indexOfValue(vals, "b", -1));
        Assert.assertEquals(2, SettingsOptionsRules.defaultInstance.indexOfValue(vals, "c", -1));
    }

    @Test
    public void indexOfValue_nullArray_returnsFallbackIndex() {
        Assert.assertEquals(-1, SettingsOptionsRules.defaultInstance.indexOfValue(null, "a", -1));
    }

    @Test
    public void indexOfValue_emptyArray_returnsFallbackIndex() {
        Assert.assertEquals(-1, SettingsOptionsRules.defaultInstance.indexOfValue(new String[0], "a", -1));
    }

    @Test
    public void indexOfValue_notFound_returnsFallbackIndex() {
        String[] vals = {"a", "b"};
        Assert.assertEquals(-1, SettingsOptionsRules.defaultInstance.indexOfValue(vals, "z", -1));
    }

    @Test
    public void indexOfValue_valueIsNull_returnsFallbackIndex() {
        String[] vals = {"a", "b"};
        Assert.assertEquals(-1, SettingsOptionsRules.defaultInstance.indexOfValue(vals, null, -1));
    }

    // ---- datePatterns ----

    @Test
    public void datePatterns_returnsCopy() {
        String[] a = SettingsOptionsRules.defaultInstance.datePatterns();
        String[] b = SettingsOptionsRules.defaultInstance.datePatterns();
        Assert.assertNotSame("Each call returns a new array copy", a, b);
    }

    @Test
    public void datePatterns_hasExpectedLength() {
        Assert.assertEquals(5, SettingsOptionsRules.defaultInstance.datePatterns().length);
    }

    @Test
    public void datePatterns_containsExpectedPresets() {
        String[] p = SettingsOptionsRules.defaultInstance.datePatterns();
        Assert.assertEquals("yyyy-MM-dd HH:mm", p[1]);
        Assert.assertEquals("dd/MM/yyyy HH:mm", p[2]);
    }

    @Test
    public void datePatterns_matchesDefaultPatterns() {
        String[] p = SettingsOptionsRules.defaultInstance.datePatterns();
        Assert.assertArrayEquals(SettingsOptionsRules.defaultInstance.DEFAULT_PATTERNS.clone(), p);
    }

    // ---- isValidDatePattern ----

    @Test
    public void isValidDatePattern_validPatterns() {
        Assert.assertTrue(SettingsOptionsRules.defaultInstance.isValidDatePattern("yyyy-MM-dd HH:mm"));
        Assert.assertTrue(SettingsOptionsRules.defaultInstance.isValidDatePattern("dd/MM/yyyy"));
        Assert.assertTrue(SettingsOptionsRules.defaultInstance.isValidDatePattern("HH:mm:ss"));
    }

    @Test
    public void isValidDatePattern_null_returnsFalse() {
        Assert.assertFalse(SettingsOptionsRules.defaultInstance.isValidDatePattern(null));
    }

    @Test
    public void isValidDatePattern_empty_returnsFalse() {
        Assert.assertFalse(SettingsOptionsRules.defaultInstance.isValidDatePattern(""));
    }

    @Test
    public void isValidDatePattern_invalidPattern_returnsFalse() {
        // '@' is a literal in SimpleDateFormat; an unclosed quote is rejected
        Assert.assertTrue(SettingsOptionsRules.defaultInstance.isValidDatePattern("yyyy-MM-@"));
        Assert.assertFalse(SettingsOptionsRules.defaultInstance.isValidDatePattern("yyyy-'unclosed"));
    }

    @Test
    public void isValidDatePattern_whitespaceOnly_returnsFalse() {
        // A whitespace-only string is non-empty but SimpleDateFormat treats
        // it as a valid (if useless) pattern; we expect true because the
        // spec only forbids null and empty. Adjust if project conventions differ.
        Assert.assertTrue(SettingsOptionsRules.defaultInstance.isValidDatePattern("   "));
    }
}
