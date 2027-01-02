package io.github.abdu.ui.system.ocr;
// ScreenOcrActivity Builds the home/setup screen: language picker, runtime pack, model download and start buttons. Bodies move verbatim from ScreenOcrActivity.

import android.os.Build;
import android.widget.LinearLayout;
import android.widget.ProgressBar;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.tools.ocr.OcrLanguage;
import io.github.abdu.feature.system.ocr.OcrSession;
import io.github.abdu.plugins.packs.PackCatalog;
import io.github.abdu.plugins.packs.PackDescriptor;
import io.github.abdu.plugins.packs.PackPrompts;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.DialogUtil;

public final class ScreenOcrHomeOps {

    private ScreenOcrHomeOps() {
    }

    static void showHome(ScreenOcrActivity host) {
        if (host.content == null) return;
        host.content.removeAllViews();
        host.displayedImage = null;
        host.displayedResult = null;
        host.preview = null;
        host.status = null;
        host.progress = null;
        host.downloadButton = null;
        host.startButton = null;
        host.recognizeButton = null;
        host.copyButton = null;
        host.shareButton = null;
        host.resultText = null;
        host.cropActions = null;
        host.resultActions = null;
        host.smartActions = null;
        host.language = host.ocrModels.selectedLanguage();
        host.addText(host.content, R.string.ocr_intro, 20);
        host.addText(host.content, R.string.ocr_privacy, 14);
        if (Build.VERSION.SDK_INT < 24) {
            host.addText(host.content, R.string.ocr_android_required, 16);
            return;
        }
        if (!host.ocrModels.isRuntimePackInstalled()) {
            LinearLayout runtime = host.card(host.content);
            host.addText(runtime, R.string.ocr_runtime_title, 18);
            host.addText(runtime, R.string.ocr_runtime_description, 14);
            PackDescriptor pack = PackCatalog.byId(PackCatalog.load(host), "ocr");
            if (pack == null || !pack.hasChecksum()) {
                host.addText(runtime, R.string.ocr_runtime_unpublished, 14);
            } else {
                MaterialButton install = host.button(runtime, R.string.ocr_download_runtime, false);
                install.setEnabled(!PackPrompts.isDownloading(pack.id));
                install.setOnClickListener(v -> DialogUtil.showStyled(BaseDialog.builder(host)
                        .setTitle(R.string.ocr_runtime_title).setMessage(R.string.ocr_runtime_description)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.ocr_download_runtime,
                                (dialog, which) -> {
                                    install.setEnabled(false);
                                    PackPrompts.downloadPack(host, pack, () -> {
                                        if (!host.isFinishing() && !host.isDestroyed()) showHome(host);
                                    }, install);
                                })));
            }
            return;
        }
        LinearLayout models = host.card(host.content);
        List<OcrLanguage> languages = host.ocrModels.languages();
        List<String> labels = new ArrayList<>();
        for (OcrLanguage item : languages) labels.add(host.getString(item.label()));
        TextInputLayout dropdown = MpFields.exposedSelect(host, host.getString(R.string.ocr_language),
                labels.toArray(new String[0]), languages.indexOf(host.language),
                position -> {
                    host.language = languages.get(position);
                    host.ocrModels.selectLanguage(host.language.id());
                    OcrSession.releaseEngine();
                    showHome(host);
                });
        MaterialAutoCompleteTextView field = (MaterialAutoCompleteTextView) dropdown.getEditText();
        models.addView(dropdown, new LinearLayout.LayoutParams(-1, -2));
        host.status = host.addText(models, host.ocrModels.isModelReady(host.language.id()) ? R.string.ocr_model_ready : R.string.ocr_model_missing, 14);
        host.progress = new ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal);
        host.progress.setMax(100);
        models.addView(host.progress, new LinearLayout.LayoutParams(-1, host.dp(8)));
        host.downloadButton = host.button(models, R.string.ocr_download_model, true);
        host.downloadButton.setOnClickListener(v -> {
            if (host.ocrModels.downloadState().running()) host.ocrModels.cancelDownload();
            else DialogUtil.showStyled(BaseDialog.builder(host).setTitle(R.string.ocr_download_model)
                    .setMessage(host.getString(R.string.ocr_download_confirm, host.getString(host.language.label())))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.ocr_download_model,
                            (dialog, which) -> host.ocrModels.downloadModel(host.language.id())));
        });
        host.startButton = host.button(host.content, ScreenOcrService.isRunning() ? R.string.ocr_stop : R.string.ocr_start, false);
        host.startButton.setIconResource(R.drawable.screen_ocr_24px);
        host.startButton.setOnClickListener(v -> {
            if (ScreenOcrService.isRunning()) {
                ScreenOcrService.stop(host);
                host.startButton.setText(R.string.ocr_start);
            } else host.startCapture();
        });
        MaterialButton importButton = host.button(host.content, R.string.ocr_import, true);
        importButton.setEnabled(host.ocrModels.isModelReady(host.language.id()));
        importButton.setOnClickListener(v -> host.imagePicker.launch(new String[]{"image/*"}));
        host.addText(host.content, R.string.ocr_capture_help, 14);
        host.updateDownloads(host.ocrModels.downloadState());
    }
}