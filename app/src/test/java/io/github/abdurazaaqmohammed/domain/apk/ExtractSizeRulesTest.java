package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.ExtractSizeRules;

public class ExtractSizeRulesTest {
    private static final ExtractSizeRules R = ExtractSizeRules.defaultInstance;

    @Test
    public void percentProgressInt() {
        assertEquals(0, R.percentProgress(0, 100));
        assertEquals(50, R.percentProgress(50, 100));
        assertEquals(99, R.percentProgress(99, 100));
        assertEquals(33, R.percentProgress(1, 3));
    }

    @Test
    public void percentProgressLong() {
        assertEquals(-1L, R.percentProgress(-1L, 100L));
        assertEquals(75L, R.percentProgress(3L, 4L));
        assertEquals(50L, R.percentProgress(5000000000L, 10000000000L));
    }

    @Test
    public void clampMinValues() {
        assertEquals(1, R.clampMin(0));
        assertEquals(1, R.clampMin(-42));
        assertEquals(7, R.clampMin(7));
        assertEquals(1000000L, R.clampMin(1000000L));
        assertEquals(1L, R.clampMin(0L));
    }
}
