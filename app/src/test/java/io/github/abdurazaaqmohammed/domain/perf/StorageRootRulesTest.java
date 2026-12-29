package io.github.abdurazaaqmohammed.domain.perf;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link StorageRootRules}.
 */
public class StorageRootRulesTest {

    private final StorageRootRules rules = StorageRootRules.defaultInstance;

    /**
     * Verify that known user storage roots return true.
     */
    @Test
    public void isUserStorage_returnsTrueForKnownRoots() {
        assertTrue(rules.isUserStorage("/sdcard"));
        assertTrue(rules.isUserStorage("/sdcard/a"));
        assertTrue(rules.isUserStorage("/storage"));
        assertTrue(rules.isUserStorage("/storage/emulated"));
        assertTrue(rules.isUserStorage("/mnt/sdcard"));
        assertTrue(rules.isUserStorage("/mnt/sdcard/x"));
    }

    /**
     * Verify that non-root and unrelated paths return false.
     */
    @Test
    public void isUserStorage_returnsFalseForNonRoots() {
        assertFalse(rules.isUserStorage("/mnt"));
        assertFalse(rules.isUserStorage("/sdcardx"));
        assertFalse(rules.isUserStorage("/storage2"));
        assertFalse(rules.isUserStorage("/data"));
    }
}
