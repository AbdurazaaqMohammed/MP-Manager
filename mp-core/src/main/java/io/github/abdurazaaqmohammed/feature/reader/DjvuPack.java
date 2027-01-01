package io.github.abdurazaaqmohammed.feature.reader;

import android.content.Context;
import android.os.Build;

import java.io.File;

/**
 * Optional DjVuLibre engine pack (GPL-2.0+), following the Rive pattern:
 * the axet Java wrapper (a few KiB) ships in the APK, but the native
 * libraries do not. On first DJVU open the user consents to downloading
 * the two pinned Maven Central AARs; only {@code libdjvu.so} and
 * {@code libdjvulibrejni.so} for the device ABI are kept, each AAR
 * verified by size + SHA-256 before extraction.
 */
public final class DjvuPack {

    public static final String LIBDJVU_VERSION = "3.5.27-4";
    public static final String LIBDJVU_URL = "https://repo1.maven.org/maven2/com/github/axet/libdjvu/"
            + LIBDJVU_VERSION + "/libdjvu-" + LIBDJVU_VERSION + ".aar";
    public static final long LIBDJVU_SIZE = 3_259_575L;
    public static final String LIBDJVU_SHA256 =
            "f85a2ea3e1b76f0d011e8566215aaf66c8fe1874da1804c35a00e4ae1018848d";

    public static final String JNI_VERSION = "0.1.4";
    public static final String JNI_URL = "https://repo1.maven.org/maven2/com/github/axet/djvulibre/"
            + JNI_VERSION + "/djvulibre-" + JNI_VERSION + ".aar";
    public static final long JNI_SIZE = 115_365L;
    public static final String JNI_SHA256 =
            "9b09e06acc4b786e5362e3245c8bca0b805883385646203df00f1e80ef65ae6d";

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
                LIBDJVU_SHA256, PACK_NAME + "-libdjvu", progress);
        try {
            extractAbiLib(coreAar, abi, LIBDJVU_NAME, new File(dir, LIBDJVU_NAME));
        } finally {
            coreAar.delete();
        }
        File jniAar = ReaderPackDownloader.downloadAar(context, JNI_URL, JNI_SIZE,
                JNI_SHA256, PACK_NAME + "-djvulibrejni", progress);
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
