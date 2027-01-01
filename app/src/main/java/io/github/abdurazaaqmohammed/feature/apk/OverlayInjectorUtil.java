package io.github.abdurazaaqmohammed.feature.apk;


import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppLogs;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import io.github.abdurazaaqmohammed.domain.apk.OverlayAdvancedSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayAnimColors;
import io.github.abdurazaaqmohammed.domain.apk.OverlayDialogSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayFontWalkSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayListenerSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayMediaSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayPatchModel;
import io.github.abdurazaaqmohammed.domain.apk.OverlayProtect;
import io.github.abdurazaaqmohammed.domain.apk.OverlaySmaliText;
import io.github.abdurazaaqmohammed.domain.apk.OverlayToastSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayWaveSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayWrapperSmali;



import android.content.Context;
import android.util.Base64;

import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.reandroid.apk.APKLogger;


import org.apache.commons.io.FilenameUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public class OverlayInjectorUtil {

    /** Injection log texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.apk.OverlayInjectTexts> texts =
            () -> { throw new IllegalStateException("OverlayInjectTexts not bound"); };

    /** Binds the injection log texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.apk.OverlayInjectTexts> supplier) { texts = supplier; }

    public static final String TOAST_HELPER = OverlayOptions.TOAST_HELPER;
    public static final String DIALOG_HELPER = OverlayOptions.DIALOG_HELPER;
    public static final String DONTSHOW_KEY = OverlayOptions.DONTSHOW_KEY;
    public static final String SHOWONCE_KEY = OverlayOptions.SHOWONCE_KEY;
    public static final String VIDEO_ASSET_NAME = OverlayOptions.VIDEO_ASSET_NAME;
    public static final long MAX_VIDEO_BYTES = OverlayOptions.MAX_VIDEO_BYTES;
    public static final String AUDIO_ASSET_NAME = OverlayOptions.AUDIO_ASSET_NAME;
    public static final long MAX_AUDIO_BYTES = OverlayOptions.MAX_AUDIO_BYTES;

    public static OverlayOptions.AdvWidget copyWidget(OverlayOptions.AdvWidget w) {
        return OverlayOptions.copyWidget(w);
    }
    public static File addOverlayToActivities(Context context, File inputApk,
                                              List<String> activityClassNames,
                                              OverlayOptions.ToastOptions toast, OverlayOptions.DialogOptions dialog,
                                              APKLogger logger) throws Exception {
        if (toast == null && dialog == null) throw new IOException("Nothing to inject");
        debugInit(context);
        debug("input=" + inputApk.getAbsolutePath());
        debug("activities=" + activityClassNames);
        try {
            Set<String> targetEntries = OverlayPatchRunner.findDexEntriesForClasses(context, inputApk, activityClassNames, logger);
            if (targetEntries.isEmpty()) {
                throw new IOException("Could not locate the selected activities in any dex file");
            }
            debug("dexEntries=" + targetEntries);
            boolean protectCode = OverlayProtect.isProtectCode(toast, dialog);
            OverlayProtect.ProtectShared shared = protectCode ? OverlayProtect.ProtectShared.create() : null;
            String videoAsset = shared != null ? shared.videoAssetName : VIDEO_ASSET_NAME;
            String audioAsset = OverlayPatchModel.resolveAudioAssetName(dialog, shared);
            Map<String, byte[]> fontBytes = OverlayPatchModel.collectFontAssets(dialog, OverlayInjectorUtil::debug);
            Map<String, String> fontAssets = new LinkedHashMap<>();
            int fi = 0;
            for (String path : fontBytes.keySet()) {
                fontAssets.put(path, shared != null ? shared.nextFontAssetName() : ("mpfont_" + (fi++) + ".ttf"));
            }
            if (!fontAssets.isEmpty() && logger != null) {
                logger.logMessage(String.format(texts.get().embeddingFonts(), fontAssets.size()));
            }
            Set<String> descriptors = new LinkedHashSet<>();
            for (String className : activityClassNames) {
                descriptors.add("L" + className.replace('.', '/') + ";");
            }
            File workDir = new File(FeaturePortsHolder.get().filesDirs().cacheDir(), "add_overlay_" + System.currentTimeMillis());
            workDir.mkdirs();
            try {
                Map<String, File> replacements = new LinkedHashMap<>();
                Map<String, File> additions = new LinkedHashMap<>();
                Map<String, Integer> additionMethods = new LinkedHashMap<>();
                int ai = 0;
                for (Map.Entry<String, byte[]> fe : fontBytes.entrySet()) {
                    String assetName = fontAssets.get(fe.getKey());
                    if (assetName == null) continue;
                    File tmp = new File(workDir, "font_" + (ai++) + ".tmp");
                    try (FileOutputStream fos = new FileOutputStream(tmp)) {
                        fos.write(fe.getValue());
                    }
                    additions.put("assets/" + assetName, tmp);
                }
                if (OverlayPatchModel.hasVideo(dialog)) {
                    File vid = new File(dialog.videoPath);
                    if (!vid.isFile() || vid.length() <= 0) {
                        throw new IOException("Selected video file does not exist: " + dialog.videoPath);
                    }
                    if (vid.length() > MAX_VIDEO_BYTES) {
                        throw new IOException("Selected video exceeds 25 MB limit");
                    }
                    additions.put("assets/" + videoAsset, vid);
                    if (logger != null) {
                        logger.logMessage(String.format(texts.get().embeddingVideo(), vid.getName()));
                    }
                }
                if (OverlayPatchModel.hasAudio(dialog) && !OverlayPatchModel.hasVideo(dialog)) {
                    File aud = new File(dialog.audioPath);
                    if (!aud.isFile() || aud.length() <= 0) {
                        throw new IOException("Selected audio file does not exist: " + dialog.audioPath);
                    }
                    if (aud.length() > MAX_AUDIO_BYTES) {
                        throw new IOException("Selected audio exceeds 10 MB limit");
                    }
                    additions.put("assets/" + audioAsset, aud);
                    // Store uncompressed so AssetManager.openFd() can play directly from the APK
                    // without relying on cache extraction or file extensions.
                    additionMethods.put("assets/" + audioAsset, 0);
                    if (logger != null) {
                        logger.logMessage(String.format(texts.get().embeddingAudio(), aud.getName()));
                    }
                }
                BaksmaliOptions baksmaliOptions =
                        io.github.abdurazaaqmohammed.re.api.UtilToolBridgeHolder.bridge().defaultBaksmaliOptions();
                for (String entry : targetEntries) {
                    byte[] origBytes = io.github.abdurazaaqmohammed.re.api.UtilToolBridgeHolder.bridge().readDexBytes(inputApk, entry);
                    DexBackedDexFile dex =
                            new DexBackedDexFile(
                                    Opcodes.getDefault(), origBytes);
                    int api = OverlayPatchRunner.detectDexApi(inputApk, entry, msg -> { });
                    File patchDir = new File(workDir, "patch_" + entry.replace('/', '_').replace('.', '_'));
                    Map<String, File> smaliFiles =
                            io.github.abdurazaaqmohammed.re.api.UtilToolBridgeHolder.bridge().disassembleClasses(context, dex, descriptors, patchDir, baksmaliOptions, logger);
                    if (smaliFiles.isEmpty()) continue;
                    OverlayProtect.ProtectSpec ps = shared != null ? OverlayProtect.ProtectSpec.create(shared) : null;
                    boolean[] helperEmitted = new boolean[1];
                    List<File> touched = new ArrayList<>();
                    boolean changed = false;
                    for (Map.Entry<String, File> se : smaliFiles.entrySet()) {
                        String className = io.github.abdurazaaqmohammed.re.api.UtilToolBridgeHolder.bridge().descriptorToClassName(se.getKey());
                        try {
                            if (patchOneSmali(context, se.getValue(), patchDir, className, toast, dialog, fontAssets, ps, helperEmitted, logger, touched)) {
                                changed = true;
                            } else {
                                se.getValue().delete();
                            }
                        } catch (IOException e) {
                            throw new IOException("While patching " + className + ": " + e.getMessage(), e);
                        }
                    }
                    if (!changed) continue;
                    File miniDex = io.github.abdurazaaqmohammed.re.api.UtilToolBridgeHolder.bridge().assembleMiniDex(context, patchDir, api, logger);
                    byte[] merged = io.github.abdurazaaqmohammed.re.api.UtilToolBridgeHolder.bridge().mergeDex(dex, miniDex, api);
                    // entry can contain '/' (assets/lspatch/*.dex) - flatten
                    // so workDir/<entry>.merged is writable.
                    File mergedFile = new File(workDir, entry.replaceAll("[^A-Za-z0-9]", "_") + ".merged");
                    try (FileOutputStream fos = new FileOutputStream(mergedFile)) {
                        fos.write(merged);
                    }
                    replacements.put(entry, mergedFile);
                    if (logger != null) logger.logMessage(String.format(texts.get().injectedOverlay(), entry));
                }
                if (replacements.isEmpty()) {
                    throw new IOException("Could not patch any dex file (activities may already be patched)");
                }
                File outputFile = FileUtils.getUnusedFile(new File(inputApk.getParentFile(),
                        FilenameUtils.getBaseName(inputApk.getName()) + "_overlay.apk"));
                ApkZipAlignUtil.rebuildApk(inputApk, outputFile, replacements,
                        additionMethods.isEmpty() ? null : additionMethods,
                        additions,
                        additions.isEmpty() ? null : additions.keySet());
                if (logger != null) logger.logMessage(String.format(texts.get().savedTo(), outputFile.getName()));
                return outputFile;
            } finally {
                OverlayPatchRunner.deleteDirectory(workDir);
            }
        } catch (Exception e) {
            debug("FAILED: " + e);
            throw new IOException(e.getMessage() + "\nDebug log: " + debugPath(), e);
        }
    }

    private static File debugFile;

    private static void debugInit(Context context) {
        try {
            debugFile = new File(AppLogs.getLogsDir(),
                    "overlay_debug_" + System.currentTimeMillis() + ".log");
            FileWriter fw = new FileWriter(debugFile);
            fw.write("overlay injector debug log\n");
            fw.close();
        } catch (Exception ignored) {
            debugFile = null;
        }
    }

    private static void debug(String s) {
        if (debugFile == null) return;
        try {
            FileWriter fw = new FileWriter(debugFile, true);
            fw.write(s + "\n");
            fw.close();
        } catch (Exception ignored) {
        }
    }

    static String debugPath() {
        return debugFile == null ? "unavailable" : debugFile.getAbsolutePath();
    }


    static String decodeHelperMethodSmali(OverlayProtect.ProtectSpec ps) {
        return OverlaySmaliText.decodeHelperMethodSmali(ps);
    }

    static String toastHelperSmali(OverlayOptions.ToastOptions opts) {
        return OverlayToastSmali.toastHelperSmali(opts);
    }

    static String toastHelperSmali(OverlayOptions.ToastOptions opts, OverlayProtect.ProtectSpec ps, String methodName) {
        return OverlayToastSmali.toastHelperSmali(opts, ps, methodName);
    }

    static String dialogHelperSmali(String classDescriptor, OverlayOptions.DialogOptions opts,
                                    String urlListener, String urlViewListener,
                                    String noshowListener, String blinkListener,
                                    String dismissListener, Map<String, String> fontAssets,
                                    String waveRgb) {
        return OverlayDialogSmali.dialogHelperSmali(classDescriptor, opts, urlListener,
                urlViewListener, noshowListener, blinkListener, dismissListener,
                fontAssets, waveRgb);
    }

    static String dialogHelperSmali(String classDescriptor, OverlayOptions.DialogOptions opts,
                                    String urlListener, String urlViewListener,
                                    String noshowListener, String blinkListener,
                                    String dismissListener, Map<String, String> fontAssets,
                                    String waveRgb, String dragListener, String videoHelper,
                                    String countdownHelper, String audioHelper,
                                    OverlayProtect.ProtectSpec ps, String helperMethodName) {
        return OverlayDialogSmali.dialogHelperSmali(classDescriptor, opts, urlListener,
                urlViewListener, noshowListener, blinkListener, dismissListener,
                fontAssets, waveRgb, dragListener, videoHelper, countdownHelper,
                audioHelper, ps, helperMethodName);
    }

    /** Moved to OverlayAnimColors (SE.md card 2 row 2). */
    static int[] rainbowColors() {
        return OverlayAnimColors.rainbowColors();
    }

    /** Moved to OverlayListenerSmali (SE.md card 2 row 12, 1-arg). */
    static String urlListenerSmali(String listenerType) {
        return OverlayListenerSmali.urlListenerSmali(listenerType);
    }

    /** Moved to OverlayListenerSmali (SE.md card 2 row 13, 1-arg). */
    static String urlViewListenerSmali(String listenerType) {
        return OverlayListenerSmali.urlViewListenerSmali(listenerType);
    }

    /** Moved to OverlayListenerSmali (SE.md card 2 row 14, 1-arg). */
    static String noshowListenerSmali(String listenerType) {
        return OverlayListenerSmali.noshowListenerSmali(listenerType);
    }

    /** Moved to OverlayListenerSmali (SE.md card 2 row 15). */
    static String dismissSmali(String listenerType) {
        return OverlayListenerSmali.dismissSmali(listenerType);
    }

    /** Moved to OverlayAdvancedSmali (SE.md card 2 row 21). */
    static String blinkSmali(String listenerType) {
        return OverlayAdvancedSmali.blinkSmali(listenerType);
    }

    /** Moved to OverlayWrapperSmali (SE.md card 2 row 22, 5-arg). */
    static String wrapperSmali(String classDescriptor, String flags, boolean callToast, boolean callDialog, OverlayProtect.ProtectSpec ps) {
        return OverlayWrapperSmali.wrapperSmali(classDescriptor, flags, callToast, callDialog, ps);
    }

    static String waveRgbSmali(String rgbType, String tickType) {
        return OverlayWaveSmali.waveRgbSmali(rgbType, tickType);
    }

    static String waveTickSmali(String tickType, String rgbType) {
        return OverlayWaveSmali.waveTickSmali(tickType, rgbType);
    }

    static String countdownSmali(String countdownType) {
        return OverlayMediaSmali.countdownSmali(countdownType);
    }

    static String dragListenerSmali(String dragType) {
        return OverlayMediaSmali.dragListenerSmali(dragType);
    }

    static String videoViewSmali(String videoType) {
        return OverlayMediaSmali.videoViewSmali(videoType);
    }

    static String audioPlayerSmali(String audioType) {
        return OverlayMediaSmali.audioPlayerSmali(audioType);
    }

    static String fontWalkSmali(String walkType) {
        return OverlayFontWalkSmali.fontWalkSmali(walkType);
    }

    static Map<String, byte[]> collectFontAssets(OverlayOptions.DialogOptions dialog) {
        return OverlayPatchModel.collectFontAssets(dialog, OverlayInjectorUtil::debug);
    }

    private static File inferPatchRoot(File smaliFile, String className) {
        File dir = smaliFile.getParentFile();
        if (dir == null || className == null || !className.contains(".")) return dir;
        String[] parts = className.split("\\.");
        for (int i = parts.length - 2; i >= 0; i--) {
            if (dir != null && parts[i].equals(dir.getName())) {
                dir = dir.getParentFile();
            } else {
                break;
            }
        }
        return dir != null ? dir : smaliFile.getParentFile();
    }

    static boolean patchOneSmali(Context context, File smaliFile, File patchDir, String className,
                                 OverlayOptions.ToastOptions toast, OverlayOptions.DialogOptions dialog,
                                 Map<String, String> fontAssets, OverlayProtect.ProtectSpec ps,
                                 boolean[] helperEmitted, APKLogger logger,
                                 List<File> patchedFiles) throws IOException {
        // Moved to OverlayPatchRunner (SE.md rows 14-15)
        return OverlayPatchRunner.patchOneSmali(context, smaliFile, patchDir, className, toast, dialog, fontAssets, ps, helperEmitted, logger, patchedFiles, msg -> { });
    }
}
