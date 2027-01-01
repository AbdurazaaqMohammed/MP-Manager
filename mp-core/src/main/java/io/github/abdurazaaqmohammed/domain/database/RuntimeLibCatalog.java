package io.github.abdurazaaqmohammed.domain.database;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.util.hash.HashUtil;

/**
 * Catalog of pinned library artifacts and their SHA-256 digests.
 *
 * <p>Extracted verbatim from
 * {@code feature/database/DatabaseRuntimeLibs.java}
 * (origin lines 53–126 for constants and maps, 598–606 for pickAbi,
 * 609–612 for rocksJniFileName, 635–637 for looksLikeElf,
 * 625–633 for sha256 body rewritten at row 626).</p>
 */
public final class RuntimeLibCatalog {

    private RuntimeLibCatalog() {
    }

    // -------------------------------------------------------------------- versions

    /** Extracted from origin line 53. */
    public static final String REALM_VERSION = "10.19.0";
    /** Extracted from origin line 54. */
    public static final String ROCKSDB_VERSION = "11.14.0";
    /** Extracted from origin line 55. */
    public static final String H2_VERSION = "1.4.200";

    // ------------------------------------------------------------------- artifacts

    /** Extracted from origin lines 57–62. */
    public static final String REALM_AAR =
            "realm-android-library-" + REALM_VERSION + ".aar";
    /** Extracted from origin lines 59–60. */
    public static final String REALM_AAR_URL = "https://repo1.maven.org/maven2/io/realm/"
            + "realm-android-library/" + REALM_VERSION + "/" + REALM_AAR;
    /** Extracted from origin lines 61–62. */
    public static final String REALM_AAR_SHA256 =
            "2a54afec5cdf79240037707accbf1b964ee06290b83fc1ed1748352d3faebc58";

    /** Extracted from origin lines 64–69. */
    public static final String ROCKSDB_AAR =
            "rocksdb-android-" + ROCKSDB_VERSION + ".aar";
    /** Extracted from origin lines 66–67. */
    public static final String ROCKSDB_AAR_URL = "https://repo1.maven.org/maven2/io/maryk/"
            + "rocksdb/rocksdb-android/" + ROCKSDB_VERSION + "/" + ROCKSDB_AAR;
    /** Extracted from origin lines 68–69. */
    public static final String ROCKSDB_AAR_SHA256 =
            "9478aee376de26620946fd948a5d804c22262fd31c89336b313144d95c45757c";

    /** Extracted from origin lines 71–75. */
    public static final String H2_JAR = "h2-" + H2_VERSION + ".jar";
    /** Extracted from origin lines 72–73. */
    public static final String H2_JAR_URL = "https://repo1.maven.org/maven2/com/h2database/"
            + "h2/" + H2_VERSION + "/" + H2_JAR;
    /** Extracted from origin lines 74–75. */
    public static final String H2_JAR_SHA256 =
            "3ad9ac4b6aae9cd9d3ac1c447465e1ed06019b851b893dd6a8d76ddb6d85bca6";

    // ---------------------------------------------------------------- max bytes

    /** Extracted from origin lines 77–79. */
    public static final long MAX_REALM_AAR_BYTES = 64L * 1024 * 1024;
    /** Extracted from origin lines 78–79. */
    public static final long MAX_ROCKSDB_AAR_BYTES = 96L * 1024 * 1024;
    /** Extracted from origin lines 79. */
    public static final long MAX_H2_JAR_BYTES = 16L * 1024 * 1024;

    // -------------------------------------------------------- native library list

    /**
     * Native libraries inside the RocksDB AAR, in safe preload order (leaves first).
     * Extracted from origin lines 81–85.
     */
    public static final String[] ROCKSDB_LIBS = {
            "libc++_shared.so", "libbz2.so", "liblz4.so", "libsnappy.so",
            "libzstd.so", "librocksdb.so", "librocksdbjni.so",
    };

    // --------------------------------------------------------- per-abi SHA-256 maps

    /**
     * SHA-256 of jni/&lt;abi&gt;/librealm-jni.so inside the pinned Realm AAR.
     * Extracted from origin lines 88, 94–97.
     */
    public static final Map<String, String> REALM_LIB_SHA256 = new LinkedHashMap<>();

    /**
     * SHA-256 of jni/&lt;abi&gt;/&lt;lib&gt; inside the pinned RocksDB AAR,
     * keyed "&lt;abi&gt;/&lt;lib&gt;".
     * Extracted from origin lines 91, 98–125.
     */
    public static final Map<String, String> ROCKSDB_LIB_SHA256 = new LinkedHashMap<>();

