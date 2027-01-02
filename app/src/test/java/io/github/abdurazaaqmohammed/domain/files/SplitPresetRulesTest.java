package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.files.SplitPreset;
import io.github.abdu.domain.files.SplitPresetRules;

public class SplitPresetRulesTest {

    @Test
    public void findDefaultPreset_smallBoundaries() {
        SplitPresetRules rules = SplitPresetRules.defaultInstance;
        assertEquals(SplitPreset.DISCORD, rules.findDefaultPreset(0L));
        assertEquals(SplitPreset.DISCORD, rules.findDefaultPreset(50L * 1024 * 1024));
        assertEquals(SplitPreset.EMAIL, rules.findDefaultPreset(50L * 1024 * 1024 + 1));
        assertEquals(SplitPreset.EMAIL, rules.findDefaultPreset(200L * 1024 * 1024));
        assertEquals(SplitPreset.MB_50, rules.findDefaultPreset(200L * 1024 * 1024 + 1));
    }

    @Test
    public void findDefaultPreset_largeBoundaries() {
        SplitPresetRules rules = SplitPresetRules.defaultInstance;
        assertEquals(SplitPreset.MB_50, rules.findDefaultPreset(201L * 1024 * 1024));
        assertEquals(SplitPreset.MB_50, rules.findDefaultPreset(500L * 1024 * 1024));
        assertEquals(SplitPreset.MB_100, rules.findDefaultPreset(500L * 1024 * 1024 + 1));
        assertEquals(SplitPreset.MB_100, rules.findDefaultPreset(2000L * 1024 * 1024));
        assertEquals(SplitPreset.MB_250, rules.findDefaultPreset(2001L * 1024 * 1024));
    }

    @Test
    public void presetMetadataLabelsAndIndexOfMatch() {
        SplitPreset[] values = SplitPreset.values();
        String[] labels = SplitPreset.labels();
        long[] expectedBytes = {
                10L * 1024 * 1024, 25L * 1024 * 1024, 50L * 1024 * 1024,
                100L * 1024 * 1024, 250L * 1024 * 1024, 500L * 1024 * 1024,
                1024L * 1024 * 1024, 2048L * 1024 * 1024, -1L
        };
        assertEquals(expectedBytes.length, values.length);
        assertEquals(values.length, labels.length);
        for (int i = 0; i < values.length; i++) {
            assertEquals(expectedBytes[i], values[i].byteSize());
            assertEquals(labels[i], values[i].label());
            assertEquals(values[i] == SplitPreset.CUSTOM, values[i].isCustom());
            assertEquals(i, SplitPreset.indexOf(values[i]));
        }
        assertFalse(SplitPreset.GB_2.isCustom());
        assertTrue(SplitPreset.CUSTOM.isCustom());
        assertEquals(0, SplitPreset.indexOf(null));
    }
}
