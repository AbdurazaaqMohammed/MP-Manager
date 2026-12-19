package io.github.abdurazaaqmohammed.feature.system;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Pure-Java remembered foreground state fed by UsageStats activity events.
 *
 * <p>UsageStats is queried over a short sliding window, so without this
 * tracker a resume event older than the window is invisible and the caller
 * falls back to {@code dumpsys} on every poll during a stationary session.
 * Remembering the last valid resume (and clearing it on the matching pause)
 * keeps the steady state free of shell spawns.
 *
 * <p>When no trusted UsageStats state exists, the dumpsys fallback is gated
 * by a bounded exponential backoff: repeated unchanged or failed attempts
 * space out from {@link #DUMPSYS_INITIAL_INTERVAL_MS} up to
 * {@link #DUMPSYS_MAX_INTERVAL_MS}, a changed result (or a UsageStats
 * transition) resets the spacing to the initial interval.
 *
 * <p>Not thread-safe beyond the synchronized entry points; the owning
 * service feeds it from a single worker thread.
 */
public final class ForegroundStateTracker {

    public static final long DUMPSYS_INITIAL_INTERVAL_MS = 2000L;
    public static final long DUMPSYS_MAX_INTERVAL_MS = 30000L;

    private String currentPackage;
    private String currentClass;
    private long lastEventTimestamp = Long.MIN_VALUE;
    private String lastEventKey;

    private long nextDumpsysDueMs;
    private long dumpsysIntervalMs = DUMPSYS_INITIAL_INTERVAL_MS;
    private DumpsysActivityParser.Component lastDumpsysComponent;

    /** Records an activity resume. Returns true when the foreground changed. */
    public synchronized boolean onActivityResumed(@Nullable String pkg,
                                                  @Nullable String cls,
                                                  long timestampMs) {
        if (!isUsable(pkg, cls) || !advanceCursor(timestampMs, "R", pkg, cls)) return false;
        if (pkg.equals(currentPackage) && cls.equals(currentClass)) return false;
        currentPackage = pkg;
        currentClass = cls;
        resetDumpsysBackoff();
        return true;
    }

    /**
     * Records an activity pause. Only a pause matching the remembered
     * activity clears it; pauses of other activities are ignored.
     * Returns true when the remembered foreground was cleared.
     */
    public synchronized boolean onActivityPaused(@Nullable String pkg,
                                                 @Nullable String cls,
                                                 long timestampMs) {
        if (pkg == null || pkg.isEmpty() || !advanceCursor(timestampMs, "P", pkg, cls)) return false;
        if (currentPackage == null) return false;
        if (!pkg.equals(currentPackage)) return false;
        if (cls != null && !cls.isEmpty() && !cls.equals(currentClass)) return false;
        currentPackage = null;
        currentClass = null;
        // Allow one prompt dumpsys to discover what replaced the paused
        // activity, then back off if the result stays unchanged.
        resetDumpsysBackoff();
        return true;
    }

    /** The remembered foreground component, or {@code null} when none is trusted. */
    @Nullable
    public synchronized DumpsysActivityParser.Component currentComponent() {
        if (!isUsable(currentPackage, currentClass)) return null;
        return new DumpsysActivityParser.Component(currentPackage, currentClass);
    }

    /** Whether a dumpsys fallback attempt is allowed at {@code nowMs}. */
    public synchronized boolean isDumpsysDue(long nowMs) {
        return nowMs >= nextDumpsysDueMs;
    }

    /**
     * Records a dumpsys attempt made at {@code nowMs} with the component it
     * found ({@code null} when it found or produced nothing) and schedules
     * the next allowed attempt. Unchanged/empty results grow the spacing
     * exponentially up to {@link #DUMPSYS_MAX_INTERVAL_MS}; a changed
     * component resets the spacing to {@link #DUMPSYS_INITIAL_INTERVAL_MS}.
     */
    public synchronized void recordDumpsysAttempt(long nowMs,
                                                  @Nullable DumpsysActivityParser.Component found) {
        boolean changed = found != null && !sameComponent(found, lastDumpsysComponent);
        if (found != null) lastDumpsysComponent = found;
        if (changed) dumpsysIntervalMs = DUMPSYS_INITIAL_INTERVAL_MS;
        nextDumpsysDueMs = nowMs + dumpsysIntervalMs;
        if (!changed) {
            dumpsysIntervalMs = Math.min(DUMPSYS_MAX_INTERVAL_MS, dumpsysIntervalMs * 2);
        }
    }

    public synchronized long nextDumpsysDueMs() {
        return nextDumpsysDueMs;
    }

    public synchronized long currentDumpsysIntervalMs() {
        return dumpsysIntervalMs;
    }

    /** Clear remembered state, event cursor, and dumpsys backoff. */
    public synchronized void reset() {
        currentPackage = null;
        currentClass = null;
        lastEventTimestamp = Long.MIN_VALUE;
        lastEventKey = null;
        resetDumpsysBackoff();
    }

    private void resetDumpsysBackoff() {
        nextDumpsysDueMs = 0;
        dumpsysIntervalMs = DUMPSYS_INITIAL_INTERVAL_MS;
        lastDumpsysComponent = null;
    }

    /**
     * Overlapping sliding-window queries replay already-seen events. Drops
     * events older than the last processed timestamp and exact replays of
     * the last event; distinct events sharing a timestamp still apply in
     * delivery order.
     */
    private boolean advanceCursor(long timestampMs, String type,
                                  @Nullable String pkg, @Nullable String cls) {
        if (timestampMs < lastEventTimestamp) return false;
        String key = type + '|' + pkg + '|' + cls + '@' + timestampMs;
        if (timestampMs == lastEventTimestamp && key.equals(lastEventKey)) return false;
        lastEventTimestamp = timestampMs;
        lastEventKey = key;
        return true;
    }

    private static boolean isUsable(@Nullable String pkg, @Nullable String cls) {
        return pkg != null && !pkg.isEmpty() && cls != null && !cls.isEmpty();
    }

    private static boolean sameComponent(@NonNull DumpsysActivityParser.Component a,
                                         @Nullable DumpsysActivityParser.Component b) {
        return b != null
                && a.packageName.equals(b.packageName)
                && a.activityName.equals(b.activityName);
    }
}
