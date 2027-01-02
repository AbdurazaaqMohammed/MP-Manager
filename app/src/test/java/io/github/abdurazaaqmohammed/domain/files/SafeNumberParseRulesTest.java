package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.files.SafeNumberParseRules;

/**
 * Tests for SafeNumberParseRules.
 * A null string throws NumberFormatException, so the fallback wins.
 * A padded string is not trimmed, so the fallback wins.
 */
public class SafeNumberParseRulesTest {

    private final SafeNumberParseRules rules = SafeNumberParseRules.defaultInstance;

    @Test
    public void parseLongSafeReturnsFallbackForBadInput() {
        assertEquals(123L, rules.parseLongSafe("123", 0L));
        assertEquals(-5L, rules.parseLongSafe("abc", -5L));
        // " 10 " is not trimmed, so parse fails and the fallback wins.
        assertEquals(99L, rules.parseLongSafe(" 10 ", 99L));
        // Long.parseLong(null) throws NumberFormatException, not NullPointerException.
        assertEquals(7L, rules.parseLongSafe(null, 7L));
        assertEquals(Long.MAX_VALUE, rules.parseLongSafe("9223372036854775807", 0L));
    }

    @Test
    public void parseIntSafeReturnsFallbackForBadInput() {
        assertEquals(42, rules.parseIntSafe("42", 0));
        assertEquals(-9, rules.parseIntSafe("xyz", -9));
        // " 5 " is not trimmed, so parse fails and the fallback wins.
        assertEquals(11, rules.parseIntSafe(" 5 ", 11));
        // 2147483648 is above Integer.MAX_VALUE, so the fallback wins.
        assertEquals(1, rules.parseIntSafe("2147483648", 1));
        // Integer.parseInt(null) throws NumberFormatException, so the fallback wins.
        assertEquals(3, rules.parseIntSafe(null, 3));
    }
}
