package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.VersionMap;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.MultiDexContainer;
import com.reandroid.apk.APKLogger;


import io.github.abdurazaaqmohammed.domain.apk.OverlayAdvancedSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayDialogSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayFontWalkSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayListenerSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayMediaSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.DialogOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.ToastOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayPatchModel;
import io.github.abdurazaaqmohammed.domain.apk.OverlayProtect;
import io.github.abdurazaaqmohammed.domain.apk.OverlaySmaliText;
import io.github.abdurazaaqmohammed.domain.apk.OverlayToastSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayWaveSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayWrapperSmali;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Patch runner helpers moved out of OverlayInjectorUtil.java (SE.md card 3 rows 14-24). */
public class OverlayPatchRunner {

    /** Patch log texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.apk.OverlayPatchTexts> texts =
            () -> { throw new IllegalStateException("OverlayPatchTexts not bound"); };

    /** Binds the patch log texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.apk.OverlayPatchTexts> supplier) { texts = supplier; }

    /**
     * Moved from OverlayInjectorUtil.java:2571-2578.
     * 11-arg core lands in SE-3b-i-m7 of this chain.
     * Callers needing logs use the 11-arg with debugLog.
     */
    public static boolean patchOneSmali(Context context, File smaliFile, String className,
                                         ToastOptions toast, DialogOptions dialog,
                                         Map<String, String> fontAssets,
                                         APKLogger logger, List<File> patchedFiles) throws IOException {
        OverlayProtect.ProtectSpec ps = OverlayProtect.isProtectCode(toast, dialog) ? OverlayProtect.ProtectSpec.createStandalone() : null;
        return patchOneSmali(context, smaliFile, OverlayPatchModel.inferPatchRoot(smaliFile, className), className,
                toast, dialog, fontAssets, ps, new boolean[1], logger, patchedFiles, msg -> { });
    }

    /**
     * Moved from OverlayInjectorUtil.java:2770-2787.
     * readFile/writeFile arrive with SE-3c (rows 25-27).
     */
    public static void emitSmaliClass(Context context, File patchDir, File activitySmaliFile,
                                       String descriptor, String rawContent, boolean stripSource,
                                       APKLogger logger, List<File> patchedFiles) throws IOException {
        String content = stripSource ? OverlaySmaliText.stripMpSource(rawContent) : rawContent;
        File out;
        if (patchDir != null && descriptor.startsWith("L") && descriptor.endsWith(";")) {
            String rel = descriptor.substring(1, descriptor.length() - 1) + ".smali";
            out = new File(patchDir, rel);
        } else {
            String simple = descriptor.substring(descriptor.lastIndexOf('/') + 1, descriptor.length() - 1);
            out = new File(activitySmaliFile.getParentFile(), simple + ".smali");
        }
        writeFile(out, content);
        patchedFiles.add(out);
        if (logger != null && context != null) {
            logger.logMessage(String.format(texts.get().generated(), descriptor));
        }
    }

