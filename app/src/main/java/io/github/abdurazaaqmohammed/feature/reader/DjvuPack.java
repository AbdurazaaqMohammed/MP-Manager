package io.github.abdurazaaqmohammed.feature.reader;

import android.content.Context;
import android.os.Build;

import java.io.File;

/**
 * Downloads the optional DjVuLibre engine after user consent.
 * Verifies each pinned archive before extracting the device libraries.
 * The source archive and build instructions accompany the release assets.
 */
public final class DjvuPack {

    public static final String LIBDJVU_VERSION = "3.5.27-4-mp16k1";
    private static final String RELEASE_URL =
            "https://github.com/AbdurazaaqMohammed/MP-Manager/releases/download/tool-packs-v1/";
    public static final String LIBDJVU_URL = RELEASE_URL + "libdjvu-16k-v1.aar";
    public static final long LIBDJVU_SIZE = 2_339_947L;
    public static final String LIBDJVU_SHA256 =
            "de71f2bade649bc05796f5183039d12c27e0b18277b3fbc7957606ad6a36e9fd";

    public static final String JNI_VERSION = "0.1.4-mp16k1";
    public static final String JNI_URL = RELEASE_URL + "djvulibre-jni-16k-v1.aar";
    public static final long JNI_SIZE = 96_233L;
    public static final String JNI_SHA256 =
            "9ebec7ac8369fe1cbd954a6e157ffacd1183f1f3b2099aa6059fad0ceed00600";

    public static final String PACK_NAME = "djvulibre-" + LIBDJVU_VERSION;
    public static final String LIBDJVU_NAME = "libdjvu.so";
    public static final String JNI_NAME = "libdjvulibrejni.so";

    private static boolean nativeLoaded;

    private DjvuPack() {}

    public static String primaryAbi() {
        String[] abis = Build.SUPPORTED_ABIS;
        return abis != null && abis.length > 0 ? abis[0] : null;
    }

    private static File packDir(Context context) {
        return new File(ReaderPackDownloader.packsDir(context), PACK_NAME);
    }

    public static File libdjvuFile(Context context) {
        return new File(packDir(context), LIBDJVU_NAME);
    }

    public static File jniFile(Context context) {
        return new File(packDir(context), JNI_NAME);
    }

    public static boolean isInstalled(Context context) {
        File core = libdjvuFile(context);
        File jni = jniFile(context);
        return core.isFile() && core.length() > 0 && jni.isFile() && jni.length() > 0;
    }

    /** Download both pinned AARs and extract the ABI libraries. Caller thread does IO. */
    public static void ensureInstalled(Context context, ReaderPackDownloader.Progress progress)
            throws Exception {
        String abi = primaryAbi();
        if (abi == null) throw new java.io.IOException("Unsupported ABI");
        File dir = packDir(context);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new java.io.IOException("Cannot create DjVuLibre pack dir");
        }
        File coreAar = ReaderPackDownloader.downloadAar(context, LIBDJVU_URL, LIBDJVU_SIZE,
                LIBDJVU_SHA256, PACK_NAME + "-libdjvu", progress, true);
        try {
            extractAbiLib(coreAar, abi, LIBDJVU_NAME, new File(dir, LIBDJVU_NAME));
        } finally {
            coreAar.delete();
        }
        File jniAar = ReaderPackDownloader.downloadAar(context, JNI_URL, JNI_SIZE,
                JNI_SHA256, PACK_NAME + "-djvulibrejni", progress, true);
        try {
            extractAbiLib(jniAar, abi, JNI_NAME, new File(dir, JNI_NAME));
        } finally {
            jniAar.delete();
        }
    }

    private static void extractAbiLib(File aar, String abi, String libName, File out)
            throws Exception {
        File tmp = new File(out.getAbsolutePath() + ".part");
        tmp.delete();
        if (!ReaderPackDownloader.extractEntry(aar, "jni/" + abi + "/" + libName, tmp)) {
            throw new java.io.IOException("DjVuLibre pack has no " + abi + " library");
        }
        out.delete();
        if (!tmp.renameTo(out)) {
            tmp.delete();
            throw new java.io.IOException("Cannot publish DjVuLibre library");
        }
        try {
            out.setReadable(true, false);
            out.setWritable(false, false);
        } catch (Exception ignored) {
        }
    }

    /** Load libdjvu first, then the JNI bridge that needs it, exactly once. */
    public static synchronized void loadNative(Context context) {
        if (nativeLoaded) return;
        System.load(libdjvuFile(context).getAbsolutePath());
        System.load(jniFile(context).getAbsolutePath());
        nativeLoaded = true;
    }
}
