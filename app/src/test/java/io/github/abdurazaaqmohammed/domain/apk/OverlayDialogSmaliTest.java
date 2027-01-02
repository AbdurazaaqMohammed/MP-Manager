package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import io.github.abdu.domain.apk.OverlayDialogSmali;
import io.github.abdu.domain.apk.OverlayOptions;
import io.github.abdu.domain.apk.OverlayProtect;

/** Bake tests SE.md card 1 test cases 2,3,4. Mirrors OverlaySmaliAuditTest.java:62-64,499-502,528,587-623. */
public class OverlayDialogSmaliTest {
    private static final String CLS = "Lcom/example/TestActivity;";
    private static final String URL = "Lcom/example/TestActivity$mpUrl;";
    private static final String NOSHOW = "Lcom/example/TestActivity$mpNoShow;";
    private static final String BLINK = "Lcom/example/TestActivity$mpBlink;";
    private static final String DISMISS = "Lcom/example/TestActivity$mpDismiss;";

    @Test
    public void dialog_plain_9arg() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.title = "Hi";
        o.message = "Body";
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, URL, null, NOSHOW, BLINK, DISMISS, new HashMap<>(), null);
        assertTrue(smali, smali.contains(".method private showMPManagerDialog()V"));
        assertTrue(smali, smali.contains("Landroid/app/AlertDialog$Builder;-><init>"));
        assertFalse(smali, smali.contains(".catch"));
    }

    @Test
    public void dialog_showOnce() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.showOnce = true;
        o.draggable = true;
        o.videoPath = "/tmp/sample.mp4";
        o.bgEnabled = true;
        o.bgColor1 = 0xFF101010;
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, null, null, null, null, new HashMap<>(), null);
        assertTrue(smali, smali.contains(OverlayOptions.SHOWONCE_KEY));
        assertTrue(smali, smali.contains("SharedPreferences$Editor;->putBoolean"));
    }

    @Test
    public void dialog_protected_noPlaintextKeys() {
        OverlayProtect.ProtectSpec ps = OverlayProtect.ProtectSpec.createStandalone();
        OverlayOptions.DialogOptions d = new OverlayOptions.DialogOptions();
        d.title = "HiddenTitle";
        d.message = "HiddenBody";
        d.positive = "VisitNow";
        d.positiveUrl = "https://hidden.example/go";
        d.dontShowAgain = true;
        d.showOnce = true;
        d.protectCode = true;
        d.countdown = true;
        d.countdownSeconds = 4;
        String dlgSmali = OverlayDialogSmali.dialogHelperSmali(
                ps.helperClassDesc, d, ps.nextType(), null, ps.nextType(),
                null, null, new HashMap<>(), null, null, null, ps.nextType(), ps, ps.entryMethod);
        assertFalse(dlgSmali, dlgSmali.contains(OverlayOptions.DONTSHOW_KEY));
        assertFalse(dlgSmali, dlgSmali.contains(OverlayOptions.SHOWONCE_KEY));
        assertFalse(dlgSmali, dlgSmali.contains(OverlayOptions.TOAST_HELPER));
    }
}