package io.github.abdurazaaqmohammed.ui.apk;

import io.github.abdurazaaqmohammed.ui.apk.ApkBatchTools;
import io.github.abdurazaaqmohammed.ui.apk.ApkInfoDialogs;
import io.github.abdurazaaqmohammed.ui.apk.ApkOverlayTools;
import io.github.abdurazaaqmohammed.re.api.ApkSignatureToolsBridge;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;

import java.io.File;
import java.util.List;


public class ApkToolsHandler {

    private final MainActivity context;
    private final DialogUtil dialogUtil;
    private final UIHelper uiHelper;
    private final boolean pane1;
    private final ApkManifestEditor manifestEditor;
    private final ApkSignatureToolsBridge signatures;
    private final ApkBatchTools batch;
    private final ApkOverlayTools overlay;
    private final ApkInfoDialogs info;

    public ApkToolsHandler(MainActivity context, DialogUtil dialogUtil, UIHelper uiHelper,
                           boolean pane1, ApkManifestEditor manifestEditor) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.uiHelper = uiHelper;
        this.pane1 = pane1;
        this.manifestEditor = manifestEditor;
        this.signatures = ReGatewayHolder.gateway().newApkSignatureTools(context, dialogUtil, uiHelper, pane1);
        this.batch = new ApkBatchTools(context, dialogUtil, uiHelper, pane1);
        this.overlay = new ApkOverlayTools(context, dialogUtil, uiHelper, pane1);
        this.info = new ApkInfoDialogs(context, dialogUtil, uiHelper, pane1, manifestEditor, signatures, overlay);
    }

    public void batchSignApks(List<File> apks) {
        signatures.batchSignApks(apks);
    }

    public void showCompareApksDialog(File f1, File f2) {
        batch.showCompareApksDialog(f1, f2);
    }

    public void batchOptimizeApks(List<File> apks) {
        batch.batchOptimizeApks(apks);
    }

    public void showDecompileOptionsDialog(File file, String fileName) {
        info.showDecompileOptionsDialog(file, fileName);
    }

    public void showApkInfoDialog(File file, String fileName) {
        info.showApkInfoDialog(file, fileName);
    }

    public void showApkInfoDialog(File file, String fileName, boolean isApksSplit) {
        info.showApkInfoDialog(file, fileName, isApksSplit);
    }
}
