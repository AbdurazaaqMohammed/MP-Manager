package io.github.abdu.ui.apk;

import io.github.abdu.app.UiPortsApkTools;
import io.github.abdu.domain.apk.tools.ApkResObfuscateResult;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;

import android.text.TextUtils;

import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.textfield.TextInputEditText;

import com.reandroid.apk.APKLogger;
import com.reandroid.apkeditor.refactor.RefactorOptions;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.Future;

// ApkInfoDialogs REFACTOR dialog OK dispatch. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoRefactorOps {
    private ApkInfoRefactorOps() {}

    /**
     * REFACTOR dialog OK dispatch (§8.151). Returns {@code true} when the dialog
     * should dismiss (validation passed and work launched); {@code false} keeps
     * it open on a validation failure so the draft is not lost.
     */
    static boolean onRefactorOk(ApkInfoDialogs host, UiStorePort.Store settings,
                                  MaterialRadioButton obfuscateMode,
                                  MaterialRadioButton restoreMode,
                                  TextInputEditText prefixInput,
                                  String[] mappingPath, String[] publicXmlPath,
                                  File file, File outputFile, String fileName) {
        final boolean obfuscate = obfuscateMode.isChecked();
        final boolean restore = restoreMode.isChecked();
        final String prefix = prefixInput.getText() != null
                ? prefixInput.getText().toString() : "r";
        final String chosenMapping = mappingPath[0];
        final boolean clean = settings.getBoolean("cleanMeta", true);
        final boolean force = settings.getBoolean("flagForce", false);
        if (obfuscate) {
            try {
                UiPortsApkTools.apkToolsResGuard().validateResRootPrefix(prefix);
            } catch (IllegalArgumentException e) {
                host.feedback(e.getMessage());
                return false;
            }
        }
        settings.edit().putString("resguardPrefix", prefix).apply();
        if (restore && TextUtils.isEmpty(chosenMapping)) {
            host.feedback(host.context.getString(R.string.resguard_mapping_missing));
            return false;
        }
        ProgressManager pm = new ProgressManager(host.context, false)
                .setOperation(R.string.loading)
                .setFile(file.getName())
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(true)
                .show();
        APKLogger logger = pm.getLogger(15, 95);
        Future<?> future = AppExecutors.io().submit(() -> {
            boolean existedBefore = outputFile.exists();
            try {
                pm.control().checkpoint();
                pm.setProgress(15, 100);
                if (obfuscate) {
                    final ApkResObfuscateResult obfResult = UiPortsApkTools.apkToolsResGuard()
                            .obfuscateResources(file, outputFile, prefix, null, null, clean, force,
                                    host.resGuardProgress(logger));
                    pm.control().checkpoint();
                    pm.setProgress(100, 100);
                    File mappingFile = ApkInfoDialogsResGuard.mappingFileFor(outputFile);
                    AppExecutors.runOnUiIfAlive(host.context, () -> {
                        host.feedback(host.context.getString(
                                R.string.resguard_obfuscated, fileName,
                                obfResult.renamedEntries(), obfResult.renamedPaths(),
                                mappingFile.getName()));
                        host.context.refreshAllPanes();
                    });
                } else if (restore) {
                    int restored = UiPortsApkTools.apkToolsResGuard().restoreResources(file, outputFile,
                            new File(chosenMapping), clean, force, host.resGuardProgress(logger));
                    pm.control().checkpoint();
                    pm.setProgress(100, 100);
                    AppExecutors.runOnUiIfAlive(host.context, () -> {
                        host.feedback(host.context.getString(
                                R.string.resguard_restored, fileName, restored));
                        host.context.refreshAllPanes();
                    });
                } else {
                    RefactorOptions options = new RefactorOptions();
                    options.inputFile = file;
                    options.outputFile = outputFile;
                    options.cleanMeta = clean;
                    options.fixTypeNames = settings.getBoolean("fixTypes", true);
                    options.force = force;
                    if (!options.force && options.outputFile.exists()) {
                        throw new IOException("Output already exists: " + options.outputFile.getName());
                    }
                    String pXmlFilePath = publicXmlPath[0];
                    if (!TextUtils.isEmpty(pXmlFilePath)) options.publicXml = new File(pXmlFilePath);
                    options.newCommandExecutor(logger).runCommand();
                    pm.setProgress(100, 100);
                    AppExecutors.runOnUiIfAlive(host.context, () -> {
                        host.feedback(host.context.getString(R.string.refactored, fileName));
                        host.context.refreshAllPanes();
                    });
                }
            } catch (OutOfMemoryError oom) {
                if (!existedBefore) //noinspection ResultOfMethodCallIgnored
                    outputFile.delete();
                System.gc();
                AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(
                        new OutOfMemoryError(host.context.getString(R.string.out_of_memory_operation))));
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    if (!existedBefore) {
                        //noinspection ResultOfMethodCallIgnored
                        outputFile.delete();
                        if (obfuscate) //noinspection ResultOfMethodCallIgnored
                            ApkInfoDialogsResGuard.mappingFileFor(outputFile).delete();
                    }
                    AppExecutors.runOnUiIfAlive(host.context, () -> host.feedback(host.context.getString(R.string.cancelled)));
                    return;
                }
                AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(e));
            } finally {
                logger.close();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
        return true;
    }
}