    static {
        REALM_LIB_SHA256.put("arm64-v8a", "7693a9d21679f3e230f9f634459ff8102e30bd7ec73a764d7360df216d3099e0");
        REALM_LIB_SHA256.put("armeabi-v7a", "eac1baf6b53bc93a58113c9499540bad38182845893a3309ef69c66016f5959e");
        REALM_LIB_SHA256.put("x86", "28bb4f6174f32eeb9c7f8c5849b7483902d95aa42d9ec71326467b9d360309fb");
        REALM_LIB_SHA256.put("x86_64", "177ecc1fe13a7da1225c9b3ced87da66e7e6099675419d15dc6f09272193c6c9");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/libbz2.so", "cfc529b20b6f348b535ec5c98d7aa1b544a68a30fb74d77fa50ad10702b3d7a5");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/libc++_shared.so", "b5d97c38a728afe28d341cda3369f512d35eaf9c680c1b0563cd6a63e395230f");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/liblz4.so", "3ab07cba6312eecff9c186e68a69ce983f92d6be8b8149d9b1344adc259ba27a");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/librocksdb.so", "62ecfd151cb30a00bcedf4b31de56b901859e331d16e215fe747d679122aaefb");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/librocksdbjni.so", "9b360c7015d032ffc9cd217cbb7f7b05d1c258bb45fc1a944e01f82c8daff4ab");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/libsnappy.so", "949d748a4fa743773f6304518cdf978b2780373c24d06a1ef00a3f96f6364c84");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/libzstd.so", "007266696a7ee1e45e5e77c1c2a5f281b3f02c3641092f8a29d8380d7396c895");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/libbz2.so", "57272252cf127ede80bc5b7c9c44f381609654b78b192eb7e3606054e219197a");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/libc++_shared.so", "38331a1efcb446eb1a0db440a8db8f41fa4fb698d15c061ab8c491426531c2c0");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/liblz4.so", "4b423ab9ce76eb4c75b6b0ffab7829e2e27628214428224409c1ee1b14477f12");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/librocksdb.so", "f866049fc79f6494146fe4cbc581a3109c5bc3051b146d289914a6080b653588");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/librocksdbjni.so", "418f72fc8e82440457bc6f6eba5c17777d55291e1af75007458955a71ed8f90f");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/libsnappy.so", "1b844c64152767c23abfb5a83a7227800a8719080ee761c8745cac22ce374230");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/libzstd.so", "40a5a2118f22ae1ab337fa694c0538cae7355aefbfcf337d387fbd9f2fb47bf8");
        ROCKSDB_LIB_SHA256.put("x86/libbz2.so", "45a8e0c762f60ba7d30bc30fa3bc0a66fe5f615a16cafa6c3eb7fb0850aa9a27");
        ROCKSDB_LIB_SHA256.put("x86/libc++_shared.so", "610038ed52a64e9f050ad7dce363c123cca2237542353afd8930c8d5629b47e7");
        ROCKSDB_LIB_SHA256.put("x86/liblz4.so", "4db36a95fbc991c4d4a2f0751a6b51e26148ac99fd29dfd4bdd4524931df0488");
        ROCKSDB_LIB_SHA256.put("x86/librocksdb.so", "8c50cc705505657bd208b7a2227ed3f066b03da610a2d5480fba87e159cbd884");
        ROCKSDB_LIB_SHA256.put("x86/librocksdbjni.so", "d19db3fd3cd75f8a3d972efa0045b8d3571f5ac143b75f3887d858da718f651c");
        ROCKSDB_LIB_SHA256.put("x86/libsnappy.so", "edf1e2b65739ce63ea73e65721469996ed23c615f8961ed0dd3242f61cbc1fcc");
        ROCKSDB_LIB_SHA256.put("x86/libzstd.so", "c561c4bef06e89b64cc769b904d9c20efae00d3e3db1cde120e8e73914db7f99");
        ROCKSDB_LIB_SHA256.put("x86_64/libbz2.so", "1039b10733e7b03942e42e5fa743a3640df03397779108ff16f7274793a23df7");
        ROCKSDB_LIB_SHA256.put("x86_64/libc++_shared.so", "39faf2d59346e65a18980f207794fab2f1faff8a8de3f087b8319a181fa16fbd");
        ROCKSDB_LIB_SHA256.put("x86_64/liblz4.so", "255f8f9acd9be960a2dc7b9722e94966b2b82f8034cbab3003395c5a9768b6ca");
        ROCKSDB_LIB_SHA256.put("x86_64/librocksdb.so", "0a6ea1ac56cd5f959c31db9c932f4493ad44a9f65c96ea4aa9ee9dc77acbe944");
        ROCKSDB_LIB_SHA256.put("x86_64/librocksdbjni.so", "8c2e8e85e16bf3d8d818c2e52ca9350842a3dfd171d4fde3de2f2a894847faea");
        ROCKSDB_LIB_SHA256.put("x86_64/libsnappy.so", "f161f0e1af523e85f8b5861c020653680991e6e8e1c5f26604d2e2e28ea28f02");
        ROCKSDB_LIB_SHA256.put("x86_64/libzstd.so", "448f149e31c98ad23d2f3a3d28cb05048ad2b2b7fd104977c4b2e5b9c8e731eb");
    }

    /**
     * Extracted verbatim from origin lines 136–145.
     * Copied here so {@code domain.database} does not import from {@code feature.database}.
     */
    public static class UnavailableException extends IOException {
        public UnavailableException(String message) {
            super(message);
        }

        public UnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    // ---------------------------------------------------------- catalog accessors

    /**
     * Pinned RocksDB JNI library name order.
     *
     * <p>Wraps the origin order array at DatabaseRuntimeLibs.java:84-88
     * (A2.md row 1; origin reads at :252,272,277).</p>
     *
     * @return the RocksDB library name order
     */
    public static String[] rocksDbLibs() {
        return ROCKSDB_LIBS;
    }

    /**
     * SHA-256 of the pinned Realm JNI library for an ABI.
     *
     * <p>Wraps the origin map read at DatabaseRuntimeLibs.java:175
     * (A2.md row 1).</p>
     *
     * @param abi device ABI
     * @return the SHA-256 hex digest, or {@code null} when the ABI is unknown
     */
    public static String realmLibSha256(String abi) {
        return REALM_LIB_SHA256.get(abi);
    }

    /**
     * SHA-256 of a pinned RocksDB library inside an ABI.
     *
     * <p>Wraps the origin map read at DatabaseRuntimeLibs.java:290
     * (A2.md row 1).</p>
     *
     * @param abi device ABI
     * @param libName library file name, e.g. {@code librocksdbjni.so}
     * @return the SHA-256 hex digest, or {@code null} when unknown
     */
    public static String rocksDbLibSha256(String abi, String libName) {
        return ROCKSDB_LIB_SHA256.get(abi + "/" + libName);
    }

    /**
     * Whether the pinned catalog covers RocksDB for an ABI.
     *
     * <p>Wraps the origin check at DatabaseRuntimeLibs.java:246
     * (A2.md row 1).</p>
     *
     * @param abi device ABI
     * @return true when the catalog pins RocksDB libraries for the ABI
     */
    public static boolean rocksDbAbiSupported(String abi) {
        return ROCKSDB_LIB_SHA256.containsKey(abi + "/librocksdb.so");
    }

    // -------------------------------------------------------- abi-selection

    /**
     * Returns the first ABI in {@code supportedAbis} for which a known SHA
     * exists for either Realm or RocksDB.
     *
     * <p>Body verbatim from origin line 599.</p>
     *
     * @param supportedAbis device-reported supported ABIs
     * @return the first matching ABI, or {@code null}
     */
    public static String pickAbi(String[] supportedAbis) {
        if (supportedAbis == null) return null;
        for (String abi : supportedAbis) {
            if (REALM_LIB_SHA256.containsKey(abi) || ROCKSDB_LIB_SHA256.containsKey(abi + "/librocksdb.so")) {
                return abi;
            }
        }
        return null;
    }

    /**
     * File name RocksDB's loader hook expects for the JNI library on this device.
     *
     * <p>Body verbatim from origin line 610.</p>
     *
     * @param osArch device os.arch property
     * @return the expected JNI file name
     */
    public static String rocksJniFileName(String osArch) {
        String arch = osArch == null ? "" : osArch.toLowerCase(Locale.ROOT);
        return "librocksdbjni-linux-" + arch + ".so";
    }

    // ------------------------------------------------------ integrity checking

    /**
     * Computes the SHA-256 digest of a file, reusing
     * {@link HashUtil#hashFile(File, String)}.
     *
     * <p>Body rewritten at row 626 to delegate to
     * {@code HashUtil.hashFile(file, "SHA-256")} instead of the
     * inline {@code MessageDigest} loop.  Imports
     * {@code io.github.abdurazaaqmohammed.util.hash.HashUtil} per bake row.</p>
     *
     * @param file the file to hash
     * @return hex SHA-256 digest
     * @throws IOException if the file cannot be read
     */
    public static String sha256(File file) throws Exception {
        return HashUtil.hashFile(file, "SHA-256");
    }
}
