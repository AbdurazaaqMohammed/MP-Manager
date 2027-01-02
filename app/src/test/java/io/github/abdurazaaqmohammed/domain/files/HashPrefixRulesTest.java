package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.files.HashPrefixRules;

public class HashPrefixRulesTest {

    private final HashPrefixRules r = HashPrefixRules.defaultInstance;

    // Deterministic output, fixed length, lowercase hex, distinct inputs differ.
    @Test
    public void hashPathIsDeterministicEightCharHex() {
        String h = r.hashPath("abc");
        assertEquals(8, h.length());
        assertEquals(h, r.hashPath("abc"));
        assertFalse(h.equals(r.hashPath("abd")));
    }

    // Empty and long paths keep the same shape; distinct paths give different hashes.
    @Test
    public void hashPathHandlesEmptyAndLongPaths() {
        String h2 = r.hashPath("");
        assertEquals(8, h2.length());
        assertTrue(h2.matches("[0-9a-f]{8}"));
        assertFalse(r.hashPath("a").equals(r.hashPath("b")));
        assertEquals(8, r.hashPath("very/long/path/file.txt").length());
    }
}
