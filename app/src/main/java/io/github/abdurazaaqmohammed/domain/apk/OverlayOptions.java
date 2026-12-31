package io.github.abdurazaaqmohammed.domain.apk;

import java.util.ArrayList;
import java.util.List;

/**
 * Overlay option model and widget copy helper.
 * Moved verbatim from feature/apk/OverlayInjectorUtil.java:50-57 (SE-1a row 1),
 * :59-140 (row 2), :142-168 (row 3).
 */
public class OverlayOptions {

    public static final String TOAST_HELPER = "showMPManagerToast";
    public static final String DIALOG_HELPER = "showMPManagerDialog";
    public static final String DONTSHOW_KEY = "mpmanager_overlay_dontshow";
    public static final String SHOWONCE_KEY = "mpmanager_overlay_shown_once";
    public static final String VIDEO_ASSET_NAME = "mpvid.mp4";
    public static final long MAX_VIDEO_BYTES = 25L * 1024L * 1024L;
    public static final String AUDIO_ASSET_NAME = "mpaud.mp3";
    public static final long MAX_AUDIO_BYTES = 10L * 1024L * 1024L;

    public static class ToastOptions {
        public String message = "";
        public boolean longDuration = true;
        public int gravity = -1;
        public int xOffset;
        public int yOffset;
        public boolean html;
        public boolean base64;
        public String hookMethod = "onCreate";
        public boolean protectCode;
    }

    public static class AdvWidget {
        public String kind = "text";
        public String text = "";
        public float textSizeSp = 16f;
        public int textColor;
        public int fontStyle;
        public String font = "";
        public String fontPath = "";
        public String imageB64 = "";
        public String btnAction = "Dismiss";
        public String url = "";
        public int btnBg;
        public int btnBg2;
        public float btnCornerRadiusDp;
        public float btnBorderWidthDp;
        public int btnBorderColor = -1;
        public int btnPaddingDp;
        public boolean btnAnim;
        public List<Integer> btnAnimColors;
        public int btnAnimSpeedMs;
        public boolean btnAnimRainbow;
        public int leftDp;
        public int topDp;
    }

    public static class DialogOptions {
        public String title = "";
        public String message = "";
        public String positive = "OK";
        public String negative = "";
        public String neutral = "";
        public String positiveUrl;
        public String negativeUrl;
        public String neutralUrl;
        public boolean cancelable = true;
        public boolean html;
        public boolean base64;
        public boolean dontShowAgain;
        public boolean showOnce;
        public boolean draggable;
        public String imageBase64;
        public String videoPath;
        public String audioPath;
        public boolean audioLoop;
        public boolean bgEnabled;
        public int bgColor1 = -1;
        public int bgColor2;
        public boolean bgGradient;
        public int bgOrientation;
        public float cornerRadiusDp;
        public float borderWidthDp;
        public int borderColor = -1;
        public boolean animBorder;
        public int animColorA = -1;
        public int animColorB = -1;
        public List<Integer> animExtraColors;
        public boolean rainbowAnim;
        public int animSpeedMs = 2500;
        public int titleColor;
        public int msgColor;
        public int btnColor;
        public boolean advanced;
        public String dlgFont = "";
        public String dlgFontPath = "";
        public List<AdvWidget> widgets;
        public boolean countdown;
        public int countdownSeconds = 3;
        public String hookMethod = "onCreate";
        public boolean protectCode;
    }

    public static AdvWidget copyWidget(AdvWidget w) {
        if (w == null) return null;
        AdvWidget c = new AdvWidget();
        c.kind = w.kind;
        c.text = w.text;
        c.textSizeSp = w.textSizeSp;
        c.textColor = w.textColor;
        c.fontStyle = w.fontStyle;
        c.font = w.font;
        c.fontPath = w.fontPath;
        c.imageB64 = w.imageB64;
        c.btnAction = w.btnAction;
        c.url = w.url;
        c.btnBg = w.btnBg;
        c.btnBg2 = w.btnBg2;
        c.btnCornerRadiusDp = w.btnCornerRadiusDp;
        c.btnBorderWidthDp = w.btnBorderWidthDp;
        c.btnBorderColor = w.btnBorderColor;
        c.btnPaddingDp = w.btnPaddingDp;
        c.btnAnim = w.btnAnim;
        c.btnAnimColors = w.btnAnimColors == null ? null : new ArrayList<>(w.btnAnimColors);
        c.btnAnimSpeedMs = w.btnAnimSpeedMs;
        c.btnAnimRainbow = w.btnAnimRainbow;
        c.leftDp = w.leftDp;
        c.topDp = w.topDp;
        return c;
    }
}