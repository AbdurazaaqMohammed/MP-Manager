package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.archive.CompressionLevelLabels;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.RunUtil;


import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import com.google.android.material.textfield.TextInputLayout;
import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkBundle;
import com.reandroid.apk.ApkModule;
import com.reandroid.apk.UncompressedFiles;
import com.reandroid.apkeditor.Util;
import com.reandroid.apkeditor.common.AndroidManifestHelper;
import com.reandroid.app.AndroidManifest;
import com.reandroid.archive.ArchiveFile;
import com.reandroid.archive.InputSource;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.archive.block.ApkSignatureBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResValue;
import com.reandroid.arsc.value.ValueType;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.Deflater;

public class MergeUtil {
    public static final String APK_COMPRESS_LEVEL_KEY = "apk_compress_level";
    private static final Pattern SIGNATURE_ENTRY_PATTERN = Pattern.compile(
            "(?i)^META-INF/(?:MANIFEST\\.MF|[^/]+\\.(?:SF|RSA|DSA|EC)|SIG-[^/]+)$");

    private static void feedback(MainActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }


    private static void feedback(MainActivity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    public static CompressionLevel getPreferredCompressionLevel(Context context) {
        try {
            String s = ServiceLocator.get().appSettingsPrefs()
                    .getString(APK_COMPRESS_LEVEL_KEY, CompressionLevel.NORMAL.name());
            return CompressionLevel.valueOf(CompressionLevelLabels.normalizeApkLevel(s));
        } catch (Exception e) {
            return CompressionLevel.NO_COMPRESSION;
        }
    }

    public static int toDeflaterLevel(CompressionLevel level) {
        if (level == null) return Deflater.DEFAULT_COMPRESSION;
        return switch (level) {
            case NO_COMPRESSION -> Deflater.NO_COMPRESSION;
            case FASTEST -> Deflater.BEST_SPEED;
            case FASTER -> 2;
            case FAST -> 3;
            case MEDIUM_FAST -> 4;
            case NORMAL -> Deflater.DEFAULT_COMPRESSION;
            case HIGHER -> 7;
            case MAXIMUM -> 8;
            case PRE_ULTRA, ULTRA -> Deflater.BEST_COMPRESSION;
            default -> Deflater.DEFAULT_COMPRESSION;
        };
    }

    public static ZipParameters newPreferredZipParameters(Context context) {
        CompressionLevel level = getPreferredCompressionLevel(context);
        ZipParameters zp = new ZipParameters();
        zp.setCompressionLevel(level);
        zp.setCompressionMethod(level == CompressionLevel.NO_COMPRESSION
                ? CompressionMethod.STORE : CompressionMethod.DEFLATE);
        return zp;
    }

    public static void applyPreferredCompression(ApkBundle bundle, Context context) {
        try {
            bundle.setCompressionLevel(toDeflaterLevel(getPreferredCompressionLevel(context)));
        } catch (Exception ignored) { }
    }

    public static void applyUltraMergeCompression(ApkModule mergedModule, Context context) {
        applyUltraMergeCompression(mergedModule, context, null);
    }

    /**
     * When ULTRA compression is selected, forces root {@code classes*.dex} (unless the manifest
     * sets {@code android:useEmbeddedDex="true"}) and {@code lib/*.so} entries to DEFLATE level 9
     * while leaving {@code resources.arsc}, {@code AndroidManifest.xml}, {@code assets/}, and
     * {@code res/} entries at their original method. If any {@code lib/*.so} entry is compressed,
     * {@code extractNativeLibs} is forced to {@code true} so Android extracts them cleanly on
     * install. Other levels are left untouched.
     */
    public static void applyUltraMergeCompression(ApkModule mergedModule, Context context, APKLogger logger) {
        if (mergedModule == null || context == null
                || getPreferredCompressionLevel(context) != CompressionLevel.ULTRA) {
            return;
        }
        boolean keepDexUncompressed = isUseEmbeddedDexEnabled(mergedModule);
        if (keepDexUncompressed && logger != null) {
            logger.logMessage("ULTRA: keeping DEX uncompressed (useEmbeddedDex=true)");
        }
        boolean compressedNativeLib = false;
        UncompressedFiles uncompressed = mergedModule.getUncompressedFiles();
        for (InputSource source : mergedModule.getInputSources()) {
            String name = source.getAlias();
            if (name == null) name = source.getName();
            if (name == null) continue;
            boolean isRootDex = !keepDexUncompressed && name.endsWith(".dex") && name.indexOf('/') < 0;
            boolean isNativeLib = name.startsWith("lib/") && name.endsWith(".so");
            if (!isRootDex && !isNativeLib) continue;
            source.setUncompressed(false);
            uncompressed.removePath(source.getName());
            uncompressed.removePath(source.getAlias());
            if (isNativeLib) compressedNativeLib = true;
        }
        if (compressedNativeLib) {
            try {
                mergedModule.setExtractNativeLibs(true);
                if (logger != null) {
                    logger.logMessage(context.getString(R.string.logger_extract_native_libs, "true (ULTRA)"));
                }
            } catch (Exception ignored) { }
        }
        mergedModule.setCompressionLevel(Deflater.BEST_COMPRESSION);
    }

    private static boolean isUseEmbeddedDexEnabled(ApkModule module) {
        try {
            if (!module.hasAndroidManifest()) return false;
            AndroidManifestBlock manifest = module.getAndroidManifest();
            ResXmlElement app = manifest != null ? manifest.getApplicationElement() : null;
            ResXmlAttribute attr = app != null ? app.searchAttributeByResourceId(0x0101059E) : null;
            return attr != null && attr.getValueType() == ValueType.BOOLEAN && attr.getValueAsBoolean();
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * Restores the base split's original signature block and signature metadata entries on a
     * merged module when auto-sign is disabled (matching pre-46462e338 AntiSplit behavior).
     * Call while {@code bundle} is still open so copied {@link InputSource} entries stay readable.
     */
    public static void preserveOriginalSignatures(ApkBundle bundle, ApkModule mergedModule) {
        if (bundle == null || mergedModule == null) return;
        ApkModule base = bundle.getBaseModule();
        if (base == null) {
            int maxChunkSize = -1;
            for (ApkModule module : bundle.getApkModuleList()) {
                if (module == null || !module.hasTableBlock()) continue;
                int size = module.getTableBlock().getHeaderBlock().getChunkSize();
                if (base == null || size > maxChunkSize) {
                    maxChunkSize = size;
                    base = module;
                }
            }
        }
        ApkSignatureBlock sigBlock = base != null ? base.getApkSignatureBlock() : null;
        if (sigBlock == null) {
            for (ApkModule module : bundle.getApkModuleList()) {
                if (module != null && module.getApkSignatureBlock() != null) {
                    sigBlock = module.getApkSignatureBlock();
                    break;
                }
            }
        }
        if (sigBlock != null) {
            mergedModule.setApkSignatureBlock(sigBlock);
        }
        if (base == null) return;
        ZipEntryMap dest = mergedModule.getZipEntryMap();
        UncompressedFiles uncompressed = mergedModule.getUncompressedFiles();
        for (InputSource source : base.getInputSources()) {
            String alias = source.getAlias();
            if (alias == null) alias = source.getName();
            if (alias == null) continue;
            if (("stamp-cert-sha256".equals(alias)
                    || SIGNATURE_ENTRY_PATTERN.matcher(alias).matches())
                    && !dest.contains(alias)) {
                dest.add(source);
                if (source.isUncompressed()) {
                    uncompressed.addPath(alias);
                }
            }
        }
    }


    public static TextInputLayout createCompressionDropdown(Context context) {
        String hint;
        try {
            hint = context.getString(R.string.compression_level);
        } catch (Exception ignored) {
            hint = "Compression level";
        }
        TextInputLayout til = UiFields.dropdownBox(context, hint);
        AutoCompleteTextView tv = new AutoCompleteTextView(til.getContext());
        UiFields.ensureInputPadding(tv);
        tv.setInputType(InputType.TYPE_NULL);
        tv.setSingleLine(false);
        List<String> levels = CompressionLevelLabels.apkLevels();
        List<String> labels = new ArrayList<>(levels.size());
        for (String level : levels) {
            labels.add(CompressionLevelLabels.apkLabel(context, level));
        }
        String current;
        try {
            current = ServiceLocator.get().appSettingsPrefs()
                    .getString(APK_COMPRESS_LEVEL_KEY, CompressionLevel.NORMAL.name());
        } catch (Exception e) {
            current = CompressionLevel.NORMAL.name();
        }
        int currentIndex = Math.max(0, levels.indexOf(CompressionLevelLabels.normalizeApkLevel(current)));
        tv.setText(labels.get(currentIndex), false);
        tv.setAdapter(new ArrayAdapter<>(til.getContext(),
                android.R.layout.simple_dropdown_item_1line, labels));
        tv.setOnItemClickListener((p, v, pos, id) -> {
            try {
                ServiceLocator.get().appSettingsPrefs()
                        .putString(APK_COMPRESS_LEVEL_KEY, levels.get(pos));
            } catch (Exception ignored) { }
        });
        tv.setKeyListener(null);
        tv.setRawInputType(InputType.TYPE_NULL);
        tv.setCursorVisible(false);
        tv.setLongClickable(false);
        tv.setOnClickListener(v -> tv.showDropDown());
        til.addView(tv);
        return til;
    }

    /** Same dropdown wrapped in a labeled Material container for dialog rows. */
    public static TextInputLayout createCompressionDropdownLayout(Context context) {
        TextInputLayout layout = createCompressionDropdown(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiButtons.dp(context, 8);
        layout.setLayoutParams(lp);
        return layout;
    }

    public static class Options {
        public boolean autosign = true;
        public boolean deviceOnly = true;
        public boolean extractNativeLibs = true;
        public List<String> splitNames = null;
    }

    public static void mergeSplitApk(File file, MainActivity context) {
        Options opts = new Options();
        try {
            opts.autosign = ServiceLocator.get().appSettingsPrefs().getBoolean("autosign", true);
            opts.deviceOnly = ServiceLocator.get().appSettingsPrefs().getBoolean("antisplit_device_only", true);
            opts.extractNativeLibs = ServiceLocator.get().appSettingsPrefs().getBoolean("antisplit_extract_native_libs", true);
        } catch (Exception ignored) {
        }
        mergeSplitApk(file, context, opts);
    }

    public static void showAntisplitDialog(File file, MainActivity context) {
        AppExecutors.io().execute(() -> {
            List<FileHeader> splits = new ArrayList<>();
            try (ZipFile zf = new ZipFile(file)) {
                for (FileHeader fh : zf.getFileHeaders()) {
                    if (!fh.isDirectory() && fh.getFileName().toLowerCase(Locale.US).endsWith(".apk")) {
                        splits.add(fh);
                    }
                }
            } catch (Exception e) {
                context.handler.post(() -> new ErrorUtil(context).showError(e));
                return;
            }
            if (splits.isEmpty()) {
                context.handler.post(() -> feedback(context, R.string.antisplit_no_splits));
                return;
            }
            String baseName = findBaseSplit(splits);
            io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector.Result prot = io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector.detect(file);
            context.handler.post(() -> {
                if (prot.isProtected) {
                    DialogUtil.applyAppFont(DialogUtil.showHorizontal(BaseDialog.builder(context)
                            .setTitle(R.string.protected_app_warning_title)
                            .setMessage(context.getString(R.string.antisplit_protected_warning_msg, prot.getSummary()))
                            .setIcon(R.drawable.ic_circle_exclamation_24)
                            .setNegativeButton(R.string.cancel, null)
                            .setPositiveButton(R.string.proceed_anyway, (dialog, which) ->
                                    showAntisplitDialogInner(file, context, splits, baseName, prot.getSummary()))));
                } else {
                    showAntisplitDialogInner(file, context, splits, baseName, null);
                }
            });
        });
    }

    private static String findBaseSplit(List<FileHeader> splits) {
        for (FileHeader fh : splits) {
            String name = new File(fh.getFileName()).getName();
            if (name.equalsIgnoreCase("base.apk")) return fh.getFileName();
        }
        String fallback = null;
        long biggest = -1;
        for (FileHeader fh : splits) {
            String name = new File(fh.getFileName()).getName().toLowerCase(Locale.US);
            if (!name.contains("split") && !name.startsWith("config.")) return fh.getFileName();
            try {
                long size = fh.getUncompressedSize();
                if (size > biggest) {
                    biggest = size;
                    fallback = fh.getFileName();
                }
            } catch (Exception ignored) {
            }
        }
        return fallback != null ? fallback : splits.get(0).getFileName();
    }

    private static boolean matchesDevice(String entryName, MainActivity context) {
        String lower = entryName.toLowerCase(Locale.US);
        String shortName = new File(lower).getName();
        if (shortName.equals("base.apk")) return true;
        boolean looksLikeConfig = shortName.contains("config.")
                || shortName.contains("split_config")
                || shortName.contains("density")
                || shortName.contains("language")
                || shortName.contains("dpi")
                || shortName.contains("arm")
                || shortName.contains("x86")
                || shortName.contains("mips");
        if (!looksLikeConfig) return true;
        int dpi = 320;
        try {
            dpi = context.getResources().getDisplayMetrics().densityDpi;
        } catch (Exception ignored) {
        }
        String bucket = dpi <= 120 ? "ldpi" : dpi <= 160 ? "mdpi" : dpi <= 213 ? "tvdpi"
                : dpi <= 320 ? "xhdpi" : dpi <= 480 ? "xxhdpi" : "xxxhdpi";
        String normalized = lower.replace('_', '-');
        String bucketDash = bucket.replace('_', '-');
        if (normalized.contains(bucketDash) || lower.contains("nodpi")) return true;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                for (String abi : Build.SUPPORTED_ABIS) {
                    if (abi == null) continue;
                    String a = abi.toLowerCase(Locale.US);
                    String alt = a.replace('-', '_');
                    String alt2 = a.replace('_', '-');
                    if (lower.contains(a) || lower.contains(alt) || normalized.contains(alt2)) return true;
                }
            } else {
                String abi = Build.CPU_ABI;
                if (abi != null) {
                    String a = abi.toLowerCase(Locale.US);
                    if (lower.contains(a) || lower.contains(a.replace('-', '_'))) return true;
                }
            }
        } catch (Exception ignored) {
        }
        try {
            String lang = Locale.getDefault().getLanguage();
            if (!TextUtils.isEmpty(lang)) {
                String l = lang.toLowerCase(Locale.US);
                if (lower.contains("config." + l) || lower.contains("config_" + l)
                        || lower.contains("-" + l + ".") || lower.contains("_" + l + ".")) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static void showAntisplitDialogInner(File file, MainActivity context, List<FileHeader> splits, String baseName, String protectionSummary) {
        float density = context.getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, 0);

        if (protectionSummary != null) {
            TextView warningView = new TextView(dialogContext);
            warningView.setText(context.getString(R.string.protected_banner, protectionSummary));
            warningView.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                    dialogContext, com.google.android.material.R.attr.colorTertiary, 0xFFFF9800));
            warningView.setTypeface(null, Typeface.BOLD);
            AppFont.applyTo(warningView);
            warningView.setPadding(0, 0, 0, (int) (8 * density));
            root.addView(warningView);
        }

        TextView splitsTitle = new TextView(dialogContext);
        splitsTitle.setText(context.getString(R.string.antisplit_splits, splits.size()));
        splitsTitle.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(splitsTitle);
        root.addView(splitsTitle);

        LinearLayout checkBoxHolder = new LinearLayout(dialogContext);
        checkBoxHolder.setOrientation(LinearLayout.VERTICAL);
        List<CheckBox> boxes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (FileHeader fh : splits) {
            String fullName = fh.getFileName();
            String shortName = new File(fullName).getName();
            names.add(fullName);
            CheckBox cb = new MaterialCheckBox(dialogContext);
            boolean isBase = fullName.equals(baseName);
            cb.setText(isBase ? context.getString(R.string.antisplit_base_suffix, shortName) : shortName);
            cb.setChecked(true);
            cb.setEnabled(!isBase);
            cb.setTag(fullName);
            checkBoxHolder.addView(cb);
            boxes.add(cb);
        }
        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(checkBoxHolder);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) (200 * density)));

