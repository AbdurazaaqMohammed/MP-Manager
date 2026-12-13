package io.github.abdurazaaqmohammed.re;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java pin/entry logic for the optional Capstone and Ghidra native
 * libraries (modelled on {@code RiveRuntimeFiles}).
 *
 * <p>No Android types are used here so host JVM tests can exercise the
 * supported-ABI list, per-ABI zip pins, entry allowlists and SHA-256 digests
 * directly. The download/load behaviour that needs Android lives in
 * {@link NativeReLibraries}.</p>
 *
 * <p>Pins are for the per-ABI {@code native-re-<abi>.zip} archives on the
 * {@code native-tools-v1} GitHub release: the exact zip size/SHA-256 and the
 * SHA-256 of every extracted file inside it (the stripped
 * {@code libmp_capstone_jni.so}, the 64-bit-only {@code libmp_ghidra.so} and
 * the four AArch64 SLEIGH spec files, identical across the two 64-bit ABIs).</p>
 */
public final class NativeReFiles {

    /** GitHub release the pinned per-ABI zips are hosted on. */
    public static final String RELEASE_BASE_URL =
            "https://github.com/AbdurazaaqMohammed/MP-Manager/releases/download/native-tools-v1";

    public static final String CAPSTONE_LIB_NAME = "libmp_capstone_jni.so";
    public static final String GHIDRA_LIB_NAME = "libmp_ghidra.so";

    /** Zip entry prefix holding the Ghidra language spec files. */
    public static final String SPEC_ENTRY_PREFIX = "ghidra/";

