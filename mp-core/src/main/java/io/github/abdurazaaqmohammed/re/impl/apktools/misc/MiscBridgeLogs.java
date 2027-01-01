package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import com.reandroid.apk.APKLogger;

/** Internal log sink for bridge delegates that require a non-null logger. */
final class MiscBridgeLogs {

    static final APKLogger NOOP = new APKLogger() {
        @Override public void logMessage(String msg) { }
        @Override public void logError(String msg, Throwable tr) { }
        @Override public void logVerbose(String msg) { }
    };

    private MiscBridgeLogs() {
    }
}
