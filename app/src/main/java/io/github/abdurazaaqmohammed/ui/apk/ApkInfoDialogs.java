package io.github.abdurazaaqmohammed.ui.apk;
import io.github.abdurazaaqmohammed.feature.apk.ApkInfoLoader;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ResourceDecompiler;
import io.github.abdurazaaqmohammed.feature.apk.FrameworkExtractor;
import io.github.abdurazaaqmohammed.feature.apk.ApkDecompileStaging;
import io.github.abdurazaaqmohammed.feature.apk.FrameworkVersions;
import io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalyzer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.ApkInfoUtil;
import io.github.abdurazaaqmohammed.ui.apk.ApkMoreMenuCustomizer;
import io.github.abdurazaaqmohammed.feature.apk.ApkMoreMenuOrder;
import io.github.abdurazaaqmohammed.feature.apk.ApkOptimizer;
import io.github.abdurazaaqmohammed.feature.apk.ApkOverlayTools;
import io.github.abdurazaaqmohammed.ui.apk.InstallUtil;
import io.github.abdurazaaqmohammed.feature.apk.MultiplexLauncher;
import io.github.abdurazaaqmohammed.feature.apk.XposedPatcherLauncher;
import io.github.abdurazaaqmohammed.ui.apk.flutter.FlutterToolsDialog;
import io.github.abdurazaaqmohammed.ui.hardening.HardeningDialog;
import io.github.abdurazaaqmohammed.plugins.ext.ApkJob;
import io.github.abdurazaaqmohammed.plugins.ext.ApkMoreAction;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginThemeRequests;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginTrust;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkArchiveFacts;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkIl2CppTools;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkInjectionTarget;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkMoreMenuStore;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkNativeLibTools;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionCounts;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionItem;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionQuery;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionRisk;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkResGuardTools;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkResObfuscateResult;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.re.apk.ApkSignatureTools;
import io.github.abdurazaaqmohammed.re.apk.JiaguUnpackDialog;
import io.github.abdurazaaqmohammed.re.apk.NativeLibPatcher;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.re.apk.SignatureInfoDialog;
import io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetDialog;
import io.github.abdurazaaqmohammed.re.apk.loginjection.LogInjectionDialog;
import io.github.abdurazaaqmohammed.re.apk.privacy.PrivacyAuditDialog;
import io.github.abdurazaaqmohammed.re.dex.JadxDecompileHelper;
import io.github.abdurazaaqmohammed.ui.UiFields;


import io.github.abdurazaaqmohammed.ui.apk.ApkOptimizeDialog;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.apk.ApkManifestEditor;
import io.github.abdurazaaqmohammed.ui.main.FileIconLoader;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;



import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.codehasan.colorpicker.extensions.Extensions;

import androidx.activity.result.ActivityResult;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.reandroid.apk.APKLogger;
import com.reandroid.apkeditor.decompile.DecompileOptions;
import com.reandroid.apkeditor.decompile.Decompiler;
import com.reandroid.apkeditor.refactor.RefactorOptions;

import org.apache.commons.io.FilenameUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * APK info + decompile option dialogs extracted from ApkToolsHandler.
 */
public class ApkInfoDialogs {

    final MainActivity context;
    final DialogUtil dialogUtil;
    private final UIHelper uiHelper;
    final boolean pane1;
    private final ApkManifestEditor manifestEditor;
    private final ApkSignatureTools signatures;
    private final ApkOverlayTools overlay;
    /** file identity + availability triple shared by the info loader and More menu. */
    private File nativeScanFile;
    private long nativeScanSize;
    private long nativeScanModified;
    private boolean[] nativeScanResult;

