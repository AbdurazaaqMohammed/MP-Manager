package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkIl2CppTools;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkInjectionTarget;
import io.github.abdurazaaqmohammed.re.apk.Il2CppDumperUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Bridge to il2cppdumper capability checks, targets, and APK patching. */
public final class ApkIl2CppToolsBridge implements ApkIl2CppTools {

    private final Context context;

    public ApkIl2CppToolsBridge() {
        this(null);
    }

    public ApkIl2CppToolsBridge(Context context) {
        this.context = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public boolean hasIl2Cpp(File apk) {
        return apk != null && Il2CppDumperUtil.hasIl2Cpp(apk);
    }

    @Override
    public List<String> dumpableAbis(File apk) throws IOException {
        if (apk == null) return List.of();
        List<String> abis = Il2CppDumperUtil.dumpableAbis(apk);
        return abis == null ? List.of() : List.copyOf(abis);
    }

    @Override
    public List<ApkInjectionTarget> listTargets(File apk) {
        if (context == null || apk == null) return List.of();
        List<Il2CppDumperUtil.Target> found = Il2CppDumperUtil.listTargets(context, apk);
        List<ApkInjectionTarget> out = new ArrayList<>();
        if (found != null) {
            for (Il2CppDumperUtil.Target t : found) {
                if (t != null) out.add(new ApkInjectionTarget(t.className, t.kind));
            }
        }
        return out;
    }

    @Override
    public String findInjectionTarget(File apk) {
        if (context == null || apk == null) return null;
        return Il2CppDumperUtil.findInjectionTarget(context, apk);
    }

    @Override
    public File patchIl2CppApk(File inputApk, List<String> abis, String targetClass,
                               boolean injectProvider) throws Exception {
        if (inputApk == null) throw new IllegalArgumentException("Input APK is required");
        return Il2CppDumperUtil.patchApk(context, inputApk, abis, targetClass, injectProvider, MiscBridgeLogs.NOOP);
    }

    @Override
    public File patchIl2CppApk(File inputApk, List<String> abis, String targetClass,
                               boolean injectProvider, java.util.function.Consumer<String> log) throws Exception {
        if (inputApk == null) throw new IllegalArgumentException("Input APK is required");
        return Il2CppDumperUtil.patchApk(context, inputApk, abis, targetClass, injectProvider, toLogger(log));
    }

    private static com.reandroid.apk.APKLogger toLogger(java.util.function.Consumer<String> log) {
        if (log == null) return MiscBridgeLogs.NOOP;
        return new com.reandroid.apk.APKLogger() {
            @Override public void logMessage(String msg) { log.accept(msg); }
            @Override public void logError(String msg, Throwable tr) {
                String suffix = tr != null && tr.getMessage() != null && !tr.getMessage().isEmpty()
                        ? ": " + tr.getMessage() : "";
                log.accept(String.valueOf(msg) + suffix);
            }
            @Override public void logVerbose(String msg) { log.accept(msg); }
        };
    }
}
