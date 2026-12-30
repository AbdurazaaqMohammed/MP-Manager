package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;

/**
 * Frida gadget engine bundle API for the download dialogs. Exposes the
 * engine's plain file and URL steps with no UI types. The host UI owns the
 * progress dialog and the prompts; this interface answers where the engine
 * files live and how to unpack them.
 */
public interface FridaGadgetApi {

    /** Official engine bundle download URL. */
    String bundleUrl();

    /** Frida release used for the non-arm64 gadgets and the inject binary. */
    String fridaVersion();

    /** True when the three engine bundle files are in the cache. */
    boolean isBundleReady(Context context);

    /** Cache directory holding the engine bundle files. */
    File bundleDir(Context context);

    /** Cache directory holding every Frida engine file. */
    File fridaDir(Context context);

    /** True when the frida-inject binary and the agent script are cached. */
    boolean isInjectReady(Context context);

    /** Downloaded frida-inject binary for this device's ABI. */
    File injectBinary(Context context);

    /** Frida release arch folder for an ABI, or null when unsupported. */
    @Nullable
    String fridaArchForAbi(String abi);

    /** Extracts a zip archive into dest. Guards against entry escapes. */
    void unzip(File zip, File dest) throws IOException;

    /** Decompresses an xz file into dest. */
    void xzDecompress(File src, File dest) throws IOException;
}
