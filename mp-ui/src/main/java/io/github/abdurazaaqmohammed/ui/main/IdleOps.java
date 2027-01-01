package io.github.abdurazaaqmohammed.ui.main;

import android.os.Looper;

/**
 * W-13 pass 1 (R36): idle-deferred execution extracted from MainActivity.
 * Bodies byte-identical; instance access goes through {@code main}.
 */
final class IdleOps {
    private IdleOps() {
    }

    /**
     * Runs {@code r} on the main thread once the message queue goes idle
     * (first paint done), with a time-based fallback so it still runs on busy
     * devices. Use for everything not visible at open: backend warm-ups, root
     * probe, update check.
     */
    static void runWhenIdle(MainActivity main, Runnable r, long fallbackMs) {
        if (r == null || main.isFinishing() || main.isDestroyed()) return;
        final boolean[] done = new boolean[1];
        Runnable once = () -> {
            if (done[0]) return;
            done[0] = true;
            try {
                if (!main.isFinishing() && !main.isDestroyed()) r.run();
            } catch (Exception ignored) {
            }
        };
        try {
            Looper.myQueue().addIdleHandler(() -> {
                main.handler.post(once);
                return false;
            });
        } catch (Exception ignored) {
            main.handler.post(once);
            return;
        }
        try {
            main.handler.postDelayed(once, fallbackMs);
        } catch (Exception ignored) {
        }
    }

    static void runWhenIdle(MainActivity main, Runnable r) {
        runWhenIdle(main, r, 400);
    }
}