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




    /** Original L2376: split-package suffix chain. */
    public boolean isSplitPackageSuffix(String lowerName) {
        if (lowerName == null) return false;
        return lowerName.endsWith(".apks") || lowerName.endsWith(".xapk")
            || lowerName.endsWith(".aspk") || lowerName.endsWith(".apkm");
    }


}
