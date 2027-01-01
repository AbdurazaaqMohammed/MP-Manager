package io.github.abdurazaaqmohammed.ui.apk.frida;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.re.api.ApkSigningApi;
import io.github.abdurazaaqmohammed.re.api.FridaConfig;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;


import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

import androidx.preference.PreferenceManager;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * "Frida Gadget" APK patching dialog (frida-hook-engine Path B): pick the
 * injection point and ABIs, configure the 21 hook modules, and rebuild the
 * APK with the embedded engine (downloaded on first use) plus a generated
 * libfrida-gadget.config.so, then optionally re-sign.
 */
public final class FridaGadgetDialog {

    private FridaGadgetDialog() {
    }

    private static void feedback(ReHost activity, CharSequence message) {
        if (activity == null) return;
        android.app.Activity host = (android.app.Activity) activity.context();
        if (host.isFinishing() || host.isDestroyed()) return;
        MpFeedback.show(host, message, host.findViewById(R.id.bottomBar));
    }

    private static void feedback(ReHost activity, @androidx.annotation.StringRes int resId) {
        if (activity == null) return;
        feedback(activity, activity.context().getString(resId));
    }

    public static void showForApk(ReHost context, File apkFile, String fileName) {
        if (apkFile == null || !apkFile.isFile()) return;

        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), true)
                .setCancellable(true)
                .setOperation(context.context().getString(R.string.loading))
                .setFile(apkFile.getName())
                .show();
        pm.setText("Analyzing APK…");
        Future<?> future = AppExecutors.io().submit(() -> {
            List<String> abis = new ArrayList<>();
            List<ReGateway.Il2CppTarget> targets = new ArrayList<>();
            try {
                abis = ReGatewayHolder.gateway().fridaGadgetAbis(apkFile);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                targets = ReGatewayHolder.gateway().il2CppListTargets(context.context(), apkFile);
            } catch (Exception ignored) {
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
            List<String> fAbis = abis;
            List<ReGateway.Il2CppTarget> fTargets = targets;
            AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> {
                if (pm.isCancelling()) return;
                if (fAbis.isEmpty()) {
                    feedback(context, R.string.frida_no_abi);
                    return;
                }
                displayDialog(context, apkFile, fAbis, fTargets);
            });
        });
        pm.bindFuture(future);
    }

    private static void displayDialog(ReHost context, File apkFile,
                                      List<String> abis, List<ReGateway.Il2CppTarget> targets) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context.context());
        Context dialogContext = builder.getContext();
        View ll = BaseDialog.inflate(dialogContext, R.layout.dialog_frida_gadget);
        applyFontToDialogText(ll);
        MaterialAutoCompleteTextView targetView = ll.findViewById(R.id.frida_target);
        TextInputLayout targetLayout = ll.findViewById(R.id.frida_target_layout);
        LinearLayout abiBox = ll.findViewById(R.id.frida_abis);
        View modulesRow = ll.findViewById(R.id.frida_modules_row);
        TextView modulesSummary = ll.findViewById(R.id.frida_modules_summary);
        MaterialSwitch debugLog = ll.findViewById(R.id.frida_debug_log);
        MaterialCheckBox autosign = ll.findViewById(R.id.autosign);

        SharedPreferences settings =
                PreferenceManager.getDefaultSharedPreferences(context.context());
        FridaConfig config = FridaConfig.load(context.context());
        final boolean[] sign = new boolean[1];
        autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
        autosign.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        ll.findViewById(R.id.sign_settings).setOnClickListener(v -> {
            // Reuse the shared signing settings entry point.
            new UIHelper((androidx.appcompat.app.AppCompatActivity) context.context()).showSignSettingsDialog().onClick(v);
        });

        Runnable updateSummary = () -> modulesSummary.setText(context.context().getString(
                R.string.frida_modules_summary, config.enabledModuleCount(),
                FridaConfig.MODULES.length));
        updateSummary.run();
        modulesRow.setFocusable(true);
        modulesRow.setOnClickListener(v -> FridaModuleDialog.show((android.app.Activity) context.context(), config, updateSummary));

        debugLog.setChecked(config.getBoolean(FridaConfig.DEBUG_LOG_KEY, true));
        debugLog.setOnCheckedChangeListener((bv, checked) -> {
            config.putBoolean(FridaConfig.DEBUG_LOG_KEY, checked);
            config.save(context.context());
        });

        final List<ReGateway.Il2CppTarget> finalTargets = targets;
        final String[] target = {null};
        if (finalTargets.isEmpty()) {
            targetView.setText(context.context().getString(R.string.frida_target_none), false);
            targetLayout.setEnabled(false);
        } else {
            List<String> labels = new ArrayList<>();
            for (ReGateway.Il2CppTarget t : finalTargets) {
                labels.add(targetLabel(context, t));
            }
            targetView.setAdapter(new ArrayAdapter<>(dialogContext,
                    android.R.layout.simple_dropdown_item_1line, labels));
            String remembered = settings.getString("frida_target", null);
            int index = 0;
            for (int i = 0; i < finalTargets.size(); i++) {
                if (finalTargets.get(i).className.equals(remembered)) {
                    index = i;
                    break;
                }
            }
            target[0] = finalTargets.get(index).className;
            targetView.setText(labels.get(index), false);
            targetView.setOnItemClickListener((parent, view, position, id) -> {
                if (position < 0 || position >= finalTargets.size()) return;
                target[0] = finalTargets.get(position).className;
                settings.edit().putString("frida_target", target[0]).apply();
            });
            targetLayout.setEnabled(true);
        }

        final List<MaterialCheckBox> abiChecks = new ArrayList<>();
        // APKs without native libraries can take a gadget for any ABI —
        // default to this device's so the patched build runs here.
        boolean noLibs = !ReGatewayHolder.gateway().fridaHasNativeLibDir(apkFile);
        String deviceAbi = PrivilegeManager.Native.deviceAbi();
        for (String abi : abis) {
            MaterialCheckBox cb = new MaterialCheckBox(dialogContext);
            AppFont.applyTo(cb);
            cb.setMinimumHeight(UiButtons.dp(dialogContext, 48));
            cb.setText(abi);
            cb.setChecked(settings.getBoolean("frida_abi_" + abi, noLibs && abi.equals(deviceAbi)));
            cb.setOnCheckedChangeListener((bv, c) ->
                    settings.edit().putBoolean("frida_abi_" + abi, c).apply());
            abiChecks.add(cb);
            abiBox.addView(cb);
        }

        showDialog(builder
                .setTitle(R.string.frida_gadget_title)
                .setView(ll)
                .setPositiveButton(R.string.patch_apk, (d, w) -> {
                    List<String> chosen = new ArrayList<>();
                    for (MaterialCheckBox cb : abiChecks) {
                        if (cb.isChecked()) chosen.add(cb.getText().toString());
                    }
                    if (chosen.isEmpty()) {
                        feedback(context, R.string.frida_abis_required);
                        return;
                    }
                    if (target[0] == null) {
                        feedback(context, R.string.frida_pick_target);
                        return;
                    }
                    config.save(context.context());
                    patch(context, apkFile, chosen, target[0], config, sign[0]);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private static void applyFontToDialogText(View view) {
        if (view instanceof TextView text) AppFont.applyTo(text);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) applyFontToDialogText(group.getChildAt(i));
        }
    }

    private static androidx.appcompat.app.AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        androidx.appcompat.app.AlertDialog dialog = DialogUtil.showStyled(builder);
        KeyboardUtil.resizeForIme(dialog);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL));
        return dialog;
    }

    private static String targetLabel(ReHost context, ReGateway.Il2CppTarget t) {
        String label = t.className;
        if (t.kind == ReGateway.Il2CppTarget.TARGET_APPLICATION) {
            label += " (" + context.context().getString(R.string.frida_target_application) + ")";
        } else if (t.kind == ReGateway.Il2CppTarget.TARGET_LAUNCHER) {
            label += " (" + context.context().getString(R.string.frida_target_launcher) + ")";
        }
        return label;
    }

    private static void patch(ReHost context, File apkFile, List<String> abis,
                              String targetClass, FridaConfig config, boolean doSign) {
        ApkSigningApi.SigningKey[] wrapper = new ApkSigningApi.SigningKey[1];
        Runnable doPatch = () -> context.ensureFridaBundle(() -> {
            ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                    .setCancellable(true)
                    .setHideable(true)
                    .setProgress(0, 100)
                    .setFile(apkFile.getName())
                    .show();
            APKLogger logger = pm.getLogger();
            Future<?> future = AppExecutors.io().submit(() -> {
                File out = null;
                try {
                    pm.control().checkpoint();
                    pm.setProgress(15, 100);
                    out = ReGatewayHolder.gateway().fridaPatchApk(context.context(), apkFile, abis,
                            targetClass, config, logger);
                    pm.control().checkpoint();
                    boolean willSign = doSign && wrapper[0] != null;
                    pm.setProgress(willSign ? 65 : 100, 100);
                    if (willSign) {
                        pm.setText(context.context().getString(R.string.signing, out.getName()));
                        wrapper[0].signApk(out, pm, 65, 100);
                    }
                    File finalOut = out;
                    AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> {
                        feedback(context, context.context().getString(
                                R.string.frida_done, finalOut.getName()));
                        context.refreshAllPanes();
                    });
                } catch (OutOfMemoryError oom) {
                    if (out != null) //noinspection ResultOfMethodCallIgnored
                        out.delete();
                    System.gc();
                    AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> new ErrorUtil((android.app.Activity) context.context()).showError(
                            new OutOfMemoryError(context.context().getString(R.string.out_of_memory_operation))));
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                        if (out != null) //noinspection ResultOfMethodCallIgnored
                            out.delete();
                        AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> feedback(context, R.string.cancelled));
                        return;
                    }
                    new ErrorUtil((android.app.Activity) context.context()).showError(e);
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
        });
        if (doSign) ReGatewayHolder.gateway().apkSigningApi().requireSigningKey((androidx.appcompat.app.AppCompatActivity) context.context(), sw -> {
            wrapper[0] = sw;
            doPatch.run();
        });
        else doPatch.run();
    }
}
