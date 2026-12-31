package io.github.abdurazaaqmohammed.ui.apk;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.reandroid.apk.APKLogger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsApkTools;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkNativeLibTools;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.re.api.ApkSigningApi.SigningKey;
import io.github.abdurazaaqmohammed.re.api.ApkToolsDialogApi;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;

/**
 * LibPatcher native-library dialog cluster, moved from ApkInfoDialogs.
 * Every member is static and works only on its parameters.
 */
final class ApkInfoDialogsLibPatcher {

    private ApkInfoDialogsLibPatcher() { }

    /** Offsets the label resource for a LibPatcher patch type. */
    public static int patchTypeLabel(String type) {
        switch (type) {
            case "boolean_true": return R.string.libpatcher_type_boolean_true;
            case "boolean_false": return R.string.libpatcher_type_boolean_false;
            case "integer_zero": return R.string.libpatcher_type_integer_zero;
            case "integer16_max": return R.string.libpatcher_type_integer16_max;
            case "integer32_max": return R.string.libpatcher_type_integer32_max;
            case "long_zero": return R.string.libpatcher_type_long_zero;
            case "long_64": return R.string.libpatcher_type_long_64;
            case "float_zero": return R.string.libpatcher_type_float_zero;
            case "double_zero": return R.string.libpatcher_type_double_zero;
            default: return R.string.libpatcher_type_void_nop;
        }
    }

