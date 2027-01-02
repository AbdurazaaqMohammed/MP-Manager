package io.github.abdurazaaqmohammed.feature.system;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.system.DumpsysActivityParser;
import io.github.abdu.feature.system.ForegroundStateTracker;

public class ForegroundStateTrackerTest {

    private static DumpsysActivityParser.Component comp(String pkg, String cls) {
        return new DumpsysActivityParser.Component(pkg, cls);
    }

    @Test
    public void rememberedResumeSurvivesLongAfterQueryWindow() {
        ForegroundStateTracker tracker = new ForegroundStateTracker();
        assertTrue(tracker.onActivityResumed("com.example.a", "com.example.a.Main", 1000L));

        // 60s later no new events arrive (the resume has left the 5s query
        // window): the remembered state is still authoritative, so the
        // service returns it without ever consulting dumpsys.
        DumpsysActivityParser.Component current = tracker.currentComponent();
        assertNotNull(current);
        assertEquals("com.example.a", current.packageName);
        assertEquals("com.example.a.Main", current.activityName);
    }

    @Test
    public void matchingPauseClearsButOtherPausesDoNot() {
        ForegroundStateTracker tracker = new ForegroundStateTracker();
        tracker.onActivityResumed("com.example.a", "com.example.a.Main", 1000L);

        // Pause of another activity and of a sibling activity in the same
        // package must not clear the remembered foreground.
        assertFalse(tracker.onActivityPaused("com.example.b", "com.example.b.Main", 2000L));
        assertFalse(tracker.onActivityPaused("com.example.a", "com.example.a.Other", 3000L));
        assertNotNull(tracker.currentComponent());

        assertTrue(tracker.onActivityPaused("com.example.a", "com.example.a.Main", 4000L));
        assertNull(tracker.currentComponent());

        // A later resume of a new top activity replaces the state.
        assertTrue(tracker.onActivityResumed("com.example.b", "com.example.b.Home", 5000L));
        assertEquals("com.example.b.Home", tracker.currentComponent().activityName);
    }

    @Test
    public void replayedAndStaleEventsAreIgnored() {
        ForegroundStateTracker tracker = new ForegroundStateTracker();
        assertTrue(tracker.onActivityResumed("com.example.a", "com.example.a.Main", 5000L));
        // Exact replay from an overlapping sliding-window query.
        assertFalse(tracker.onActivityResumed("com.example.a", "com.example.a.Main", 5000L));
        // Same foreground again at a newer timestamp is not a transition.
        assertFalse(tracker.onActivityResumed("com.example.a", "com.example.a.Main", 6000L));
        // Older events arriving late must not roll the state back.
        assertFalse(tracker.onActivityResumed("com.example.old", "com.example.old.Main", 4000L));
        assertEquals("com.example.a", tracker.currentComponent().packageName);
    }

    @Test
    public void invalidResumesNeverBecomeTrustedState() {
        ForegroundStateTracker tracker = new ForegroundStateTracker();
        assertFalse(tracker.onActivityResumed("com.example.a", null, 1000L));
        assertFalse(tracker.onActivityResumed("com.example.a", "", 2000L));
        assertFalse(tracker.onActivityResumed(null, "com.example.a.Main", 3000L));
        assertNull(tracker.currentComponent());
    }

    @Test
    public void dumpsysBackoffGrowsToCapOnUnchangedResults() {
        ForegroundStateTracker tracker = new ForegroundStateTracker();
        DumpsysActivityParser.Component a = comp("com.example.a", "com.example.a.Main");

        assertTrue(tracker.isDumpsysDue(0L));
        tracker.recordDumpsysAttempt(0L, a);
        assertFalse(tracker.isDumpsysDue(1999L));
        assertTrue(tracker.isDumpsysDue(2000L));

        tracker.recordDumpsysAttempt(2000L, a);
        assertEquals(4000L, tracker.nextDumpsysDueMs());

        tracker.recordDumpsysAttempt(4000L, a);
        assertEquals(8000L, tracker.nextDumpsysDueMs());

        tracker.recordDumpsysAttempt(8000L, a);
        assertEquals(16000L, tracker.nextDumpsysDueMs());

        tracker.recordDumpsysAttempt(16000L, a);
        assertEquals(32000L, tracker.nextDumpsysDueMs());

        // Spacing is capped at 30s, never growing without bound.
        tracker.recordDumpsysAttempt(32000L, a);
        assertEquals(62000L, tracker.nextDumpsysDueMs());
        assertEquals(ForegroundStateTracker.DUMPSYS_MAX_INTERVAL_MS,
                tracker.currentDumpsysIntervalMs());
    }

    @Test
    public void dumpsysBackoffGrowsOnEmptyResultsAndResetsOnChange() {
        ForegroundStateTracker tracker = new ForegroundStateTracker();

        tracker.recordDumpsysAttempt(0L, null);
        assertEquals(2000L, tracker.nextDumpsysDueMs());
        tracker.recordDumpsysAttempt(2000L, null);
        assertEquals(6000L, tracker.nextDumpsysDueMs());

        // A changed component resets the spacing to the initial interval.
        tracker.recordDumpsysAttempt(6000L, comp("com.example.a", "com.example.a.Main"));
        assertEquals(8000L, tracker.nextDumpsysDueMs());
        assertEquals(ForegroundStateTracker.DUMPSYS_INITIAL_INTERVAL_MS,
                tracker.currentDumpsysIntervalMs());
    }

    @Test
    public void usageTransitionsMakeDumpsysDueImmediately() {
        ForegroundStateTracker tracker = new ForegroundStateTracker();
        tracker.recordDumpsysAttempt(0L, comp("com.example.a", "com.example.a.Main"));
        assertFalse(tracker.isDumpsysDue(1000L));

        // UsageStats activity means the next dumpsys (after a pause)
        // is allowed promptly again instead of waiting out the old backoff.
        tracker.onActivityResumed("com.example.a", "com.example.a.Main", 500L);
        tracker.onActivityPaused("com.example.a", "com.example.a.Main", 1500L);
        assertTrue(tracker.isDumpsysDue(1500L));
    }

    @Test
    public void resetClearsRememberedStateAndBackoff() {
        ForegroundStateTracker tracker = new ForegroundStateTracker();
        tracker.onActivityResumed("com.example.a", "com.example.a.Main", 5000L);
        tracker.recordDumpsysAttempt(5000L, comp("com.example.a", "com.example.a.Main"));
        tracker.recordDumpsysAttempt(7000L, comp("com.example.a", "com.example.a.Main"));
        assertEquals(4000L, tracker.currentDumpsysIntervalMs());

        tracker.reset();

        assertNull(tracker.currentComponent());
        assertTrue(tracker.isDumpsysDue(0L));
        assertEquals(ForegroundStateTracker.DUMPSYS_INITIAL_INTERVAL_MS,
                tracker.currentDumpsysIntervalMs());
        // The event cursor starts fresh after a reset.
        assertTrue(tracker.onActivityResumed("com.example.b", "com.example.b.Main", 1000L));
        assertEquals("com.example.b", tracker.currentComponent().packageName);
    }
}
