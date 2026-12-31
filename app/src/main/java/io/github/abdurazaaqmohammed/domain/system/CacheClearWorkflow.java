package io.github.abdurazaaqmohammed.domain.system;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Pure orchestration of an accessibility cache-clear run.
 *
 * <p>The workflow owns the queue, the state machine, the watchdog deadline,
 * and the action cooldown. The UI adapter supplies all accessibility actions
 * through {@link CacheClearDriverPort} and the time source through the
 * {@link LongSupplier} clock. This class never touches Android types.</p>
 *
 * <p>State flow per app: FIND -&gt; (click clear cache) -&gt; AFTER_CLEAR -&gt;
 * confirm -&gt; BACKING_OUT -&gt; next app. A watchdog tick past the per-app
 * deadline, or a failed open, skips the app and backs out the same way.</p>
 */
public final class CacheClearWorkflow {

    /** Per-app phases of the run. */
    public enum State {
        FIND,
        AFTER_CLEAR,
        BACKING_OUT
    }

    /** Outcome of one drive attempt from an accessibility event. */
    public enum DriveResult {
        NO_ACTION,
        STORAGE_CLICKED,
        CLEAR_CLICKED
    }

    /** Maximum time the workflow spends on one app. */
    public static final long APP_TIMEOUT_MS = 25000L;
    /** Minimum gap between two workflow actions. */
    public static final long ACTION_COOLDOWN_MS = 700L;
    /** Deadline after a successful clear-cache click. */
    public static final long AFTER_CLEAR_TIMEOUT_MS = 6000L;
    /** Delay before the cleared result is confirmed. */
    public static final long CLEAR_CONFIRM_DELAY_MS = 1500L;
    /** Watchdog poll interval. */
    public static final long WATCHDOG_POLL_MS = 1000L;
    /** Delay before the first BACK press of the back-out chain. */
    public static final long BACK_OUT_FIRST_DELAY_MS = 400L;
    /** Delay between the two BACK presses of the back-out chain. */
    public static final long BACK_OUT_SECOND_DELAY_MS = 700L;
    /** Delay before the next app starts after the back-out chain. */
    public static final long NEXT_APP_DELAY_MS = 900L;

    /** One queue entry: a package to clear and the label to show. */
    public interface Item {
        String packageName();

        String label();
    }

    /** Run progress callbacks. Mirrors the public listener of the UI adapter. */
    public interface Listener {
        void onAppStarted(String label, int index, int total);

        void onAppCleared(String packageName);

        void onAppSkipped(String packageName);

        void onFinished(int cleared, int total);
    }

    private final CacheClearDriverPort driver;
    private final LongSupplier clock;
    private final List<Item> queue = new ArrayList<>();
    private Listener listener;
    private State state;
    private int position;
    private int cleared;
    private long deadline;
    private long lastAction;
    private boolean running;

    public CacheClearWorkflow(CacheClearDriverPort driver, LongSupplier clock) {
        this.driver = driver;
        this.clock = clock;
    }

    /**
     * Starts a run with the given items.
     * Returns false when a run is already active or the item list is empty.
     */
    public synchronized boolean start(List<Item> items, Listener newListener) {
        if (running) return false;
        if (items == null || items.isEmpty()) return false;
        queue.clear();
        queue.addAll(items);
        listener = newListener;
        position = -1;
        cleared = 0;
        running = true;
        beginNextApp();
        return true;
    }

    public synchronized boolean isRunning() {
        return running;
    }

    public synchronized State getState() {
        return state;
    }

    public synchronized int getCleared() {
        return cleared;
    }

    /** Stops the run and reports the final counts to the listener. */
    public synchronized void stopWithFinish() {
        if (!running) return;
        running = false;
        Listener done = listener;
        listener = null;
        if (done != null) done.onFinished(cleared, queue.size());
    }

    /** Stops the run without reporting the final counts. */
    public synchronized void stopQuiet() {
        running = false;
        listener = null;
    }

    /**
     * Drives the run from one accessibility event.
     * Acts only in the FIND state and only after the action cooldown.
     */
    public synchronized DriveResult drive() {
        if (!running || state == State.BACKING_OUT) return DriveResult.NO_ACTION;
        if (state != State.FIND) return DriveResult.NO_ACTION;
        long now = clock.getAsLong();
        if (now - lastAction < ACTION_COOLDOWN_MS) return DriveResult.NO_ACTION;
        if (driver.clickClearCache()) {
            lastAction = now;
            state = State.AFTER_CLEAR;
            deadline = now + AFTER_CLEAR_TIMEOUT_MS;
            driver.schedule(this::onClearConfirmed, CLEAR_CONFIRM_DELAY_MS);
            return DriveResult.CLEAR_CLICKED;
        }
        if (driver.clickStorage()) {
            lastAction = now;
            deadline = now + APP_TIMEOUT_MS;
            return DriveResult.STORAGE_CLICKED;
        }
        return DriveResult.NO_ACTION;
    }

    /** Called by the driver after the clear-confirm delay elapses. */
    public synchronized void onClearConfirmed() {
        if (!running || state != State.AFTER_CLEAR) return;
        Item item = currentItem();
        cleared++;
        Listener cb = listener;
        if (cb != null && item != null) cb.onAppCleared(item.packageName());
        beginBackOut();
    }

    private synchronized void beginNextApp() {
        if (!running) return;
        position++;
        if (position >= queue.size()) {
            finishRun();
            return;
        }
        Item item = queue.get(position);
        state = State.FIND;
        deadline = clock.getAsLong() + APP_TIMEOUT_MS;
        lastAction = 0;
        Listener cb = listener;
        if (cb != null) cb.onAppStarted(item.label(), position, queue.size());
        driver.schedule(this::onWatchdogTick, WATCHDOG_POLL_MS);
        if (!driver.openAppDetails(item.packageName())) {
            skipCurrent();
        }
    }

    private synchronized void onWatchdogTick() {
        if (!running) return;
        if (clock.getAsLong() > deadline) {
            skipCurrent();
            return;
        }
        driver.schedule(this::onWatchdogTick, WATCHDOG_POLL_MS);
    }

    private synchronized void skipCurrent() {
        if (!running) return;
        Item item = currentItem();
        Listener cb = listener;
        if (cb != null && item != null) cb.onAppSkipped(item.packageName());
        beginBackOut();
    }

    private synchronized void beginBackOut() {
        if (!running) return;
        state = State.BACKING_OUT;
        driver.schedule(() -> {
            if (!isRunning()) return;
            driver.performBack();
            driver.schedule(() -> {
                if (!isRunning()) return;
                driver.performBack();
                driver.schedule(this::beginNextApp, NEXT_APP_DELAY_MS);
            }, BACK_OUT_SECOND_DELAY_MS);
        }, BACK_OUT_FIRST_DELAY_MS);
    }

    private Item currentItem() {
        return position >= 0 && position < queue.size() ? queue.get(position) : null;
    }

    private void finishRun() {
        running = false;
        Listener done = listener;
        listener = null;
        if (done != null) done.onFinished(cleared, queue.size());
    }
}