package io.github.abdurazaaqmohammed.data.apk.tools;

import com.reandroid.apk.APKLogger;

/** Internal no-op log sink for adapters whose delegate accepts a logger. */
final class ApkToolLoggers {

    static final APKLogger NOOP = new APKLogger() {
        @Override public void logMessage(String msg) { }
        @Override public void logError(String msg, Throwable tr) { }
        @Override public void logVerbose(String msg) { }
    };

    private ApkToolLoggers() {
    }
}