        boolean deviceOnlySaved = true;
        boolean extractSaved = true;
        boolean autosignSaved = true;
        try {
            deviceOnlySaved = ServiceLocator.get().appSettingsPrefs().getBoolean("antisplit_device_only", true);
            extractSaved = ServiceLocator.get().appSettingsPrefs().getBoolean("antisplit_extract_native_libs", true);
            autosignSaved = ServiceLocator.get().appSettingsPrefs().getBoolean("autosign", true);
        } catch (Exception ignored) {
        }

        Runnable applyDeviceSelection = () -> {
            for (CheckBox cb : boxes) {
                String fullName = (String) cb.getTag();
                if (fullName.equals(baseName)) {
                    cb.setChecked(true);
                } else {
                    cb.setChecked(matchesDevice(fullName, context));
                }
            }
        };

        MaterialSwitch deviceOnlySwitch = new MaterialSwitch(dialogContext);
        deviceOnlySwitch.setText(context.getString(R.string.antisplit_device_only));
        deviceOnlySwitch.setChecked(deviceOnlySaved);
        root.addView(deviceOnlySwitch);

        MaterialSwitch extractSwitch = new MaterialSwitch(dialogContext);
        extractSwitch.setText(context.getString(R.string.set_extract_native_libs));
        extractSwitch.setChecked(extractSaved);
        root.addView(extractSwitch);

