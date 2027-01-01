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
    final UIHelper uiHelper;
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

    ImageView overlayImagePreviewView;
    String overlayImageBase64;
    String overlayVideoPath;
    String overlayAudioPath;
    OverlayForm activeOverlayForm;
    Runnable activeAdvRender;
    static OverlayOptions.AdvWidget styleClipboard;

    private final ApkOverlayFontOps fontOps = new ApkOverlayFontOps(this);

    ApkOverlayFormatOps formatOps = new ApkOverlayFormatOps(this);

    private final ApkOverlayStyleOps styleOps = new ApkOverlayStyleOps(this);

    final ApkOverlayImageOps imageOps = new ApkOverlayImageOps(this);

    final ApkOverlayMediaOps mediaOps = new ApkOverlayMediaOps(this);

    private final ApkOverlayToastDialogOps toastDialogOps = new ApkOverlayToastDialogOps(this);

    private final ApkOverlayOptionsOps optionsOps = new ApkOverlayOptionsOps(this);

    void renderAdvSafe() {
        if (activeAdvRender != null) activeAdvRender.run();
    }

    static int imagePlaceholderColor(android.content.Context context) {
        return MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorSurfaceVariant, 0xFF9E9E9E);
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



    OverlayOptions.DialogOptions collectDialog(OverlayForm f) {
        return optionsOps.collectDialog(f);
    }

    OverlayOptions.DialogOptions collectAdvanced(OverlayForm f,
            List<OverlayOptions.AdvWidget> widgets) {
        return optionsOps.collectAdvanced(f, widgets);
    }

    private boolean isActionOpenUrl(CharSequence text) {
        return optionsOps.isActionOpenUrl(text);
    }

    OverlayOptions.ToastOptions collectToast(OverlayForm f) {
        return optionsOps.collectToast(f);
    }

    void applyAdvanced(OverlayForm f, List<OverlayOptions.AdvWidget> widgets,
            OverlayOptions.AdvWidget[] selected, OverlayOptions.DialogOptions o) {
        optionsOps.applyAdvanced(f, widgets, selected, o);
    }

    void applyToast(OverlayForm f, OverlayOptions.ToastOptions o) {
        optionsOps.applyToast(f, o);
    }

    void applyDialog(OverlayForm f, OverlayOptions.DialogOptions o) {
        optionsOps.applyDialog(f, o);
    }

    void refreshProfiles(OverlayForm f, boolean isToast) {
        optionsOps.refreshProfiles(f, isToast);
    }

    private static void setText(EditText e, String s) {
        OverlayForm.setText(e, s);
    }

    static void applyProtectionUi(OverlayForm f, String hookMethod, boolean protectCode) {
        OverlayForm.applyProtectionUi(f, hookMethod, protectCode);
    }

    OverlayForm fillForm(View view) {
        return OverlayForm.fillForm(view);
    }

    void attachFormatMenu(EditText target) {
        formatOps.attachFormatMenu(target);
    }

    void syncMediaUi(OverlayForm f) {
        mediaOps.syncMediaUi(f);
    }

    void syncAudioUi(OverlayForm f) {
        mediaOps.syncAudioUi(f);
    }

    void stopAudioPreview(OverlayForm f) {
        mediaOps.stopAudioPreview(f);
    }

    void toggleAudioPreview(OverlayForm f) {
        mediaOps.toggleAudioPreview(f);
    }

    void updatePreviewImage(OverlayForm f) {
        mediaOps.updatePreviewImage(f);
    }

    void setupStyleControls(View view, OverlayForm f, Runnable updatePreview) {
        styleOps.setupStyleControls(view, f, updatePreview);
    }

    void refreshStyleLabels(OverlayForm f) {
        styleOps.refreshStyleLabels(f);
    }

    void updateStylePreview(OverlayForm f) {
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

    void pickImage(ApkOverlayImageOps.ImagePicked cb) {
        imageOps.pickImage(cb);
    }

    void refreshFontLabels(OverlayForm f) { fontOps.refreshFontLabels(f); }

    void refreshAdvFontLabels(OverlayForm f) { fontOps.refreshAdvFontLabels(f); }

    static Typeface loadTypeface(String font, String fontPath) { return ApkOverlayFontOps.loadTypeface(font, fontPath); }

    String widgetFontLabel(OverlayOptions.AdvWidget w) { return fontOps.widgetFontLabel(w); }

    void showFontPickerDialog(ApkOverlayFontOps.FontApplier applier, String currentFont, String currentFontPath,
            MaterialButton labelBtn) {
        fontOps.showFontPickerDialog(applier, currentFont, currentFontPath, labelBtn);
    }

    void showFontPicker(OverlayOptions.AdvWidget w, MaterialButton fontBtn) { fontOps.showFontPicker(w, fontBtn); }

    void pickAudioFile(ApkOverlayFontOps.AudioPicked cb) { fontOps.pickAudioFile(cb); }

    void pickVideoFile(ApkOverlayFontOps.VideoPicked cb) { fontOps.pickVideoFile(cb); }

    static void applyWidgetTypeface(TextView tv, OverlayOptions.AdvWidget w, OverlayForm f) { ApkOverlayFontOps.applyWidgetTypeface(tv, w, f); }

    private void showToastMessageDialog(File file, List<String> selectedActivities) {
        toastDialogOps.showToastMessageDialog(file, selectedActivities);
    }

    private void syncUrlBox(MaterialAutoCompleteTextView actionTv, TextInputEditText urlInput) {
        if (actionTv == null || urlInput == null || !(urlInput.getParent() instanceof View)) return;
        boolean open = isActionOpenUrl(actionTv.getText());
        ((View) urlInput.getParent()).setVisibility(open ? View.VISIBLE : View.GONE);
    }

    void syncUrlBoxes(OverlayForm f) {
        if (f == null) return;
        syncUrlBox(f.posAction, f.posUrl);
        syncUrlBox(f.negAction, f.negUrl);
        syncUrlBox(f.neuAction, f.neuUrl);
    }

    void bindUrlVisibility(OverlayForm f) {
        MaterialAutoCompleteTextView[] actions = {f.posAction, f.negAction, f.neuAction};
        for (MaterialAutoCompleteTextView actionTv : actions) {
            if (actionTv == null) continue;
            actionTv.setOnItemClickListener((p, v, pos, id) -> syncUrlBoxes(f));
        }
        syncUrlBoxes(f);
    }

        String actionUrl(MaterialAutoCompleteTextView actionTv, TextInputEditText urlInput, boolean[] badUrl) {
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

    static int clampOffset(String text) {
        return ExitCodeTextRules.defaultInstance.clampOffset(text);
    }

    private void runAddToast(File file, List<String> selectedActivities, String message, boolean sign) {
        OverlayOptions.ToastOptions toast = new OverlayOptions.ToastOptions();
        toast.message = message;
        runAddOverlay(file, selectedActivities, toast, null, sign);
    }

    private interface OverlayOperation {
        File run(APKLogger logger) throws Exception;
    }

    private void runOverlayOperation(File file, int operationLabel, boolean sign,
                                     OverlayOperation operation) {
        ApkSigningApi.SigningKey[] signer = new ApkSigningApi.SigningKey[1];
        Runnable doRun = () -> {
            ProgressManager pm = new ProgressManager(((android.app.Activity) host.hostContext()), false)
                    .setOperation(operationLabel)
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
                    result = operation.run(logger);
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
            doRun.run();
        }); else doRun.run();
    }

    void runAddOverlay(File file, List<String> selectedActivities,
                               OverlayOptions.ToastOptions toast,
                               OverlayOptions.DialogOptions dialog, boolean sign) {
        runOverlayOperation(file, R.string.saving, sign,
                logger -> UiPortsApkTools.apkToolsOverlayInjector().injectOverlays(
                        file, selectedActivities, ApkOverlayToolsConversion.toToastSpec(toast), ApkOverlayToolsConversion.toDialogSpec(dialog),
                        logger::logMessage));
    }

    private void runRemoveAllToasts(File file, boolean sign) {
        runOverlayOperation(file, R.string.remove_all_toasts, sign,
                logger -> UiPortsApkTools.apkToolsOverlayInjector().removeAllToasts(file, logger::logMessage));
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

    public String getPackageNameFromApk(String filePath) {
        return UiPortsApkTools.apkToolsInfoQuery().packageNameOf(filePath);
    }
}
