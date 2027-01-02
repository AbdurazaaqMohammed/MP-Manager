package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.files.RestrictedAnchorRules;

/**
 * Tests for RestrictedAnchorRules.
 */
public class RestrictedAnchorRulesTest {

    private final RestrictedAnchorRules rules = RestrictedAnchorRules.defaultInstance;

    /**
     * isExternalRestricted=true: /sdcard/0, /storage/emulated -> true; /data -> false.
     */
    @Test
    public void isExpectedRestrictedAnchor_externalRestricted() {
        assertTrue(rules.isExpectedRestrictedAnchor("/sdcard/0", true));
        assertTrue(rules.isExpectedRestrictedAnchor("/storage/emulated", true));
        // /storage/emulated starts with /storage/ but NOT /storage/ (trailing slash)
        // Let's check: "/storage/emulated".startsWith("/storage/") -> false (no trailing slash)
        // Actually "/storage/emulated" starts with "/storage/" -> "/storage/" has 9 chars
        // "/storage/emulated"[0..8] = "/storage/" -> yes, it does start with "/storage/"
        assertTrue(rules.isExpectedRestrictedAnchor("/storage/emulated/0", true));
        assertFalse(rules.isExpectedRestrictedAnchor("/data", true));
        assertFalse(rules.isExpectedRestrictedAnchor("/data/data/com.example", true));
        assertTrue(rules.isExpectedRestrictedAnchor("/mnt/sdcard", true));
    }

    /**
     * isExternalRestricted=false: /data, /data/data/com.x, /data/user/0 -> true;
     * /sdcard/0, /storage -> false.
     */
    @Test
    public void isExpectedRestrictedAnchor_internalRestricted() {
        assertTrue(rules.isExpectedRestrictedAnchor("/data", false));
        assertTrue(rules.isExpectedRestrictedAnchor("/data/data/com.x", false));
        assertTrue(rules.isExpectedRestrictedAnchor("/data/user/0", false));
        assertTrue(rules.isExpectedRestrictedAnchor("/data/data", false));
        assertTrue(rules.isExpectedRestrictedAnchor("/data/user", false));
        assertFalse(rules.isExpectedRestrictedAnchor("/sdcard/0", false));
        assertFalse(rules.isExpectedRestrictedAnchor("/storage", false));
        assertFalse(rules.isExpectedRestrictedAnchor("/storage/emulated", false));
        assertFalse(rules.isExpectedRestrictedAnchor("/mnt", false));
    }
}
