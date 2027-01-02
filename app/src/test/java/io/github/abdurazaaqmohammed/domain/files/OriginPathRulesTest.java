package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import io.github.abdu.domain.files.OriginPathRules;

public class OriginPathRulesTest {

    private final OriginPathRules rules = OriginPathRules.defaultInstance;

    @Test
    public void normalizeOriginPathRemovesLeadingSlashForSafAndTrailingSlashes() {
        // "/saf:abc/" becomes "saf:abc" after removing the leading slash and the trailing slash.
        assertEquals("saf:abc", rules.normalizeOriginPath("/saf:abc/"));
        // "/a/b/" keeps its leading slash and loses the trailing slash.
        assertEquals("/a/b", rules.normalizeOriginPath("/a/b/"));
        // "/" stays "/" because the loop requires length greater than 1.
        assertEquals("/", rules.normalizeOriginPath("/"));
    }

    @Test
    public void normalizeOriginPathHandlesEmptyInputAndRepeatedTrailingSlashes() {
        assertNull(rules.normalizeOriginPath(null));
        assertNull(rules.normalizeOriginPath(""));
        assertEquals("saf:x", rules.normalizeOriginPath("/saf:x///"));
        assertEquals("abc", rules.normalizeOriginPath("abc"));
        assertEquals("/a", rules.normalizeOriginPath("/a///"));
        assertEquals("saf:", rules.normalizeOriginPath("/saf:"));
    }
}
