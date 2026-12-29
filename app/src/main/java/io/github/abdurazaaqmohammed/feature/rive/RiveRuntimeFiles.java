package io.github.abdurazaaqmohammed.feature.rive;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/**
 * Pure-Java pin/entry logic for the optional Rive native library
 * (modelled on {@code CodecPackFiles} / {@code DatabaseRuntimeLibs}).
 *
 * <p>No Android types are used here so host JVM tests can exercise the
 * supported-ABI list, AAR entry paths and SHA-256 pins directly. The
 * download/load behaviour that needs Android lives in
 * {@link RiveRuntimeLibs}.</p>
 *
 * <p>Pins are for {@code app.rive:rive-android:11.17.2} on Maven Central:
 * AAR size/SHA-256 and the per-ABI {@code librive-android.so} digests inside
 * that AAR.</p>
 */
public final class RiveRuntimeFiles {

    public static final String VERSION = "11.17.2";

    public static final String AAR_URL =
            "https://repo1.maven.org/maven2/app/rive/rive-android/"
                    + VERSION + "/rive-android-" + VERSION + ".aar";

    public static final String AAR_SHA256 =
            "f50bd4b7a5279b00189742fcdf2ad610d081c93f5294182b640f9b3f7c65abfd";

    /** Exact size of the pinned AAR in bytes; downloads must match it exactly. */
    public static final long AAR_SIZE = 14026408L;

    public static final String LIB_NAME = "librive-android.so";

    /** ABI directory names inside the pinned AAR (same order as CodecPackFiles). */
    public static final String[] ABIS = {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"};

    /** SHA-256 of {@code jni/<abi>/librive-android.so} in the pinned AAR, keyed by ABI. */
    public static final Map<String, String> LIB_SHA256;

    static {
        Map<String, String> hashes = new LinkedHashMap<>();
        hashes.put("arm64-v8a",
                "b75eb26c59bf65d78b697c1ae9f8543dd373e4a208f826ca7852ea44db0e742a");
        hashes.put("armeabi-v7a",
                "96f64996d77a8caccab402cdab85e800e1f3ef64b0645e95740b527204c33cea");
        hashes.put("x86",
                "c080662e25094aa927d12e555124440f2370cc3e81dbc373a93587fa42c07107");
        hashes.put("x86_64",
                "759f8808a18fd675af2588ed1d3555233606075fd65d0c92c44ff4cc7c0aa85a");
        LIB_SHA256 = Collections.unmodifiableMap(hashes);
    }

    private RiveRuntimeFiles() {
    }

    public static boolean isSupportedAbi(String abi) {
        return abi != null && LIB_SHA256.containsKey(abi);
    }

    /**
     * First supported ABI in {@code supported} (device preference order,
     * whose head is normally the process ABI), or null when none is pinned.
     */
    public static String chooseAbi(String[] supported) {
        if (supported == null) return null;
        for (String abi : supported) {
            if (isSupportedAbi(abi)) return abi;
        }
        return null;
    }

    /** Fixed AAR entry name for an ABI, or null for an unsupported ABI. */
    public static String aarEntryForAbi(String abi) {
        if (!isSupportedAbi(abi)) return null;
        return "jni/" + abi + "/" + LIB_NAME;
    }

    /** Pinned SHA-256 for an ABI's library, or null for an unsupported ABI. */
    public static String sha256ForAbi(String abi) {
        return abi == null ? null : LIB_SHA256.get(abi);
    }

    /** True when {@code data} hashes (SHA-256, lowercase hex) to {@code expectedSha256}. */
    public static boolean verifyBytes(byte[] data, String expectedSha256) {
        if (data == null || expectedSha256 == null) return false;
        return expectedSha256.equals(sha256Hex(data));
    }

    public static String sha256Hex(byte[] data) {
        MessageDigest digest = HashUtil.newSha256();
        digest.update(data);
        return HashUtil.toHex(digest.digest());
    }

    /** Streaming SHA-256 match for a file (CodecPackFiles.matches shape). */
    public static boolean matches(File file, String expectedSha256) {
        if (file == null || expectedSha256 == null || !file.isFile()) return false;
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            MessageDigest digest = HashUtil.newSha256();
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            return expectedSha256.equals(HashUtil.toHex(digest.digest()));
        } catch (Exception e) {
            return false;
        }
    }

    /** ELF magic check; the loader would reject anything else anyway. */
    public static boolean looksLikeElf(File file) {
        return FileUtils.hasElfMagic(file);
    }
}
