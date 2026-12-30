package io.github.abdurazaaqmohammed.feature.lan;

import io.github.abdurazaaqmohammed.domain.network.lan.LanTransferPermission;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LanTransferPermissionTest {
    @Test public void runtimePermissionStartsAtDeviceAndTarget37() {
        assertFalse(LanTransferPermission.isRequired(23, 37));
        assertFalse(LanTransferPermission.isRequired(36, 37));
        assertFalse(LanTransferPermission.isRequired(37, 36));
        assertTrue(LanTransferPermission.isRequired(37, 37));
        assertTrue(LanTransferPermission.isRequired(38, 37));
        assertTrue(LanTransferPermission.isRequired(37, 38));
    }

    @Test public void target37GrantAndDenialUseTheSamePolicyAsTheScreen() {
        assertFalse(LanTransferPermission.hasAccess(37, 37, false));
        assertTrue(LanTransferPermission.hasAccess(37, 37, true));
        assertFalse(LanTransferPermission.hasAccess(38, 37, false));
        assertTrue(LanTransferPermission.hasAccess(38, 37, true));
        assertTrue(LanTransferPermission.hasAccess(36, 37, false));
        assertTrue(LanTransferPermission.hasAccess(37, 36, false));
    }
}
