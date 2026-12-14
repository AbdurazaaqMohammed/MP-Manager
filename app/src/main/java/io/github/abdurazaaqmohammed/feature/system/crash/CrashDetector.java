package io.github.abdurazaaqmohammed.feature.system.crash;

import io.github.abdurazaaqmohammed.util.misc.LogcatReader;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lite LogFox-style crash detector
 * (https://github.com/F0x1d/LogFox, GPL-3.0).
 * <p>
 * Watches a stream of {@link LogcatReader.LogLine} lines and assembles them
 * into {@link AppCrash}es using the same detection rules as LogFox:
 * <ul>
 *   <li><b>Java</b> - tag {@code AndroidRuntime} opening with
 *       {@code FATAL EXCEPTION: }; the package is read from the
 *       {@code Process: com.example.app, PID: ...} line.</li>
 *   <li><b>JNI</b> - a debugger tag ({@code DEBUG*}) opening with the
 *       {@code *** *** *** ...} dump header; the package is read from
 *       {@code >>> com.example.app <<<} markers.</li>
 *   <li><b>ANR</b> - tag {@code ActivityManager} opening with
 *       {@code ANR in }.</li>
 * </ul>
 * Crash bursts can interleave with other output, so each source keeps
 * collecting lines within its time window (or same PID) until the burst ends.
 * <p>
 * <b>Deliberate deviation from upstream:</b> collection is capped at
 * {@link #MAX_COLLECTION_MS} and {@link #MAX_COLLECTED_LINES}. LogFox's
 * same-PID rule can otherwise collect forever on a noisy PID (e.g.
 * {@code system_server} during an ANR storm); here an over-cap burst is
 * flushed as one crash instead.
 */
public final class CrashDetector {

    public interface Listener {
        void onCrash(AppCrash crash);
    }

    /** Max wall/line-clock span of one collected burst before it is flushed. */
    public static final long MAX_COLLECTION_MS = 5_000L;

    /** Max lines held for one burst before it is flushed. */
    public static final int MAX_COLLECTED_LINES = 1_000;

    private static final AtomicLong nextId = new AtomicLong(0);

    private final List<Listener> listeners = new ArrayList<>();
    private final CrashSource javaSource = new JavaCrashSource();
    private final CrashSource jniSource = new JniCrashSource();
    private final CrashSource anrSource = new AnrCrashSource();

    /** Crash types currently collected; replaced copy-on-write, never mutated in place. */
    private volatile EnumSet<CrashType> enabledTypes = EnumSet.allOf(CrashType.class);

    public void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    /**
     * Restricts collection to the given types (null = none). Disabled types
     * are neither collected nor emitted; a burst in progress for a type that
     * becomes disabled is discarded.
     */
    public synchronized void setEnabledTypes(EnumSet<CrashType> enabled) {
        enabledTypes = enabled == null || enabled.isEmpty()
                ? EnumSet.noneOf(CrashType.class)
                : EnumSet.copyOf(enabled);
    }

    /** Returns a copy of the currently enabled crash types. */
    public synchronized EnumSet<CrashType> getEnabledTypes() {
        return enabledTypes.isEmpty()
                ? EnumSet.noneOf(CrashType.class)
                : EnumSet.copyOf(enabledTypes);
    }

    public void setTypeEnabled(CrashType type, boolean enabled) {
        synchronized (this) {
            EnumSet<CrashType> copy = getEnabledTypes();
            if (enabled) copy.add(type);
            else copy.remove(type);
            enabledTypes = copy;
        }
    }

    public boolean isTypeEnabled(CrashType type) {
        return type != null && enabledTypes.contains(type);
    }

    /**
     * Feed one logcat line. Detected crashes are emitted to listeners
     * synchronously on the calling thread.
     */
    public void process(LogcatReader.LogLine line) {
        if (line == null) return;
        process(javaSource, line);
        process(jniSource, line);
        process(anrSource, line);
    }

    private void process(CrashSource source, LogcatReader.LogLine line) {
        if (!isTypeEnabled(source.crashType())) {
            source.cancelCollecting();
            return;
        }
        source.process(line);
    }

    /** Flush any in-progress crash collection, e.g. when the stream ends. */
    public void flush() {
        flush(javaSource);
        flush(jniSource);
        flush(anrSource);
    }

    private void flush(CrashSource source) {
        if (!isTypeEnabled(source.crashType())) {
            source.cancelCollecting();
            return;
        }
        AppCrash crash = source.flush();
        if (crash != null) emit(crash);
    }

    private void emit(AppCrash crash) {
        for (Listener l : new ArrayList<>(listeners)) {
            l.onCrash(crash);
        }
    }

    private abstract class CrashSource {
        private boolean collecting;
        private long collectionStartTime;
        private LogcatReader.LogLine firstLine;
        private final List<LogcatReader.LogLine> collected = new ArrayList<>();

        abstract CrashType crashType();

        /** Milliseconds to keep collecting after the burst goes quiet. */
        long timeBufferMs() {
            return 0;
        }

        abstract boolean isFirstLine(LogcatReader.LogLine line);

        /** Keep only the lines that belong to this crash kind. */
        abstract void filterLines(List<LogcatReader.LogLine> lines);

        abstract String extractPackageName(List<LogcatReader.LogLine> lines);

        /**
         * Deliberate burst cap (deviation from upstream LogFox): a burst
         * spanning more than {@link #MAX_COLLECTION_MS} (by wall clock or by
         * the log lines' own timestamps) or more than
         * {@link #MAX_COLLECTED_LINES} lines is flushed instead of collecting
         * forever via the same-PID rule.
         */
        boolean isOverCap(LogcatReader.LogLine line) {
            if (collected.size() >= MAX_COLLECTED_LINES) return true;
            long wallElapsed = System.currentTimeMillis() - collectionStartTime;
            if (wallElapsed >= MAX_COLLECTION_MS) return true;
            return firstLine != null && line != null
                    && line.timeMs - firstLine.timeMs >= MAX_COLLECTION_MS;
        }

        boolean shouldContinueCollecting(LogcatReader.LogLine line) {
            if (isOverCap(line)) return false;
            if (collectionStartTime + timeBufferMs() > System.currentTimeMillis()) return true;
            LogcatReader.LogLine first = firstLine;
            return first != null && first.pid != null && first.pid.equals(line.pid);
        }

        void process(LogcatReader.LogLine line) {
            if (!collecting) {
                tryStart(line);
                return;
            }
            if (shouldContinueCollecting(line)) {
                collected.add(line);
                if (isOverCap(line)) {
                    AppCrash crash = emitCrash();
                    collecting = false;
                    firstLine = null;
                    if (crash != null) CrashDetector.this.emit(crash);
                }
                return;
            }
            AppCrash crash = emitCrash();
            collecting = false;
            firstLine = null;
            // The line that ended this burst may itself start a new crash.
            tryStart(line);
            if (crash != null) CrashDetector.this.emit(crash);
        }

        /** Drop any in-progress burst without emitting it. */
        void cancelCollecting() {
            collecting = false;
            firstLine = null;
            collected.clear();
        }

        /** End collection now (stream end). */
        AppCrash flush() {
            if (!collecting) return null;
            collecting = false;
            firstLine = null;
            AppCrash crash = emitCrash();
            collected.clear();
            return crash;
        }

        private void tryStart(LogcatReader.LogLine line) {
            if (isFirstLine(line)) {
                collecting = true;
                collectionStartTime = System.currentTimeMillis();
                firstLine = line;
                collected.clear();
                collected.add(line);
            }
        }

        private AppCrash emitCrash() {
            filterLines(collected);
            if (collected.isEmpty()) return null;
            LogcatReader.LogLine first = collected.get(0);
            AppCrash crash = new AppCrash(
                    nextId.getAndIncrement(), extractPackageName(collected), crashType(),
                    first.timeMs, new ArrayList<>(collected));
            collected.clear();
            return crash;
        }
    }

    private final class JavaCrashSource extends CrashSource {
        @Override CrashType crashType() { return CrashType.JAVA; }

        @Override boolean isFirstLine(LogcatReader.LogLine line) {
            return "AndroidRuntime".equals(line.tag)
                    && line.content != null
                    && line.content.startsWith("FATAL EXCEPTION: ");
        }

        @Override void filterLines(List<LogcatReader.LogLine> lines) {
            lines.removeIf(l -> !"AndroidRuntime".equals(l.tag));
        }

        @Override String extractPackageName(List<LogcatReader.LogLine> lines) {
            // Second line format: "Process: com.example.app, PID: 12345"
            if (lines.size() < 2) return "unknown";
            String content = lines.get(1).content;
            if (content == null) return "unknown";
            final String prefix = "Process: ";
            if (!content.startsWith(prefix)) return "unknown";
            int comma = content.indexOf(',');
            if (comma == -1) return content.substring(prefix.length()).trim();
            return content.substring(prefix.length(), comma).trim();
        }
    }

    private final class JniCrashSource extends CrashSource {
        @Override CrashType crashType() { return CrashType.JNI; }

        /** JNI dumps stay interleaved for a while; keep collecting for 1s. */
        @Override long timeBufferMs() { return 1000; }

        @Override boolean isFirstLine(LogcatReader.LogLine line) {
            return line.tag != null && line.tag.startsWith("DEBUG")
                    && HEADER.equals(line.content);
        }

        @Override boolean shouldContinueCollecting(LogcatReader.LogLine line) {
            // A new dump header ends this crash even inside the time window.
            if (line.tag != null && line.tag.startsWith("DEBUG")
                    && HEADER.equals(line.content)) return false;
            return super.shouldContinueCollecting(line);
        }

        @Override void filterLines(List<LogcatReader.LogLine> lines) {
            lines.removeIf(l -> l.tag == null || !l.tag.startsWith("DEBUG"));
        }

        @Override String extractPackageName(List<LogcatReader.LogLine> lines) {
            // Look for a line containing: >>> com.example.app <<<
            for (LogcatReader.LogLine l : lines) {
                String content = l.content;
                if (content == null) continue;
                int start = content.indexOf(PACKAGE_START);
                int end = content.indexOf(PACKAGE_END);
                if (start != -1 && end != -1 && start < end) {
                    return content.substring(start + PACKAGE_START.length(), end).trim();
                }
            }
            return "unknown";
        }

        private static final String HEADER =
                "*** *** *** *** *** *** *** *** *** *** *** *** *** *** *** ***";
        private static final String PACKAGE_START = ">>> ";
        private static final String PACKAGE_END = " <<<";
    }

    private final class AnrCrashSource extends CrashSource {
        @Override CrashType crashType() { return CrashType.ANR; }

        @Override boolean isFirstLine(LogcatReader.LogLine line) {
            return "ActivityManager".equals(line.tag)
                    && line.content != null
                    && line.content.startsWith("ANR in ");
        }

        @Override void filterLines(List<LogcatReader.LogLine> lines) {
            lines.removeIf(l -> !"ActivityManager".equals(l.tag));
        }

        @Override String extractPackageName(List<LogcatReader.LogLine> lines) {
            // First line format: "ANR in com.example.app" or "ANR in com.example.app (reason)"
            if (lines.isEmpty()) return "unknown";
            String content = lines.get(0).content;
            if (content == null) return "unknown";
            final String prefix = "ANR in ";
            if (!content.startsWith(prefix)) return "unknown";
            String rest = content.substring(prefix.length());
            int paren = rest.indexOf(" (");
            if (paren != -1) rest = rest.substring(0, paren);
            return rest.trim();
        }
    }
}