    public ApkInfoDialogs(MainActivity context,
                          DialogUtil dialogUtil,
                          UIHelper uiHelper, boolean pane1,
                          ApkManifestEditor manifestEditor,
                          ApkSignatureTools signatures, ApkOverlayTools overlay) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.uiHelper = uiHelper;
        this.pane1 = pane1;
        this.manifestEditor = manifestEditor;
        this.signatures = signatures;
        this.overlay = overlay;
    }

    /**
     * APK data multiplexing (full flavor): redirects entries that are identical
     * to entries inside a stored embedded APK so the duplicated data is stored
     * once, then signs with the raw-file V2/V3 signer. Lite shows an info
     * dialog instead.
     */
    private void showMultiplexDialog(File file, String fileName) {
        MultiplexLauncher.open(context, dialogUtil, pane1, file, fileName);
    }

    /**
     * Last known availability for the native/Flutter More entries:
     * [0] = APK contains libil2cpp.so (il2cppdumper), [1] = APK contains any
     * lib/*.so (LibPatcher), [2] = Flutter artifacts. Published by the info
     * loader, or refreshed in the background by {@link #nativeScanAsync(File, Consumer)}
     * when the More menu is opened before the loader has finished.
     */
    synchronized boolean[] nativeScanCached(File file) {
        if (nativeScanResult != null && nativeScanFile != null && nativeScanFile.equals(file)
                && nativeScanSize == file.length() && nativeScanModified == file.lastModified()) {
            return nativeScanResult;
        }
        return null;
    }

    /** Records a fresh triple with the file identity it was derived from. */
    private synchronized void setNativeScan(File file, boolean[] result) {
        nativeScanFile = file;
        nativeScanSize = file.length();
        nativeScanModified = file.lastModified();
        nativeScanResult = result;
    }

    /**
     * Ensures {@link #nativeScanCached(File)} has a result for {@code file}
     * without doing ZIP I/O on the caller's thread. The scan reuses the info
     * loader's single central-directory pass, so detection stays identical to
     * the info dialog. {@code onDone} always runs on the main thread, whether
     * the result was already cached or a fresh scan was needed.
     */
    void nativeScanAsync(File file, Consumer<boolean[]> onDone) {
        boolean[] cached = nativeScanCached(file);
        if (cached != null) {
            AppExecutors.runOnUiIfAlive(context, () -> onDone.accept(cached));
            return;
        }
        AppExecutors.io().execute(() -> {
            boolean[] r = new boolean[3];
            try {
                ApkArchiveFacts facts = ServiceLocator.get().apkToolsInfoQuery().scanArchive(file);
                if (facts != null) {
                    r[0] = facts.il2cpp();
                    r[1] = facts.nativeLibs();
                    r[2] = facts.flutter();
                }
            } catch (Exception ignored) {
                // Keep all-false fallback, same as the previous synchronous scan.
            }
            setNativeScan(file, r);
            AppExecutors.runOnUiIfAlive(context, () -> onDone.accept(r));
        });
    }

    /**
     * il2cppdumper: adds libil2cppdumper.so to every supported ABI folder of
     * the APK and wires a System.loadLibrary call into the class picked as the
     * injection point (Application class by default, any activity otherwise),
     * per il2cppdumper-main/README.md.
     */
    private void showIl2CppDumpDialog(File file, String fileName) {
        MaterialAlertDialogBuilder builder = dialogUtil.getDialogBuilder();
        View ll = BaseDialog.inflate(builder.getContext(), R.layout.dialog_il2cpp_dump);
        MaterialAutoCompleteTextView targetView = ll.findViewById(R.id.il2cpp_target);
        TextInputLayout targetLayout = ll.findViewById(R.id.il2cpp_target_layout);
        LinearLayout abiBox = ll.findViewById(R.id.il2cpp_abis);
        MaterialCheckBox providerBox = ll.findViewById(R.id.il2cpp_provider);
        MaterialCheckBox autosign = ll.findViewById(R.id.autosign);
        UiStorePort.Store settings = ServiceLocator.get().uiStore().open(context.getPackageName() + "_preferences");
        final boolean[] sign = new boolean[1];
        autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        ll.findViewById(R.id.sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());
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
                ApkIl2CppTools il2cppTools = ServiceLocator.get().apkToolsIl2Cpp();
                found = il2cppTools.listTargets(file);
                abis = il2cppTools.dumpableAbis(file);
            } catch (Exception ignored) {
            }
            List<ApkInjectionTarget> fTargets = found;
            List<String> fAbis = abis;
            AppExecutors.runOnUiIfAlive(context, () -> {
                targets.addAll(fTargets);
                if (targets.isEmpty()) {
                    targetView.setText(context.getString(R.string.il2cpp_target_none), false);
                } else {
                    List<String> labels = new ArrayList<>();
                    for (ApkInjectionTarget t : targets) labels.add(targetLabel(t));
                    targetView.setAdapter(new ArrayAdapter<>(context,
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
                    MaterialCheckBox cb = new MaterialCheckBox(context);
                    cb.setText(abi);
                    cb.setChecked(settings.getBoolean("il2cpp_abi_" + abi, true));
                    cb.setOnCheckedChangeListener((bv, c) ->
                            settings.edit().putBoolean("il2cpp_abi_" + abi, c).apply());
                    abiChecks.add(cb);
                    abiBox.addView(cb);
                }
                if (fAbis.isEmpty()) {
                    TextView none = new TextView(context);
                    none.setText(R.string.il2cpp_no_abi);
                    none.setTextAppearance(context, com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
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
                .setTitle(R.string.il2cpp_dump_title)
                .setView(ll)
                .setPositiveButton(R.string.patch_apk, (d, w) -> {
                    List<String> chosen = new ArrayList<>();
                    for (MaterialCheckBox cb : abiChecks) {
                        if (cb.isChecked()) chosen.add(cb.getText().toString());
                    }
                    if (chosen.isEmpty()) {
                        feedback(context.getString(R.string.il2cpp_abis_label));
                        return;
                    }
                    if (TextUtils.isEmpty(target[0])) {
                        feedback(context.getString(R.string.il2cpp_pick_target));
                        return;
                    }
                    boolean injectProvider = providerBox.isChecked();
                    SignWrapper[] wrapper = new SignWrapper[1];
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
                            File out = null;
                            try {
                                pm.control().checkpoint();
                                pm.setProgress(15, 100);
                                out = ServiceLocator.get().apkToolsIl2Cpp().patchIl2CppApk(file, chosen,
                                        target[0], injectProvider, logger::logMessage);
                                pm.control().checkpoint();
                                pm.setProgress(sign[0] ? 65 : 100, 100);
                                if (sign[0]) wrapper[0].signApk(out, pm, 65, 100);
                                File finalOut = out;
                                AppExecutors.runOnUiIfAlive(context, () -> {
                                    feedback(context.getString(R.string.il2cpp_done, finalOut.getName()));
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
                                    AppExecutors.runOnUiIfAlive(context, () -> feedback(context.getString(R.string.cancelled)));
                                    return;
                                }
                                new ErrorUtil(context).showError(e);
                            } finally {
                                logger.close();
                                pm.onFinished();
                                pm.dismiss();
                            }
                        });
                        pm.bindFuture(future);
                    };
                    if (sign[0]) SignWrapper.requireAuth(context, sw -> {
                        wrapper[0] = sw;
                        doPatch.run();
                    }); else doPatch.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        KeyboardUtil.resizeForIme(il2cppDialog);
    }

    /** Dropdown text for an injection point, prefixed by what kind of class it is. */
    private String targetLabel(ApkInjectionTarget target) {
        int res;
        switch (target.kind()) {
            case ApkIl2CppTools.KIND_APPLICATION: res = R.string.il2cpp_target_application; break;
            case ApkIl2CppTools.KIND_LAUNCHER: res = R.string.il2cpp_target_launcher; break;
            case ApkIl2CppTools.KIND_UNITY: res = R.string.il2cpp_target_unity; break;
            default: res = R.string.il2cpp_target_activity; break;
        }
        return context.getString(res, target.className());
    }

    /** Offsets the label resource for a LibPatcher patch type. */
    private static int patchTypeLabel(String type) {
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

    /**
     * LibPatcher: writes instruction stubs at hex offsets inside a chosen
     * native library of the APK (ported from the LibPatcher python tool).
     */
    private void showLibPatcherDialog(File file, String fileName) {
        MaterialAlertDialogBuilder builder = dialogUtil.getDialogBuilder();
        View ll = BaseDialog.inflate(builder.getContext(), R.layout.dialog_lib_patcher);
        MaterialAutoCompleteTextView libInput = ll.findViewById(R.id.lp_lib);
        TextView archView = ll.findViewById(R.id.lp_arch);
        LinearLayout fieldsBox = ll.findViewById(R.id.lp_fields);
        MaterialCheckBox autosign = ll.findViewById(R.id.autosign);
        UiStorePort.Store settings = ServiceLocator.get().uiStore().open(context.getPackageName() + "_preferences");
        final boolean[] sign = new boolean[1];
        autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        ll.findViewById(R.id.sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());

        final Map<String, TextInputEditText> offsetInputs = new LinkedHashMap<>();
        for (String type : NativeLibPatcher.PATCH_TYPES) {
            TextInputLayout box = UiFields.box(context, context.getString(patchTypeLabel(type)));
            TextInputEditText edit = UiFields.field(box, InputType.TYPE_CLASS_TEXT);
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
            Map<String, String> libs = ServiceLocator.get().apkToolsNativeLib().nativeLibArchives(file);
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
                        feedback(context.getString(R.string.libpatcher_pick_lib));
                        return;
                    }
                    Map<String, String> raw = new LinkedHashMap<>();
                    for (String type : NativeLibPatcher.PATCH_TYPES) {
                        CharSequence text = offsetInputs.get(type).getText();
                        String value = text == null ? "" : text.toString().trim();
                        if (!value.isEmpty()) raw.put(type, value);
                    }
                    if (raw.isEmpty()) {
                        feedback(context.getString(R.string.libpatcher_no_offsets));
                        return;
                    }
                    try {
                        ServiceLocator.get().apkToolsNativeLib().parseOffsets(raw);
                    } catch (IOException e) {
                        feedback(context.getString(R.string.libpatcher_invalid_offsets));
                        return;
                    }
                    SignWrapper[] wrapper = new SignWrapper[1];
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
                                ApkNativeLibTools nativeLibTools = ServiceLocator.get().apkToolsNativeLib();
                                Map<String, List<Long>> offsets = nativeLibTools.parseOffsets(raw);
                                byte[] so = ServiceLocator.get().apkToolsDexPatch().readDexBytes(file, entry);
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
                                    feedback(context.getString(R.string.libpatcher_done, entry, finalOut.getName()));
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
                                    AppExecutors.runOnUiIfAlive(context, () -> feedback(context.getString(R.string.cancelled)));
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
                    if (sign[0]) SignWrapper.requireAuth(context, sw -> {
                        wrapper[0] = sw;
                        doPatch.run();
                    }); else doPatch.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        KeyboardUtil.resizeForIme(libPatcherDialog);
    }

    /**
     * REFACTOR dialog OK dispatch (§8.151). Returns {@code true} when the dialog
     * should dismiss (validation passed and work launched); {@code false} keeps
     * it open on a validation failure so the draft is not lost.
     */
    private boolean onRefactorOk(UiStorePort.Store settings,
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
                ServiceLocator.get().apkToolsResGuard().validateResRootPrefix(prefix);
            } catch (IllegalArgumentException e) {
                feedback(e.getMessage());
                return false;
            }
        }
        settings.edit().putString("resguardPrefix", prefix).apply();
        if (restore && TextUtils.isEmpty(chosenMapping)) {
            feedback(context.getString(R.string.resguard_mapping_missing));
            return false;
        }
        ProgressManager pm = new ProgressManager(context, false)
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
                    final ApkResObfuscateResult obfResult = ServiceLocator.get().apkToolsResGuard()
                            .obfuscateResources(file, outputFile, prefix, null, null, clean, force,
                                    resGuardProgress(logger));
                    pm.control().checkpoint();
                    pm.setProgress(100, 100);
                    File mappingFile = mappingFileFor(outputFile);
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        feedback(context.getString(
                                R.string.resguard_obfuscated, fileName,
                                obfResult.renamedEntries(), obfResult.renamedPaths(),
                                mappingFile.getName()));
                        context.refreshAllPanes();
                    });
                } else if (restore) {
                    int restored = ServiceLocator.get().apkToolsResGuard().restoreResources(file, outputFile,
                            new File(chosenMapping), clean, force, resGuardProgress(logger));
                    pm.control().checkpoint();
                    pm.setProgress(100, 100);
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        feedback(context.getString(
                                R.string.resguard_restored, fileName, restored));
                        context.refreshAllPanes();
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
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        feedback(context.getString(R.string.refactored, fileName));
                        context.refreshAllPanes();
                    });
                }
            } catch (OutOfMemoryError oom) {
                if (!existedBefore) //noinspection ResultOfMethodCallIgnored
                    outputFile.delete();
                System.gc();
                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(
                        new OutOfMemoryError(context.getString(R.string.out_of_memory_operation))));
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    if (!existedBefore) {
                        //noinspection ResultOfMethodCallIgnored
                        outputFile.delete();
                        if (obfuscate) //noinspection ResultOfMethodCallIgnored
                            mappingFileFor(outputFile).delete();
                    }
                    AppExecutors.runOnUiIfAlive(context, () -> feedback(context.getString(R.string.cancelled)));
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
        return true;
    }

    private static io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress resGuardProgress(
            APKLogger logger) {
        return new io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress() {
            @Override public void onMessage(String message) {
                if (message != null) logger.logMessage(message);
            }
        };
    }

    void feedback(CharSequence message) {
        if (context == null || context.isFinishing() || context.isDestroyed()) return;
        MpFeedback.show(context, message, context.findViewById(R.id.bottomBar));
    }

    /** Deletes a half-written output folder, through the active backend. */
    void discardOutput(File output) {
        try {
            String path = output.getAbsolutePath();
            PrivilegeManager.Files.delete(context, path,
                    PrivilegeManager.Files.needsElevated(context, path));
        } catch (IOException ignored) {
        }
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    static void applyBodyChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyBodyChrome(group.getChildAt(i));
            }
        }
    }

    private void showApkMoreDialog(File file, String fileName, String filePath, boolean pane1) {
        ApkInfoSecondaryDialogHelper.showApkMoreDialog(this, file, fileName, filePath, pane1);
    }

    void dispatchApkMoreAction(String actionId, File file, String fileName, String filePath, boolean pane1) {
        if (ApkMoreMenuOrder.QUICK_EDIT.equals(actionId)) {
            manifestEditor.showEditManifestDialog(file);
        } else if (ApkMoreMenuOrder.SIGN.equals(actionId)) {
            SignatureKeyDialog.show(context, file, false);
        } else if (ApkMoreMenuOrder.OPT.equals(actionId)) {
            ApkOptimizeDialog.show(context, dialogUtil, uiHelper, Collections.singletonList(file));
        } else if (ApkMoreMenuOrder.AAPT2_OPT.equals(actionId)) {
            Aapt2OptimizeDialog.show(context, uiHelper, file);
        } else if (ApkMoreMenuOrder.DECOMPILE.equals(actionId)) {
            showDecompileOptionsDialog(file, fileName);
        } else if (ApkMoreMenuOrder.JADX_JAVA.equals(actionId)) {
            handleApkToJava(file, fileName);
        } else if (ApkMoreMenuOrder.REFACTOR.equals(actionId)) {
            UiStorePort.Store settings = ServiceLocator.get().uiStore().open(context.getPackageName() + "_preferences");
            boolean forceDeleteOutputPath = settings.getBoolean("flagForce", false);
            boolean cleanMeta = settings.getBoolean("cleanMeta", true);
            boolean fixTypes = settings.getBoolean("fixTypes", true);
            String extension = FilenameUtils.getExtension(fileName);
            File outputFile = new File(file.getParentFile(), extension.isEmpty()
                    ? fileName + "_refactored"
                    : fileName.replaceFirst("(?i)\\." + java.util.regex.Pattern.quote(extension) + "$", "_refactored." + extension));

            final String[] publicXmlPath = {null};
            final String[] mappingPath = {null};
            MaterialAlertDialogBuilder builder = dialogUtil.getDialogBuilder();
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

            MaterialButton publicXmlInputView = new MaterialButton(
                    dialogContext, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            String publiXmlText = context.rss.getString(R.string.public_xml);
            publicXmlInputView.setText(publiXmlText);
            publicXmlInputView.setOnClickListener(v5 -> {
                FilePickerDialog.Properties properties = new FilePickerDialog.Properties();
                properties.selection_mode = FilePickerDialog.SINGLE_MODE;
                properties.selection_type = FilePickerDialog.FILE_SELECT;
                properties.root = new File(Environment.getExternalStorageDirectory().getPath());
                properties.offset = new File(Environment.getExternalStorageDirectory().getPath());
                properties.preferenceKey = "public_xml";
                properties.extensions = new String[]{"xml"};
                FilePickerDialog fpd = new FilePickerDialog(context, properties);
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

            MaterialButton mappingInputView = new MaterialButton(
                    dialogContext, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            String mappingPickText = context.getString(R.string.resguard_mapping_pick);
            mappingInputView.setText(mappingPickText);
            mappingInputView.setOnClickListener(v5 -> {
                FilePickerDialog.Properties properties = new FilePickerDialog.Properties();
                properties.selection_mode = FilePickerDialog.SINGLE_MODE;
                properties.selection_type = FilePickerDialog.FILE_SELECT;
                properties.root = new File(Environment.getExternalStorageDirectory().getPath());
                properties.offset = new File(Environment.getExternalStorageDirectory().getPath());
                properties.preferenceKey = "resguard_mapping";
                properties.extensions = new String[]{"txt"};
                FilePickerDialog fpd = new FilePickerDialog(context, properties);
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
                    context.rss.getString(R.string.clean_meta), cleanMeta,
                    isChecked2 -> settings.edit().putBoolean("cleanMeta", isChecked2).apply());
            MaterialSwitch fixTypesSwitch = MpFields.switchControl(dialogContext,
                    context.getString(R.string.fix_types), fixTypes,
                    isChecked2 -> settings.edit().putBoolean("fixTypes", isChecked2).apply());
            MaterialSwitch forceSwitch = MpFields.switchControl(dialogContext,
                    context.rss.getString(R.string.force_delete_output_path), forceDeleteOutputPath,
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
                        if (onRefactorOk(settings, obfuscateMode, restoreMode, prefixInput,
                                mappingPath, publicXmlPath, file, outputFile, fileName)) {
                            ad.dismiss();
                        }
                    }));
            dialogUtil.styleAlertDialog(ad);
        } else if (ApkMoreMenuOrder.PROTECT.equals(actionId)) {
            ApkProtectDialog.show(context, dialogUtil, uiHelper, file);
        } else if (ApkMoreMenuOrder.CLONE.equals(actionId)) {
            MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
            android.content.Context dialogContext = builder.getContext();
            View ll = BaseDialog.inflate(dialogContext, R.layout.dialog_clone);
            applyBodyChrome(ll);
            TextView pkgNameView = ll.findViewById(R.id.package_name_input);
            String pkgNameFromApk = overlay.getPackageNameFromApk(filePath);
            pkgNameView.setText(ServiceLocator.get().apkToolsClone().suggestClonedPackageName(pkgNameFromApk));
            final boolean[] sign = new boolean[1];
            UiStorePort.Store settings = ServiceLocator.get().uiStore().open(context.getPackageName() + "_preferences");
            CheckBox autosign = ll.findViewById(R.id.autosign);
            autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
            autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
            ll.findViewById(R.id.sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());
            AlertDialog cloneDialog = builder.setView(KeyboardUtil.boundedScroll(dialogContext, ll))
                    .setNegativeButton(context.rss.getString(android.R.string.cancel), null)
                    .setPositiveButton(context.rss.getString(R.string.clone), null)
                    .create();
            cloneDialog.setOnShowListener(ignored -> cloneDialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(v -> {
                        String pkgNameInput = pkgNameView.getText().toString().trim();
                        if (!ServiceLocator.get().apkToolsClone().isValidPackageName(pkgNameInput)
                                || pkgNameInput.equals(pkgNameFromApk)) {
                            MpFeedback.show(context, context.getString(R.string.invalid_pkg_name),
                                    context.findViewById(R.id.bottomBar));
                            return;
                        }
                        SignWrapper[] wrapper = new SignWrapper[1];
                        Runnable doClone = () -> {
                            ProgressManager pm = new ProgressManager(context, false)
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
                                    produced = ServiceLocator.get().apkToolsClone().cloneApk(file, pkgNameInput,
                                            new io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress() {
                                                @Override public void onMessage(String message) {
                                                    logger.logMessage(message);
                                                }
                                                @Override public void update(long done, long total) {
                                                    pm.control().checkpoint();
                                                    pm.setScaledProgress((int) done, (int) total, 0, sign[0] ? 75 : 100);
                                                }
                                            });
                                    pm.control().checkpoint();
                                    pm.setProgress(sign[0] ? 75 : 100, 100);
                                    final File cloned = produced;
                                    if (sign[0]) {
                                        wrapper[0].signApk(cloned, pm, 75, 100);
                                    }
                                    AppExecutors.runOnUiIfAlive(context, () -> {
                                        MpFeedback.show(context, context.getString(R.string.saved) + " " + cloned.getName(),
                                                context.findViewById(R.id.bottomBar));
                                        context.refreshAllPanes();
                                    });
                                } catch (OutOfMemoryError oom) {
                                    //noinspection ResultOfMethodCallIgnored
                                    produced.delete();
                                    System.gc();
                                    AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(
                                            new OutOfMemoryError(context.getString(R.string.out_of_memory_operation))));
                                } catch (Exception e) {
                                    if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                        //noinspection ResultOfMethodCallIgnored
                                        produced.delete();
                                        AppExecutors.runOnUiIfAlive(context, () -> feedback(context.getString(R.string.cancelled)));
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
                        };
                        if (sign[0]) SignWrapper.requireAuth(context, sw -> {
                            wrapper[0] = sw;
                            doClone.run();
                        }); else doClone.run();
                        cloneDialog.dismiss();
                    }));
            DialogUtil.keepButtonsHorizontal(cloneDialog);
            KeyboardUtil.resizeForIme(cloneDialog);
            cloneDialog.show();
            applyChrome(cloneDialog);
        } else if (ApkMoreMenuOrder.ADD_TOAST.equals(actionId)) {
            overlay.showAddToastDialog(file, filePath);
        } else if (ApkMoreMenuOrder.REMOVE_TOASTS.equals(actionId)) {
            overlay.showRemoveAllToastsDialog(file);
        } else if (ApkMoreMenuOrder.LOG_INJECT.equals(actionId)) {
            LogInjectionDialog.show(context, file);
        } else if (ApkMoreMenuOrder.SIG_HEALTH.equals(actionId)) {
            signatures.showSignatureHealthDialog(file);
        } else if (ApkMoreMenuOrder.MANIFEST_TOGGLES.equals(actionId)) {
            manifestEditor.showManifestTogglesDialog(file);
        } else if (ApkMoreMenuOrder.HARDEN.equals(actionId)) {
            HardeningDialog.show(context, file, () -> {
                try { context.refreshAllPanes(); } catch (Exception ignored) {}
            });
        } else if (ApkMoreMenuOrder.PERMISSIONS.equals(actionId)) {
            manifestEditor.showPermissionsDialog(file);
        } else if (ApkMoreMenuOrder.XPOSED_PATCH.equals(actionId)) {
            XposedPatcherLauncher.open(context, dialogUtil, pane1, file, fileName);
        } else if (ApkMoreMenuOrder.MULTIPLEX.equals(actionId)) {
            showMultiplexDialog(file, fileName);
        } else if (ApkMoreMenuOrder.IL2CPP.equals(actionId)) {
            showIl2CppDumpDialog(file, fileName);
        } else if (ApkMoreMenuOrder.FLUTTER.equals(actionId)) {
            FlutterToolsDialog.showForApk(context, file, fileName);
        } else if (ApkMoreMenuOrder.FRIDA.equals(actionId)) {
            FridaGadgetDialog.showForApk(context, file, fileName);
        } else if (ApkMoreMenuOrder.PATCH_LIBS.equals(actionId)) {
            showLibPatcherDialog(file, fileName);
        } else if (ApkMoreMenuOrder.JIAGU.equals(actionId)) {
            JiaguUnpackDialog.show(context, file);
        } else if (ApkMoreMenuOrder.PRIVACY.equals(actionId)) {
            PrivacyAuditDialog.showForApk(context, file, fileName);
        } else {
            // Check plugin APK actions
            for (ApkMoreAction ext : ExtensionRegistry.apkActions()) {
                if (ext != null && actionId.equals(ext.id())) {
                    try {
                        ext.run(new ApkJob(context, file, fileName, filePath));
                    } catch (Exception ignored) {
                    }
                    return;
                }
            }
            // Check external APK actions
            List<ExternalActions.Entry> externalApk = ExternalActions.apkEntries(context);
            for (ExternalActions.Entry found : externalApk) {
                if (found != null && actionId.equals(found.id)) {
                    try {
                        File stageDir = new File(context.getCacheDir(), "apk_plugin_stage");
                        if (!stageDir.exists()) stageDir.mkdirs();
                        File staged = File.createTempFile("apk-", ".apk", stageDir);
                        try (InputStream in = new FileInputStream(file);
                             FileOutputStream out = new FileOutputStream(staged)) {
                            byte[] buf = new byte[65536];
                            int n;
                            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                        }
                        Uri apkUri = FileProvider.getUriForFile(
                                context, context.getPackageName() + ".provider", staged);
                        // Shared builder picks the entry's own public action
                        // (generic hook or legacy APK action) plus plugin/hook/
                        // contract and theme extras. The staged copy URI rides
                        // in data + ClipData; the read+write intent flags carry
                        // the Activity-lifetime grant, so no persistent
                        // grantUriPermission call is made. The plugin rewrites
                        // the same URI in place and the host copies the result.
                        Intent extIntent = ExternalActions.intent(context, found,
                                PluginContracts.ACTION_APK);
                        extIntent.setDataAndType(apkUri, "application/vnd.android.package-archive");
                        extIntent.setClipData(ClipData.newRawUri(
                                "apk_plugin_stage", apkUri));
                        extIntent.putExtra(PluginContracts.EXTRA_APK_NAME,
                                fileName);
                        extIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                        PluginTrust.ensureTrusted(
                                context, found.plugin, () -> {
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
                                                PluginThemeRequests.handle(context, found, data);
                                                String outName = ServiceLocator.get().apkToolsMoreMenu()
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
                                                msg = ServiceLocator.get().apkToolsMoreMenu().boundedPluginMessage(msg);
                                                if (selectedSign[0]) {
                                                    final String m = msg;
                                                    File finalOutFile = outFile;
                                                    SignWrapper.requireAuth(context, sw -> {
                                                        ProgressManager pm = new ProgressManager(context, false)
                                                                .setOperation(R.string.signing_card)
                                                                .setFile(finalOutFile.getName())
                                                                .setText(context.rss.getString(R.string.signing, finalOutFile.getName()))
                                                                .setCancellable(true)
                                                                .setHideable(false)
                                                                .show();
                                                        Future<?> future = AppExecutors.io().submit(() -> {
                                                            try {
                                                                sw.signApk(finalOutFile, pm, 0, 100);
                                                                AppExecutors.runOnUiIfAlive(context, () -> feedback(m));
                                                            } catch (Exception e) {
                                                                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                                                    AppExecutors.runOnUiIfAlive(context,
                                                                            () -> feedback(context.rss.getString(R.string.cancelled)));
                                                                } else {
                                                                    AppExecutors.runOnUiIfAlive(context,
                                                                            () -> new ErrorUtil(context).showError(e));
                                                                }
                                                            } finally {
                                                                pm.onFinished();
                                                                pm.dismiss();
                                                                AppExecutors.runOnUiIfAlive(context, context::refreshAllPanes);
                                                            }
                                                        });
                                                        pm.bindFuture(future);
                                                    }, () -> AppExecutors.runOnUiIfAlive(context, context::refreshAllPanes));
                                                } else {
                                                    feedback(msg);
                                                    context.refreshAllPanes();
                                                }
                                            }
                                        } catch (Exception e) {
                                            if (outFile != null) {
                                                try { outFile.delete(); } catch (Exception ignored) {
                                                }
                                            }
                                            new ErrorUtil(context).showError(e);
                                        } finally {
                                            try { staged.delete(); } catch (Exception ignored) {
                                            }
                                        }
                                    };
                                    if (choiceLabels.isEmpty() && !offerSign) {
                                        context.launchExternalApk(extIntent, runPlugin);
                                    } else {
                                        LinearLayout box = new LinearLayout(context);
                                        box.setOrientation(LinearLayout.VERTICAL);
                                        int pad = (int) (16 * context.getResources().getDisplayMetrics().density);
                                        box.setPadding(pad, pad, pad, pad);
                                        RadioGroup group = new RadioGroup(context);
                                        for (int i = 0; i < choiceLabels.size(); i++) {
                                            RadioButton rb = new RadioButton(context);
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
                                        CheckBox signing = new CheckBox(context);
                                        signing.setText(R.string.auto_sign);
                                        signing.setChecked(selectedSign[0]);
                                        signing.setOnCheckedChangeListener((bv, v) -> selectedSign[0] = v);
                                        box.addView(signing);
                                        applyBodyChrome(box);
                                        applyChrome(DialogUtil.showHorizontal(BaseDialog.builder(context)
                                                .setTitle(found.plugin.label != null ? String.valueOf(found.plugin.label) : found.title)
                                                .setView(box)
                                                .setOnCancelListener(d -> { try { staged.delete(); } catch (Exception ignored) {} })
                                                .setNegativeButton(android.R.string.cancel,
                                                        (d, w) -> { try { staged.delete(); } catch (Exception ignored) {} })
                                                .setPositiveButton(android.R.string.ok, (d, w) -> {
                                                    int ch = selectedChoice[0];
                                                    if (ch >= 0 && ch < choiceIds.size()) extIntent.putExtra("method", choiceIds.get(ch));
                                                    extIntent.putExtra("sign", selectedSign[0]);
                                                    context.launchExternalApk(extIntent, runPlugin);
                                                })));
                                    }
                                }, () -> { try { staged.delete(); } catch (Exception ignored) {} });
                    } catch (Exception e2) {
                        try {
                            feedback(context.getString(R.string.apk_cannot_share_with_plugin));
                        } catch (Exception ignored) {
                        }
                    }
                    return;
                }
            }
        }
    }


    public void handleApkToJava(File file, String fileName) {
        String baseName = fileName.replaceFirst("\\.[^.]+$", "");
        io.github.abdurazaaqmohammed.re.api.ReGateway reGateway = io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway();
        io.github.abdurazaaqmohammed.re.api.ReGateway.DexPreExtractHandle session = reGateway.preExtractAllDex(context, file, false);
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.decompile)
                .setText(context.getString(R.string.loading))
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
                    AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(session.error()));
                    return;
                }
                List<File> dexFiles = new ArrayList<>();
                ArrayList<String> dexPaths = new ArrayList<>();
                try {
                    List<String> names = ServiceLocator.get().apkToolsDexPatch().listDexEntries(file);
                    for (String name : names) {
                        File f = new File(session.outputDir(), name);
                        dexFiles.add(f);
                        dexPaths.add(f.getAbsolutePath());
                    }
                } catch (Exception e) {
                    AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(e));
                    return;
                }

                if (dexFiles.isEmpty()) {
                    AppExecutors.runOnUiIfAlive(context, () -> feedback(context.getString(R.string.no_files_found)));
                    return;
                }

                if (pm.isCancelling()) return;
                AppExecutors.runOnUiIfAlive(context, () -> JadxDecompileHelper.promptDecompileAction(
                        context, dexFiles, file, baseName,
                        () -> {
                            io.github.abdurazaaqmohammed.re.api.DexToolsFacade dexTools = io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway()
                                    .newDexTools(context, context, pane1, null);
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

    public void showDecompileOptionsDialog(File file, String fileName) {
        ApkInfoDetailDialogHelper.showDecompileOptionsDialog(this, file, fileName);
    }

    /**
     * Downloads the pinned framework archive under a controllable progress
     * dialog, then runs {@code onDownloaded} back on the UI thread (the
     * decompile action). Cancelling the download just abandons the flow;
     * any other failure shows the framework download error and does not
     * proceed.
     */
    void downloadFrameworksThen(Runnable onDownloaded) {
        ProgressManager pm = new ProgressManager(context, false).setControllable(true).show();
        pm.setText(context.getString(R.string.framework_download_title));
        pm.setBytes(0, FrameworkExtractor.ZIP_SIZE);
        FrameworkExtractor.Progress progress = new FrameworkExtractor.Progress() {
            @Override
            public void update(long done, long total) {
                pm.setBytes(done, total);
            }

            @Override
            public void checkpoint() {
                pm.control().checkpoint();
            }
        };
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                FrameworkExtractor.downloadFrameworks(context, progress);
                AppExecutors.runOnUiIfAlive(context, onDownloaded);
            } catch (Exception e) {
                boolean cancelled = pm.isCancelling()
                        || e instanceof InterruptedIOException
                        || TransferCancelledException.isCancellation(e);
                if (cancelled) return;
                AppExecutors.runOnUiIfAlive(context, () -> applyChrome(DialogUtil.showHorizontal(BaseDialog.builder(context)
                        .setTitle(R.string.framework_download_title)
                        .setMessage(R.string.framework_download_failed)
                        .setPositiveButton(android.R.string.ok, null))));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    /** Upper bound for plugin-supplied result text shown to the user. */
    public static final int MAX_PLUGIN_MESSAGE_CHARS = 512;

    /** Plugin-supplied result text is clamped before any UI display. */
    public static String boundedPluginMessage(String message) {
        if (message == null) return "";
        try {
            if (message.length() > MAX_PLUGIN_MESSAGE_CHARS) {
                return message.substring(0, MAX_PLUGIN_MESSAGE_CHARS);
            }
        } catch (Exception ignored) {
        }
        return message;
    }

    @SuppressLint("RequestInstallPackagesPolicy")
    public void showApkInfoDialog(File file, String fileName) {
        showApkInfoDialog(file, fileName, false);
    }

    @SuppressLint("RequestInstallPackagesPolicy")
    public void showApkInfoDialog(File file, String fileName, boolean isApksSplit) {
        String filePath = file.getPath();
        MaterialAlertDialogBuilder adBuilder = dialogUtil.getDialogBuilder();
        View display = BaseDialog.inflate(adBuilder.getContext(), R.layout.dialog_apk_info);
        ImageView apkIcon = display.findViewById(R.id.apkIcon);
        TextView apkTitle = display.findViewById(R.id.apkTitle);
        TextView apkVersionName = display.findViewById(R.id.apkVersionName);
        TextView verCode = display.findViewById(R.id.verCode);
        TextView pkgName = display.findViewById(R.id.pkgName);
        TextView signaturesInApk = display.findViewById(R.id.signaturesInApk);
        TextView protectedDisplay = display.findViewById(R.id.protectedDisplay);
        TextView fileSize = display.findViewById(R.id.fileSize);
        TextView apkTargetSdk = display.findViewById(R.id.apkTargetSdk);
        TextView apkMinSdk = display.findViewById(R.id.apkMinSdk);
        TextView apkInstalled = display.findViewById(R.id.apkInstalled);
        apkIcon.setImageDrawable(FileIconLoader.getCachedApkIcon());
        apkTitle.setText(R.string.loading);
        apkVersionName.setText(R.string.loading);
        verCode.setText(R.string.loading);
        pkgName.setText(R.string.loading);
        signaturesInApk.setText(R.string.loading);
        protectedDisplay.setText(R.string.loading);


        adBuilder.setView(display);

        AlertDialog ad = adBuilder.create();
        setupPermissionsSection(display, ad, filePath);

        MaterialButton moreBtn = display.findViewById(R.id.apkDialogMore);
        MaterialButton installBtn = display.findViewById(R.id.apkDialogInstall);
        MaterialButton viewBtn = display.findViewById(R.id.apkDialogView);
        moreBtn.setOnClickListener(v -> {
            ad.dismiss();
            showApkMoreDialog(file, fileName, filePath, pane1);
        });
        installBtn.setOnClickListener(v -> {
            ad.dismiss();
            InstallUtil.installApkWithDialog(context, file);
        });
        viewBtn.setOnClickListener(v -> {
            ad.dismiss();
            openZipFile(file);
        });

        dialogUtil.styleAlertDialog(ad);
        LinearLayout rootInfoSection = display.findViewById(R.id.rootInfoSection);
        LinearLayout rootInfoHeader = display.findViewById(R.id.rootInfoHeader);
        ImageView rootInfoChevron = display.findViewById(R.id.rootInfoChevron);
        LinearLayout rootInfoContent = display.findViewById(R.id.rootInfoContent);
        final boolean[] rootInfoLoaded = {false};

        boolean elevatedFileOps = PrivilegeManager.Files.fileOpsOn(context);
        if (elevatedFileOps) {
            rootInfoSection.setVisibility(View.VISIBLE);
            rootInfoHeader.setOnClickListener(v -> {
                if (rootInfoContent.getVisibility() == View.VISIBLE) {
                    rootInfoContent.setVisibility(View.GONE);
                    rootInfoChevron.animate().rotation(0f).start();
                    return;
                }
                rootInfoContent.setVisibility(View.VISIBLE);
                rootInfoChevron.animate().rotation(180f).start();
                if (rootInfoLoaded[0]) return;
                rootInfoLoaded[0] = true;
                rootInfoContent.removeAllViews();
                TextView loading = new TextView(context);
                loading.setText(R.string.loading);
                loading.setTextSize(12);
                loading.setPadding(0, dp(4), 0, dp(4));
                rootInfoContent.addView(loading);
                AppExecutors.io().execute(() -> {
                    // Capture the package name on the UI thread first — posting
                    // then sleeping races the APK-info loader below that fills
                    // pkgName, so the old code read "" and bailed out early.
                    final String[] pkgHolder = new String[1];
                    try {
                        AppExecutors.runOnUiIfAlive(context, () -> {
                            CharSequence t = pkgName.getText();
                            String s = t == null ? "" : t.toString().trim();
                            // Wait until the APK-info loader fills pkgName
                            // (it starts as R.string.loading) instead of
                            // giving up with "No root info available".
                            if (!s.isEmpty()
                                    && !s.equals(context.getString(R.string.loading))) {
                                synchronized (pkgHolder) {
                                    pkgHolder[0] = s;
                                    pkgHolder.notifyAll();
                                }
                            }
                        });
                    } catch (Exception ignored) {}
                    String pkgNameStr = null;
                    synchronized (pkgHolder) {
                        for (int i = 0; i < 100 && pkgHolder[0] == null; i++) {
                            try { pkgHolder.wait(100); } catch (InterruptedException ignored) {}
                            try {
                                final String[] retry = new String[1];
                                AppExecutors.runOnUiIfAlive(context, () -> {
                                    CharSequence t = pkgName.getText();
                                    String s = t == null ? "" : t.toString().trim();
                                    if (!s.isEmpty()
                                            && !s.equals(context.getString(R.string.loading))) {
                                        retry[0] = s;
                                    }
                                });
                                // Give the posted runnable a moment to run.
                                try { Thread.sleep(60); } catch (InterruptedException ignored) {}
                                if (retry[0] != null) {
                                    pkgHolder[0] = retry[0];
                                    break;
                                }
                            } catch (Exception ignored) {}
                        }
                        pkgNameStr = pkgHolder[0];
                    }
                    // Fall back to parsing the APK itself so root info still
                    // loads even if the main APK-info thread hasn't finished.
                    if (TextUtils.isEmpty(pkgNameStr)) {
                        try {
                            PackageInfo pi = context.getPackageManager()
                                    .getPackageArchiveInfo(filePath, 0);
                            if (pi != null) pkgNameStr = pi.packageName;
                        } catch (Exception ignored) {}
                    }
                    if (TextUtils.isEmpty(pkgNameStr)) {
                        AppExecutors.runOnUiIfAlive(context, () -> {
                            rootInfoContent.removeAllViews();
                            TextView empty = new TextView(context);
                            empty.setText(R.string.no_root_info_available);
                            empty.setTextSize(12);
                            empty.setPadding(0, dp(4), 0, dp(4));
                            rootInfoContent.addView(empty);
                        });
                        return;
                    }
                    final String resolvedPkg = pkgNameStr;
                    String uid = PrivilegeManager.Root.getAppUid(context, resolvedPkg);
                    List<String> apkPaths = PrivilegeManager.Root.getAppApkPaths(context, resolvedPkg);
                    List<String> dataDirs = PrivilegeManager.Root.getAppDataDirs(context, resolvedPkg);
                    // pm path lists base APK first, then splits — show only
                    // the base path to avoid duplicate-looking rows.
                    final String baseApkPath = (apkPaths != null && !apkPaths.isEmpty())
                            ? apkPaths.get(0) : null;
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        rootInfoContent.removeAllViews();
                        if (!TextUtils.isEmpty(uid)) addRootInfoRow(rootInfoContent, "UID", uid, null, ad);
                        if (!TextUtils.isEmpty(baseApkPath)) addRootInfoRow(rootInfoContent, "APK Path", baseApkPath, baseApkPath, ad);
                        for (String dir : dataDirs) {
                            String label = dir.contains("/data/data/")
                                    || dir.contains("/data/user")
                                    || dir.contains("/data/user_de/") ? "Data Dir" : "External Data Dir";
                            addRootInfoRow(rootInfoContent, label, dir, dir, ad);
                        }
                        if (rootInfoContent.getChildCount() == 0) {
                            TextView empty = new TextView(context);
                            empty.setText(R.string.no_root_info_available);
                            empty.setTextSize(12);
                            empty.setPadding(0, dp(4), 0, dp(4));
                            rootInfoContent.addView(empty);
                        }
                    });
                });
            });
        }

        ad.show();
        if (isApksSplit) {
            installBtn.setEnabled(false);
            installBtn.setAlpha(0.4f);
            moreBtn.setEnabled(false);
            moreBtn.setAlpha(0.4f);
        }

        // Basic rows are published first; heavier extractors publish independently.
        // Identity changes (APK replaced while the dialog is open) cancel stale writes.
        final String[] appMeta = new String[]{"", ""}; // [0]: label, [1]: version+code
        final boolean[] sigClickable = {false};
        final ApkInfoLoader loader = new ApkInfoLoader(context, file, new ApkInfoLoader.Listener() {
            @Override
            public void onBasic(ApkInfoLoader.Basic basic) {
                final io.github.abdurazaaqmohammed.domain.apk.tools.ApkInfoQuery infoQuery =
                        ServiceLocator.get().apkToolsInfoQuery();
                long candVerCode = basic.versionCode;
                // Installed-package state is live and must be read on every open.
                PackageInfo installed = null;
                try {
                    installed = context.getPackageManager().getPackageInfo(basic.packageName, 0);
                } catch (Exception ignored) { }
                final SpannableStringBuilder comparison = new SpannableStringBuilder();
                if (installed == null) {
                    comparison.append(context.getString(R.string.not_installed));
                } else {
                    String instVerName = installed.versionName == null ? "" : installed.versionName;
                    long instVerCode = ApkInfoUtil.getVersionCode(installed);
                    comparison.append(instVerName).append(" (").append(String.valueOf(instVerCode)).append(")");
                    if (instVerCode > candVerCode) {
                        int start = comparison.length();
                        comparison.append(" (").append(context.getString(R.string.downgrade)).append(")");
                        comparison.setSpan(new ForegroundColorSpan(0xFFFF4444), start,
                                comparison.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else if (candVerCode > instVerCode) {
                        int start = comparison.length();
                        comparison.append(" (").append(context.getString(R.string.upgrade)).append(")");
                        comparison.setSpan(new ForegroundColorSpan(0xFF4CAF50), start,
                                comparison.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
                final String finalVerName = (TextUtils.isEmpty(basic.versionName)
                        ? context.getString(R.string.version_name_unset) : basic.versionName)
                        + (basic.versionCode > 0 ? " (" + basic.versionCode + ")" : "");
                final CharSequence finalComparison = comparison;
                appMeta[0] = basic.label;
                appMeta[1] = finalVerName;
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!ad.isShowing()) return;
                    if (basic.icon != null) apkIcon.setImageDrawable(basic.icon);
                    apkTitle.setText(basic.label);
                    apkVersionName.setText(finalVerName);
                    verCode.setText(basic.versionCode > 0 ? String.valueOf(basic.versionCode) : "—");
                    pkgName.setText(basic.packageName);
                    // Entry count arrives separately; show only the size until
                    // onEntries supplies the real count (avoid a misleading 0).
                    fileSize.setText(Formatter.formatFileSize(context, file.length()));
                    int target = basic.targetSdk;
                    apkTargetSdk.setText(target <= 0 ? context.getString(R.string.unknown_sdk)
                            : infoQuery.androidVersionName(target));
                    int min = basic.minSdk;
                    apkMinSdk.setText(min < 0 ? context.getString(R.string.unknown_sdk)
                            : infoQuery.androidVersionName(min));
                    apkInstalled.setText(finalComparison);
                });
            }

            @Override
            public void onEntries(int entryCount) {
                final String sizeText = context.getString(R.string.fs_entries,
                        Formatter.formatFileSize(context, file.length()), entryCount);
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!ad.isShowing()) return;
                    fileSize.setText(sizeText);
                });
            }

            @Override
            public void onSignature(String label, boolean analyzed, String certSha256, boolean clickable) {
                sigClickable[0] = analyzed && clickable;
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!ad.isShowing()) return;
                    signaturesInApk.setText(analyzed ? label : context.rss.getString(android.R.string.unknownName));
                });
            }

            @Override
            public void onProtection(boolean protectedApk, String summary) {
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!ad.isShowing()) return;
                    protectedDisplay.setText(protectedApk ? "⚠️ " + summary
                            : context.getString(R.string.protection_not_found));
                    protectedDisplay.setTextColor(protectedApk ? 0xFFFF9800
                            : MaterialColors.getColor(protectedDisplay, android.R.attr.textColorPrimary));
                });
            }

            @Override
            public void onNative(boolean il2cpp, boolean nativeLibs, boolean flutter) {
                // Loader publishes from a pool thread; mirror the other rows and
                // touch dialog/scan state on the main thread only.
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!ad.isShowing()) return;
                    setNativeScan(file, new boolean[]{il2cpp, nativeLibs, flutter});
                });
            }

            @Override
            public void onInvalid() {
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!ad.isShowing()) return;
                    ad.dismiss();
                    try {
                        Uri uri = FileProvider.getUriForFile(context, "io.github.abdurazaaqmohammed.MPManager.provider", file);
                        context.startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW)
                                .setDataAndType(uri, context.getContentResolver().getType(uri))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Open " + fileName));
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                });
            }
        });
        ad.setOnDismissListener(d -> loader.cancel());

        signaturesInApk.setOnClickListener(v -> {
            if (sigClickable[0]) {
                ad.dismiss();
                SignatureInfoDialog.show(context, dialogUtil, file);
            }
        });
        View.OnLongClickListener lcl = v -> {
            if (v instanceof TextView tv) CopyUtil.copyToClipboard(ad, tv.getText());
            return true;
        };
        apkIcon.setOnLongClickListener(v -> {
            exportApkIconZip(file, appMeta[0], appMeta[1]);
            return true;
        });
        signaturesInApk.setOnLongClickListener(lcl);
        protectedDisplay.setOnLongClickListener(lcl);
        pkgName.setOnLongClickListener(lcl);
        apkTitle.setOnLongClickListener(lcl);
        apkVersionName.setOnLongClickListener(lcl);
        verCode.setOnLongClickListener(lcl);
        fileSize.setOnLongClickListener(lcl);
        apkTargetSdk.setOnLongClickListener(lcl);
        apkMinSdk.setOnLongClickListener(lcl);
        apkInstalled.setOnLongClickListener(lcl);
        loader.start();
    }

    private void openZipFile(File file) {
        context.loadZipFolderInPane(file, "", pane1, true);
    }

    private void addRootInfoRow(LinearLayout parent, String label, String value, String tapPath, AlertDialog ad) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(11);
        labelView.setTextColor(MaterialColors.getColor(labelView, com.google.android.material.R.attr.colorOnSurfaceVariant));
        row.addView(labelView);

        TextView valueView = new TextView(context);
        valueView.setText(value);
        valueView.setTextSize(12);
        valueView.setTypeface(Typeface.MONOSPACE);
        valueView.setMaxLines(2);
        valueView.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(valueView);

        if (tapPath != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                ad.dismiss();
                // Mirror root folder navigation from the main file manager:
                // plain File.exists() is false for /data/data on Android even
                // with root, so check via AccessManager (root/Shizuku) first.
                boolean exists = false;
                boolean isFile = false;
                try {
                    exists = PrivilegeManager.Files.exists(context, tapPath)
                            || new File(tapPath).exists();
                } catch (Exception ignored) {}
                if (!exists) {
                    feedback(context.getString(R.string.apk_path_not_accessible, tapPath));
                    return;
                }
                try {
                    // PrivilegeManager.Files routes through the active backend
                    // (Shizuku or root) and falls back to plain File checks.
                    isFile = PrivilegeManager.Files.isFile(context, tapPath);
                } catch (Exception ignored) {
                    isFile = new File(tapPath).isFile();
                }
                File target = isFile ? new File(tapPath).getParentFile() : new File(tapPath);
                if (target != null) {
                    context.loadFolderInPane(target, pane1);

                }
            });
        }

        parent.addView(row);
    }

    int dp(int dp) {
        return (int) (dp * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    private void exportApkIconZip(File apkFile, String appName, String versionName) {
        ApkInfoSecondaryDialogHelper.exportApkIconZip(this, apkFile, appName, versionName);
    }

    private void setupPermissionsSection(View display, AlertDialog ad, String filePath) {
        ApkInfoSecondaryDialogHelper.setupPermissionsSection(this, display, ad, filePath);
    }

    private static File mappingFileFor(@NonNull File output) {
        File parent = output.getParentFile();
        return parent != null
                ? new File(parent, output.getName() + ".mapping.txt")
                : new File(output.getAbsolutePath() + ".mapping.txt");
    }

    private static Path newResGuardTempFile(@NonNull File target, @NonNull String kind) throws IOException {
        File parent = target.getCanonicalFile().getParentFile();
        if (parent == null) parent = new File(".");
        if (!parent.exists() && !parent.mkdirs()) {
            throw new IOException("Failed to create output directory: " + parent);
        }
        String prefix = target.getName() + "." + kind + ".";
        if (prefix.length() < 3) prefix = (prefix + "___").substring(0, 3);
        return Files.createTempFile(parent.toPath(), prefix, ".tmp");
    }

    /** Writes the mapping to a staged temp file (fsynced); the final mapping is untouched. */
    static Path writeResGuardMappingTemp(@NonNull File mappingFile,
                                         @NonNull String mappingText) throws IOException {
        Path temp = newResGuardTempFile(mappingFile, "mapping");
        try (FileOutputStream out = new FileOutputStream(temp.toFile())) {
            out.write(mappingText.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.getFD().sync();
        } catch (IOException | RuntimeException e) {
            deleteResGuardQuietly(temp);
            throw e;
        }
        return temp;
    }

    /**
     * Commits a staged APK temp and mapping temp pair to their final paths. Existing
     * finals are moved aside first and restored if either move fails; the mapping is
     * committed before the APK so the recovery artefact appears first. On failure the
     * staged temps are removed and the previous finals (if any) are preserved.
     */
    static void commitResGuardPair(@NonNull Path apkTemp, @NonNull File output,
                                   @NonNull Path mappingTemp, @NonNull File mappingFile,
                                   boolean force) throws IOException {
        Path outputPath = output.getCanonicalFile().toPath();
        Path mappingPath = mappingFile.getCanonicalFile().toPath();
        Path apkBackup = null;
        Path mappingBackup = null;
        boolean apkCommitted = false;
        boolean mappingCommitted = false;
        try {
            if (Files.exists(outputPath)) {
                if (!Files.isRegularFile(outputPath)) {
                    throw new IOException("Output path exists and is not a file: " + output.getName());
                }
                if (!force) throw new IOException("Output already exists: " + output.getName());
                apkBackup = backupResGuardSibling(outputPath);
                moveResGuardAtomically(outputPath, apkBackup);
            }
            if (Files.exists(mappingPath)) {
                if (!Files.isRegularFile(mappingPath)) {
                    throw new IOException("Mapping path exists and is not a file: " + mappingFile.getName());
                }
                if (!force) throw new IOException("Mapping already exists: " + mappingFile.getName());
                mappingBackup = backupResGuardSibling(mappingPath);
                moveResGuardAtomically(mappingPath, mappingBackup);
            }
            moveResGuardAtomically(mappingTemp, mappingPath);
            mappingCommitted = true;
            moveResGuardAtomically(apkTemp, outputPath);
            apkCommitted = true;
            deleteResGuardQuietly(apkBackup);
            deleteResGuardQuietly(mappingBackup);
        } catch (IOException | RuntimeException e) {
            rollbackResGuard(e, outputPath, apkCommitted, apkBackup);
            rollbackResGuard(e, mappingPath, mappingCommitted, mappingBackup);
            throw e;
        } finally {
            if (!apkCommitted) deleteResGuardQuietly(apkTemp);
            if (!mappingCommitted) deleteResGuardQuietly(mappingTemp);
        }
    }

    /** Single-file counterpart of {@link #commitResGuardPair} for the restore flow. */
    static void commitResGuardFile(@NonNull Path temp, @NonNull File output,
                                   boolean force) throws IOException {
        Path outputPath = output.getCanonicalFile().toPath();
        Path backup = null;
        boolean committed = false;
        try {
            if (Files.exists(outputPath)) {
                if (!Files.isRegularFile(outputPath)) {
                    throw new IOException("Output path exists and is not a file: " + output.getName());
                }
                if (!force) throw new IOException("Output already exists: " + output.getName());
                backup = backupResGuardSibling(outputPath);
                moveResGuardAtomically(outputPath, backup);
            }
            moveResGuardAtomically(temp, outputPath);
            committed = true;
            deleteResGuardQuietly(backup);
        } catch (IOException | RuntimeException e) {
            rollbackResGuard(e, outputPath, committed, backup);
            throw e;
        } finally {
            if (!committed) deleteResGuardQuietly(temp);
        }
    }

    private static void rollbackResGuard(@NonNull Exception failure, @NonNull Path finalPath,
                                         boolean committed, @Nullable Path backup) {
        if (committed) {
            try {
                Files.deleteIfExists(finalPath);
            } catch (IOException rollbackError) {
                failure.addSuppressed(rollbackError);
            }
        }
        if (backup != null && Files.exists(backup)) {
            try {
                moveResGuardAtomically(backup, finalPath);
            } catch (IOException | RuntimeException rollbackError) {
                // The backup sibling is deliberately left in place as a recovery
                // copy if it cannot be moved back.
                failure.addSuppressed(rollbackError);
            }
        }
    }

    @NonNull
    private static Path backupResGuardSibling(@NonNull Path target) {
        Path parent = target.getParent();
        if (parent == null) parent = Paths.get(".");
        Path fileName = target.getFileName();
        String base = fileName != null ? fileName.toString() : "resguard";
        Path candidate;
        do {
            candidate = parent.resolve(base + ".bak-" + UUID.randomUUID());
        } while (Files.exists(candidate));
        return candidate;
    }

    private static void moveResGuardAtomically(@NonNull Path source, @NonNull Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target);
        }
    }

    private static void deleteResGuardQuietly(@Nullable Path path) {
        if (path == null) return;
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }

}
