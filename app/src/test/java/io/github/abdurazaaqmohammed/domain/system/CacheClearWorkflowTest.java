package io.github.abdurazaaqmohammed.domain.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongSupplier;
import io.github.abdu.domain.system.CacheClearDriverPort;
import io.github.abdu.domain.system.CacheClearWorkflow;

/** Fake-clock tests for the cache-clear workflow state machine. */
public class CacheClearWorkflowTest {

    /**
     * Records every scheduled action. runAll drains one wave (a snapshot of
     * the actions pending when the call started); actions scheduled during
     * the wave wait for the next runAll call. drainAll loops waves until
     * quiescent, which terminates once the workflow finishes because the
     * watchdog stops re-arming after finishRun.
     */
    private static final class FakeDriver implements CacheClearDriverPort {
        final List<Runnable> actions = new ArrayList<>();
        final List<String> opened = new ArrayList<>();
        boolean openResult = true;
        boolean clearResult = false;
        boolean storageResult = false;
        int backs;

        @Override
        public boolean openAppDetails(String packageName) {
            opened.add(packageName);
            return openResult;
        }

        @Override
        public boolean clickClearCache() {
            return clearResult;
        }

        @Override
        public boolean clickStorage() {
            return storageResult;
        }

        @Override
        public void performBack() {
            backs++;
        }

        @Override
        public void schedule(Runnable action, long delayMillis) {
            actions.add(action);
        }

        void runAll() {
            List<Runnable> wave = new ArrayList<>(actions);
            actions.clear();
            for (Runnable action : wave) {
                action.run();
            }
        }

        boolean hasActions() {
            return !actions.isEmpty();
        }

        /** Drains waves until quiescent, guarded against a frozen-clock FIND loop. */
        void drainAll() {
            int guard = 0;
            while (hasActions() && guard++ < 1000) {
                runAll();
            }
        }

        /** Drains waves until the condition holds, for mid-run inspection points. */
        void runWavesUntil(java.util.function.BooleanSupplier done) {
            int guard = 0;
            while (!done.getAsBoolean() && guard++ < 200) {
                runAll();
            }
        }
    }

    /** Mutable fake clock in millis. */
    private static final class FakeClock implements LongSupplier {
        long now;

        @Override
        public long getAsLong() {
            return now;
        }
    }

    private static CacheClearWorkflow.Item item(final String pkg) {
        return new CacheClearWorkflow.Item() {
            @Override
            public String packageName() {
                return pkg;
            }

            @Override
            public String label() {
                return pkg;
            }
        };
    }

    /** Collects listener callbacks for assertions. */
    private static final class Recorder implements CacheClearWorkflow.Listener {
        final List<String> started = new ArrayList<>();
        final List<String> cleared = new ArrayList<>();
        final List<String> skipped = new ArrayList<>();
        final List<int[]> finished = new ArrayList<>();

        @Override
        public void onAppStarted(String label, int index, int total) {
            started.add(index + "/" + total + ":" + label);
        }

        @Override
        public void onAppCleared(String packageName) {
            cleared.add(packageName);
        }

        @Override
        public void onAppSkipped(String packageName) {
            skipped.add(packageName);
        }

        @Override
        public void onFinished(int clearedCount, int total) {
            finished.add(new int[]{clearedCount, total});
        }
    }

    @Test
    public void startRejectsWhenRunningOrEmpty() {
        FakeDriver d = new FakeDriver();
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        Recorder r = new Recorder();
        assertFalse(w.start(Collections.emptyList(), r));
        assertTrue(w.start(Collections.singletonList(item("a")), r));
        assertFalse(w.start(Collections.singletonList(item("b")), r));
        assertTrue(w.isRunning());
    }

    @Test
    public void driveHonoursActionCooldown() {
        FakeDriver d = new FakeDriver();
        d.clearResult = true;
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        w.start(Collections.singletonList(item("a")), new Recorder());
        // now=0, lastAction=0: inside the cooldown window.
        assertEquals(CacheClearWorkflow.DriveResult.NO_ACTION, w.drive());
        c.now = 1000;
        assertEquals(CacheClearWorkflow.DriveResult.CLEAR_CLICKED, w.drive());
        assertEquals(CacheClearWorkflow.State.AFTER_CLEAR, w.getState());
    }

    @Test
    public void driveFallsBackToStorageClick() {
        FakeDriver d = new FakeDriver();
        d.storageResult = true;
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        w.start(Collections.singletonList(item("a")), new Recorder());
        c.now = 1000;
        assertEquals(CacheClearWorkflow.DriveResult.STORAGE_CLICKED, w.drive());
        assertEquals(CacheClearWorkflow.State.FIND, w.getState());
        c.now = 2000;
        d.clearResult = true;
        assertEquals(CacheClearWorkflow.DriveResult.CLEAR_CLICKED, w.drive());
        assertEquals(CacheClearWorkflow.State.AFTER_CLEAR, w.getState());
    }

    @Test
    public void driveWithoutNodeHitsIsNoAction() {
        FakeDriver d = new FakeDriver();
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        w.start(Collections.singletonList(item("a")), new Recorder());
        c.now = 1000;
        assertEquals(CacheClearWorkflow.DriveResult.NO_ACTION, w.drive());
        assertEquals(CacheClearWorkflow.State.FIND, w.getState());
    }

