package io.github.abdurazaaqmohammed.feature.tools.process;

import io.github.abdurazaaqmohammed.domain.tools.process.DumpsysComponent;
import io.github.abdurazaaqmohammed.domain.tools.process.ForegroundTrackerPort;
import io.github.abdurazaaqmohammed.feature.system.DumpsysActivityParser;
import io.github.abdurazaaqmohammed.feature.system.ForegroundStateTracker;

/** Stateful adapter delegating foreground memory and dumpsys backoff to the tracker. */
public final class ForegroundTrackerPortImpl implements ForegroundTrackerPort {
    private final ForegroundStateTracker tracker = new ForegroundStateTracker();

    public ForegroundTrackerPortImpl() {
    }

    @Override
    public boolean onActivityResumed(String pkg, String cls, long timestampMs) {
        return tracker.onActivityResumed(pkg, cls, timestampMs);
    }

    @Override
    public boolean onActivityPaused(String pkg, String cls, long timestampMs) {
        return tracker.onActivityPaused(pkg, cls, timestampMs);
    }

    @Override
    public DumpsysComponent currentComponent() {
        DumpsysActivityParser.Component c = tracker.currentComponent();
        return c == null ? null : new DumpsysComponent(c.packageName, c.activityName);
    }

    @Override
    public boolean isDumpsysDue(long nowMs) {
        return tracker.isDumpsysDue(nowMs);
    }

    @Override
    public void recordDumpsysAttempt(long nowMs, DumpsysComponent found) {
        DumpsysActivityParser.Component component = found == null
                ? null : new DumpsysActivityParser.Component(found.packageName, found.activityName);
        tracker.recordDumpsysAttempt(nowMs, component);
    }

    @Override
    public long nextDumpsysDueMs() {
        return tracker.nextDumpsysDueMs();
    }

    @Override
    public long currentDumpsysIntervalMs() {
        return tracker.currentDumpsysIntervalMs();
    }

    @Override
    public void reset() {
        tracker.reset();
    }
}
