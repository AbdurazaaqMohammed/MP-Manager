package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayDialogSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayToastSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayWidgetSpec;

import java.util.ArrayList;
import java.util.List;

/** Static conversion and copy helpers for overlay widget and profile spec types. */
public class ApkOverlayToolsConversion {
    public static void pasteStyle(OverlayInjectorUtil.AdvWidget dst,
                                   OverlayInjectorUtil.AdvWidget src) {
        if (dst == null || src == null) return;
        dst.text = src.text;
        dst.textSizeSp = src.textSizeSp;
        dst.textColor = src.textColor;
        dst.fontStyle = src.fontStyle;
        dst.font = src.font;
        dst.fontPath = src.fontPath;
        dst.imageB64 = src.imageB64;
        dst.btnAction = src.btnAction;
        dst.url = src.url;
        dst.btnBg = src.btnBg;
        dst.btnBg2 = src.btnBg2;
        dst.btnCornerRadiusDp = src.btnCornerRadiusDp;
        dst.btnBorderWidthDp = src.btnBorderWidthDp;
        dst.btnBorderColor = src.btnBorderColor;
        dst.btnPaddingDp = src.btnPaddingDp;
        dst.btnAnim = src.btnAnim;
        dst.btnAnimColors = src.btnAnimColors == null ? null
                : new ArrayList<>(src.btnAnimColors);
        dst.btnAnimSpeedMs = src.btnAnimSpeedMs;
        dst.btnAnimRainbow = src.btnAnimRainbow;
    }

    public static OverlayInjectorUtil.AdvWidget copyAdvWidget(OverlayInjectorUtil.AdvWidget w) {
        if (w == null) return null;
        return toAdvWidget(ServiceLocator.get().apkToolsOverlayInjector().copyWidget(toWidgetSpec(w)));
    }

    public static OverlayToastSpec toToastSpec(OverlayInjectorUtil.ToastOptions s) {
        if (s == null) return null;
        return new OverlayToastSpec(s.message, s.longDuration, s.gravity, s.xOffset, s.yOffset,
                s.html, s.base64, s.hookMethod, s.protectCode);
    }

    public static OverlayInjectorUtil.ToastOptions toToastOptions(OverlayToastSpec s) {
        if (s == null) return null;
        OverlayInjectorUtil.ToastOptions o = new OverlayInjectorUtil.ToastOptions();
        o.message = s.message();
        o.longDuration = s.longDuration();
        o.gravity = s.gravity();
        o.xOffset = s.xOffset();
        o.yOffset = s.yOffset();
        o.html = s.html();
        o.base64 = s.base64();
        o.hookMethod = s.hookMethod();
        o.protectCode = s.protectCode();
        return o;
    }

    public static OverlayWidgetSpec toWidgetSpec(OverlayInjectorUtil.AdvWidget s) {
        if (s == null) return null;
        return new OverlayWidgetSpec(s.kind, s.text, s.textSizeSp, s.textColor, s.fontStyle,
                s.font, s.fontPath, s.imageB64, s.btnAction, s.url, s.btnBg, s.btnBg2,
                s.btnCornerRadiusDp, s.btnBorderWidthDp, s.btnBorderColor, s.btnPaddingDp,
                s.btnAnim, s.btnAnimColors, s.btnAnimSpeedMs, s.btnAnimRainbow, s.leftDp, s.topDp);
    }

    public static OverlayInjectorUtil.AdvWidget toAdvWidget(OverlayWidgetSpec s) {
        if (s == null) return null;
        OverlayInjectorUtil.AdvWidget o = new OverlayInjectorUtil.AdvWidget();
        o.kind = s.kind();
        o.text = s.text();
        o.textSizeSp = s.textSizeSp();
        o.textColor = s.textColor();
        o.fontStyle = s.fontStyle();
        o.font = s.font();
        o.fontPath = s.fontPath();
        o.imageB64 = s.imageB64();
        o.btnAction = s.btnAction();
        o.url = s.url();
        o.btnBg = s.btnBg();
        o.btnBg2 = s.btnBg2();
        o.btnCornerRadiusDp = s.btnCornerRadiusDp();
        o.btnBorderWidthDp = s.btnBorderWidthDp();
        o.btnBorderColor = s.btnBorderColor();
        o.btnPaddingDp = s.btnPaddingDp();
        o.btnAnim = s.btnAnim();
        o.btnAnimColors = s.btnAnimColors() == null ? null : new ArrayList<>(s.btnAnimColors());
        o.btnAnimSpeedMs = s.btnAnimSpeedMs();
        o.btnAnimRainbow = s.btnAnimRainbow();
        o.leftDp = s.leftDp();
        o.topDp = s.topDp();
        return o;
    }