    @Test
    public void driveIgnoredOutsideFindState() {
        FakeDriver d = new FakeDriver();
        d.clearResult = true;
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        Recorder r = new Recorder();
        w.start(Collections.singletonList(item("a")), r);
        c.now = 1000;
        assertEquals(CacheClearWorkflow.DriveResult.CLEAR_CLICKED, w.drive());
        c.now = 5000;
        // AFTER_CLEAR: drive does nothing even past the cooldown.
        assertEquals(CacheClearWorkflow.DriveResult.NO_ACTION, w.drive());
        w.onClearConfirmed();
        assertEquals(CacheClearWorkflow.State.BACKING_OUT, w.getState());
        c.now = 9000;
        // BACKING_OUT: drive does nothing.
        assertEquals(CacheClearWorkflow.DriveResult.NO_ACTION, w.drive());
        assertEquals(Collections.singletonList("a"), r.cleared);
    }

    @Test
    public void confirmIgnoredOutsideAfterClearState() {
        FakeDriver d = new FakeDriver();
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        Recorder r = new Recorder();
        w.start(Collections.singletonList(item("a")), r);
        w.onClearConfirmed();
        assertEquals(0, w.getCleared());
        assertTrue(r.cleared.isEmpty());
        assertEquals(CacheClearWorkflow.State.FIND, w.getState());
    }

    @Test
    public void watchdogTimeoutSkipsAndBacksOut() {
        FakeDriver d = new FakeDriver();
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        Recorder r = new Recorder();
        w.start(Collections.singletonList(item("a")), r);
        // Deadline is now(0) + 25s. Advance past it, then run the watchdog.
        c.now = CacheClearWorkflow.APP_TIMEOUT_MS + 1000;
        d.runAll();
        assertEquals(Collections.singletonList("a"), r.skipped);
        assertEquals(CacheClearWorkflow.State.BACKING_OUT, w.getState());
        // Back-out chain: two BACK presses, then the run finishes (1 item).
        d.drainAll();
        assertEquals(2, d.backs);
        assertFalse(w.isRunning());
        assertEquals(1, r.finished.size());
        assertEquals(0, r.finished.get(0)[0]);
        assertEquals(1, r.finished.get(0)[1]);
    }

    @Test
    public void watchdogInsideDeadlineKeepsPolling() {
        FakeDriver d = new FakeDriver();
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        w.start(Collections.singletonList(item("a")), new Recorder());
        c.now = CacheClearWorkflow.APP_TIMEOUT_MS - 5000;
        d.runAll();
        assertEquals(CacheClearWorkflow.State.FIND, w.getState());
        assertTrue(w.isRunning());
    }

    @Test
    public void failedOpenSkipsImmediately() {
        FakeDriver d = new FakeDriver();
        d.openResult = false;
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        Recorder r = new Recorder();
        assertTrue(w.start(Collections.singletonList(item("a")), r));
        assertEquals(Collections.singletonList("a"), r.skipped);
        assertEquals(CacheClearWorkflow.State.BACKING_OUT, w.getState());
        d.drainAll();
        assertFalse(w.isRunning());
        assertEquals(1, r.finished.size());
    }

    @Test
    public void backOutChainAdvancesToNextApp() {
        FakeDriver d = new FakeDriver();
        d.clearResult = true;
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        Recorder r = new Recorder();
        List<CacheClearWorkflow.Item> items = new ArrayList<>();
        items.add(item("a"));
        items.add(item("b"));
        w.start(items, r);
        c.now = 1000;
        assertEquals(CacheClearWorkflow.DriveResult.CLEAR_CLICKED, w.drive());
        // Waves: confirm, two BACK presses, then b starts.
        d.runWavesUntil(() -> r.started.size() == 2);
        // a cleared, chain ran, b started.
        assertEquals(Collections.singletonList("a"), r.cleared);
        assertEquals(2, r.started.size());
        assertTrue(r.started.get(0).endsWith(":a"));
        assertTrue(r.started.get(1).endsWith(":b"));
        assertEquals(CacheClearWorkflow.State.FIND, w.getState());
        assertEquals(Collections.singletonList("a"), d.opened.subList(0, 1));
        assertTrue(d.opened.contains("b"));
    }

    @Test
    public void fullRunFinishesWithCounts() {
        FakeDriver d = new FakeDriver();
        d.clearResult = true;
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        Recorder r = new Recorder();
        List<CacheClearWorkflow.Item> items = new ArrayList<>();
        items.add(item("a"));
        items.add(item("b"));
        w.start(items, r);
        // a: clear via drive, then waves run confirm + back-out chain to app b.
        c.now = 1000;
        w.drive();
        d.runWavesUntil(() -> r.started.size() == 2);
        // b: confirm via the confirm callback directly.
        c.now = 8000;
        assertEquals(CacheClearWorkflow.DriveResult.CLEAR_CLICKED, w.drive());
        w.onClearConfirmed();
        d.drainAll();
        assertFalse(w.isRunning());
        assertEquals(1, r.finished.size());
        assertEquals(2, r.finished.get(0)[0]);
        assertEquals(2, r.finished.get(0)[1]);
    }

    @Test
    public void stopWithFinishReportsAndStops() {
        FakeDriver d = new FakeDriver();
        FakeClock c = new FakeClock();
        CacheClearWorkflow w = new CacheClearWorkflow(d, c);
        Recorder r = new Recorder();
        w.start(Collections.singletonList(item("a")), r);
        w.stopWithFinish();
        assertFalse(w.isRunning());
        assertEquals(1, r.finished.size());
        assertEquals(0, r.finished.get(0)[0]);
        // Quiet stop: no listener callbacks, no state change side effects.
        w.stopQuiet();
        assertEquals(1, r.finished.size());
    }
}
