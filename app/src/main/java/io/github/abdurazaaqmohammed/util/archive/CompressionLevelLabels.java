package io.github.abdurazaaqmohammed.util.archive;

import android.content.Context;

import io.github.abdurazaaqmohammed.MPManager.R;

import net.lingala.zip4j.model.enums.CompressionLevel;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Localized display labels for the zip4j {@link CompressionLevel} dropdowns.
 *
 * The stored preference value stays the enum token (cl.name()) so saved
 * settings, language switches and MCP writers keep working. Only the shown
 * text is localized: English keeps the bare enum name, zh-rCN appends a
 * Chinese hint ("FASTEST · 最快") through per-level string resources that
 * take the enum name as %1$s. Unknown enum values (a future zip4j upgrade)
 * fall back to the raw name, so the dropdown can never crash.
 */
public final class CompressionLevelLabels {

    private static final Map<String, Integer> LABELS = new HashMap<>();
    private static final List<String> APK_LEVELS = Collections.unmodifiableList(
            Arrays.asList("NO_COMPRESSION", "FASTEST", "NORMAL", "ULTRA"));
    private static final List<String> ZIP_LEVELS = Collections.unmodifiableList(
            Arrays.asList("NO_COMPRESSION", "FASTEST", "NORMAL", "ULTRA"));

    static {
        LABELS.put("NO_COMPRESSION", R.string.compress_level_no_compression);
        LABELS.put("FASTEST", R.string.compress_level_fastest);
        LABELS.put("FASTER", R.string.compress_level_faster);
        LABELS.put("FAST", R.string.compress_level_fast);
        LABELS.put("MEDIUM_FAST", R.string.compress_level_medium_fast);
        LABELS.put("NORMAL", R.string.compress_level_normal);
        LABELS.put("HIGHER", R.string.compress_level_higher);
        LABELS.put("MAXIMUM", R.string.compress_level_maximum);
        LABELS.put("PRE_ULTRA", R.string.compress_level_pre_ultra);
        LABELS.put("ULTRA", R.string.compress_level_ultra);
    }

    private CompressionLevelLabels() {
    }

    /** Display label for a level; unknown names fall back to the raw token. */
    public static String label(Context context, CompressionLevel level) {
        return label(context, level.name());
    }

    /** Display label for a stored token; unknown names fall back to the raw token. */
    public static String label(Context context, String storedName) {
        Integer res = LABELS.get(storedName);
        if (res == null) return storedName;
        return context.getString(res, storedName);
    }

    /** True when the token has a localized label resource. */
    public static boolean hasLabel(String storedName) {
        return LABELS.containsKey(storedName);
    }

    /** All zip4j tokens that have a label; used by tests and future callers. */
    public static java.util.Set<String> labeledNames() {
        return java.util.Collections.unmodifiableSet(LABELS.keySet());
    }

    /** Streamlined APK compression choices where each option has a distinct output. */
    public static List<String> apkLevels() {
        return APK_LEVELS;
    }

    /** Streamlined ZIP compression choices where each option serves a distinct purpose. */
    public static List<String> zipLevels() {
        return ZIP_LEVELS;
    }

    /** Maps any saved compression token outside the four streamlined choices to NO_COMPRESSION. */
    public static String normalizeApkLevel(String storedName) {
        return normalizeLevel(storedName);
    }

    /** Maps any saved compression token outside the four streamlined choices to NO_COMPRESSION. */
    public static String normalizeZipLevel(String storedName) {
        return normalizeLevel(storedName);
    }

    private static String normalizeLevel(String storedName) {
        if ("FASTEST".equals(storedName) || "NORMAL".equals(storedName) || "ULTRA".equals(storedName)) {
            return storedName;
        }
        return "NO_COMPRESSION";
    }

    /** Original label for an APK compression option, falling back to NO_COMPRESSION for legacy tokens. */
    public static String apkLabel(Context context, String storedName) {
        String normalized = normalizeApkLevel(storedName);
        return context == null ? normalized : label(context, normalized);
    }

    /** Original label for a ZIP compression option, falling back to NO_COMPRESSION for legacy tokens. */
    public static String zipLabel(Context context, String storedName) {
        String normalized = normalizeZipLevel(storedName);
        return context == null ? normalized : label(context, normalized);
    }

    /**
     * Maps the four exposed compression tokens to tuned zip4j engine levels (0 / 2 / 5 / 7)
     * for the best speed-to-size tradeoff while preserving saved preference token names.
     */
    public static CompressionLevel toZip4jLevel(CompressionLevel level) {
        if (level == null) return CompressionLevel.NO_COMPRESSION;
        return switch (level) {
            case FASTEST -> CompressionLevel.FASTER;
            case NORMAL -> CompressionLevel.NORMAL;
            case ULTRA -> CompressionLevel.MAXIMUM;
            default -> CompressionLevel.NO_COMPRESSION;
        };
    }
}
