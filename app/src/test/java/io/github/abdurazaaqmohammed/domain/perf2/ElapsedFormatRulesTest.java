package io.github.abdurazaaqmohammed.domain.perf2;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ElapsedFormatRulesTest {

    private final ElapsedFormatRules rules = ElapsedFormatRules.defaultInstance;

    @Test
    public void formatElapsedMs_clampsAndPadsSubMinuteValues() {
        assertEquals("00:00", rules.formatElapsedMs(0L));
        assertEquals("00:00", rules.formatElapsedMs(999L));
        assertEquals("00:05", rules.formatElapsedMs(5000L));
        assertEquals("00:10", rules.formatElapsedMs(10000L));
    }

    @Test
    public void formatElapsedMs_handlesNegativeAndMinuteRangeValues() {
        assertEquals("00:00", rules.formatElapsedMs(-5000L));
        assertEquals("01:00", rules.formatElapsedMs(60000L));
        assertEquals("01:05", rules.formatElapsedMs(65000L));
        assertEquals("60:01", rules.formatElapsedMs(3601000L));
    }
}
