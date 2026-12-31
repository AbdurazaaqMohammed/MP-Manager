package io.github.abdurazaaqmohammed.domain.files;

import org.apache.commons.io.FilenameUtils;

import java.util.Locale;

/**
 * Pure rules for open-target decisions.
 * Derives the builtin default key from a file name.
 * Detects compare-diff file names.
 * Use these rules from feature code. Do not add Android imports here.
 */
public final class OpenTargetRules {

    /** Shared instance for adapter call sites. */
    public static final OpenTargetRules defaultInstance = new OpenTargetRules();

    private OpenTargetRules() {
    }

    /**
     * Return true when the file name ends with .mtcr or .dexdiff.
     * The check ignores case. Null returns false.
     */
    public static boolean isCompareDiffName(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mtcr") || lower.endsWith(".dexdiff");
    }

    /**
     * Build the builtin default key for a file name.
     * Use the lowercased alphanumeric extension in the key.
     * A missing or empty extension maps to "noext".
     */
    public static String builtinDefaultKey(String fileName) {
        String ext = FilenameUtils.getExtension(fileName);
        if (ext == null) ext = "";
        ext = ext.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (ext.isEmpty()) ext = "noext";
        return "openwith_builtin_" + ext;
    }
}