    public static OverlayDialogSpec toDialogSpec(OverlayInjectorUtil.DialogOptions s) {
        if (s == null) return null;
        List<OverlayWidgetSpec> widgets = null;
        if (s.widgets != null) {
            widgets = new ArrayList<>();
            for (OverlayInjectorUtil.AdvWidget w : s.widgets) widgets.add(toWidgetSpec(w));
        }
        return new OverlayDialogSpec(s.title, s.message, s.positive, s.negative, s.neutral,
                s.positiveUrl, s.negativeUrl, s.neutralUrl, s.cancelable, s.html, s.base64,
                s.dontShowAgain, s.showOnce, s.draggable, s.imageBase64, s.videoPath, s.audioPath,
                s.audioLoop, s.bgEnabled, s.bgColor1, s.bgColor2, s.bgGradient, s.bgOrientation,
                s.cornerRadiusDp, s.borderWidthDp, s.borderColor, s.animBorder, s.animColorA,
                s.animColorB, s.animExtraColors, s.rainbowAnim, s.animSpeedMs, s.titleColor,
                s.msgColor, s.btnColor, s.advanced, s.dlgFont, s.dlgFontPath, widgets,
                s.countdown, s.countdownSeconds, s.hookMethod, s.protectCode);
    }

    public static OverlayInjectorUtil.DialogOptions toDialogOptions(OverlayDialogSpec s) {
        if (s == null) return null;
        OverlayInjectorUtil.DialogOptions o = new OverlayInjectorUtil.DialogOptions();
        o.title = s.title();
        o.message = s.message();
        o.positive = s.positive();
        o.negative = s.negative();
        o.neutral = s.neutral();
        o.positiveUrl = s.positiveUrl();
        o.negativeUrl = s.negativeUrl();
        o.neutralUrl = s.neutralUrl();
        o.cancelable = s.cancelable();
        o.html = s.html();
        o.base64 = s.base64();
        o.dontShowAgain = s.dontShowAgain();
        o.showOnce = s.showOnce();
        o.draggable = s.draggable();
        o.imageBase64 = s.imageBase64();
        o.videoPath = s.videoPath();
        o.audioPath = s.audioPath();
        o.audioLoop = s.audioLoop();
        o.bgEnabled = s.bgEnabled();
        o.bgColor1 = s.bgColor1();
        o.bgColor2 = s.bgColor2();
        o.bgGradient = s.bgGradient();
        o.bgOrientation = s.bgOrientation();
        o.cornerRadiusDp = s.cornerRadiusDp();
        o.borderWidthDp = s.borderWidthDp();
        o.borderColor = s.borderColor();
        o.animBorder = s.animBorder();
        o.animColorA = s.animColorA();
        o.animColorB = s.animColorB();
        o.animExtraColors = s.animExtraColors() == null ? null : new ArrayList<>(s.animExtraColors());
        o.rainbowAnim = s.rainbowAnim();
        o.animSpeedMs = s.animSpeedMs();
        o.titleColor = s.titleColor();
        o.msgColor = s.msgColor();
        o.btnColor = s.btnColor();
        o.advanced = s.advanced();
        o.dlgFont = s.dlgFont();
        o.dlgFontPath = s.dlgFontPath();
        if (s.widgets() == null) {
            o.widgets = null;
        } else {
            List<OverlayInjectorUtil.AdvWidget> list = new ArrayList<>();
            for (OverlayWidgetSpec item : s.widgets()) list.add(toAdvWidget(item));
            o.widgets = list;
        }
        o.countdown = s.countdown();
        o.countdownSeconds = s.countdownSeconds();
        o.hookMethod = s.hookMethod();
        o.protectCode = s.protectCode();
        return o;
    }
}
