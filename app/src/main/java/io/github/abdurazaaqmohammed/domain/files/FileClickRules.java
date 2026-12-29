package io.github.abdurazaaqmohammed.domain.files;

import java.util.Locale;

/**
 * Pure click-branch conditions from dispatchFileClick (FileOpener L2276-2419).
 * Move the expressions only. Do not add platform imports here.
 * Null returns false, or the empty string for name normalization.
 */
public final class FileClickRules {

    public static final FileClickRules defaultInstance = new FileClickRules();

    private FileClickRules() {
    }

    /** Original L2277: lower-case the name; null maps to the empty string. */
    public String normalizeName(String fileName) {
        return fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
    }

    /** Original L2290-2296: plain-text suffix chain in the text-editor branch. */
    public boolean isPlainTextSuffix(String lowerName) {
        if (lowerName == null) return false;
        return lowerName.endsWith(".txt") || lowerName.endsWith(".json")
            || lowerName.endsWith(".java") || lowerName.endsWith(".smali") || lowerName.endsWith(".pro")
            || lowerName.endsWith(".gradle") || lowerName.endsWith(".properties") || lowerName.endsWith(".prop")
            || lowerName.endsWith(".conf") || lowerName.endsWith(".cfg") || lowerName.endsWith(".ini")
            || lowerName.endsWith(".log") || lowerName.endsWith(".csv")
            || lowerName.endsWith(".yaml") || lowerName.endsWith(".yml") || lowerName.endsWith(".toml")
            || lowerName.endsWith(".rc");
    }

    /** Original L2304: image suffixes plus the /dev/block/ path check. */
    public boolean isImageSuffixOrDevBlock(String lowerName, boolean isDevBlockPath) {
        if (isDevBlockPath) return true;
        if (lowerName == null) return false;
        return lowerName.endsWith(".img") || lowerName.endsWith(".iso");
    }

    /** Original L2314: payload suffix chain before the payload bytes check. */
    public boolean isPayloadSuffix(String lowerName) {
        if (lowerName == null) return false;
        return "payload.bin".equals(lowerName) || lowerName.endsWith(".bin") || lowerName.endsWith(".payload");
    }

    /** Original L2376: split-package suffix chain. */
    public boolean isSplitPackageSuffix(String lowerName) {
        if (lowerName == null) return false;
        return lowerName.endsWith(".apks") || lowerName.endsWith(".xapk")
            || lowerName.endsWith(".aspk") || lowerName.endsWith(".apkm");
    }

    /** Original L2394: database extension chain before the sidecar branch. */
    public boolean isDatabaseExtension(String ext) {
        if (ext == null) return false;
        return ext.equals(".db") || ext.equals(".sqlite") || ext.equals(".sqlite3") || ext.equals(".db3");
    }

    /** Original L2289 and L2340 etc.: extension list match moved from FileUtils.matchExt. */
    public boolean matchesAnyExtension(String ext, String[] extensions) {
        if (ext == null || extensions == null) return false;
        for (String candidate : extensions) {
            if (ext.equals(candidate)) return true;
        }
        return false;
    }
}
