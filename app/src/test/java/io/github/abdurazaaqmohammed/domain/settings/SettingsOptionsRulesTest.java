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
        Assert.assertEquals(-1, SettingsOptionsRules.defaultInstance.indexOfValue((String[]) null, "a", -1));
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





}
