package io.github.abdurazaaqmohammed.ui.apk;

import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;

import io.github.abdurazaaqmohammed.feature.apk.ApkOverlayToolsConversion;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsApkTools;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkActivityEntry;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkOverlayInjector;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.re.api.ApkSigningApi;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;

import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.common.views.ColorWheelView;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import java.util.concurrent.Future;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.util.Base64;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.core.text.HtmlCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import io.github.abdurazaaqmohammed.domain.apk.OverlayErrorRules;
import io.github.abdurazaaqmohammed.domain.apk.OverlayPathRules;
import io.github.abdurazaaqmohammed.domain.shell.ExitCodeTextRules;

/** Toast/dialog overlay injection UI extracted from ApkToolsHandler. */
public class ApkOverlayTools {
    /** UI surface the overlay workflows need from the host activity. */
    public interface Host {
        boolean uiAlive();
        android.os.Handler mainHandler();
        Context hostContext();
        android.content.res.Resources rss();
        void feedback(CharSequence message);
        void refreshAllPanes();
        void startActivityForResult(Intent intent, int requestCode);
        void setImagePickCallback(java.util.function.Consumer<Uri> callback);
    }

    final Host host;
    private final DialogUtil dialogUtil;
    private final UIHelper uiHelper;
    private final boolean pane1;

    public ApkOverlayTools(Host host,
                           DialogUtil dialogUtil,
                           UIHelper uiHelper, boolean pane1) {
        this.host = host;
        this.dialogUtil = dialogUtil;
        this.uiHelper = uiHelper;
        this.pane1 = pane1;
    }

    int dp(int dp) {
        return (int) (dp * host.hostContext().getResources().getDisplayMetrics().density + 0.5f);
    }

    void feedback(CharSequence message) {
        if (host == null || !host.uiAlive()) return;
        host.feedback(message);
    }

    void feedback(@androidx.annotation.StringRes int resId) { feedback(host.hostContext().getString(resId)); }

    private ImageView overlayImagePreviewView;
    private String overlayImageBase64;
    private String overlayVideoPath;
    private String overlayAudioPath;
    private android.media.MediaPlayer audioPreviewPlayer;
    private OverlayForm activeOverlayForm;
    private Runnable activeAdvRender;
    static OverlayOptions.AdvWidget styleClipboard;

    private final ApkOverlayFontOps fontOps = new ApkOverlayFontOps(this);

    private final ApkOverlayFormatOps formatOps = new ApkOverlayFormatOps(this);

    private final ApkOverlayStyleOps styleOps = new ApkOverlayStyleOps(this);

    void renderAdvSafe() {
        if (activeAdvRender != null) activeAdvRender.run();
    }

