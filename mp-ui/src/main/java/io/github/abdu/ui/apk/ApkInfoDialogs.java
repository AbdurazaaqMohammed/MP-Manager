package io.github.abdu.ui.apk;
import io.github.abdu.ui.apk.ApkOverlayTools;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.re.api.ApkSignatureDialogsApi;
import io.github.abdu.re.api.ApkToolsDialogApi;
import io.github.abdu.re.api.ApkToolsDialogHolder;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.common.util.UIHelper;
import android.annotation.SuppressLint;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.textfield.TextInputEditText;
import com.reandroid.apk.APKLogger;
import java.io.File;





/**
 * APK info + decompile option dialogs extracted from ApkToolsHandler.
 */
public class ApkInfoDialogs {

    final MainActivity context;
    final DialogUtil dialogUtil;
    final UIHelper uiHelper;
    final boolean pane1;
    final ApkManifestEditor manifestEditor;
    final ApkSignatureDialogsApi signatures;
    final ApkOverlayTools overlay;
    final ApkToolsDialogApi dialogs = ApkToolsDialogHolder.dialogs();
    /** file identity + availability triple shared by the info loader and More menu. */
    File nativeScanFile;
    long nativeScanSize;
    long nativeScanModified;
    boolean[] nativeScanResult;

    public ApkInfoDialogs(MainActivity context,
                          DialogUtil dialogUtil,
                          UIHelper uiHelper, boolean pane1,
                          ApkManifestEditor manifestEditor,
                          ApkSignatureDialogsApi signatures, ApkOverlayTools overlay) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.uiHelper = uiHelper;
        this.pane1 = pane1;
        this.manifestEditor = manifestEditor;
        this.signatures = signatures;
        this.overlay = overlay;
    }







    private boolean onRefactorOk(UiStorePort.Store settings,
                                  MaterialRadioButton obfuscateMode,
                                  MaterialRadioButton restoreMode,
                                  TextInputEditText prefixInput,
                                  String[] mappingPath, String[] publicXmlPath,
                                  File file, File outputFile, String fileName) {
        return ApkInfoRefactorOps.onRefactorOk(this, settings, obfuscateMode, restoreMode, prefixInput, mappingPath, publicXmlPath, file, outputFile, fileName);
    }

    static io.github.abdu.domain.apk.extract.OperationProgress resGuardProgress(
            APKLogger logger) {
        return new io.github.abdu.domain.apk.extract.OperationProgress() {
            @Override public void onMessage(String message) {
                if (message != null) logger.logMessage(message);
            }
        };
    }

    void feedback(CharSequence message) { ApkInfoDialogsLibPatcher.feedback(context, message); }




    private void showApkMoreDialog(File file, String fileName, String filePath, boolean pane1) { ApkInfoMoreMenuDialogOps.showApkMoreDialog(this, file, fileName, filePath, pane1); }

    void dispatchApkMoreAction(String actionId, File file, String fileName, String filePath, boolean pane1) { ApkInfoMoreActionDispatchOps.dispatchApkMoreAction(this, actionId, file, fileName, filePath, pane1); }


    public void showDecompileOptionsDialog(File file, String fileName) { ApkInfoDecompileFlowOps.showDecompileOptionsDialog(this, file, fileName); }


    @SuppressLint("RequestInstallPackagesPolicy")
    public void showApkInfoDialog(File file, String fileName) {
        ApkInfoDetailsOps.showApkInfoDialog(this, file, fileName);
    }

    @SuppressLint("RequestInstallPackagesPolicy")
    public void showApkInfoDialog(File file, String fileName, boolean isApksSplit) {
        ApkInfoDetailsOps.showApkInfoDialog(this, file, fileName, isApksSplit);
    }



    int dp(int dp) { return ApkInfoRootInfoOps.dp(this, dp); }

}
