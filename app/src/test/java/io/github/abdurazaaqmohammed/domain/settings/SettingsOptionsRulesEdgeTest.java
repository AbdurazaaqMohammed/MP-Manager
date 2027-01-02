package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.settings.SettingsOptionsRules;

/**
 * Edge-case tests for SettingsOptionsRules.defaultInstance.*/
public class SettingsOptionsRulesEdgeTest {







    @Test
    public void indexOfValueNullArrayReturnsFallback() {
        assertEquals(-1, SettingsOptionsRules.defaultInstance.indexOfValue((String[]) null, "a", -1));
    }

    @Test
    public void indexOfValueEmptyArrayReturnsFallback() {
        assertEquals(-1, SettingsOptionsRules.defaultInstance.indexOfValue(new String[0], "a", -1));
    }

    @Test
    public void indexOfValueNullValueReturnsFallback() {
        assertEquals(7, SettingsOptionsRules.defaultInstance.indexOfValue(new String[] {"a", "b"}, null, 7));
    }

    @Test
    public void indexOfValueNotFoundReturnsFallback() {
        assertEquals(3, SettingsOptionsRules.defaultInstance.indexOfValue(new String[] {"a", "b"}, "c", 3));
    }

    @Test
    public void indexOfValueFoundReturnsIndex() {
        assertEquals(1, SettingsOptionsRules.defaultInstance.indexOfValue(new String[] {"a", "b"}, "b", -1));
    }






    @Test
    public void datePatternsReturnsFiveEntries() {
        assertEquals(5, SettingsOptionsRules.defaultInstance.datePatterns().length);
    }

    @Test
    public void datePatternsReturnsIndependentClone() {
        String[] first = SettingsOptionsRules.defaultInstance.datePatterns();
        first[0] = "changed";
        assertEquals("yy-MM-dd HH:mm", SettingsOptionsRules.defaultInstance.datePatterns()[0]);
    }
}
