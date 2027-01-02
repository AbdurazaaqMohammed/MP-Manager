package io.github.abdu.ui.apk;

import io.github.abdu.app.UiPortsApkTools;
import io.github.abdu.domain.apk.tools.ApkIl2CppTools;
import io.github.abdu.domain.apk.tools.ApkInjectionTarget;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.re.api.ApkSigningApi.SigningKey;
import io.github.abdu.re.api.ReGatewayHolder;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

// ApkInfoDialogs il2cpp injection dump dialog. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoIl2CppOps {
    private ApkInfoIl2CppOps() {}

    /**
     * il2cppdumper: adds libil2cppdumper.so to every supported ABI folder of
     * the APK and wires a System.loadLibrary call into the class picked as the
     * injection point (Application class by default, any activity otherwise),
     * per il2cppdumper-main/README.md.
     */
    static void showIl2CppDumpDialog(ApkInfoDialogs host, File file, String fileName) {
        MaterialAlertDialogBuilder builder = host.dialogUtil.getDialogBuilder();
        View ll = BaseDialog.inflate(builder.getContext(), R.layout.dialog_il2cpp_dump);
        MaterialAutoCompleteTextView targetView = ll.findViewById(R.id.il2cpp_target);
        TextInputLayout targetLayout = ll.findViewById(R.id.il2cpp_target_layout);
        LinearLayout abiBox = ll.findViewById(R.id.il2cpp_abis);
        MaterialCheckBox providerBox = ll.findViewById(R.id.il2cpp_provider);
        MaterialCheckBox autosign = ll.findViewById(R.id.autosign);
        UiStorePort.Store settings = UiPortsPrefs.uiStore().open(host.context.getPackageName() + "_preferences");
        final boolean[] sign = new boolean[1];
        autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        ll.findViewById(R.id.sign_settings).setOnClickListener(host.uiHelper.showSignSettingsDialog());
        providerBox.setChecked(settings.getBoolean("il2cpp_provider", true));
        providerBox.setOnCheckedChangeListener((bv, checked) ->
                settings.edit().putBoolean("il2cpp_provider", checked).apply());

        final List<MaterialCheckBox> abiChecks = new ArrayList<>();
        final List<ApkInjectionTarget> targets = new ArrayList<>();
        final String[] target = {null};
        targetLayout.setEnabled(false);
        AppExecutors.io().execute(() -> {
            List<ApkInjectionTarget> found = new ArrayList<>();
            List<String> abis = new ArrayList<>();
            try {
                ApkIl2CppTools il2cppTools = UiPortsApkTools.apkToolsIl2Cpp();
                found = il2cppTools.listTargets(file);
                abis = il2cppTools.dumpableAbis(file);
            } catch (Exception ignored) {
            }
            List<ApkInjectionTarget> fTargets = found;
            List<String> fAbis = abis;
            AppExecutors.runOnUiIfAlive(host.context, () -> {
                targets.addAll(fTargets);
                if (targets.isEmpty()) {
                    targetView.setText(host.context.getString(R.string.il2cpp_target_none), false);
                } else {
                    List<String> labels = new ArrayList<>();
                    for (ApkInjectionTarget t : targets) labels.add(targetLabel(host, t));
                    targetView.setAdapter(new ArrayAdapter<>(host.context,
                            android.R.layout.simple_dropdown_item_1line, labels));
                    // Restore the last pick when this APK still offers it,
                    // otherwise fall back to the best-ranked class.
                    String remembered = settings.getString("il2cpp_target", null);
                    int index = 0;
                    for (int i = 0; i < targets.size(); i++) {
                        if (targets.get(i).className().equals(remembered)) {
                            index = i;
                            break;
                        }
                    }
                    target[0] = targets.get(index).className();
                    targetView.setText(labels.get(index), false);
                    targetLayout.setEnabled(true);
                }
                for (String abi : fAbis) {
                    MaterialCheckBox cb = new MaterialCheckBox(host.context);
                    cb.setText(abi);
                    cb.setChecked(settings.getBoolean("il2cpp_abi_" + abi, true));
                    cb.setOnCheckedChangeListener((bv, c) ->
                            settings.edit().putBoolean("il2cpp_abi_" + abi, c).apply());
                    abiChecks.add(cb);
                    abiBox.addView(cb);
                }
                if (fAbis.isEmpty()) {
                    TextView none = new TextView(host.context);
                    none.setText(R.string.il2cpp_no_abi);
                    none.setTextAppearance(host.context, com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
                    abiBox.addView(none);
                }
            });
        });
        targetView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= targets.size()) return;
            target[0] = targets.get(position).className();
            settings.edit().putString("il2cpp_target", target[0]).apply();
        });

        AlertDialog il2cppDialog = builder
                .setTitle(R.string.il2cpp_dump_title) .setView(ll) .setPositiveButton(R.string.patch_apk, (d, w) -> {
                    List<String> chosen = new ArrayList<>();
                    for (MaterialCheckBox cb : abiChecks) {
                        if (cb.isChecked()) chosen.add(cb.getText().toString());
                    }
                    if (chosen.isEmpty()) {
                        host.feedback(host.context.getString(R.string.il2cpp_abis_label));
                        return;
                    }
                    if (TextUtils.isEmpty(target[0])) {
                        host.feedback(host.context.getString(R.string.il2cpp_pick_target));
                        return;
                    }
                    boolean injectProvider = providerBox.isChecked();
                    SigningKey[] wrapper = new SigningKey[1];
                    Runnable doPatch = () -> {
                        ProgressManager pm = new ProgressManager(host.context, false) .setOperation(R.string.loading)
                                .setFile(file.getName()) .setProgress(0, 100) .setCancellable(true) .setHideable(true)
                                .show();
                        APKLogger logger = pm.getLogger();
                        Future<?> future = AppExecutors.io().submit(() -> {
                            File out = null;
                            try {
                                pm.control().checkpoint();
                                pm.setProgress(15, 100);
                                out = UiPortsApkTools.apkToolsIl2Cpp().patchIl2CppApk(file, chosen,
                                        target[0], injectProvider, logger::logMessage);
                                pm.control().checkpoint();
                                pm.setProgress(sign[0] ? 65 : 100, 100);
                                if (sign[0]) wrapper[0].signApk(out, pm, 65, 100);
                                File finalOut = out;
                                AppExecutors.runOnUiIfAlive(host.context, () -> {
                                    host.feedback(host.context.getString(R.string.il2cpp_done, finalOut.getName()));
                                    host.context.refreshAllPanes();
                                });
                            } catch (OutOfMemoryError oom) {
                                if (out != null) //noinspection ResultOfMethodCallIgnored
                                    out.delete();
                                System.gc();
                                AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(
                                        new OutOfMemoryError(host.context.getString(R.string.out_of_memory_operation))));
                            } catch (Exception e) {
                                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                    if (out != null) //noinspection ResultOfMethodCallIgnored
                                        out.delete();
                                    AppExecutors.runOnUiIfAlive(host.context, () -> host.feedback(host.context.getString(R.string.cancelled)));
                                    return;
                                }
                                new ErrorUtil(host.context).showError(e);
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
                        doPatch.run();
                    }); else doPatch.run();
                }) .setNegativeButton(android.R.string.cancel, null) .show();
        KeyboardUtil.resizeForIme(il2cppDialog);
    }

    /** Dropdown text for an injection point, prefixed by what kind of class it is. */
    static String targetLabel(ApkInfoDialogs host, ApkInjectionTarget target) {
        int res;
        switch (target.kind()) {
            case ApkIl2CppTools.KIND_APPLICATION: res = R.string.il2cpp_target_application; break;
            case ApkIl2CppTools.KIND_LAUNCHER: res = R.string.il2cpp_target_launcher; break;
            case ApkIl2CppTools.KIND_UNITY: res = R.string.il2cpp_target_unity; break;
            default: res = R.string.il2cpp_target_activity; break;
        }
        return host.context.getString(res, target.className());
    }
}
