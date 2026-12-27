package io.github.abdurazaaqmohammed.data.apk.tools;

import io.github.abdurazaaqmohammed.feature.apk.OverlayInjectorUtil;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayDialogSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayToastSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayWidgetSpec;
import java.util.ArrayList;
import java.util.List;

/** Converts immutable domain overlay specs to and from engine option beans. */
final class OverlaySpecMapper {

    private OverlaySpecMapper() {
    }

    static OverlayInjectorUtil.ToastOptions toToast(OverlayToastSpec s) {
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

    static OverlayToastSpec fromToast(OverlayInjectorUtil.ToastOptions s) {
        if (s == null) return null;
        return new OverlayToastSpec(s.message, s.longDuration, s.gravity, s.xOffset, s.yOffset, s.html, s.base64, s.hookMethod, s.protectCode);
    }

    static OverlayInjectorUtil.AdvWidget toWidget(OverlayWidgetSpec s) {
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

    static OverlayWidgetSpec fromWidget(OverlayInjectorUtil.AdvWidget s) {
        if (s == null) return null;
        return new OverlayWidgetSpec(s.kind, s.text, s.textSizeSp, s.textColor, s.fontStyle, s.font, s.fontPath, s.imageB64, s.btnAction, s.url, s.btnBg, s.btnBg2, s.btnCornerRadiusDp, s.btnBorderWidthDp, s.btnBorderColor, s.btnPaddingDp, s.btnAnim, s.btnAnimColors, s.btnAnimSpeedMs, s.btnAnimRainbow, s.leftDp, s.topDp);
    }

    static OverlayInjectorUtil.DialogOptions toDialog(OverlayDialogSpec s) {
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
            for (OverlayWidgetSpec item : s.widgets()) list.add(toWidget(item));
            o.widgets = list;
        }
        o.countdown = s.countdown();
        o.countdownSeconds = s.countdownSeconds();
        o.hookMethod = s.hookMethod();
        o.protectCode = s.protectCode();
        return o;
    }

    static OverlayDialogSpec fromDialog(OverlayInjectorUtil.DialogOptions s) {
        if (s == null) return null;
        return new OverlayDialogSpec(
                s.title,
                s.message,
                s.positive,
                s.negative,
                s.neutral,
                s.positiveUrl,
                s.negativeUrl,
                s.neutralUrl,
                s.cancelable,
                s.html,
                s.base64,
                s.dontShowAgain,
                s.showOnce,
                s.draggable,
                s.imageBase64,
                s.videoPath,
                s.audioPath,
                s.audioLoop,
                s.bgEnabled,
                s.bgColor1,
                s.bgColor2,
                s.bgGradient,
                s.bgOrientation,
                s.cornerRadiusDp,
                s.borderWidthDp,
                s.borderColor,
                s.animBorder,
                s.animColorA,
                s.animColorB,
                s.animExtraColors,
                s.rainbowAnim,
                s.animSpeedMs,
                s.titleColor,
                s.msgColor,
                s.btnColor,
                s.advanced,
                s.dlgFont,
                s.dlgFontPath,
                fromWidgets(s.widgets),
                s.countdown,
                s.countdownSeconds,
                s.hookMethod,
                s.protectCode
        );
    }

    private static List<OverlayWidgetSpec> fromWidgets(List<OverlayInjectorUtil.AdvWidget> src) {
        if (src == null) return null;
        List<OverlayWidgetSpec> out = new ArrayList<>();
        for (OverlayInjectorUtil.AdvWidget item : src) out.add(fromWidget(item));
        return out;
    }
}
