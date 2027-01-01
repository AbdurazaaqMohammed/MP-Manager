package io.github.abdurazaaqmohammed.ui.apk;

import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.ArrayList;
import java.util.Arrays;

/** Overlay form model and helpers extracted from ApkOverlayTools (W-13 pass 3). */
final class OverlayForm {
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

    static OverlayForm fillForm(View view) {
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

    static String textOf(EditText e) {
        return e != null && e.getText() != null ? e.getText().toString() : "";
    }

    static void setText(EditText e, String s) {
        if (e != null) e.setText(s == null ? "" : s);
    }

    static void applyProtectionUi(OverlayForm f, String hookMethod, boolean protectCode) {
        if (f.hookMethodTv != null) {
            f.hookMethodTv.setText("onResume".equals(hookMethod) ? "onResume" : "onCreate", false);
        }
        if (f.protectCodeSwitch != null) {
            f.protectCodeSwitch.setChecked(protectCode);
        }
    }
}
