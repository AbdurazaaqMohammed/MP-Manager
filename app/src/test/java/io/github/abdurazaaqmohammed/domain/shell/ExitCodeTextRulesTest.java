package io.github.abdurazaaqmohammed.domain.shell;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.shell.ExitCodeTextRules;

/**
 * Unit tests for ExitCodeTextRules.
 */
public class ExitCodeTextRulesTest {

    private final ExitCodeTextRules rules = ExitCodeTextRules.defaultInstance;

    @Test
    public void parseExitCode_parsesValidText_returnsSentinelOnBadText() {
        assertEquals(42, rules.parseExitCode(" 42 "));
        assertEquals(-1, rules.parseExitCode("abc"));
        assertEquals(-5, rules.parseExitCode("-5"));
        // null.trim() throws NullPointerException. The catch block absorbs it.
        assertEquals(-1, rules.parseExitCode(null));
        assertEquals(-1, rules.parseExitCode(""));
    }

    @Test
    public void clampOffset_clampsToRange_returnsZeroOnBadText() {
        assertEquals(100, rules.clampOffset("100"));
        assertEquals(9999, rules.clampOffset("99999"));
        assertEquals(-9999, rules.clampOffset("-99999"));
        assertEquals(-5, rules.clampOffset("-5"));
        assertEquals(0, rules.clampOffset("xyz"));
        // null.trim() throws NullPointerException. The catch block absorbs it.
        assertEquals(0, rules.clampOffset(null));
    }
}
