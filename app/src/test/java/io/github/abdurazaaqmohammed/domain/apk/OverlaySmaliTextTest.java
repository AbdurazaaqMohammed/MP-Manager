package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.OverlayProtect;
import io.github.abdu.domain.apk.OverlaySmaliText;

/** Bake test SE.md card 1 test case 7. Mirrors OverlaySmaliAuditTest.java:587-591. */
public class OverlaySmaliTextTest {
    @Test
    public void decode_method_named() {
        OverlayProtect.ProtectSpec ps = OverlayProtect.ProtectSpec.createStandalone();
        String decSmali = OverlaySmaliText.decodeHelperMethodSmali(ps);
        assertTrue(decSmali, decSmali.contains(ps.decodeMethod));
        assertTrue(decSmali, decSmali.contains("Landroid/util/Base64;->decode(Ljava/lang/String;I)[B"));
    }
}
