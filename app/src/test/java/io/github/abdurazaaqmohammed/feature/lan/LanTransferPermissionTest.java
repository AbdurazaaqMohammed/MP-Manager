package io.github.abdurazaaqmohammed.feature.lan;

import org.junit.Test;

import static org.junit.Assert.*;

public class LanTransferPermissionTest {
    @Test public void runtimePermissionStartsAtDeviceAndTarget37() {
        assertFalse(LanTransferPermission.isRequired(23, 37));
        assertFalse(LanTransferPermission.isRequired(36, 37));
        assertFalse(LanTransferPermission.isRequired(37, 36));
        assertTrue(LanTransferPermission.isRequired(37, 37));
        assertTrue(LanTransferPermission.isRequired(38, 37));
        assertTrue(LanTransferPermission.isRequired(37, 38));
    }
}