        root.addView(createCompressionDropdownLayout(dialogContext));

        LinearLayout signRow = new LinearLayout(dialogContext);
        signRow.setOrientation(LinearLayout.HORIZONTAL);
        signRow.setGravity(Gravity.CENTER_VERTICAL);
        CheckBox autosignBox = new MaterialCheckBox(dialogContext);
        autosignBox.setText(R.string.auto_sign);
        autosignBox.setChecked(autosignSaved);
        LinearLayout.LayoutParams signParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        signRow.addView(autosignBox, signParams);
        MaterialButton signSettings = UiButtons.create(
                dialogContext, R.string.sign_set, R.drawable.baseline_settings_24, UiButtons.Variant.OUTLINED);
        signSettings.setOnClickListener(context.uiHelper.showSignSettingsDialog());
        signRow.addView(signSettings);
        root.addView(signRow);

        if (deviceOnlySaved) applyDeviceSelection.run();
        deviceOnlySwitch.setOnCheckedChangeListener((b, checked) -> {
            if (checked) applyDeviceSelection.run();
            else for (CheckBox cb : boxes) cb.setChecked(true);
        });

        DialogUtil.applyAppFont(DialogUtil.showHorizontal(builder
                .setTitle("AntiSplit")
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(context.getString(R.string.antisplit_merge), (d, w) -> {
                    boolean deviceOnly = deviceOnlySwitch.isChecked();
                    boolean extractLibs = extractSwitch.isChecked();
                    boolean autosign = autosignBox.isChecked();
                    try {
                        ServiceLocator.get().uiStore()
                                .open(context.getPackageName() + "_preferences")
                                .edit()
                                .putBoolean("antisplit_device_only", deviceOnly)
                                .putBoolean("antisplit_extract_native_libs", extractLibs)
                                .putBoolean("autosign", autosign)
                                .apply();
                    } catch (Exception ignored) {
                    }
                    Options opts = new Options();
                    opts.autosign = autosign;
                    opts.deviceOnly = deviceOnly;
                    opts.extractNativeLibs = extractLibs;
                    List<String> selected = new ArrayList<>();
                    for (CheckBox cb : boxes) {
                        String fullName = (String) cb.getTag();
                        if (fullName.equals(baseName)) {
                            selected.add(fullName);
                        } else if (deviceOnly) {
                            if (matchesDevice(fullName, context)) selected.add(fullName);
                        } else if (cb.isChecked()) {
                            selected.add(fullName);
                        }
                    }
                    if (!selected.contains(baseName)) selected.add(0, baseName);
                    opts.splitNames = selected;
                    mergeSplitApk(file, context, opts);
                })));
    }

    private static void signMergedOutput(MainActivity context, File outputFile, SignWrapper sw) {
        ProgressManager signPm = new ProgressManager(context, false)
                .setProgress(0, 100)
                .setCancellable(true)
                .setOperation(context.getString(R.string.signing_card))
                .setFile(outputFile.getName());
        signPm.setText(R.string.signing, outputFile.getName());
        signPm.show();
        sw.setControl(signPm.control());
        Future<?> signFuture = AppExecutors.io().submit(() -> {
            try {
                sw.signApk(outputFile, signPm);
                context.handler.post(() -> {
                    feedback(context, context.getString(R.string.logger_saved_to, outputFile.getName()));
                    context.reloadCurrentFolder();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || signPm.isCancelling()) {
                    context.handler.post(() -> feedback(context, context.getString(R.string.cancelled)));
                    return;
                }
                new ErrorUtil(context).showError(e);
            } finally {
                signPm.onFinished();
                signPm.dismiss();
            }
        });
        signPm.bindFuture(signFuture);
    }

    public static void mergeSplitApk(File file, MainActivity context, Options opts) {
        if (opts == null) opts = new Options();
        final Options options = opts;
        // Resolve the signing key before the long merge starts: prompting
        // only after the merged APK is written left the user watching a
        // finished job suddenly block on a password (or abandon signing).
        if (options.autosign) {
            SignWrapper.requireAuth(context, sw -> startMergeSplitApk(file, context, options, sw));
        } else {
            startMergeSplitApk(file, context, options, null);
        }
    }

    private static void startMergeSplitApk(File file, MainActivity context, Options options, SignWrapper preAuth) {
        ProgressManager pm = new ProgressManager(context, false)
                .setFile(file.getName())
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(true)
                .show();
        Future<?> future = new RunUtil(null, context, null).runInBackground(() -> {
            APKLogger logger = pm.getLogger();
            File dir = new File(context.getCacheDir(), UUID.randomUUID().toString());
            File outputFile = null;
            try {
                pm.control().checkpoint();
                System.gc();
                try(ApkBundle bundle = new ApkBundle()) {
                    bundle.setAPKLogger(logger);
                    applyPreferredCompression(bundle, context);
                    if (options.splitNames != null && !options.splitNames.isEmpty()) {
                        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
                            logger.logMessage(context.getString(R.string.logger_cannot_create_tmp));
                            return false;
                        }
                        try (ZipFile zf = new ZipFile(file)) {
                            int splitIdx = 0;
                            int splitTotal = options.splitNames.size();
                            for (String name : options.splitNames) {
                                pm.control().checkpoint();
                                try {
                                    FileHeader fh = zf.getFileHeader(name);
                                    if (fh != null) zf.extractFile(fh, dir.getAbsolutePath());
                                } catch (Exception e) {
                                    logger.logMessage(context.getString(R.string.logger_skip_entry, name, String.valueOf(e.getMessage())));
                                }
                                pm.setProgress((++splitIdx * 40) / Math.max(1, splitTotal), 100);
                            }
                        }
                        bundle.loadApkDirectory(dir, false);
                    } else {
                        try(ArchiveFile zf = new ArchiveFile(file)) {
                            pm.control().checkpoint();
                            zf.extractAll(dir);
                            pm.control().checkpoint();
                            pm.setProgress(40, 100);
                            bundle.loadApkDirectory(dir, false);
                        }
                    }
                    pm.control().checkpoint();
                    io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector.Result prot = io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector.detect(bundle);
                    if (prot.isProtected) {
                        logger.logMessage("⚠️ Protected APK: " + prot.getSummary());
                    }
                    System.gc();
                    try(ApkModule mergedModule = bundle.mergeModules(false)) {
                        mergedModule.setAPKLogger(pm.getLogger(40, 100));
                        sanitizeManifest(mergedModule);
                        try {
                            mergedModule.setExtractNativeLibs(options.extractNativeLibs);
                        } catch (Exception e) {
                            logger.logMessage(context.getString(R.string.logger_extract_native_libs, String.valueOf(e.getMessage())));
                        }
                        if (!options.autosign) {
                            preserveOriginalSignatures(bundle, mergedModule);
                        }
                        applyUltraMergeCompression(mergedModule, context, logger);
                        mergedModule.refreshTable();
                        mergedModule.refreshManifest();
                        pm.control().checkpoint();
                        logger.logMessage(context.getString(R.string.logger_writing_apk));
                        String outName = file.getName().replaceFirst("(?i)\\.(xapk|aspk|apks|apkm)$", "_antisplit.apk");
                        if (outName.equals(file.getName())) outName = file.getName() + "_antisplit.apk";
                        outputFile = FileUtils.getUnusedFile(new File(file.getParentFile(), outName));
                        mergedModule.writeApk(outputFile);
                        pm.control().checkpoint();
                        final File mergedOut = outputFile;
                        pm.onFinished();
                        pm.dismiss();
                        if (options.autosign && preAuth != null) {
                            context.handler.post(() -> signMergedOutput(context, mergedOut, preAuth));
                        } else if (options.autosign) {
                            context.handler.post(() -> SignWrapper.requireAuth(context,
                                    sw -> signMergedOutput(context, mergedOut, sw)));
                        } else {
                            context.handler.post(() -> {
                                feedback(context, context.getString(R.string.logger_saved_to, mergedOut.getName()));
                                context.reloadCurrentFolder();
                            });
                        }
                    }
                }
                return true;
            } catch (OutOfMemoryError oom) {
                if (outputFile != null) //noinspection ResultOfMethodCallIgnored
                    outputFile.delete();
                System.gc();
                context.handler.post(() -> {
                    feedback(context, R.string.out_of_memory_operation);
                    new ErrorUtil(context).showError(new OutOfMemoryError(context.getString(R.string.out_of_memory_operation) + "\n\n" + oom.getMessage()));
                });
                return false;
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    if (outputFile != null) //noinspection ResultOfMethodCallIgnored
                        outputFile.delete();
                    context.handler.post(() -> feedback(context, context.getString(R.string.cancelled)));
                    return false;
                }
                throw e;
            } finally {
                try {
                    logger.close();
                } catch (Exception ignored) {
                }
                pm.onFinished();
                pm.dismiss();
                Util.deleteDir(dir);
                dir.deleteOnExit();
            }
        });
        pm.bindFuture(future);
    }

    public static File mergeBundle(ApkBundle bundle) throws IOException {
        return mergeBundle(bundle, null);
    }

    public static File mergeBundle(ApkBundle bundle, Context context) throws IOException {
        for (ApkModule apkModule : bundle.getApkModuleList()) {
            String protect = Util.isProtected(apkModule);
            if (protect != null) {

            }
        }
        System.gc();
        try(ApkModule mergedModule = bundle.mergeModules(false)) {
            sanitizeManifest(mergedModule);
            if (context != null) {
                try { mergedModule.setCompressionLevel(toDeflaterLevel(getPreferredCompressionLevel(context))); }
                catch (Exception ignored) { }
                applyUltraMergeCompression(mergedModule, context, mergedModule.getApkLogger());
            }
            mergedModule.refreshTable();
            mergedModule.refreshManifest();
            File outputFile = FileUtils.getUnusedFile(APKExtractorActivity.getAppFolder(context), mergedModule.getPackageName() + ".apk");
            mergedModule.writeApk(outputFile);
            return outputFile;
        }
    }

    private static void sanitizeManifest(ApkModule apkModule) {
        if(!apkModule.hasAndroidManifest()){
            return;
        }
        AndroidManifestBlock manifest = apkModule.getAndroidManifest();
        //logMessage("Sanitizing manifest ...");

        AndroidManifestHelper.removeAttributeFromManifestById(manifest,
                AndroidManifest.ID_requiredSplitTypes, null);
        AndroidManifestHelper.removeAttributeFromManifestById(manifest,
                AndroidManifest.ID_splitTypes, null);
        AndroidManifestHelper.removeAttributeFromManifestByName(manifest,
                AndroidManifest.NAME_splitTypes, null);

        AndroidManifestHelper.removeAttributeFromManifestByName(manifest,
                AndroidManifest.NAME_requiredSplitTypes, null);
        AndroidManifestHelper.removeAttributeFromManifestByName(manifest,
                AndroidManifest.NAME_splitTypes, null);
        AndroidManifestHelper.removeAttributeFromManifestAndApplication(manifest,
                AndroidManifest.ID_extractNativeLibs,
                null, AndroidManifest.NAME_extractNativeLibs);
        AndroidManifestHelper.removeAttributeFromManifestAndApplication(manifest,
                AndroidManifest.ID_isSplitRequired,
                null, AndroidManifest.NAME_isSplitRequired);
        ResXmlElement application = manifest.getApplicationElement();
        List<ResXmlElement> splitMetaDataElements =
                AndroidManifestHelper.listSplitRequired(application);
        boolean splits_removed = false;
        for(ResXmlElement meta : splitMetaDataElements){
            if(!splits_removed){
                splits_removed = removeSplitsTableEntry(meta, apkModule);
            }
            // logMessage("Removed-element : <" + meta.getName() + "> name=\""                    + AndroidManifestBlock.getAndroidNameValue(meta) + "\"");
            application.remove(meta);
        }
        manifest.refresh();
    }
    private static boolean removeSplitsTableEntry(ResXmlElement metaElement, ApkModule apkModule) {
        ResXmlAttribute nameAttribute = metaElement.searchAttributeByResourceId(AndroidManifest.ID_name);
        if(nameAttribute == null){
            return false;
        }
        if(!"com.android.vending.splits".equals(nameAttribute.getValueAsString())){
            return false;
        }
        ResXmlAttribute valueAttribute=metaElement.searchAttributeByResourceId(
                AndroidManifest.ID_value);
        if(valueAttribute==null){
            valueAttribute=metaElement.searchAttributeByResourceId(
                    AndroidManifest.ID_resource);
        }
        if(valueAttribute == null
                || valueAttribute.getValueType() != ValueType.REFERENCE){
            return false;
        }
        if(!apkModule.hasTableBlock()){
            return false;
        }
        TableBlock tableBlock = apkModule.getTableBlock();
        ResourceEntry resourceEntry = tableBlock.getResource(valueAttribute.getData());
        if(resourceEntry == null){
            return false;
        }
        ZipEntryMap zipEntryMap = apkModule.getZipEntryMap();
        for(Entry entry : resourceEntry){
            if(entry == null){
                continue;
            }
            ResValue resValue = entry.getResValue();
            if(resValue == null){
                continue;
            }
            String path = resValue.getValueAsString();
            zipEntryMap.remove(path);
            entry.setNull(true);
            SpecTypePair specTypePair = entry.getTypeBlock()
                    .getParentSpecTypePair();
            specTypePair.removeNullEntries(entry.getId());
        }
        return true;
    }
}