    /** Bottom-bar feedback for the APK dialog cluster; no-op without a live activity. */
    public static void feedback(MainActivity context, CharSequence message) {
        if (context == null || context.isFinishing() || context.isDestroyed()) return;
        MpFeedback.show(context, message, context.findViewById(R.id.bottomBar));
    }
    /**
     * LibPatcher: writes instruction stubs at hex offsets inside a chosen
     * native library of the APK (ported from the LibPatcher python tool).
     */
    public static void showLibPatcherDialog(MainActivity context, DialogUtil dialogUtil,
                                            UIHelper uiHelper, ApkToolsDialogApi dialogs,
                                            File file, String fileName) {
        MaterialAlertDialogBuilder builder = dialogUtil.getDialogBuilder();
        View ll = BaseDialog.inflate(builder.getContext(), R.layout.dialog_lib_patcher);
        MaterialAutoCompleteTextView libInput = ll.findViewById(R.id.lp_lib);
        TextView archView = ll.findViewById(R.id.lp_arch);
        LinearLayout fieldsBox = ll.findViewById(R.id.lp_fields);
        MaterialCheckBox autosign = ll.findViewById(R.id.autosign);
        UiStorePort.Store settings = UiPortsPrefs.uiStore().open(context.getPackageName() + "_preferences");
        final boolean[] sign = new boolean[1];
        autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        ll.findViewById(R.id.sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());

        final Map<String, TextInputEditText> offsetInputs = new LinkedHashMap<>();
        for (String type : dialogs.nativeLibPatchTypes()) {
            TextInputLayout box = MpFields.outlinedText(context, context.getString(patchTypeLabel(type)), null, false);
            TextInputEditText edit = (TextInputEditText) box.getEditText();
            edit.setText(settings.getString("libpatcher_" + type, ""));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (int) (8 * context.getResources().getDisplayMetrics().density);
            box.setLayoutParams(lp);
            offsetInputs.put(type, edit);
            fieldsBox.addView(box);
        }

        final List<String> libEntries = new ArrayList<>();
        final List<String> libDisplay = new ArrayList<>();
        final String[] chosenEntry = {null};
        AppExecutors.io().execute(() -> {
            Map<String, String> libs = UiPortsApkTools.apkToolsNativeLib().nativeLibArchives(file);
            List<String> entries = new ArrayList<>(libs.keySet());
            List<String> display = new ArrayList<>();
            for (String entry : entries) {
                display.add(entry + "  [" + libs.get(entry) + "]");
            }
            AppExecutors.runOnUiIfAlive(context, () -> {
                libEntries.addAll(entries);
                libDisplay.addAll(display);
                if (display.isEmpty()) {
                    archView.setVisibility(View.VISIBLE);
                    archView.setText(R.string.libpatcher_no_libs);
                    return;
                }
                libInput.setAdapter(new ArrayAdapter<>(context,
                        android.R.layout.simple_dropdown_item_1line, libDisplay));
                libInput.setText(libDisplay.get(0), false);
                chosenEntry[0] = libEntries.get(0);
                archView.setVisibility(View.VISIBLE);
                archView.setText(libDisplay.get(0).substring(libDisplay.get(0).indexOf('[')));
            });
        });
        libInput.setOnItemClickListener((parent, view, position, id) -> {
            chosenEntry[0] = position >= 0 && position < libEntries.size() ? libEntries.get(position) : null;
            if (position >= 0 && position < libDisplay.size()) {
                archView.setVisibility(View.VISIBLE);
                archView.setText(libDisplay.get(position).substring(libDisplay.get(position).indexOf('[')));
            }
        });

        AlertDialog libPatcherDialog = builder
                .setTitle(R.string.libpatcher_title)
                .setView(ll)
                .setPositiveButton(R.string.patch_apk, (d, w) -> {
                    String entry = chosenEntry[0];
                    if (entry == null) {
                        feedback(context, context.getString(R.string.libpatcher_pick_lib));
                        return;
                    }
                    Map<String, String> raw = new LinkedHashMap<>();
                    for (String type : dialogs.nativeLibPatchTypes()) {
                        CharSequence text = offsetInputs.get(type).getText();
                        String value = text == null ? "" : text.toString().trim();
                        if (!value.isEmpty()) raw.put(type, value);
                    }
                    if (raw.isEmpty()) {
                        feedback(context, context.getString(R.string.libpatcher_no_offsets));
                        return;
                    }
                    try {
                        UiPortsApkTools.apkToolsNativeLib().parseOffsets(raw);
                    } catch (IOException e) {
                        feedback(context, context.getString(R.string.libpatcher_invalid_offsets));
                        return;
                    }
                    SigningKey[] wrapper = new SigningKey[1];
                    Runnable doPatch = () -> {
                        ProgressManager pm = new ProgressManager(context, false)
                                .setOperation(R.string.loading)
                                .setFile(file.getName())
                                .setProgress(0, 100)
                                .setCancellable(true)
                                .setHideable(true)
                                .show();
                        APKLogger logger = pm.getLogger();
                        Future<?> future = AppExecutors.io().submit(() -> {
                            File workDir = new File(context.getCacheDir(),
                                    "libpatch_" + System.currentTimeMillis());
                            File out = null;
                            try {
                                pm.control().checkpoint();
                                pm.setProgress(10, 100);
                                workDir.mkdirs();
                                logger.logMessage("Patching " + entry);
                                ApkNativeLibTools nativeLibTools = UiPortsApkTools.apkToolsNativeLib();
                                Map<String, List<Long>> offsets = nativeLibTools.parseOffsets(raw);
                                byte[] so = UiPortsApkTools.apkToolsDexPatch().readDexBytes(file, entry);
                                pm.control().checkpoint();
                                byte[] patched = nativeLibTools.patchLibraryBytes(so, entry, offsets);
                                File patchedSo = new File(workDir, new File(entry).getName());
                                try (FileOutputStream fos = new FileOutputStream(patchedSo)) {
                                    fos.write(patched);
                                }
                                pm.setProgress(35, 100);
                                pm.control().checkpoint();
                                Map<String, File> replacements = new LinkedHashMap<>();
                                replacements.put(entry, patchedSo);
                                out = FileUtils.getUnusedFile(new File(file.getParentFile(),
                                        FilenameUtils.getBaseName(file.getName()) + "_libpatched.apk"));
                                ApkZipAlignUtil.rebuildApk(file, out, replacements, null, null, null);
                                pm.setProgress(sign[0] ? 65 : 100, 100);
                                pm.control().checkpoint();
                                if (sign[0]) wrapper[0].signApk(out, pm, 65, 100);
                                File finalOut = out;
                                AppExecutors.runOnUiIfAlive(context, () -> {
                                    feedback(context, context.getString(R.string.libpatcher_done, entry, finalOut.getName()));
                                    context.refreshAllPanes();
                                });
                            } catch (OutOfMemoryError oom) {
                                if (out != null) //noinspection ResultOfMethodCallIgnored
                                    out.delete();
                                System.gc();
                                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(
                                        new OutOfMemoryError(context.getString(R.string.out_of_memory_operation))));
                            } catch (Exception e) {
                                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                    if (out != null) //noinspection ResultOfMethodCallIgnored
                                        out.delete();
                                    AppExecutors.runOnUiIfAlive(context, () -> feedback(context, context.getString(R.string.cancelled)));
                                    return;
                                }
                                new ErrorUtil(context).showError(e);
                            } finally {
                                logger.close();
                                pm.onFinished();
                                pm.dismiss();
                                File[] files = workDir.listFiles();
                                if (files != null) for (File f : files) //noinspection ResultOfMethodCallIgnored
                                    f.delete();
                                //noinspection ResultOfMethodCallIgnored
                                workDir.delete();
                            }
                        });
                        pm.bindFuture(future);
                    };
                    if (sign[0]) ReGatewayHolder.gateway().apkSigningApi().requireSigningKey(context, sw -> {
                        wrapper[0] = sw;
                        doPatch.run();
                    }); else doPatch.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        KeyboardUtil.resizeForIme(libPatcherDialog);
    }
}
