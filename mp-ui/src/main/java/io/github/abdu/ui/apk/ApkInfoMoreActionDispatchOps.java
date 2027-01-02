package io.github.abdu.ui.apk;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.TextUtils;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResult;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import com.reandroid.apk.APKLogger;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkTools;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.io.ProgressMath;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.feature.apk.ApkMoreMenuOrder;
import io.github.abdu.feature.apk.XposedPatcherLauncher;
import io.github.abdu.plugins.ipc.ExternalActions;
import io.github.abdu.plugins.ipc.PluginThemeRequests;
import io.github.abdu.plugins.ipc.PluginTrust;
import io.github.abdu.re.api.ApkSigningApi.SigningKey;
import io.github.abdu.re.api.ReGatewayHolder;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.editor.core.FilePickerDialog;
import io.github.abdu.ui.apk.flutter.FlutterToolsDialog;
import io.github.abdu.ui.hardening.HardeningDialog;
import io.github.abdu.ui.player.media.MiniPlayerDialog;
import io.github.abdu.ui.signing.SignatureKeyDialog;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.plugins.ext.ApkJob;
import io.github.abdurazaaqmohammed.plugins.ext.ApkMoreAction;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;

// ApkInfoDialogs APK "more" action dispatch. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoMoreActionDispatchOps {

    private ApkInfoMoreActionDispatchOps() {
    }

    public static void dispatchApkMoreAction(ApkInfoDialogs host, String actionId, File file, String fileName, String filePath, boolean pane1) {
        if (ApkMoreMenuOrder.QUICK_EDIT.equals(actionId)) {
            host.manifestEditor.showEditManifestDialog(file);
        } else if (ApkMoreMenuOrder.SIGN.equals(actionId)) {
            SignatureKeyDialog.show(host.context, file, false);
        } else if (ApkMoreMenuOrder.OPT.equals(actionId)) {
            ApkOptimizeDialog.show(host.context, host.dialogUtil, host.uiHelper, Collections.singletonList(file));
        } else if (ApkMoreMenuOrder.AAPT2_OPT.equals(actionId)) {
            Aapt2OptimizeDialog.show(host.context, host.uiHelper, file);
        } else if (ApkMoreMenuOrder.DECOMPILE.equals(actionId)) {
            ApkInfoDecompileFlowOps.showDecompileOptionsDialog(host, file, fileName);
        } else if (ApkMoreMenuOrder.JADX_JAVA.equals(actionId)) {
            ApkInfoDecompileFlowOps.handleApkToJava(host, file, fileName);
        } else if (ApkMoreMenuOrder.REFACTOR.equals(actionId)) {
            UiStorePort.Store settings = UiPortsPrefs.uiStore().open(host.context.getPackageName() + "_preferences");
            boolean forceDeleteOutputPath = settings.getBoolean("flagForce", false);
            boolean cleanMeta = settings.getBoolean("cleanMeta", true);
            boolean fixTypes = settings.getBoolean("fixTypes", true);
            String extension = FilenameUtils.getExtension(fileName);
            File outputFile = new File(file.getParentFile(), extension.isEmpty()
                    ? fileName + "_refactored"
                    : fileName.replaceFirst("(?i)\\." + java.util.regex.Pattern.quote(extension) + "$", "_refactored." + extension));

            final String[] publicXmlPath = {null};
            final String[] mappingPath = {null};
            MaterialAlertDialogBuilder builder = host.dialogUtil.getDialogBuilder();
            Context dialogContext = builder.getContext();
            LinearLayout layout = new LinearLayout(dialogContext);
            layout.setOrientation(LinearLayout.VERTICAL);
            layout.setPadding(UiButtons.dp(dialogContext, 16), UiButtons.dp(dialogContext, 8),
                    UiButtons.dp(dialogContext, 16), UiButtons.dp(dialogContext, 8));

            RadioGroup modeGroup = new RadioGroup(dialogContext);
            modeGroup.setOrientation(RadioGroup.VERTICAL);
            MaterialRadioButton repairMode = new MaterialRadioButton(dialogContext);
            repairMode.setText(R.string.refactor_mode_repair);
            repairMode.setChecked(true);
            MaterialRadioButton obfuscateMode = new MaterialRadioButton(dialogContext);
            MaterialRadioButton restoreMode = new MaterialRadioButton(dialogContext);
            obfuscateMode.setText(R.string.refactor_mode_obfuscate);
            restoreMode.setText(R.string.refactor_mode_restore);
            for (MaterialRadioButton radio : new MaterialRadioButton[]{
                    repairMode, obfuscateMode, restoreMode}) {
                radio.setMinimumHeight(UiButtons.dp(dialogContext, 48));
                AppFont.applyTo(radio);
            }
            modeGroup.addView(repairMode);
            modeGroup.addView(obfuscateMode);
            modeGroup.addView(restoreMode);

            String publiXmlText = host.context.rss.getString(R.string.public_xml);
            MaterialButton publicXmlInputView = UiButtons.create(dialogContext, publiXmlText, UiButtons.Variant.OUTLINED);
            publicXmlInputView.setOnClickListener(v5 -> {
                FilePickerDialog.Properties properties = new FilePickerDialog.Properties();
                properties.selection_mode = FilePickerDialog.SINGLE_MODE;
                properties.selection_type = FilePickerDialog.FILE_SELECT;
                properties.root = new File(Environment.getExternalStorageDirectory().getPath());
                properties.offset = new File(Environment.getExternalStorageDirectory().getPath());
                properties.preferenceKey = "public_xml";
                properties.extensions = new String[]{"xml"};
                FilePickerDialog fpd = new FilePickerDialog(host.context, properties);
                fpd.setTitle(publiXmlText);
                fpd.setDialogSelectionListener(files -> {
                    if (files != null && files.length > 0 && !TextUtils.isEmpty(files[0])) {
                        publicXmlPath[0] = files[0];
                        publicXmlInputView.setText(new File(files[0]).getName());
                    }
                });
                fpd.show();
            });

            TextInputLayout prefixLayout = MpFields.outlinedText(dialogContext,
                    dialogContext.getString(R.string.resguard_prefix_hint), null, false);
            TextInputEditText prefixInput =
                    (TextInputEditText) prefixLayout.getEditText();
            prefixInput.setText(settings.getString("resguardPrefix", "r"));

            String mappingPickText = host.context.getString(R.string.resguard_mapping_pick);
            MaterialButton mappingInputView = UiButtons.create(dialogContext, mappingPickText, UiButtons.Variant.OUTLINED);
            mappingInputView.setOnClickListener(v5 -> {
                FilePickerDialog.Properties properties = new FilePickerDialog.Properties();
                properties.selection_mode = FilePickerDialog.SINGLE_MODE;
                properties.selection_type = FilePickerDialog.FILE_SELECT;
                properties.root = new File(Environment.getExternalStorageDirectory().getPath());
                properties.offset = new File(Environment.getExternalStorageDirectory().getPath());
                properties.preferenceKey = "resguard_mapping";
                properties.extensions = new String[]{"txt"};
                FilePickerDialog fpd = new FilePickerDialog(host.context, properties);
                fpd.setTitle(mappingPickText);
                fpd.setDialogSelectionListener(files -> {
                    if (files != null && files.length > 0 && !TextUtils.isEmpty(files[0])) {
                        mappingPath[0] = files[0];
                        mappingInputView.setText(new File(files[0]).getName());
                    }
                });
                fpd.show();
            });

            MaterialSwitch cleanMetaSwitch = MpFields.switchControl(dialogContext,
                    host.context.rss.getString(R.string.clean_meta), cleanMeta,
                    isChecked2 -> settings.edit().putBoolean("cleanMeta", isChecked2).apply());
            MaterialSwitch fixTypesSwitch = MpFields.switchControl(dialogContext,
                    host.context.getString(R.string.fix_types), fixTypes,
                    isChecked2 -> settings.edit().putBoolean("fixTypes", isChecked2).apply());
            MaterialSwitch forceSwitch = MpFields.switchControl(dialogContext,
                    host.context.rss.getString(R.string.force_delete_output_path), forceDeleteOutputPath,
                    isChecked2 -> settings.edit().putBoolean("flagForce", isChecked2).apply());

            Runnable updateModeVisibility = () -> {
                boolean repair = repairMode.isChecked();
                publicXmlInputView.setVisibility(repair ? View.VISIBLE : View.GONE);
                fixTypesSwitch.setVisibility(repair ? View.VISIBLE : View.GONE);
                prefixLayout.setVisibility(obfuscateMode.isChecked() ? View.VISIBLE : View.GONE);
                mappingInputView.setVisibility(restoreMode.isChecked() ? View.VISIBLE : View.GONE);
            };
            modeGroup.setOnCheckedChangeListener((group, checkedId) -> updateModeVisibility.run());
            updateModeVisibility.run();

            layout.addView(modeGroup);
            layout.addView(publicXmlInputView);
            layout.addView(prefixLayout);
            layout.addView(mappingInputView);
            layout.addView(cleanMetaSwitch);
            layout.addView(fixTypesSwitch);
            layout.addView(forceSwitch);

            AlertDialog ad = builder.setView(KeyboardUtil.boundedScroll(dialogContext, layout))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.refactor, null)
                    .create();
            KeyboardUtil.resizeForIme(ad);
            // Keep-open OK (§8.151): dismiss only when validation passes.
            ad.setOnShowListener(d -> ad.getButton(DialogInterface.BUTTON_POSITIVE)
                    .setOnClickListener(v -> {
                        if (ApkInfoRefactorOps.onRefactorOk(host, settings, obfuscateMode, restoreMode, prefixInput,
                                mappingPath, publicXmlPath, file, outputFile, fileName)) {
                            ad.dismiss();
                        }
                    }));
            host.dialogUtil.styleAlertDialog(ad);
        } else if (ApkMoreMenuOrder.PROTECT.equals(actionId)) {
            ApkProtectDialog.show(host.context, host.dialogUtil, host.uiHelper, file);
        } else if (ApkMoreMenuOrder.CLONE.equals(actionId)) {
            MaterialAlertDialogBuilder builder = BaseDialog.builder(host.context);
            android.content.Context dialogContext = builder.getContext();
            View ll = BaseDialog.inflate(dialogContext, R.layout.dialog_clone);
            MiniPlayerDialog.applyBodyChrome(ll);
            TextView pkgNameView = ll.findViewById(R.id.package_name_input);
            String pkgNameFromApk = host.overlay.getPackageNameFromApk(filePath);
            pkgNameView.setText(UiPortsApkTools.apkToolsClone().suggestClonedPackageName(pkgNameFromApk));
            final boolean[] sign = new boolean[1];
            UiStorePort.Store settings = UiPortsPrefs.uiStore().open(host.context.getPackageName() + "_preferences");
            CheckBox autosign = ll.findViewById(R.id.autosign);
            autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
            autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
            ll.findViewById(R.id.sign_settings).setOnClickListener(host.uiHelper.showSignSettingsDialog());
            AlertDialog cloneDialog = builder.setView(KeyboardUtil.boundedScroll(dialogContext, ll))
                    .setNegativeButton(host.context.rss.getString(android.R.string.cancel), null)
                    .setPositiveButton(host.context.rss.getString(R.string.clone), null)
                    .create();
            cloneDialog.setOnShowListener(ignored -> cloneDialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(v -> {
                        String pkgNameInput = pkgNameView.getText().toString().trim();
                        if (!UiPortsApkTools.apkToolsClone().isValidPackageName(pkgNameInput)
                                || pkgNameInput.equals(pkgNameFromApk)) {
                            MpFeedback.show(host.context, host.context.getString(R.string.invalid_pkg_name),
                                    host.context.findViewById(R.id.bottomBar));
                            return;
                        }
                        SigningKey[] wrapper = new SigningKey[1];
                        Runnable doClone = () -> {
                            ProgressManager pm = new ProgressManager(host.context, false)
                                    .setOperation(R.string.clone)
                                    .setFile(file.getName())
                                    .setProgress(0, 100)
                                    .setCancellable(true)
                                    .setHideable(true)
                                    .show();
                            APKLogger logger = pm.getLogger();
                            Future<?> future = AppExecutors.io().submit(() -> {
                                String outPath = filePath.replaceFirst("(?i)\\.apk$", "_clone.apk");
                                if (outPath.equals(filePath)) outPath = filePath + "_clone.apk";
                                File produced = new File(outPath);
                                try {
                                    pm.control().checkpoint();
                                    produced = UiPortsApkTools.apkToolsClone().cloneApk(file, pkgNameInput,
                                            new io.github.abdu.domain.apk.extract.OperationProgress() {
                                                @Override public void onMessage(String message) {
                                                    logger.logMessage(message);
                                                }
                                                @Override public void update(long done, long total) {
                                                    pm.control().checkpoint();
                                                    pm.setProgress(ProgressMath.scaledPercent((int) done, (int) total, 0, sign[0] ? 75 : 100), 100);
                                                }
                                            });
                                    pm.control().checkpoint();
                                    pm.setProgress(sign[0] ? 75 : 100, 100);
                                    final File cloned = produced;
                                    if (sign[0]) {
                                        wrapper[0].signApk(cloned, pm, 75, 100);
                                    }
                                    AppExecutors.runOnUiIfAlive(host.context, () -> {
                                        MpFeedback.show(host.context, host.context.getString(R.string.saved) + " " + cloned.getName(),
                                                host.context.findViewById(R.id.bottomBar));
                                        host.context.refreshAllPanes();
                                    });
                                } catch (OutOfMemoryError oom) {
                                    //noinspection ResultOfMethodCallIgnored
                                    produced.delete();
                                    System.gc();
                                    AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(
                                            new OutOfMemoryError(host.context.getString(R.string.out_of_memory_operation))));
                                } catch (Exception e) {
                                    if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                        //noinspection ResultOfMethodCallIgnored
                                        produced.delete();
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
                        };
                        if (sign[0]) ReGatewayHolder.gateway().apkSigningApi().requireSigningKey(host.context, sw -> {
                            wrapper[0] = sw;
                            doClone.run();
                        }); else doClone.run();
                        cloneDialog.dismiss();
                    }));
            DialogUtil.keepButtonsHorizontal(cloneDialog);
            KeyboardUtil.resizeForIme(cloneDialog);
            cloneDialog.show();
            DialogUtil.applyAppFont(cloneDialog);
        } else if (ApkMoreMenuOrder.ADD_TOAST.equals(actionId)) {
            host.overlay.showAddToastDialog(file, filePath);
        } else if (ApkMoreMenuOrder.REMOVE_TOASTS.equals(actionId)) {
            host.overlay.showRemoveAllToastsDialog(file);
        } else if (ApkMoreMenuOrder.LOG_INJECT.equals(actionId)) {
            host.dialogs.showLogInjection(host.context, file);
        } else if (ApkMoreMenuOrder.SIG_HEALTH.equals(actionId)) {
            host.signatures.showSignatureHealthDialog(file);
        } else if (ApkMoreMenuOrder.MANIFEST_TOGGLES.equals(actionId)) {
            host.manifestEditor.showManifestTogglesDialog(file);
        } else if (ApkMoreMenuOrder.HARDEN.equals(actionId)) {
            HardeningDialog.show(host.context, file, () -> {
                try { host.context.refreshAllPanes(); } catch (Exception ignored) {}
            });
        } else if (ApkMoreMenuOrder.PERMISSIONS.equals(actionId)) {
            host.manifestEditor.showPermissionsDialog(file);
        } else if (ApkMoreMenuOrder.XPOSED_PATCH.equals(actionId)) {
            XposedPatcherLauncher.open(host.context, host.dialogUtil, pane1, file, fileName);
        } else if (ApkMoreMenuOrder.MULTIPLEX.equals(actionId)) {
            ApkInfoChromeOps.showMultiplexDialog(host, file, fileName);
        } else if (ApkMoreMenuOrder.IL2CPP.equals(actionId)) {
            ApkInfoIl2CppOps.showIl2CppDumpDialog(host, file, fileName);
        } else if (ApkMoreMenuOrder.FLUTTER.equals(actionId)) {
            FlutterToolsDialog.showForApk(host.context, file, fileName);
        } else if (ApkMoreMenuOrder.FRIDA.equals(actionId)) {
            host.dialogs.showFridaGadgetForApk(host.context, file, fileName);
        } else if (ApkMoreMenuOrder.PATCH_LIBS.equals(actionId)) {
            ApkInfoDialogsLibPatcher.showLibPatcherDialog(host.context, host.dialogUtil, host.uiHelper, host.dialogs, file, fileName);
        } else if (ApkMoreMenuOrder.JIAGU.equals(actionId)) {
            host.dialogs.showJiaguUnpack(host.context, file);
        } else if (ApkMoreMenuOrder.PRIVACY.equals(actionId)) {
            host.dialogs.showPrivacyAuditForApk(host.context, file, fileName);
        } else if (ApkMoreMenuOrder.ENDPOINTS.equals(actionId)) {
            ApkEndpointDialog.showForApk(host.context, file, fileName);
        } else if (ApkMoreMenuOrder.XML_TRANSLATION.equals(actionId)) {
            Intent intent = io.github.abdu.re.api.EditorNavigationHolder.gateway()
                    .apkXmlTranslationIntent(host.context, file);
            if (intent != null) host.context.startActivity(intent);
        } else {
            // Check plugin APK actions
            for (ApkMoreAction ext : ExtensionRegistry.apkActions()) {
                if (ext != null && actionId.equals(ext.id())) {
                    try {
                        ext.run(new ApkJob(host.context, file, fileName, filePath));
                    } catch (Exception ignored) {
                    }
                    return;
                }
            }
            // Check external APK actions
            List<ExternalActions.Entry> externalApk = ExternalActions.apkEntries(host.context);
            for (ExternalActions.Entry found : externalApk) {
                if (found != null && actionId.equals(found.id)) {
                    try {
                        File stageDir = new File(host.context.getCacheDir(), "apk_plugin_stage");
                        if (!stageDir.exists()) stageDir.mkdirs();
                        File staged = File.createTempFile("apk-", ".apk", stageDir);
                        try (InputStream in = new FileInputStream(file);
                             FileOutputStream out = new FileOutputStream(staged)) {
                            byte[] buf = new byte[65536];
                            int n;
                            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                        }
                        Uri apkUri = FileProvider.getUriForFile(
                                host.context, host.context.getPackageName() + ".provider", staged);
                        // Shared builder picks the entry's own public action
                        // (generic hook or legacy APK action) plus plugin/hook/
                        // contract and theme extras. The staged copy URI rides
                        // in data + ClipData; the read+write intent flags carry
                        // the Activity-lifetime grant, so no persistent
                        // grantUriPermission call is made. The plugin rewrites
                        // the same URI in place and the host copies the result.
                        Intent extIntent = ExternalActions.intent(host.context, found,
                                PluginContracts.ACTION_APK);
                        extIntent.setDataAndType(apkUri, "application/vnd.android.package-archive");
                        extIntent.setClipData(ClipData.newRawUri(
                                "apk_plugin_stage", apkUri));
                        extIntent.putExtra(PluginContracts.EXTRA_APK_NAME,
                                fileName);
                        extIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                        PluginTrust.ensureTrusted(
                                host.context, found.plugin, () -> {
                                    List<String> choiceLabels = new ArrayList<>();
                                    List<String> choiceIds = new ArrayList<>();
                                    String choicesMeta = null;
                                    String autoSignMeta = null;
                                    if (found.plugin.meta != null) {
                                        Bundle meta = found.plugin.meta;
                                        choicesMeta = meta.getString(PluginContracts.META_APK_CHOICES);
                                        autoSignMeta = meta.getString(PluginContracts.META_APK_AUTO_SIGN);
                                    }
                                    if (choicesMeta != null && !choicesMeta.isEmpty()) {
                                        for (String pair : choicesMeta.split(",")) {
                                            String[] parts = pair.split("\\|");
                                            if (parts.length == 2) {
                                                choiceLabels.add(parts[0]);
                                                choiceIds.add(parts[1]);
                                            } else if (parts.length == 1 && !parts[0].isEmpty()) {
                                                choiceLabels.add(parts[0]);
                                                choiceIds.add(parts[0]);
                                            }
                                        }
                                    }
                                    final boolean offerSign = autoSignMeta != null && (autoSignMeta.equals("1") || autoSignMeta.equalsIgnoreCase("true"));
                                    final int[] selectedChoice = {0};
                                    final boolean[] selectedSign = {autoSignMeta != null && (autoSignMeta.equals("1") || autoSignMeta.equalsIgnoreCase("true"))};
                                    final Consumer<ActivityResult> runPlugin = result -> {
                                        File outFile = null;
                                        try {
                                            Intent data = result == null ? null : result.getData();
                                            // The plugin result may carry its own
                                            // installed theme; the parent handler
                                            // gates on trust and asks before use.
                                            if (result != null && result.getResultCode() == Activity.RESULT_OK) {
                                                PluginThemeRequests.handle(host.context, found, data);
                                                String outName = UiPortsApkTools.apkToolsMoreMenu()
                                                        .sanitizePluginOutputName(fileName,
                                                                data == null ? null : data.getStringExtra(
                                                                        PluginContracts.EXTRA_OUTPUT_NAME));
                                                outFile = new File(file.getParentFile(), outName);
                                                int i = 1;
                                                while (outFile.exists()) {
                                                    int d = outName.lastIndexOf('.');
                                                    outFile = new File(file.getParentFile(),
                                                            (d > 0 ? outName.substring(0, d) : outName) + "_" + (++i) + (d > 0 ? outName.substring(d) : ""));
                                                }
                                                try (InputStream in = new FileInputStream(staged);
                                                     FileOutputStream out = new FileOutputStream(outFile)) {
                                                    byte[] buf = new byte[65536];
                                                    int n;
                                                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                                                }
                                                String msg = data == null ? null : data.getStringExtra(
                                                        PluginContracts.EXTRA_MESSAGE);
                                                if (msg == null || msg.isEmpty()) msg = "Done";
                                                msg = UiPortsApkTools.apkToolsMoreMenu().boundedPluginMessage(msg);
                                                if (selectedSign[0]) {
                                                    final String m = msg;
                                                    File finalOutFile = outFile;
                                                    ReGatewayHolder.gateway().apkSigningApi().requireSigningKey(host.context, sw -> {
                                                        ProgressManager pm = new ProgressManager(host.context, false)
                                                                .setOperation(R.string.signing_card)
                                                                .setFile(finalOutFile.getName())
                                                                .setText(host.context.rss.getString(R.string.signing, finalOutFile.getName()))
                                                                .setCancellable(true)
                                                                .setHideable(false)
                                                                .show();
                                                        Future<?> future = AppExecutors.io().submit(() -> {
                                                            try {
                                                                sw.signApk(finalOutFile, pm, 0, 100);
                                                                AppExecutors.runOnUiIfAlive(host.context, () -> host.feedback(m));
                                                            } catch (Exception e) {
                                                                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                                                    AppExecutors.runOnUiIfAlive(host.context,
                                                                            () -> host.feedback(host.context.rss.getString(R.string.cancelled)));
                                                                } else {
                                                                    AppExecutors.runOnUiIfAlive(host.context,
                                                                            () -> new ErrorUtil(host.context).showError(e));
                                                                }
                                                            } finally {
                                                                pm.onFinished();
                                                                pm.dismiss();
                                                                AppExecutors.runOnUiIfAlive(host.context, host.context::refreshAllPanes);
                                                            }
                                                        });
                                                        pm.bindFuture(future);
                                                    }, () -> AppExecutors.runOnUiIfAlive(host.context, host.context::refreshAllPanes));
                                                } else {
                                                    host.feedback(msg);
                                                    host.context.refreshAllPanes();
                                                }
                                            }
                                        } catch (Exception e) {
                                            if (outFile != null) {
                                                try { outFile.delete(); } catch (Exception ignored) {
                                                }
                                            }
                                            new ErrorUtil(host.context).showError(e);
                                        } finally {
                                            try { staged.delete(); } catch (Exception ignored) {
                                            }
                                        }
                                    };
                                    if (choiceLabels.isEmpty() && !offerSign) {
                                        host.context.externalLaunchOps.launchExternalApk(extIntent, runPlugin);
                                    } else {
                                        LinearLayout box = new LinearLayout(host.context);
                                        box.setOrientation(LinearLayout.VERTICAL);
                                        int pad = (int) (16 * host.context.getResources().getDisplayMetrics().density);
                                        box.setPadding(pad, pad, pad, pad);
                                        RadioGroup group = new RadioGroup(host.context);
                                        for (int i = 0; i < choiceLabels.size(); i++) {
                                            RadioButton rb = new RadioButton(host.context);
                                            rb.setText(choiceLabels.get(i));
                                            rb.setId(i);
                                            group.addView(rb);
                                        }
                                        if (!choiceLabels.isEmpty()) {
                                            ((RadioButton) group.getChildAt(0)).setChecked(true);
                                            final int[] sel = selectedChoice;
                                            group.setOnCheckedChangeListener((g, id) -> sel[0] = id);
                                        }
                                        box.addView(group);
                                        CheckBox signing = new CheckBox(host.context);
                                        signing.setText(R.string.auto_sign);
                                        signing.setChecked(selectedSign[0]);
                                        signing.setOnCheckedChangeListener((bv, v) -> selectedSign[0] = v);
                                        box.addView(signing);
                                        MiniPlayerDialog.applyBodyChrome(box);
                                        DialogUtil.showStyled(BaseDialog.builder(host.context)
                                                .setTitle(found.plugin.label != null ? String.valueOf(found.plugin.label) : found.title)
                                                .setView(box)
                                                .setOnCancelListener(d -> { try { staged.delete(); } catch (Exception ignored) {} })
                                                .setNegativeButton(android.R.string.cancel,
                                                        (d, w) -> { try { staged.delete(); } catch (Exception ignored) {} })
                                                .setPositiveButton(android.R.string.ok, (d, w) -> {
                                                    int ch = selectedChoice[0];
                                                    if (ch >= 0 && ch < choiceIds.size()) extIntent.putExtra("method", choiceIds.get(ch));
                                                    extIntent.putExtra("sign", selectedSign[0]);
                                                    host.context.externalLaunchOps.launchExternalApk(extIntent, runPlugin);
                                                }));
                                    }
                                }, () -> { try { staged.delete(); } catch (Exception ignored) {} });
                    } catch (Exception e2) {
                        try {
                            host.feedback(host.context.getString(R.string.apk_cannot_share_with_plugin));
                        } catch (Exception ignored) {
                        }
                    }
                    return;
                }
            }
        }
    }
}
