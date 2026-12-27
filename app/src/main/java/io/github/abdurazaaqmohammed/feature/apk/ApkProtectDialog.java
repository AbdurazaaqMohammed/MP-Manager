package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.DialogInterface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDptProtectOptions;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptEditorProtectOptions;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProtectPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSettings;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSigner;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/**
 * Tabbed APK protection dialog. One tab runs the APKEditor protector and the
 * other tab runs the ported dpt-shell protector.
 */
public final class ApkProtectDialog {

    private ApkProtectDialog() {
    }

    public static void show(MainActivity context, DialogUtil dialogUtil, UIHelper uiHelper, File file) {
        ApkOptSettings settings = ServiceLocator.get().apkOptSettings();
        ApkOptProtectPort protectPort = ServiceLocator.get().apkOptProtect();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        View root = LayoutInflater.from(dialogContext).inflate(R.layout.dialog_protect, null, false);
        TabLayout tabs = root.findViewById(R.id.protectTabs);
        LinearLayout content = root.findViewById(R.id.protectTabContent);

        LinearLayout editorPanel = new LinearLayout(dialogContext);
        editorPanel.setOrientation(LinearLayout.VERTICAL);

        MaterialSwitch skipManifestSwitch = MpFields.switchControl(dialogContext,
                context.rss.getString(R.string.skip_manifest_protection),
                settings.isProtectSkipManifest(),
                checked -> settings.setProtectSkipManifest(checked));
        MaterialSwitch confuseZipSwitch = MpFields.switchControl(dialogContext,
                context.rss.getString(R.string.confuse_zip_structure),
                settings.isProtectConfuseZip(),
                checked -> settings.setProtectConfuseZip(checked));

        TextInputLayout dexLevelLayout = MpFields.outlinedText(dialogContext,
                context.rss.getString(R.string.dex_protection_level), null, false);
        TextInputEditText dexLevelInput = (TextInputEditText) dexLevelLayout.getEditText();
        if (dexLevelInput != null) {
            dexLevelInput.setInputType(InputType.TYPE_CLASS_NUMBER);
            dexLevelInput.setText(String.valueOf(settings.getProtectDexLevel()));
            dexLevelInput.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    try {
                        settings.setProtectDexLevel(Integer.parseInt(s.toString()));
                    } catch (Exception ignored) {
                    }
                }
            });
        }
        MaterialSwitch forceEditorSwitch = MpFields.switchControl(dialogContext,
                context.rss.getString(R.string.force_delete_output_path),
                settings.isForceOutput(),
                checked -> settings.setForceOutput(checked));

        editorPanel.addView(skipManifestSwitch);
        editorPanel.addView(confuseZipSwitch);
        editorPanel.addView(dexLevelLayout);
        editorPanel.addView(forceEditorSwitch);

        LinearLayout dptPanel = new LinearLayout(dialogContext);
        dptPanel.setOrientation(LinearLayout.VERTICAL);
        dptPanel.setVisibility(View.GONE);

        MaterialSwitch signSwitch = MpFields.switchControl(dialogContext,
                dialogContext.getString(R.string.dpt_sign_output),
                settings.isDptSign(),
                checked -> settings.setDptSign(checked));
        MaterialSwitch keepClassesSwitch = MpFields.switchControl(dialogContext,
                dialogContext.getString(R.string.dpt_keep_classes),
                settings.isDptKeepClasses(),
                checked -> settings.setDptKeepClasses(checked));
        MaterialSwitch smallerSwitch = MpFields.switchControl(dialogContext,
                dialogContext.getString(R.string.dpt_smaller),
                settings.isDptSmaller(),
                checked -> settings.setDptSmaller(checked));
        MaterialSwitch debuggableSwitch = MpFields.switchControl(dialogContext,
                dialogContext.getString(R.string.dpt_debuggable),
                settings.isDptDebuggable(),
                checked -> settings.setDptDebuggable(checked));
        MaterialSwitch forceDptSwitch = MpFields.switchControl(dialogContext,
                dialogContext.getString(R.string.force_delete_output_path),
                settings.isForceOutput(),
                checked -> settings.setForceOutput(checked));

        dptPanel.addView(signSwitch);
        dptPanel.addView(keepClassesSwitch);
        dptPanel.addView(smallerSwitch);
        dptPanel.addView(debuggableSwitch);
        dptPanel.addView(forceDptSwitch);

        content.addView(editorPanel);
        content.addView(dptPanel);

        tabs.addTab(tabs.newTab().setText(R.string.protect_tab_apkeditor));
        tabs.addTab(tabs.newTab().setText(R.string.protect_tab_dpt));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                boolean dpt = tab.getPosition() == 1;
                editorPanel.setVisibility(dpt ? View.GONE : View.VISIBLE);
                dptPanel.setVisibility(dpt ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        AlertDialog dialog = builder
                .setTitle(R.string.protect)
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.protect, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    if (tabs.getSelectedTabPosition() == 1) {
                        if (!validateDptOutput(context, protectPort, settings, file)) return;
                        dialog.dismiss();
                        ensureDptPackInstalled(context, protectPort,
                                () -> startDptProtect(context, protectPort, settings, file));
                    } else {
                        dialog.dismiss();
                        startEditorProtect(context, protectPort, settings, file);
                    }
                }));
        KeyboardUtil.resizeForIme(dialog);
        dialogUtil.styleAlertDialog(dialog);
        dialog.show();
        applyChrome(dialog);
    }

    private static boolean validateDptOutput(MainActivity context, ApkOptProtectPort protectPort,
                                             ApkOptSettings settings, File file) {
        File output = protectPort.dptOutputFile(file);
        if (output.exists() && !settings.isForceOutput()) {
            MpFeedback.show(context, context.getString(R.string.dpt_output_exists, output.getName()),
                    context.findViewById(R.id.bottomBar));
            return false;
        }
        return true;
    }

    private static void ensureDptPackInstalled(MainActivity context,
                                               ApkOptProtectPort protectPort, Runnable onReady) {
        if (protectPort.isDptPackInstalled()) {
            onReady.run();
            return;
        }
        AlertDialog dialog = BaseDialog.builder(context)
                .setTitle(R.string.dpt_pack_title)
                .setMessage(R.string.dpt_pack_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.dpt_pack_download,
                        (d, which) -> downloadDptPack(context, protectPort, onReady))
                .create();
        DialogUtil.applyAppFont(dialog);
        dialog.show();
    }

    private static void downloadDptPack(MainActivity context,
                                        ApkOptProtectPort protectPort, Runnable onReady) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.dpt_pack_downloading)
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(true)
                .show();
        ApkOptTaskControl control = () -> pm.isCancelling();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                protectPort.downloadAndInstallDptPack((done, total) -> pm.setProgress(
                        (int) Math.min(100, done * 100 / Math.max(1, total)), 100), control);
                pm.control().checkpoint();
                AppExecutors.runOnUiIfAlive(context, () -> {
                    pm.onFinished();
                    pm.dismiss();
                    onReady.run();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        pm.onFinished();
                        pm.dismiss();
                        MpFeedback.show(context, context.getString(R.string.cancelled), null);
                    });
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () -> {
                    pm.onFinished();
                    pm.dismiss();
                    new ErrorUtil(context).showError(e);
                });
            }
        });
        pm.bindFuture(future);
    }

    private static void startEditorProtect(MainActivity context, ApkOptProtectPort protectPort,
                                           ApkOptSettings settings, File file) {
        ApkOptEditorProtectOptions options = new ApkOptEditorProtectOptions(
                settings.isProtectSkipManifest(), settings.isProtectConfuseZip(),
                settings.getProtectDexLevel(), settings.isForceOutput());
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.loading)
                .setFile(file.getName())
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(true)
                .show();
        APKLogger logger = pm.getLogger();
        ApkOptTaskControl control = () -> pm.isCancelling();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                protectPort.protectWithEditor(file, options, logger::logMessage,
                        (done, total) -> logger.onProgress((int) done, (int) total), control);
                AppExecutors.runOnUiIfAlive(context, () -> {
                    MpFeedback.show(context, context.rss.getString(R.string.protectd),
                            context.findViewById(R.id.bottomBar));
                    context.refreshAllPanes();
                });
            } catch (OutOfMemoryError oom) {
                System.gc();
                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(
                        new OutOfMemoryError(context.getString(R.string.out_of_memory_operation))));
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () -> MpFeedback.show(context,
                            context.getString(R.string.cancelled), context.findViewById(R.id.bottomBar)));
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(e));
            } finally {
                logger.close();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void startDptProtect(MainActivity context, ApkOptProtectPort protectPort,
                                        ApkOptSettings settings, File file) {
        ApkOptDptProtectOptions options = new ApkOptDptProtectOptions(
                settings.isDptSign(), settings.isDptKeepClasses(), settings.isDptSmaller(),
                settings.isDptDebuggable(), settings.isForceOutput());
        File output = protectPort.dptOutputFile(file);

        if (options.isSign()) {
            ReGatewayHolder.gateway().requireSigningAuth(context, session ->
                    runDptProtect(context, protectPort, file, output, options, session));
        } else {
            runDptProtect(context, protectPort, file, output, options, null);
        }
    }

    private static void runDptProtect(MainActivity context, ApkOptProtectPort protectPort,
                                      File file, File output, ApkOptDptProtectOptions options,
                                      ReGateway.SigningSession session) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.dpt_protecting)
                .setFile(file.getName())
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(true)
                .show();
        ApkOptSigner signer = null;
        if (options.isSign() && session != null) {
            signer = new ApkOptSigner() {
                @Override
                public void sign(File input, File target) throws Exception {
                    signPreAligned(input, target);
                }

                @Override
                public void signPreAligned(File input, File target) throws Exception {
                    session.signApkPreAligned(input, target, pm, 96, 100);
                }
            };
        }
        final ApkOptSigner dptSigner = signer;
        ApkOptTaskControl control = () -> pm.isCancelling();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                File protectedFile = protectPort.protectWithDpt(file, output, options, dptSigner,
                        (done, total) -> pm.setProgress((int) done, (int) total),
                        message -> {
                            if (message != null && !message.isEmpty()) pm.setText(message);
                        }, control);
                if (pm.isCancelling()) {
                    if (protectedFile != null) //noinspection ResultOfMethodCallIgnored
                        protectedFile.delete();
                    AppExecutors.runOnUiIfAlive(context, () -> MpFeedback.show(context,
                            context.getString(R.string.cancelled), context.findViewById(R.id.bottomBar)));
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () -> {
                    MpFeedback.show(context, context.rss.getString(R.string.protectd)
                                    + " " + protectedFile.getName(),
                            context.findViewById(R.id.bottomBar));
                    context.refreshAllPanes();
                });
            } catch (OutOfMemoryError oom) {
                System.gc();
                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(
                        new OutOfMemoryError(context.getString(R.string.out_of_memory_operation))));
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () -> MpFeedback.show(context,
                            context.getString(R.string.cancelled), context.findViewById(R.id.bottomBar)));
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(e));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }
}
