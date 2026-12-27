package io.github.abdurazaaqmohammed.domain.tools.process;

/**
 * Per-owner remembered foreground state with bounded dumpsys fallback backoff.
 * Obtain a fresh instance per owning service or session.
 */
public interface ForegroundTrackerPort {
    long INITIAL_DUMPSYS_INTERVAL_MS = 2000L;
    long MAX_DUMPSYS_INTERVAL_MS = 30000L;

    boolean onActivityResumed(String pkg, String cls, long timestampMs);

    boolean onActivityPaused(String pkg, String cls, long timestampMs);

    DumpsysComponent currentComponent();

    boolean isDumpsysDue(long nowMs);

    void recordDumpsysAttempt(long nowMs, DumpsysComponent found);

    long nextDumpsysDueMs();

    long currentDumpsysIntervalMs();

    void reset();
}
