package io.github.abdurazaaqmohammed.ui.apk;

import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsApkTools;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkOverlayInjector;
import io.github.abdurazaaqmohammed.feature.apk.ApkOverlayToolsConversion;

/** Overlay option collection and application extracted from ApkOverlayTools (W-13 pass 3). */
final class ApkOverlayOptionsOps {

    private final ApkOverlayTools shell;
    private final ApkOverlayTools.Host host;

    ApkOverlayOptionsOps(ApkOverlayTools shell) {
        this.shell = shell;
        this.host = shell.host;
    }

    private void feedback(CharSequence message) {
        shell.feedback(message);
    }

    private void feedback(int resId) {
        shell.feedback(resId);
    }
    OverlayOptions.DialogOptions collectDialog(OverlayForm f) {
        OverlayOptions.DialogOptions dlg = new OverlayOptions.DialogOptions();
        dlg.title = OverlayForm.textOf(f.titleInput);
        dlg.message = OverlayForm.textOf(f.msgInput);
        dlg.positive = f.posBox.getVisibility() == View.VISIBLE ? OverlayForm.textOf(f.posInput).trim() : "";
        dlg.negative = f.negBox.getVisibility() == View.VISIBLE ? OverlayForm.textOf(f.negInput).trim() : "";
        dlg.neutral = f.neuBox.getVisibility() == View.VISIBLE ? OverlayForm.textOf(f.neuInput).trim() : "";
        boolean[] badUrl = new boolean[1];
        dlg.positiveUrl = f.posBox.getVisibility() == View.VISIBLE ? shell.actionUrl(f.posAction, f.posUrl, badUrl) : null;
        dlg.negativeUrl = f.negBox.getVisibility() == View.VISIBLE ? shell.actionUrl(f.negAction, f.negUrl, badUrl) : null;
        dlg.neutralUrl = f.neuBox.getVisibility() == View.VISIBLE ? shell.actionUrl(f.neuAction, f.neuUrl, badUrl) : null;
        if (badUrl[0]) return null;
        dlg.cancelable = f.cancelSwitch.isChecked();
        dlg.countdown = f.countdownSwitch != null && f.countdownSwitch.isChecked();
        dlg.countdownSeconds = Math.max(1, Math.min(300, ApkOverlayTools.parseIntSafe(OverlayForm.textOf(f.countdownSecInput), 3)));
        applyBehaviorToOptions(f, dlg);
        String mediaMode = OverlayForm.textOf(f.mediaTv);
        String videoLabel = host.rss().getString(R.string.media_video);
        String picLabel = host.rss().getString(R.string.media_picture);
        String audioLabel = host.rss().getString(R.string.media_audio);
        if (videoLabel.equals(mediaMode)) {
            if (shell.overlayVideoPath == null || shell.overlayVideoPath.isEmpty()) {
                feedback(R.string.choose_video_required);
                return null;
            }
            File vid = new File(shell.overlayVideoPath);
            if (!vid.isFile() || vid.length() <= 0) {
                feedback(R.string.choose_video_required);
                return null;
            }
            if (vid.length() > ApkOverlayInjector.MAX_VIDEO_BYTES) {
                feedback(R.string.video_too_large);
                return null;
            }
            dlg.videoPath = shell.overlayVideoPath;
            dlg.imageBase64 = null;
            dlg.audioPath = null;
            dlg.audioLoop = false;
        } else if (audioLabel.equals(mediaMode)) {
            if (shell.overlayAudioPath == null || shell.overlayAudioPath.isEmpty()) {
                feedback(R.string.choose_audio_required);
                return null;
            }
            File aud = new File(shell.overlayAudioPath);
            if (!aud.isFile() || aud.length() <= 0) {
                feedback(R.string.choose_audio_required);
                return null;
            }
            if (aud.length() > ApkOverlayInjector.MAX_AUDIO_BYTES) {
                feedback(R.string.audio_too_large);
                return null;
            }
            dlg.audioPath = shell.overlayAudioPath;
            dlg.audioLoop = f.audioLoopSwitch != null && f.audioLoopSwitch.isChecked();
            dlg.imageBase64 = null;
            dlg.videoPath = null;
        } else {
            dlg.audioPath = null;
            dlg.audioLoop = false;
            if (picLabel.equals(mediaMode)) {
                dlg.imageBase64 = shell.overlayImageBase64;
                dlg.videoPath = null;
            } else {
                dlg.imageBase64 = null;
                dlg.videoPath = null;
            }
        }
        dlg.html = f.dlgHtml.isChecked();
        dlg.base64 = f.dlgB64.isChecked();
        collectStyle(f, dlg);
        dlg.titleColor = f.titleC;
        dlg.dlgFont = f.dlgFont;
        dlg.dlgFontPath = f.dlgFontPath;
        boolean hasMedia = (dlg.imageBase64 != null && !dlg.imageBase64.isEmpty())
                || (dlg.videoPath != null && !dlg.videoPath.isEmpty())
                || (dlg.audioPath != null && !dlg.audioPath.isEmpty());
        if (dlg.message.isEmpty() && dlg.title.isEmpty() && !hasMedia) {
            feedback(host.hostContext().getString(R.string.overlay_enter_title_or_message));
            return null;
        }
        if (!dlg.countdown && dlg.positive.isEmpty() && dlg.negative.isEmpty() && dlg.neutral.isEmpty()) {
            dlg.positive = "OK";
        }
        return dlg;
    }

