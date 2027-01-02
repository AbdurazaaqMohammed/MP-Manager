package io.github.abdu.re.api;

import android.content.Context;

import io.github.abdu.domain.re.ApkSignToolsTexts;
import io.github.abdu.domain.re.DexDialogTexts;
import io.github.abdu.domain.re.DexToolsTexts;
import io.github.abdu.domain.re.FastDexPatchTexts;
import io.github.abdu.domain.re.NativeReTexts;
import io.github.abdu.domain.re.SignToolsTexts;
import io.github.abdu.re.NativeReLibraries;
import io.github.abdu.re.apk.ApkSignatureTools;
import io.github.abdu.re.apk.FastDexPatch;
import io.github.abdu.re.api.SignWrapper;
import io.github.abdu.re.dex.DexTools;
import io.github.abdu.re.impl.DexDialogApiImpl;
import io.github.abdu.re.impl.ReAppBinds;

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
