package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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

    /**
     * Shizuku is ready only when channel is on, process is running,
     * and permission is granted. Any single missing bit blocks readiness.
     */
    @Test
    public void shizukuReadyRequiresAllThreeBits() {
        // All three present: ready.
        assertTrue(rules.isShizukuReady(true, true, true));

        // Channel-off blocks readiness even if running + permission.
        assertFalse(rules.isShizukuReady(false, true, true));

        // Process not running blocks readiness even if channel + permission.
        assertFalse(rules.isShizukuReady(true, false, true));

        // Permission missing blocks readiness even if channel + running.
        assertFalse(rules.isShizukuReady(true, true, false));

        // All three absent: not ready.
        assertFalse(rules.isShizukuReady(false, false, false));

        // Mixed absences: still not ready.
        assertFalse(rules.isShizukuReady(false, true, false));
        assertFalse(rules.isShizukuReady(true, false, false));
        assertFalse(rules.isShizukuReady(false, false, true));
    }

    // ----------------------------------------------------------------
    // 2. Shizuku grant button — inverted-permission edge
    // ----------------------------------------------------------------

    /**
     * The Shizuku grant button appears exactly when channel is on,
     * process is running, and permission is NOT yet granted.
     * The negated permission bit is the boundary condition.
     */
    @Test
    public void shizukuGrantVisibleOnInvertedPermissionBoundary() {
        // Button visible: channel on, running, permission denied.
        assertTrue(rules.isShizukuGrantVisible(true, true, false));

        // Permission now granted: button disappears.
        assertFalse(rules.isShizukuGrantVisible(true, true, true));

        // Channel off: button gone regardless of permission state.
        assertFalse(rules.isShizukuGrantVisible(false, true, false));
        assertFalse(rules.isShizukuGrantVisible(false, true, true));

        // Process not running: button gone regardless of permission state.
        assertFalse(rules.isShizukuGrantVisible(true, false, false));
        assertFalse(rules.isShizukuGrantVisible(true, false, true));
    }

    // ----------------------------------------------------------------
    // 3. Install group visibility — root OR Shizuku readiness disjunction
    // ----------------------------------------------------------------

    /**
     * Install group is visible when either root is ready (root on AND
     * root available) OR Shizuku is ready (channel on AND running AND
     * permission granted). Both paths lead to the same result.
     */
    @Test
    public void installGroupVisibleThroughEitherRootOrShizukuPath() {
        // Root-ready path: root on + available.
        assertTrue(rules.isInstallGroupVisible(
                rules.isRootReady(true, true), false));

        // Shizuku-ready path: channel on + running + permission.
        assertTrue(rules.isInstallGroupVisible(
                false, rules.isShizukuReady(true, true, true)));

        // Both paths active.
        assertTrue(rules.isInstallGroupVisible(
                rules.isRootReady(true, true),
                rules.isShizukuReady(true, true, true)));

        // Root fails (not available), Shizuku fails (channel off).
        assertFalse(rules.isInstallGroupVisible(
                rules.isRootReady(true, false),
                rules.isShizukuReady(false, true, true)));

        // Both paths fully inactive.
        assertFalse(rules.isInstallGroupVisible(
                rules.isRootReady(false, false),
                rules.isShizukuReady(false, false, false)));
    }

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