    OverlayOptions.DialogOptions collectAdvanced(OverlayForm f,
                                                              List<OverlayOptions.AdvWidget> widgets) {
        if (widgets == null || widgets.isEmpty()) {
            feedback(host.hostContext().getString(R.string.overlay_add_widget_first));
            return null;
        }
        OverlayOptions.DialogOptions dlg = new OverlayOptions.DialogOptions();
        dlg.advanced = true;
        dlg.widgets = new ArrayList<>();
        for (OverlayOptions.AdvWidget w : widgets) {
            OverlayOptions.AdvWidget copy = ApkOverlayToolsConversion.copyAdvWidget(w);
            if (copy != null) dlg.widgets.add(copy);
        }
        if (dlg.widgets.isEmpty()) {
            feedback(host.hostContext().getString(R.string.overlay_add_widget_first));
            return null;
        }
        collectStyle(f, dlg);
        dlg.dlgFont = f.advFont;
        dlg.dlgFontPath = f.advFontPath;
        dlg.cancelable = f.cancelSwitch.isChecked();
        boolean hasButton = false;
        for (OverlayOptions.AdvWidget w : dlg.widgets) {
            if (w != null && "button".equals(w.kind)) {
                hasButton = true;
                break;
            }
        }
        if (!hasButton) dlg.cancelable = true;
        applyBehaviorToOptions(f, dlg);
        if (shell.overlayAudioPath != null && !shell.overlayAudioPath.isEmpty()) {
            File aud = new File(shell.overlayAudioPath);
            if (!aud.isFile() || aud.length() <= 0) {
                feedback(R.string.choose_audio_required);
                return null;
            }
            if (aud.length() > ApkOverlayInjector.MAX_AUDIO_BYTES) {
                feedback(R.string.audio_too_large);
                return null;
            }
            dlg.audioPath = shell.overlayAudioPath;
            dlg.audioLoop = f.audioLoopSwitch != null && f.audioLoopSwitch.isChecked();
        }
        dlg.html = f.dlgHtml.isChecked();
        dlg.base64 = f.dlgB64.isChecked();
        return dlg;
    }

