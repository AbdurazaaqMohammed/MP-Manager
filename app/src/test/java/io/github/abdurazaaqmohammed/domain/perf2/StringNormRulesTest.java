package io.github.abdurazaaqmohammed.domain.perf2;

import org.junit.Test;
import static org.junit.Assert.*;

public class StringNormRulesTest {

    private final StringNormRules rules = StringNormRules.defaultInstance;

    @Test
    public void normalizeTrimmedLowercaseText() {
        assertEquals("abc", rules.normalize("  AbC "));
        assertEquals("utf-8", rules.normalize("UTF-8"));
        assertEquals("a b", rules.normalize("a b"));
    }

    @Test
    public void normalizeNullEmptyAndWhitespace() {
        assertNull(rules.normalize(null));
        assertNull(rules.normalize(""));
        assertNull(rules.normalize("   "));
        assertEquals("x", rules.normalize("\tX\n"));
    }
}
