package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.OverlayListenerSmali;
import io.github.abdu.domain.apk.OverlayOptions;

/** Bake test SE.md card 2 test case 6. Mirrors OverlaySmaliAuditTest.java:361. */
public class OverlayListenerSmaliTest {
    private static final String URL = "Lcom/example/TestActivity$mpUrl;";

    @Test
    public void url_class() {
        String smali = OverlayListenerSmali.urlListenerSmali(URL);
        assertTrue(smali, smali.contains(".implements Landroid/content/DialogInterface$OnClickListener;"));
        assertTrue(smali, smali.contains("Uri;->parse"));
    }

    /** SE.md card 2 test case 5. Mirrors OverlaySmaliAuditTest.java:271,278. */
    @Test
    public void urlview_class() {
        String smali = OverlayListenerSmali.urlViewListenerSmali("Lcom/example/TestActivity$mpUrlView;");
        assertTrue(smali, smali.contains(".implements Landroid/view/View$OnClickListener;"));
        assertTrue(smali, smali.contains(".source \"mpUrlView.java\""));
        assertTrue(smali, smali.contains(".method public onClick(Landroid/view/View;)V"));
        assertTrue(smali, smali.contains("startActivity"));
    }

    /** SE.md card 2 test case 7. Mirrors OverlaySmaliAuditTest.java:362. */
    @Test
    public void noshow_class() {
        String smali = OverlayListenerSmali.noshowListenerSmali("Lcom/example/TestActivity$mpNoShow;");
        assertTrue(smali, smali.contains(OverlayOptions.DONTSHOW_KEY));
        assertTrue(smali, smali.contains("putBoolean"));
        assertTrue(smali, smali.contains("dismiss()V"));
    }

    /** SE.md card 2 test case 8. Mirrors OverlaySmaliAuditTest.java:363. */
    @Test
    public void dismiss_class() {
        String smali = OverlayListenerSmali.dismissSmali("Lcom/example/TestActivity$mpDismiss;");
        assertTrue(smali, smali.contains(".field public static dlg:Landroid/content/DialogInterface;"));
        assertTrue(smali, smali.contains("sget-object"));
        assertTrue(smali, smali.contains("invoke-interface {v0}, Landroid/content/DialogInterface;->dismiss()V"));
    }
}
