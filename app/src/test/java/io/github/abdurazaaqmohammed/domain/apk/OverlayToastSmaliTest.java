package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.OverlayOptions;
import io.github.abdu.domain.apk.OverlayProtect;
import io.github.abdu.domain.apk.OverlayToastSmali;

/** Bake tests SE.md card 1 test cases 5,6. Mirrors OverlaySmaliAuditTest.java:354-360,594-600. */
public class OverlayToastSmaliTest {
    @Test
    public void toast_default() {
        OverlayOptions.ToastOptions t = new OverlayOptions.ToastOptions();
        t.message = "";
        String smali = OverlayToastSmali.toastHelperSmali(t);
        assertTrue(smali, smali.contains(".method private showMPManagerToast()V"));
        assertTrue(smali, smali.contains("Landroid/widget/Toast;->makeText"));
    }

    @Test
    public void toast_protected_methodName() {
        OverlayProtect.ProtectSpec ps = OverlayProtect.ProtectSpec.createStandalone();
        OverlayOptions.ToastOptions t = new OverlayOptions.ToastOptions();
        t.message = "HiddenToastNotice";
        t.protectCode = true;
        String smali = OverlayToastSmali.toastHelperSmali(t, ps, ps.toastMethod);
        assertTrue(smali, smali.contains(".method public static " + ps.toastMethod));
        assertFalse(smali, smali.contains(OverlayOptions.TOAST_HELPER));
    }
}
