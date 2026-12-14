package io.github.abdurazaaqmohammed.feature.system.crash;

import io.github.abdurazaaqmohammed.util.misc.LogcatReader;

import java.util.Collections;
import java.util.List;

/**
 * One detected crash, lite port of LogFox's {@code AppCrash}.
 * Holds the package that crashed, the crash type (Java / JNI / ANR) and the
 * logcat lines that make up the crash dump.
 */
public class AppCrash {
    public final long id;
    public final String packageName;
    public final CrashType crashType;
    public final long dateAndTime;
    public final List<LogcatReader.LogLine> lines;

    public AppCrash(long id, String packageName, CrashType crashType,
                    long dateAndTime, List<LogcatReader.LogLine> lines) {
        this.id = id;
        this.packageName = packageName == null ? "unknown" : packageName;
        this.crashType = crashType;
        this.dateAndTime = dateAndTime;
        this.lines = lines == null ? Collections.emptyList() : Collections.unmodifiableList(lines);
    }

    /** First line of the crash dump, useful as a preview. */
    public LogcatReader.LogLine firstLine() {
        return lines.isEmpty() ? null : lines.get(0);
    }
}
