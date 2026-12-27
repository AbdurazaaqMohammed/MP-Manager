package modder.hub.dexeditor.views;

import java.util.HashMap;
import java.util.Map;

// Row fade-in timing
final class RowFadeTimeline {
    static final long FADE_MS = 200;
    static final long FIRST_DELAY_MS = 50;
    static final long STEP_MS = 10;
    static final long LATE_DELAY_MS = 10;
    static final long ARM_WINDOW_MS = 500;

    private final Map<Integer, Long> starts = new HashMap<>();
    private static final long NONE = -1;

    private long armedAt;
    private boolean running;
    private boolean firstFrame;

    void start(long now) {
        starts.clear();
        armedAt = now;
        running = true;
        firstFrame = true;
    }

    void cancel() {
        starts.clear();
        running = false;
        firstFrame = false;
    }

    boolean isRunning() {
        return running;
    }

    float alpha(int position, int indexOnScreen, long now) {
        if (!running || position < 0) return 1f;
        Long start = starts.get(position);
        if (start == null) {
            if (now - armedAt > ARM_WINDOW_MS) {
                start = NONE;
            } else {
                start = now + (firstFrame
                        ? FIRST_DELAY_MS + STEP_MS * Math.max(0, indexOnScreen)
                        : LATE_DELAY_MS);
            }
            starts.put(position, start);
        }
        if (start == NONE) return 1f;
        long age = now - start;
        if (age >= FADE_MS) return 1f;
        if (age <= 0) return 0f;
        return (float) (Math.cos((age / (double) FADE_MS + 1) * Math.PI) / 2 + 0.5);
    }

    void endFrame(long now, boolean animating) {
        firstFrame = false;
        if (!animating && now - armedAt > ARM_WINDOW_MS) cancel();
    }
}
