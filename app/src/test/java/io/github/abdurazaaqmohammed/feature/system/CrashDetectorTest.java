package io.github.abdurazaaqmohammed.feature.system;

import io.github.abdurazaaqmohammed.feature.system.crash.AppCrash;
import io.github.abdurazaaqmohammed.feature.system.crash.CrashDetector;
import io.github.abdurazaaqmohammed.feature.system.crash.CrashType;
import io.github.abdurazaaqmohammed.util.misc.LogcatReader;

import org.junit.Test;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Drives {@link CrashDetector} directly with synthetic log lines; no threads
 * or sleeps. {@code LogLine}'s constructor is package-private to
 * {@code util.misc}, so lines are built reflectively rather than widening
 * that production API for tests.
 */
public class CrashDetectorTest {

    /** Exact JNI dump header the detector matches (16 "***" groups). */
    private static final String JNI_HEADER = "*** ".repeat(16).trim();

    private static long nextLineId;

    private static LogcatReader.LogLine line(String tag, String content, String pid, long timeMs) {
        try {
            Constructor<LogcatReader.LogLine> ctor = LogcatReader.LogLine.class.getDeclaredConstructor(
                    long.class, long.class, String.class, String.class, String.class,
                    String.class, char.class, String.class, String.class);
            ctor.setAccessible(true);
            return ctor.newInstance(nextLineId++, timeMs, "1000", pid, pid, null,
                    'E', tag, content);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static final class Harness {
        final CrashDetector detector = new CrashDetector();
        final List<AppCrash> crashes = new ArrayList<>();

        Harness() {
            detector.addListener(crashes::add);
        }

        void feed(LogcatReader.LogLine... lines) {
            for (LogcatReader.LogLine line : lines) detector.process(line);
        }
    }

    private static void feedJavaBurst(Harness h, long startMs) {
        h.feed(
                line("AndroidRuntime", "FATAL EXCEPTION: main", "123", startMs),
                line("AndroidRuntime", "Process: com.example.app, PID: 123", "123", startMs + 1),
                line("AndroidRuntime", "java.lang.RuntimeException: boom", "123", startMs + 2));
    }

    @Test
    public void javaBurstEmitsOneJavaCrashWithPackage() {
        Harness h = new Harness();
        feedJavaBurst(h, 1_000L);
        // A different-PID line ends the burst.
        h.feed(line("Other", "unrelated", "999", 2_000L));

        assertEquals(1, h.crashes.size());
        AppCrash crash = h.crashes.get(0);
        assertEquals(CrashType.JAVA, crash.crashType);
        assertEquals("com.example.app", crash.packageName);
        assertEquals(3, crash.lines.size());
    }

    @Test
    public void jniBurstEmitsJniCrashWithPackage() {
        Harness h = new Harness();
        h.feed(
                line("DEBUG", JNI_HEADER, "555", 1_000L),
                line("DEBUG", ">>> com.example.jni <<<", "555", 1_001L),
                line("DEBUG", "backtrace:", "555", 1_002L));
        h.detector.flush();

        assertEquals(1, h.crashes.size());
        AppCrash crash = h.crashes.get(0);
        assertEquals(CrashType.JNI, crash.crashType);
        assertEquals("com.example.jni", crash.packageName);
    }

    @Test
    public void anrBurstEmitsAnrCrashWithPackage() {
        Harness h = new Harness();
        h.feed(
                line("ActivityManager", "ANR in com.example.anr", "777", 1_000L),
                line("ActivityManager", "Reason: Input dispatching timed out", "777", 1_001L));
        h.feed(line("Other", "unrelated", "999", 2_000L));

        assertEquals(1, h.crashes.size());
        AppCrash crash = h.crashes.get(0);
        assertEquals(CrashType.ANR, crash.crashType);
        assertEquals("com.example.anr", crash.packageName);
    }

    @Test
    public void disabledTypeEmitsNothing() {
        Harness h = new Harness();
        h.detector.setTypeEnabled(CrashType.JAVA, false);
        feedJavaBurst(h, 1_000L);
        h.feed(line("Other", "unrelated", "999", 2_000L));
        h.detector.flush();

        assertTrue(h.crashes.isEmpty());

        Harness none = new Harness();
        none.detector.setEnabledTypes(EnumSet.noneOf(CrashType.class));
        feedJavaBurst(none, 1_000L);
        none.detector.flush();
        assertTrue(none.crashes.isEmpty());
    }

    @Test
    public void burstCapFlushesOverLongSamePidBurst() {
        Harness h = new Harness();
        h.feed(line("AndroidRuntime", "FATAL EXCEPTION: main", "42", 1_000L));
        for (int i = 1; i <= CrashDetector.MAX_COLLECTED_LINES + 5; i++) {
            h.feed(line("AndroidRuntime", "line " + i, "42", 1_000L + i));
        }

        // Flushed by the line cap alone, without flush() or a burst-ending line.
        assertEquals(1, h.crashes.size());
        assertEquals(CrashDetector.MAX_COLLECTED_LINES, h.crashes.get(0).lines.size());

        h.detector.flush();
        assertEquals(1, h.crashes.size());
    }

    @Test
    public void burstCapFlushesLongRunningBurst() {
        Harness h = new Harness();
        h.feed(line("AndroidRuntime", "FATAL EXCEPTION: main", "42", 0L));
        // Same PID, but the line clock jumps past the duration cap.
        h.feed(line("AndroidRuntime", "late line", "42", CrashDetector.MAX_COLLECTION_MS + 1_000L));

        assertEquals(1, h.crashes.size());
        assertEquals(CrashType.JAVA, h.crashes.get(0).crashType);
    }

    @Test
    public void nonCrashLinesEmitNothing() {
        Harness h = new Harness();
        h.feed(
                line("SomeTag", "ordinary log line", "100", 1_000L),
                line("AndroidRuntime", "Shutting down VM", "100", 1_001L),
                line("ActivityManager", "Start proc com.example.app", "100", 1_002L),
                line("DEBUG", "not a tombstone header", "100", 1_003L));
        h.detector.flush();

        assertTrue(h.crashes.isEmpty());
    }
}
