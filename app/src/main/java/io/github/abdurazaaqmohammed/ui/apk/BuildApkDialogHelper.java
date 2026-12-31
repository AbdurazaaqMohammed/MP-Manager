package io.github.abdurazaaqmohammed.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.settings.SettingsOptionsRules;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ApkBuilder;
import io.github.abdurazaaqmohammed.feature.apk.FolderCompiler;
import io.github.abdurazaaqmohammed.re.api.ApkSigningApi.SigningKey;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import com.reandroid.apk.APKLogger;
import com.reandroid.apkeditor.compile.BuildOptions;
import com.reandroid.apkeditor.compile.Builder;

import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;

/**
 * Build Options dialog and folder-compile workflows for decompiled APKs.
 * Moved verbatim from ui/main/MainActivity.java lines 3643-3905
 * (W3-1 extraction, rows 4, 7, 8, 9); behavior is unchanged.
 */
public final class BuildApkDialogHelper {

    private BuildApkDialogHelper() {
    }

    /**
     * Shows the Build Options dialog for a decompiled APK folder and builds/signs the output APK.
     * Origin: ui/main/MainActivity.java:3643-3846.
     */
    public static void showBuildApkDialog(MainActivity activity, File folder, String buildType,
                                          boolean saveNextToFolder,
                                          View.OnClickListener signSettingsClick,
                                          Runnable onFolderReloaded) {
        BuildOptions bo = new BuildOptions();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        View content = BaseDialog.inflate(dialogContext, R.layout.dialog_build_options_content);
        io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort settings = UiPortsPrefs.appSettingsPrefs();

        // Flag checkboxes and the res-dir field are MpFields controls built in
        // builder context (48dp targets, app font) and slotted into the layout
        // containers. Each slot's gone placeholder only declares the preserved
        // stable ID, so it is dropped and the control takes that same ID.
        ViewGroup cbVrdSlot = content.findViewById(R.id.container_cb_vrd);
        cbVrdSlot.removeAllViews();
        MaterialCheckBox cbVrd = MpFields.checkBox(dialogContext,
                activity.getString(R.string.validate_rss_dir_name), bo.validateResDir, null);
        cbVrd.setId(R.id.cb_vrd);
        cbVrdSlot.addView(cbVrd, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ViewGroup cbNoCacheSlot = content.findViewById(R.id.container_cb_no_cache);
        cbNoCacheSlot.removeAllViews();
        MaterialCheckBox cbNoCache = MpFields.checkBox(dialogContext,
                activity.getString(R.string.ignore_built_cached_dex), bo.noCache, null);
        cbNoCache.setId(R.id.cb_no_cache);
        cbNoCacheSlot.addView(cbNoCache, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ViewGroup cbDexProfileSlot = content.findViewById(R.id.container_cb_dex_profile);
        cbDexProfileSlot.removeAllViews();
        MaterialCheckBox cbDexProfile = MpFields.checkBox(dialogContext,
                activity.getString(R.string.encode_dex_profile_json), bo.dexProfile, null);
        cbDexProfile.setId(R.id.cb_dex_profile);
        cbDexProfileSlot.addView(cbDexProfile, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ViewGroup resDirSlot = content.findViewById(R.id.container_res_dir);
        resDirSlot.removeAllViews();
        TextInputLayout resDirField = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.rss_root_dir), null, false);
        TextInputEditText etResDir = (TextInputEditText) resDirField.getEditText();
        etResDir.setId(R.id.et_res_dir);
        if (bo.resDirName != null) etResDir.setText(bo.resDirName);
        resDirSlot.addView(resDirField, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String[] extractValues = {"manifest", "none", "false", "true"};
        String[] extractLabels = {activity.getString(R.string.build_extract_default), activity.getString(R.string.build_extract_none),
                activity.getString(R.string.build_false), activity.getString(R.string.build_true)};
        String[] extractHolder = {bo.extractNativeLibs != null ? bo.extractNativeLibs : "manifest"};
        slotDropdown(content, R.id.container_extract_native_libs, R.id.extract_native_libs,
                activity.getString(R.string.set_extract_native_libs), extractLabels,
                SettingsOptionsRules.defaultInstance.indexOfValue(extractValues, extractHolder[0], 0),
                index -> extractHolder[0] = extractValues[index]);

        String[] dexLibValues = {BuildOptions.DEX_LIB_INTERNAL, BuildOptions.DEX_LIB_JF};
        String[] dexLibLabels = {activity.getString(R.string.build_dex_lib_internal), activity.getString(R.string.build_dex_lib_developer)};
        String[] dexLibHolder = {bo.dexLib != null ? bo.dexLib : BuildOptions.DEX_LIB_INTERNAL};
        TextInputLayout dexLibField = slotDropdown(content, R.id.container_dex_lib, R.id.dex_lib,
                activity.getString(R.string.dex_library_to_use), dexLibLabels,
                SettingsOptionsRules.defaultInstance.indexOfValue(dexLibValues, dexLibHolder[0], 0),
                index -> dexLibHolder[0] = dexLibValues[index]);

        String[] resEngineValues = {"reandroid", "aapt2"};
        String[] resEngineLabels = {activity.getString(R.string.build_res_engine_reandroid),
                activity.getString(R.string.build_res_engine_aapt2)};
        String[] resEngineHolder = {settings.getString("build_res_engine", "reandroid")};
        if (!"aapt2".equals(resEngineHolder[0])) resEngineHolder[0] = "reandroid";
        TextInputLayout resEngineField = slotDropdown(content, R.id.container_res_engine, R.id.res_engine,
                activity.getString(R.string.build_res_engine), resEngineLabels,
                SettingsOptionsRules.defaultInstance.indexOfValue(resEngineValues, resEngineHolder[0], 0),
                index -> {
                    resEngineHolder[0] = resEngineValues[index];
                    settings.putString("build_res_engine", resEngineHolder[0]);
                    dexLibField.setEnabled(!"aapt2".equals(resEngineHolder[0]));
                });
        dexLibField.setEnabled(!"aapt2".equals(resEngineHolder[0]));
        final boolean[] sign = new boolean[1];
        boolean autosignChecked = settings.getBoolean("autosign", true);
        ViewGroup autosignSlot = content.findViewById(R.id.container_autosign);
        autosignSlot.removeAllViews();
        MaterialCheckBox autosign = MpFields.checkBox(dialogContext,
                activity.getString(R.string.auto_sign), autosignChecked, null);
        autosign.setId(R.id.autosign);
        autosignSlot.addView(autosign, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        autosign.setChecked(sign[0] = autosignChecked);
        autosign.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.putBoolean("autosign", sign[0] = isChecked));
        content.findViewById(R.id.sign_settings).setOnClickListener(signSettingsClick);
        NestedScrollView scroll = KeyboardUtil.boundedScroll(dialogContext, content);

        // Material's default portrait background insets (80dp top/bottom) eat
        // most of a short window before the title/actions get any room. Use
        // the 24dp insets Material itself uses for land/small configurations.
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);

        AlertDialog buildOptionsDialog = DialogUtil.showStyled(builder
                .setTitle(activity.getString(R.string.build_options))
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    SigningKey[] wrapper = new SigningKey[1];
                    boolean useAapt2 = "aapt2".equals(resEngineHolder[0]);
                    Runnable doBuild = () -> {
                        ProgressManager pm = new ProgressManager(activity, false)
                                .setOperation(R.string.build_options)
                                .setFile(folder.getName() + ".apk")
                                .setProgress(0, 100)
                                .setCancellable(true)
                                .setHideable(true)
                                .show();
                        bo.type = buildType;
                        bo.extractNativeLibs = extractHolder[0];
                        bo.dexLib = dexLibHolder[0];
                        bo.validateResDir = cbVrd.isChecked();
                        bo.noCache = cbNoCache.isChecked();
                        bo.dexProfile = cbDexProfile.isChecked();
                        CharSequence resDirName = etResDir.getText();
                        String resDir = TextUtils.isEmpty(resDirName) ? "" : resDirName.toString().trim();
                        bo.resDirName = resDir.isEmpty() ? null : resDir;
                        File outputDir = (saveNextToFolder && folder.getParentFile() != null)
                                ? folder.getParentFile()
                                : folder;
                        bo.inputFile = folder;
                        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
                            APKLogger logger = pm.getLogger(0, sign[0] ? 80 : 100);
                            File builtApk = null;
                            try {
                                File outputApk = new File(outputDir, folder.getName() + ".apk");
                                if (outputApk.exists()) {
                                    String base = folder.getName() + "_built";
                                    outputApk = new File(outputDir, base + ".apk");
                                    int idx = 2;
                                    while (outputApk.exists()) {
                                        outputApk = new File(outputDir, base + "_" + idx++ + ".apk");
                                    }
                                }
                                bo.outputFile = outputApk;
                                builtApk = outputApk;
                                pm.control().checkpoint();
                                if (useAapt2) {
                                    Aapt2ApkBuilder.build(activity, bo, logger, pm.control());
                                } else {
                                    new Builder(bo, logger).runCommand();
                                }
                                logger.close();
                                pm.control().checkpoint();
                                if (sign[0]) {
                                    wrapper[0].setControl(pm.control());
                                    wrapper[0].signApk(bo.outputFile, pm, 80, 100);
                                }
                                final String builtName = bo.outputFile.getName();
                                AppExecutors.runOnUiIfAlive(activity, () -> {
                                    MpFeedback.show(activity,
                                            activity.getString(R.string.saved) + ": " + builtName, null);
                                    onFolderReloaded.run();
                                });
                            } catch (OutOfMemoryError oom) {
                                if (builtApk != null) //noinspection ResultOfMethodCallIgnored
                                    builtApk.delete();
                                System.gc();
                                AppExecutors.runOnUiIfAlive(activity, () ->
                                        new ErrorUtil(activity).showError(
                                                new OutOfMemoryError(activity.getString(R.string.out_of_memory_operation))));
                            } catch (Exception e) {
                                try {
                                    logger.close();
                                } catch (Exception ignored) {
                                }
                                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                    if (builtApk != null) //noinspection ResultOfMethodCallIgnored
                                        builtApk.delete();
                                    AppExecutors.runOnUiIfAlive(activity, () ->
                                            MpFeedback.show(activity, activity.getString(R.string.cancelled), null));
                                    return;
                                }
                                AppExecutors.runOnUiIfAlive(activity, () ->
                                        new ErrorUtil(activity).showError(e));
                            } finally {
                                try {
                                    logger.close();
                                } catch (Exception ignored) {
                                }
                                pm.onFinished();
                                pm.dismiss();
                            }
                        });
                        pm.bindFuture(future);
                    };
                    Runnable afterGates = () -> {
                        if (sign[0]) ReGatewayHolder.gateway().apkSigningApi().requireSigningKey(activity, sw -> {
                            wrapper[0] = sw;
                            doBuild.run();
                        }); else doBuild.run();
                    };
                    if (useAapt2) Aapt2DecompileDialog.ensureBinaryThen(activity, afterGates);
                    else afterGates.run();
                })
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> dialog.dismiss()));
        KeyboardUtil.resizeForIme(buildOptionsDialog);
    }

    /**
     * Compiles a resource or smali folder and reports the result.
     * Origin: ui/main/MainActivity.java:3858-3892.
     */
    public static void runFolderCompile(AppCompatActivity activity, File folder, boolean resources,
                                        Runnable onFolderReloaded) {
        ProgressManager pm = new ProgressManager(activity, true).setControllable(true).show();
        pm.setText(activity.getString(resources ? R.string.compile_resources : R.string.compile_smali));
        AppExecutors.io().execute(() -> {
            APKLogger logger = pm.getLogger();
            try {
                File out = resources
                        ? FolderCompiler.compileResources(activity, folder, logger, pm.control())
                        : FolderCompiler.compileSmali(folder, logger);
                logger.close();
                pm.onFinished();
                pm.dismiss();
                final String savedName = out.getName();
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    MpFeedback.show(activity, activity.getString(R.string.saved) + ": " + savedName, null);
                    onFolderReloaded.run();
                });
            } catch (TransferCancelledException e) {
                try {
                    logger.close();
                } catch (Exception ignored) {
                }
                pm.onFinished();
                pm.dismiss();
                AppExecutors.runOnUiIfAlive(activity, () ->
                        MpFeedback.show(activity, activity.getString(R.string.cancelled), null));
            } catch (Exception e) {
                try {
                    logger.close();
                } catch (Exception ignored) {
                }
                pm.onFinished();
                pm.dismiss();
                AppExecutors.runOnUiIfAlive(activity, () ->
                        new ErrorUtil(activity).showError(e));
            }
        });
    }

    /**
     * Slots an MpFields dropdown into a build-dialog container (placeholder pattern).
     * Origin: ui/main/MainActivity.java:3894-3905.
     */
    private static TextInputLayout slotDropdown(View content, int containerId, int fieldId, String label,
                                                String[] labels, int selectedIndex,
                                                MpFields.ValueListener<Integer> onSelected) {
        ViewGroup slot = content.findViewById(containerId);
        slot.removeAllViews();
        TextInputLayout field = MpFields.exposedSelect(slot.getContext(), label, labels, selectedIndex, onSelected);
        field.setId(fieldId);
        slot.addView(field, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return field;
    }
}