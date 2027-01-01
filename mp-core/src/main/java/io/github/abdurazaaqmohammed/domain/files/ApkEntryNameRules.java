package io.github.abdurazaaqmohammed.domain.files;

import java.util.Locale;

/**
 * Pure APK entry-name rules extracted from
 * feature/files/AxmlBulkReplaceEngine.java (card AXML-1b-1).
 * Rows: hasApkExtension :663-665, isApkSignatureEntry :667-675.
 */
public final class ApkEntryNameRules {

    private ApkEntryNameRules() {
    }

    /**
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:663-665.
     */
    public static boolean hasApkExtension(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(".apk");
    }

    /**
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:667-675.
     */
    public static boolean isApkSignatureEntry(String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        if (!upper.startsWith("META-INF/")) return false;
        String rest = upper.substring("META-INF/".length());
        if (rest.contains("/")) return false;
        return rest.equals("MANIFEST.MF") || rest.startsWith("SIG-")
                || rest.endsWith(".SF") || rest.endsWith(".RSA")
                || rest.endsWith(".DSA") || rest.endsWith(".EC");
    }
}