package io.github.abdurazaaqmohammed.domain.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Behavioral tests for {@link BehaviorPageRules}.
 *
 * <p>Each test verifies a mapping pair's round-trip consistency and
 * documents the actual return value for illegal or unexpected input.
 * All cases route through {@code defaultInstance}.
 */
public class BehaviorPageRulesBehaviorTest {

    private static final BehaviorPageRules RULES = BehaviorPageRules.defaultInstance;

    // ---- menuSide mapping: "left"/"right" ↔ index 1/0 ----

    /**
     * Round-trip "left" → index → string succeeds.
     * Index 1 is returned for the left side, which couples the domain
     * value to a UI spinner position (position 1 = left).
     */
    @Test
    public void menuSideRoundTrip_leftPreservesValue() {
        String original = "left";
        int index = RULES.menuSideToIndex(original);
        String restored = RULES.menuSideFromIndex(index);
        assertEquals(original, restored);
    }

    /**
     * Illegal input returns the right-side default index 0.
     * Null, empty string, wrong case, and random strings all map to
     * index 0, which inverts to "right" via menuSideFromIndex.
     * The domain layer returns a UI spinner index (0 or 1).
     */
    @Test
    public void menuSideIllegalInputReturnsRightDefaultIndex() {
        assertEquals(0, RULES.menuSideToIndex(null));
        assertEquals(0, RULES.menuSideToIndex(""));
        assertEquals(0, RULES.menuSideToIndex("RIGHT"));
        assertEquals(0, RULES.menuSideToIndex("center"));
        // All illegal inputs collapse to index 0 which maps back to "right"
        assertEquals("right", RULES.menuSideFromIndex(0));
        assertEquals("right", RULES.menuSideFromIndex(-1));
        assertEquals("right", RULES.menuSideFromIndex(99));
    }

    // ---- installInfoMode mapping: "always"/"never"/"when_differs" ↔ index 1/2/0 ----

    /**
     * Round-trip "always" and "never" succeed.
     * These two modes have dedicated indices (1 and 2) that survive
     * the toIndex → fromIndex round-trip.
     */
    @Test
    public void installInfoModeRoundTrip_alwaysAndNeverSucceed() {
        assertEquals("always", RULES.installInfoModeFromIndex(RULES.installInfoModeToIndex("always")));
        assertEquals("never", RULES.installInfoModeFromIndex(RULES.installInfoModeToIndex("never")));
    }

    /**
     * "when_differs" collapses to index 0 — same as any unknown string.
     *
     * installInfoModeToIndex("when_differs") returns 0.
     * installInfoModeToIndex("bogus") also returns 0.
     * installInfoModeFromIndex(0) returns "when_differs".
     *
     * This means the domain API conflates valid and unknown input at
     * position 0. The Javadoc says "every other value is 0" which is
     * technically true but misleading because "when_differs" is a
     * valid value that also produces 0. The caller cannot distinguish
     * between a valid "when_differs" and an unknown mode after reading
     * the index.
     */
    @Test
    public void installInfoModeWhenDiffersCollapsesWithUnknown() {
        // Valid "when_differs" maps to index 0
        assertEquals(0, RULES.installInfoModeToIndex("when_differs"));
        // Unknown string also maps to index 0
        assertEquals(0, RULES.installInfoModeToIndex("bogus"));
        assertEquals(0, RULES.installInfoModeToIndex(null));
        // FromIndex(0) always returns "when_differs"
        assertEquals("when_differs", RULES.installInfoModeFromIndex(0));
        // The round-trip for "when_differs" works by coincidence
        assertEquals("when_differs", RULES.installInfoModeFromIndex(RULES.installInfoModeToIndex("when_differs")));
    }

    // ---- clamp and toggle: pure boundary checks ----

    /**
     * clampSearchHistoryLimit and toggleDefaultVisible handle boundaries
     * deterministically without any UI coupling.
     */
    @Test
    public void clampAndToggleBoundariesAreDeterministic() {
        // Clamp: below minimum → 1
        assertEquals(1, RULES.clampSearchHistoryLimit(0));
        assertEquals(1, RULES.clampSearchHistoryLimit(-100));
        // Clamp: at boundaries
        assertEquals(1, RULES.clampSearchHistoryLimit(1));
        assertEquals(1000, RULES.clampSearchHistoryLimit(1000));
        // Clamp: above maximum → 1000
        assertEquals(1000, RULES.clampSearchHistoryLimit(10000));
        assertEquals(1000, RULES.clampSearchHistoryLimit(Integer.MAX_VALUE));

        // Toggle: known key → visible
        assertTrue(RULES.toggleDefaultVisible("sidebar_show_bookmarks"));
        // Toggle: any other key or null → hidden
        assertFalse(RULES.toggleDefaultVisible(null));
        assertFalse(RULES.toggleDefaultVisible(""));
        assertFalse(RULES.toggleDefaultVisible("other_key"));
    }
}