    /** ABI directory names with a pinned zip (same four as RiveRuntimeFiles). */
    public static final String[] ABIS = {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"};

    /** The four SLEIGH spec file names inside {@code ghidra/}. */
    public static final String[] SPEC_FILES = {
            "AARCH64.cspec", "AARCH64.ldefs", "AARCH64.pspec", "AARCH64.sla"
    };

    /** SHA-256 of each spec file, keyed by bare file name (same on both 64-bit ABIs). */
    public static final Map<String, String> SPEC_SHA256;

    static {
        Map<String, String> specs = new LinkedHashMap<>();
        specs.put("AARCH64.cspec",
                "c629661d03e935e9b143bc52168775304b4b6c2e751d7496a80e9f6651598053");
        specs.put("AARCH64.ldefs",
                "772dcc907edd8752b90d18f79d0e4d70d70dba6351ea3fe9ce16255819efb177");
        specs.put("AARCH64.pspec",
                "0aa7e7007413856a94e881c87b0b6c9f5a9b939497545b80add13a9fc9d0b0e8");
        specs.put("AARCH64.sla",
                "0e02c76ad321a45b9f3c30b0c4bee3821ae15be3428dd4e6278c1da6a367b307");
        SPEC_SHA256 = Collections.unmodifiableMap(specs);
    }

    private NativeReFiles() {
    }

    public static boolean isSupportedAbi(String abi) {
        if (abi == null) return false;
        for (String known : ABIS) {
            if (known.equals(abi)) return true;
        }
        return false;
    }

    /**
     * First supported ABI in {@code supported} (device preference order, whose
     * head is normally the process ABI), or null when none is pinned.
     */
    public static String chooseAbi(String[] supported) {
        if (supported == null) return null;
        for (String abi : supported) {
            if (isSupportedAbi(abi)) return abi;
        }
        return null;
    }

    /** True when the pinned zip for this ABI also carries the Ghidra core. */
    public static boolean supportsGhidra(String abi) {
        return "arm64-v8a".equals(abi) || "x86_64".equals(abi);
    }

    /** Zip file name for an ABI (e.g. {@code native-re-arm64-v8a.zip}), or null. */
    public static String zipFileNameForAbi(String abi) {
        if (!isSupportedAbi(abi)) return null;
        return "native-re-" + abi + ".zip";
    }

    /** Download URL of the pinned zip for an ABI, or null for an unsupported ABI. */
    public static String zipUrlForAbi(String abi) {
        String name = zipFileNameForAbi(abi);
        return name == null ? null : RELEASE_BASE_URL + "/" + name;
    }

    /** Pinned SHA-256 of the whole zip archive for an ABI, or null. */
    public static String zipSha256ForAbi(String abi) {
        if (abi == null) return null;
        switch (abi) {
            case "arm64-v8a":
                return "da5cce97b61d98eb43d45900611dc9b14dcbab6b282ee95bf8a0bf16923c9f6d";
            case "armeabi-v7a":
                return "69f7db421f74fbb9a0c78cbefab2712ec81d08de48de2e9c4a225943b8d331c7";
            case "x86":
                return "7340cc6c98c60628f0cf0e2a5f04f932ce5cd3ccf5f9ea90dd64e1f4fb187a60";
            case "x86_64":
                return "e57d10828bb143d347ff46c4a31b73c5c4eb2a417a351411be40ff80ea1bfbc6";
            default:
                return null;
        }
    }

    /** Exact size of the pinned zip in bytes for an ABI, or -1 when unsupported. */
    public static long zipSizeForAbi(String abi) {
        if (abi == null) return -1L;
        switch (abi) {
            case "arm64-v8a":
                return 2319196L;
            case "armeabi-v7a":
                return 558036L;
            case "x86":
                return 579632L;
            case "x86_64":
                return 2378467L;
            default:
                return -1L;
        }
    }

    /** Pinned SHA-256 of the stripped {@code libmp_capstone_jni.so} for an ABI, or null. */
    public static String capstoneSha256ForAbi(String abi) {
        if (abi == null) return null;
        switch (abi) {
            case "arm64-v8a":
                return "9ac6ea01925a27a3dece1fb7087cd170707be8843ee49f848d5b15d96348fd32";
            case "armeabi-v7a":
                return "21aa39f2f71bbf1484629d746f93140c55ee905f1bb645667eacd8c41ef887f0";
            case "x86":
                return "b2a62e503c5b719d31ee2589bfe82238c6af017a9b726bfd6b0fa69330125286";
            case "x86_64":
                return "4df56efe0a161137bf2ec782701ad8069ac524f05400ae72ebb9bb2fbdb0c25d";
            default:
                return null;
        }
    }

    /**
     * Pinned SHA-256 of the stripped {@code libmp_ghidra.so} for an ABI, or null
     * on the 32-bit ABIs (which ship no Ghidra core) and for unknown ABIs.
     */
    public static String ghidraSha256ForAbi(String abi) {
        if (abi == null) return null;
        switch (abi) {
            case "arm64-v8a":
                return "78dddcf7411dc6ca8f9174bf82e2a5322e11cdbaab931db9212ffb63c59a3225";
            case "x86_64":
                return "21d37fe776b6196402701320c27a7f34888ccba122ad3dc94cda73853f34ed2a";
            default:
                return null;
        }
    }

    /** Pinned SHA-256 for a bare spec file name, or null for an unknown spec. */
    public static String specSha256ForFile(String fileName) {
        return fileName == null ? null : SPEC_SHA256.get(fileName);
    }

    /**
     * Exact extraction allowlist for an ABI's zip: zip entry name mapped to the
     * pinned SHA-256 of its contents. The Capstone library is always present;
     * the Ghidra library and the four spec files only join on the 64-bit ABIs.
     * Returns null for an unsupported ABI.
     */
    public static Map<String, String> expectedEntries(String abi) {
        if (!isSupportedAbi(abi)) return null;
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put(CAPSTONE_LIB_NAME, capstoneSha256ForAbi(abi));
        if (supportsGhidra(abi)) {
            entries.put(GHIDRA_LIB_NAME, ghidraSha256ForAbi(abi));
            for (String spec : SPEC_FILES) {
                entries.put(SPEC_ENTRY_PREFIX + spec, SPEC_SHA256.get(spec));
            }
        }
        return Collections.unmodifiableMap(entries);
    }

    /** True when {@code data} hashes (SHA-256, lowercase hex) to {@code expectedSha256}. */
    public static boolean verifyBytes(byte[] data, String expectedSha256) {
        if (data == null || expectedSha256 == null) return false;
        return expectedSha256.equals(sha256Hex(data));
    }

    public static String sha256Hex(byte[] data) {
        MessageDigest digest = newSha256();
        digest.update(data);
        return hex(digest.digest());
    }

    /** Streaming SHA-256 match for a file (RiveRuntimeFiles.matches shape). */
    public static boolean matches(File file, String expectedSha256) {
        if (file == null || expectedSha256 == null || !file.isFile()) return false;
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            MessageDigest digest = newSha256();
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            return expectedSha256.equals(hex(digest.digest()));
        } catch (Exception e) {
            return false;
        }
    }

    /** ELF magic check; the loader would reject anything else anyway. */
    public static boolean looksLikeElf(File file) {
        if (file == null) return false;
        try (InputStream input = new FileInputStream(file)) {
            byte[] magic = new byte[4];
            if (input.read(magic) != 4) return false;
            return magic[0] == 0x7F && magic[1] == 'E' && magic[2] == 'L' && magic[3] == 'F';
        } catch (IOException e) {
            return false;
        }
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(String.format(Locale.ROOT, "%02x", value & 0xFF));
        }
        return result.toString();
    }
}
