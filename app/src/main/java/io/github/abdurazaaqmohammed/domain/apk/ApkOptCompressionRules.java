package io.github.abdurazaaqmohammed.domain.apk;

import net.lingala.zip4j.model.enums.CompressionLevel;

import java.util.zip.Deflater;

/**
 * Compression mapping rules for the APK merge flow.
 * The class keeps no Android dependencies.
 */
public final class ApkOptCompressionRules {

    /** Verbatim from ui.apk.MergeUtil.APK_COMPRESS_LEVEL_KEY, line 73. */
    public static final String APK_COMPRESS_LEVEL_KEY = "apk_compress_level";

    /** Instance handle for UI callers; static-call sites are gate-banned. */
    public static final ApkOptCompressionRules defaultInstance = new ApkOptCompressionRules();

    private ApkOptCompressionRules() {
    }

    /**
     * Verbatim from ui.apk.MergeUtil.toDeflaterLevel, lines 95-109.
     * Maps a zip4j compression level to a java.util.zip deflater level.
     */
    public static int toDeflaterLevel(CompressionLevel level) {
        if (level == null) return Deflater.DEFAULT_COMPRESSION;
        return switch (level) {
            case NO_COMPRESSION -> Deflater.NO_COMPRESSION;
            case FASTEST -> Deflater.BEST_SPEED;
            case FASTER -> 2;
            case FAST -> 3;
            case MEDIUM_FAST -> 4;
            case NORMAL -> Deflater.DEFAULT_COMPRESSION;
            case HIGHER -> 7;
            case MAXIMUM -> 8;
            case PRE_ULTRA, ULTRA -> Deflater.BEST_COMPRESSION;
            default -> Deflater.DEFAULT_COMPRESSION;
        };
    }
}