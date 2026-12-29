package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for AccessVisibilityRules. Each test checks one rule with four
 * input combinations. All calls use the default instance.
 */
public class AccessVisibilityRulesTest {

    @Test
    public void testChannelToggleEnabled() {
        assertTrue(AccessVisibilityRules.defaultInstance.isChannelToggleEnabled(true, false));
        assertTrue(AccessVisibilityRules.defaultInstance.isChannelToggleEnabled(false, true));
        assertTrue(AccessVisibilityRules.defaultInstance.isChannelToggleEnabled(true, true));
        assertFalse(AccessVisibilityRules.defaultInstance.isChannelToggleEnabled(false, false));
    }

    @Test
    public void testChannelGroupVisible() {
        assertTrue(AccessVisibilityRules.defaultInstance.isChannelGroupVisible(true));
        assertFalse(AccessVisibilityRules.defaultInstance.isChannelGroupVisible(false));
        assertTrue(AccessVisibilityRules.defaultInstance.isChannelGroupVisible(true));
        assertFalse(AccessVisibilityRules.defaultInstance.isChannelGroupVisible(false));
    }

    @Test
    public void testRootReady() {
        assertTrue(AccessVisibilityRules.defaultInstance.isRootReady(true, true));
        assertFalse(AccessVisibilityRules.defaultInstance.isRootReady(true, false));
        assertFalse(AccessVisibilityRules.defaultInstance.isRootReady(false, true));
        assertFalse(AccessVisibilityRules.defaultInstance.isRootReady(false, false));
    }

    @Test
    public void testShizukuReady() {
        assertTrue(AccessVisibilityRules.defaultInstance.isShizukuReady(true, true, true));
        assertFalse(AccessVisibilityRules.defaultInstance.isShizukuReady(false, true, true));
        assertFalse(AccessVisibilityRules.defaultInstance.isShizukuReady(true, false, true));
        assertFalse(AccessVisibilityRules.defaultInstance.isShizukuReady(true, true, false));
    }

    @Test
    public void testInstallGroupVisible() {
        assertTrue(AccessVisibilityRules.defaultInstance.isInstallGroupVisible(true, false));
        assertTrue(AccessVisibilityRules.defaultInstance.isInstallGroupVisible(false, true));
        assertTrue(AccessVisibilityRules.defaultInstance.isInstallGroupVisible(true, true));
        assertFalse(AccessVisibilityRules.defaultInstance.isInstallGroupVisible(false, false));
    }

    @Test
    public void testShizukuGrantVisible() {
        assertTrue(AccessVisibilityRules.defaultInstance.isShizukuGrantVisible(true, true, false));
        assertFalse(AccessVisibilityRules.defaultInstance.isShizukuGrantVisible(true, true, true));
        assertFalse(AccessVisibilityRules.defaultInstance.isShizukuGrantVisible(false, true, false));
        assertFalse(AccessVisibilityRules.defaultInstance.isShizukuGrantVisible(true, false, false));
    }

    @Test
    public void testDhizukuGrantVisible() {
        assertTrue(AccessVisibilityRules.defaultInstance.isDhizukuGrantVisible(true, false));
        assertFalse(AccessVisibilityRules.defaultInstance.isDhizukuGrantVisible(true, true));
        assertFalse(AccessVisibilityRules.defaultInstance.isDhizukuGrantVisible(false, false));
        assertFalse(AccessVisibilityRules.defaultInstance.isDhizukuGrantVisible(false, true));
    }

    @Test
    public void testCustomPackageFieldVisible() {
        assertTrue(AccessVisibilityRules.defaultInstance.isCustomPackageFieldVisible("custom"));
        assertFalse(AccessVisibilityRules.defaultInstance.isCustomPackageFieldVisible("play"));
        assertFalse(AccessVisibilityRules.defaultInstance.isCustomPackageFieldVisible("shell"));
        assertFalse(AccessVisibilityRules.defaultInstance.isCustomPackageFieldVisible(null));
    }

    @Test
    public void testInstallerSourceIndex() {
        assertEquals(2, AccessVisibilityRules.defaultInstance.installerSourceIndex("play"));
        assertEquals(3, AccessVisibilityRules.defaultInstance.installerSourceIndex("shell"));
        assertEquals(4, AccessVisibilityRules.defaultInstance.installerSourceIndex("custom"));
        assertEquals(1, AccessVisibilityRules.defaultInstance.installerSourceIndex("initiator"));
        assertEquals(0, AccessVisibilityRules.defaultInstance.installerSourceIndex("unknown"));
    }

    @Test
    public void testRootFileOpsDefaultOn() {
        assertTrue(AccessVisibilityRules.defaultInstance.isRootFileOpsDefaultOn(false));
        assertFalse(AccessVisibilityRules.defaultInstance.isRootFileOpsDefaultOn(true));
        assertTrue(AccessVisibilityRules.defaultInstance.isRootFileOpsDefaultOn(false));
        assertFalse(AccessVisibilityRules.defaultInstance.isRootFileOpsDefaultOn(true));
    }

    @Test
    public void testInstallGroupFollowsShizukuReadyCombination() {
        // Shizuku ready path: channel on, running, permission granted.
        assertTrue(AccessVisibilityRules.defaultInstance.isInstallGroupVisible(
                false, AccessVisibilityRules.defaultInstance.isShizukuReady(true, true, true)));
        // Grant button path: ready is false, so group needs root.
        assertFalse(AccessVisibilityRules.defaultInstance.isInstallGroupVisible(
                false, AccessVisibilityRules.defaultInstance.isShizukuReady(true, true, false)));
        // Root path alone.
        assertTrue(AccessVisibilityRules.defaultInstance.isInstallGroupVisible(
                AccessVisibilityRules.defaultInstance.isRootReady(true, true), false));
        // Neither path.
        assertFalse(AccessVisibilityRules.defaultInstance.isInstallGroupVisible(
                AccessVisibilityRules.defaultInstance.isRootReady(true, false),
                AccessVisibilityRules.defaultInstance.isShizukuReady(false, true, true)));
    }

    @Test
    public void testCustomModeConsistency() {
        // "custom" mode shows the field and maps to index 4.
        assertTrue(AccessVisibilityRules.defaultInstance.isCustomPackageFieldVisible("custom"));
        assertEquals(4, AccessVisibilityRules.defaultInstance.installerSourceIndex("custom"));
        // Other modes hide the field and map to their own index.
        assertFalse(AccessVisibilityRules.defaultInstance.isCustomPackageFieldVisible("play"));
        assertEquals(2, AccessVisibilityRules.defaultInstance.installerSourceIndex("play"));
    }
}
