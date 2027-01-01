package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.re.ApkSignToolsTexts;
import io.github.abdurazaaqmohammed.domain.re.DexDialogTexts;
import io.github.abdurazaaqmohammed.domain.re.DexToolsTexts;
import io.github.abdurazaaqmohammed.domain.re.FastDexPatchTexts;
import io.github.abdurazaaqmohammed.domain.re.NativeReTexts;
import io.github.abdurazaaqmohammed.domain.re.SignToolsTexts;
import io.github.abdurazaaqmohammed.re.NativeReLibraries;
import io.github.abdurazaaqmohammed.re.apk.ApkSignatureTools;
import io.github.abdurazaaqmohammed.re.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.re.dex.DexTools;
import io.github.abdurazaaqmohammed.re.impl.DexDialogApiImpl;
import io.github.abdurazaaqmohammed.re.impl.ReAppBinds;

/**
 * Composition-root bindings for the re-side RB text records and the Frida
 * module table. The app string resources resolve in the app bind target, so
 * this file stays free of app and ui imports. Called only from app.RbTextBindings
 * inside ServiceLocator.init.
 */
public final class RbTextBindings {

    private RbTextBindings() {
    }

    /** Binds the re-side texts. Never call from a consumer class. */
    public static void bind(Context context) {
        FastDexPatch.setTexts(() -> (FastDexPatchTexts) ReAppBinds.invoke("fastDexPatchTexts", context));

        SignWrapper.setTexts(() -> (SignToolsTexts) ReAppBinds.invoke("signToolsTexts", context));

        ApkSignatureTools.setTexts(() -> (ApkSignToolsTexts) ReAppBinds.invoke("apkSignToolsTexts", context));

        DexTools.setTexts(() -> (DexToolsTexts) ReAppBinds.invoke("dexToolsTexts", context));

        DexDialogApiImpl.setTexts(() -> (DexDialogTexts) ReAppBinds.invoke("dexDialogTexts", context));

        NativeReLibraries.texts = () -> (NativeReTexts) ReAppBinds.invoke("nativeReTexts", context);

        FridaConfig.setModules((FridaConfig.Module[]) ReAppBinds.invoke("fridaModules"));
    }
}
