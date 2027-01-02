package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;
import io.github.abdu.domain.apk.OverlayAdvancedSmali;
import io.github.abdu.domain.apk.OverlayOptions;

/** Bake tests SE.md card 2 test cases 9-11. */
public class OverlayAdvancedSmaliTest {

    /** SE.md card 2 test case 9. Mirrors OverlaySmaliAuditTest.java:145-203. */
    @Test
    public void advanced_widgets() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.advanced = true;
        o.base64 = false;
        o.widgets = new ArrayList<>();
        OverlayOptions.AdvWidget text = new OverlayOptions.AdvWidget();
        text.kind = "text";
        text.text = "Hi";
        o.widgets.add(text);
        OverlayOptions.AdvWidget img = new OverlayOptions.AdvWidget();
        img.kind = "image";
        img.imageB64 = "AAAA";
        o.widgets.add(img);
        OverlayOptions.AdvWidget btn = new OverlayOptions.AdvWidget();
        btn.kind = "button";
        btn.url = "https://x";
        o.widgets.add(btn);
        Map<String, String> fontAssets = new HashMap<>();
        String smali = OverlayAdvancedSmali.advancedViewSmali(
                o, "Lcom/example/TestActivity$mpUrlView;", "Lcom/example/TestActivity$mpDismiss;",
                "Lcom/example/TestActivity$mpBlink;", fontAssets, null);
        assertTrue(smali, smali.contains("Landroid/widget/TextView;-><init>(Landroid/content/Context;)V"));
        assertTrue(smali, smali.contains("Landroid/widget/Button;-><init>(Landroid/content/Context;)V"));
        assertTrue(smali, smali.contains("Landroid/widget/ImageView;-><init>(Landroid/content/Context;)V"));
        assertTrue(smali, smali.contains("$mpUrlView;-><init>(Landroid/content/Context;Ljava/lang/String;)V"));
        assertTrue(smali, smali.contains("Landroid/widget/FrameLayout;->addView"));
    }

    /** SE.md card 2 test case 10. Mirrors OverlaySmaliAuditTest.java:174-190,257-263. */
    @Test
    public void button_decor_wave() {
        OverlayOptions.AdvWidget btn = new OverlayOptions.AdvWidget();
        btn.kind = "button";
        btn.btnAnim = true;
        btn.btnBg = 0xFF112233;
        btn.btnCornerRadiusDp = 8f;
        String smali = OverlayAdvancedSmali.buttonDecorSmali(
                btn, new OverlayOptions.DialogOptions(), null,
                "Lcom/example/TestActivity$mpRgb;", 0);
        assertTrue(smali, smali.contains("$mpRgb;-><init>(IFF)V"));
        assertTrue(smali, smali.contains("->durationMs:J"));
    }

    /** SE.md card 2 test case 11. Mirrors OverlaySmaliAuditTest.java:364. */
    @Test
    public void blink_class() {
        String smali = OverlayAdvancedSmali.blinkSmali("Lcom/example/TestActivity$mpBlink;");
        assertTrue(smali, smali.contains(".implements Ljava/lang/Runnable;"));
        assertTrue(smali, smali.contains(".field public ms:I"));
        assertTrue(smali, smali.contains(".field public w:I"));
        assertTrue(smali, smali.contains("postDelayed"));
    }
}