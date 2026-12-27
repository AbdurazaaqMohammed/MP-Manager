package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable options for injecting an overlay dialog.
 */
public record OverlayDialogSpec(
        String title,
        String message,
        String positive,
        String negative,
        String neutral,
        String positiveUrl,
        String negativeUrl,
        String neutralUrl,
        boolean cancelable,
        boolean html,
        boolean base64,
        boolean dontShowAgain,
        boolean showOnce,
        boolean draggable,
        String imageBase64,
        String videoPath,
        String audioPath,
        boolean audioLoop,
        boolean bgEnabled,
        int bgColor1,
        int bgColor2,
        boolean bgGradient,
        int bgOrientation,
        float cornerRadiusDp,
        float borderWidthDp,
        int borderColor,
        boolean animBorder,
        int animColorA,
        int animColorB,
        List<Integer> animExtraColors,
        boolean rainbowAnim,
        int animSpeedMs,
        int titleColor,
        int msgColor,
        int btnColor,
        boolean advanced,
        String dlgFont,
        String dlgFontPath,
        List<OverlayWidgetSpec> widgets,
        boolean countdown,
        int countdownSeconds,
        String hookMethod,
        boolean protectCode) {
    public OverlayDialogSpec {
        if (animExtraColors != null) {
            animExtraColors = Collections.unmodifiableList(new ArrayList<>(animExtraColors));
        }
        if (widgets != null) {
            widgets = Collections.unmodifiableList(new ArrayList<>(widgets));
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static final class Builder {
        private String title = "";
        private String message = "";
        private String positive = "OK";
        private String negative = "";
        private String neutral = "";
        private String positiveUrl = null;
        private String negativeUrl = null;
        private String neutralUrl = null;
        private boolean cancelable = true;
        private boolean html = false;
        private boolean base64 = false;
        private boolean dontShowAgain = false;
        private boolean showOnce = false;
        private boolean draggable = false;
        private String imageBase64 = null;
        private String videoPath = null;
        private String audioPath = null;
        private boolean audioLoop = false;
        private boolean bgEnabled = false;
        private int bgColor1 = -1;
        private int bgColor2 = 0;
        private boolean bgGradient = false;
        private int bgOrientation = 0;
        private float cornerRadiusDp = 0f;
        private float borderWidthDp = 0f;
        private int borderColor = -1;
        private boolean animBorder = false;
        private int animColorA = -1;
        private int animColorB = -1;
        private List<Integer> animExtraColors = null;
        private boolean rainbowAnim = false;
        private int animSpeedMs = 2500;
        private int titleColor = 0;
        private int msgColor = 0;
        private int btnColor = 0;
        private boolean advanced = false;
        private String dlgFont = "";
        private String dlgFontPath = "";
        private List<OverlayWidgetSpec> widgets = null;
        private boolean countdown = false;
        private int countdownSeconds = 3;
        private String hookMethod = "onCreate";
        private boolean protectCode = false;

        private Builder() {
        }

        private Builder(OverlayDialogSpec base) {
            this.title = base.title;
            this.message = base.message;
            this.positive = base.positive;
            this.negative = base.negative;
            this.neutral = base.neutral;
            this.positiveUrl = base.positiveUrl;
            this.negativeUrl = base.negativeUrl;
            this.neutralUrl = base.neutralUrl;
            this.cancelable = base.cancelable;
            this.html = base.html;
            this.base64 = base.base64;
            this.dontShowAgain = base.dontShowAgain;
            this.showOnce = base.showOnce;
            this.draggable = base.draggable;
            this.imageBase64 = base.imageBase64;
            this.videoPath = base.videoPath;
            this.audioPath = base.audioPath;
            this.audioLoop = base.audioLoop;
            this.bgEnabled = base.bgEnabled;
            this.bgColor1 = base.bgColor1;
            this.bgColor2 = base.bgColor2;
            this.bgGradient = base.bgGradient;
            this.bgOrientation = base.bgOrientation;
            this.cornerRadiusDp = base.cornerRadiusDp;
            this.borderWidthDp = base.borderWidthDp;
            this.borderColor = base.borderColor;
            this.animBorder = base.animBorder;
            this.animColorA = base.animColorA;
            this.animColorB = base.animColorB;
            this.animExtraColors = base.animExtraColors;
            this.rainbowAnim = base.rainbowAnim;
            this.animSpeedMs = base.animSpeedMs;
            this.titleColor = base.titleColor;
            this.msgColor = base.msgColor;
            this.btnColor = base.btnColor;
            this.advanced = base.advanced;
            this.dlgFont = base.dlgFont;
            this.dlgFontPath = base.dlgFontPath;
            this.widgets = base.widgets;
            this.countdown = base.countdown;
            this.countdownSeconds = base.countdownSeconds;
            this.hookMethod = base.hookMethod;
            this.protectCode = base.protectCode;
        }

        public Builder title(String value) {
            this.title = value;
            return this;
        }

        public Builder message(String value) {
            this.message = value;
            return this;
        }

        public Builder positive(String value) {
            this.positive = value;
            return this;
        }

        public Builder negative(String value) {
            this.negative = value;
            return this;
        }

        public Builder neutral(String value) {
            this.neutral = value;
            return this;
        }

        public Builder positiveUrl(String value) {
            this.positiveUrl = value;
            return this;
        }

        public Builder negativeUrl(String value) {
            this.negativeUrl = value;
            return this;
        }

        public Builder neutralUrl(String value) {
            this.neutralUrl = value;
            return this;
        }

        public Builder cancelable(boolean value) {
            this.cancelable = value;
            return this;
        }

        public Builder html(boolean value) {
            this.html = value;
            return this;
        }

        public Builder base64(boolean value) {
            this.base64 = value;
            return this;
        }

        public Builder dontShowAgain(boolean value) {
            this.dontShowAgain = value;
            return this;
        }

        public Builder showOnce(boolean value) {
            this.showOnce = value;
            return this;
        }

        public Builder draggable(boolean value) {
            this.draggable = value;
            return this;
        }

        public Builder imageBase64(String value) {
            this.imageBase64 = value;
            return this;
        }

        public Builder videoPath(String value) {
            this.videoPath = value;
            return this;
        }

        public Builder audioPath(String value) {
            this.audioPath = value;
            return this;
        }

        public Builder audioLoop(boolean value) {
            this.audioLoop = value;
            return this;
        }

        public Builder bgEnabled(boolean value) {
            this.bgEnabled = value;
            return this;
        }

        public Builder bgColor1(int value) {
            this.bgColor1 = value;
            return this;
        }

        public Builder bgColor2(int value) {
            this.bgColor2 = value;
            return this;
        }

        public Builder bgGradient(boolean value) {
            this.bgGradient = value;
            return this;
        }

        public Builder bgOrientation(int value) {
            this.bgOrientation = value;
            return this;
        }

        public Builder cornerRadiusDp(float value) {
            this.cornerRadiusDp = value;
            return this;
        }

        public Builder borderWidthDp(float value) {
            this.borderWidthDp = value;
            return this;
        }

        public Builder borderColor(int value) {
            this.borderColor = value;
            return this;
        }

        public Builder animBorder(boolean value) {
            this.animBorder = value;
            return this;
        }

        public Builder animColorA(int value) {
            this.animColorA = value;
            return this;
        }

        public Builder animColorB(int value) {
            this.animColorB = value;
            return this;
        }

        public Builder animExtraColors(List<Integer> value) {
            this.animExtraColors = value;
            return this;
        }

        public Builder rainbowAnim(boolean value) {
            this.rainbowAnim = value;
            return this;
        }

        public Builder animSpeedMs(int value) {
            this.animSpeedMs = value;
            return this;
        }

        public Builder titleColor(int value) {
            this.titleColor = value;
            return this;
        }

        public Builder msgColor(int value) {
            this.msgColor = value;
            return this;
        }

        public Builder btnColor(int value) {
            this.btnColor = value;
            return this;
        }

        public Builder advanced(boolean value) {
            this.advanced = value;
            return this;
        }

        public Builder dlgFont(String value) {
            this.dlgFont = value;
            return this;
        }

        public Builder dlgFontPath(String value) {
            this.dlgFontPath = value;
            return this;
        }

        public Builder widgets(List<OverlayWidgetSpec> value) {
            this.widgets = value;
            return this;
        }

        public Builder countdown(boolean value) {
            this.countdown = value;
            return this;
        }

        public Builder countdownSeconds(int value) {
            this.countdownSeconds = value;
            return this;
        }

        public Builder hookMethod(String value) {
            this.hookMethod = value;
            return this;
        }

        public Builder protectCode(boolean value) {
            this.protectCode = value;
            return this;
        }

        public OverlayDialogSpec build() {
            return new OverlayDialogSpec(title, message, positive, negative, neutral, positiveUrl, negativeUrl, neutralUrl, cancelable, html, base64, dontShowAgain, showOnce, draggable, imageBase64, videoPath, audioPath, audioLoop, bgEnabled, bgColor1, bgColor2, bgGradient, bgOrientation, cornerRadiusDp, borderWidthDp, borderColor, animBorder, animColorA, animColorB, animExtraColors, rainbowAnim, animSpeedMs, titleColor, msgColor, btnColor, advanced, dlgFont, dlgFontPath, widgets, countdown, countdownSeconds, hookMethod, protectCode);
        }
    }
}
