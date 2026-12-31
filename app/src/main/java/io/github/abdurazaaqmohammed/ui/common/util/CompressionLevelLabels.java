package io.github.abdurazaaqmohammed.ui.common.util;

import android.content.Context;

import io.github.abdurazaaqmohammed.MPManager.R;

import net.lingala.zip4j.model.enums.CompressionLevel;

import java.util.HashMap;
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
}
