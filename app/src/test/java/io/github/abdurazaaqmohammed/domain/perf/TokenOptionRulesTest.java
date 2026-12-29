package io.github.abdurazaaqmohammed.domain.perf;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TokenOptionRulesTest {

    private static final TokenOptionRules R = TokenOptionRules.defaultInstance;

    @Test
    public void hasCommaTokenMatchesWholeTrimmedSegment() {
        // token must equal the whole segment, not a substring
        assertTrue(R.hasCommaToken("a, b ,c", "b"));
        assertFalse(R.hasCommaToken("a,b,c", "d"));
        assertFalse(R.hasCommaToken("ab", "a"));
        assertFalse(R.hasCommaToken("a,b", ""));
    }

    @Test(expected = NullPointerException.class)
    public void hasCommaTokenThrowsWhenOptsIsNull() {
        R.hasCommaToken(null, "a");
    }
}
