package io.github.abdurazaaqmohammed.domain.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.settings.BehaviorPageRules;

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
        int index = RULES.menuSideToIndex(BehaviorPageRules.MenuSide.fromStored(original));
        String restored = RULES.menuSideFromIndex(index).storedValue();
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
        assertEquals(0, RULES.menuSideToIndex(BehaviorPageRules.MenuSide.fromStored(null)));
        assertEquals(0, RULES.menuSideToIndex(BehaviorPageRules.MenuSide.fromStored("")));
        assertEquals(0, RULES.menuSideToIndex(BehaviorPageRules.MenuSide.fromStored("RIGHT")));
        assertEquals(0, RULES.menuSideToIndex(BehaviorPageRules.MenuSide.fromStored("center")));
        // All illegal inputs collapse to index 0 which maps back to "right"
        assertEquals("right", RULES.menuSideFromIndex(0).storedValue());
        assertEquals("right", RULES.menuSideFromIndex(-1).storedValue());
        assertEquals("right", RULES.menuSideFromIndex(99).storedValue());
    }

    // ---- installInfoMode mapping: "always"/"never"/"when_differs" ↔ index 1/2/0 ----

    /**
     * Round-trip "always" and "never" succeed.
     * These two modes have dedicated indices (1 and 2) that survive
     * the toIndex → fromIndex round-trip.
     */
    @Test
    public void installInfoModeRoundTrip_alwaysAndNeverSucceed() {
        assertEquals("always", RULES.installInfoModeFromIndex(RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored("always"))).storedValue());
        assertEquals("never", RULES.installInfoModeFromIndex(RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored("never"))).storedValue());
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
        assertEquals(0, RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored("when_differs")));
        // Unknown string also maps to index 0
        assertEquals(0, RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored("bogus")));
        assertEquals(0, RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored(null)));
        // FromIndex(0) always returns "when_differs"
        assertEquals("when_differs", RULES.installInfoModeFromIndex(0).storedValue());
        // The round-trip for "when_differs" works by coincidence
        assertEquals("when_differs", RULES.installInfoModeFromIndex(RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored("when_differs"))).storedValue());
    }

    // ---- clamp and toggle: pure boundary checks ----

}
