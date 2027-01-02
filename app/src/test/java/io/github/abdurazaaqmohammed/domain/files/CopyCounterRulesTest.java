package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.files.CopyCounterRules;

public class CopyCounterRulesTest {

    private final CopyCounterRules rules = CopyCounterRules.defaultInstance;

    @Test
    public void counterReturnsFirstMatchedValue() {
        assertEquals(100L, rules.counter("copied=100 skipped=2", "copied="));
        assertEquals(2L, rules.counter("copied=100 skipped=2", "skipped="));
        // first match wins
        assertEquals(5L, rules.counter("a copied=5 copied=9", "copied="));
        assertEquals(7L, rules.counter("copied=7", "copied="));
        assertEquals(3L, rules.counter("x=3", "x="));
        assertEquals(0L, rules.counter("copied=0", "copied="));
    }

    @Test
    public void counterReturnsMinusOneWhenNoMatchOrParseFails() {
        assertEquals(-1L, rules.counter("no match here", "x="));
        // first match fails to parse, so it returns -1 and does not look at skipped
        assertEquals(-1L, rules.counter("copied=abc skipped=7", "copied="));
        // "copied=12" does not start with "c="
        assertEquals(-1L, rules.counter("copied=12", "c="));
        // "copied=5" starts with "c", substring(1) is "opied=5", parse fails
        assertEquals(-1L, rules.counter("copied=5", "c"));
    }
}
