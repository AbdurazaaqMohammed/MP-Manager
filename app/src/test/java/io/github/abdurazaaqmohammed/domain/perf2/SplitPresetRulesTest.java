package io.github.abdurazaaqmohammed.domain.perf2;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SplitPresetRulesTest {

    @Test
    public void findDefaultPreset_smallBoundaries() {
        SplitPresetRules rules = SplitPresetRules.defaultInstance;
        assertEquals(0, rules.findDefaultPreset(0L));
        assertEquals(0, rules.findDefaultPreset(50L * 1024 * 1024));
        assertEquals(1, rules.findDefaultPreset(50L * 1024 * 1024 + 1));
        assertEquals(1, rules.findDefaultPreset(200L * 1024 * 1024));
        assertEquals(2, rules.findDefaultPreset(200L * 1024 * 1024 + 1));
    }

    @Test
    public void findDefaultPreset_largeBoundaries() {
        SplitPresetRules rules = SplitPresetRules.defaultInstance;
        assertEquals(2, rules.findDefaultPreset(201L * 1024 * 1024));
        assertEquals(2, rules.findDefaultPreset(500L * 1024 * 1024));
        assertEquals(3, rules.findDefaultPreset(501L * 1024 * 1024));
        assertEquals(3, rules.findDefaultPreset(2000L * 1024 * 1024));
        assertEquals(4, rules.findDefaultPreset(2001L * 1024 * 1024));
    }
}
