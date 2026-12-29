package io.github.abdurazaaqmohammed.domain.perf2;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SizeUnitRulesTest {

    private final SizeUnitRules rules = SizeUnitRules.defaultInstance;

    @Test
    public void bestSizeUnitIndex_nonExactValues() {
        assertEquals(1, rules.bestSizeUnitIndex(0L));
        assertEquals(0, rules.bestSizeUnitIndex(100L));
    }

    @Test
    public void bestSizeUnitIndex_exactBoundaries() {
        assertEquals(1, rules.bestSizeUnitIndex(1024L));
        assertEquals(2, rules.bestSizeUnitIndex(1024L * 1024L));
        assertEquals(3, rules.bestSizeUnitIndex(1024L * 1024L * 1024L));
    }

    @Test
    public void parseUnitSize_validAndInvalidInput() {
        assertEquals(1536L, rules.parseUnitSize("1.5", 1024L));
        assertEquals(2000L, rules.parseUnitSize("2", 1000L));
        assertEquals(-1L, rules.parseUnitSize("-1", 1000L));
        assertEquals(-1L, rules.parseUnitSize("abc", 1000L));
        assertEquals(-1L, rules.parseUnitSize("NaN", 1000L));
    }
}