    private void collectStyle(OverlayForm f, OverlayOptions.DialogOptions dlg) {
        dlg.bgEnabled = f.bgSwitch.isChecked();
        dlg.bgColor1 = f.bgC1;
        dlg.bgColor2 = f.bgC2;
        dlg.bgGradient = f.bgC2set;
        String orientText = f.orientTv.getText() == null ? "" : f.orientTv.getText().toString();
        if (orientText.startsWith("Left")) dlg.bgOrientation = 1;
        else if (orientText.startsWith("Top-left")) dlg.bgOrientation = 2;
        else if (orientText.startsWith("Bottom")) dlg.bgOrientation = 3;
        else dlg.bgOrientation = 0;
        dlg.cornerRadiusDp = ApkOverlayTools.parseFloatSafe(OverlayForm.textOf(f.radiusInput), 16f);
        dlg.borderWidthDp = ApkOverlayTools.parseFloatSafe(OverlayForm.textOf(f.borderWidthInput), 0f);
        dlg.borderColor = f.borderC;
        dlg.animBorder = f.animSwitch.isChecked();
        while (f.animColors.size() < 2) f.animColors.add(f.animColors.isEmpty() ? -16776961 : -65536);
        dlg.animColorA = f.animColors.get(0);
        dlg.animColorB = f.animColors.get(1);
        if (f.animColors.size() > 2) {
            dlg.animExtraColors = new ArrayList<>(f.animColors.subList(2, f.animColors.size()));
        } else {
            dlg.animExtraColors = null;
        }
        dlg.rainbowAnim = f.rainbowSwitch != null && f.rainbowSwitch.isChecked();
        dlg.animSpeedMs = Math.max(100, ApkOverlayTools.parseIntSafe(OverlayForm.textOf(f.speedInput), 2500));
    }
    boolean isActionOpenUrl(CharSequence text) {
        if (text == null) return false;
        String s = text.toString();
        return s.equals(host.rss().getString(R.string.open_url)) || "Open URL".equals(s);
    }

    OverlayOptions.ToastOptions collectToast(OverlayForm f) {
        OverlayOptions.ToastOptions toast = new OverlayOptions.ToastOptions();
        toast.message = OverlayForm.textOf(f.messageInput);
        String durText = f.durationTv.getText() == null ? "" : f.durationTv.getText().toString();
        toast.longDuration = durText.isEmpty()
                || durText.equals(host.rss().getString(R.string.longs))
                || "Long".equals(durText);
        String gravity = f.gravityTv.getText() == null ? "" : f.gravityTv.getText().toString();
        if (gravity.equals(host.rss().getString(R.string.bottom)) || "Bottom".equals(gravity)) {
            toast.gravity = 80;
        } else if (gravity.equals(host.rss().getString(R.string.center)) || "Center".equals(gravity)) {
            toast.gravity = 17;
        } else if (gravity.equals(host.rss().getString(R.string.top)) || "Top".equals(gravity)) {
            toast.gravity = 48;
        }
        toast.xOffset = ApkOverlayTools.clampOffset(OverlayForm.textOf(f.xInput));
        toast.yOffset = ApkOverlayTools.clampOffset(OverlayForm.textOf(f.yInput));
        toast.html = f.toastHtml.isChecked();
        toast.base64 = f.toastB64.isChecked();
        toast.hookMethod = selectedHookMethod(f);
        toast.protectCode = f.protectCodeSwitch != null && f.protectCodeSwitch.isChecked();
        if (toast.message.isEmpty()) {
            feedback(host.hostContext().getString(R.string.overlay_enter_message));
            return null;
        }
        return toast;
    }

    private String selectedHookMethod(OverlayForm f) {
        return "onResume".equals(OverlayForm.textOf(f.hookMethodTv)) ? "onResume" : "onCreate";
    }

    private void applyBehaviorToOptions(OverlayForm f, OverlayOptions.DialogOptions dlg) {
        String showMode = OverlayForm.textOf(f.showModeTv);
        String showOnceLabel = host.rss().getString(R.string.show_once);
        String dontShowLabel = host.rss().getString(R.string.don_t_show_again_button);
        dlg.showOnce = showOnceLabel.equals(showMode);
        dlg.dontShowAgain = dontShowLabel.equals(showMode);
        dlg.draggable = f.movableSwitch != null && f.movableSwitch.isChecked();
        dlg.hookMethod = selectedHookMethod(f);
        dlg.protectCode = f.protectCodeSwitch != null && f.protectCodeSwitch.isChecked();
    }

