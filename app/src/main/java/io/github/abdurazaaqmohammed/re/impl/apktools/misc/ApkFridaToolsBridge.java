package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkFridaTools;
import io.github.abdurazaaqmohammed.re.apk.frida.FridaConfig;
import io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetPatcher;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Bridge to Frida gadget checks and APK injection. */
public final class ApkFridaToolsBridge implements ApkFridaTools {

    private final Context context;

    public ApkFridaToolsBridge() {
        this(null);
    }

    public ApkFridaToolsBridge(Context context) {
        this.context = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public boolean hasNativeLibDir(File apk) {
        return apk != null && FridaGadgetPatcher.hasNativeLibDir(apk);
    }

    @Override
    public List<String> gadgetAbis(File apk) throws IOException {
        if (apk == null) return List.of();
        List<String> abis = FridaGadgetPatcher.gadgetAbis(apk);
        return abis == null ? List.of() : List.copyOf(abis);
    }

    @Override
    public boolean isBundleReady() {
        return context != null && FridaGadgetPatcher.isBundleReady(context);
    }

    @Override
    public File injectFridaGadget(File inputApk, List<String> abis, String targetClass) throws Exception {
        if (context == null || inputApk == null) throw new IllegalArgumentException("Context and input APK required");
        return FridaGadgetPatcher.patchApk(context, inputApk, abis, targetClass,
                FridaConfig.load(context), MiscBridgeLogs.NOOP);
    }
}
