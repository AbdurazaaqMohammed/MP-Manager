package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.OverlayProtect;

/** Bake test SE.md card 1 test case 8. Mirrors OverlaySmaliAuditTest.java:477. */
public class OverlayProtectTest {
    @Test
    public void protectspec_identifier_shapes() {
        OverlayProtect.ProtectSpec ps = OverlayProtect.ProtectSpec.createStandalone();
        assertTrue(ps.dontShowKey, ps.dontShowKey.startsWith("k_"));
        assertTrue(ps.showOnceKey, ps.showOnceKey.startsWith("s_"));
        assertTrue(ps.helperClassDesc, ps.helperClassDesc.matches("L[^/]+/[^;]+;"));
        assertTrue("xor=" + ps.wrapperXorKey,
                ps.wrapperXorKey >= 0x11 && ps.wrapperXorKey <= 0x7d);
    }
}