    static int imagePlaceholderColor(android.content.Context context) {
        return MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorSurfaceVariant, 0xFF9E9E9E);
    }

    interface ImagePicked {
        void onImage(Bitmap thumb, String base64);
    }

    private ImagePicked pendingImagePick;

    void pickImage(ImagePicked cb) {
        pendingImagePick = cb;
        try {
            host.setImagePickCallback(this::loadOverlayImageV2);
            host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 9021);
        } catch (Exception e) {
            pendingImagePick = null;
            feedback(host.hostContext().getString(R.string.image_picker_unavailable));
        }
    }

    private void loadOverlayImageV2(Uri uri) {
        ImagePicked cb = pendingImagePick;
        pendingImagePick = null;
        decodePickedImage(uri, (thumb, b64) -> {
            if (cb != null) cb.onImage(thumb, b64);
        });
    }

    private void decodePickedImage(Uri uri, ImagePicked cb) {
        AppExecutors.io().execute(() -> {
            try {
                Bitmap bitmap = decodeSampledBitmap(uri, 512);
                if (bitmap == null) throw new IOException("Cannot decode image");
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos);
                byte[] bytes = baos.toByteArray();
                if (bytes.length > 200 * 1024) {
                    baos.reset();
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos);
                    bytes = baos.toByteArray();
                }
                final String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                final Bitmap thumb = bitmap;
                final int kb = bytes.length / 1024;
                host.mainHandler().post(() -> {
                    cb.onImage(thumb, b64);
                    feedback(host.hostContext().getString(R.string.overlay_image_attached, kb));
                });
            } catch (Exception e) {
                host.mainHandler().post(() -> feedback(host.hostContext().getString(R.string.overlay_image_failed, e.getMessage())));
            }
        });
    }
    private void loadOverlayImage(Uri uri) {
        decodePickedImage(uri, (thumb, b64) -> {
            overlayImageBase64 = b64;
            if (overlayImagePreviewView != null) {
                overlayImagePreviewView.setImageBitmap(thumb);
                overlayImagePreviewView.setVisibility(View.VISIBLE);
            }
            if (activeOverlayForm != null) updatePreviewImage(activeOverlayForm);
        });
    }

    private Bitmap decodeSampledBitmap(Uri uri, int maxSize) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = host.hostContext().getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(is, null, bounds);
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sample > maxSize) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        try (InputStream is = host.hostContext().getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(is, null, opts);
        }
    }

    public void showAddToastDialog(File file, String filePath) {
        List<ApkActivityEntry> activities = UiPortsApkTools.apkToolsOverlayInjector().listActivities(filePath);
        if (activities.isEmpty()) {
            feedback(host.hostContext().getString(R.string.overlay_no_activities));
            return;
        }
        String packageName = UiPortsApkTools.apkToolsInfoQuery().packageNameOf(filePath);
        String mainActivity = UiPortsApkTools.apkToolsOverlayInjector().findMainLauncherActivity(filePath, packageName);

        List<String> displayItems = new ArrayList<>(activities.size());
        boolean[] checked = new boolean[activities.size()];
        for (int i = 0; i < activities.size(); i++) {
            String name = activities.get(i).name();
            boolean isMain = !TextUtils.isEmpty(mainActivity) && name.equals(mainActivity);
            displayItems.add(isMain ? name + " (Main)" : name);
            checked[i] = isMain;
        }

        LinearLayout panel = UiButtons.createMultiChoicePanel(
                host.hostContext(),
                displayItems,
                checked,
                host.hostContext().getString(android.R.string.selectAll),
                host.hostContext().getString(R.string.invert_selection));
        dialogUtil.styleAlertDialog(BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                .setTitle(host.hostContext().getString(R.string.select_activity))
                .setView(panel)
                .setPositiveButton(host.hostContext().getString(R.string.next_button), (dialog, which) -> {
                    List<String> selectedActivities = new ArrayList<>();
                    for (int idx = 0; idx < checked.length; idx++) {
                        if (checked[idx]) selectedActivities.add(activities.get(idx).name());
                    }
                    if (selectedActivities.isEmpty()) return;
                    showToastMessageDialog(file, selectedActivities);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create());
    }

    static String textOf(EditText e) {
        return OverlayForm.textOf(e);
    }

    private boolean isActionOpenUrl(CharSequence text) {
        if (text == null) return false;
        String s = text.toString();
        return s.equals(host.rss().getString(R.string.open_url)) || "Open URL".equals(s);
    }

    private OverlayOptions.ToastOptions collectToast(OverlayForm f) {
        OverlayOptions.ToastOptions toast = new OverlayOptions.ToastOptions();
        toast.message = textOf(f.messageInput);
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
        toast.xOffset = clampOffset(textOf(f.xInput));
        toast.yOffset = clampOffset(textOf(f.yInput));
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
        return "onResume".equals(textOf(f.hookMethodTv)) ? "onResume" : "onCreate";
    }

    private void applyBehaviorToOptions(OverlayForm f, OverlayOptions.DialogOptions dlg) {
        String showMode = textOf(f.showModeTv);
        String showOnceLabel = host.rss().getString(R.string.show_once);
        String dontShowLabel = host.rss().getString(R.string.don_t_show_again_button);
        dlg.showOnce = showOnceLabel.equals(showMode);
        dlg.dontShowAgain = dontShowLabel.equals(showMode);
        dlg.draggable = f.movableSwitch != null && f.movableSwitch.isChecked();
        dlg.hookMethod = selectedHookMethod(f);
        dlg.protectCode = f.protectCodeSwitch != null && f.protectCodeSwitch.isChecked();
    }

    private OverlayOptions.DialogOptions collectDialog(OverlayForm f) {
        OverlayOptions.DialogOptions dlg = new OverlayOptions.DialogOptions();
        dlg.title = textOf(f.titleInput);
        dlg.message = textOf(f.msgInput);
        dlg.positive = f.posBox.getVisibility() == View.VISIBLE ? textOf(f.posInput).trim() : "";
        dlg.negative = f.negBox.getVisibility() == View.VISIBLE ? textOf(f.negInput).trim() : "";
        dlg.neutral = f.neuBox.getVisibility() == View.VISIBLE ? textOf(f.neuInput).trim() : "";
        boolean[] badUrl = new boolean[1];
        dlg.positiveUrl = f.posBox.getVisibility() == View.VISIBLE ? actionUrl(f.posAction, f.posUrl, badUrl) : null;
        dlg.negativeUrl = f.negBox.getVisibility() == View.VISIBLE ? actionUrl(f.negAction, f.negUrl, badUrl) : null;
        dlg.neutralUrl = f.neuBox.getVisibility() == View.VISIBLE ? actionUrl(f.neuAction, f.neuUrl, badUrl) : null;
        if (badUrl[0]) return null;
        dlg.cancelable = f.cancelSwitch.isChecked();
        dlg.countdown = f.countdownSwitch != null && f.countdownSwitch.isChecked();
        dlg.countdownSeconds = Math.max(1, Math.min(300, parseIntSafe(textOf(f.countdownSecInput), 3)));
        applyBehaviorToOptions(f, dlg);
        String mediaMode = textOf(f.mediaTv);
        String videoLabel = host.rss().getString(R.string.media_video);
        String picLabel = host.rss().getString(R.string.media_picture);
        String audioLabel = host.rss().getString(R.string.media_audio);
        if (videoLabel.equals(mediaMode)) {
            if (overlayVideoPath == null || overlayVideoPath.isEmpty()) {
                feedback(R.string.choose_video_required);
                return null;
            }
            File vid = new File(overlayVideoPath);
            if (!vid.isFile() || vid.length() <= 0) {
                feedback(R.string.choose_video_required);
                return null;
            }
            if (vid.length() > ApkOverlayInjector.MAX_VIDEO_BYTES) {
                feedback(R.string.video_too_large);
                return null;
            }
            dlg.videoPath = overlayVideoPath;
            dlg.imageBase64 = null;
            dlg.audioPath = null;
            dlg.audioLoop = false;
        } else if (audioLabel.equals(mediaMode)) {
            if (overlayAudioPath == null || overlayAudioPath.isEmpty()) {
                feedback(R.string.choose_audio_required);
                return null;
            }
            File aud = new File(overlayAudioPath);
            if (!aud.isFile() || aud.length() <= 0) {
                feedback(R.string.choose_audio_required);
                return null;
            }
            if (aud.length() > ApkOverlayInjector.MAX_AUDIO_BYTES) {
                feedback(R.string.audio_too_large);
                return null;
            }
            dlg.audioPath = overlayAudioPath;
            dlg.audioLoop = f.audioLoopSwitch != null && f.audioLoopSwitch.isChecked();
            dlg.imageBase64 = null;
            dlg.videoPath = null;
        } else {
            dlg.audioPath = null;
            dlg.audioLoop = false;
            if (picLabel.equals(mediaMode)) {
                dlg.imageBase64 = overlayImageBase64;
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

    private OverlayOptions.DialogOptions collectAdvanced(OverlayForm f,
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
        if (overlayAudioPath != null && !overlayAudioPath.isEmpty()) {
            File aud = new File(overlayAudioPath);
            if (!aud.isFile() || aud.length() <= 0) {
                feedback(R.string.choose_audio_required);
                return null;
            }
            if (aud.length() > ApkOverlayInjector.MAX_AUDIO_BYTES) {
                feedback(R.string.audio_too_large);
                return null;
            }
            dlg.audioPath = overlayAudioPath;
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
        dlg.cornerRadiusDp = parseFloatSafe(textOf(f.radiusInput), 16f);
        dlg.borderWidthDp = parseFloatSafe(textOf(f.borderWidthInput), 0f);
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
        dlg.animSpeedMs = Math.max(100, parseIntSafe(textOf(f.speedInput), 2500));
    }

    private void applyAdvanced(OverlayForm f, List<OverlayOptions.AdvWidget> widgets,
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
        refreshAdvFontLabels(f);
        selected[0] = null;
    }

    private static void setText(EditText e, String s) {
        OverlayForm.setText(e, s);
    }

    private static void applyProtectionUi(OverlayForm f, String hookMethod, boolean protectCode) {
        OverlayForm.applyProtectionUi(f, hookMethod, protectCode);
    }

    private OverlayForm fillForm(View view) {
        return OverlayForm.fillForm(view);
    }

    private void applyToast(OverlayForm f, OverlayOptions.ToastOptions o) {
        setText(f.messageInput, o.message);
        f.durationTv.setText(host.rss().getString(o.longDuration ? R.string.longs : R.string.shorts), false);
        f.gravityTv.setText(host.rss().getString(
                o.gravity == 80 ? R.string.bottom
                        : o.gravity == 17 ? R.string.center
                        : o.gravity == 48 ? R.string.top : R.string.def), false);
        setText(f.xInput, String.valueOf(o.xOffset));
        setText(f.yInput, String.valueOf(o.yOffset));
        f.toastHtml.setChecked(o.html);
        f.toastB64.setChecked(o.base64);
        applyProtectionUi(f, o.hookMethod, o.protectCode);
    }

    private void applyDialog(OverlayForm f, OverlayOptions.DialogOptions o) {
        setText(f.titleInput, o.title);
        setText(f.msgInput, o.message);
        setupButtonBox(f.posBox, R.id.overlayPosAddBtn, f.posInput, o.positive, f.posAction, f.posUrl, o.positiveUrl);
        setupButtonBox(f.negBox, R.id.overlayNegAddBtn, f.negInput, o.negative, f.negAction, f.negUrl, o.negativeUrl);
        setupButtonBox(f.neuBox, R.id.overlayNeuAddBtn, f.neuInput, o.neutral, f.neuAction, f.neuUrl, o.neutralUrl);
        if (f.countdownSwitch != null) f.countdownSwitch.setChecked(o.countdown);
        if (f.countdownBox != null) f.countdownBox.setVisibility(o.countdown ? View.VISIBLE : View.GONE);
        setText(f.countdownSecInput, String.valueOf(o.countdownSeconds > 0 ? o.countdownSeconds : 3));
        f.cancelSwitch.setChecked(o.cancelable);
        String modeLabel = o.showOnce ? host.rss().getString(R.string.show_once)
                : o.dontShowAgain ? host.rss().getString(R.string.don_t_show_again_button)
                : host.rss().getString(R.string.always_show);
        if (f.showModeTv != null) f.showModeTv.setText(modeLabel, false);
        if (f.movableSwitch != null) f.movableSwitch.setChecked(o.draggable);
        f.dlgHtml.setChecked(o.html);
        f.dlgB64.setChecked(o.base64);
        applyProtectionUi(f, o.hookMethod, o.protectCode);
        f.bgSwitch.setChecked(o.bgEnabled);
        f.bgC1 = o.bgColor1;
        f.bgC2 = o.bgColor2;
        f.bgC2set = o.bgGradient;
        String[] orients = {"Top to bottom", "Left to right", "Top-left to bottom-right", "Bottom-left to top-right"};
        f.orientTv.setText(orients[Math.max(0, Math.min(3, o.bgOrientation))], false);
        setText(f.radiusInput, String.valueOf(o.cornerRadiusDp));
        setText(f.borderWidthInput, String.valueOf(o.borderWidthDp));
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
        setText(f.speedInput, String.valueOf(o.animSpeedMs));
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
        stopAudioPreview(f);
        overlayImageBase64 = o.imageBase64;
        overlayVideoPath = o.videoPath;
        overlayAudioPath = o.audioPath;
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
        refreshStyleLabels(f);
        refreshFontLabels(f);
        syncMediaUi(f);
        updatePreviewImage(f);
        syncAudioUi(f);
        syncUrlBoxes(f);
    }

    private void setupButtonBox(LinearLayout box, int addBtnId, TextInputEditText textInput,
                                String text, MaterialAutoCompleteTextView actionTv,
                                TextInputEditText urlInput, String url) {
        View root = (View) box.getParent();
        View addBtn = root.findViewById(addBtnId);
        boolean show = text != null && !text.isEmpty();
        box.setVisibility(show ? View.VISIBLE : View.GONE);
        if (addBtn != null) addBtn.setVisibility(show ? View.GONE : View.VISIBLE);
        setText(textInput, text);
        if (actionTv != null) {
            actionTv.setText(host.rss().getString(url != null && !url.isEmpty() ? R.string.open_url : R.string.dismiss), false);
        }
        setText(urlInput, url);
    }

    private void refreshProfiles(OverlayForm f, boolean isToast) {
        try {
            List<String> names = isToast
                    ? UiPortsApkTools.apkToolsOverlayProfiles().toastNames()
                    : UiPortsApkTools.apkToolsOverlayProfiles().dialogNames();
            f.profileTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                    android.R.layout.simple_dropdown_item_1line, names));
        } catch (Exception ignored) {
        }
    }


    void attachFormatMenu(EditText target) {
        formatOps.attachFormatMenu(target);
    }

    private String formatVideoSummary(String path) {
        if (path == null || path.isEmpty()) return "";
        File f = new File(path);
        String size = Formatter.formatFileSize(host.hostContext(), f.isFile() ? f.length() : 0L);
        return host.rss().getString(R.string.video_selected_format, f.getName(), size);
    }

    private void syncMediaUi(OverlayForm f) {
        if (f == null || f.mediaTv == null) return;
        String mode = textOf(f.mediaTv);
        String picLabel = host.rss().getString(R.string.media_picture);
        String vidLabel = host.rss().getString(R.string.media_video);
        String audLabel = host.rss().getString(R.string.media_audio);
        boolean isPic = picLabel.equals(mode);
        boolean isVid = vidLabel.equals(mode);
        boolean isAud = audLabel.equals(mode);
        if (f.mediaBox != null) f.mediaBox.setVisibility((isPic || isVid || isAud) ? View.VISIBLE : View.GONE);
        if (f.pickMediaBtn != null) {
            f.pickMediaBtn.setText(isVid ? R.string.choose_video
                    : isAud ? R.string.choose_audio : R.string.dialog_image);
        }
        if (f.videoWarnTv != null) f.videoWarnTv.setVisibility(isVid ? View.VISIBLE : View.GONE);
        if (f.videoSummaryTv != null) {
            String summary = isVid ? formatVideoSummary(overlayVideoPath) : "";
            f.videoSummaryTv.setText(summary);
            f.videoSummaryTv.setVisibility(!summary.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (overlayImagePreviewView != null && !isPic) {
            overlayImagePreviewView.setImageBitmap(null);
            overlayImagePreviewView.setVisibility(View.GONE);
        }
        syncAudioUi(f);
    }

    private String formatAudioSummary(String path) {
        if (path == null || path.isEmpty()) return "";
        File f = new File(path);
        String size = Formatter.formatShortFileSize(host.hostContext(), f.isFile() ? f.length() : 0L);
        return host.rss().getString(R.string.audio_selected_format, f.getName(), size);
    }

    private void stopAudioPreview(OverlayForm f) {
        android.media.MediaPlayer p = audioPreviewPlayer;
        audioPreviewPlayer = null;
        if (p != null) {
            try {
                p.stop();
            } catch (Exception ignored) {
            }
            try {
                p.release();
            } catch (Exception ignored) {
            }
        }
        if (f != null && f.previewAudioBtn != null) {
            f.previewAudioBtn.setText(R.string.preview);
        }
        if (f != null && f.advPreviewAudioBtn != null) {
            f.advPreviewAudioBtn.setText(R.string.preview);
        }
    }

    private void toggleAudioPreview(OverlayForm f) {
        if (audioPreviewPlayer != null) {
            stopAudioPreview(f);
            return;
        }
        if (overlayAudioPath == null || overlayAudioPath.isEmpty()) return;
        File src = new File(overlayAudioPath);
        if (!src.isFile() || src.length() <= 0) {
            feedback(R.string.choose_audio_required);
            return;
        }
        android.media.MediaPlayer mp = new android.media.MediaPlayer();
        audioPreviewPlayer = mp;
        if (f != null && f.previewAudioBtn != null) {
            f.previewAudioBtn.setText(R.string.stop);
        }
        if (f != null && f.advPreviewAudioBtn != null) {
            f.advPreviewAudioBtn.setText(R.string.stop);
        }
        try {
            mp.setDataSource(src.getAbsolutePath());
            mp.setLooping(f != null && f.audioLoopSwitch != null && f.audioLoopSwitch.isChecked());
            mp.setOnPreparedListener(player -> {
                if (audioPreviewPlayer != player) {
                    try {
                        player.release();
                    } catch (Exception ignored) {
                    }
                    return;
                }
                try {
                    player.start();
                } catch (Exception e) {
                    stopAudioPreview(f);
                }
            });
            mp.setOnCompletionListener(player -> {
                if (!player.isLooping()) {
                    host.mainHandler().post(() -> stopAudioPreview(f));
                }
            });
            mp.setOnErrorListener((player, what, extra) -> {
                host.mainHandler().post(() -> {
                    stopAudioPreview(f);
                    feedback(R.string.choose_audio_required);
                });
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            stopAudioPreview(f);
            feedback(R.string.choose_audio_required);
        }
    }

    private void syncAudioUi(OverlayForm f) {
        if (f == null) return;
        boolean isClassicDialog = f.dialogSection != null && f.dialogSection.getVisibility() == View.VISIBLE;
        String mode = f.mediaTv != null ? textOf(f.mediaTv) : "";
        boolean isVid = isClassicDialog
                && host.rss().getString(R.string.media_video).equals(mode);
        boolean isAud = isClassicDialog
                && host.rss().getString(R.string.media_audio).equals(mode);
        boolean hasAud = overlayAudioPath != null && !overlayAudioPath.isEmpty();
        String summary = hasAud ? formatAudioSummary(overlayAudioPath) : "";
        if (isVid) stopAudioPreview(f);
        boolean showClassic = isAud && hasAud;
        boolean showAdvanced = !isClassicDialog && hasAud;
        if (f.previewAudioBtn != null) f.previewAudioBtn.setVisibility(showClassic ? View.VISIBLE : View.GONE);
        if (f.clearAudioBtn != null) f.clearAudioBtn.setVisibility(showClassic ? View.VISIBLE : View.GONE);
        if (f.audioSummaryTv != null) {
            f.audioSummaryTv.setText(summary);
            f.audioSummaryTv.setVisibility(showClassic ? View.VISIBLE : View.GONE);
        }
        if (f.audioLoopSwitch != null) f.audioLoopSwitch.setVisibility(showClassic ? View.VISIBLE : View.GONE);
        if (f.audioWarnTv != null) {
            f.audioWarnTv.setText(isVid ? R.string.audio_disabled_with_video : R.string.audio_size_warning);
            f.audioWarnTv.setVisibility(isVid || showClassic ? View.VISIBLE : View.GONE);
        }
        if (f.advPreviewAudioBtn != null) f.advPreviewAudioBtn.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
        if (f.advClearAudioBtn != null) f.advClearAudioBtn.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
        if (f.advAudioSummaryTv != null) {
            f.advAudioSummaryTv.setText(summary);
            f.advAudioSummaryTv.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
        }
        if (f.advAudioLoopSwitch != null) {
            f.advAudioLoopSwitch.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
            if (f.audioLoopSwitch != null && f.advAudioLoopSwitch.isChecked() != f.audioLoopSwitch.isChecked()) {
                f.advAudioLoopSwitch.setChecked(f.audioLoopSwitch.isChecked());
            }
        }
        if (f.advAudioWarnTv != null) {
            f.advAudioWarnTv.setText(R.string.audio_size_warning);
            f.advAudioWarnTv.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
        }
        if (f.dlgPreviewAudioTv != null) {
            f.dlgPreviewAudioTv.setText(summary);
            f.dlgPreviewAudioTv.setVisibility(showClassic ? View.VISIBLE : View.GONE);
        }
    }

    private void updatePreviewImage(OverlayForm f) {
        String mode = f.mediaTv != null ? textOf(f.mediaTv) : "";
        boolean isVid = host.rss().getString(R.string.media_video).equals(mode);
        if (f.dlgPreviewVideoTv != null) {
            String summary = isVid ? formatVideoSummary(overlayVideoPath) : "";
            f.dlgPreviewVideoTv.setText(summary);
            f.dlgPreviewVideoTv.setVisibility(!summary.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (isVid) {
            f.dlgPreviewImage.setVisibility(View.GONE);
            return;
        }
        try {
            if (overlayImageBase64 != null && !overlayImageBase64.isEmpty()
                    && host.rss().getString(R.string.media_picture).equals(mode)) {
                byte[] bytes = Base64.decode(overlayImageBase64, Base64.DEFAULT);
                Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bitmap != null) {
                    f.dlgPreviewImage.setImageBitmap(bitmap);
                    f.dlgPreviewImage.setVisibility(View.VISIBLE);
                    if (overlayImagePreviewView != null) {
                        overlayImagePreviewView.setImageBitmap(bitmap);
                        overlayImagePreviewView.setVisibility(View.VISIBLE);
                    }
                    return;
                }
            }
        } catch (Exception ignored) {
        }
        f.dlgPreviewImage.setVisibility(View.GONE);
    }

    private void setupStyleControls(View view, OverlayForm f, Runnable updatePreview) {
        styleOps.setupStyleControls(view, f, updatePreview);
    }

    private void refreshStyleLabels(OverlayForm f) {
        styleOps.refreshStyleLabels(f);
    }

    private void updateStylePreview(OverlayForm f) {
        styleOps.updateStylePreview(f);
    }

    GradientDrawable buildButtonDrawable(
            OverlayOptions.AdvWidget w) {
        return styleOps.buildButtonDrawable(w);
    }

    static String shortHex(int color) {
        return ApkOverlayStyleOps.shortHex(color);
    }

    static float parseFloatSafe(String text, float def) {
        return ApkOverlayStyleOps.parseFloatSafe(text, def);
    }

    static int parseIntSafe(String text, int def) {
        return ApkOverlayStyleOps.parseIntSafe(text, def);
    }

    static CharSequence displayText(String raw, boolean richText) {
        return ApkOverlayStyleOps.displayText(raw, richText);
    }

    static int[] snapWidget(OverlayOptions.AdvWidget self, View dragged,
                                    int lPx, int tPx, FrameLayout canvas, float density) {
        return ApkOverlayStyleOps.snapWidget(self, dragged, lPx, tPx, canvas, density);
    }

    private void refreshFontLabels(OverlayForm f) { fontOps.refreshFontLabels(f); }

    private void refreshAdvFontLabels(OverlayForm f) { fontOps.refreshAdvFontLabels(f); }

    private static Typeface loadTypeface(String font, String fontPath) { return ApkOverlayFontOps.loadTypeface(font, fontPath); }

    String widgetFontLabel(OverlayOptions.AdvWidget w) { return fontOps.widgetFontLabel(w); }

    private void showFontPickerDialog(ApkOverlayFontOps.FontApplier applier, String currentFont, String currentFontPath,
            MaterialButton labelBtn) {
        fontOps.showFontPickerDialog(applier, currentFont, currentFontPath, labelBtn);
    }

    void showFontPicker(OverlayOptions.AdvWidget w, MaterialButton fontBtn) { fontOps.showFontPicker(w, fontBtn); }

    private void pickAudioFile(ApkOverlayFontOps.AudioPicked cb) { fontOps.pickAudioFile(cb); }

    private void pickVideoFile(ApkOverlayFontOps.VideoPicked cb) { fontOps.pickVideoFile(cb); }

    static void applyWidgetTypeface(TextView tv, OverlayOptions.AdvWidget w, OverlayForm f) { ApkOverlayFontOps.applyWidgetTypeface(tv, w, f); }

    private void showToastMessageDialog(File file, List<String> selectedActivities) {
        UiStorePort.Store settings = UiPortsPrefs.uiStore().open(host.hostContext().getPackageName() + "_preferences");
        final boolean[] sign = new boolean[1];
        overlayImageBase64 = null;
        View view = LayoutInflater.from(host.hostContext()).inflate(R.layout.dialog_overlay_editor, null);

        MaterialAutoCompleteTextView modeTv = view.findViewById(R.id.overlayModeTv);
        String toast = host.rss().getString(R.string.toast);
        String dialog = host.rss().getString(R.string.dialog);
        String adv = host.rss().getString(R.string.advanced);
        String[] modes = {toast, dialog, adv};
        modeTv.setAdapter(new ArrayAdapter<>(host.hostContext(), android.R.layout.simple_dropdown_item_1line, modes));
        modeTv.setText(modes[0], false);

        LinearLayout advancedSection = view.findViewById(R.id.overlayAdvancedSection);
        FrameLayout advCanvas = view.findViewById(R.id.overlayCanvas);
        LinearLayout advProps = view.findViewById(R.id.overlayPropsBox);
        final List<OverlayOptions.AdvWidget> advWidgets = new ArrayList<>();
        final OverlayOptions.AdvWidget[] advSelected = new OverlayOptions.AdvWidget[1];
        final float advDensity = host.hostContext().getResources().getDisplayMetrics().density;
        final OverlayForm form = fillForm(view);
        ApkOverlayAdvEditor advEditor = new ApkOverlayAdvEditor(this, view, advCanvas, advProps, advWidgets, advSelected, advDensity, form);

        view.findViewById(R.id.advAddText).setOnClickListener(v -> {
            OverlayOptions.AdvWidget w = new OverlayOptions.AdvWidget();
            w.kind = "text";
            w.text = host.rss().getString(R.string.text);
            w.textSizeSp = 16f;
            w.leftDp = 16;
            w.topDp = 16 * advEditor.widgets().size();
            advEditor.widgets().add(w);
            advEditor.selected()[0] = w;
            advEditor.renderAdvRunnable().run();
            advEditor.showAdvPropsRunnable().run();
        });
        view.findViewById(R.id.advAddImage).setOnClickListener(v -> {
            OverlayOptions.AdvWidget w = new OverlayOptions.AdvWidget();
            w.kind = "image";
            w.leftDp = 16;
            w.topDp = 16 * advEditor.widgets().size();
            advEditor.widgets().add(w);
            advEditor.selected()[0] = w;
            advEditor.renderAdvRunnable().run();
            advEditor.showAdvPropsRunnable().run();
            pickImage((thumb, b64) -> {
                w.imageB64 = b64;
                advEditor.renderAdvRunnable().run();
                advEditor.showAdvPropsRunnable().run();
            });
        });
        view.findViewById(R.id.advAddButton).setOnClickListener(v -> {
            OverlayOptions.AdvWidget w = new OverlayOptions.AdvWidget();
            w.kind = "button";
            w.text = "Button";
            w.textSizeSp = 14f;
            w.btnAction = "Dismiss";
            w.leftDp = 16;
            w.topDp = 16 * advEditor.widgets().size();
            advEditor.widgets().add(w);
            advEditor.selected()[0] = w;
            advEditor.renderAdvRunnable().run();
            advEditor.showAdvPropsRunnable().run();
        });
        advEditor.showAdvPropsRunnable().run();

        LinearLayout toastSection = view.findViewById(R.id.overlayToastSection);
        TextInputEditText messageInput = view.findViewById(R.id.overlayToastMessage);
        MaterialAutoCompleteTextView durationTv = view.findViewById(R.id.overlayToastDuration);
        durationTv.setAdapter(new ArrayAdapter<>(host.hostContext(), android.R.layout.simple_dropdown_item_1line,
                new String[]{host.rss().getString(R.string.longs), host.rss().getString(R.string.shorts)}));
        MaterialAutoCompleteTextView gravityTv = view.findViewById(R.id.overlayToastGravity);
        gravityTv.setAdapter(new ArrayAdapter<>(host.hostContext(), android.R.layout.simple_dropdown_item_1line,
                new String[]{host.rss().getString(R.string.def), host.rss().getString(R.string.bottom), host.rss().getString(R.string.center), host.rss().getString(R.string.top)}));
        TextInputEditText xInput = view.findViewById(R.id.overlayToastX);
        TextInputEditText yInput = view.findViewById(R.id.overlayToastY);
        MaterialSwitch toastHtmlSwitch = view.findViewById(R.id.overlayToastHtml);
        MaterialSwitch toastB64Switch = view.findViewById(R.id.overlayToastB64);
        TextView toastPreview = view.findViewById(R.id.overlayToastPreview);
        addFormatRow(view.findViewById(R.id.toastFormatRow), messageInput);

        LinearLayout dialogSection = view.findViewById(R.id.overlayDialogSection);
        final LinearLayout dialogSection2 = view.findViewById(R.id.overlayDialogSection2);
        final LinearLayout styleSection = view.findViewById(R.id.overlayStyleSection);
        TextInputEditText dlgTitleInput = view.findViewById(R.id.overlayDlgTitle);
        TextInputEditText dlgMsgInput = view.findViewById(R.id.overlayDlgMessage);
        TextInputEditText dlgPosInput = view.findViewById(R.id.overlayDlgPos);
        MaterialAutoCompleteTextView dlgPosAction = view.findViewById(R.id.overlayDlgPosAction);
        TextInputEditText dlgPosUrl = view.findViewById(R.id.overlayDlgPosUrl);
        TextInputEditText dlgNegInput = view.findViewById(R.id.overlayDlgNeg);
        MaterialAutoCompleteTextView dlgNegAction = view.findViewById(R.id.overlayDlgNegAction);
        TextInputEditText dlgNegUrl = view.findViewById(R.id.overlayDlgNegUrl);
        TextInputEditText dlgNeuInput = view.findViewById(R.id.overlayDlgNeu);
        MaterialAutoCompleteTextView dlgNeuAction = view.findViewById(R.id.overlayDlgNeuAction);
        TextInputEditText dlgNeuUrl = view.findViewById(R.id.overlayDlgNeuUrl);
        MaterialSwitch cancelSwitch = view.findViewById(R.id.overlayDlgCancelable);
        MaterialSwitch dlgHtmlSwitch = view.findViewById(R.id.overlayDlgHtml);
        MaterialSwitch dlgB64Switch = view.findViewById(R.id.overlayDlgB64);
        TextView dlgPreviewTitle = view.findViewById(R.id.overlayDlgPreviewTitle);
        TextView dlgPreviewMsg = view.findViewById(R.id.overlayDlgPreviewMsg);
        String[] buttonActions = {host.rss().getString(R.string.dismiss), host.rss().getString(R.string.open_url)};
        ArrayAdapter<String> actionAdapter = new ArrayAdapter<>(host.hostContext(),
                android.R.layout.simple_dropdown_item_1line, buttonActions);
        dlgPosAction.setAdapter(actionAdapter);
        dlgNegAction.setAdapter(actionAdapter);
        dlgNeuAction.setAdapter(actionAdapter);
        addFormatRow(view.findViewById(R.id.dlgFormatRow), dlgMsgInput);
        attachFormatMenu(messageInput);
        attachFormatMenu(dlgMsgInput);
        attachFormatMenu(dlgTitleInput);

        Runnable updatePreview = () -> {
            try {
                if (toastSection.getVisibility() == View.VISIBLE) {
                    String text = messageInput.getText() == null ? "" : messageInput.getText().toString();
                    if (toastHtmlSwitch.isChecked()) {
                        toastPreview.setText(HtmlCompat.fromHtml(text,
                                HtmlCompat.FROM_HTML_MODE_LEGACY));
                    } else {
                        toastPreview.setText(text);
                    }
                } else {
                    String title = dlgTitleInput.getText() == null ? "" : dlgTitleInput.getText().toString();
                    String msg = dlgMsgInput.getText() == null ? "" : dlgMsgInput.getText().toString();
                    if (dlgHtmlSwitch.isChecked()) {
                        dlgPreviewTitle.setText(HtmlCompat.fromHtml(title,
                                HtmlCompat.FROM_HTML_MODE_LEGACY));
                        dlgPreviewMsg.setText(HtmlCompat.fromHtml(msg,
                                HtmlCompat.FROM_HTML_MODE_LEGACY));
                    } else {
                        dlgPreviewTitle.setText(title);
                        dlgPreviewMsg.setText(msg);
                    }
                    Typeface dlgTf = loadTypeface(form.dlgFont, form.dlgFontPath);
                    try {
                        if (dlgTf != null) {
                            dlgPreviewTitle.setTypeface(dlgTf, Typeface.BOLD);
                            dlgPreviewMsg.setTypeface(dlgTf);
                        } else {
                            AppFont.bold(dlgPreviewTitle);
                            dlgPreviewMsg.setTypeface(null);
                        }
                    } catch (Exception ignored) {
                    }
                    updateStylePreview(form);
                    updatePreviewImage(form);
                    if (form.countdownSwitch.isChecked()) {
                        int sec = 3;
                        try {
                            String secStr = form.countdownSecInput.getText() == null ? "" : form.countdownSecInput.getText().toString().trim();
                            if (!secStr.isEmpty()) {
                                sec = Math.max(1, Math.min(60, Integer.parseInt(secStr)));
                            }
                        } catch (Exception ignored) {
                        }
                        form.previewCountdownRow.setVisibility(View.VISIBLE);
                        form.previewCountdownText.setText(sec + "s");
                    } else {
                        form.previewCountdownRow.setVisibility(View.GONE);
                    }
                }
            } catch (Exception ignored) {
            }
        };
        TextWatcher previewWatcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                updatePreview.run();
            }

            public void afterTextChanged(Editable s) {
            }
        };
        messageInput.addTextChangedListener(previewWatcher);
        dlgTitleInput.addTextChangedListener(previewWatcher);
        dlgMsgInput.addTextChangedListener(previewWatcher);
        toastHtmlSwitch.setOnCheckedChangeListener((b, c) -> updatePreview.run());
        form.countdownSecInput.addTextChangedListener(previewWatcher);
        form.countdownSwitch.setOnCheckedChangeListener((b, c) -> {
            form.countdownBox.setVisibility(c ? View.VISIBLE : View.GONE);
            if (c && cancelSwitch.isChecked()) {
                cancelSwitch.setChecked(false);
            }
            updatePreview.run();
        });
        dlgHtmlSwitch.setOnCheckedChangeListener((b, c) -> {
            updatePreview.run();
            advEditor.renderAdvRunnable().run();
        });
        MaterialAutoCompleteTextView profileTv = view.findViewById(R.id.overlayProfileTv);
        refreshProfiles(form, true);
        Runnable syncModeSections = () -> {
            String mode = modeTv.getText() == null ? toast : modeTv.getText().toString();
            boolean isToast = !dialog.equals(mode) && !adv.equals(mode);
            boolean isAdvanced = adv.equals(mode);
            boolean isDialog = dialog.equals(mode);
            toastSection.setVisibility(isToast ? View.VISIBLE : View.GONE);
            dialogSection.setVisibility(isDialog ? View.VISIBLE : View.GONE);
            if (dialogSection2 != null) dialogSection2.setVisibility(isDialog ? View.VISIBLE : View.GONE);
            if (styleSection != null) styleSection.setVisibility(isToast ? View.GONE : View.VISIBLE);
            if (form.audioSection != null) form.audioSection.setVisibility(isAdvanced ? View.VISIBLE : View.GONE);
            if (isToast) stopAudioPreview(form);
            advancedSection.setVisibility(isAdvanced ? View.VISIBLE : View.GONE);
            syncAudioUi(form);
        };
        modeTv.setOnItemClickListener((p, v, pos, id) -> {
            profileTv.setText("", false);
            refreshProfiles(form, pos == 0);
            syncModeSections.run();
            updatePreview.run();
        });
        syncModeSections.run();
        setupStyleControls(view, form, updatePreview);
        activeAdvRender = advEditor.renderAdvRunnable();
        bindUrlVisibility(form);
        refreshFontLabels(form);
        refreshAdvFontLabels(form);
        if (form.dlgFontBtn != null) {
            form.dlgFontBtn.setOnClickListener(v -> showFontPickerDialog((font, path) -> {
                form.dlgFont = font;
                form.dlgFontPath = path;
                refreshFontLabels(form);
                updatePreview.run();
            }, form.dlgFont, form.dlgFontPath, form.dlgFontBtn));
        }
        if (form.advFontBtn != null) {
            form.advFontBtn.setOnClickListener(v -> showFontPickerDialog((font, path) -> {
                form.advFont = font;
                form.advFontPath = path;
                refreshAdvFontLabels(form);
                advEditor.renderAdvRunnable().run();
            }, form.advFont, form.advFontPath, form.advFontBtn));
        }
        if (form.advFontApplyAllBtn != null) {
            form.advFontApplyAllBtn.setOnClickListener(v -> {
                for (OverlayOptions.AdvWidget w : advEditor.widgets()) {
                    if (w == null || w.kind.equals("image")) continue;
                    w.font = form.advFont == null ? "" : form.advFont;
                    w.fontPath = form.advFontPath == null ? "" : form.advFontPath;
                }
                advEditor.renderAdvRunnable().run();
                advEditor.showAdvPropsRunnable().run();
                feedback(R.string.dialog_font_applied_to_all_widgets);
            });
        }
        updatePreview.run();
        profileTv.setOnItemClickListener((p, v, pos, id) -> {
            String name = profileTv.getText() == null ? "" : profileTv.getText().toString();
            if (name.isEmpty()) return;
            if (toastSection.getVisibility() == View.VISIBLE) {
                OverlayOptions.ToastOptions opts =
                        ApkOverlayToolsConversion.toToastOptions(UiPortsApkTools.apkToolsOverlayProfiles().getToast(name));
                if (opts != null) {
                    applyToast(form, opts);
                    updatePreview.run();
                }
            } else {
                OverlayOptions.DialogOptions opts =
                        ApkOverlayToolsConversion.toDialogOptions(UiPortsApkTools.apkToolsOverlayProfiles().getDialog(name));
                if (opts != null) {
                    if (advancedSection.getVisibility() == View.VISIBLE) {
                        applyAdvanced(form, advEditor.widgets(), advEditor.selected(), opts);
                        advEditor.renderAdvRunnable().run();
                        advEditor.showAdvPropsRunnable().run();
                    } else {
                        applyDialog(form, opts);
                    }
                    updatePreview.run();
                }
            }
        });
        view.findViewById(R.id.overlayProfileSave).setOnClickListener(v -> {
            boolean isToast = toastSection.getVisibility() == View.VISIBLE;
            boolean isAdvanced = advancedSection.getVisibility() == View.VISIBLE;
            TextInputLayout nameInputBox = MpFields.outlinedText(host.hostContext(), host.rss().getString(R.string.profile_name), null, false);
            EditText nameInput = nameInputBox.getEditText();
            nameInput.setSingleLine(true);
            String current = profileTv.getText() == null ? "" : profileTv.getText().toString();
            nameInput.setText(current);
            DialogUtil.confirm(BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                    .setTitle(R.string.save_profile)
                    .setView(nameInputBox)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        String profileName = nameInput.getText() == null ? ""
                                : nameInput.getText().toString().trim();
                        if (profileName.isEmpty()) {
                            feedback(R.string.enter_a_name);
                            return;
                        }
                        if (isToast) {
                            OverlayOptions.ToastOptions opts = collectToast(form);
                            if (opts == null) return;
                            UiPortsApkTools.apkToolsOverlayProfiles().putToast(profileName, ApkOverlayToolsConversion.toToastSpec(opts));
                        } else if (isAdvanced) {
                            OverlayOptions.DialogOptions opts = collectAdvanced(form, advEditor.widgets());
                            if (opts == null) return;
                            UiPortsApkTools.apkToolsOverlayProfiles().putDialog(profileName, ApkOverlayToolsConversion.toDialogSpec(opts));
                        } else {
                            OverlayOptions.DialogOptions opts = collectDialog(form);
                            if (opts == null) return;
                            UiPortsApkTools.apkToolsOverlayProfiles().putDialog(profileName, ApkOverlayToolsConversion.toDialogSpec(opts));
                        }
                        refreshProfiles(form, isToast);
                        profileTv.setText(profileName, false);
                        feedback(R.string.profile_saved);
                    }));
        });
        view.findViewById(R.id.overlayProfileDelete).setOnClickListener(v -> {
            String name = profileTv.getText() == null ? "" : profileTv.getText().toString();
            if (name.isEmpty()) return;
            boolean isToast = toastSection.getVisibility() == View.VISIBLE;
            if (isToast) UiPortsApkTools.apkToolsOverlayProfiles().removeToast(name);
            else UiPortsApkTools.apkToolsOverlayProfiles().removeDialog(name);
            profileTv.setText("", false);
            refreshProfiles(form, isToast);
        });

        overlayImageBase64 = null;
        overlayVideoPath = null;
        overlayAudioPath = null;
        stopAudioPreview(form);
        overlayImagePreviewView = view.findViewById(R.id.overlayDlgImagePreview);
        overlayImagePreviewView.setVisibility(View.GONE);
        overlayImagePreviewView.setImageBitmap(null);
        String alwaysShowLabel = host.rss().getString(R.string.always_show);
        String[] showModes = {
                alwaysShowLabel,
                host.rss().getString(R.string.show_once),
                host.rss().getString(R.string.don_t_show_again_button)
        };
        if (form.showModeTv != null) {
            form.showModeTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                    android.R.layout.simple_dropdown_item_1line, showModes));
            form.showModeTv.setText(alwaysShowLabel, false);
        }
        String mediaNoneLabel = host.rss().getString(R.string.media_none);
        String mediaPicLabel = host.rss().getString(R.string.media_picture);
        String mediaVidLabel = host.rss().getString(R.string.media_video);
        String mediaAudLabel = host.rss().getString(R.string.media_audio);
        String[] mediaModes = {mediaNoneLabel, mediaPicLabel, mediaVidLabel, mediaAudLabel};
        if (form.mediaTv != null) {
            form.mediaTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                    android.R.layout.simple_dropdown_item_1line, mediaModes));
            form.mediaTv.setText(mediaNoneLabel, false);
            form.mediaTv.setOnItemClickListener((p, v, pos, id) -> {
                if (pos == 0) {
                    overlayImageBase64 = null;
                    overlayVideoPath = null;
                    overlayAudioPath = null;
                    stopAudioPreview(form);
                } else if (pos == 1) {
                    overlayVideoPath = null;
                    stopAudioPreview(form);
                } else if (pos == 2) {
                    overlayImageBase64 = null;
                    stopAudioPreview(form);
                } else {
                    overlayImageBase64 = null;
                    overlayVideoPath = null;
                }
                syncMediaUi(form);
                updatePreview.run();
            });
        }
        syncMediaUi(form);
        if (form.pickMediaBtn != null) {
            form.pickMediaBtn.setOnClickListener(v -> {
                String sel = textOf(form.mediaTv);
                if (mediaVidLabel.equals(sel)) {
                    pickVideoFile(path -> {
                        overlayVideoPath = path;
                        overlayImageBase64 = null;
                        syncMediaUi(form);
                        updatePreview.run();
                    });
                } else if (mediaAudLabel.equals(sel)) {
                    pickAudioFile(path -> {
                        stopAudioPreview(form);
                        overlayAudioPath = path;
                        syncMediaUi(form);
                        syncAudioUi(form);
                        updatePreview.run();
                    });
                } else {
                    pickImage((thumb, b64) -> {
                        overlayImageBase64 = b64;
                        overlayVideoPath = null;
                        if (overlayImagePreviewView != null) {
                            overlayImagePreviewView.setImageBitmap(thumb);
                            overlayImagePreviewView.setVisibility(View.VISIBLE);
                        }
                        syncMediaUi(form);
                        updatePreview.run();
                    });
                }
            });
        }
        if (form.previewAudioBtn != null) {
            form.previewAudioBtn.setOnClickListener(v -> toggleAudioPreview(form));
        }
        if (form.clearAudioBtn != null) {
            form.clearAudioBtn.setOnClickListener(v -> {
                stopAudioPreview(form);
                overlayAudioPath = null;
                if (form.audioLoopSwitch != null) form.audioLoopSwitch.setChecked(false);
                syncAudioUi(form);
            });
        }
        if (form.audioLoopSwitch != null) {
            form.audioLoopSwitch.setOnCheckedChangeListener((btn, checked) -> {
                if (form.advAudioLoopSwitch != null) form.advAudioLoopSwitch.setChecked(checked);
                if (audioPreviewPlayer != null) {
                    try {
                        audioPreviewPlayer.setLooping(checked);
                    } catch (Exception ignored) {
                    }
                }
            });
        }
        if (form.advPickAudioBtn != null) {
            form.advPickAudioBtn.setOnClickListener(v -> pickAudioFile(path -> {
                stopAudioPreview(form);
                overlayAudioPath = path;
                syncAudioUi(form);
            }));
        }
        if (form.advPreviewAudioBtn != null) {
            form.advPreviewAudioBtn.setOnClickListener(v -> toggleAudioPreview(form));
        }
        if (form.advClearAudioBtn != null) {
            form.advClearAudioBtn.setOnClickListener(v -> {
                stopAudioPreview(form);
                overlayAudioPath = null;
                if (form.audioLoopSwitch != null) form.audioLoopSwitch.setChecked(false);
                if (form.advAudioLoopSwitch != null) form.advAudioLoopSwitch.setChecked(false);
                syncAudioUi(form);
            });
        }
        if (form.advAudioLoopSwitch != null) {
            form.advAudioLoopSwitch.setOnCheckedChangeListener((btn, checked) -> {
                if (form.audioLoopSwitch != null) form.audioLoopSwitch.setChecked(checked);
            });
        }
        syncAudioUi(form);

        LinearLayout posBox = view.findViewById(R.id.overlayPosBox);
        LinearLayout negBox = view.findViewById(R.id.overlayNegBox);
        LinearLayout neuBox = view.findViewById(R.id.overlayNeuBox);
        view.findViewById(R.id.overlayPosAddBtn).setOnClickListener(v -> {
            posBox.setVisibility(View.VISIBLE);
            v.setVisibility(View.GONE);
        });
        view.findViewById(R.id.overlayNegAddBtn).setOnClickListener(v -> {
            negBox.setVisibility(View.VISIBLE);
            v.setVisibility(View.GONE);
        });
        view.findViewById(R.id.overlayNeuAddBtn).setOnClickListener(v -> {
            neuBox.setVisibility(View.VISIBLE);
            v.setVisibility(View.GONE);
        });
        view.findViewById(R.id.overlayPosRemoveBtn).setOnClickListener(v -> {
            posBox.setVisibility(View.GONE);
            view.findViewById(R.id.overlayPosAddBtn).setVisibility(View.VISIBLE);
        });
        view.findViewById(R.id.overlayNegRemoveBtn).setOnClickListener(v -> {
            negBox.setVisibility(View.GONE);
            view.findViewById(R.id.overlayNegAddBtn).setVisibility(View.VISIBLE);
        });
        view.findViewById(R.id.overlayNeuRemoveBtn).setOnClickListener(v -> {
            neuBox.setVisibility(View.GONE);
            view.findViewById(R.id.overlayNeuAddBtn).setVisibility(View.VISIBLE);
        });

        if (form.hookMethodTv != null) {
            form.hookMethodTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                    android.R.layout.simple_dropdown_item_1line,
                    new String[]{"onCreate", "onResume"}));
            form.hookMethodTv.setText("onCreate", false);
        }

        MaterialCheckBox autosign = view.findViewById(R.id.overlayAutosign);
        autosign.setChecked(sign[0] = UiPortsApkTools.apkToolsSigning().defaultAutoSign());
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        view.findViewById(R.id.overlaySignSettings).setOnClickListener(uiHelper.showSignSettingsDialog());
        activeOverlayForm = form;

        var overlayDialog = DialogUtil.confirm(BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                .setTitle(R.string.toast_dialog)
                .setView(view)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    OverlayOptions.ToastOptions to = null;
                    OverlayOptions.DialogOptions dlg = null;
                    if (advancedSection.getVisibility() == View.VISIBLE) {
                        dlg = collectAdvanced(form, advEditor.widgets());
                        if (dlg == null) return;
                    } else if (toastSection.getVisibility() == View.VISIBLE) {
                        to = collectToast(form);
                        if (to == null) return;
                    } else {
                        dlg = collectDialog(form);
                        if (dlg == null) return;
                    }
                    stopAudioPreview(form);
                    runAddOverlay(file, selectedActivities, to, dlg, sign[0]);
                })
                .setNegativeButton(android.R.string.cancel, null));
        overlayDialog.setOnDismissListener(d -> {
            stopAudioPreview(form);
            host.setImagePickCallback(null);
            pendingImagePick = null;
            activeOverlayForm = null;
            activeAdvRender = null;
            overlayImageBase64 = null;
            overlayVideoPath = null;
            overlayAudioPath = null;
        });
        KeyboardUtil.resizeForIme(overlayDialog);
    }

    private void syncUrlBox(MaterialAutoCompleteTextView actionTv, TextInputEditText urlInput) {
        if (actionTv == null || urlInput == null || !(urlInput.getParent() instanceof View)) return;
        boolean open = isActionOpenUrl(actionTv.getText());
        ((View) urlInput.getParent()).setVisibility(open ? View.VISIBLE : View.GONE);
    }

    private void syncUrlBoxes(OverlayForm f) {
        if (f == null) return;
        syncUrlBox(f.posAction, f.posUrl);
        syncUrlBox(f.negAction, f.negUrl);
        syncUrlBox(f.neuAction, f.neuUrl);
    }

    private void bindUrlVisibility(OverlayForm f) {
        MaterialAutoCompleteTextView[] actions = {f.posAction, f.negAction, f.neuAction};
        for (MaterialAutoCompleteTextView actionTv : actions) {
            if (actionTv == null) continue;
            actionTv.setOnItemClickListener((p, v, pos, id) -> syncUrlBoxes(f));
        }
        syncUrlBoxes(f);
    }

    private String actionUrl(MaterialAutoCompleteTextView actionTv, TextInputEditText urlInput, boolean[] badUrl) {
        try {
            if (isActionOpenUrl(actionTv.getText())) {
                String url = urlInput.getText() == null ? "" : urlInput.getText().toString().trim();
                if (url.isEmpty() || url.equals("https://") || url.equals("http://")) {
                    feedback(R.string.enter_a_url_or_set_the_button_to_dismiss);
                    badUrl[0] = true;
                    return null;
                }
                return url;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    void addFormatRow(LinearLayout row, EditText target) {
        formatOps.addFormatRow(row, target);
    }

    void showColorWheel(int initialArgb, ApkOverlayFormatOps.ColorPicked onApply) {
        formatOps.showColorWheel(initialArgb, onApply);
    }

    void showColorWheelDialog(EditText target, int snapshotStart, int snapshotEnd) {
        formatOps.showColorWheelDialog(target, snapshotStart, snapshotEnd);
    }

    private static int clampOffset(String text) {
        return ExitCodeTextRules.defaultInstance.clampOffset(text);
    }

    private void runAddToast(File file, List<String> selectedActivities, String message, boolean sign) {
        OverlayOptions.ToastOptions toast = new OverlayOptions.ToastOptions();
        toast.message = message;
        runAddOverlay(file, selectedActivities, toast, null, sign);
    }

    private void runAddOverlay(File file, List<String> selectedActivities,
                               OverlayOptions.ToastOptions toast,
                               OverlayOptions.DialogOptions dialog, boolean sign) {
        ApkSigningApi.SigningKey[] signer = new ApkSigningApi.SigningKey[1];
        Runnable doAdd = () -> {
            ProgressManager pm = new ProgressManager(((android.app.Activity) host.hostContext()), false)
                    .setOperation(R.string.saving)
                    .setFile(file.getName())
                    .setProgress(0, 100)
                    .setCancellable(true)
                    .setHideable(true)
                    .show();
            APKLogger logger = pm.getLogger();
            Future<?> future = AppExecutors.io().submit(() -> {
                File result = null;
                try {
                    pm.control().checkpoint();
                    pm.setProgress(15, 100);
                    result = UiPortsApkTools.apkToolsOverlayInjector().injectOverlays(
                            file, selectedActivities, ApkOverlayToolsConversion.toToastSpec(toast), ApkOverlayToolsConversion.toDialogSpec(dialog),
                            logger::logMessage);
                    pm.control().checkpoint();
                    pm.setProgress(sign ? 65 : 100, 100);
                    if (sign) signer[0].signApkPreAligned(result, result, pm, 65, 100);
                    host.mainHandler().post(host::refreshAllPanes);
                } catch (OutOfMemoryError oom) {
                    if (result != null) //noinspection ResultOfMethodCallIgnored
                        result.delete();
                    System.gc();
                    AppExecutors.runOnUiIfAlive(((android.app.Activity) host.hostContext()), () -> new ErrorUtil(((android.app.Activity) host.hostContext())).showError(
                            new OutOfMemoryError(host.hostContext().getString(R.string.out_of_memory_operation))));
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                        if (result != null) //noinspection ResultOfMethodCallIgnored
                            result.delete();
                        AppExecutors.runOnUiIfAlive(host.hostContext(), () ->
                                feedback(host.hostContext().getString(R.string.cancelled)));
                        return;
                    }
                    new ErrorUtil(((android.app.Activity) host.hostContext())).showError(e);
                } finally {
                    logger.close();
                    pm.onFinished();
                    pm.dismiss();
                }
            });
            pm.bindFuture(future);
        };
        if (sign) ReGatewayHolder.gateway().apkSigningApi().requireSigningKey(((androidx.appcompat.app.AppCompatActivity) host.hostContext()), sw -> {
            signer[0] = sw;
            doAdd.run();
        }); else doAdd.run();
    }

    public void showRemoveAllToastsDialog(File file) {
        UiStorePort.Store settings = UiPortsPrefs.uiStore().open(host.hostContext().getPackageName() + "_preferences");
        final boolean[] sign = new boolean[1];
        LinearLayout layout = new LinearLayout(host.hostContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        layout.setPadding(pad, pad, pad, 0);

        CheckBox autosign = new CheckBox(host.hostContext());
        autosign.setText(R.string.auto_sign);
        autosign.setChecked(sign[0] = UiPortsApkTools.apkToolsSigning().defaultAutoSign());
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        layout.addView(autosign);

        MaterialButton signSettings = UiButtons.create(
                host.hostContext(), R.string.sign_set, R.drawable.baseline_settings_24, UiButtons.Variant.OUTLINED);
        signSettings.setOnClickListener(uiHelper.showSignSettingsDialog());
        LinearLayout.LayoutParams ssLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ssLp.topMargin = dp(4);
        layout.addView(signSettings, ssLp);

        DialogUtil.confirm(BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                .setTitle(R.string.remove_all_toasts)
                .setMessage(R.string.remove_toasts_info)
                .setView(layout)
                .setPositiveButton(R.string.remove, (dialog, which) -> runRemoveAllToasts(file, sign[0]))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void runRemoveAllToasts(File file, boolean sign) {
        ApkSigningApi.SigningKey[] signer = new ApkSigningApi.SigningKey[1];
        Runnable doRemove = () -> {
            ProgressManager pm = new ProgressManager(((android.app.Activity) host.hostContext()), false)
                    .setOperation(R.string.remove_all_toasts)
                    .setFile(file.getName())
                    .setProgress(0, 100)
                    .setCancellable(true)
                    .setHideable(true)
                    .show();
            APKLogger logger = pm.getLogger();
            Future<?> future = AppExecutors.io().submit(() -> {
                File result = null;
                try {
                    pm.control().checkpoint();
                    pm.setProgress(15, 100);
                    result = UiPortsApkTools.apkToolsOverlayInjector().removeAllToasts(file, logger::logMessage);
                    pm.control().checkpoint();
                    pm.setProgress(sign ? 65 : 100, 100);
                    if (sign) signer[0].signApkPreAligned(result, result, pm, 65, 100);
                    host.mainHandler().post(host::refreshAllPanes);
                } catch (OutOfMemoryError oom) {
                    if (result != null) //noinspection ResultOfMethodCallIgnored
                        result.delete();
                    System.gc();
                    AppExecutors.runOnUiIfAlive(((android.app.Activity) host.hostContext()), () -> new ErrorUtil(((android.app.Activity) host.hostContext())).showError(
                            new OutOfMemoryError(host.hostContext().getString(R.string.out_of_memory_operation))));
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                        if (result != null) //noinspection ResultOfMethodCallIgnored
                            result.delete();
                        AppExecutors.runOnUiIfAlive(host.hostContext(), () ->
                                feedback(host.hostContext().getString(R.string.cancelled)));
                        return;
                    }
                    new ErrorUtil(((android.app.Activity) host.hostContext())).showError(e);
                } finally {
                    logger.close();
                    pm.onFinished();
                    pm.dismiss();
                }
            });
            pm.bindFuture(future);
        };
        if (sign) ReGatewayHolder.gateway().apkSigningApi().requireSigningKey(((androidx.appcompat.app.AppCompatActivity) host.hostContext()), sw -> {
            signer[0] = sw;
            doRemove.run();
        }); else doRemove.run();
    }
    public String getPackageNameFromApk(String filePath) {
        return UiPortsApkTools.apkToolsInfoQuery().packageNameOf(filePath);
    }
}
