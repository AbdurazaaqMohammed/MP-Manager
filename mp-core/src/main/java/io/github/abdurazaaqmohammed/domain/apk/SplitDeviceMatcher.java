package io.github.abdurazaaqmohammed.domain.apk;

import java.io.File;
import java.util.Locale;

/**
 * Device split matching rules for the APK merge flow.
 * The class keeps no Android dependencies.
 */
public final class SplitDeviceMatcher {

    private SplitDeviceMatcher() {
    }

    /**
     * Matches a split entry name against device facts.
     * Pass dpi, ABIs, and language explicitly.
     * Verbatim core of both former duplicates.
     */
    public static boolean matchesDevice(String entryName, int dpi, String[] abis, String lang) {
        String lower = entryName.toLowerCase(Locale.US);
        String shortName = new File(lower).getName();
        if (shortName.equals("base.apk")) return true;
        boolean looksLikeConfig = shortName.contains("config.")
                || shortName.contains("split_config")
                || shortName.contains("density")
                || shortName.contains("language")
                || shortName.contains("dpi")
                || shortName.contains("arm")
                || shortName.contains("x86")
                || shortName.contains("mips");
        if (!looksLikeConfig) return true;
        String bucket = dpi <= 120 ? "ldpi" : dpi <= 160 ? "mdpi" : dpi <= 213 ? "tvdpi"
                : dpi <= 320 ? "xhdpi" : dpi <= 480 ? "xxhdpi" : "xxxhdpi";
        String normalized = lower.replace('_', '-');
        String bucketDash = bucket.replace('_', '-');
        if (normalized.contains(bucketDash) || lower.contains("nodpi")) return true;
        if (abis != null) {
            for (String abi : abis) {
                if (abi == null) continue;
                String a = abi.toLowerCase(Locale.US);
                String alt = a.replace('-', '_');
                String alt2 = a.replace('_', '-');
                if (lower.contains(a) || lower.contains(alt) || normalized.contains(alt2)) {
                    return true;
                }
            }
        }
        if (lang != null && !lang.isEmpty()) {
            String l = lang.toLowerCase(Locale.US);
            if (lower.contains("config." + l) || lower.contains("config_" + l)
                    || lower.contains("-" + l + ".") || lower.contains("_" + l + ".")) {
                return true;
            }
        }
        return false;
    }
}
