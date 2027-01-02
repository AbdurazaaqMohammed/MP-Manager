package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdu.domain.apk.OverlayProtect.ProtectSpec;
import io.github.abdu.domain.apk.OverlayOptions;
import io.github.abdu.domain.apk.OverlayProtect;
import io.github.abdu.domain.apk.OverlayWrapperSmali;
import io.github.abdu.ui.main.MainActivity;

/** Bake tests SE.md card 2 test cases 12-13. */
public class OverlayWrapperSmaliTest {

    /** SE.md card 2 test case 12. Mirrors OverlaySmaliAuditTest.java:627. */
    @Test
    public void wrapper_protected_reflect() {
        ProtectSpec ps = ProtectSpec.createStandalone();
        String smali = OverlayWrapperSmali.wrapperSmali(
                "Lcom/example/app/MainActivity;", "protected", true, true, ps);
        assertTrue(smali, smali.contains("Ljava/lang/Class;->forName"));
        assertTrue(smali, smali.contains("getDeclaredMethod"));
        assertTrue(smali, smali.contains(ps.origRename + "(Landroid/os/Bundle;)V"));
        assertTrue(smali, smali.contains("onCreate(Landroid/os/Bundle;)V"));
    }

    /** SE.md card 2 test case 13. Mirrors OverlaySmaliAuditTest.java:650-686 expectations. */
    @Test
    public void resume_wrapper_unprotected() {
        String smali = OverlayWrapperSmali.resumeWrapperSmali("Lcls;", "protected", false,
                "Landroidx/appcompat/app/AppCompatActivity;", true, true, null);
        assertTrue(smali, smali.contains("invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V"));
        assertTrue(smali, smali.contains("mpResumeOnce"));
        assertTrue(smali, smali.contains(OverlayOptions.TOAST_HELPER));
        assertTrue(smali, smali.contains(OverlayOptions.DIALOG_HELPER));
    }
}