    /**
     * Moved from OverlayInjectorUtil.java:2580-2763.
     * readFile/writeFile arrive with SE-3c (rows 25-27).
     */
    public static boolean patchOneSmali(Context context, File smaliFile, File patchDir, String className,
                                         ToastOptions toast, DialogOptions dialog,
                                         Map<String, String> fontAssets, OverlayProtect.ProtectSpec ps,
                                         boolean[] helperEmitted, APKLogger logger,
                                         List<File> patchedFiles, Consumer<String> debugLog) throws IOException {
        String content = readFile(smaliFile);
        debugLog.accept("patching " + smaliFile.getAbsolutePath() + " (" + content.length() + " chars)");
        if (content.isEmpty()) throw new IOException("Empty smali file: " + smaliFile.getName());
        boolean protectCode = ps != null;
        if (!protectCode && (content.contains("onCreate$mpmanager")
                || content.contains("onResume$mpmanager")
                || content.contains("mpResumeOnce"))) {
            if (logger != null && context != null) logger.logMessage(String.format(texts.get().skippedPatched(), className));
            return false;
        }
        Matcher clsHeaderMatcher = Pattern.compile("(?m)^\\s*\\.class\\s+([^\\r\\n]+)").matcher(content);
        if (clsHeaderMatcher.find()) {
            String header = " " + clsHeaderMatcher.group(1) + " ";
            if (header.contains(" interface ") || header.contains(" abstract ")) {
                if (logger != null && context != null) logger.logMessage(String.format(texts.get().skippedAbstract(), className));
                return false;
            }
        }

        boolean resumeMode = "onResume".equals(OverlayProtect.resolveHookMethod(toast, dialog));
        String superDescriptor = "Landroid/app/Activity;";
        Matcher matcher;
        boolean hasOrigMethod;
        String flags;
        if (resumeMode) {
            Matcher superMatcher = Pattern.compile("(?m)^\\s*\\.super\\s+(L[^;\\s]+;)").matcher(content);
            if (superMatcher.find()) superDescriptor = superMatcher.group(1);
            Pattern resumePattern = Pattern.compile("(?m)^(\\s*\\.method\\s+)(.*)\\bonResume\\(\\)V\\s*$");
            matcher = resumePattern.matcher(content);
            hasOrigMethod = matcher.find();
            flags = hasOrigMethod ? matcher.group(2).trim() : "public";
        } else {
            Pattern methodPattern = Pattern.compile("(?m)^(\\s*\\.method\\s+)(.*)\\bonCreate\\(Landroid/os/Bundle;\\)V\\s*$");
            matcher = methodPattern.matcher(content);
            if (!matcher.find()) {
                if (logger != null && context != null) logger.logMessage(String.format(texts.get().noOncreate(), className));
                debugLog.accept("no onCreate(Bundle) in " + smaliFile.getName());
                return false;
            }
            hasOrigMethod = true;
            flags = matcher.group(2).trim();
        }
        if (hasOrigMethod && flags.contains("abstract")) {
            if (logger != null && context != null) logger.logMessage(String.format(texts.get().skippedAbstract(), className));
            return false;
        }

        String classDescriptor = "L" + className.replace('.', '/') + ";";
        String targetClassDesc = protectCode ? ps.helperClassDesc : classDescriptor;
        String urlListener = null;
        String urlViewListener = null;
        String noshowListener = null;
        String blinkListener = null;
        String dismissListener = null;
        String waveRgb = null;
        String dragListener = null;
        String videoHelper = null;
        String countdownHelper = null;
        String audioHelper = null;

        boolean emitHelpersNow = !protectCode || (helperEmitted == null || !helperEmitted[0]);
        if (dialog != null && emitHelpersNow) {
            if (OverlayPatchModel.hasUrl(dialog)) {
                urlListener = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpUrl", ps);
                emitSmaliClass(context, patchDir, smaliFile, urlListener, OverlayListenerSmali.urlListenerSmali(urlListener, ps), protectCode, logger, patchedFiles);
            }
            if (OverlayPatchModel.hasAdvButtonUrl(dialog)) {
                urlViewListener = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpUrlView", ps);
                emitSmaliClass(context, patchDir, smaliFile, urlViewListener, OverlayListenerSmali.urlViewListenerSmali(urlViewListener, ps), protectCode, logger, patchedFiles);
            }
            if (OverlayFontWalkSmali.needsFontWalk(dialog)) {
                String fontWalk = protectCode ? ps.fontWalkDesc : OverlayFontWalkSmali.fontWalkType(classDescriptor);
                emitSmaliClass(context, patchDir, smaliFile, fontWalk, OverlayFontWalkSmali.fontWalkSmali(fontWalk), protectCode, logger, patchedFiles);
            }
            if (dialog.dontShowAgain) {
                noshowListener = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpNoShow", ps);
                emitSmaliClass(context, patchDir, smaliFile, noshowListener, OverlayListenerSmali.noshowListenerSmali(noshowListener, ps), protectCode, logger, patchedFiles);
            }
            float animBorderDp = dialog.borderWidthDp;
            if (dialog.animBorder && animBorderDp <= 0) animBorderDp = 2f;
            if ((dialog.animBorder && !dialog.rainbowAnim && animBorderDp > 0) || OverlayPatchModel.needsBlink(dialog)) {
                blinkListener = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpBlink", ps);
                emitSmaliClass(context, patchDir, smaliFile, blinkListener, OverlayAdvancedSmali.blinkSmali(blinkListener), protectCode, logger, patchedFiles);
            }
            if (OverlayPatchModel.needsWave(dialog, animBorderDp)) {
                waveRgb = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpRgb", ps);
                String waveTick = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpRgbTick", ps);
                emitSmaliClass(context, patchDir, smaliFile, waveRgb, OverlayWaveSmali.waveRgbSmali(waveRgb, waveTick), protectCode, logger, patchedFiles);
                emitSmaliClass(context, patchDir, smaliFile, waveTick, OverlayWaveSmali.waveTickSmali(waveTick, waveRgb), protectCode, logger, patchedFiles);
            }
            if (OverlayPatchModel.needsDismiss(dialog)) {
                dismissListener = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpDismiss", ps);
                emitSmaliClass(context, patchDir, smaliFile, dismissListener, OverlayListenerSmali.dismissSmali(dismissListener), protectCode, logger, patchedFiles);
            }
            if (dialog.draggable) {
                dragListener = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpDrag", ps);
                emitSmaliClass(context, patchDir, smaliFile, dragListener, OverlayMediaSmali.dragListenerSmali(dragListener), protectCode, logger, patchedFiles);
            }
            if (OverlayPatchModel.hasVideo(dialog)) {
                videoHelper = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpVideo", ps);
                emitSmaliClass(context, patchDir, smaliFile, videoHelper, OverlayMediaSmali.videoViewSmali(videoHelper), protectCode, logger, patchedFiles);
            }
            if (dialog.countdown && !dialog.advanced && dialog.countdownSeconds > 0) {
                countdownHelper = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpCountdown", ps);
                emitSmaliClass(context, patchDir, smaliFile, countdownHelper, OverlayMediaSmali.countdownSmali(countdownHelper), protectCode, logger, patchedFiles);
            }
            if (OverlayPatchModel.hasAudio(dialog) && !OverlayPatchModel.hasVideo(dialog)) {
                audioHelper = OverlayPatchModel.targetTypeDesc(classDescriptor, "$mpAudio", ps);
                emitSmaliClass(context, patchDir, smaliFile, audioHelper, OverlayMediaSmali.audioPlayerSmali(audioHelper), protectCode, logger, patchedFiles);
            }
        }

        if (protectCode && emitHelpersNow) {
            StringBuilder helperClass = new StringBuilder();
            helperClass.append(".class public ").append(ps.helperClassDesc).append("\n");
            helperClass.append(".super Ljava/lang/Object;\n\n");
            helperClass.append(OverlaySmaliText.decodeHelperMethodSmali(ps)).append("\n");
            boolean hasToast = toast != null;
            boolean hasDialog = dialog != null;
            if (hasToast && hasDialog) {
                helperClass.append(OverlayToastSmali.toastHelperSmali(toast, ps, ps.toastMethod)).append("\n");
                helperClass.append(OverlayDialogSmali.dialogHelperSmali(ps.helperClassDesc, dialog, urlListener, urlViewListener,
                        noshowListener, blinkListener, dismissListener, fontAssets, waveRgb, dragListener,
                        videoHelper, countdownHelper, audioHelper, ps, ps.dialogMethod)).append("\n");
                helperClass.append(".method public static ").append(ps.entryMethod).append("(Landroid/content/Context;)V\n");
                helperClass.append("    .locals 0\n");
                helperClass.append("    invoke-static {p0}, ").append(ps.helperClassDesc).append("->").append(ps.toastMethod).append("(Landroid/content/Context;)V\n");
                helperClass.append("    invoke-static {p0}, ").append(ps.helperClassDesc).append("->").append(ps.dialogMethod).append("(Landroid/content/Context;)V\n");
                helperClass.append("    return-void\n");
                helperClass.append(".end method\n");
            } else if (hasToast) {
                helperClass.append(OverlayToastSmali.toastHelperSmali(toast, ps, ps.entryMethod));
            } else if (hasDialog) {
                helperClass.append(OverlayDialogSmali.dialogHelperSmali(ps.helperClassDesc, dialog, urlListener, urlViewListener,
                        noshowListener, blinkListener, dismissListener, fontAssets, waveRgb, dragListener,
                        videoHelper, countdownHelper, audioHelper, ps, ps.entryMethod));
            }
            emitSmaliClass(context, patchDir, smaliFile, ps.helperClassDesc, helperClass.toString(), true, logger, patchedFiles);
            if (helperEmitted != null && helperEmitted.length > 0) helperEmitted[0] = true;
        }

        StringBuilder insert = new StringBuilder();
        if (!protectCode) {
            if (toast != null) insert.append(OverlayToastSmali.toastHelperSmali(toast)).append("\n");
            if (dialog != null) {
                insert.append(OverlayDialogSmali.dialogHelperSmali(targetClassDesc, dialog, urlListener, urlViewListener,
                        noshowListener, blinkListener, dismissListener, fontAssets, waveRgb, dragListener,
                        videoHelper, countdownHelper, audioHelper, null, OverlayOptions.DIALOG_HELPER)).append("\n");
            }
        }
        String effectiveFlags = flags.isEmpty() ? "protected" : flags;
        if (resumeMode) {
            insert.append(OverlayWrapperSmali.resumeWrapperSmali(classDescriptor, effectiveFlags, hasOrigMethod, superDescriptor,
                    toast != null, dialog != null, ps));
        } else {
            insert.append(OverlayWrapperSmali.wrapperSmali(classDescriptor, effectiveFlags, toast != null, dialog != null, ps));
        }

        String patched = content;
        if (hasOrigMethod) {
            String origName = resumeMode
                    ? (protectCode ? ps.origRename : "onResume$mpmanager")
                    : (protectCode ? ps.origRename : "onCreate$mpmanager");
            String sig = resumeMode ? "()V" : "(Landroid/os/Bundle;)V";
            patched = matcher.replaceFirst(Matcher.quoteReplacement(matcher.group(1) + "private " + origName + sig));
        }
        if (resumeMode) {
            patched = OverlayWrapperSmali.insertGuardFieldSmali(patched, protectCode ? ps.guardField : "mpResumeOnce");
        }
        if (!patched.endsWith("\n")) patched += "\n";
        patched = patched + insert;
        writeFile(smaliFile, patched);
        patchedFiles.add(smaliFile);
        debugLog.accept("patched " + smaliFile.getName() + ", generated smali:\n" + OverlaySmaliText.shorten(insert.toString()));
        if (logger != null && context != null) {
            logger.logMessage(String.format(texts.get().injectedOverlay(), className));
        }
        return true;
    }

