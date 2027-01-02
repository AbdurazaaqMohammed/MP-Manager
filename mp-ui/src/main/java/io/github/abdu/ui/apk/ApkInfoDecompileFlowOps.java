package io.github.abdu.ui.apk;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import com.reandroid.apk.APKLogger;
import com.reandroid.apkeditor.decompile.DecompileOptions;
import com.reandroid.apkeditor.decompile.Decompiler;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkTools;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.feature.apk.Aapt2ResourceDecompiler;
import io.github.abdu.feature.apk.ApkDecompileStaging;
import io.github.abdu.feature.apk.FrameworkExtractor;
import io.github.abdu.feature.apk.FrameworkVersions;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;

// ApkInfoDialogs decompile options and dex-to-java flow. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoDecompileFlowOps {

    private ApkInfoDecompileFlowOps() {
    }

    public static void handleApkToJava(ApkInfoDialogs host, File file, String fileName) {
        String baseName = fileName.replaceFirst("\\.[^.]+$", "");
        io.github.abdu.re.api.ReGateway reGateway = io.github.abdu.re.api.ReGatewayHolder.gateway();
        io.github.abdu.re.api.ReGateway.DexPreExtractHandle session = reGateway.preExtractAllDex(host.context, file, false);
        ProgressManager pm = new ProgressManager(host.context, false)
                .setOperation(R.string.decompile)
                .setText(host.context.getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                try {
                    while (!session.await(60, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                        if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                        int tot = session.total();
                        if (tot > 0) {
                            int ext = Math.min(session.extracted(), tot);
                            pm.setProgress(ext, tot);
                            pm.setItems(ext, tot);
                        }
                    }
                    int finalTot = session.total();
                    if (finalTot > 0) {
                        pm.setProgress(finalTot, finalTot);
                        pm.setItems(finalTot, finalTot);
                    }
                } catch (InterruptedException e) {
                    return;
                }
                if (pm.isCancelling()) return;
                if (session.error() != null) {
                    AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(session.error()));
                    return;
                }
                List<File> dexFiles = new ArrayList<>();
                ArrayList<String> dexPaths = new ArrayList<>();
                try {
                    List<String> names = UiPortsApkTools.apkToolsDexPatch().listDexEntries(file);
                    for (String name : names) {
                        File f = new File(session.outputDir(), name);
                        dexFiles.add(f);
                        dexPaths.add(f.getAbsolutePath());
                    }
                } catch (Exception e) {
                    AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(e));
                    return;
                }

                if (dexFiles.isEmpty()) {
                    AppExecutors.runOnUiIfAlive(host.context, () -> host.feedback(host.context.getString(R.string.no_files_found)));
                    return;
                }

                if (pm.isCancelling()) return;
                AppExecutors.runOnUiIfAlive(host.context, () -> host.dialogs.promptDecompileAction(
                        host.context, dexFiles, file, baseName,
                        () -> {
                            io.github.abdu.re.api.DexToolsFacade dexTools = io.github.abdu.re.api.ReGatewayHolder.gateway()
                                    .newDexTools(host.context, host.context, host.pane1, null);
                            dexTools.openDexPlusFiles(dexPaths, null, file, "classes.dex", true);
                        }
                ));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    public static void showDecompileOptionsDialog(ApkInfoDialogs host, File file, String fileName) {
        UiStorePort.Store settings = UiPortsPrefs.uiStore().open(host.context.getPackageName() + "_preferences");

        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.context);
        View dialogView = BaseDialog.inflate(builder.getContext(), R.layout.dialog_decompile_options);
        MaterialAutoCompleteTextView frameworkVersion = dialogView.findViewById(R.id.frameworkVersion);
        MaterialAutoCompleteTextView decodeTypes = dialogView.findViewById(R.id.decodeTypes);
        MaterialAutoCompleteTextView dexLibrary = dialogView.findViewById(R.id.dexLibrary);
        TextInputEditText loadDex = dialogView.findViewById(R.id.loadDex);
        CompoundButton flagDex = dialogView.findViewById(R.id.flagDex);
        CompoundButton noDexDebug = dialogView.findViewById(R.id.noDexDebug);
        CompoundButton dexMarkers = dialogView.findViewById(R.id.dexMarkers);
        CompoundButton flagForce = dialogView.findViewById(R.id.flagForce);
        CompoundButton keepResPath = dialogView.findViewById(R.id.keepResPath);
        CompoundButton splitJson = dialogView.findViewById(R.id.splitJson);
        CompoundButton vrd = dialogView.findViewById(R.id.vrd);

        int[] frameworkVersions = host.context.getResources().getIntArray(R.array.framework_versions);
        int savedFramework = settings.getInt("fwVer", FrameworkVersions.DEFAULT_FRAMEWORK_API);
        int frameworkSelection = FrameworkVersions.resolveFrameworkIndex(frameworkVersions, savedFramework);
        String[] frameworkStrings = new String[frameworkVersions.length];
        for (int i = 0; i < frameworkVersions.length; i++) {
            frameworkStrings[i] = Integer.toString(frameworkVersions[i]);
        }
        ArrayAdapter<String> frameworkAdapter = new ArrayAdapter<>(host.context,
                android.R.layout.simple_dropdown_item_1line, frameworkStrings);
        frameworkVersion.setAdapter(frameworkAdapter);
        frameworkVersion.setText(frameworkStrings[frameworkSelection], false);
        frameworkVersion.setOnItemClickListener((parent, view, position, id) -> settings.edit().putInt("fwVer", frameworkVersions[position]).apply());

        // Seed once from the retired engine-checkbox preferences: aapt2 was
        // selected there means decode type aapt2 here.
        if (settings.getBoolean("decompile_aapt2", false)
                || "aapt2".equals(settings.getString("decompile_engine", ""))) {
            settings.edit().putInt("decodeTypes", 4).apply();
        }
        settings.edit().remove("decompile_aapt2").remove("decompile_reandroid")
                .remove("decompile_engine").apply();
        String[] decodeTypesArray = new String[]{"xml", "json", "raw", "sig", "aapt2"};
        int savedDecodeType = Math.max(0, Math.min(decodeTypesArray.length - 1,
                settings.getInt("decodeTypes", 0)));
        ArrayAdapter<String> decodeAdapter = new ArrayAdapter<>(host.context, android.R.layout.simple_dropdown_item_1line, decodeTypesArray);
        decodeTypes.setAdapter(decodeAdapter);
        decodeTypes.setText(decodeTypesArray[savedDecodeType], false);
        decodeTypes.setOnItemClickListener((parent, view, position, id) -> settings.edit().putInt("decodeTypes", position).apply());

        String[] dexLibraryArray = new String[]{"Internal (REAndroid)", "developer-krushna"};
        int savedDexLib = settings.getInt("dexLib", 0);
        ArrayAdapter<String> dexAdapter = new ArrayAdapter<>(host.context,
                android.R.layout.simple_dropdown_item_1line, dexLibraryArray);
        dexLibrary.setAdapter(dexAdapter);
        dexLibrary.setText(dexLibraryArray[savedDexLib], false);
        dexLibrary.setOnItemClickListener((parent, view, position, id) -> settings.edit().putInt("dexLib", position).apply());

        int savedLoadDex = settings.getInt("loadDex", 3);
        loadDex.setText(String.valueOf(savedLoadDex));
        loadDex.addTextChangedListener(new TextWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                try {
                    settings.edit().putInt("loadDex", Integer.parseInt(s.toString())).apply();
                } catch (NumberFormatException ignored) {}
            }
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        });

        flagDex.setChecked(settings.getBoolean("flagDex", false));
        flagDex.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("flagDex", isChecked).apply());

        noDexDebug.setChecked(settings.getBoolean("noDexDebug", true));
        noDexDebug.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("noDexDebug", isChecked).apply());

        dexMarkers.setChecked(settings.getBoolean("dexMarkers", false));
        dexMarkers.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("dexMarkers", isChecked).apply());

        flagForce.setChecked(settings.getBoolean("flagForce", false));
        flagForce.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("flagForce", isChecked).apply());

        keepResPath.setChecked(settings.getBoolean("keepResPath", false));
        keepResPath.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("keepResPath", isChecked).apply());

        splitJson.setChecked(settings.getBoolean("splitJson", true));
        splitJson.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("splitJson", isChecked).apply());

        vrd.setChecked(settings.getBoolean("vrd", true));
        vrd.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("vrd", isChecked).apply());

        builder.setTitle(R.string.decompile_options)
                .setView(dialogView)
                .setPositiveButton(R.string.decompile, null)
                .setNegativeButton(android.R.string.cancel, null);
        AlertDialog decompileDialog = builder.show();
        KeyboardUtil.resizeForIme(decompileDialog);
        DialogUtil.keepButtonsHorizontal(decompileDialog);
        ApkInfoChromeOps.applyChrome(decompileDialog);
        ApkInfoChromeOps.applyBodyChrome(dialogView);
        // Decode type "aapt2" runs REAndroid in raw mode (no resource
        // decoding) and then fills res/ with the AAPT2 decode in the same
        // operation. All other decode types are REAndroid-only.
        decompileDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            boolean doAapt2 = settings.getInt("decodeTypes", 0) == 4;
            decompileDialog.dismiss();
            Runnable startDecompile = () -> {
                ProgressManager pm = new ProgressManager(host.context, false)
                        .setOperation(R.string.decompile)
                        .setFile(file.getName())
                        .setText(host.context.getString(R.string.decompile))
                        .setProgress(0, 100)
                        .setCancellable(true)
                        .setHideable(true)
                        .show();
                APKLogger logger = doAapt2 ? pm.getLogger(0, 75) : pm.getLogger();
                Future<?> future = AppExecutors.io().submit(() -> {
                    File reandroidOutputFile = null;
                    File aapt2OutputDir = null;
                    File stageDir = null;
                    File stagedOutput = null;
                    File workOutput = null;
                    boolean stageOutput = false;
                    int aapt2XmlFiles = 0;
                    boolean ownsOutputDir = false;
                    try {
                        {
                            int fwVer = settings.getInt("fwVer", FrameworkVersions.DEFAULT_FRAMEWORK_API);
                            int loadDexValue = settings.getInt("loadDex", 3);
                            int decodeTypesValue = settings.getInt("decodeTypes", 0);
                            int dexLibValue = settings.getInt("dexLib", 0);
                            boolean keepDex = settings.getBoolean("flagDex", false);
                            boolean noDexDebugValue = settings.getBoolean("noDexDebug", true);
                            boolean dexMarkersValue = settings.getBoolean("dexMarkers", false);
                            boolean forceDeleteOutputPath = settings.getBoolean("flagForce", false);
                            boolean keepResPathValue = settings.getBoolean("keepResPath", false);
                            boolean splitJsonValue = settings.getBoolean("splitJson", true);
                            boolean vrdValue = settings.getBoolean("vrd", true);
                            DecompileOptions decompileOptions = new DecompileOptions();
                            decompileOptions.inputFile = file;
                            String decExt = FilenameUtils.getExtension(fileName);
                            File outputFile = new File(decExt.isEmpty()
                                    ? file.getPath() + "_decompiled"
                                    : file.getPath().replaceFirst("(?i)\\." + java.util.regex.Pattern.quote(decExt) + "$", ""));
                            boolean existedWithContent = false;
                            if (outputFile.exists()) {
                                String[] existing = outputFile.list();
                                existedWithContent = !outputFile.isDirectory() || (existing != null && existing.length > 0);
                            }
                            File apkParent = file.getAbsoluteFile().getParentFile();
                            if (apkParent != null && apkParent.equals(outputFile.getAbsoluteFile())) {
                                throw new IOException("Refusing to decompile into the APK folder: " + outputFile);
                            }
                            if (!forceDeleteOutputPath && existedWithContent) {
                                throw new IOException("Output directory already exists: " + outputFile.getName());
                            }
                            boolean canOwnOutputDir = !existedWithContent || forceDeleteOutputPath;
                            // Decompile into the app cache only when a native
                            // backend can move the result back fast. Without
                            // one, the extra copy would make the work slower.
                            stageOutput = PrivilegeManager.Files.fileOpsOn(host.context);
                            workOutput = outputFile;
                            if (stageOutput) {
                                stageDir = ApkDecompileStaging.create(host.context);
                                stagedOutput = new File(stageDir, outputFile.getName());
                                workOutput = stagedOutput;
                            }
                            decompileOptions.outputFile = workOutput;
                            decompileOptions.frameworkVersion = fwVer;
                            decompileOptions.loadDex = loadDexValue;
                            // "aapt2" is not a REAndroid decode type: run raw
                            // (no resource decoding); the AAPT2 stage below
                            // fills res/ in the same output folder.
                            decompileOptions.type = decodeTypesValue == 0 ? "xml"
                                    : decodeTypesValue == 1 ? "json"
                                    : decodeTypesValue == 2 ? "raw"
                                    : decodeTypesValue == 4 ? "raw" : "sig";
                            if (decodeTypesValue == 3) {
                                decompileOptions.signaturesDirectory = workOutput;
                            }
                            decompileOptions.dexLib = dexLibValue == 0 ? "internal" : "jf";
                            decompileOptions.dex = keepDex;
                            decompileOptions.dexMarkers = dexMarkersValue;
                            decompileOptions.force = forceDeleteOutputPath;
                            decompileOptions.keepResPath = keepResPathValue;
                            decompileOptions.noDexDebug = noDexDebugValue;
                            decompileOptions.splitJson = splitJsonValue;
                            decompileOptions.validateResDir = vrdValue;
                            pm.control().checkpoint();
                            FrameworkExtractor.ensureFrameworkExtracted(host.context, fwVer);
                            pm.control().checkpoint();
                            reandroidOutputFile = outputFile;
                            ownsOutputDir = canOwnOutputDir;
                            Decompiler decompiler = decompileOptions.newCommandExecutor(logger);
                            decompiler.setEnableLog(true);
                            decompiler.runCommand();
                        }
                        if (doAapt2) {
                            pm.control().checkpoint();
                            pm.setText(host.context.getString(R.string.decompile_aapt2_resources));
                            Aapt2ResourceDecompiler.Result aapt2Result = Aapt2ResourceDecompiler.decompileInto(
                                    host.context, file, workOutput, logger, pm.control());
                            aapt2OutputDir = aapt2Result.dir;
                            aapt2XmlFiles = aapt2Result.xmlFiles;
                        }
                        if (stageOutput) {
                            pm.control().checkpoint();
                            FileUtils.Measure moveMeasure = FileUtils.measure(stagedOutput, 200000);
                            ApkDecompileStaging.publish(host.context, stagedOutput, reandroidOutputFile,
                                    pm.control(),
                                    (files, bytes) -> pm.setItemsAtLeast(files, moveMeasure.files));
                        }
                        pm.setProgress(100, 100);
                        String done = "";
                        if (reandroidOutputFile != null) {
                            done = host.context.getString(R.string.decompiled_to, reandroidOutputFile.getName());
                        }
                        if (aapt2OutputDir != null) {
                            String aapt2Done = host.context.getString(R.string.aapt2_decompile_done,
                                    (reandroidOutputFile != null
                                            ? reandroidOutputFile.getName() + "/res"
                                            : aapt2OutputDir.getName()), aapt2XmlFiles);
                            done = done.isEmpty() ? aapt2Done : done + "\n" + aapt2Done;
                        }
                        final String finalDone = done;
                        AppExecutors.runOnUiIfAlive(host.context, () -> {
                            host.feedback(finalDone);
                            host.context.reloadCurrentFolder();
                        });
                    } catch (OutOfMemoryError oom) {
                        if (ownsOutputDir && reandroidOutputFile != null) {
                            ApkInfoChromeOps.discardOutput(host, reandroidOutputFile);
                        }
                        System.gc();
                        AppExecutors.runOnUiIfAlive(host.context, () -> {
                            host.feedback(host.context.getString(R.string.out_of_memory_operation));
                            new ErrorUtil(host.context).showError(new OutOfMemoryError(
                                    host.context.getString(R.string.out_of_memory_operation)
                                            + "\n\n" + host.context.getString(R.string.decompile_oom_tip)));
                        });
                    } catch (Exception e) {
                        if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                            if (ownsOutputDir && reandroidOutputFile != null) {
                                ApkInfoChromeOps.discardOutput(host, reandroidOutputFile);
                            }
                            AppExecutors.runOnUiIfAlive(host.context,
                                    () -> host.feedback(host.context.getString(R.string.cancelled)));
                            return;
                        }
                        AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(e));
                    } finally {
                        ApkDecompileStaging.cleanup(stageDir);
                        logger.close();
                        pm.onFinished();
                        pm.dismiss();
                    }
                });
                pm.bindFuture(future);
            };
            Runnable continueStart = () -> {
                // Frameworks ship as a one-time download, so prompt here (UI
                // thread, before any decompile IO) when the selected one is
                // not cached. The worker still calls ensureFrameworkExtracted
                // unchanged: "Continue without" therefore lands on the
                // existing error path when nothing is cached, exactly as a
                // failed extraction did before.
                int selectedFwVer = settings.getInt("fwVer", FrameworkVersions.DEFAULT_FRAMEWORK_API);
                if (FrameworkExtractor.isFrameworkAvailable(host.context, selectedFwVer)) {
                    startDecompile.run();
                } else {
                    ApkInfoChromeOps.applyChrome(DialogUtil.showHorizontal(BaseDialog.builder(host.context)
                            .setTitle(R.string.framework_download_title)
                            .setMessage(R.string.framework_download_message)
                            .setPositiveButton(R.string.download,
                                    (downloadDialog, w) -> ApkInfoFrameworkOps.downloadFrameworksThen(host, startDecompile))
                            .setNeutralButton(R.string.framework_continue_without,
                                    (continueDialog, w) -> startDecompile.run())
                            .setNegativeButton(android.R.string.cancel, null)));
                }
            };
            if (doAapt2) {
                Aapt2DecompileDialog.ensureBinaryThen(host.context, continueStart);
            } else {
                continueStart.run();
            }
        });
    }
}
