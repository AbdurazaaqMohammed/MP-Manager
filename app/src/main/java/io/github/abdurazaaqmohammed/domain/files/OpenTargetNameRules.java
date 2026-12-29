package io.github.abdurazaaqmohammed.domain.files;

import java.util.Locale;

/**
 * Pure suffix and file-name rules extracted from FileOpener.java.
 * Each rule uses only String values and returns boolean.
 * Comments give the original line in FileOpener.java.
 * Expressions are copied verbatim from the original lines noted per method.
 */
public final class OpenTargetNameRules {

    public static final OpenTargetNameRules defaultInstance = new OpenTargetNameRules();

    private OpenTargetNameRules() {
    }

    /**
     * Payload dispatch name check.
     * Original: FileOpener.java L280 and L2314:
     *   ("payload.bin".equals(lowerName) || lowerName.endsWith(".bin") || lowerName.endsWith(".payload"))
     */
    public boolean isPayloadName(String lowerName) {
        return "payload.bin".equals(lowerName) || lowerName.endsWith(".bin") || lowerName.endsWith(".payload");
    }

    /**
     * SQLite journal sidecar suffix check.
     * Original: FileOpener.java L890 (isDatabaseFile):
     *   if (lower.endsWith("-wal") || lower.endsWith("-shm") || lower.endsWith("-journal")) return false;
     */
    public boolean isDatabaseSidecarName(String lower) {
        return lower.endsWith("-wal") || lower.endsWith("-shm") || lower.endsWith("-journal");
    }

    /**
     * Dedicated office preview extension check.
     * Original: FileOpener.java L1518-1519 (isOfficePreviewName):
     *   return name.endsWith(".xlsx") || name.endsWith(".pptx")
     *           || name.endsWith(".xlsx.zip") || name.endsWith(".pptx.zip");
     */
    public boolean isOfficePreviewName(String name) {
        return name.endsWith(".xlsx") || name.endsWith(".pptx")
                || name.endsWith(".xlsx.zip") || name.endsWith(".pptx.zip");
    }

    /**
     * JVM class-file name check.
     * Original: FileOpener.java L1827-1828 (isClassFileName):
     *   return fileName != null
     *           && fileName.toLowerCase(Locale.ROOT).endsWith(".class");
     */
    public boolean isClassFileName(String fileName) {
        return fileName != null
                && fileName.toLowerCase(Locale.ROOT).endsWith(".class");
    }
}
