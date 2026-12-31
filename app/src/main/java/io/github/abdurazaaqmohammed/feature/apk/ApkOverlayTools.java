package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkActivityEntry;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkOverlayInjector;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayDialogSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayToastSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayWidgetSpec;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.re.api.ApkSigningApi;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;

import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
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

    private final Host host;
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

    private int dp(int dp) {
        return (int) (dp * host.hostContext().getResources().getDisplayMetrics().density + 0.5f);
    }

    private void feedback(CharSequence message) {
        if (host == null || !host.uiAlive()) return;
        host.feedback(message);
    }

    private void feedback(@androidx.annotation.StringRes int resId) { feedback(host.hostContext().getString(resId)); }

    private ImageView overlayImagePreviewView;
    private String overlayImageBase64;
    private String overlayVideoPath;
    private String overlayAudioPath;
    private android.media.MediaPlayer audioPreviewPlayer;
    private OverlayForm activeOverlayForm;
    private Runnable activeAdvRender;
    private static OverlayInjectorUtil.AdvWidget styleClipboard;

    private static void pasteStyle(OverlayInjectorUtil.AdvWidget dst,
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

    private void renderAdvSafe() {
        if (activeAdvRender != null) activeAdvRender.run();
    }

    static int imagePlaceholderColor(android.content.Context context) {
        return MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorSurfaceVariant, 0xFF9E9E9E);
    }

    private interface ImagePicked {
        void onImage(Bitmap thumb, String base64);
    }

    private ImagePicked pendingImagePick;

    private void pickImage(ImagePicked cb) {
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
        List<ApkActivityEntry> activities = ServiceLocator.get().apkToolsOverlayInjector().listActivities(filePath);
        if (activities.isEmpty()) {
            feedback(host.hostContext().getString(R.string.overlay_no_activities));
            return;
        }
        String packageName = ServiceLocator.get().apkToolsInfoQuery().packageNameOf(filePath);
        String mainActivity = ServiceLocator.get().apkToolsOverlayInjector().findMainLauncherActivity(filePath, packageName);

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

    private static class OverlayForm {
        MaterialAutoCompleteTextView modeTv;
        MaterialAutoCompleteTextView durationTv;
        MaterialAutoCompleteTextView gravityTv;
        MaterialAutoCompleteTextView posAction;
        MaterialAutoCompleteTextView negAction;
        MaterialAutoCompleteTextView neuAction;
        MaterialAutoCompleteTextView profileTv;
        TextInputEditText messageInput;
        TextInputEditText xInput;
        TextInputEditText yInput;
        TextInputEditText titleInput;
        TextInputEditText msgInput;
        TextInputEditText posInput;
        TextInputEditText posUrl;
        TextInputEditText negInput;
        TextInputEditText negUrl;
        TextInputEditText neuInput;
        TextInputEditText neuUrl;
        MaterialSwitch toastHtml;
        MaterialSwitch toastB64;
        MaterialSwitch cancelSwitch;
        MaterialAutoCompleteTextView showModeTv;
        MaterialSwitch movableSwitch;
        MaterialSwitch countdownSwitch;
        View countdownBox;
        TextInputEditText countdownSecInput;
        View previewCountdownRow;
        TextView previewCountdownText;
        MaterialAutoCompleteTextView mediaTv;
        LinearLayout mediaBox;
        MaterialButton pickMediaBtn;
        TextView videoSummaryTv;
        TextView videoWarnTv;
        LinearLayout audioSection;
        MaterialButton previewAudioBtn;
        MaterialButton clearAudioBtn;
        TextView audioSummaryTv;
        TextView audioWarnTv;
        MaterialSwitch audioLoopSwitch;
        MaterialButton advPickAudioBtn;
        MaterialButton advPreviewAudioBtn;
        MaterialButton advClearAudioBtn;
        TextView advAudioSummaryTv;
        TextView advAudioWarnTv;
        MaterialSwitch advAudioLoopSwitch;
        TextView dlgPreviewAudioTv;
        MaterialSwitch dlgHtml;
        MaterialSwitch dlgB64;
        LinearLayout toastSection;
        LinearLayout dialogSection;
        LinearLayout posBox;
        LinearLayout negBox;
        LinearLayout neuBox;
        TextView toastPreview;
        TextView dlgPreviewTitle;
        TextView dlgPreviewMsg;
        ImageView dlgPreviewImage;
        TextView dlgPreviewVideoTv;
        LinearLayout dlgPreviewBox;
        MaterialSwitch bgSwitch;
        MaterialSwitch animSwitch;
        MaterialButton bg1Btn;
        MaterialButton bg2Btn;
        MaterialButton borderColorBtn;
        LinearLayout animColorsRow;
        final ArrayList<Integer> animColors = new ArrayList<>(
                Arrays.asList(-16776961, -65536));
        Runnable renderAnimChips;
        MaterialButton titleColorBtn;
        TextInputEditText titleColorHex;
        MaterialSwitch rainbowSwitch;
        View animBox;
        MaterialButton dlgFontBtn;
        MaterialButton advFontBtn;
        MaterialButton advFontApplyAllBtn;
        MaterialSwitch advSnapSwitch;
        String dlgFont = "";
        String dlgFontPath = "";
        String advFont = "";
        String advFontPath = "";
        MaterialAutoCompleteTextView orientTv;
        TextInputEditText radiusInput;
        TextInputEditText borderWidthInput;
        TextInputEditText speedInput;
        int bgC1 = -1;
        int bgC2;
        boolean bgC2set;
        int orient;
        float radiusDp = 16f;
        float borderDp;
        int borderC = -1;
        boolean animOn;
        int animMs = 500;
        int titleC;
        MaterialAutoCompleteTextView hookMethodTv;
        MaterialSwitch protectCodeSwitch;
    }

    private OverlayForm fillForm(View view) {
        OverlayForm f = new OverlayForm();
        f.modeTv = view.findViewById(R.id.overlayModeTv);
        f.durationTv = view.findViewById(R.id.overlayToastDuration);
        f.gravityTv = view.findViewById(R.id.overlayToastGravity);
        f.posAction = view.findViewById(R.id.overlayDlgPosAction);
        f.negAction = view.findViewById(R.id.overlayDlgNegAction);
        f.neuAction = view.findViewById(R.id.overlayDlgNeuAction);
        f.profileTv = view.findViewById(R.id.overlayProfileTv);
        f.messageInput = view.findViewById(R.id.overlayToastMessage);
        f.xInput = view.findViewById(R.id.overlayToastX);
        f.yInput = view.findViewById(R.id.overlayToastY);
        f.titleInput = view.findViewById(R.id.overlayDlgTitle);
        f.msgInput = view.findViewById(R.id.overlayDlgMessage);
        f.posInput = view.findViewById(R.id.overlayDlgPos);
        f.posUrl = view.findViewById(R.id.overlayDlgPosUrl);
        f.negInput = view.findViewById(R.id.overlayDlgNeg);
        f.negUrl = view.findViewById(R.id.overlayDlgNegUrl);
        f.neuInput = view.findViewById(R.id.overlayDlgNeu);
        f.neuUrl = view.findViewById(R.id.overlayDlgNeuUrl);
        f.toastHtml = view.findViewById(R.id.overlayToastHtml);
        f.toastB64 = view.findViewById(R.id.overlayToastB64);
        f.cancelSwitch = view.findViewById(R.id.overlayDlgCancelable);
        f.showModeTv = view.findViewById(R.id.overlayDlgShowModeTv);
        f.movableSwitch = view.findViewById(R.id.overlayDlgMovable);
        f.countdownSwitch = view.findViewById(R.id.overlayDlgCountdown);
        f.countdownBox = view.findViewById(R.id.overlayDlgCountdownBox);
        f.countdownSecInput = view.findViewById(R.id.overlayDlgCountdownSec);
        f.previewCountdownRow = view.findViewById(R.id.overlayDlgPreviewCountdownRow);
        f.previewCountdownText = view.findViewById(R.id.overlayDlgPreviewCountdownText);
        f.mediaTv = view.findViewById(R.id.overlayDlgMediaTv);
        f.mediaBox = view.findViewById(R.id.overlayDlgMediaBox);
        f.pickMediaBtn = view.findViewById(R.id.overlayDlgPickMediaBtn);
        f.videoSummaryTv = view.findViewById(R.id.overlayDlgVideoSummary);
        f.videoWarnTv = view.findViewById(R.id.overlayDlgVideoWarn);
        f.audioSection = view.findViewById(R.id.overlayAudioSection);
        f.previewAudioBtn = view.findViewById(R.id.overlayDlgPreviewAudioBtn);
        f.clearAudioBtn = view.findViewById(R.id.overlayDlgClearAudioBtn);
        f.audioSummaryTv = view.findViewById(R.id.overlayDlgAudioSummary);
        f.audioWarnTv = view.findViewById(R.id.overlayDlgAudioWarn);
        f.audioLoopSwitch = view.findViewById(R.id.overlayDlgAudioLoop);
        f.advPickAudioBtn = view.findViewById(R.id.overlayAdvPickAudioBtn);
        f.advPreviewAudioBtn = view.findViewById(R.id.overlayAdvPreviewAudioBtn);
        f.advClearAudioBtn = view.findViewById(R.id.overlayAdvClearAudioBtn);
        f.advAudioSummaryTv = view.findViewById(R.id.overlayAdvAudioSummary);
        f.advAudioWarnTv = view.findViewById(R.id.overlayAdvAudioWarn);
        f.advAudioLoopSwitch = view.findViewById(R.id.overlayAdvAudioLoop);
        f.dlgPreviewAudioTv = view.findViewById(R.id.overlayDlgPreviewAudioTv);
        f.dlgHtml = view.findViewById(R.id.overlayDlgHtml);
        f.dlgB64 = view.findViewById(R.id.overlayDlgB64);
        f.hookMethodTv = view.findViewById(R.id.overlayHookMethod);
        f.protectCodeSwitch = view.findViewById(R.id.overlayProtectCode);
        f.toastSection = view.findViewById(R.id.overlayToastSection);
        f.dialogSection = view.findViewById(R.id.overlayDialogSection);
        f.posBox = view.findViewById(R.id.overlayPosBox);
        f.negBox = view.findViewById(R.id.overlayNegBox);
        f.neuBox = view.findViewById(R.id.overlayNeuBox);
        f.toastPreview = view.findViewById(R.id.overlayToastPreview);
        f.dlgPreviewTitle = view.findViewById(R.id.overlayDlgPreviewTitle);
        f.dlgPreviewMsg = view.findViewById(R.id.overlayDlgPreviewMsg);
        f.dlgPreviewImage = view.findViewById(R.id.overlayDlgPreviewImage);
        f.dlgPreviewVideoTv = view.findViewById(R.id.overlayDlgPreviewVideoTv);
        f.dlgPreviewBox = view.findViewById(R.id.overlayDlgPreviewBox);
        f.bgSwitch = view.findViewById(R.id.overlayBgSwitch);
        f.animSwitch = view.findViewById(R.id.overlayAnimSwitch);
        f.bg1Btn = view.findViewById(R.id.overlayBg1Btn);
        f.bg2Btn = view.findViewById(R.id.overlayBg2Btn);
        f.borderColorBtn = view.findViewById(R.id.overlayBorderColorBtn);
        f.animColorsRow = view.findViewById(R.id.overlayAnimColorsRow);
        f.titleColorBtn = view.findViewById(R.id.overlayTitleColorBtn);
        f.titleColorHex = view.findViewById(R.id.overlayTitleColorHex);
        f.rainbowSwitch = view.findViewById(R.id.overlayRainbowSwitch);
        f.animBox = view.findViewById(R.id.overlayAnimBox);
        f.dlgFontBtn = view.findViewById(R.id.overlayDlgFontBtn);
        f.advFontBtn = view.findViewById(R.id.advFontBtn);
        f.advFontApplyAllBtn = view.findViewById(R.id.advFontApplyAllBtn);
        f.advSnapSwitch = view.findViewById(R.id.advSnapSwitch);
        f.orientTv = view.findViewById(R.id.overlayOrientTv);
        f.radiusInput = view.findViewById(R.id.overlayRadiusInput);
        f.borderWidthInput = view.findViewById(R.id.overlayBorderWidthInput);
        f.speedInput = view.findViewById(R.id.overlaySpeedInput);
        return f;
    }

    private static String textOf(EditText e) {
        return e != null && e.getText() != null ? e.getText().toString() : "";
    }

    private boolean isActionOpenUrl(CharSequence text) {
        if (text == null) return false;
        String s = text.toString();
        return s.equals(host.rss().getString(R.string.open_url)) || "Open URL".equals(s);
    }

    private OverlayInjectorUtil.ToastOptions collectToast(OverlayForm f) {
        OverlayInjectorUtil.ToastOptions toast = new OverlayInjectorUtil.ToastOptions();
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

    private void applyBehaviorToOptions(OverlayForm f, OverlayInjectorUtil.DialogOptions dlg) {
        String showMode = textOf(f.showModeTv);
        String showOnceLabel = host.rss().getString(R.string.show_once);
        String dontShowLabel = host.rss().getString(R.string.don_t_show_again_button);
        dlg.showOnce = showOnceLabel.equals(showMode);
        dlg.dontShowAgain = dontShowLabel.equals(showMode);
        dlg.draggable = f.movableSwitch != null && f.movableSwitch.isChecked();
        dlg.hookMethod = selectedHookMethod(f);
        dlg.protectCode = f.protectCodeSwitch != null && f.protectCodeSwitch.isChecked();
    }

    private OverlayInjectorUtil.DialogOptions collectDialog(OverlayForm f) {
        OverlayInjectorUtil.DialogOptions dlg = new OverlayInjectorUtil.DialogOptions();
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

    private OverlayInjectorUtil.DialogOptions collectAdvanced(OverlayForm f,
                                                              List<OverlayInjectorUtil.AdvWidget> widgets) {
        if (widgets == null || widgets.isEmpty()) {
            feedback(host.hostContext().getString(R.string.overlay_add_widget_first));
            return null;
        }
        OverlayInjectorUtil.DialogOptions dlg = new OverlayInjectorUtil.DialogOptions();
        dlg.advanced = true;
        dlg.widgets = new ArrayList<>();
        for (OverlayInjectorUtil.AdvWidget w : widgets) {
            OverlayInjectorUtil.AdvWidget copy = copyAdvWidget(w);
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
        for (OverlayInjectorUtil.AdvWidget w : dlg.widgets) {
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

    private void collectStyle(OverlayForm f, OverlayInjectorUtil.DialogOptions dlg) {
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

    private void applyAdvanced(OverlayForm f, List<OverlayInjectorUtil.AdvWidget> widgets,
                               OverlayInjectorUtil.AdvWidget[] selected,
                               OverlayInjectorUtil.DialogOptions o) {
        applyDialog(f, o);
        widgets.clear();
        if (o.widgets != null) {
            for (OverlayInjectorUtil.AdvWidget w : o.widgets) {
                OverlayInjectorUtil.AdvWidget copy = copyAdvWidget(w);
                if (copy != null) widgets.add(copy);
            }
        }
        f.advFont = o.dlgFont == null ? "" : o.dlgFont;
        f.advFontPath = o.dlgFontPath == null ? "" : o.dlgFontPath;
        refreshAdvFontLabels(f);
        selected[0] = null;
    }

    private static void setText(EditText e, String s) {
        if (e != null) e.setText(s == null ? "" : s);
    }

    private static void applyProtectionUi(OverlayForm f, String hookMethod, boolean protectCode) {
        if (f.hookMethodTv != null) {
            f.hookMethodTv.setText("onResume".equals(hookMethod) ? "onResume" : "onCreate", false);
        }
        if (f.protectCodeSwitch != null) {
            f.protectCodeSwitch.setChecked(protectCode);
        }
    }

    private void applyToast(OverlayForm f, OverlayInjectorUtil.ToastOptions o) {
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

    private void applyDialog(OverlayForm f, OverlayInjectorUtil.DialogOptions o) {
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
                    ? ServiceLocator.get().apkToolsOverlayProfiles().toastNames()
                    : ServiceLocator.get().apkToolsOverlayProfiles().dialogNames();
            f.profileTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                    android.R.layout.simple_dropdown_item_1line, names));
        } catch (Exception ignored) {
        }
    }

    private void attachFormatMenu(EditText target) {
        if (target == null) return;
        target.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                menu.add(0, 101, 0, R.string.bold);
                menu.add(0, 102, 1, R.string.italic);
                menu.add(0, 103, 2, R.string.underline);
                menu.add(0, 104, 3, R.string.color);
                menu.add(0, 105, 4, android.R.string.copy);
                menu.add(0, 106, 5, android.R.string.cut);
                menu.add(0, 107, 6, android.R.string.paste);
                menu.add(0, 108, 7, R.string.share_text);
                menu.add(0, 109, 8, android.R.string.selectAll);
                return true;
            }

            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return false;
            }

            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                int start = target.getSelectionStart();
                int end = target.getSelectionEnd();
                if (start < 0 || end < 0) return false;
                if (start > end) {
                    int tmp = start;
                    start = end;
                    end = tmp;
                }
                switch (item.getItemId()) {
                    case 101:
                        wrapRange(target, start, end, "<b>", "</b>");
                        break;
                    case 102:
                        wrapRange(target, start, end, "<i>", "</i>");
                        break;
                    case 103:
                        wrapRange(target, start, end, "<u>", "</u>");
                        break;
                    case 104:
                        mode.finish();
                        showColorWheelDialog(target, start, end);
                        return true;
                    case 105:
                        copyRange(start, end);
                        break;
                    case 106:
                        copyRange(start, end);
                        replaceRange(start, end, "");
                        break;
                    case 107:
                        pasteAt(start, end);
                        break;
                    case 108: {
                        String text = start == end ? textOf(target)
                                : target.getText().toString().substring(start, end);
                        Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, text);
                        host.hostContext().startActivity(Intent.createChooser(share, "Share"));
                        break;
                    }
                    case 109:
                        target.selectAll();
                        return true;
                    default:
                        return false;
                }
                mode.finish();
                return true;
            }

            public void onDestroyActionMode(ActionMode mode) {
            }

            private void copyRange(int start, int end) {
                try {
                    String text = target.getText().toString().substring(start, end);
                    ClipboardManager cm = (ClipboardManager)
                            host.hostContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("text", text));
                    feedback(host.hostContext().getString(R.string.copied_style));
                } catch (Exception ignored) {
                }
            }

            private void replaceRange(int start, int end, String replacement) {
                try {
                    Editable text = target.getText();
                    if (text != null) text.replace(start, end, replacement);
                } catch (Exception ignored) {
                }
            }

            private void pasteAt(int start, int end) {
                try {
                    ClipboardManager cm = (ClipboardManager)
                            host.hostContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) return;
                    CharSequence paste = cm.getPrimaryClip().getItemAt(0).coerceToText(host.hostContext());
                    if (paste != null) replaceRange(start, end, paste.toString());
                } catch (Exception ignored) {
                }
            }
        });
    }

    private static void wrapRange(EditText target, int start, int end, String open, String close) {
        if (target == null || target.getText() == null) return;
        try {
            Editable text = target.getText();
            int len = text.length();
            start = Math.max(0, Math.min(start, len));
            end = Math.max(0, Math.min(end, len));
            if (start == end) {
                text.insert(start, open + close);
                target.setSelection(start + open.length());
            } else {
                text.insert(end, close);
                text.insert(start, open);
                target.setSelection(end + open.length() + close.length());
            }
        } catch (Exception ignored) {
        }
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
        View styleBox = view.findViewById(R.id.overlayStyleBox);
        view.findViewById(R.id.overlayStyleToggle).setOnClickListener(v -> {
            boolean show = styleBox.getVisibility() != View.VISIBLE;
            styleBox.setVisibility(show ? View.VISIBLE : View.GONE);
        });
        String[] orients = {"Top to bottom", "Left to right", "Top-left to bottom-right", "Bottom-left to top-right"};
        f.orientTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                android.R.layout.simple_dropdown_item_1line, orients));
        f.orientTv.setText(orients[0], false);
        f.bg1Btn.setOnClickListener(v -> showColorWheel(f.bgC1, (argb, hex) -> {
            f.bgC1 = argb;
            refreshStyleLabels(f);
            updatePreview.run();
        }));
        f.bg2Btn.setOnClickListener(v -> showColorWheel(f.bgC2set ? f.bgC2 : -16776961, (argb, hex) -> {
            f.bgC2 = argb;
            f.bgC2set = true;
            refreshStyleLabels(f);
            updatePreview.run();
        }));
        f.bg2Btn.setOnLongClickListener(v -> {
            f.bgC2set = false;
            refreshStyleLabels(f);
            updatePreview.run();
            feedback(host.hostContext().getString(R.string.overlay_gradient_cleared));
            return true;
        });
        f.borderColorBtn.setOnClickListener(v -> showColorWheel(f.borderC, (argb, hex) -> {
            f.borderC = argb;
            refreshStyleLabels(f);
            updatePreview.run();
        }));
        f.renderAnimChips = () -> {
            if (f.animColorsRow == null) return;
            f.animColorsRow.removeAllViews();
            if (f.animColors.size() < 2) {
                while (f.animColors.size() < 2) f.animColors.add(f.animColors.isEmpty() ? -16776961 : -65536);
            }
            for (int i = 0; i < f.animColors.size(); i++) {
                final int idx = i;
                int color = f.animColors.get(idx);
                MaterialButton chip = UiButtons.create(host.hostContext(), "", UiButtons.Variant.PRIMARY);
                chip.setCornerRadius(dp(24));
                try {
                    chip.setBackgroundTintList(ColorStateList.valueOf(color));
                } catch (Exception ignored) {
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(48), dp(48));
                int m = dp(4);
                lp.setMargins(m, 0, m, 0);
                chip.setLayoutParams(lp);
                chip.setOnClickListener(x -> showColorWheel(color, (argb, hex) -> {
                    f.animColors.set(idx, argb);
                    f.renderAnimChips.run();
                    updatePreview.run();
                }));
                chip.setOnLongClickListener(x -> {
                    if (f.animColors.size() > 2) {
                        f.animColors.remove(idx);
                        f.renderAnimChips.run();
                        updatePreview.run();
                    } else {
                        feedback(host.hostContext().getString(R.string.overlay_need_two_colors));
                    }
                    return true;
                });
                f.animColorsRow.addView(chip);
            }
            MaterialButton add = UiButtons.create(host.hostContext(), "", UiButtons.Variant.PRIMARY);
            add.setBackgroundResource(R.drawable.add_24px);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(48), dp(48));
            int am = dp(4);
            alp.setMargins(am, 0, am, 0);
            add.setLayoutParams(alp);
            add.setOnClickListener(x -> showColorWheel(-65536, (argb, hex) -> {
                f.animColors.add(argb);
                f.renderAnimChips.run();
                updatePreview.run();
            }));
            f.animColorsRow.addView(add);
        };
        f.renderAnimChips.run();
        f.titleColorBtn.setOnClickListener(v -> showColorWheel(f.titleC == 0 ? -16777216 : f.titleC, (argb, hex) -> {
            f.titleC = argb;
            if (f.titleColorHex != null) f.titleColorHex.setText(hex);
            refreshStyleLabels(f);
            updatePreview.run();
        }));
        f.titleColorBtn.setOnLongClickListener(v -> {
            f.titleC = 0;
            if (f.titleColorHex != null) f.titleColorHex.setText("");
            refreshStyleLabels(f);
            updatePreview.run();
            return true;
        });
        if (f.titleColorHex != null) {
            f.titleColorHex.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                public void onTextChanged(CharSequence s, int a, int b, int c) {
                    int parsed = parseHexColor(s.toString(), 0);
                    if (parsed != 0 || s.toString().trim().isEmpty()) {
                        f.titleC = parsed;
                        refreshStyleLabels(f);
                        updatePreview.run();
                    }
                }

                public void afterTextChanged(Editable s) {
                }
            });
        }
        f.bgSwitch.setOnCheckedChangeListener((b, c) -> updatePreview.run());
        f.animSwitch.setOnCheckedChangeListener((b, c) -> {
            f.animOn = c;
            if (f.animBox != null) f.animBox.setVisibility(c ? View.VISIBLE : View.GONE);
            updatePreview.run();
        });
        if (f.animBox != null) {
            f.animBox.setVisibility(f.animSwitch.isChecked() ? View.VISIBLE : View.GONE);
        }
        TextWatcher styleWatcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                updatePreview.run();
            }

            public void afterTextChanged(Editable s) {
            }
        };
        f.radiusInput.addTextChangedListener(styleWatcher);
        f.borderWidthInput.addTextChangedListener(styleWatcher);
        f.speedInput.addTextChangedListener(styleWatcher);
        refreshStyleLabels(f);
    }

    private static String shortHex(int color) { return OverlayPathRules.defaultInstance.shortHex(color); }

    private void refreshStyleLabels(OverlayForm f) {
        f.bg1Btn.setText(host.hostContext().getString(R.string.bg_format, shortHex(f.bgC1)));
        f.bg2Btn.setText(f.bgC2set ? host.hostContext().getString(R.string.grad_format, shortHex(f.bgC2)) : host.hostContext().getString(R.string.gradient_none));
        f.borderColorBtn.setText(host.hostContext().getString(R.string.border_format, shortHex(f.borderC)));
        if (f.titleColorBtn != null) {
            f.titleColorBtn.setText("");
            try {
                if (f.titleC == 0) {
                    f.titleColorBtn.setBackgroundTintList(null);
                } else {
                    f.titleColorBtn.setBackgroundTintList(
                            ColorStateList.valueOf(f.titleC));
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static int parseHexColor(String text, int def) { return OverlayErrorRules.defaultInstance.parseHexColor(text, def); }

    private static float parseFloatSafe(String text, float def) {
        try {
            return Float.parseFloat(text.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static int parseIntSafe(String text, int def) { return OverlayErrorRules.defaultInstance.parseIntSafe(text, def); }

    private void updateStylePreview(OverlayForm f) {
        try {
            float density = host.hostContext().getResources().getDisplayMetrics().density;
            f.radiusDp = parseFloatSafe(textOf(f.radiusInput), 16f);
            f.borderDp = parseFloatSafe(textOf(f.borderWidthInput), 0f);
            f.animMs = Math.max(100, parseIntSafe(textOf(f.speedInput), 2500));
            String orientText = f.orientTv.getText() == null ? "" : f.orientTv.getText().toString();
            if (orientText.startsWith("Left")) f.orient = 1;
            else if (orientText.startsWith("Top-left")) f.orient = 2;
            else if (orientText.startsWith("Bottom")) f.orient = 3;
            else f.orient = 0;
            f.animOn = f.animSwitch.isChecked();
            int onSurface = MaterialColors.getColor(host.hostContext(),
                    com.google.android.material.R.attr.colorOnSurface, 0xFF000000);
            if (f.titleC != 0) f.dlgPreviewTitle.setTextColor(f.titleC);
            else f.dlgPreviewTitle.setTextColor(onSurface);
            f.dlgPreviewMsg.setTextColor(onSurface);
            boolean styled = f.bgSwitch.isChecked() || f.borderDp > 0;
            if (!styled) {
                f.dlgPreviewBox.setBackground(null);
                return;
            }
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(f.radiusDp * density);
            if (f.bgSwitch.isChecked()) {
                if (f.bgC2set) {
                    gd.setColors(new int[]{f.bgC1, f.bgC2});
                    GradientDrawable.Orientation[] values = {
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            GradientDrawable.Orientation.LEFT_RIGHT,
                            GradientDrawable.Orientation.TL_BR,
                            GradientDrawable.Orientation.BL_TR};
                    gd.setOrientation(values[Math.max(0, Math.min(3, f.orient))]);
                } else {
                    gd.setColor(f.bgC1);
                }
            }
            if (f.borderDp > 0) {
                gd.setStroke((int) (f.borderDp * density + 0.5f), f.borderC);
            }
            f.dlgPreviewBox.setBackground(gd);
        } catch (Exception ignored) {
        }
    }

    private static CharSequence displayText(String raw, boolean richText) {
        if (raw == null) raw = "";
        if (!richText) return raw;
        try {
            return HtmlCompat.fromHtml(raw,
                    HtmlCompat.FROM_HTML_MODE_LEGACY);
        } catch (Exception e) {
            return raw;
        }
    }

    private GradientDrawable buildButtonDrawable(
            OverlayInjectorUtil.AdvWidget w) {
        float density = host.hostContext().getResources().getDisplayMetrics().density;
        GradientDrawable gd =
                new GradientDrawable();
        if (w.btnBg != 0 && w.btnBg2 != 0) {
            gd.setColors(new int[]{w.btnBg, w.btnBg2});
        } else if (w.btnBg != 0) {
            gd.setColor(w.btnBg);
        } else {
            return gd;
        }
        if (w.btnCornerRadiusDp > 0) gd.setCornerRadius(w.btnCornerRadiusDp * density);
        float borderDp = w.btnBorderWidthDp > 0 ? w.btnBorderWidthDp : (w.btnAnim ? 2f : 0f);
        if (borderDp > 0) {
            int bc = w.btnBorderColor != -1 ? w.btnBorderColor : w.btnBg;
            gd.setStroke(Math.max(1, (int) (borderDp * density + 0.5f)), bc);
        }
        return gd;
    }

    private static int[] snapWidget(OverlayInjectorUtil.AdvWidget self, View dragged,
                                    int lPx, int tPx, FrameLayout canvas, float density) {
        int thresh = (int) (8 * density + 0.5f);

        int nl = lPx;
        int nt = tPx;
        int vw = dragged.getWidth() > 0 ? dragged.getWidth() : (int) (80 * density);
        int vh = dragged.getHeight() > 0 ? dragged.getHeight() : (int) (48 * density);
        int[] xs = new int[]{0, Math.max(0, (canvas.getWidth() - vw) / 2)};
        int[] ys = new int[]{0};
        if (canvas.getChildCount() > 0) {
            int[] extra = new int[canvas.getChildCount() * 3 + 2];
            System.arraycopy(xs, 0, extra, 0, xs.length);
            int n = xs.length;
            for (int i = 0; i < canvas.getChildCount(); i++) {
                View sib = canvas.getChildAt(i);
                if (sib == dragged) continue;
                extra[n++] = sib.getLeft();
                extra[n++] = sib.getRight();
                extra[n++] = sib.getLeft() + sib.getWidth() / 2;
            }
            xs = Arrays.copyOf(extra, n);
            int[] yextra = new int[canvas.getChildCount() * 3 + 1];
            yextra[0] = 0;
            int m = 1;
            for (int i = 0; i < canvas.getChildCount(); i++) {
                View sib = canvas.getChildAt(i);
                if (sib == dragged) continue;
                yextra[m++] = sib.getTop();
                yextra[m++] = sib.getBottom();
                yextra[m++] = sib.getTop() + sib.getHeight() / 2;
            }
            ys = Arrays.copyOf(yextra, m);
        }
        int[] xEdges = new int[]{nl, nl + vw, nl + vw / 2};
        int bestDx = 0;
        boolean foundX = false;
        for (int xEdge : xEdges) {
            for (int gx : xs) {
                int d = gx - xEdge;
                if (Math.abs(d) <= thresh && (!foundX || Math.abs(d) < Math.abs(bestDx))) {
                    bestDx = d;
                    foundX = true;
                }
            }
        }
        if (foundX) nl += bestDx;
        int[] yEdges = new int[]{nt, nt + vh, nt + vh / 2};
        int bestDy = 0;
        boolean foundY = false;
        for (int yEdge : yEdges) {
            for (int gy : ys) {
                int d = gy - yEdge;
                if (Math.abs(d) <= thresh && (!foundY || Math.abs(d) < Math.abs(bestDy))) {
                    bestDy = d;
                    foundY = true;
                }
            }
        }
        if (foundY) nt += bestDy;
        return new int[]{Math.max(0, nl), Math.max(0, nt)};
    }

    private static String fontLabel(String family) { return OverlayPathRules.defaultInstance.fontLabel(family); }

    private static final String[] FONT_LABELS = {"Default", "Sans", "Serif", "Mono", "Light", "Medium", "Black", "Condensed"};
    private static final String[] FONT_VALUES = {"", "sans-serif", "serif", "monospace", "sans-serif-light",
            "sans-serif-medium", "sans-serif-black", "sans-serif-condensed"};

    private interface FontPicked {
        void onFont(String path);
    }

    private interface FontApplier {
        void apply(String font, String fontPath);
    }

    private interface VideoPicked {
        void onVideo(String path);
    }

    private interface AudioPicked {
        void onAudio(String path);
    }

    private void pickAudioFile(AudioPicked cb) {
        try {
            FilePickerDialog.Properties props = new FilePickerDialog.Properties();
            props.selection_mode = FilePickerDialog.SINGLE_MODE;
            props.selection_type = FilePickerDialog.FILE_SELECT;
            props.extensions = new String[]{"mp3", "m4a", "ogg", "wav", "aac"};
            props.preferenceKey = "overlay_audio";
            FilePickerDialog dlg = new FilePickerDialog(host.hostContext(), props);
            dlg.setTitle(host.hostContext().getString(R.string.choose_audio));
            dlg.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;
                File src = new File(files[0]);
                if (!src.isFile() || src.length() <= 0) {
                    feedback(R.string.choose_audio_required);
                    return;
                }
                if (src.length() > ApkOverlayInjector.MAX_AUDIO_BYTES) {
                    feedback(R.string.audio_too_large);
                    return;
                }
                if (cb != null) cb.onAudio(src.getAbsolutePath());
            });
            dlg.show();
        } catch (Exception e) {
            feedback(R.string.choose_audio_required);
        }
    }

    private void pickVideoFile(VideoPicked cb) {
        try {
            FilePickerDialog.Properties props = new FilePickerDialog.Properties();
            props.selection_mode = FilePickerDialog.SINGLE_MODE;
            props.selection_type = FilePickerDialog.FILE_SELECT;
            props.extensions = new String[]{"mp4", "webm", "3gp", "mkv", "mov"};
            props.preferenceKey = "overlay_video";
            FilePickerDialog dlg = new FilePickerDialog(host.hostContext(), props);
            dlg.setTitle(host.hostContext().getString(R.string.choose_video));
            dlg.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;
                File src = new File(files[0]);
                if (!src.isFile() || src.length() <= 0) {
                    feedback(R.string.choose_video_required);
                    return;
                }
                if (src.length() > ApkOverlayInjector.MAX_VIDEO_BYTES) {
                    feedback(R.string.video_too_large);
                    return;
                }
                if (cb != null) cb.onVideo(src.getAbsolutePath());
            });
            dlg.show();
        } catch (Exception e) {
            feedback(R.string.choose_video_required);
        }
    }

    private void pickFontFile(FontPicked cb) {
        try {
            FilePickerDialog.Properties props = new FilePickerDialog.Properties();
            props.selection_mode = FilePickerDialog.SINGLE_MODE;
            props.selection_type = FilePickerDialog.FILE_SELECT;
            props.extensions = new String[]{"ttf", "otf"};
            props.preferenceKey = "overlay_font";
            FilePickerDialog dlg = new FilePickerDialog(host.hostContext(), props);
            dlg.setTitle(host.hostContext().getString(R.string.choose_font));
            dlg.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;
                onFontFilePicked(new File(files[0]), cb);
            });
            dlg.show();
        } catch (Exception e) {
            feedback(host.hostContext().getString(R.string.overlay_font_picker_unavailable));
        }
    }

    private void onFontFilePicked(File src, FontPicked cb) {
        AppExecutors.io().execute(() -> {
            try {
                if (src == null || !src.isFile()) throw new IOException("Not a file");
                String lower = src.getName().toLowerCase(Locale.ROOT);
                if (!lower.endsWith(".ttf") && !lower.endsWith(".otf")) {
                    host.mainHandler().post(() -> feedback(host.hostContext().getString(R.string.overlay_pick_font_file)));
                    return;
                }
                File dir = host.hostContext().getExternalFilesDir("Fonts");
                if (dir == null) dir = host.hostContext().getFilesDir();
                if (!dir.exists()) dir.mkdirs();
                File dst = new File(dir, "mpfont_" + System.currentTimeMillis()
                        + (lower.endsWith(".otf") ? ".otf" : ".ttf"));
                try (InputStream is = new FileInputStream(src);
                     FileOutputStream os = new FileOutputStream(dst)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = is.read(buf)) != -1) os.write(buf, 0, n);
                }
                if (!dst.exists() || dst.length() == 0) {
                    host.mainHandler().post(() -> feedback(host.hostContext().getString(R.string.overlay_font_copy_failed)));
                    return;
                }
                String path = dst.getAbsolutePath();
                host.mainHandler().post(() -> {
                    if (cb != null) cb.onFont(path);
                    feedback(host.hostContext().getString(R.string.overlay_font_loaded, dst.getName()));
                });
            } catch (Exception e) {
                host.mainHandler().post(() -> feedback(host.hostContext().getString(R.string.overlay_font_failed, e.getMessage())));
            }
        });
    }

    private static String baseName(String path) { return OverlayPathRules.defaultInstance.baseName(path); }

    private static Typeface loadTypeface(String font, String fontPath) {
        try {
            if (fontPath != null && !fontPath.isEmpty()) {
                Typeface tf = Typeface.createFromFile(fontPath);
                if (tf != null) return tf;
            }
            if (font != null && !font.isEmpty()) {
                return Typeface.create(font, Typeface.NORMAL);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void refreshFontLabels(OverlayForm f) {
        if (f == null || f.dlgFontBtn == null) return;
        if (f.dlgFontPath != null && !f.dlgFontPath.isEmpty()) {
            f.dlgFontBtn.setText(host.rss().getString(R.string.font_x, baseName(f.dlgFontPath)));
        } else {
            f.dlgFontBtn.setText(fontLabel(f.dlgFont));
        }
    }

    private void refreshAdvFontLabels(OverlayForm f) {
        if (f == null || f.advFontBtn == null) return;
        if (f.advFontPath != null && !f.advFontPath.isEmpty()) {
            f.advFontBtn.setText(host.rss().getString(R.string.dialog_font_x, baseName(f.advFontPath)));
        } else {
            String label = fontLabel(f.advFont).replace(host.rss().getString(R.string.font_x), host.rss().getString(R.string.dialog_font_x));
            f.advFontBtn.setText(label);
        }
    }

    private String widgetFontLabel(OverlayInjectorUtil.AdvWidget w) {
        if (w == null) return host.rss().getString(R.string.font_default);
        if (!TextUtils.isEmpty(w.fontPath)) return host.rss().getString(R.string.dialog_font_x, baseName(w.fontPath));
        if (TextUtils.isEmpty(w.font)) return host.rss().getString(R.string.font_dialog);
        return fontLabel(w.font);
    }

    private static String effectivePreviewFont(OverlayInjectorUtil.AdvWidget w, OverlayForm f) {
        if (w != null && !TextUtils.isEmpty(w.font)) return w.font;
        if (f != null && !TextUtils.isEmpty(f.advFont)) return f.advFont;
        return "";
    }

    private static String effectivePreviewFontPath(OverlayInjectorUtil.AdvWidget w, OverlayForm f) {
        if (w != null && !TextUtils.isEmpty(w.fontPath)) return w.fontPath;
        if (f != null && !TextUtils.isEmpty(f.advFontPath)) return f.advFontPath;
        return "";
    }

    private static void applyWidgetTypeface(TextView tv, OverlayInjectorUtil.AdvWidget w, OverlayForm f) {
        if (tv == null || w == null) return;
        try {
            Typeface tf = loadTypeface(
                    effectivePreviewFont(w, f), effectivePreviewFontPath(w, f));
            if (tf != null) tv.setTypeface(tf, w.fontStyle);
            else if (w.fontStyle != 0) tv.setTypeface(null, w.fontStyle);
        } catch (Exception ignored) {
        }
    }

    private void showFontPickerDialog(FontApplier applier, String currentFont, String currentFontPath,
                                      MaterialButton labelBtn) {
        String[] labels = new String[FONT_LABELS.length + 2];
        System.arraycopy(FONT_LABELS, 0, labels, 0, FONT_LABELS.length);
        labels[FONT_LABELS.length] = "Choose font file (ttf/otf)…";
        labels[FONT_LABELS.length + 1] = "Clear";
        int checked = -1;
        if (currentFontPath == null || currentFontPath.isEmpty()) {
            for (int i = 0; i < FONT_VALUES.length; i++) {
                if (FONT_VALUES[i].equals(currentFont)) {
                    checked = i;
                    break;
                }
            }
        }
        BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                .setTitle(R.string.font)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    if (which < FONT_LABELS.length) {
                        applier.apply(FONT_VALUES[which], "");
                        if (labelBtn != null) labelBtn.setText(fontLabel(FONT_VALUES[which]));
                    } else if (which == FONT_LABELS.length) {
                        pickFontFile(path -> {
                            applier.apply("", path);
                             if (labelBtn != null) labelBtn.setText(host.hostContext().getString(R.string.font_label_format, baseName(path)));
                        });
                    } else {
                        applier.apply("", "");
                         if (labelBtn != null) labelBtn.setText(host.hostContext().getString(R.string.font_default_label));
                    }
                }).show();
    }

    private void showFontPicker(OverlayInjectorUtil.AdvWidget w, MaterialButton fontBtn) {
        showFontPickerDialog((font, path) -> {
            w.font = font;
            w.fontPath = path;
            renderAdvSafe();
        }, w.font, w.fontPath, fontBtn);
    }

    private void showToastMessageDialog(File file, List<String> selectedActivities) {
        UiStorePort.Store settings = ServiceLocator.get().uiStore().open(host.hostContext().getPackageName() + "_preferences");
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
        final List<OverlayInjectorUtil.AdvWidget> advWidgets = new ArrayList<>();
        final OverlayInjectorUtil.AdvWidget[] advSelected = new OverlayInjectorUtil.AdvWidget[1];
        final float advDensity = host.hostContext().getResources().getDisplayMetrics().density;
        final Runnable[] renderAdv = new Runnable[1];
        final Runnable[] showAdvProps = new Runnable[1];
        final OverlayForm form = fillForm(view);

        showAdvProps[0] = () -> {
            advProps.removeAllViews();
            OverlayInjectorUtil.AdvWidget w = advSelected[0];
            if (w == null) {
                TextView hint = new TextView(host.hostContext());
                hint.setText(host.hostContext().getString(R.string.tap_widget_hint));
                hint.setTextSize(13);
                advProps.addView(hint);
                return;
            }
            TextView header = new TextView(host.hostContext());
            header.setText(host.hostContext().getString(R.string.selected_format, w.kind));
            header.setTypeface(null, Typeface.BOLD);
            header.setTextSize(15);
            advProps.addView(header);
            io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar styleRow2 =
                    new io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar(host.hostContext());
            styleRow2.setGapsDp(8, 6);
            styleRow2.setPadding(0, dp(4), 0, dp(4));
            MaterialButton copyBtn = UiButtons.create(
                    host.hostContext(), host.hostContext().getString(R.string.copy_style), R.drawable.ic_copy, UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(copyBtn);
            copyBtn.setOnClickListener(x -> {
                styleClipboard = copyAdvWidget(w);
                feedback(host.hostContext().getString(R.string.style_copied_format, w.kind));
                showAdvProps[0].run();
            });
            styleRow2.addView(copyBtn);
            MaterialButton pasteBtn = UiButtons.create(
                    host.hostContext(), host.hostContext().getString(R.string.paste_style), UiButtons.Variant.TONAL);
            UiButtons.configureCompactPill(pasteBtn);
            boolean canPaste = styleClipboard != null && w.kind.equals(styleClipboard.kind);
            pasteBtn.setEnabled(canPaste);
            pasteBtn.setAlpha(canPaste ? 1f : 0.5f);
            pasteBtn.setOnClickListener(x -> {
                if (styleClipboard == null || !w.kind.equals(styleClipboard.kind)) return;
                pasteStyle(w, styleClipboard);
                renderAdv[0].run();
                showAdvProps[0].run();
                feedback(host.hostContext().getString(R.string.style_pasted));
            });
            styleRow2.addView(pasteBtn);
            advProps.addView(styleRow2, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            MaterialButton delBtn = UiButtons.create(
                    host.hostContext(), host.hostContext().getString(R.string.delete_widget), R.drawable.baseline_delete_24, UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(delBtn);
            UiButtons.applyErrorStyle(delBtn, true);
            delBtn.setOnClickListener(x -> {
                advWidgets.remove(w);
                advSelected[0] = null;
                renderAdv[0].run();
                showAdvProps[0].run();
            });
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            delLp.topMargin = dp(4);
            advProps.addView(delBtn, delLp);
            if (w.kind.equals("image")) {
                ImageView thumb = new ImageView(host.hostContext());
                thumb.setAdjustViewBounds(true);
                if (w.imageB64 != null && !w.imageB64.isEmpty()) {
                    try {
                        byte[] bytes = Base64.decode(w.imageB64, Base64.DEFAULT);
                        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                        if (bitmap != null) thumb.setImageBitmap(bitmap);
                    } catch (Exception ignored) {
                    }
                }
                advProps.addView(thumb, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(160)));
                MaterialButton pickBtn = UiButtons.create(
                        host.hostContext(), host.hostContext().getString(R.string.choose_image), UiButtons.Variant.TONAL);
                pickBtn.setOnClickListener(x -> pickImage((bmp, b64) -> {
                    w.imageB64 = b64;
                    renderAdv[0].run();
                    showAdvProps[0].run();
                }));
                advProps.addView(pickBtn, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return;
            }
            TextInputLayout textInputBox = MpFields.outlinedText(host.hostContext(), w.kind.equals("button")
                    ? host.hostContext().getString(R.string.button_text) : host.hostContext().getString(R.string.text_html_allowed), null, false);
            EditText textInput = textInputBox.getEditText();
            textInput.setText(w.text == null ? "" : w.text);
            advProps.addView(textInputBox);
            textInput.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                public void onTextChanged(CharSequence s, int a, int b, int c) {
                    w.text = s.toString();
                    renderAdv[0].run();
                }

                public void afterTextChanged(Editable s) {
                }
            });
            TextInputLayout sizeInputBox = MpFields.outlinedText(host.hostContext(), "Text size sp", null, false);
            EditText sizeInput = sizeInputBox.getEditText();
            sizeInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            sizeInput.setText(String.valueOf(w.textSizeSp));
            advProps.addView(sizeInputBox);
            sizeInput.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                public void onTextChanged(CharSequence s, int a, int b, int c) {
                    try {
                        w.textSizeSp = Float.parseFloat(s.toString());
                        renderAdv[0].run();
                    } catch (Exception ignored) {
                    }
                }

                public void afterTextChanged(Editable s) {
                }
            });
            LinearLayout fmtRow = new LinearLayout(host.hostContext());
            fmtRow.setOrientation(LinearLayout.HORIZONTAL);
            advProps.addView(fmtRow);
            addFormatRow(fmtRow, textInput);
            attachFormatMenu(textInput);
            LinearLayout colorRow = new LinearLayout(host.hostContext());
            colorRow.setOrientation(LinearLayout.HORIZONTAL);
            MaterialButton fontBtn = UiButtons.create(host.hostContext(), widgetFontLabel(w), UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(fontBtn);
            fontBtn.setOnClickListener(x -> showFontPicker(w, fontBtn));
            colorRow.addView(fontBtn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            advProps.addView(colorRow);
            io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar styleRow =
                    new io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar(host.hostContext());
            styleRow.setGapsDp(6, 6);
            styleRow.setPadding(0, dp(4), 0, dp(4));
            MaterialButton boldBtn = UiButtons.create(host.hostContext(), "B", UiButtons.Variant.TONAL);
            UiButtons.configureCompactPill(boldBtn);
            final boolean[] isBold = {(w.fontStyle & 1) != 0};
            final boolean[] isItalic = {(w.fontStyle & 2) != 0};
            boldBtn.setAlpha(isBold[0] ? 1f : 0.55f);
            MaterialButton italicBtn = UiButtons.create(host.hostContext(), "I", UiButtons.Variant.TONAL);
            UiButtons.configureCompactPill(italicBtn);
            italicBtn.setAlpha(isItalic[0] ? 1f : 0.55f);
            boldBtn.setOnClickListener(x -> {
                isBold[0] = !isBold[0];
                w.fontStyle = (isBold[0] ? 1 : 0) | (isItalic[0] ? 2 : 0);
                boldBtn.setAlpha(isBold[0] ? 1f : 0.55f);
                renderAdv[0].run();
            });
            italicBtn.setOnClickListener(x -> {
                isItalic[0] = !isItalic[0];
                w.fontStyle = (isBold[0] ? 1 : 0) | (isItalic[0] ? 2 : 0);
                italicBtn.setAlpha(isItalic[0] ? 1f : 0.55f);
                renderAdv[0].run();
            });
            styleRow.addView(boldBtn);
            styleRow.addView(italicBtn);
            MaterialButton inheritBtn = UiButtons.create(
                    host.hostContext(), host.hostContext().getString(R.string.dialog_font), UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(inheritBtn);
            inheritBtn.setOnClickListener(x -> {
                w.font = "";
                w.fontPath = "";
                fontBtn.setText(widgetFontLabel(w));
                renderAdv[0].run();
                feedback(host.hostContext().getString(R.string.overlay_using_dialog_font));
            });
            styleRow.addView(inheritBtn);
            advProps.addView(styleRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (w.kind.equals("button")) {
                io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar btnBgRow =
                        new io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar(host.hostContext());
                btnBgRow.setGapsDp(8, 6);
                btnBgRow.setPadding(0, dp(2), 0, dp(4));
                MaterialButton bgBtn = UiButtons.create(
                        host.hostContext(),
                        w.btnBg == 0 ? host.hostContext().getString(R.string.bg_color_label) : host.hostContext().getString(R.string.bg_format, shortHex(w.btnBg)),
                        UiButtons.Variant.OUTLINED);
                UiButtons.configureCompactPill(bgBtn);
                bgBtn.setOnClickListener(x -> showColorWheel(w.btnBg == 0 ? -7829368 : w.btnBg, (argb, hex) -> {
                    w.btnBg = argb;
                    bgBtn.setText(host.hostContext().getString(R.string.bg_format, hex));
                    renderAdv[0].run();
                }));
                bgBtn.setOnLongClickListener(x -> {
                    w.btnBg = 0;
                    bgBtn.setText(host.hostContext().getString(R.string.bg_color_label));
                    renderAdv[0].run();
                    return true;
                });
                btnBgRow.addView(bgBtn);
                MaterialButton gradBtn = UiButtons.create(
                        host.hostContext(),
                        w.btnBg2 == 0 ? host.hostContext().getString(R.string.gradient_label) : host.hostContext().getString(R.string.grad_format, shortHex(w.btnBg2)),
                        UiButtons.Variant.OUTLINED);
                UiButtons.configureCompactPill(gradBtn);
                gradBtn.setOnClickListener(x -> showColorWheel(w.btnBg2 == 0 ? -16776961 : w.btnBg2, (argb, hex) -> {
                    w.btnBg2 = argb;
                    gradBtn.setText(host.hostContext().getString(R.string.grad_format, hex));
                    renderAdv[0].run();
                }));
                gradBtn.setOnLongClickListener(x -> {
                    w.btnBg2 = 0;
                    gradBtn.setText(host.hostContext().getString(R.string.gradient_label));
                    renderAdv[0].run();
                    feedback(host.hostContext().getString(R.string.overlay_gradient_cleared));
                    return true;
                });
                btnBgRow.addView(gradBtn);
                advProps.addView(btnBgRow, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                LinearLayout btnShapeRow = new LinearLayout(host.hostContext());
                btnShapeRow.setOrientation(LinearLayout.HORIZONTAL);
                TextInputLayout cornerInputBox = MpFields.outlinedText(host.hostContext(), "Corner dp", null, false);
                EditText cornerInput = cornerInputBox.getEditText();
                cornerInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                cornerInput.setText(w.btnCornerRadiusDp > 0 ? String.valueOf(w.btnCornerRadiusDp) : "");
                btnShapeRow.addView(cornerInputBox,
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                cornerInput.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                    }

                    public void onTextChanged(CharSequence s, int a, int b, int c) {
                        try {
                            w.btnCornerRadiusDp = s.length() == 0 ? 0 : Float.parseFloat(s.toString());
                            renderAdv[0].run();
                        } catch (Exception ignored) {
                        }
                    }

                    public void afterTextChanged(Editable s) {
                    }
                });
                TextInputLayout padInputBox = MpFields.outlinedText(host.hostContext(), "Padding dp", null, false);
                EditText padInput = padInputBox.getEditText();
                padInput.setInputType(InputType.TYPE_CLASS_NUMBER);
                padInput.setText(w.btnPaddingDp > 0 ? String.valueOf(w.btnPaddingDp) : "");
                btnShapeRow.addView(padInputBox,
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                padInput.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                    }

                    public void onTextChanged(CharSequence s, int a, int b, int c) {
                        try {
                            w.btnPaddingDp = s.length() == 0 ? 0 : Integer.parseInt(s.toString());
                            renderAdv[0].run();
                        } catch (Exception ignored) {
                        }
                    }

                    public void afterTextChanged(Editable s) {
                    }
                });
                advProps.addView(btnShapeRow);
                LinearLayout btnBorderRow = new LinearLayout(host.hostContext());
                btnBorderRow.setOrientation(LinearLayout.HORIZONTAL);
                TextInputLayout borderInputBox = MpFields.outlinedText(host.hostContext(), "Border dp", null, false);
                EditText borderInput = borderInputBox.getEditText();
                borderInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                borderInput.setText(w.btnBorderWidthDp > 0 ? String.valueOf(w.btnBorderWidthDp) : "");
                btnBorderRow.addView(borderInputBox,
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                borderInput.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                    }

                    public void onTextChanged(CharSequence s, int a, int b, int c) {
                        try {
                            w.btnBorderWidthDp = s.length() == 0 ? 0 : Float.parseFloat(s.toString());
                            renderAdv[0].run();
                        } catch (Exception ignored) {
                        }
                    }

                    public void afterTextChanged(Editable s) {
                    }
                });
                MaterialButton borderBtn = UiButtons.create(
                        host.hostContext(),
                        w.btnBorderColor == -1 ? host.hostContext().getString(R.string.border_color) : host.hostContext().getString(R.string.border_format, shortHex(w.btnBorderColor)),
                        UiButtons.Variant.OUTLINED);
                UiButtons.configureCompactPill(borderBtn);
                borderBtn.setOnClickListener(x -> showColorWheel(
                        w.btnBorderColor == -1 ? -1 : w.btnBorderColor, (argb, hex) -> {
                            w.btnBorderColor = argb;
                            borderBtn.setText(host.hostContext().getString(R.string.border_format, hex));
                            renderAdv[0].run();
                        }));
                borderBtn.setOnLongClickListener(x -> {
                    w.btnBorderColor = -1;
                    borderBtn.setText(host.hostContext().getString(R.string.border_color));
                    renderAdv[0].run();
                    return true;
                });
                btnBorderRow.addView(borderBtn, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                advProps.addView(btnBorderRow);
                MaterialSwitch animBtnSwitch = new MaterialSwitch(host.hostContext());
                animBtnSwitch.setText(host.hostContext().getString(R.string.animated_border));
                animBtnSwitch.setChecked(w.btnAnim);
                advProps.addView(animBtnSwitch);
                LinearLayout animBtnBox = new LinearLayout(host.hostContext());
                animBtnBox.setOrientation(LinearLayout.VERTICAL);
                advProps.addView(animBtnBox);
                final Runnable[] renderBtnAnim = new Runnable[1];
                renderBtnAnim[0] = () -> {
                    animBtnBox.removeAllViews();
                    if (!w.btnAnim) return;
                    if (w.btnAnimColors == null) w.btnAnimColors = new ArrayList<>();
                    if (w.btnAnimColors.size() < 2) {
                        while (w.btnAnimColors.size() < 2) {
                            w.btnAnimColors.add(w.btnAnimColors.isEmpty() ? -16776961 : -65536);
                        }
                    }
                    LinearLayout chipRow = new LinearLayout(host.hostContext());
                    chipRow.setOrientation(LinearLayout.HORIZONTAL);
                    animBtnBox.addView(chipRow);
                    for (int i = 0; i < w.btnAnimColors.size(); i++) {
                        final int idx = i;
                        int color = w.btnAnimColors.get(idx);
                        MaterialButton chip = UiButtons.create(host.hostContext(), "", UiButtons.Variant.PRIMARY);
                        chip.setCornerRadius(dp(24));
                        try {
                            chip.setBackgroundTintList(ColorStateList.valueOf(color));
                        } catch (Exception ignored) {
                        }
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(48), dp(48));
                        int m = dp(4);
                        lp.setMargins(m, 0, m, 0);
                        chip.setLayoutParams(lp);
                        chip.setOnClickListener(x -> showColorWheel(color, (argb, hex) -> {
                            w.btnAnimColors.set(idx, argb);
                            renderBtnAnim[0].run();
                            renderAdv[0].run();
                        }));
                        chip.setOnLongClickListener(x -> {
                            if (w.btnAnimColors.size() > 2) {
                                w.btnAnimColors.remove(idx);
                                renderBtnAnim[0].run();
                                renderAdv[0].run();
                            } else {
                                feedback(host.hostContext().getString(R.string.overlay_need_two_colors));
                            }
                            return true;
                        });
                        chipRow.addView(chip);
                    }
                    MaterialButton add = UiButtons.create(host.hostContext(), "", UiButtons.Variant.PRIMARY);
                    add.setBackgroundResource(R.drawable.add_24px);
                    LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(48), dp(48));
                    int am = dp(4);
                    alp.setMargins(am, 0, am, 0);
                    add.setLayoutParams(alp);
                    add.setOnClickListener(x -> showColorWheel(-65536, (argb, hex) -> {
                        w.btnAnimColors.add(argb);
                        renderBtnAnim[0].run();
                        renderAdv[0].run();
                    }));
                    chipRow.addView(add);
                    TextInputLayout speedInputBox = MpFields.outlinedText(host.hostContext(), "Animation speed ms", null, false);
                    EditText speedInput = speedInputBox.getEditText();
                    speedInput.setInputType(InputType.TYPE_CLASS_NUMBER);
                    if (w.btnAnimSpeedMs > 0) speedInput.setText(String.valueOf(w.btnAnimSpeedMs));
                    speedInput.addTextChangedListener(new TextWatcher() {
                        public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                        }

                        public void onTextChanged(CharSequence s, int a, int b, int c) {
                            try {
                                w.btnAnimSpeedMs = s.length() == 0 ? 0 : Integer.parseInt(s.toString());
                            } catch (Exception ignored) {
                            }
                        }

                        public void afterTextChanged(Editable s) {
                        }
                    });
                    animBtnBox.addView(speedInputBox);
                    MaterialSwitch rainbowBtnSwitch = new MaterialSwitch(host.hostContext());
                    rainbowBtnSwitch.setText(host.hostContext().getString(R.string.rainbow_rgb_mode));
                    rainbowBtnSwitch.setChecked(w.btnAnimRainbow);
                    rainbowBtnSwitch.setOnCheckedChangeListener((b, c) -> w.btnAnimRainbow = c);
                    animBtnBox.addView(rainbowBtnSwitch);
                };
                animBtnSwitch.setOnCheckedChangeListener((b, c) -> {
                    w.btnAnim = c;
                    if (c && (w.btnAnimColors == null || w.btnAnimColors.isEmpty())) {
                        w.btnAnimColors = new ArrayList<>(Arrays.asList(-16776961, -65536));
                    }
                    renderBtnAnim[0].run();
                    renderAdv[0].run();
                });
                renderBtnAnim[0].run();
                String dismiss = host.rss().getString(R.string.dismiss);
                String openUrl = host.rss().getString(R.string.open_url);
                Runnable[] syncUrlBox = new Runnable[1];
                TextInputLayout actionBox = MpFields.exposedSelect(host.hostContext(), host.rss().getString(R.string.tap_action),
                        new CharSequence[]{dismiss, openUrl},
                        w.btnAction == null || dismiss.equals(w.btnAction) ? 0 : 1,
                        pos -> { w.btnAction = pos == 1 ? openUrl : dismiss; syncUrlBox[0].run(); });
                MaterialAutoCompleteTextView actionTv = (MaterialAutoCompleteTextView) actionBox.getEditText();
                advProps.addView(actionBox);
                TextInputLayout urlBox = MpFields.outlinedText(host.hostContext(),
                        host.rss().getString(R.string.url_for_open_url), null, false);
                EditText urlInput = urlBox.getEditText();
                urlInput.setText(w.url == null ? "" : w.url);
                advProps.addView(urlBox);
                syncUrlBox[0] = () -> urlBox.setVisibility(
                        actionTv.getText() != null && actionTv.getText().toString().equals(openUrl)
                                ? View.VISIBLE : View.GONE);
                syncUrlBox[0].run();
                urlInput.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                    }

                    public void onTextChanged(CharSequence s, int a, int b, int c) {
                        w.url = s.toString();
                    }

                    public void afterTextChanged(Editable s) {
                    }
                });
            }
        };

        renderAdv[0] = () -> {
            advCanvas.removeAllViews();
            boolean richText = form.dlgHtml != null && form.dlgHtml.isChecked();
            for (OverlayInjectorUtil.AdvWidget w : new ArrayList<>(advWidgets)) {
                View vw;
                if (w.kind.equals("image")) {
                    ImageView iv = new ImageView(host.hostContext());
                    iv.setAdjustViewBounds(true);
                    if (w.imageB64 != null && !w.imageB64.isEmpty()) {
                        try {
                            byte[] bytes = Base64.decode(w.imageB64, Base64.DEFAULT);
                            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                            if (bitmap != null) iv.setImageBitmap(bitmap);
                        } catch (Exception ignored) {
                        }
                    } else {
                        iv.setBackgroundColor(imagePlaceholderColor(host.hostContext()));
                    }
                    vw = iv;
                } else if (w.kind.equals("button")) {
                    MaterialButton btn = UiButtons.create(host.hostContext(), displayText(w.text == null || w.text.isEmpty() ? host.rss().getString(R.string.button) : w.text, richText), UiButtons.Variant.PRIMARY);
                    btn.setTextSize(w.textSizeSp > 0 ? w.textSizeSp : 14f);
                    if (w.textColor != 0) btn.setTextColor(w.textColor);
                    applyWidgetTypeface(btn, w, form);
                    btn.setBackground(buildButtonDrawable(w));
                    vw = btn;
                } else {
                    TextView tv = new TextView(host.hostContext());
                    tv.setText(displayText(w.text == null || w.text.isEmpty() ? "Text" : w.text, richText));
                    tv.setTextSize(w.textSizeSp > 0 ? w.textSizeSp : 16f);
                    if (w.textColor != 0) tv.setTextColor(w.textColor);
                    applyWidgetTypeface(tv, w, form);
                    vw = tv;
                }
                if (w == advSelected[0]) vw.setAlpha(0.65f);
                vw.setTag(w);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.leftMargin = (int) (w.leftDp * advDensity);
                lp.topMargin = (int) (w.topDp * advDensity);
                vw.setLayoutParams(lp);
                vw.setOnTouchListener(new View.OnTouchListener() {
                    float lastX;
                    float lastY;
                    boolean moved;
                    boolean dragging;
                    int snapLockX = Integer.MIN_VALUE;
                    int snapLockY = Integer.MIN_VALUE;

                    public boolean onTouch(View v, MotionEvent event) {
                        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) v.getLayoutParams();
                        switch (event.getActionMasked()) {
                            case MotionEvent.ACTION_DOWN:
                                lastX = event.getRawX();
                                lastY = event.getRawY();
                                moved = false;
                                dragging = true;
                                snapLockX = Integer.MIN_VALUE;
                                snapLockY = Integer.MIN_VALUE;
                                if (v.getParent() != null) {
                                    v.getParent().requestDisallowInterceptTouchEvent(true);
                                }
                                return true;
                            case MotionEvent.ACTION_MOVE: {
                                if (!dragging) return false;
                                float dx = event.getRawX() - lastX;
                                float dy = event.getRawY() - lastY;
                                if (!moved && Math.hypot(dx, dy) < 6) return true;
                                moved = true;
                                int rawL = Math.max(0, (int) (p.leftMargin + dx));
                                int rawT = Math.max(0, (int) (p.topMargin + dy));
                                int nl = rawL;
                                int nt = rawT;
                                if (form.advSnapSwitch != null && form.advSnapSwitch.isChecked()) {
                                    int threshPx = (int) (8 * advDensity + 0.5f);
                                    int slackPx = (int) (4 * advDensity + 0.5f);
                                    int[] cand = snapWidget(w, v, rawL, rawT, advCanvas, advDensity);
                                    if (snapLockX != Integer.MIN_VALUE
                                            && Math.abs(rawL - snapLockX) <= threshPx + slackPx) {
                                        nl = snapLockX;
                                    } else {
                                        nl = cand[0];
                                        snapLockX = (cand[0] != rawL) ? cand[0] : Integer.MIN_VALUE;
                                    }
                                    if (snapLockY != Integer.MIN_VALUE
                                            && Math.abs(rawT - snapLockY) <= threshPx + slackPx) {
                                        nt = snapLockY;
                                    } else {
                                        nt = cand[1];
                                        snapLockY = (cand[1] != rawT) ? cand[1] : Integer.MIN_VALUE;
                                    }
                                } else {
                                    snapLockX = Integer.MIN_VALUE;
                                    snapLockY = Integer.MIN_VALUE;
                                }
                                p.leftMargin = nl;
                                p.topMargin = nt;
                                v.setLayoutParams(p);
                                w.leftDp = Math.round(nl / advDensity);
                                w.topDp = Math.round(nt / advDensity);
                                lastX = event.getRawX();
                                lastY = event.getRawY();
                                return true;
                            }
                            case MotionEvent.ACTION_UP:
                                dragging = false;
                                snapLockX = Integer.MIN_VALUE;
                                snapLockY = Integer.MIN_VALUE;
                                if (v.getParent() != null) {
                                    v.getParent().requestDisallowInterceptTouchEvent(false);
                                }
                                if (!moved) {
                                    advSelected[0] = w;
                                    renderAdv[0].run();
                                    showAdvProps[0].run();
                                }
                                return true;
                            case MotionEvent.ACTION_CANCEL:
                                dragging = false;
                                snapLockX = Integer.MIN_VALUE;
                                snapLockY = Integer.MIN_VALUE;
                                if (v.getParent() != null) {
                                    v.getParent().requestDisallowInterceptTouchEvent(false);
                                }
                                return true;
                        }
                        return false;
                    }
                });
                advCanvas.addView(vw);
            }
        };

        view.findViewById(R.id.advAddText).setOnClickListener(v -> {
            OverlayInjectorUtil.AdvWidget w = new OverlayInjectorUtil.AdvWidget();
            w.kind = "text";
            w.text = host.rss().getString(R.string.text);
            w.textSizeSp = 16f;
            w.leftDp = 16;
            w.topDp = 16 * advWidgets.size();
            advWidgets.add(w);
            advSelected[0] = w;
            renderAdv[0].run();
            showAdvProps[0].run();
        });
        view.findViewById(R.id.advAddImage).setOnClickListener(v -> {
            OverlayInjectorUtil.AdvWidget w = new OverlayInjectorUtil.AdvWidget();
            w.kind = "image";
            w.leftDp = 16;
            w.topDp = 16 * advWidgets.size();
            advWidgets.add(w);
            advSelected[0] = w;
            renderAdv[0].run();
            showAdvProps[0].run();
            pickImage((thumb, b64) -> {
                w.imageB64 = b64;
                renderAdv[0].run();
                showAdvProps[0].run();
            });
        });
        view.findViewById(R.id.advAddButton).setOnClickListener(v -> {
            OverlayInjectorUtil.AdvWidget w = new OverlayInjectorUtil.AdvWidget();
            w.kind = "button";
            w.text = "Button";
            w.textSizeSp = 14f;
            w.btnAction = "Dismiss";
            w.leftDp = 16;
            w.topDp = 16 * advWidgets.size();
            advWidgets.add(w);
            advSelected[0] = w;
            renderAdv[0].run();
            showAdvProps[0].run();
        });
        showAdvProps[0].run();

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
                            dlgPreviewTitle.setTypeface(null, Typeface.BOLD);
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
            renderAdv[0].run();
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
        activeAdvRender = renderAdv[0];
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
                renderAdv[0].run();
            }, form.advFont, form.advFontPath, form.advFontBtn));
        }
        if (form.advFontApplyAllBtn != null) {
            form.advFontApplyAllBtn.setOnClickListener(v -> {
                for (OverlayInjectorUtil.AdvWidget w : advWidgets) {
                    if (w == null || w.kind.equals("image")) continue;
                    w.font = form.advFont == null ? "" : form.advFont;
                    w.fontPath = form.advFontPath == null ? "" : form.advFontPath;
                }
                renderAdv[0].run();
                showAdvProps[0].run();
                feedback(R.string.dialog_font_applied_to_all_widgets);
            });
        }
        updatePreview.run();
        profileTv.setOnItemClickListener((p, v, pos, id) -> {
            String name = profileTv.getText() == null ? "" : profileTv.getText().toString();
            if (name.isEmpty()) return;
            if (toastSection.getVisibility() == View.VISIBLE) {
                OverlayInjectorUtil.ToastOptions opts =
                        toToastOptions(ServiceLocator.get().apkToolsOverlayProfiles().getToast(name));
                if (opts != null) {
                    applyToast(form, opts);
                    updatePreview.run();
                }
            } else {
                OverlayInjectorUtil.DialogOptions opts =
                        toDialogOptions(ServiceLocator.get().apkToolsOverlayProfiles().getDialog(name));
                if (opts != null) {
                    if (advancedSection.getVisibility() == View.VISIBLE) {
                        applyAdvanced(form, advWidgets, advSelected, opts);
                        renderAdv[0].run();
                        showAdvProps[0].run();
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
            BaseDialog.pinnedButtonBarBuilder(host.hostContext())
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
                            OverlayInjectorUtil.ToastOptions opts = collectToast(form);
                            if (opts == null) return;
                            ServiceLocator.get().apkToolsOverlayProfiles().putToast(profileName, toToastSpec(opts));
                        } else if (isAdvanced) {
                            OverlayInjectorUtil.DialogOptions opts = collectAdvanced(form, advWidgets);
                            if (opts == null) return;
                            ServiceLocator.get().apkToolsOverlayProfiles().putDialog(profileName, toDialogSpec(opts));
                        } else {
                            OverlayInjectorUtil.DialogOptions opts = collectDialog(form);
                            if (opts == null) return;
                            ServiceLocator.get().apkToolsOverlayProfiles().putDialog(profileName, toDialogSpec(opts));
                        }
                        refreshProfiles(form, isToast);
                        profileTv.setText(profileName, false);
                        feedback(R.string.profile_saved);
                    }).show();
        });
        view.findViewById(R.id.overlayProfileDelete).setOnClickListener(v -> {
            String name = profileTv.getText() == null ? "" : profileTv.getText().toString();
            if (name.isEmpty()) return;
            boolean isToast = toastSection.getVisibility() == View.VISIBLE;
            if (isToast) ServiceLocator.get().apkToolsOverlayProfiles().removeToast(name);
            else ServiceLocator.get().apkToolsOverlayProfiles().removeDialog(name);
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
        autosign.setChecked(sign[0] = ServiceLocator.get().apkToolsSigning().defaultAutoSign());
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        view.findViewById(R.id.overlaySignSettings).setOnClickListener(uiHelper.showSignSettingsDialog());
        activeOverlayForm = form;

        var overlayDialog = BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                .setTitle(R.string.toast_dialog)
                .setView(view)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    OverlayInjectorUtil.ToastOptions to = null;
                    OverlayInjectorUtil.DialogOptions dlg = null;
                    if (advancedSection.getVisibility() == View.VISIBLE) {
                        dlg = collectAdvanced(form, advWidgets);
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
                .setNegativeButton(android.R.string.cancel, null)
                .create();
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
        overlayDialog.show();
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

    private void addFormatRow(LinearLayout row, EditText target) {
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int margin = dp(3);
        int btnHeight = dp(36);
        int smallWidth = dp(44);
        String[][] buttons = {{"B", "<b>", "</b>"}, {"I", "<i>", "</i>"}, {"U", "<u>", "</u>"}};
        for (String[] spec : buttons) {
            MaterialButton btn = UiButtons.create(host.hostContext(), spec[0], UiButtons.Variant.PRIMARY);
            btn.setSingleLine(true);
            btn.setMaxLines(1);
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            btn.setMinHeight(0);
            btn.setMinimumHeight(0);
            btn.setPadding(0, 0, 0, 0);
            btn.setFocusable(false);
            btn.setFocusableInTouchMode(false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(smallWidth, btnHeight);
            params.setMargins(margin, 0, margin, 0);
            btn.setOnClickListener(v -> wrapSelection(target, spec[1], spec[2]));
            row.addView(btn, params);
        }
        MaterialButton colorBtn = UiButtons.create(host.hostContext(), R.string.color, UiButtons.Variant.PRIMARY);
        colorBtn.setSingleLine(true);
        colorBtn.setMaxLines(1);
        colorBtn.setMinWidth(0);
        colorBtn.setMinimumWidth(0);
        colorBtn.setMinHeight(0);
        colorBtn.setMinimumHeight(0);
        colorBtn.setPadding(dp(8), 0, dp(8), 0);
        colorBtn.setFocusable(false);
        colorBtn.setFocusableInTouchMode(false);
        LinearLayout.LayoutParams colorParams = new LinearLayout.LayoutParams(0, btnHeight, 1f);
        colorParams.setMargins(margin, 0, margin, 0);
        colorBtn.setOnClickListener(v -> showColorWheelDialog(target));
        row.addView(colorBtn, colorParams);
    }

    private static void wrapSelection(EditText target, String open, String close) {
        if (target == null) return;
        try {
            int start = target.getSelectionStart();
            int end = target.getSelectionEnd();
            if (start < 0 || end < 0) {
                target.append(open + close);
                target.setSelection(target.getText().length() - close.length());
                return;
            }
            if (start > end) {
                int tmp = start;
                start = end;
                end = tmp;
            }
            Editable text = target.getText();
            if (text == null) return;
            if (start == end) {
                text.insert(start, open + close);
                target.setSelection(start + open.length());
            } else {
                text.insert(end, close);
                text.insert(start, open);
                target.setSelection(end + open.length() + close.length());
            }
        } catch (Exception ignored) {
        }
    }

    private void showColorWheelDialog(EditText target) {
        int start = -1;
        int end = -1;
        try {
            start = target.getSelectionStart();
            end = target.getSelectionEnd();
        } catch (Exception ignored) {
        }
        showColorWheelDialog(target, start, end);
    }

    private interface ColorPicked {
        void onColor(int argb, String hex);
    }

    private void showColorWheel(int initialArgb, ColorPicked onApply) {
        LinearLayout root = new LinearLayout(host.hostContext());
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, 0);
        ColorWheelView wheel = new ColorWheelView(host.hostContext());
        LinearLayout.LayoutParams wheelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(300));
        root.addView(wheel, wheelParams);
        LinearLayout previewRow = new LinearLayout(host.hostContext());
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.CENTER_VERTICAL);
        View previewSwatch = new View(host.hostContext());
        LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        swatchParams.rightMargin = dp(8);
        previewRow.addView(previewSwatch, swatchParams);
        TextInputLayout hexInputBox = MpFields.outlinedText(host.hostContext(), "#RRGGBB", null, false);
        EditText hexInput = hexInputBox.getEditText();
        hexInput.setSingleLine(true);
        previewRow.addView(hexInputBox,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(previewRow);
        SeekBar alphaBar = new SeekBar(host.hostContext());
        alphaBar.setMax(255);
        alphaBar.setProgress(255);
        root.addView(alphaBar);
        LinearLayout presetRow = new LinearLayout(host.hostContext());
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        int[] presets = {0xFFF44336, 0xFFE91E63, 0xFF9C27B0, 0xFF2196F3, 0xFF00BCD4,
                0xFF4CAF50, 0xFFFFEB3B, 0xFFFF9800, 0xFFFFC107, 0xFFFFFFFF, 0xFF9E9E9E, 0xFF000000};
        for (int color : presets) {
            TextView swatch = new TextView(host.hostContext());
            swatch.setBackgroundColor(color);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(32), 1f);
            int margin = dp(2);
            params.setMargins(margin, margin, margin, margin);
            final int presetColor = color;
            swatch.setOnClickListener(v -> wheel.setColor(presetColor));
            presetRow.addView(swatch, params);
        }
        root.addView(presetRow);

        final boolean[] syncing = new boolean[1];
        Runnable syncFromWheel = () -> {
            if (syncing[0]) return;
            syncing[0] = true;
            try {
                int color = wheel.getColor(alphaBar.getProgress());
                previewSwatch.setBackgroundColor(color);
                String hex = String.format(alphaBar.getProgress() == 255 ? "#%06X" : "#%08X",
                        alphaBar.getProgress() == 255 ? (color & 0xFFFFFF) : color);
                String cur = hexInput.getText() == null ? "" : hexInput.getText().toString();
                if (!hex.equalsIgnoreCase(cur)) hexInput.setText(hex);
            } finally {
                syncing[0] = false;
            }
        };
        wheel.setListener(syncFromWheel);
        alphaBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                syncFromWheel.run();
            }

            public void onStartTrackingTouch(SeekBar s) {
            }

            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        hexInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (syncing[0]) return;
                syncing[0] = true;
                try {
                    String hex = s.toString().trim();
                    if (!hex.startsWith("#")) hex = "#" + hex;
                    if (hex.matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) {
                        try {
                            int parsed = (int) Long.parseLong(hex.substring(1), 16)
                                    | (hex.length() == 7 ? 0xFF000000 : 0);
                            if ((parsed & 0xFFFFFF) != (wheel.getColor(255) & 0xFFFFFF)) {
                                wheel.setColor(parsed);
                            }
                        } catch (Exception ignored) {
                        }
                    }
                } finally {
                    syncing[0] = false;
                }
            }

            public void afterTextChanged(Editable s) {
            }
        });
        syncFromWheel.run();
        wheel.setColor(initialArgb);
        BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                .setTitle(R.string.pick_a_color)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.apply, (d, w) -> {
                    String hex = hexInput.getText() == null ? "" : hexInput.getText().toString().trim();
                    if (!hex.startsWith("#")) hex = "#" + hex;
                    if (!hex.matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) {
                        feedback(R.string.invalid_hex_color);
                        return;
                    }
                    hex = hex.toUpperCase();
                    int argb;
                    try {
                        argb = (int) Long.parseLong(hex.substring(1), 16)
                                | (hex.length() == 7 ? 0xFF000000 : 0);
                    } catch (Exception e) {
                        feedback(R.string.invalid_hex_color);
                        return;
                    }
                    onApply.onColor(argb, hex);
                })
                .show();
    }

    private void showColorWheelDialog(EditText target, int snapshotStart, int snapshotEnd) {
        final int[] snapshot = new int[]{snapshotStart, snapshotEnd};
        showColorWheel(0xFFFF0000, (argb, hex) -> {
            String tag = "<font color=\"" + hex + "\">";
            if (snapshot[0] >= 0 && snapshot[1] >= 0 && target.getText() != null) {
                int len = target.getText().length();
                int start = Math.max(0, Math.min(snapshot[0], len));
                int end = Math.max(0, Math.min(snapshot[1], len));
                if (start > end) {
                    int tmp = start;
                    start = end;
                    end = tmp;
                }
                try {
                    target.setSelection(start, end);
                } catch (Exception ignored) {
                }
            }
            wrapSelection(target, tag, "</font>");
        });
    }

    private static int clampOffset(String text) {
        return ExitCodeTextRules.defaultInstance.clampOffset(text);
    }

    private void runAddToast(File file, List<String> selectedActivities, String message, boolean sign) {
        OverlayInjectorUtil.ToastOptions toast = new OverlayInjectorUtil.ToastOptions();
        toast.message = message;
        runAddOverlay(file, selectedActivities, toast, null, sign);
    }

    private void runAddOverlay(File file, List<String> selectedActivities,
                               OverlayInjectorUtil.ToastOptions toast,
                               OverlayInjectorUtil.DialogOptions dialog, boolean sign) {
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
                    result = ServiceLocator.get().apkToolsOverlayInjector().injectOverlays(
                            file, selectedActivities, toToastSpec(toast), toDialogSpec(dialog),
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
        UiStorePort.Store settings = ServiceLocator.get().uiStore().open(host.hostContext().getPackageName() + "_preferences");
        final boolean[] sign = new boolean[1];
        LinearLayout layout = new LinearLayout(host.hostContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        layout.setPadding(pad, pad, pad, 0);

        CheckBox autosign = new CheckBox(host.hostContext());
        autosign.setText(R.string.auto_sign);
        autosign.setChecked(sign[0] = ServiceLocator.get().apkToolsSigning().defaultAutoSign());
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        layout.addView(autosign);

        MaterialButton signSettings = UiButtons.create(
                host.hostContext(), R.string.sign_set, R.drawable.baseline_settings_24, UiButtons.Variant.OUTLINED);
        signSettings.setOnClickListener(uiHelper.showSignSettingsDialog());
        LinearLayout.LayoutParams ssLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ssLp.topMargin = dp(4);
        layout.addView(signSettings, ssLp);

        BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                .setTitle(R.string.remove_all_toasts)
                .setMessage(R.string.remove_toasts_info)
                .setView(layout)
                .setPositiveButton(R.string.remove, (dialog, which) -> runRemoveAllToasts(file, sign[0]))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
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
                    result = ServiceLocator.get().apkToolsOverlayInjector().removeAllToasts(file, logger::logMessage);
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
        return ServiceLocator.get().apkToolsInfoQuery().packageNameOf(filePath);
    }

    private static OverlayInjectorUtil.AdvWidget copyAdvWidget(OverlayInjectorUtil.AdvWidget w) {
        if (w == null) return null;
        return toAdvWidget(ServiceLocator.get().apkToolsOverlayInjector().copyWidget(toWidgetSpec(w)));
    }

    private static OverlayToastSpec toToastSpec(OverlayInjectorUtil.ToastOptions s) {
        if (s == null) return null;
        return new OverlayToastSpec(s.message, s.longDuration, s.gravity, s.xOffset, s.yOffset,
                s.html, s.base64, s.hookMethod, s.protectCode);
    }

    private static OverlayInjectorUtil.ToastOptions toToastOptions(OverlayToastSpec s) {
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

    private static OverlayWidgetSpec toWidgetSpec(OverlayInjectorUtil.AdvWidget s) {
        if (s == null) return null;
        return new OverlayWidgetSpec(s.kind, s.text, s.textSizeSp, s.textColor, s.fontStyle,
                s.font, s.fontPath, s.imageB64, s.btnAction, s.url, s.btnBg, s.btnBg2,
                s.btnCornerRadiusDp, s.btnBorderWidthDp, s.btnBorderColor, s.btnPaddingDp,
                s.btnAnim, s.btnAnimColors, s.btnAnimSpeedMs, s.btnAnimRainbow, s.leftDp, s.topDp);
    }
    private static OverlayInjectorUtil.AdvWidget toAdvWidget(OverlayWidgetSpec s) {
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
    private static OverlayDialogSpec toDialogSpec(OverlayInjectorUtil.DialogOptions s) {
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
    private static OverlayInjectorUtil.DialogOptions toDialogOptions(OverlayDialogSpec s) {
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