    void applyAdvanced(OverlayForm f, List<OverlayOptions.AdvWidget> widgets,
                               OverlayOptions.AdvWidget[] selected,
                               OverlayOptions.DialogOptions o) {
        applyDialog(f, o);
        widgets.clear();
        if (o.widgets != null) {
            for (OverlayOptions.AdvWidget w : o.widgets) {
                OverlayOptions.AdvWidget copy = ApkOverlayToolsConversion.copyAdvWidget(w);
                if (copy != null) widgets.add(copy);
            }
        }
        f.advFont = o.dlgFont == null ? "" : o.dlgFont;
        f.advFontPath = o.dlgFontPath == null ? "" : o.dlgFontPath;
        shell.refreshAdvFontLabels(f);
        selected[0] = null;
    }


    void applyToast(OverlayForm f, OverlayOptions.ToastOptions o) {
        OverlayForm.setText(f.messageInput, o.message);
        f.durationTv.setText(host.rss().getString(o.longDuration ? R.string.longs : R.string.shorts), false);
        f.gravityTv.setText(host.rss().getString(
                o.gravity == 80 ? R.string.bottom
                        : o.gravity == 17 ? R.string.center
                        : o.gravity == 48 ? R.string.top : R.string.def), false);
        OverlayForm.setText(f.xInput, String.valueOf(o.xOffset));
        OverlayForm.setText(f.yInput, String.valueOf(o.yOffset));
        f.toastHtml.setChecked(o.html);
        f.toastB64.setChecked(o.base64);
        shell.applyProtectionUi(f, o.hookMethod, o.protectCode);
    }

