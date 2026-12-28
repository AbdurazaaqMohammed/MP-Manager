package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Edge-case tests for SettingsOptionsRules.
 */
public class SettingsOptionsRulesEdgeTest {

    @Test
    public void valueAtIndexNullArrayReturnsFallback() {
        assertEquals("fallback", SettingsOptionsRules.valueAtIndex(null, 0, "fallback"));
    }

    @Test
    public void valueAtIndexEmptyArrayReturnsFallback() {
        assertEquals("fallback", SettingsOptionsRules.valueAtIndex(new String[0], 0, "fallback"));
    }

    @Test
    public void valueAtIndexNegativeIndexReturnsFallback() {
        assertEquals("fallback", SettingsOptionsRules.valueAtIndex(new String[] {"a", "b"}, -1, "fallback"));
    }

    @Test
    public void valueAtIndexMaxValueIndexReturnsFallback() {
        assertEquals("fallback", SettingsOptionsRules.valueAtIndex(new String[] {"a", "b"}, Integer.MAX_VALUE, "fallback"));
    }

    @Test
    public void valueAtIndexLengthIndexReturnsFallback() {
        assertEquals("fallback", SettingsOptionsRules.valueAtIndex(new String[] {"a", "b"}, 2, "fallback"));
    }

    @Test
    public void valueAtIndexValidIndexReturnsValue() {
        assertEquals("b", SettingsOptionsRules.valueAtIndex(new String[] {"a", "b"}, 1, "fallback"));
    }

    @Test
    public void indexOfValueNullArrayReturnsFallback() {
        assertEquals(-1, SettingsOptionsRules.indexOfValue(null, "a", -1));
    }

    @Test
    public void indexOfValueEmptyArrayReturnsFallback() {
        assertEquals(-1, SettingsOptionsRules.indexOfValue(new String[0], "a", -1));
    }

    @Test
    public void indexOfValueNullValueReturnsFallback() {
        assertEquals(7, SettingsOptionsRules.indexOfValue(new String[] {"a", "b"}, null, 7));
    }

    @Test
    public void indexOfValueNotFoundReturnsFallback() {
        assertEquals(3, SettingsOptionsRules.indexOfValue(new String[] {"a", "b"}, "c", 3));
    }

    @Test
    public void indexOfValueFoundReturnsIndex() {
        assertEquals(1, SettingsOptionsRules.indexOfValue(new String[] {"a", "b"}, "b", -1));
    }

    @Test
    public void isValidDatePatternNullReturnsFalse() {
        assertFalse(SettingsOptionsRules.isValidDatePattern(null));
    }

    @Test
    public void isValidDatePatternEmptyReturnsFalse() {
        assertFalse(SettingsOptionsRules.isValidDatePattern(""));
    }

    @Test
    public void isValidDatePatternValidReturnsTrue() {
        assertTrue(SettingsOptionsRules.isValidDatePattern("yyyy-MM-dd"));
    }

    @Test
    public void isValidDatePatternInvalidReturnsFalse() {
        assertFalse(SettingsOptionsRules.isValidDatePattern("illegal"));
    }

    @Test
    public void isValidDatePatternVeryLongStringReturnsFalse() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10000; i++) {
            sb.append('x');
        }
        assertFalse(SettingsOptionsRules.isValidDatePattern(sb.toString()));
    }

    @Test
    public void datePatternsReturnsFiveEntries() {
        assertEquals(5, SettingsOptionsRules.datePatterns().length);
    }

    @Test
    public void datePatternsReturnsIndependentClone() {
        String[] first = SettingsOptionsRules.datePatterns();
        first[0] = "changed";
        assertEquals("yy-MM-dd HH:mm", SettingsOptionsRules.datePatterns()[0]);
    }
}
