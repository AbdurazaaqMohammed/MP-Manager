package io.github.abdurazaaqmohammed.re.impl;

import android.content.Context;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetPatcher;
import io.github.abdurazaaqmohammed.re.api.FridaGadgetApi;

/** Adapter over the Frida gadget engine bundle steps. */
public final class FridaGadgetApiImpl implements FridaGadgetApi {

    @Override
    public String bundleUrl() {
        return FridaGadgetPatcher.BUNDLE_URL;
    }

    @Override
    public String fridaVersion() {
        return FridaGadgetPatcher.FRIDA_VERSION;
    }

    @Override
    public boolean isBundleReady(Context context) {
        return FridaGadgetPatcher.isBundleReady(context);
    }

    @Override
    public File bundleDir(Context context) {
        return FridaGadgetPatcher.bundleDir(context);
    }

    @Override
    public File fridaDir(Context context) {
        return FridaGadgetPatcher.fridaDir(context);
    }

    @Override
    public boolean isInjectReady(Context context) {
        return FridaGadgetPatcher.isInjectReady(context);
    }

    @Override
    public File injectBinary(Context context) {
        return FridaGadgetPatcher.injectBinary(context);
    }

    @Override
    @Nullable
    public String fridaArchForAbi(String abi) {
        return FridaGadgetPatcher.fridaArchForAbi(abi);
    }

    @Override
    public void unzip(File zip, File dest) throws IOException {
        FridaGadgetPatcher.unzip(zip, dest);
    }

    @Override
    public void xzDecompress(File src, File dest) throws IOException {
        FridaGadgetPatcher.xzDecompress(src, dest);
    }
}
