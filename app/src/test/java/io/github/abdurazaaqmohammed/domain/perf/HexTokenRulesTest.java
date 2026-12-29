package io.github.abdurazaaqmohammed.domain.perf;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HexTokenRulesTest {

    private final HexTokenRules rules = HexTokenRules.defaultInstance;

    @Test
    public void acceptsHexAndDigitTokens() {
        assertTrue(rules.isHexOrDigits("0x1f"));
        // Uppercase X becomes x after toLowerCase, so this passes.
        assertTrue(rules.isHexOrDigits("0XFF"));
        assertTrue(rules.isHexOrDigits("abcdef"));
        assertTrue(rules.isHexOrDigits("0123"));
        // A single x also passes.
        assertTrue(rules.isHexOrDigits("x"));
        assertTrue(rules.isHexOrDigits("0"));
        assertTrue(rules.isHexOrDigits("dead"));
    }

    @Test
    public void rejectsOtherTokens() {
        // The empty string returns false.
        assertFalse(rules.isHexOrDigits(""));
        // g is not a digit, x, or a-f.
        assertFalse(rules.isHexOrDigits("0xg"));
        assertFalse(rules.isHexOrDigits("12g"));
        // The minus sign is not allowed.
        assertFalse(rules.isHexOrDigits("-1"));
        assertFalse(rules.isHexOrDigits("1.5"));
        assertFalse(rules.isHexOrDigits("ffg"));
    }
}
