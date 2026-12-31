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

    /** Strips trailing numeric duplicate-download markers like {@code " (1)"} for extension lookup. */
    public String stripDuplicateSuffix(String fileName) {
        if (fileName == null) return "";
        String n = fileName.trim();
        while (n.endsWith(")") && n.contains("(")) {
            int open = n.lastIndexOf('(');
            String inside = n.substring(open + 1, n.length() - 1).trim();
            if (inside.isEmpty()) break;
            boolean digits = true;
            for (int i = 0; i < inside.length(); i++) {
                if (!Character.isDigit(inside.charAt(i))) { digits = false; break; }
            }
            if (!digits) break;
            n = n.substring(0, open).trim();
        }
        return n;
    }




    /** Original L2376: split-package suffix chain. */
    public boolean isSplitPackageSuffix(String lowerName) {
        if (lowerName == null) return false;
        return lowerName.endsWith(".apks") || lowerName.endsWith(".xapk")
            || lowerName.endsWith(".aspk") || lowerName.endsWith(".apkm");
    }


}
