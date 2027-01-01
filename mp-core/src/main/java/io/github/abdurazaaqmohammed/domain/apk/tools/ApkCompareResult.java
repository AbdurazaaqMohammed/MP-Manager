package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * Report text and archive content flags from comparing two APKs.
 */
public record ApkCompareResult(
        String reportText,
        boolean hasDex1,
        boolean hasDex2,
        boolean hasArsc1,
        boolean hasArsc2) {
    public ApkCompareResult {
        reportText = reportText == null ? "" : reportText;
    }

}
