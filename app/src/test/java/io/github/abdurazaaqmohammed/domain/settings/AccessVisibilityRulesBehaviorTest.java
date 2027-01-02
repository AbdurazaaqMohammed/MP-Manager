package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.settings.AccessVisibilityRules;

/**
 * Behavior-focused tests for AccessVisibilityRules.
 * Each test names one decision scenario and covers the full truth-table
 * boundary for the involved booleans. Logic authors read these without
 * inspecting the implementation source.
 */
public class AccessVisibilityRulesBehaviorTest {

    private final AccessVisibilityRules rules = AccessVisibilityRules.defaultInstance;

    // ----------------------------------------------------------------
    // 1. Shizuku readiness — three-boolean AND truth table
    // ----------------------------------------------------------------


    // ----------------------------------------------------------------
    // 2. Shizuku grant button — inverted-permission edge
    // ----------------------------------------------------------------


    // ----------------------------------------------------------------
    // 3. Install group visibility — root OR Shizuku readiness disjunction
    // ----------------------------------------------------------------


    // ----------------------------------------------------------------
    // 4. Channel toggle enablement — OR with latching
    // ----------------------------------------------------------------

    /**
     * A channel toggle is enabled when the channel is available OR
     * already on. This "already on" latching keeps the toggle live
     * even if availability drops after the channel started.
     */
    @Test
    public void channelToggleEnabledByAvailabilityOrOnState() {
        // Available, not on: enabled (initial use).
        assertTrue(rules.isChannelToggleEnabled(true, false));

        // Not available, but on: enabled (latched on).
        assertTrue(rules.isChannelToggleEnabled(false, true));

        // Both available and on: enabled.
        assertTrue(rules.isChannelToggleEnabled(true, true));

        // Neither available nor on: disabled.
        assertFalse(rules.isChannelToggleEnabled(false, false));
    }

    // ----------------------------------------------------------------
    // 5. Custom installer mode — field visibility maps to index
    // ----------------------------------------------------------------

    /**
     * The custom package field appears only in "custom" mode, and
     * that same mode maps to index 4. Other modes hide the field and
     * map to their own indices. Null mode is treated as unknown.
     */
    @Test
    public void customModeShowsFieldAndMapsToIndexFour() {
        // "custom" shows field and maps to 4.
        assertTrue(rules.isCustomPackageFieldVisible("custom"));
        assertEquals(4, rules.installerSourceIndex("custom"));

        // "play" hides field and maps to 2.
        assertFalse(rules.isCustomPackageFieldVisible("play"));
        assertEquals(2, rules.installerSourceIndex("play"));

        // "shell" hides field and maps to 3.
        assertFalse(rules.isCustomPackageFieldVisible("shell"));
        assertEquals(3, rules.installerSourceIndex("shell"));

        // "initiator" hides field and maps to 1.
        assertFalse(rules.isCustomPackageFieldVisible("initiator"));
        assertEquals(1, rules.installerSourceIndex("initiator"));

        // Null and unknown strings: field hidden, index 0.
        assertFalse(rules.isCustomPackageFieldVisible(null));
        assertEquals(0, rules.installerSourceIndex("unknown"));
        assertEquals(0, rules.installerSourceIndex(""));
    }
}