    /** Moved from OverlayInjectorUtil.java:2866-2886. */
    public static Set<String> findDexEntriesForClasses(Context context, File inputApk,
                                                        List<String> classNames, APKLogger logger) throws IOException {
        Set<String> result = new LinkedHashSet<>();
        if (classNames == null || classNames.isEmpty()) return result;
        Opcodes opcodes = Opcodes.getDefault();
        MultiDexContainer<? extends DexBackedDexFile> container = DexFileFactory.loadDexContainer(inputApk, opcodes);
        Set<String> classDescriptors = new LinkedHashSet<>();
        for (String className : classNames) classDescriptors.add("L" + className.replace('.', '/') + ";");
        for (String entryName : container.getDexEntryNames()) {
            MultiDexContainer.DexEntry<? extends DexBackedDexFile> dexEntry = container.getEntry(entryName);
            if (dexEntry == null) continue;
            for (ClassDef classDef : dexEntry.getDexFile().getClasses()) {
                if (classDescriptors.contains(classDef.getType())) {
                    result.add(entryName);
                    break;
                }
            }
        }
        if (logger != null && context != null) logger.logMessage(String.format(texts.get().targetDex(), result.size()));
        return result;
    }

    /** Moved from OverlayInjectorUtil.java:2888-2912. */
    public static int detectDexApi(File inputApk, String entryName, Consumer<String> debugLog) {
        try (ZipFile zin = new ZipFile(inputApk)) {
            FileHeader header = zin.getFileHeader(entryName);
            if (header == null) return 28;
            try (InputStream is = zin.getInputStream(header)) {
                byte[] magic = new byte[8];
                int read = 0;
                while (read < 8) {
                    int n = is.read(magic, read, 8 - read);
                    if (n < 0) break;
                    read += n;
                }
                String m = new String(magic, 0, read, StandardCharsets.US_ASCII);
                debugLog.accept("dex magic for " + entryName + ": " + m.replace("\0", "\\0"));
                if (m.startsWith("dex\n") && m.length() >= 7) {
                    int ver = Integer.parseInt(m.substring(4, 7));
                    int api = VersionMap.mapDexVersionToApi(ver);
                    if (api > 0) return api;
                }
            }
        } catch (Exception e) {
            debugLog.accept("dex version detect failed: " + e);
        }
        return 28;
    }

    /** Moved from OverlayInjectorUtil.java:2914-2922. */
    public static String readFile(File file) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            char[] buf = new char[8192];
            int len;
            while ((len = reader.read(buf)) != -1) sb.append(buf, 0, len);
        }
        return sb.toString();
    }

    /** Moved from OverlayInjectorUtil.java:2924-2930. */
    public static void writeFile(File file, String content) throws IOException {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        try (FileWriter writer = new FileWriter(file)) {
            writer.write(content);
        }
    }

    /** Moved from OverlayInjectorUtil.java:2932-2944. */
    public static void deleteDirectory(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) deleteDirectory(f);
                else //noinspection ResultOfMethodCallIgnored
                    f.delete();
            }
        }
        //noinspection ResultOfMethodCallIgnored
        dir.delete();
    }
}