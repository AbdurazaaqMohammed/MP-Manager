package io.github.abdurazaaqmohammed.domain.apk.tools;

/** Counts of candidate methods found by a log-injection pre-scan. */
public record ApkLogInjectScan(int dexFiles, int classes, int methods, String packageName, boolean empty) {
    public ApkLogInjectScan {
        packageName = packageName == null ? "" : packageName;
    }
}
