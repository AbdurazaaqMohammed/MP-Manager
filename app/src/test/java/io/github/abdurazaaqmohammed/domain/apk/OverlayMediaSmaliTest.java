package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertTrue;

import com.android.tools.smali.smali.Smali;
import com.android.tools.smali.smali.SmaliOptions;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import io.github.abdu.domain.apk.OverlayFontWalkSmali;
import io.github.abdu.domain.apk.OverlayMediaSmali;
import io.github.abdu.domain.apk.OverlayOptions;

/** Bake tests SE.md card 3 test cases 1,2,3,6,7,8. Mirrors OverlaySmaliAssemblyTest.java:24-49, OverlaySmaliAuditTest.java:365-368,373,537, OverlayInjectorUtil.java:842. */
public class OverlayMediaSmaliTest {
    private static final String AUDIO = "Lcom/example/TestActivity$mpAudio;";
    private static final String VIDEO = "Lcom/example/TestActivity$mpVideo;";
    private static final String COUNTDOWN = "Lcom/example/TestActivity$mpCountdown;";
    private static final String DRAG = "Lcom/example/TestActivity$mpDrag;";
    private static final String FONTWALK = "Lcom/example/TestActivity$mpFontWalk;";

    @Test
    public void audio_assembles_with_real_smali() throws Exception {
        String smali = OverlayMediaSmali.audioPlayerSmali(AUDIO);
        assertTrue(smali, smali.contains(".method public static start(Landroid/content/Context;Ljava/lang/String;Landroid/app/AlertDialog;Z)V"));
        File dir = Files.createTempDirectory("mp-audio-smali").toFile();
        File smaliFile = new File(dir, "TestActivity$mpAudio.smali");
        Files.write(smaliFile.toPath(), smali.getBytes(StandardCharsets.UTF_8));
        File outDex = new File(dir, "out.dex");

        SmaliOptions options = new SmaliOptions();
        options.outputDexFile = outDex.getPath();
        options.apiLevel = 28;

        PrintStream oldErr = System.err;
        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        boolean ok;
        try {
            System.setErr(new PrintStream(errBuf, true, StandardCharsets.UTF_8));
            ok = Smali.assemble(options, smaliFile.getPath());
        } finally {
            System.setErr(oldErr);
        }
        String captured = new String(errBuf.toByteArray(), StandardCharsets.UTF_8);
        assertTrue("smali assembly failed:\n" + captured, ok && outDex.isFile() && outDex.length() > 0);
        assertTrue("unexpected stderr:\n" + captured, captured.isEmpty());
    }

    @Test
    public void video_class() {
        String smali = OverlayMediaSmali.videoViewSmali(VIDEO);
        assertTrue(smali, smali.contains("create(Landroid/content/Context;Ljava/lang/String;)Landroid/view/View;"));
        assertTrue(smali, smali.contains("VideoView;->start()V"));
        assertTrue(smali, smali.contains(".catch Ljava/lang/Throwable;"));
    }

    @Test
    public void countdown_class() {
        String smali = OverlayMediaSmali.countdownSmali(COUNTDOWN);
        assertTrue(smali, smali.contains("run()V"));
        assertTrue(smali, smali.contains("postDelayed"));
        assertTrue(smali, smali.contains("0x12c"));
        assertTrue(smali, smali.contains("0x3e8"));
        assertTrue(smali, smali.contains("dismiss()V"));
    }

    @Test
    public void drag_class() {
        String smali = OverlayMediaSmali.dragListenerSmali(DRAG);
        assertTrue(smali, smali.contains("getActionMasked()I"));
        assertTrue(smali, smali.contains("getRawX()F"));
        assertTrue(smali, smali.contains("Window;->setAttributes"));
    }

    @Test
    public void fontwalk_recursive() {
        String smali = OverlayFontWalkSmali.fontWalkSmali(FONTWALK);
        assertTrue(smali, smali.contains("applyAll(Landroid/view/View;Landroid/graphics/Typeface;)V"));
        assertTrue(smali, smali.contains(FONTWALK + "->applyAll"));
    }

    @Test
    public void countdown_container() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.countdownSeconds = 3;
        o.msgColor = 0xFF112233;
        o.imageBase64 = null;
        String smali = OverlayMediaSmali.buildCountdownContainerSmali(o, null, true, null);
        assertTrue(smali, smali.contains("ProgressBar;-><init>"));
        assertTrue(smali, smali.contains("setView(Landroid/view/View;)"));
        assertTrue(smali, smali.contains("const-string v3, \"3\""));
    }
}