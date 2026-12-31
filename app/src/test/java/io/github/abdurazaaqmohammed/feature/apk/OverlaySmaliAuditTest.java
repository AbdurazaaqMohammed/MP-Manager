package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.domain.apk.OverlayAdvancedSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayAnimColors;
import io.github.abdurazaaqmohammed.domain.apk.OverlayDialogSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayFontWalkSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayListenerSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayMediaSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayPatchModel;
import io.github.abdurazaaqmohammed.domain.apk.OverlayProtect;
import io.github.abdurazaaqmohammed.domain.apk.OverlaySmaliText;
import io.github.abdurazaaqmohammed.domain.apk.OverlayToastSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayWaveSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayWrapperSmali;
import io.github.abdurazaaqmohammed.feature.apk.OverlayInjectorUtil;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class OverlaySmaliAuditTest {

    private static final String CLS = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity;";
    private static final String URL = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpUrl;";
    private static final String URLVIEW = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpUrlView;";
    private static final String NOSHOW = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpNoShow;";
    private static final String BLINK = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpBlink;";
    private static final String DISMISS = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpDismiss;";
    private static final String RGB = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpRgb;";
    private static final String TICK = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpRgbTick;";
    private static final String FONTWALK = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpFontWalk;";
    private static final String DRAG = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpDrag;";
    private static final String VIDEO = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpVideo;";
    private static final String AUDIO = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpAudio;";

    @Test
    public void regularDialogAnimatedBorder() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.title = "T";
        o.message = "M";
        o.positive = "OK";
        o.positiveUrl = "https://example.com";
        o.cancelable = false;
        o.dontShowAgain = true;
        o.bgEnabled = true;
        o.bgColor1 = 0xFF112233;
        o.bgGradient = true;
        o.bgColor2 = 0xFF445566;
        o.cornerRadiusDp = 16f;
        o.borderWidthDp = 0f;
        o.borderColor = 0xFFFFFFFF;
        o.animBorder = true;
        o.animColorA = 0xFF0000FF;
        o.animColorB = 0xFFFF0000;
        o.animSpeedMs = 300;
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, URL, null, NOSHOW, BLINK, DISMISS, new HashMap<>(), null);
        auditMethod(smali, "regularDialogAnimatedBorder");
        assertFalse(smali, smali.contains(".catch"));
    }

    @Test
    public void regularDialogRainbowBorder() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.title = "T";
        o.message = "M";
        o.positive = "OK";
        o.bgEnabled = true;
        o.bgColor1 = 0xFF112233;
        o.cornerRadiusDp = 16f;
        o.animBorder = true;
        o.rainbowAnim = true;
        o.animSpeedMs = 200;
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, null, null, BLINK, null, new HashMap<>(), null);
        auditMethod(smali, "regularDialogRainbowBorder");
        assertTrue(smali, smali.contains("0xffff0000"));
        assertTrue(smali, smali.contains("0xff00ff00"));
        assertTrue(smali, smali.contains("0xff0000ff"));
    }

    @Test
    public void regularDialogWithFontAndImage() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.title = "T";
        o.message = "M";
        o.positive = "OK";
        o.negative = "No";
        o.neutral = "Later";
        o.imageBase64 = "aGk=";
        o.bgEnabled = true;
        o.bgColor1 = 0xFF112233;
        o.cornerRadiusDp = 8f;
        o.borderWidthDp = 2f;
        o.borderColor = 0xFF000000;
        o.dlgFont = "serif";
        o.titleColor = 0xFFFF0000;
        o.msgColor = 0xFF00FF00;
        o.btnColor = 0xFF0000FF;
        o.html = true;
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, null, null, null, null, new HashMap<>(), null);
        auditMethod(smali, "regularDialogWithFontAndImage");
        assertFalse(smali, smali.contains("createFromFile"));
        assertFalse(smali, smali.contains(".catch"));
        assertTrue(smali, smali.contains("$mpFontWalk;"));
        assertTrue(smali, smali.contains("applyAll(Landroid/view/View;Landroid/graphics/Typeface;)V"));
    }

    @Test
    public void regularDialogWithFontFileUsesAsset() throws Exception {
        File font = File.createTempFile("testfont", ".ttf");
        try {
            FileOutputStream fos = new FileOutputStream(font);
            fos.write(new byte[]{0, 1, 0, 0, 0, 10});
            fos.close();
            OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
            o.title = "T";
            o.message = "M";
            o.positive = "OK";
            o.dlgFontPath = font.getAbsolutePath();
            Map<String, byte[]> bytes = OverlayPatchModel.collectFontAssets(o, msg -> { });
            assertTrue("font bytes collected", bytes.containsKey(font.getAbsolutePath()));
            Map<String, String> assets = new LinkedHashMap<>();
            assets.put(font.getAbsolutePath(), "mpfont_0.ttf");
            String smali = OverlayDialogSmali.dialogHelperSmali(
                    CLS, o, null, null, null, null, null, assets, null);
            auditMethod(smali, "regularDialogWithFontFileUsesAsset");
            assertTrue(smali, smali.contains("createFromAsset"));
            assertTrue(smali, smali.contains("mpfont_0.ttf"));
            assertFalse(smali, smali.contains("createFromFile"));
        } finally {
            font.delete();
        }
    }

    @Test
    public void advancedDialogEverything() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.advanced = true;
        o.cancelable = true;
        o.dontShowAgain = true;
        o.bgEnabled = true;
        o.bgColor1 = 0xFF000000;
        o.cornerRadiusDp = 12f;
        o.animBorder = true;
        o.animColorA = 0xFF00FF00;
        o.animColorB = 0xFFFFFF00;
        o.rainbowAnim = true;
        o.animSpeedMs = 500;
        o.dlgFont = "monospace";
        o.widgets = new ArrayList<>();
        OverlayOptions.AdvWidget text = new OverlayOptions.AdvWidget();
        text.kind = "text";
        text.text = "<b>Hello</b>";
        text.textSizeSp = 18f;
        text.textColor = 0xFFFF0000;
        text.fontStyle = 3;
        text.leftDp = 8;
        text.topDp = 8;
        o.widgets.add(text);
        OverlayOptions.AdvWidget plain = new OverlayOptions.AdvWidget();
        plain.kind = "text";
        plain.fontStyle = 1;
        plain.leftDp = 4;
        plain.topDp = 60;
        o.widgets.add(plain);
        OverlayOptions.AdvWidget btn = new OverlayOptions.AdvWidget();
        btn.kind = "button";
        btn.text = "Visit";
        btn.textSizeSp = 14f;
        btn.textColor = 0xFFFFFFFF;
        btn.btnBg = 0xFF2196F3;
        btn.btnBg2 = 0xFF0D47A1;
        btn.btnCornerRadiusDp = 12f;
        btn.btnBorderWidthDp = 2f;
        btn.btnBorderColor = 0xFFFFFFFF;
        btn.btnPaddingDp = 8;
        btn.btnAnim = true;
        btn.url = "https://example.com";
        btn.leftDp = 16;
        btn.topDp = 100;
        o.widgets.add(btn);
        OverlayOptions.AdvWidget dismiss = new OverlayOptions.AdvWidget();
        dismiss.kind = "button";
        dismiss.text = "Close";
        dismiss.leftDp = 16;
        dismiss.topDp = 160;
        o.widgets.add(dismiss);
        OverlayOptions.AdvWidget img = new OverlayOptions.AdvWidget();
        img.kind = "image";
        img.imageB64 = "aGk=";
        img.leftDp = 0;
        img.topDp = 200;
        o.widgets.add(img);
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, URL, URLVIEW, NOSHOW, BLINK, DISMISS, new HashMap<>(), null);
        auditMethod(smali, "advancedDialogEverything");
        assertFalse(smali, smali.contains("fill-array-data"));
        assertFalse(smali, smali.contains("createFromFile"));
        assertFalse(smali, smali.contains("create(Ljava/lang/String;)"));
        assertFalse(smali, smali.contains("mpFontWalk"));
    }

    @Test
    public void advancedDialogRespectsCancelableAndDontShowAgain() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.advanced = true;
        o.cancelable = false;
        o.dontShowAgain = true;
        o.widgets = new ArrayList<>();
        OverlayOptions.AdvWidget btn = new OverlayOptions.AdvWidget();
        btn.kind = "button";
        btn.text = "Close";
        btn.leftDp = 16;
        btn.topDp = 16;
        o.widgets.add(btn);
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, URL, URLVIEW, NOSHOW, BLINK, DISMISS, new HashMap<>(), null);
        auditMethod(smali, "advancedDialogRespectsCancelableAndDontShowAgain");
        assertTrue(smali, smali.contains("AlertDialog$Builder;->setCancelable(Z)"));
        assertTrue(smali, smali.contains("AlertDialog$Builder;->setNeutralButton("));
        assertTrue(smali, smali.contains("Don't show again"));
    }

    @Test
    public void waveRgbBorder() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.title = "T";
        o.message = "M";
        o.positive = "OK";
        o.bgEnabled = true;
        o.bgColor1 = 0xFF101010;
        o.cornerRadiusDp = 14f;
        o.animBorder = true;
        o.rainbowAnim = true;
        o.animSpeedMs = 300;
        o.advanced = true;
        o.widgets = new ArrayList<>();
        OverlayOptions.AdvWidget btn = new OverlayOptions.AdvWidget();
        btn.kind = "button";
        btn.text = "Go";
        btn.textSizeSp = 14f;
        btn.btnBg = 0xFF222222;
        btn.btnCornerRadiusDp = 10f;
        btn.btnAnim = true;
        btn.url = "https://example.com";
        btn.leftDp = 16;
        btn.topDp = 40;
        o.widgets.add(btn);
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, URLVIEW, null, null, DISMISS, new HashMap<>(), RGB);
        auditMethod(smali, "waveRgbBorderDialog");
        assertTrue(smali, smali.contains("$mpRgb;"));
        assertTrue(smali, smali.contains("-><init>(IFF)V"));
        assertTrue(smali, smali.contains("$mpUrlView;"));
        assertTrue(smali, smali.contains("rainbow:Z"));
        assertTrue(smali, smali.contains("move-object v2, v7"));
        auditMethod(OverlayWaveSmali.waveRgbSmali(RGB, TICK), "waveRgbClass");
        assertTrue(OverlayWaveSmali.waveRgbSmali(RGB, TICK).contains(":mp_rgb_custom"));
        assertTrue(OverlayWaveSmali.waveRgbSmali(RGB, TICK).contains(":mp_rgb_seven"));
        assertTrue(OverlayWaveSmali.waveRgbSmali(RGB, TICK).contains(":mp_rgb_grad"));
        assertTrue(OverlayWaveSmali.waveRgbSmali(RGB, TICK).contains("colors:[I"));
        auditMethod(OverlayWaveSmali.waveTickSmali(TICK, RGB), "waveTickClass");
        auditMethod(OverlayListenerSmali.urlViewListenerSmali(URLVIEW), "urlViewListener");
        o.rainbowAnim = false;
        o.animColorA = 0xFF123456;
        o.animColorB = 0xFF654321;
        o.animExtraColors = new ArrayList<>(Arrays.asList(0xFF111111, 0xFF222222, 0xFF333333));
        btn.btnAnimColors = new ArrayList<>(Arrays.asList(0xFF445566, 0xFF778899));
        btn.btnAnimSpeedMs = 111;
        btn.btnAnimRainbow = false;
        String smali2 = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, URLVIEW, null, null, DISMISS, new HashMap<>(), RGB);
        auditMethod(smali2, "waveMultiColorBorderDialog");
        assertTrue(smali2, smali2.contains("0xff123456"));
        assertTrue(smali2, smali2.contains("0xff654321"));
        assertTrue(smali2, smali2.contains("0xff111111"));
        assertTrue(smali2, smali2.contains("0xff222222"));
        assertTrue(smali2, smali2.contains("0xff333333"));
        assertTrue(smali2, smali2.contains("colors:[I"));
        assertTrue(smali2, smali2.contains("0xff445566"));
        assertTrue(smali2, smali2.contains("0xff778899"));
        assertTrue(smali2, smali2.contains("0x6fL"));
    }

    @Test
    public void copyWidgetKeepsAllStyle() {
        OverlayOptions.AdvWidget w = new OverlayOptions.AdvWidget();
        w.kind = "button";
        w.text = "Hi";
        w.textSizeSp = 15f;
        w.textColor = 0xFF112233;
        w.fontStyle = 3;
        w.font = "serif";
        w.fontPath = "/x/y.ttf";
        w.imageB64 = "aGk=";
        w.btnAction = "Open URL";
        w.url = "https://example.com";
        w.btnBg = 1;
        w.btnBg2 = 2;
        w.btnCornerRadiusDp = 3f;
        w.btnBorderWidthDp = 4f;
        w.btnBorderColor = 5;
        w.btnPaddingDp = 6;
        w.btnAnim = true;
        w.btnAnimColors = new ArrayList<>(Arrays.asList(7, 8));
        w.btnAnimSpeedMs = 111;
        w.btnAnimRainbow = true;
        w.leftDp = 9;
        w.topDp = 10;
        OverlayOptions.AdvWidget c = OverlayOptions.copyWidget(w);
        assertNotSame(c, w);
        assertEquals("button", c.kind);
        assertEquals("Hi", c.text);
        assertEquals(15f, c.textSizeSp, 0.0);
        assertEquals(0xFF112233, c.textColor);
        assertEquals(3, c.fontStyle);
        assertEquals("serif", c.font);
        assertEquals("/x/y.ttf", c.fontPath);
        assertEquals("aGk=", c.imageB64);
        assertEquals("Open URL", c.btnAction);
        assertEquals("https://example.com", c.url);
        assertTrue(c.btnBg == 1 && c.btnBg2 == 2);
        assertEquals(3f, c.btnCornerRadiusDp, 0.0);
        assertEquals(4f, c.btnBorderWidthDp, 0.0);
        assertEquals(5, c.btnBorderColor);
        assertEquals(6, c.btnPaddingDp);
        assertTrue(c.btnAnim && c.btnAnimRainbow && c.btnAnimSpeedMs == 111);
        assertEquals(c.btnAnimColors, w.btnAnimColors);
        w.btnAnimColors.add(9);
        assertEquals(2, c.btnAnimColors.size());
        assertTrue(c.leftDp == 9 && c.topDp == 10);
        assertNull(OverlayOptions.copyWidget(null));
    }

    @Test
    public void rainbowColorsSane() {
        int[] c = OverlayAnimColors.rainbowColors();
        assertEquals(12, c.length);
        assertEquals(Integer.toHexString(c[0]), 0xFFFF0000, c[0]);
        assertEquals(Integer.toHexString(c[4]), 0xFF00FF00, c[4]);
        assertEquals(Integer.toHexString(c[8]), 0xFF0000FF, c[8]);
    }

    @Test
    public void toastAndListeners() {
        OverlayOptions.ToastOptions t = new OverlayOptions.ToastOptions();
        t.message = "hi";
        t.longDuration = true;
        t.gravity = 17;
        t.xOffset = 5;
        t.yOffset = 10;
        auditMethod(OverlayToastSmali.toastHelperSmali(t), "toast");
        auditMethod(OverlayListenerSmali.urlListenerSmali(URL), "urlListener");
        auditMethod(OverlayListenerSmali.noshowListenerSmali(NOSHOW), "noshowListener");
        auditMethod(OverlayListenerSmali.dismissSmali(DISMISS), "dismissListener");
        auditMethod(OverlayAdvancedSmali.blinkSmali(BLINK), "blinkListener");
        auditMethod(OverlayFontWalkSmali.fontWalkSmali(FONTWALK), "fontWalk");
        auditMethod(OverlayMediaSmali.dragListenerSmali(DRAG), "dragListener");
        auditMethod(OverlayMediaSmali.videoViewSmali(VIDEO), "videoView");
        auditMethod(OverlayMediaSmali.audioPlayerSmali(AUDIO), "audioPlayer");
    }

    @Test
    public void videoViewSmaliGuardsErrorsAndAvoidsDoubleStart() {
        String smali = OverlayMediaSmali.videoViewSmali(VIDEO);
        auditMethod(smali, "videoViewSmaliGuardsErrorsAndAvoidsDoubleStart");
        assertTrue(smali, smali.contains(".catch Ljava/lang/Throwable;"));
        assertTrue(smali, smali.contains("MediaPlayer$OnErrorListener"));
        assertTrue(smali, smali.contains("setOnErrorListener"));
        assertTrue(smali, smali.contains("VideoView;->start()V"));
        assertFalse(smali, smali.contains("MediaPlayer;->start()V"));
    }

    @Test
    public void audioPlayerSmaliPassesAudit() {
        String smali = OverlayMediaSmali.audioPlayerSmali(AUDIO);
        auditMethod(smali, "audioPlayerSmaliPassesAudit");
        assertTrue(smali, smali.contains("setAudioStreamType(I)V"));
        assertTrue(smali, smali.contains("setVolume(FF)V"));
        assertTrue(smali, smali.contains("openFd(Ljava/lang/String;)Landroid/content/res/AssetFileDescriptor;"));
        assertTrue(smali, smali.contains("setDataSource(Ljava/io/FileDescriptor;JJ)V"));
        assertTrue(smali, smali.contains("prepareAsync()V"));
        assertTrue(smali, smali.contains("setOnDismissListener(Landroid/content/DialogInterface$OnDismissListener;)V"));
        assertTrue(smali, smali.contains("MediaPlayer$OnCompletionListener"));
        assertTrue(smali, smali.contains("MediaPlayer$OnErrorListener"));
        assertTrue(smali, smali.contains("->stop()V"));
        assertTrue(smali, smali.contains("->release()V"));
    }

    @Test
    public void regularDialogWithAudioAndPicture() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.title = "T";
        o.message = "M";
        o.positive = "OK";
        o.imageBase64 = "aGk=";
        o.audioPath = "/tmp/intro.mp3";
        o.audioLoop = true;
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, null, null, null, null, new HashMap<>(), null);
        auditMethod(smali, "regularDialogWithAudioAndPicture");
        assertTrue(smali, smali.contains(AUDIO));
        assertTrue(smali, smali.contains("mpaud.mp3"));
        assertTrue(smali, smali.contains("BitmapFactory"));
        assertTrue(smali, smali.contains("const/4 v2, 0x1"));
    }

    @Test
    public void regularDialogAudioSupportsMultipleExtensions() {
        for (String ext : new String[]{"mp3", "m4a", "ogg", "wav", "aac"}) {
            OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
            o.title = "T";
            o.message = "M";
            o.positive = "OK";
            o.audioPath = "/tmp/sound." + ext;
            String smali = OverlayDialogSmali.dialogHelperSmali(
                    CLS, o, null, null, null, null, null, new HashMap<>(), null);
            auditMethod(smali, "audioExt_" + ext);
            assertTrue(ext, smali.contains("mpaud." + ext));
        }
    }

    @Test
    public void regularDialogCountdownAndBgWithAudio() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.title = "T";
        o.message = "M";
        o.countdown = true;
        o.countdownSeconds = 4;
        o.bgEnabled = true;
        o.bgColor1 = 0xFF101010;
        o.audioPath = "/tmp/s.m4a";
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, null, null, null, null, new HashMap<>(), null);
        auditMethod(smali, "regularDialogCountdownAndBgWithAudio");
        int audioIdx = smali.indexOf(AUDIO + "->start");
        int winIdx = smali.indexOf("getWindow()Landroid/view/Window;");
        assertTrue("audio start present", audioIdx > 0);
        assertTrue("bg getWindow present", winIdx > audioIdx);
    }

    @Test
    public void regularDialogVideoSuppressesAudio() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.title = "T";
        o.message = "M";
        o.positive = "OK";
        o.videoPath = "/tmp/sample.mp4";
        o.audioPath = "/tmp/intro.mp3";
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, null, null, null, null, new HashMap<>(), null);
        auditMethod(smali, "regularDialogVideoSuppressesAudio");
        assertTrue(smali, smali.contains(VIDEO));
        assertFalse(smali, smali.contains(AUDIO));
    }

    @Test
    public void advancedDialogWithAudioAndProtectCode() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.advanced = true;
        o.audioPath = "/tmp/intro.ogg";
        o.widgets = new ArrayList<>();
        OverlayOptions.AdvWidget btn = new OverlayOptions.AdvWidget();
        btn.kind = "button";
        btn.text = "OK";
        btn.leftDp = 12;
        btn.topDp = 12;
        o.widgets.add(btn);
        OverlayProtect.ProtectSpec ps = OverlayProtect.ProtectSpec.createStandalone();
        String audioHelper = ps.nextType();
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, null, null, null, DISMISS, new HashMap<>(), null,
                null, null, null, audioHelper, ps, ps.entryMethod);
        auditMethod(smali, "advancedDialogWithAudioAndProtectCode");
        assertTrue(smali, smali.contains(audioHelper));
        assertTrue(smali, smali.contains(ps.decodeMethod));
        assertFalse(smali, smali.contains("mpaud"));
    }

    @Test
    public void regularDialogShowOnceDraggableAndVideo() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.title = "T";
        o.message = "M";
        o.positive = "OK";
        o.showOnce = true;
        o.draggable = true;
        o.videoPath = "/tmp/sample.mp4";
        o.bgEnabled = true;
        o.bgColor1 = 0xFF101010;
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, null, null, null, null, new HashMap<>(), null, DRAG, VIDEO);
        auditMethod(smali, "regularDialogShowOnceDraggableAndVideo");
        assertTrue(smali, smali.contains(OverlayOptions.SHOWONCE_KEY));
        assertTrue(smali, smali.contains("apply()V"));
        assertTrue(smali, smali.contains(DRAG));
        assertTrue(smali, smali.contains("setOnTouchListener"));
        assertTrue(smali, smali.contains(VIDEO));
        assertTrue(smali, smali.contains(OverlayOptions.VIDEO_ASSET_NAME));
        assertFalse(smali, smali.contains(".catch"));
    }

    @Test
    public void advancedDialogShowOnceDraggableAndVideo() {
        OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
        o.advanced = true;
        o.showOnce = true;
        o.draggable = true;
        o.videoPath = "/tmp/sample.mp4";
        o.widgets = new ArrayList<>();
        OverlayOptions.AdvWidget btn = new OverlayOptions.AdvWidget();
        btn.kind = "button";
        btn.text = "Close";
        btn.leftDp = 12;
        btn.topDp = 12;
        o.widgets.add(btn);
        String smali = OverlayDialogSmali.dialogHelperSmali(
                CLS, o, null, null, null, null, DISMISS, new HashMap<>(), null, DRAG, VIDEO);
        auditMethod(smali, "advancedDialogShowOnceDraggableAndVideo");
        assertTrue(smali, smali.contains(OverlayOptions.SHOWONCE_KEY));
        assertTrue(smali, smali.contains(DRAG));
        assertTrue(smali, smali.contains(VIDEO));
        assertTrue(smali, smali.contains(DISMISS));
    }

    @Test
    public void countdownSplashDialogPlainAndStyled() {
        String cdType = "Lcom/abdurazaagmohammed/AntiSplit/main/MainActivity$mpCountdown;";
        String cdSmali = OverlayMediaSmali.countdownSmali(cdType);
        auditMethod(cdSmali, "countdownRunnable");
        assertTrue(cdSmali, cdSmali.contains("isShowing()Z"));
        assertTrue(cdSmali, cdSmali.contains("dismiss()V"));
        assertTrue(cdSmali, cdSmali.contains("postDelayed(Ljava/lang/Runnable;J)Z"));

        OverlayOptions.DialogOptions plain = new OverlayOptions.DialogOptions();
        plain.title = "Welcome";
        plain.message = "App ready";
        plain.positive = "";
        plain.negative = "";
        plain.neutral = "";
        plain.cancelable = false;
        plain.countdown = true;
        plain.countdownSeconds = 3;
        String plainSmali = OverlayDialogSmali.dialogHelperSmali(
                CLS, plain, null, null, null, null, null, new HashMap<>(), null, null, null, cdType);
        auditMethod(plainSmali, "countdownDialogPlain");
        assertTrue(plainSmali, plainSmali.contains("Landroid/widget/ProgressBar;"));
        assertTrue(plainSmali, plainSmali.contains(cdType));
        assertTrue(plainSmali, plainSmali.contains("\"3\""));
        assertFalse(plainSmali, plainSmali.contains("setPositiveButton"));

        OverlayOptions.DialogOptions styled = new OverlayOptions.DialogOptions();
        styled.title = "Welcome";
        styled.message = "Starting";
        styled.positive = "";
        styled.cancelable = false;
        styled.countdown = true;
        styled.countdownSeconds = 5;
        styled.msgColor = 0xFF00FFAA;
        styled.imageBase64 = "aGk=";
        styled.bgEnabled = true;
        styled.bgColor1 = 0xFF101010;
        styled.cornerRadiusDp = 16f;
        styled.animBorder = true;
        styled.rainbowAnim = true;
        styled.dlgFont = "serif";
        styled.draggable = true;
        String styledSmali = OverlayDialogSmali.dialogHelperSmali(
                CLS, styled, null, null, null, null, null, new HashMap<>(), RGB, DRAG, null, cdType);
        auditMethod(styledSmali, "countdownDialogStyled");
        assertTrue(styledSmali, styledSmali.contains(cdType));
        assertTrue(styledSmali, styledSmali.contains(RGB));
        assertTrue(styledSmali, styledSmali.contains(DRAG));
        assertTrue(styledSmali, styledSmali.contains("\"5\""));
    }

    @Test
    public void protectCodeReflectionAndEncryptionAudit() {
        OverlayProtect.ProtectSpec ps = OverlayProtect.ProtectSpec.createStandalone();
        assertFalse(ps.helperClassDesc, ps.helperClassDesc.contains("mp"));
        assertFalse(ps.entryMethod, ps.entryMethod.contains("mp"));

        String decSmali = OverlaySmaliText.decodeHelperMethodSmali(ps);
        auditMethod(decSmali, "protectDecodeHelper");

        OverlayOptions.ToastOptions t = new OverlayOptions.ToastOptions();
        t.message = "HiddenToastNotice";
        t.protectCode = true;
        String toastSmali = OverlayToastSmali.toastHelperSmali(t, ps, ps.toastMethod);
        auditMethod(toastSmali, "protectToast");
        assertFalse(toastSmali, toastSmali.contains("HiddenToastNotice"));
        assertFalse(toastSmali, toastSmali.contains(OverlayOptions.TOAST_HELPER));
        assertTrue(toastSmali, toastSmali.contains(ps.decodeMethod));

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
                null, null, new HashMap<>(), null, null, null, ps.nextType(), ps, ps.dialogMethod);
        auditMethod(dlgSmali, "protectDialog");
        assertFalse(dlgSmali, dlgSmali.contains("HiddenTitle"));
        assertFalse(dlgSmali, dlgSmali.contains("HiddenBody"));
        assertFalse(dlgSmali, dlgSmali.contains("VisitNow"));
        assertFalse(dlgSmali, dlgSmali.contains("https://hidden.example"));
        assertFalse(dlgSmali, dlgSmali.contains("Don't show again"));
        assertFalse(dlgSmali, dlgSmali.contains(OverlayInjectorUtil.DONTSHOW_KEY));
        assertFalse(dlgSmali, dlgSmali.contains(OverlayInjectorUtil.SHOWONCE_KEY));
        assertFalse(dlgSmali, dlgSmali.contains(ps.dontShowKey));
        assertFalse(dlgSmali, dlgSmali.contains(ps.showOnceKey));

        String wrapCreate = OverlayWrapperSmali.wrapperSmali(CLS, "protected", true, true, ps);
        auditMethod(wrapCreate, "protectWrapperOnCreate");
        assertTrue(wrapCreate, wrapCreate.contains("Ljava/lang/Class;->forName("));
        assertTrue(wrapCreate, wrapCreate.contains("getDeclaredMethod("));
        assertTrue(wrapCreate, wrapCreate.contains("Ljava/lang/reflect/Method;->invoke("));
        assertTrue(wrapCreate, wrapCreate.contains("Ljava/lang/Throwable;"));
        assertFalse(wrapCreate, wrapCreate.contains(ps.helperClassDesc));
        assertFalse(wrapCreate, wrapCreate.contains(ps.entryMethod));
        assertFalse(wrapCreate, wrapCreate.contains("mpmanager"));
        assertFalse(wrapCreate, wrapCreate.contains("showMPManager"));
        assertFalse(wrapCreate, wrapCreate.contains("android.content.Context"));
    }

    @Test
    public void onResumeAndProtectedPatchOneSmaliAudit() throws Exception {
        String sampleMissingResume = ".class public Lcom/example/app/MainActivity;\n"
                + ".super Landroidx/appcompat/app/AppCompatActivity;\n"
                + ".source \"MainActivity.java\"\n\n"
                + ".method protected onCreate(Landroid/os/Bundle;)V\n"
                + "    .locals 0\n"
                + "    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onCreate(Landroid/os/Bundle;)V\n"
                + "    return-void\n"
                + ".end method\n";
        String sampleExistingResume = ".class public Lcom/example/app/SecondActivity;\n"
                + ".super Landroid/app/Activity;\n"
                + ".source \"SecondActivity.java\"\n\n"
                + ".method protected onResume()V\n"
                + "    .locals 0\n"
                + "    invoke-super {p0}, Landroid/app/Activity;->onResume()V\n"
                + "    return-void\n"
                + ".end method\n";

        java.nio.file.Path tmpRoot = java.nio.file.Files.createTempDirectory("mp_hook_test");
        try {
            // Case 1: unprotected onResume on missing and existing onResume()V
            File patch1 = new File(tmpRoot.toFile(), "unprotected_resume");
            File f1 = new File(patch1, "com/example/app/MainActivity.smali");
            File f2 = new File(patch1, "com/example/app/SecondActivity.smali");
            f1.getParentFile().mkdirs();
            java.nio.file.Files.write(f1.toPath(), sampleMissingResume.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            java.nio.file.Files.write(f2.toPath(), sampleExistingResume.getBytes(java.nio.charset.StandardCharsets.UTF_8));

            OverlayOptions.DialogOptions d1 = new OverlayOptions.DialogOptions();
            d1.title = "Hi";
            d1.message = "Body";
            d1.hookMethod = "onResume";
            d1.protectCode = false;
            List<File> out1 = new ArrayList<>();
            assertTrue(OverlayPatchRunner.patchOneSmali(null, f1, patch1, "com.example.app.MainActivity",
                    null, d1, new HashMap<>(), null, new boolean[1], null, out1, msg -> { }));
            assertTrue(OverlayPatchRunner.patchOneSmali(null, f2, patch1, "com.example.app.SecondActivity",
                    null, d1, new HashMap<>(), null, new boolean[1], null, out1, msg -> { }));

            String p1Main = new String(java.nio.file.Files.readAllBytes(f1.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            String p1Sec = new String(java.nio.file.Files.readAllBytes(f2.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            auditMethod(p1Main, "unprotectedResumeGenerated");
            auditMethod(p1Sec, "unprotectedResumeOverridden");
            assertTrue(p1Main, p1Main.contains(".field private static mpResumeOnce:Z"));
            assertTrue(p1Main, p1Main.indexOf(".field private static mpResumeOnce:Z") < p1Main.indexOf(".method "));
            assertTrue(p1Main, p1Main.contains("invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V"));
            assertTrue(p1Sec, p1Sec.contains("onResume$mpmanager()V"));

            // Case 2: protected onResume across two activities sharing one helper bundle
            File patch2 = new File(tmpRoot.toFile(), "protected_resume");
            File g1 = new File(patch2, "com/example/app/MainActivity.smali");
            File g2 = new File(patch2, "com/example/app/SecondActivity.smali");
            g1.getParentFile().mkdirs();
            java.nio.file.Files.write(g1.toPath(), sampleMissingResume.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            java.nio.file.Files.write(g2.toPath(), sampleExistingResume.getBytes(java.nio.charset.StandardCharsets.UTF_8));

            OverlayOptions.DialogOptions d2 = new OverlayOptions.DialogOptions();
            d2.title = "SplashSecret";
            d2.message = "BodySecret";
            d2.positiveUrl = "https://secret.example/link";
            d2.dontShowAgain = true;
            d2.showOnce = true;
            d2.countdown = true;
            d2.countdownSeconds = 3;
            d2.hookMethod = "onResume";
            d2.protectCode = true;
            OverlayProtect.ProtectSpec ps = OverlayProtect.ProtectSpec.createStandalone();
            boolean[] emitted = new boolean[1];
            List<File> out2 = new ArrayList<>();
            assertTrue(OverlayPatchRunner.patchOneSmali(null, g1, patch2, "com.example.app.MainActivity",
                    null, d2, new HashMap<>(), ps, emitted, null, out2, msg -> { }));
            assertTrue(emitted[0]);
            assertTrue(OverlayPatchRunner.patchOneSmali(null, g2, patch2, "com.example.app.SecondActivity",
                    null, d2, new HashMap<>(), ps, emitted, null, out2, msg -> { }));

            String p2Main = new String(java.nio.file.Files.readAllBytes(g1.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            String p2Sec = new String(java.nio.file.Files.readAllBytes(g2.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            auditMethod(p2Main, "protectedResumeGenerated");
            auditMethod(p2Sec, "protectedResumeOverridden");
            for (String act : Arrays.asList(p2Main, p2Sec)) {
                assertFalse(act, act.contains("mpmanager"));
                assertFalse(act, act.contains("showMPManager"));
                assertFalse(act, act.contains("mpResumeOnce"));
                assertFalse(act, act.contains("AlertDialog"));
                assertFalse(act, act.contains("SplashSecret"));
                assertFalse(act, act.contains(ps.helperClassDesc));
                assertTrue(act, act.contains("Ljava/lang/Class;->forName("));
                assertTrue(act, act.contains("getDeclaredMethod("));
            }

            File helperFile = new File(patch2, ps.helperClassDesc.substring(1, ps.helperClassDesc.length() - 1) + ".smali");
            assertTrue("Expected standalone helper smali file", helperFile.isFile());
            String helperText = new String(java.nio.file.Files.readAllBytes(helperFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            auditMethod(helperText, "standaloneProtectedHelper");
            assertFalse(helperText, helperText.contains("SplashSecret"));
            assertFalse(helperText, helperText.contains("BodySecret"));
            assertFalse(helperText, helperText.contains("https://secret.example"));
            assertFalse(helperText, helperText.contains(".source \"mp"));
            for (File f : out2) {
                if (f.equals(g1) || f.equals(g2)) continue;
                String smali = new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8);
                assertFalse(f.getName(), smali.contains(".source \"mp"));
                assertFalse(f.getName(), smali.contains("mpmanager_overlay"));
                auditMethod(smali, f.getName());
            }
        } finally {
            deleteRec(tmpRoot.toFile());
        }
    }

    private static void deleteRec(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRec(k);
        f.delete();
    }

    // ---------- audit engine ----------

    private static final Pattern METHOD_LINE =
            Pattern.compile("^\\.method\\s.*?(<init>|\\w+)\\(([^)]*)\\)(\\S+)\\s*$");
    private static final Pattern INVOKE =
            Pattern.compile("^\\s*invoke-(\\S+)\\s+\\{([^}]*)\\},\\s*(\\S+)->(\\S+)\\(([^)]*)\\)(\\S+)\\s*$");
    private static final Pattern LABEL_DEF = Pattern.compile("^\\s+:([A-Za-z0-9_$]+)\\s*$");
    private static final Pattern LABEL_REF = Pattern.compile("(?:[:,\\{]\\s*|^\\s*goto(?:/[0-9a-f]+)?\\s+):([A-Za-z0-9_$]+)");

    private static final int T_UNDEF = 0;
    private static final int T_ZERO = 1;
    private static final int T_INT = 2;
    private static final int T_FLOAT = 3;
    private static final int T_NUM = 4;
    private static final int T_REF = 5;
    private static final int T_LONG = 6;
    private static final int T_LONG2 = 7;
    private static final int T_ANY = 8;

    private static int mergeType(int a, int b) {
        if (a == b) return a;
        if (a == T_UNDEF) return b;
        if (b == T_UNDEF) return a;
        return T_ANY;
    }

    private static boolean needRef(int t) {
        return t == T_REF || t == T_ZERO || t == T_ANY;
    }

    private static boolean needI32(int t) {
        return t == T_INT || t == T_ZERO || t == T_NUM || t == T_ANY;
    }

    private static boolean needF32(int t) {
        return t == T_FLOAT || t == T_ZERO || t == T_NUM || t == T_ANY;
    }

    private static boolean needN32(int t) {
        return t == T_INT || t == T_FLOAT || t == T_ZERO || t == T_NUM || t == T_ANY;
    }

    private static List<Integer> paramCats(String params) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < params.length(); i++) {
            char c = params.charAt(i);
            if (c == 'L') {
                out.add(T_REF);
                while (i < params.length() && params.charAt(i) != ';') i++;
            } else if (c == '[') {
                out.add(T_REF);
                while (i + 1 < params.length() && params.charAt(i + 1) == '[') i++;
                if (i + 1 < params.length() && params.charAt(i + 1) == 'L') {
                    do i++;
                    while (i < params.length() && params.charAt(i) != ';');
                } else {
                    i++;
                }
            } else if (c == 'J' || c == 'D') {
                out.add(T_LONG);
            } else if (c == 'F') {
                out.add(T_FLOAT);
            } else {
                out.add(T_INT);
            }
        }
        return out;
    }

    private static int fieldNeed(String ref) {
        int ci = ref.lastIndexOf(':');
        if (ci < 0 || ci + 1 >= ref.length()) return T_INT;
        char c = ref.charAt(ci + 1);
        if (c == 'L' || c == '[') return T_REF;
        if (c == 'J' || c == 'D') return T_LONG;
        if (c == 'F') return T_FLOAT;
        return T_INT;
    }

    private static boolean checkNeed(String name, int lineNo, String line, String reg, int type, int need) {
        boolean ok = need == T_REF ? needRef(type) : need == T_FLOAT ? needF32(type) : needI32(type);
        if (!ok) {
            fail(name + ":" + lineNo + " register " + reg + " has wrong type for " + line.trim());
        }
        return ok;
    }

    private static void auditMethod(String smali, String name) {
        assertTrue(name + ": empty smali", smali != null && smali.contains(".method"));
        String[] lines = smali.split("\n");
        int locals = -1;
        int params = 0;
        boolean inMethod = false;
        Set<String> defined = new HashSet<>();
        Map<String, Integer> defCount = new HashMap<>();
        List<String> referenced = new ArrayList<>();
        String prevInvokeRet = null;
        Map<String, Integer> types = new HashMap<>();
        Map<String, Map<String, Integer>> labelStates = new HashMap<>();
        int lineNo = 0;
        for (String raw : lines) {
            lineNo++;
            String line = raw.trim();
            if (line.startsWith(".method")) {
                inMethod = true;
                Matcher m = METHOD_LINE.matcher(line);
                if (m.matches()) {
                    params = countSlots(m.group(2)) + 1;
                    if (line.contains(" static ")) params--;
                }
                prevInvokeRet = null;
                types.clear();
                labelStates.clear();
                types.put("p0", T_REF);
                for (int i = 1; i < params; i++) types.put("p" + i, T_ANY);
                continue;
            }
            if (!inMethod) continue;
            if (line.startsWith(".end method")) {
                inMethod = false;
                continue;
            }
            if (line.startsWith(".locals")) {
                locals = Integer.parseInt(line.substring(7).trim());
                continue;
            }
            Matcher ld = LABEL_DEF.matcher(raw);
            if (ld.matches()) {
                defined.add(ld.group(1));
                defCount.put(ld.group(1), defCount.getOrDefault(ld.group(1), 0) + 1);
                Map<String, Integer> saved = labelStates.get(ld.group(1));
                if (saved != null) {
                    Map<String, Integer> merged = new HashMap<>(types);
                    for (Map.Entry<String, Integer> e : saved.entrySet()) {
                        merged.put(e.getKey(), mergeType(merged.getOrDefault(e.getKey(), T_UNDEF), e.getValue()));
                    }
                    types = merged;
                }
            }
            if (line.startsWith("goto") || line.startsWith("if-")) {
                int ci = line.lastIndexOf(':');
                if (ci >= 0) {
                    String target = line.substring(ci + 1).trim().split("\\s+")[0];
                    Map<String, Integer> saved = labelStates.get(target);
                    if (saved == null) {
                        saved = new HashMap<>();
                        labelStates.put(target, saved);
                    }
                    for (Map.Entry<String, Integer> e : types.entrySet()) {
                        saved.put(e.getKey(), mergeType(saved.getOrDefault(e.getKey(), T_UNDEF), e.getValue()));
                    }
                }
            }
            Matcher lr = LABEL_REF.matcher(raw);
            while (lr.find()) {
                if (!raw.trim().startsWith(".array-data")
                        && !raw.trim().startsWith(".end array-data")) {
                    referenced.add(lr.group(1) + "@" + lineNo);
                }
            }
            if (line.startsWith("const-wide") || line.startsWith("const-string")
                    || line.startsWith("const/") || line.startsWith("const ")) {
                checkConstLiteral(smali, name, lineNo, line);
                trackConst(types, line);
                prevInvokeRet = null;
            } else if (line.startsWith("move-result")) {
                if (prevInvokeRet == null) {
                    fail(name + ":" + lineNo + " move-result without invoke: " + line);
                }
                if (prevInvokeRet.equals("V")) {
                    fail(name + ":" + lineNo + " move-result after void invoke: " + line);
                }
                boolean obj = prevInvokeRet.startsWith("L") || prevInvokeRet.startsWith("[");
                if (line.startsWith("move-result-object") != obj) {
                    fail(name + ":" + lineNo + " wrong move-result kind for "
                            + prevInvokeRet + ": " + line);
                }
                trackMoveResult(types, line, prevInvokeRet);
                prevInvokeRet = null;
            } else if (line.startsWith("invoke-")) {
                // NOTE: deliberately not failing when a previous non-void result was
                // ignored (no move-result): dropping a return value is legal Dalvik.
                Matcher m = INVOKE.matcher(raw);
                if (!m.matches()) fail(name + ":" + lineNo + " unparsable invoke: " + line);
                String kind = m.group(1);
                String regs = m.group(2).trim();
                String sig = m.group(5);
                String ret = m.group(6);
                int expected = countSlots(sig) + (kind.equals("static") ? 0 : 1);
                List<String> regList = expandRegs(regs, name, lineNo, line);
                int actual = regList.size();
                if (!kind.contains("/range") && actual > 5) {
                    // Format-35c invokes encode at most 5 registers; wider
                    // calls (e.g. wide parameters) must use the /range form
                    // with a contiguous register block. The real assembler
                    // rejects the 6-register form outright.
                    fail(name + ":" + lineNo + " invoke-" + kind + " lists " + actual
                            + " registers; format-35c allows at most 5, use invoke-" + kind
                            + "/range with contiguous registers: " + line);
                }
                if (expected != actual) {
                    fail(name + ":" + lineNo + " invoke-" + kind + " has " + actual
                            + " regs but signature needs " + expected + ": " + line);
                }
                for (String r : regList) {
                    r = r.trim();
                    if (r.startsWith("v")) {
                        int idx = Integer.parseInt(r.substring(1));
                        if (locals >= 0 && idx >= locals) {
                            fail(name + ":" + lineNo + " register " + r
                                    + " out of range (.locals " + locals + "): " + line);
                        }
                    } else if (r.startsWith("p")) {
                        int idx = Integer.parseInt(r.substring(1));
                        if (idx >= params) {
                            fail(name + ":" + lineNo + " param " + r
                                    + " out of range (" + params + " params): " + line);
                        }
                    }
                }
                checkInvokeTypes(name, lineNo, line, kind, sig, regList, types);
                prevInvokeRet = ret;
            } else if (!line.isEmpty() && !line.startsWith(".") && !line.startsWith("#")
                    && !line.startsWith(":") && !line.startsWith("0x")) {
                trackOther(types, name, lineNo, line);
                // Ignoring a return value is legal; just stop tracking it.
                prevInvokeRet = null;
            }
        }
        for (Map.Entry<String, Integer> e : defCount.entrySet()) {
            if (e.getValue() > 1) fail(name + ": duplicate label :" + e.getKey());
        }
        for (String ref : referenced) {
            String label = ref.substring(0, ref.indexOf('@'));
            if (!defined.contains(label)) {
                fail(name + ": undefined label :" + label + " (referenced at line " + ref + ")");
            }
        }
        checkCatchUninitializedRegisters(lines, name);
    }

    private static void checkCatchUninitializedRegisters(String[] lines, String name) {
        Pattern catchPat = Pattern.compile(
                "^\\.catch\\s+\\S+\\s+\\{:([A-Za-z0-9_$]+)\\s+\\.\\.\\s+:([A-Za-z0-9_$]+)\\}\\s+:([A-Za-z0-9_$]+)\\s*$");
        Pattern newInstPat = Pattern.compile("^new-instance\\s+([vp]\\d+),");
        Pattern initPat = Pattern.compile("^invoke-direct\\s+\\{([vp]\\d+)(?:,|\\}).*-><init>\\(");
        Map<String, Integer> labels = new HashMap<>();
        int methodStart = 0;
        for (int i = 0; i <= lines.length; i++) {
            String line = i < lines.length ? lines[i].trim() : ".method";
            if (line.startsWith(".method")) {
                if (i > methodStart) {
                    checkMethodCatchBlocks(lines, methodStart, i, labels, catchPat, newInstPat, initPat, name);
                }
                methodStart = i;
                labels.clear();
            } else if (i < lines.length) {
                Matcher ld = LABEL_DEF.matcher(lines[i]);
                if (ld.matches()) labels.put(ld.group(1), i);
            }
        }
    }

    private static void checkMethodCatchBlocks(String[] lines, int start, int end,
                                               Map<String, Integer> labels,
                                               Pattern catchPat, Pattern newInstPat,
                                               Pattern initPat, String name) {
        for (int i = start; i < end; i++) {
            Matcher cm = catchPat.matcher(lines[i].trim());
            if (!cm.matches()) continue;
            Integer tryS = labels.get(cm.group(1));
            Integer tryE = labels.get(cm.group(2));
            Integer catchH = labels.get(cm.group(3));
            if (tryS == null || tryE == null || catchH == null || tryE < tryS) continue;
            Set<String> newInstRegs = new HashSet<>();
            Set<String> unsafeRegs = new HashSet<>();
            for (int k = tryS; k <= tryE && k < end; k++) {
                String t = lines[k].trim();
                Matcher nm = newInstPat.matcher(t);
                if (nm.find()) {
                    newInstRegs.add(nm.group(1));
                    continue;
                }
                Matcher im = initPat.matcher(t);
                if (im.find() && newInstRegs.contains(im.group(1))) {
                    unsafeRegs.add(im.group(1));
                }
            }
            if (unsafeRegs.isEmpty()) continue;
            Set<String> remaining = new HashSet<>(unsafeRegs);
            for (int k = catchH + 1; k < end && !remaining.isEmpty(); k++) {
                String t = lines[k].trim();
                if (t.isEmpty() || t.startsWith("#") || t.startsWith(":")) continue;
                if (t.startsWith(".end method") || t.startsWith("return") || t.startsWith("throw")) break;
                for (String reg : new ArrayList<>(remaining)) {
                    if (isRegReadBeforeOverwrite(t, reg)) {
                        fail(name + ":" + (k + 1) + " catch handler reads register " + reg
                                + " initialized inside try block (" + cm.group(1) + ".." + cm.group(2) + "): " + t);
                    }
                    String written = writtenReg(t);
                    if (reg.equals(written)) remaining.remove(reg);
                }
                if (t.startsWith("goto")) break;
            }
        }
    }

    private static String writtenReg(String t) {
        if (t.startsWith("move-exception") || t.startsWith("move ") || t.startsWith("move-object")
                || t.startsWith("move-wide") || t.startsWith("const") || t.startsWith("new-instance")
                || t.startsWith("new-array") || t.startsWith("sget") || t.startsWith("iget")
                || t.startsWith("aget")) {
            return firstReg(t);
        }
        return null;
    }

    private static boolean isRegReadBeforeOverwrite(String t, String reg) {
        String written = writtenReg(t);
        String[] parts = t.split("[,\\s\\{\\}]+");
        boolean skippedDest = written == null;
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i];
            if (!p.matches("[vp]\\d+")) continue;
            if (!skippedDest && p.equals(written)) {
                skippedDest = true;
                continue;
            }
            if (p.equals(reg)) return true;
        }
        return false;
    }

    private static void checkConstLiteral(String smali, String name, int lineNo, String line) {
        try {
            if (line.startsWith("const/4 ")) {
                long v = parseSmaliInt(line.substring(line.lastIndexOf(',') + 1).trim());
                if (v < -8 || v > 7) fail(name + ":" + lineNo + " const/4 out of range: " + line);
            } else if (line.startsWith("const/16 ")) {
                long v = parseSmaliInt(line.substring(line.lastIndexOf(',') + 1).trim());
                if (v < -32768 || v > 32767) fail(name + ":" + lineNo + " const/16 out of range: " + line);
            } else if (line.startsWith("const/high16 ")) {
                long v = parseSmaliInt(line.substring(line.lastIndexOf(',') + 1).trim());
                if ((v & 0xFFFFL) != 0) fail(name + ":" + lineNo + " const/high16 low bits set: " + line);
            }
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            fail(name + ":" + lineNo + " unparsable const literal: " + line);
        }
    }

    private static long parseSmaliInt(String lit) {
        lit = lit.trim();
        boolean neg = lit.startsWith("-");
        if (neg) lit = lit.substring(1);
        long v;
        if (lit.startsWith("0x") || lit.startsWith("0X")) v = Long.parseLong(lit.substring(2), 16);
        else v = Long.parseLong(lit);
        return neg ? -v : v;
    }

    private static int regType(Map<String, Integer> types, String reg) {
        Integer t = types.get(reg.trim());
        return t == null ? T_UNDEF : t;
    }

    private static String destReg(String line) {
        String[] parts = line.split("[,\\s]+");
        for (String p : parts) {
            if (p.matches("[vp]\\d+")) return p;
        }
        return null;
    }

    private static void trackConst(Map<String, Integer> types, String line) {
        String d = destReg(line);
        if (d == null) return;
        if (line.startsWith("const-string")) {
            types.put(d, T_REF);
            return;
        }
        if (line.startsWith("const-wide")) {
            types.put(d, T_LONG);
            int n = Integer.parseInt(d.substring(1));
            types.put("v" + (n + 1), T_LONG2);
            return;
        }
        long v = 0;
        try {
            v = parseSmaliInt(line.substring(line.lastIndexOf(',') + 1).trim());
        } catch (Exception ignored) {
        }
        if (v == 0) {
            types.put(d, T_ZERO);
            return;
        }
        if (line.startsWith("const/4 ") || line.startsWith("const/16 ")) {
            types.put(d, T_INT);
        } else if (line.startsWith("const/high16 ")) {
            types.put(d, T_FLOAT);
        } else {
            types.put(d, T_NUM);
        }
    }

    private static void trackMoveResult(Map<String, Integer> types, String line, String ret) {
        String d = destReg(line);
        if (d == null) return;
        if (line.startsWith("move-result-object")) {
            types.put(d, T_REF);
            return;
        }
        char c = ret.charAt(0);
        if (c == 'J' || c == 'D') {
            types.put(d, T_LONG);
            int n = Integer.parseInt(d.substring(1));
            types.put("v" + (n + 1), T_LONG2);
        } else if (c == 'F') {
            types.put(d, T_FLOAT);
        } else {
            types.put(d, T_INT);
        }
    }

    private static void checkInvokeTypes(String name, int lineNo, String line, String kind,
                                         String sig, List<String> regs, Map<String, Integer> types) {
        List<Integer> cats = paramCats(sig);
        int ri = kind.equals("static") ? 0 : 1;
        if (!kind.equals("static")) {
            checkNeed(name, lineNo, line, regs.get(0), regType(types, regs.get(0)), T_REF);
        }
        int ci = 0;
        while (ci < cats.size() && ri < regs.size()) {
            int cat = cats.get(ci);
            String reg = regs.get(ri);
            int t = regType(types, reg);
            if (cat == T_LONG) {
                if (t != T_LONG) {
                    fail(name + ":" + lineNo + " register " + reg + " is not a wide pair for " + line.trim());
                }
                if (ri + 1 >= regs.size()) {
                    fail(name + ":" + lineNo + " wide arg missing second register for " + line.trim());
                }
                int n = Integer.parseInt(reg.substring(1));
                String cont = regs.get(ri + 1).trim();
                if (!cont.equals("v" + (n + 1)) || regType(types, cont) != T_LONG2) {
                    fail(name + ":" + lineNo + " broken wide pair " + reg + "," + cont + " for " + line.trim());
                }
                ri += 2;
            } else if (cat == T_REF) {
                checkNeed(name, lineNo, line, reg, t, T_REF);
                ri++;
            } else if (cat == T_FLOAT) {
                checkNeed(name, lineNo, line, reg, t, T_FLOAT);
                ri++;
            } else {
                checkNeed(name, lineNo, line, reg, t, T_INT);
                ri++;
            }
            ci++;
        }
    }

    private static void trackOther(Map<String, Integer> types, String name, int lineNo, String line) {
        if (line.startsWith("move-exception")) {
            String d = firstReg(line);
            if (d != null) types.put(d, T_REF);
            return;
        }
        if (line.startsWith("move ")
                || line.startsWith("move-object") || line.startsWith("move-wide")) {
            String[] parts = line.split("[,\\s]+");
            List<String> regs = new ArrayList<>();
            for (String p : parts) {
                if (p.matches("[vp]\\d+")) regs.add(p);
            }
            if (regs.size() >= 2) types.put(regs.get(0), regType(types, regs.get(1)));
            return;
        }
        if (line.startsWith("new-instance ")) {
            String d = destReg(line);
            if (d != null) types.put(d, T_REF);
            return;
        }
        if (line.startsWith("new-array ")) {
            String[] parts = line.split("[,\\s]+");
            List<String> regs = new ArrayList<>();
            for (String p : parts) {
                if (p.matches("[vp]\\d+")) regs.add(p);
            }
            if (regs.size() >= 2) {
                checkNeed(name, lineNo, line, regs.get(1), regType(types, regs.get(1)), T_INT);
                types.put(regs.get(0), T_REF);
            }
            return;
        }
        if (line.startsWith("check-cast ")) {
            String d = destReg(line);
            if (d != null) {
                checkNeed(name, lineNo, line, d, regType(types, d), T_REF);
                types.put(d, T_REF);
            }
            return;
        }
        if (line.startsWith("instance-of ")) {
            String[] parts = line.split("[,\\s]+");
            List<String> regs = new ArrayList<>();
            for (String p : parts) {
                if (p.matches("[vp]\\d+")) regs.add(p);
            }
            if (regs.size() >= 2) {
                checkNeed(name, lineNo, line, regs.get(1), regType(types, regs.get(1)), T_REF);
                types.put(regs.get(0), T_INT);
            }
            return;
        }
        if (line.startsWith("array-length ")) {
            String[] parts = line.split("[,\\s]+");
            List<String> regs = new ArrayList<>();
            for (String p : parts) {
                if (p.matches("[vp]\\d+")) regs.add(p);
            }
            if (regs.size() >= 2) {
                checkNeed(name, lineNo, line, regs.get(1), regType(types, regs.get(1)), T_REF);
                types.put(regs.get(0), T_INT);
            }
            return;
        }
        if (line.startsWith("aget-object ")) {
            String[] parts = line.split("[,\\s]+");
            List<String> regs = new ArrayList<>();
            for (String p : parts) {
                if (p.matches("[vp]\\d+")) regs.add(p);
            }
            if (regs.size() >= 3) {
                checkNeed(name, lineNo, line, regs.get(1), regType(types, regs.get(1)), T_REF);
                checkNeed(name, lineNo, line, regs.get(2), regType(types, regs.get(2)), T_INT);
                types.put(regs.get(0), T_REF);
            }
            return;
        }
        if (line.startsWith("aget ") || line.startsWith("aget-byte ")
                || line.startsWith("aget-boolean ") || line.startsWith("aget-char ") || line.startsWith("aget-short ")) {
            String[] parts = line.split("[,\\s]+");
            List<String> regs = new ArrayList<>();
            for (String p : parts) {
                if (p.matches("[vp]\\d+")) regs.add(p);
            }
            if (regs.size() >= 3) {
                checkNeed(name, lineNo, line, regs.get(1), regType(types, regs.get(1)), T_REF);
                checkNeed(name, lineNo, line, regs.get(2), regType(types, regs.get(2)), T_INT);
                types.put(regs.get(0), line.startsWith("aget ") ? T_NUM : T_INT);
            }
            return;
        }
        if (line.startsWith("aput-object ")) {
            String[] parts = line.split("[,\\s]+");
            List<String> regs = new ArrayList<>();
            for (String p : parts) {
                if (p.matches("[vp]\\d+")) regs.add(p);
            }
            if (regs.size() >= 3) {
                checkNeed(name, lineNo, line, regs.get(0), regType(types, regs.get(0)), T_REF);
                checkNeed(name, lineNo, line, regs.get(1), regType(types, regs.get(1)), T_REF);
                checkNeed(name, lineNo, line, regs.get(2), regType(types, regs.get(2)), T_INT);
            }
            return;
        }
        if (line.startsWith("aput ") || line.startsWith("aput-byte ")
                || line.startsWith("aput-boolean ") || line.startsWith("aput-char ") || line.startsWith("aput-short ")) {
            String[] parts = line.split("[,\\s]+");
            List<String> regs = new ArrayList<>();
            for (String p : parts) {
                if (p.matches("[vp]\\d+")) regs.add(p);
            }
            if (regs.size() >= 3) {
                checkNeed(name, lineNo, line, regs.get(1), regType(types, regs.get(1)), T_REF);
                checkNeed(name, lineNo, line, regs.get(2), regType(types, regs.get(2)), T_INT);
            }
            return;
        }
        if (line.startsWith("iget-object ") || line.startsWith("sget-object ")) {
            String d = destReg(line);
            if (d != null) types.put(d, T_REF);
            return;
        }
        if (line.startsWith("iget-wide ") || line.startsWith("sget-wide ")) {
            String d = destReg(line);
            if (d != null) {
                types.put(d, T_LONG);
                types.put("v" + (Integer.parseInt(d.substring(1)) + 1), T_LONG2);
            }
            return;
        }
        if (line.startsWith("iget ") || line.startsWith("sget ")) {
            String d = destReg(line);
            if (d != null) types.put(d, fieldNeed(line));
            return;
        }
        if (line.startsWith("iget-") || line.startsWith("sget-")) {
            String d = destReg(line);
            if (d != null) types.put(d, T_INT);
            return;
        }
        if (line.startsWith("iput-object ") || line.startsWith("sput-object ")) {
            String src = firstReg(line);
            if (src != null) checkNeed(name, lineNo, line, src, regType(types, src), T_REF);
            return;
        }
        if (line.startsWith("iput-wide ") || line.startsWith("sput-wide ")) {
            String src = firstReg(line);
            if (src != null && regType(types, src) != T_LONG) {
                fail(name + ":" + lineNo + " register " + src + " is not wide for " + line.trim());
            }
            return;
        }
        if (line.startsWith("iput-boolean ") || line.startsWith("sput-boolean ")) {
            String src = firstReg(line);
            if (src != null) checkNeed(name, lineNo, line, src, regType(types, src), T_INT);
            return;
        }
        if (line.startsWith("iput ") || line.startsWith("sput ")) {
            String src = firstReg(line);
            if (src != null) {
                int need = fieldNeed(line);
                if (need == T_REF) checkNeed(name, lineNo, line, src, regType(types, src), T_REF);
                else if (need == T_FLOAT) checkNeed(name, lineNo, line, src, regType(types, src), T_FLOAT);
                else checkNeed(name, lineNo, line, src, regType(types, src), T_INT);
            }
            return;
        }
        if (line.startsWith("return-object ")) {
            String src = firstReg(line);
            if (src != null) checkNeed(name, lineNo, line, src, regType(types, src), T_REF);
            return;
        }
        String op = line.split("\\s+")[0];
        if (op.equals("int-to-float")) {
            arithOp(types, name, lineNo, line, T_FLOAT, T_INT);
        } else if (op.equals("float-to-int")) {
            arithOp(types, name, lineNo, line, T_INT, T_FLOAT);
        } else if (op.equals("int-to-long")) {
            arithWide(types, name, lineNo, line);
        } else if (op.endsWith("-float")) {
            arithOp(types, name, lineNo, line, T_FLOAT, T_FLOAT);
        } else if (op.contains("-int")) {
            arithOp(types, name, lineNo, line, T_INT, T_INT);
        }
    }

    private static String firstReg(String line) {
        String[] parts = line.split("[,\\s]+");
        for (String p : parts) {
            if (p.matches("[vp]\\d+")) return p;
        }
        return null;
    }

    private static String secondReg(String line) {
        String[] parts = line.split("[,\\s]+");
        List<String> regs = new ArrayList<>();
        for (String p : parts) {
            if (p.matches("[vp]\\d+")) regs.add(p);
        }
        return regs.size() >= 2 ? regs.get(1) : null;
    }

    private static void arithOp(Map<String, Integer> types, String name, int lineNo, String line,
                                int destType, int srcNeed) {
        String[] parts = line.split("[,\\s]+");
        List<String> regs = new ArrayList<>();
        for (String p : parts) {
            if (p.matches("[vp]\\d+")) regs.add(p);
        }
        if (regs.isEmpty()) return;
        for (int i = 1; i < regs.size(); i++) {
            if (srcNeed == T_FLOAT) checkNeed(name, lineNo, line, regs.get(i), regType(types, regs.get(i)), T_FLOAT);
            else checkNeed(name, lineNo, line, regs.get(i), regType(types, regs.get(i)), T_INT);
        }
        types.put(regs.get(0), destType);
    }

    private static void arithWide(Map<String, Integer> types, String name, int lineNo, String line) {
        String[] parts = line.split("[,\\s]+");
        List<String> regs = new ArrayList<>();
        for (String p : parts) {
            if (p.matches("[vp]\\d+")) regs.add(p);
        }
        if (regs.isEmpty()) return;
        if (regs.size() >= 2) {
            checkNeed(name, lineNo, line, regs.get(1), regType(types, regs.get(1)), T_INT);
        }
        types.put(regs.get(0), T_LONG);
        int n = Integer.parseInt(regs.get(0).substring(1));
        types.put("v" + (n + 1), T_LONG2);
    }

    private static List<String> expandRegs(String regs, String name, int lineNo, String line) {
        List<String> out = new ArrayList<>();
        if (regs.isEmpty()) return out;
        Matcher range = Pattern.compile("v(\\d+) \\.\\. v(\\d+)").matcher(regs);
        if (range.find()) {
            int from = Integer.parseInt(range.group(1));
            int to = Integer.parseInt(range.group(2));
            if (to < from) fail(name + ":" + lineNo + " reversed range: " + line);
            for (int i = from; i <= to; i++) out.add("v" + i);
            return out;
        }
        for (String r : regs.split(",")) out.add(r.trim());
        return out;
    }

    private static int countSlots(String params) {
        int slots = 0;
        for (int i = 0; i < params.length(); i++) {
            char c = params.charAt(i);
            if (c == 'J' || c == 'D') {
                slots += 2;
            } else if (c == 'L') {
                slots += 1;
                while (i < params.length() && params.charAt(i) != ';') i++;
            } else if (c == '[') {
                slots += 1;
                while (i + 1 < params.length() && params.charAt(i + 1) == '[') i++;
                if (i + 1 < params.length() && params.charAt(i + 1) == 'L') {
                    do i++;
                    while (i < params.length() && params.charAt(i) != ';');
                } else {
                    i++;
                }
            } else {
                slots += 1;
            }
        }
        return slots;
    }
}