    void applyDialog(OverlayForm f, OverlayOptions.DialogOptions o) {
        OverlayForm.setText(f.titleInput, o.title);
        OverlayForm.setText(f.msgInput, o.message);
        setupButtonBox(f.posBox, R.id.overlayPosAddBtn, f.posInput, o.positive, f.posAction, f.posUrl, o.positiveUrl);
        setupButtonBox(f.negBox, R.id.overlayNegAddBtn, f.negInput, o.negative, f.negAction, f.negUrl, o.negativeUrl);
        setupButtonBox(f.neuBox, R.id.overlayNeuAddBtn, f.neuInput, o.neutral, f.neuAction, f.neuUrl, o.neutralUrl);
        if (f.countdownSwitch != null) f.countdownSwitch.setChecked(o.countdown);
        if (f.countdownBox != null) f.countdownBox.setVisibility(o.countdown ? View.VISIBLE : View.GONE);
        OverlayForm.setText(f.countdownSecInput, String.valueOf(o.countdownSeconds > 0 ? o.countdownSeconds : 3));
        f.cancelSwitch.setChecked(o.cancelable);
        String modeLabel = o.showOnce ? host.rss().getString(R.string.show_once)
                : o.dontShowAgain ? host.rss().getString(R.string.don_t_show_again_button)
                : host.rss().getString(R.string.always_show);
        if (f.showModeTv != null) f.showModeTv.setText(modeLabel, false);
        if (f.movableSwitch != null) f.movableSwitch.setChecked(o.draggable);
        f.dlgHtml.setChecked(o.html);
        f.dlgB64.setChecked(o.base64);
        shell.applyProtectionUi(f, o.hookMethod, o.protectCode);
        f.bgSwitch.setChecked(o.bgEnabled);
        f.bgC1 = o.bgColor1;
        f.bgC2 = o.bgColor2;
        f.bgC2set = o.bgGradient;
        String[] orients = {"Top to bottom", "Left to right", "Top-left to bottom-right", "Bottom-left to top-right"};
        f.orientTv.setText(orients[Math.max(0, Math.min(3, o.bgOrientation))], false);
        OverlayForm.setText(f.radiusInput, String.valueOf(o.cornerRadiusDp));
        OverlayForm.setText(f.borderWidthInput, String.valueOf(o.borderWidthDp));
        f.borderC = o.borderColor;
        f.animSwitch.setChecked(o.animBorder);
        f.animOn = o.animBorder;
        if (f.rainbowSwitch != null) f.rainbowSwitch.setChecked(o.rainbowAnim);
        if (f.animBox != null) f.animBox.setVisibility(o.animBorder ? View.VISIBLE : View.GONE);
        f.animColors.clear();
        f.animColors.add(o.animColorA);
        f.animColors.add(o.animColorB);
        if (o.animExtraColors != null) f.animColors.addAll(o.animExtraColors);
        if (f.renderAnimChips != null) f.renderAnimChips.run();
        OverlayForm.setText(f.speedInput, String.valueOf(o.animSpeedMs));
        f.animMs = o.animSpeedMs;
        f.titleC = o.titleColor;
        if (f.titleColorHex != null) {
            f.titleColorHex.setText(o.titleColor == 0 ? "" : String.format("#%08X", o.titleColor));
        }
        f.dlgFont = o.dlgFont == null ? "" : o.dlgFont;
        f.dlgFontPath = o.dlgFontPath == null ? "" : o.dlgFontPath;
        f.radiusDp = o.cornerRadiusDp;
        f.borderDp = o.borderWidthDp;
        f.orient = o.bgOrientation;
        shell.stopAudioPreview(f);
        shell.overlayImageBase64 = o.imageBase64;
        shell.overlayVideoPath = o.videoPath;
        shell.overlayAudioPath = o.audioPath;
        if (f.audioLoopSwitch != null) f.audioLoopSwitch.setChecked(o.audioLoop);
        if (f.advAudioLoopSwitch != null) f.advAudioLoopSwitch.setChecked(o.audioLoop);
        String mediaLabel = (o.videoPath != null && !o.videoPath.isEmpty())
                ? host.rss().getString(R.string.media_video)
                : (o.audioPath != null && !o.audioPath.isEmpty())
                        ? host.rss().getString(R.string.media_audio)
                        : (o.imageBase64 != null && !o.imageBase64.isEmpty())
                                ? host.rss().getString(R.string.media_picture)
                                : host.rss().getString(R.string.media_none);
        if (f.mediaTv != null) f.mediaTv.setText(mediaLabel, false);
        shell.refreshStyleLabels(f);
        shell.refreshFontLabels(f);
        shell.syncMediaUi(f);
        shell.updatePreviewImage(f);
        shell.syncAudioUi(f);
        shell.syncUrlBoxes(f);
    }

    private void setupButtonBox(LinearLayout box, int addBtnId, TextInputEditText textInput,
                                String text, MaterialAutoCompleteTextView actionTv,
                                TextInputEditText urlInput, String url) {
        View root = (View) box.getParent();
        View addBtn = root.findViewById(addBtnId);
        boolean show = text != null && !text.isEmpty();
        box.setVisibility(show ? View.VISIBLE : View.GONE);
        if (addBtn != null) addBtn.setVisibility(show ? View.GONE : View.VISIBLE);
        OverlayForm.setText(textInput, text);
        if (actionTv != null) {
            actionTv.setText(host.rss().getString(url != null && !url.isEmpty() ? R.string.open_url : R.string.dismiss), false);
        }
        OverlayForm.setText(urlInput, url);
    }

    void refreshProfiles(OverlayForm f, boolean isToast) {
        try {
            List<String> names = isToast
                    ? UiPortsApkTools.apkToolsOverlayProfiles().toastNames()
                    : UiPortsApkTools.apkToolsOverlayProfiles().dialogNames();
            f.profileTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                    android.R.layout.simple_dropdown_item_1line, names));
        } catch (Exception ignored) {
        }
    }

}
