package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure pin data for the downloadable Android framework APKs: where the
 * archive lives, its size and digest, and the SHA-256 of every entry inside
 * it. No Android dependencies, so host JVM tests can pin these values.
 *
 * <p>The framework APKs used to ship bundled under {@code res/raw}
 * (14 files, 2.4 MiB stored); they now come from a single pinned release
 * asset, downloaded once on first decompile and cached in the same
 * frameworks directory existing installs already use.</p>
 */
public final class FrameworkFiles {

    public static final int MIN_API = 23;
    public static final int MAX_API = 36;

    public static final String ZIP_URL =
            "https://github.com/AbdurazaaqMohammed/MP-Manager/releases/download/native-tools-v1/framework-apks.zip";
    public static final String ZIP_SHA256 =
            "2a7fe97856ef29230b9a5f5cf6f315bb550031c0714bc757a8406336a3ef8ca6";
    public static final long ZIP_SIZE = 2393052L;

    /** Entry name to SHA-256 of that entry, for every supported framework APK. */
    public static final Map<String, String> ENTRY_SHA256;

    static {
        Map<String, String> pins = new LinkedHashMap<>();
        pins.put("android_23.apk", "58143531250dcf3960d57dd5f31e51b80b7b196eae65c46dd6dbb7beb3da7378");
        pins.put("android_24.apk", "093291e07337ba4acab0ce95c1db75ada180f5f09fa431f3901df8932b907260");
        pins.put("android_25.apk", "391026b097b730039b230dd9e456c88c9bd1154dd1ad2e591aa6a7478a44a7f9");
        pins.put("android_26.apk", "41474a4f8752a7f49f95557094ad82d3c65a375256b6aa9a25cc423158efa2b8");
        pins.put("android_27.apk", "d7049128d08b6bb1e1acd8432ad1a39d3bac2e9c0705a05cf547f94a82ff0497");
        pins.put("android_28.apk", "f472901eb3b8a6207e5306ea117b378663234efe1140ddd8a16cad4c9dfc42b0");
        pins.put("android_29.apk", "ba9fe1c7a2a8ff9a7399ff9ffd623f555100f1cc2ba54389a4062ff5953be4f1");
        pins.put("android_30.apk", "2e4a78e00305f37e343aedab9c9f7b6f51a7ab3e1df509730d165e48986240bd");
        pins.put("android_31.apk", "53795de89e0128675bd362b0f5fc88826e37dd8cf827a060c15becfba0360bd5");
        pins.put("android_32.apk", "8026e504d0f67817ca876d5e2e6e7a356d79fe1c54d8dede7c6dc887cf249c20");
        pins.put("android_33.apk", "cc629a90d55f2fba8681deada0b87c7322cb269251d7bc7385e9e01441294a5a");
        pins.put("android_34.apk", "0611da495a4e7853ae0ba71907c59b8e1025c9dc4d64670333a6c249c2341889");
        pins.put("android_35.apk", "1daf2fe6ba4149e03b7ab4107a64ee85021dd28d3a81f139c76e78eed36323a3");
        pins.put("android_36.apk", "a10351f5cbb9f0e45cad95fbeda37178b8d1ff8a3cec223a3d188301d0d743ee");
        ENTRY_SHA256 = Collections.unmodifiableMap(pins);
    }

    private FrameworkFiles() {
    }

    public static boolean isSupportedApi(int apiLevel) {
        return apiLevel >= MIN_API && apiLevel <= MAX_API;
    }

    /**
     * Clamps a requested API level into the supported range, preserving the
     * pre-download behaviour for legacy selections (the framework picker
     * includes 22, which always decoded against android_23.apk).
     */
    public static int clampApiLevel(int apiLevel) {
        return Math.max(MIN_API, Math.min(MAX_API, apiLevel));
    }

    /**
     * Entry name for a supported API level, e.g. {@code android_31.apk}
     * (the same naming the bundled resources used).
     *
     * @throws IllegalArgumentException if {@code apiLevel} is unsupported;
     *                                  callers that accept legacy picks should
     *                                  pass the level through
     *                                  {@link #clampApiLevel(int)} first.
     */
    public static String entryNameForApi(int apiLevel) {
        if (!isSupportedApi(apiLevel)) {
            throw new IllegalArgumentException("Unsupported framework API level: " + apiLevel);
        }
        return "android_" + apiLevel + ".apk";
    }

    /** Pinned SHA-256 for a supported API level, or null when unsupported. */
    public static String sha256ForApi(int apiLevel) {
        return isSupportedApi(apiLevel) ? ENTRY_SHA256.get(entryNameForApi(apiLevel)) : null;
    }

    /** Pinned SHA-256 for an exact entry name, or null when not allowlisted. */
    public static String sha256ForEntry(String entryName) {
        return entryName == null ? null : ENTRY_SHA256.get(entryName);
    }

    /**
     * True only for the exact pinned entry names. Equality against the pin
     * map is what makes extraction zip-slip safe: no directories, no
     * traversal segments and no neighbouring files can ever match.
     */
    public static boolean isAllowlistedEntry(String entryName) {
        return entryName != null && ENTRY_SHA256.containsKey(entryName);
    }
}
